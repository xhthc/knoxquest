if isClient() then return end
require "KnoxQuest_ServerTeams"
local S,D,K=KnoxQuestServer,KnoxQuestData,KnoxQuestShared

-- A known global ModData tag is requestable by clients. Never put this tag or drafts in KnoxQuest_State.
function S.loadCatalog()
    S.editor=nil
    local names,tag=ModData.getTableNames(),nil
    for i=0,names:size()-1 do
        local name=names:get(i)
        if string.match(name,'^KnoxQuest_Editor_[%x%-]+$') then
            assert(not tag,'Ambiguous editor store')
            tag=name
        end
    end
    local root=ModData.getOrCreate('KnoxQuest_State')
    local known=root.packRevision
    -- Before editor metadata existed, packRevision could be a username.
    if root['$editorKeys']==nil and type(known)=='table' and (type(known.progress)=='table' or type(known.teamId)=='string') then known=nil end
    local initialized=root['$editorKeys']~=nil or known~=nil
    assert(not initialized or tag,'Missing editor store')
    local store=ModData.getOrCreate(tag or 'KnoxQuest_Editor_'..getRandomUUID())
    if not tag then
        store.drafts,store.published,store.activity,store.revision={},{},{},0
    end
    local rev=store.revision
    assert(type(store.drafts)=='table' and type(store.published)=='table'
        and type(store.activity)=='table' and #store.activity<=32 and type(rev)=='number'
        and rev>=0 and rev<=2147483647 and rev==math.floor(rev),'Incomplete editor store')
    assert(not initialized or known==rev,'Editor revision mismatch')
    D.load(nil,store.published)
    S.editor=store
end

function S.canEdit(p,c)
    return S.admin(p) or c.root.questmasters[c.name]==true
end

function S.activity(c,cmd,detail)
    local entries=S.editor.activity
    local line=tostring(math.floor(S.now(c.root)/1000))..' '..c.name..' '..cmd..' '..detail
    local cursor=(S.editor.cursor or 0)%32+1
    entries[cursor]=string.gsub(string.sub(line,1,180),'%c',' ')
    S.editor.cursor=cursor
end

local function activityLog(p)
    local store,lines=S.editor,{}
    for i=1,#store.activity do lines[i]=store.activity[(store.cursor+32-i)%32+1] end
    S.send(p,'editor_log',{data=table.concat(lines,'\n')})
end

local function sendPack(p,cmd,id,record)
    local transfer=record.token or getRandomUUID()
    local revision=cmd=='editor_draft' and record.revision or S.editor.revision
    for i,data in ipairs(record.chunks) do
        S.send(p,cmd,{packId=id,baseRevision=revision,transfer=transfer,part=i,total=#record.chunks,data=data})
    end
end

function S.publications(p)
    for _,pack in ipairs(D.packs) do
        local record=S.editor.published[pack.id]
        if record then sendPack(p,'pack_published',pack.id,record) end
    end
end

local function owner(id)
    return D.roots[id] and D.roots[id].mod or '$user'
end

local function prepare(id,chunks)
    local published={}
    for key,record in pairs(S.editor.published) do if key~=id then published[key]=record end end
    if chunks then published[id]={mod=owner(id),chunks=chunks} end
    local catalog=D.prepare(D.extra,published,id)
    assert(catalog.roots[id] and catalog.roots[id].mod==owner(id),'Missing pack or owner changed')
    return catalog
end

local function update(p,c,cmd,id,chunks,transfer)
    local store=S.editor
    if store.revision>=2147483647 then return 'revision limit' end
    local ok,catalog=pcall(prepare,id,chunks)
    if cmd=='editor_validate' then S.activity(c,cmd,id..(ok and ' valid' or ' invalid')) end
    if not ok then return 'invalid: '..string.sub(tostring(catalog),1,160) end
    if cmd=='editor_validate' then return 'valid' end
    if cmd=='editor_save_draft' then
        local token=getRandomUUID()
        store.drafts[id]=store.drafts[id] or {}
        store.drafts[id][c.name]={mod=owner(id),chunks=chunks,revision=store.revision,token=token}
        S.activity(c,cmd,id)
        S.send(p,'editor_saved',{data=id..':'..store.revision..':'..token..':'..transfer})
        return
    end
    store.published,store.revision=catalog.published,store.revision+1
    c.root.packRevision=store.revision
    D.install(catalog)
    if chunks then store.drafts[id][c.name]=nil end
    S.activity(c,cmd,id..':'..store.revision)
    local function sync(player)
        local context=S.context(player)
        if not context then return end
        S.snapshot(player,context)
        S.publications(player)
    end
    if isServer() then
        local online=getOnlinePlayers()
        for i=0,online:size()-1 do
            local synced,err=pcall(sync,online:get(i))
            if not synced then print('[KnoxQuest] Publication sync failed: '..tostring(err)) end
        end
    else
        local synced,err=pcall(sync,p)
        if not synced then print('[KnoxQuest] Publication sync failed: '..tostring(err)) end
        if not chunks then S.send(p,'editor_reloaded',{data=id..':'..store.revision}) end
    end
end

local function upload(p,c,cmd,a)
    local current=c.upload
    c.upload=nil
    if not K.packId(a.packId) or not D.ids[a.packId] and not S.admin(p) then return 'unknown pack' end
    if a.baseRevision~=S.editor.revision then return 'stale revision' end
    local part,done=K.packPart(current,cmd,a)
    if not part then return 'invalid transfer' end
    if not done then part.actor=p; c.upload=part; return end
    return update(p,c,cmd,part.id,part.chunks,part.transfer)
end

local function inspect(p,c,name,user)
    local team=user.teamId and c.root.teams[user.teamId]
    if user.teamId and (not team or not team.members[name] or not team.playerClaims[name]) then return 'invalid team' end
    local lines={name..' '..(user.teamId or 'solo')}
    local function append(label,values)
        local n=0
        for k,v in pairs(values) do
            n=n+1
            if n<=6 then lines[#lines+1]=string.sub(label..' '..k..'='..tostring(v),1,180) end
        end
        lines[1]=lines[1]..' '..label..'='..n
    end
    append('done',team and team.completedQuests or user.done)
    append('task',team and team.taskProgress or user.progress)
    append('claimed',team and team.playerClaims[name] or user.claims)
    append('shared',(team or user).claimedTeamRewards or {})
    append('pending',user.pending)
    S.send(p,'editor_log',{data=table.concat(lines,'\n')})
end

local function manage(p,c,cmd,target)
    if cmd~='editor_inspect_player' and not S.admin(p) then return 'denied' end
    if #target>64 or not string.find(target,'%S') or string.find(target,'%c') then return 'invalid username' end
    local user=c.root[S.userKey(target)]
    if not user then return 'unknown player' end
    if cmd=='editor_inspect_player' then S.activity(c,cmd,target); return inspect(p,c,target,user) end
    c.root.questmasters[target]=cmd=='editor_grant_role' or nil
    S.activity(c,cmd,target)
    if not isServer() then return 'ok' end
    local players=getOnlinePlayers()
    for i=0,players:size()-1 do
        local player=players:get(i)
        if player:getUsername()==target then
            local context=S.context(player)
            if context then context.upload=nil; S.snapshot(player,context) end
        end
    end
    return 'ok'
end

local function progress(p,c,cmd,id)
    if c.team then return 'solo only' end
    local q=D.quests[id]
    if not q then return 'unknown quest' end
    if cmd=='editor_complete' then
        if not S.available(c,q) then return 'locked' end
        for _,t in ipairs(q.tasks) do S.advance(p,c,q,t,K.target(t)) end
        if not c.done[id] then S.finish(p,c,q) end
    else
        -- Leave all reservations, split ownership, stage grants and cycle timestamps intact.
        local prefix=id..':'
        for key in pairs(c.progress) do if string.sub(key,1,#prefix)==prefix then c.progress[key]=nil end end
        if c.held then
            for key in pairs(c.held) do if string.sub(key,1,#prefix)==prefix then c.held[key]=nil end end
        end
        c.done[id]=nil
        if c.deferred then c.deferred[id]=nil end
        c.active=nil
        c.group.version=(c.group.version or 0)+1
    end
    S.activity(c,cmd,id)
    S.snapshot(p,c)
    return 'ok'
end

function S.editorCommand(p,c,cmd,a)
    if not S.canEdit(p,c) then c.upload=nil; return 'denied' end
    if cmd=='editor_save_draft' or cmd=='editor_validate' then return upload(p,c,cmd,a) end
    local value=a.value
    if type(value)~='string' or #value>160 then return 'invalid intent' end
    if cmd=='editor_grant_role' or cmd=='editor_revoke_role' or cmd=='editor_inspect_player' then
        return manage(p,c,cmd,value)
    elseif cmd=='editor_activity_log' then return activityLog(p)
    elseif cmd=='editor_complete' or cmd=='editor_reset' then
        if (a.revision==nil and 0 or a.revision)~=S.editor.revision then return 'stale revision' end
        return progress(p,c,cmd,value)
    end
    local id,base,token=string.match(value,'^([a-z0-9_]+):([0-9]+):([%w_%-]+)$')
    if cmd~='editor_publish' then id=value end
    if not K.packId(id) or not D.ids[id] and not S.admin(p) then return 'unknown pack' end
    if cmd=='editor_reload' then
        if isServer() or isClient() then return 'denied' end
        if not D.ids[id] and not D.indexed(id) then return 'unknown pack' end
        return update(p,c,cmd,id,nil)
    end
    local store=S.editor
    local draft=store.drafts[id] and store.drafts[id][c.name]
    if not draft then return 'no draft' end
    if draft.mod~=owner(id) or type(draft.chunks)~='table' or #draft.chunks==0 or not K.transferId(draft.token) then
        return 'invalid draft'
    end
    if cmd=='editor_load_draft' then
        S.activity(c,cmd,id)
        sendPack(p,'editor_draft',id,draft)
        return
    end
    if cmd~='editor_publish' or base~=tostring(store.revision) or draft.revision~=store.revision or draft.token~=token then
        return 'stale draft'
    end
    return update(p,c,cmd,id,draft.chunks)
end
