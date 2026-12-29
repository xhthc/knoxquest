if isClient() then return end
require "KnoxQuest_ServerState"
local S,D,K=KnoxQuestServer,KnoxQuestData,KnoxQuestShared

local function merge(dst,src)
    for k,v in pairs(src) do
        if v==true or not dst[k] or (dst[k]~=true and v>dst[k]) then dst[k]=v end
    end
    return dst
end

-- Project the same topological reconciliation as join, without consuming the invitation,
-- expiring the team's records or paying out a newly completed branch.
local function compatible(c,team)
    local now=math.max(c.root['$clock'] or 0,getTimestampMs())
    local done,existing=merge({},c.done),{}
    for _,q in ipairs(D.order) do
        local due=team.expires[q.id]
        local active=not due or due>now
        if active and team.completedQuests[q.id] then existing[q.id]=true end
        if active and team.completedQuests[q.id] or
            K.unlocked(q,done) and S.ready(q,c.progress,active and team.taskProgress) then
            done[q.id]=true
        end
    end
    -- Older packs allowed more branches. Keep those completions but never add to the excess.
    local solo,group=S.childCounts(c.done),S.childCounts(existing)
    for id,n in pairs(S.childCounts(done)) do
        if n>math.max(D.quests[id].maxCompletableDependents,solo[id] or 0,group[id] or 0) then return false end
    end
    return true
end

-- Move personal claims, never copy them into another member's ledger. Keep a single
-- persisted copy of the active cycle; ModData does not preserve Lua table identity.
local function join(p,c,team)
    local user,name=c.state,c.name
    S.expire(c.root,team,team.taskProgress,team.completedQuests)
    merge(team.taskProgress,user.progress)
    -- Overlapping windows are one cycle. Moving the start forward would unlock
    -- earlier payouts when a late claimant extended the team's deadline.
    for id,start in pairs(user.finished) do team.finished[id]=math.min(team.finished[id] or start,start) end
    for id in pairs(user.done) do
        if not team.completedQuests[id] or not user.retainedBy[id] then team.retainedBy[id]=user.retainedBy[id] end
    end
    -- An editor reset clears completion, not the original team's right to redeem.
    for id,owner in pairs(user.retainedBy) do
        if not team.completedQuests[id] then team.retainedBy[id]=owner end
    end
    merge(team.completedQuests,user.done)
    for _,field in ipairs({'stages','claimedTeamRewards','expires'}) do
        merge(team[field],user[field])
        user[field]=nil
    end
    if user.seen then
        local n=0
        for _ in pairs(team.seen) do n=n+1 end
        for k,v in pairs(user.seen) do
            if n>=4096 then break end
            if not team.seen[k] then team.seen[k]=v; n=n+1 end
        end
        user.seen=nil
    end
    if user.nextReset then team.nextReset=math.min(team.nextReset or user.nextReset,user.nextReset) end
    team.members[name],team.playerClaims[name],team.invites[name]=true,user.claims,nil
    team.version=team.version+1
    user.teamId=team.id
    user.progress,user.done,user.claims,user.nextReset=nil,nil,nil,nil
    user.finished,user.retainedBy=nil,nil
    local joined=S.context(p)
    for _,q in ipairs(D.order) do
        if not joined.done[q.id] then
            for _,t in ipairs(q.tasks) do
                if joined.progress[q.id..':'..t.id] then S.finish(p,joined,q); break end
            end
        end
    end
end

local function detach(root,team,name)
    local user=root[S.userKey(name)]
    user.done=merge({},team.completedQuests)
    -- Unfinished repeatable tasks belong to one group. Forking them would reuse a consumed item.
    user.progress={}
    for key,value in pairs(team.taskProgress) do
        local id=string.match(key,'^([^:]+):')
        local q=D.quests[id]
        if name==team.owner or user.done[id] or (q and not S.duration(q)) then user.progress[key]=value end
    end
    -- A split must not mint a second unclaimed team reward. On disband the
    -- owner retains redemption rights; rejoining an existing team restores them.
    user.retainedBy=merge({},team.retainedBy)
    if name~=team.owner then
        for id in pairs(user.done) do user.retainedBy[id]=user.retainedBy[id] or team.id end
    end
    for _,field in ipairs({'stages','claimedTeamRewards','finished','expires'}) do
        user[field]=merge({},team[field])
    end
    -- Live items already carry KnoxQuestSeen in item ModData; avoid Nx cloning on disband.
    user.seen={}
    user.nextReset,user.claims,user.teamId=team.nextReset,team.playerClaims[name],nil
    team.playerClaims[name],team.members[name]=nil,nil
end

local function valid(s)
    return type(s)=='string' and #s<=64 and string.find(s,'%S') and not string.find(s,'%c')
end

local function safehouse(name)
    if not isServer() or not SafeHouse then return end
    local house=SafeHouse.hasSafehouse(name)
    if not house then return end
    local players=house:getPlayers()
    local names={[house:getOwner()]=true}
    for i=0,players:size()-1 do names[players:get(i)]=true end
    if names[name] then return names end
end

function S.teamCommand(p,c,cmd,a)
    local team,root,name=c.team,c.root,c.name
    local changed={[name]=true}
    local invited
    if cmd=='team_create' then
        if team or not valid(a.name) then return end
        local id
        repeat
            root['$serial']=(root['$serial'] or 0)+1
            id='t'..tostring(root['$serial'])
        until not root.teams[id]
        team={id=id,owner=name,name=a.name,color='#D4AC68',members={},invites={},version=0,
            taskProgress={},completedQuests={},stages={},seen={},playerClaims={},claimedTeamRewards={},expires={},finished={},retainedBy={}}
        root.teams[id]=team
        join(p,c,team)
    elseif cmd=='team_accept' or cmd=='team_decline' then
        team=root.teams[a.teamId]
        if not team or not team.claimedTeamRewards or not team.invites[name] then return end
        if cmd=='team_accept' then
            if c.team or not compatible(c,team) then return end
            join(p,c,team)
        else team.invites[name]=nil; S.snapshot(p,c); return end
    elseif not team then return
    elseif cmd=='team_leave' then
        if name==team.owner then
            merge(changed,team.members)
            for member in pairs(changed) do
                local user=root[S.userKey(member)]
                if not user or user.teamId~=team.id or not team.playerClaims[member] then return end
            end
            for member in pairs(changed) do detach(root,team,member) end
            merge(changed,team.invites)
            root.teams[team.id]=nil
        else detach(root,team,name) end
    elseif name~=team.owner then return
    elseif cmd=='team_rename' and valid(a.name) then team.name=a.name
    elseif cmd=='team_color' and type(a.color)=='string' and string.match(a.color,'^#%x%x%x%x%x%x$') then team.color=a.color
    elseif cmd=='team_kick' and a.target~=name and team.members[a.target] then
        local user=root[S.userKey(a.target)]
        if not user or user.teamId~=team.id or not team.playerClaims[a.target] then return end
        detach(root,team,a.target)
        changed[a.target]=true
    elseif cmd=='team_invite' or cmd=='team_invite_safehouse' then
        local targets
        if cmd=='team_invite_safehouse' then targets=safehouse(name)
        elseif valid(a.target) then
            if root[S.userKey(a.target)] then targets={[a.target]=true}
            else
                for _,user in ipairs(S.onlinePlayers(c)) do if user==a.target then targets={[user]=true}; break end end
            end
        end
        if not targets then return end
        local inviteCount=0
        for _ in pairs(team.invites) do inviteCount=inviteCount+1 end
        invited={}
        local added=false
        for target in pairs(targets) do
            if inviteCount>=16 then break end
            if valid(target) and not team.members[target] and not team.invites[target] then
                team.invites[target],changed[target],invited[target]=true,true,true
                inviteCount=inviteCount+1
                added=true
            end
        end
        if not added then return end
    else return end
    merge(changed,team.members)
    S.syncGroup(p,c,changed,invited)
end
