if isClient() then return end
require "KnoxQuest_ServerState"
local S,D,K = KnoxQuestServer,KnoxQuestData,KnoxQuestShared

function S.send(p,cmd,args)
    local ok,err=true,nil
    if isServer() then ok,err=pcall(sendServerCommand,p,'KnoxQuest',cmd,args)
    elseif KnoxQuestReceive then ok,err=pcall(KnoxQuestReceive,'KnoxQuest',cmd,args) end
    if not ok then print('[KnoxQuest] Reply failed: '..cmd..' '..tostring(err)) end
end

function S.delta(p,cmd,key,n)
    S.send(p,cmd,{data=key..'='..tostring(n)})
end

local function snapshot(p,c)
    local data=''
    local function add(prefix,values)
        for key,n in pairs(values) do
            if #data>6000 then S.send(p,'sync_part',{data=data}); data='' end
            data=data..prefix..key..'='..tostring(n==true and 1 or math.floor(n))..';'
        end
    end
    add('t:',c.state.progress)
    add('d:',c.state.done)
    add('c:',c.state.claims)
    S.send(p,'snapshot',{data=data,serverActive=true,admin=S.admin(p),trackLoot=S.index(c).LOOT~=nil})
end

local function dispatch(p,cmd,a,c)
    if cmd=='request_sync' or cmd=='reset_progress' then
        if cmd=='request_sync' and a.packs and (not c.probeAt or getTimestampMs()>=c.probeAt) then
            c.probeAt=getTimestampMs()+30000
            D.include(a.packs)
        end
        if cmd=='reset_progress' then
            if not S.admin(p) then return end
            c=S.context(p,true)
        end
        if S.refresh then S.refresh(p,c) end
        snapshot(p,c)
    elseif cmd=='claim_all' then S.claim(p,c,D.order)
    elseif cmd=='open_crate' then S.openCrate(p,c,a.itemId)
    elseif cmd=='loot_source' and S.source then S.source(p,c,a)
    elseif cmd=='loot' and S.loot then S.loot(p,c,a.itemId)
    elseif cmd=='check_inventory' and not a.questId then S.inventory(p,c)
    else
        local q=D.quests[a.questId]
        if not q or not K.unlocked(q,c.state.done) then return end
        if cmd=='check_inventory' then S.inventory(p,c,q.id)
        elseif cmd=='submit_task' and type(a.taskId)=='string' then
            for _,t in ipairs(q.tasks) do
                if t.id==a.taskId then
                    if t.type=='CHECKMARK' then S.advance(p,c,q,t,1)
                    elseif t.type=='ITEM' or t.type=='FLUID' then S.inventory(p,c,q.id,t.id) end
                    break
                end
            end
        elseif cmd=='claim_reward' and type(a.rewardId)=='string' then S.claim(p,c,{q},a.rewardId,a.choiceIndex)
        elseif cmd=='dev_complete' and S.admin(p) then
            for _,t in ipairs(q.tasks) do S.advance(p,c,q,t,K.target(t)) end
        end
    end
    if c.refresh and S.refresh then S.refresh(p,c) end
end

function S.handle(p,cmd,args)
    if type(args)~='table' or type(cmd)~='string' then return end
    local c=S.context(p)
    if not c or c.busy then return end
    c.busy=true
    local ok,err=pcall(dispatch,p,cmd,args,c)
    c.busy=false
    if not ok then print('[KnoxQuest] Intent failed: '..tostring(err)) end
end

local limits={}
Events.OnClientCommand.Add(function(module,cmd,p,args)
    if module~='KnoxQuest' or not isServer() or not p then return end
    local name,now=p:getUsername(),getTimestampMs()
    if not name then return end
    local limit=limits[name]
    if not limit or now-limit.start>=1000 then limit={start=now,count=0}; limits[name]=limit end
    limit.count=limit.count+1
    if limit.count>64 then return end
    if cmd=='request_sync' or cmd=='check_inventory' or cmd=='claim_all' then
        if limit[cmd] and now-limit[cmd]<150 then return end
        limit[cmd]=now
    end
    local ok,err=pcall(S.handle,p,cmd,args or {})
    if not ok then print('[KnoxQuest] Sync unavailable: '..tostring(err)) end
end)
