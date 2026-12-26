if isClient() then return end
require "KnoxQuest_ServerEditor"
local S,D,K = KnoxQuestServer,KnoxQuestData,KnoxQuestShared

function S.send(p,cmd,args)
    local ok,err=true,nil
    if isServer() then ok,err=pcall(sendServerCommand,p,'KnoxQuest',cmd,args)
    elseif KnoxQuestReceive then ok,err=pcall(KnoxQuestReceive,'KnoxQuest',cmd,args) end
    if not ok then print('[KnoxQuest] Reply failed: '..cmd..' '..tostring(err)) end
end

local function recipients(names,fn)
    local players=getOnlinePlayers()
    for i=0,players:size()-1 do
        local player=players:get(i)
        if names[player:getUsername()] then fn(player) end
    end
end

function S.peers(c,cmd,args)
    if not c.team or not isServer() then return end
    recipients(c.team.members,function(player)
        if player:getUsername()~=c.name then S.send(player,cmd,args) end
    end)
end

function S.delta(p,cmd,key,n,c)
    local args={data=key..'='..tostring(n)}
    S.send(p,cmd,args)
    if c then S.peers(c,cmd,args) end
end

function S.syncGroup(p,c,changed)
    local function sync(player)
        local context=S.context(player)
        if context then S.snapshot(player,context) end
    end
    if isServer() and (changed or c.team) then recipients(changed or c.team.members,sync)
    else sync(p) end
end

local sequence=0
function S.snapshot(p,c)
    sequence=sequence+1
    local serial,part,data=sequence,1,''
    local function add(key,value)
        if #data>6000 then
            S.send(p,'sync_part',{data=data,sequence=serial,part=part,revision=S.editor.revision})
            data,part='',part+1
        end
        if type(value)=='string' then value=string.gsub(string.gsub(value,'%%','%%25'),';','%%3B') end
        data=data..key..'='..tostring(value)..';'
    end
    local function claims(values)
        for key in pairs(values) do
            local id=string.match(key,'^([^:]+):')
            if c.done[id] and S.claimed(c,id,key) then add('c:'..key,1) end
        end
    end
    for key,n in pairs(c.progress) do add('t:'..key,math.floor(n)) end
    for key in pairs(c.done) do add('d:'..key,1) end
    claims(c.claims); claims(c.group.claimedTeamRewards); claims(c.state.pending)
    for id in pairs(c.group.retainedBy) do
        if D.quests[id] then
            for _,r in ipairs(S.earned(D.quests[id],c)) do if r.teamReward then add('c:'..id..':'..r.id,1) end end
        end
    end
    local now=S.now(c.root)
    for id,due in pairs(c.group.expires) do if due>now then add('r:'..id,math.ceil((due-now)/1000)) end end
    for key,due in pairs(c.state.emergency) do if due>now then add('e:'..key,math.ceil((due-now)/1000)) end end
    add('f:user',c.name)
    if c.state.activeTitle then add('f:title',c.state.activeTitle) end
    for title in pairs(c.state.titles) do add('u:0',title) end
    if c.team then
        add('f:name',c.team.name); add('f:color',c.team.color); add('f:owner',c.team.owner)
        for member in pairs(c.team.members) do add('m:0',member) end
    end
    for id,team in pairs(c.root.teams) do if team.invites[c.name] then add('i:'..id,team.name) end end
    local index=S.index(c)
    local count=0
    for _,pack in ipairs(D.packs) do if S.editor.published[pack.id] then count=count+1 end end
    S.send(p,'snapshot',{data=data,sequence=serial,part=part,serverActive=true,admin=S.admin(p),canEdit=S.canEdit(p,c),revision=S.editor.revision,
        publicationCount=count,trackLoot=index.LOOT~=nil or index.compost==true})
end

local function editorResult(p,cmd,a,message)
    if cmd=='editor_save_draft' and K.transferId(a.transfer) then
        S.send(p,'editor_save_error',{data=a.transfer..':'..message})
    elseif cmd=='editor_reload' and not isServer() and type(a.value)=='string' then
        S.send(p,'editor_reload_failed',{data=a.value..':'..message})
    elseif string.sub(cmd,1,7)=='editor_' then S.send(p,'editor_result',{data=message}) end
end

local function dispatch(p,cmd,a,c)
    local steps={}
    if string.sub(cmd,1,7)=='editor_' then
        local result=S.editorCommand(p,c,cmd,a)
        if result=='denied' then S.activity(c,'denied',string.sub(cmd,1,48)) end
        if result then editorResult(p,cmd,a,result) end
        return
    end
    -- Sync installs the catalog. All queued gameplay must name the catalog it was issued against.
    if cmd~='request_sync' and (a.revision==nil and 0 or a.revision)~=S.editor.revision then return end
    if cmd=='request_sync' or cmd=='reset_progress' then
        local now=getTimestampMs()
        if cmd=='request_sync' then
            c.upload=nil
            if type(a.suppressAllAutoclaim)=='boolean' then c.state.suppressAllAutoclaim=a.suppressAllAutoclaim
            elseif c.state.suppressAllAutoclaim==nil then c.state.suppressAllAutoclaim=false end
            local deferred=c.deferred
            c.deferred=nil
            if deferred and not c.state.suppressAllAutoclaim then
                for id,q in pairs(deferred) do if D.quests[id]==q then S.claim(p,c,{q}) end end
            end
        end
        if cmd=='request_sync' and a.packs and (not c.probeAt or now<c.probeAt or now-c.probeAt>=30000) then
            c.probeAt=now
            D.include(a.packs)
            S.restoreTimers(c)
            if S.expire(c.root,c.group,c.progress,c.done) and c.team then S.syncGroup(p,c) end
        end
        if cmd=='reset_progress' then
            if not S.admin(p) or c.team then return end
            c=S.context(p,true)
        end
        if S.refresh then S.refresh(p,c,steps) end
        S.snapshot(p,c)
        if cmd=='request_sync' then S.publications(p) end
    elseif cmd=='suppress_autoclaim' then
        if type(a.enabled)=='boolean' then c.state.suppressAllAutoclaim=a.enabled end
        return
    elseif string.sub(cmd,1,5)=='team_' then return S.teamCommand(p,c,cmd,a)
    elseif cmd=='claim_emergency_item' then S.emergency(p,c,a.packId,a.itemId)
    elseif cmd=='select_title' then
        if a.title=='' then c.state.activeTitle=nil
        elseif c.state.titles[a.title] then c.state.activeTitle=a.title
        else return end
        S.snapshot(p,c)
    elseif cmd=='claim_all' then S.claim(p,c,D.order)
    elseif cmd=='open_crate' then S.openCrate(p,c,a.itemId)
    elseif cmd=='loot_source' and S.source then S.source(p,c,a)
    elseif cmd=='loot' and S.loot then S.loot(p,c,a.itemId)
    elseif cmd=='check_inventory' and not a.questId then S.inventory(p,c,nil,nil,steps)
    else
        local q=D.quests[a.questId]
        if not q or not S.available(c,q) then return end
        if cmd=='check_inventory' then S.inventory(p,c,q.id,nil,steps)
        elseif cmd=='submit_task' and type(a.taskId)=='string' then
            for _,t in ipairs(q.tasks) do
                if t.id==a.taskId then
                    if t.type=='CHECKMARK' then S.advance(p,c,q,t,1,steps)
                    elseif t.type=='ITEM' or t.type=='FLUID' then S.inventory(p,c,q.id,t.id,steps)
                    elseif S.condition and S.duration(q) then S.condition(p,c,q,t,true,steps) end
                    break
                end
            end
        elseif cmd=='claim_reward' and type(a.rewardId)=='string' then S.claim(p,c,{q},a.rewardId,a.choiceIndex)
        elseif cmd=='dev_complete' and S.admin(p) and not c.team then
            for _,t in ipairs(q.tasks) do S.advance(p,c,q,t,K.target(t)) end
        end
    end
    if c.refresh and S.refresh then S.refresh(p,c,steps) end
end

function S.handle(p,cmd,args)
    if type(args)~='table' or type(cmd)~='string' then return end
    local ready,c=pcall(S.context,p)
    if not ready or not c or c.busy then
        if not ready then print('[KnoxQuest] Sync unavailable: '..tostring(c)) end
        return editorResult(p,cmd,args,'unavailable')
    end
    c.busy=true
    local ok,err=pcall(dispatch,p,cmd,args,c)
    c.busy=false
    if not ok then
        editorResult(p,cmd,args,'editor error')
        print('[KnoxQuest] Intent failed: '..tostring(err))
    end
end

local limits={}
Events.OnClientCommand.Add(function(module,cmd,p,args)
    if module~='KnoxQuest' or not isServer() or not p then return end
    local name,now=p:getUsername(),getTimestampMs()
    if not name then return end
    local limit=limits[name]
    if not limit or now<limit.start or now-limit.start>=1000 then limit={start=now,count=0}; limits[name]=limit end
    limit.count=limit.count+1
    if limit.count>64 then
        if not limit.notified and cmd=='editor_save_draft' and type(args)=='table' and K.transferId(args.transfer) then
            limit.notified=true
            editorResult(p,cmd,args,'rate limit')
        end
        return
    end
    if cmd=='request_sync' or cmd=='check_inventory' or cmd=='claim_all' then
        if limit[cmd] and now-limit[cmd]<150 then return end
        limit[cmd]=now
    end
    local ok,err=pcall(S.handle,p,cmd,args or {})
    if not ok then print('[KnoxQuest] Sync unavailable: '..tostring(err)) end
end)
