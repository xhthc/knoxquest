require "ISUI/ISPanel"
require "KnoxQuest_Shared"
require "KnoxQuest_LootLookup"

local KnoxQuestBridgeLua = {}
KnoxQuestBridgeLua.anchor = nil
KnoxQuestBridgeLua.wasOpen = false

local player, synced, parts, retry, folders = nil, false, {}, 0, nil
local resumeSpeed,drain,upload,checkInventory,syncAnchor
local downloads={}
local receipts={}
local K=KnoxQuestShared
local sequence,wanted,attempts,checkAt=0,0,0,nil
local lootSeq=0

local lootRequests,lootRetry={},0
local function lookup(id)
    local spots=KnoxQuestLootLookup.find(id)
    if not spots then return nil end
    local lines={}
    for _,spot in ipairs(spots) do
        lines[#lines+1]=spot.key..'\t'..tostring(spot.weight)
    end
    return table.concat(lines,'\n')
end

-- Also runs in the menu and during a book pause. No game command or player required.
Events.OnPreUIDraw.Add(function()
    local bridge=KnoxQuestBridge
    if not bridge or not bridge.pollLoot then return end
    -- pollLoot also services Java's pending item names and recipes while tables load.
    if #lootRequests<64 then
        local request=bridge.pollLoot()
        if request then lootRequests[#lootRequests+1]=request end
    end
    local id=lootRequests[1]
    if id then
        local now=getTimestampMs()
        if now<lootRetry and now>=lootRetry-1000 then return end
        local ok,raw=pcall(lookup,id)
        if not ok then
            KnoxQuestLootLookup.reset()
            lootRetry=now+1000
        elseif raw then
            table.remove(lootRequests,1)
            bridge.receiveLoot(id,raw)
        end
    end
end)

local function pauseBook()
    if isClient() or isServer() then resumeSpeed=nil; return end
    local bridge=KnoxQuestBridge
    local isOpen=bridge and bridge.isOverlayOpen and bridge.isOverlayOpen()==true or false
    local live=player and synced and bridge and getSpecificPlayer(0)==player and not player:isDead()
    if live and isOpen then
        if bridge.pauseInSingleplayer and bridge.pauseInSingleplayer() then
            if not resumeSpeed and getGameSpeed and getGameSpeed()>0 then
                resumeSpeed=getGameSpeed()
                setGameSpeed(0)
            end
        elseif resumeSpeed then
            if getGameSpeed and getGameSpeed()==0 then setGameSpeed(resumeSpeed) end
            resumeSpeed=nil
        end
        if getGameSpeed and getGameSpeed()==0 then
            if checkInventory or not KnoxQuestBridgeLua.wasOpen then
                checkInventory=not KnoxQuestIntent(player,'check_inventory',{})
            end
            if syncAnchor then syncAnchor(true) end
            drain(bridge)
        end
    else
        if resumeSpeed then
            if getGameSpeed and getGameSpeed()==0 then setGameSpeed(resumeSpeed) end
            resumeSpeed=nil
        end
        if not isOpen and KnoxQuestBridgeLua.wasOpen and getGameSpeed and getGameSpeed()==0 and syncAnchor then
            syncAnchor(false)
        end
    end
end
Events.OnTickEvenPaused.Add(pauseBook)

local function send(p,cmd,args)
    if isClient() then sendClientCommand(p,'KnoxQuest',cmd,args)
    elseif not isServer() and KnoxQuestServer then KnoxQuestServer.handle(p,cmd,args) end
end

-- Direct tracker and context-menu actions originate now. Queued Java intents carry their own revision.
function KnoxQuestIntent(p,cmd,args)
    local bridge=KnoxQuestBridge
    local revision=bridge and bridge.installedRevision and tonumber(bridge.installedRevision()) or -1
    if revision<0 and cmd~='request_sync' then return false end
    args.revision=math.max(0,revision)
    send(p,cmd,args)
    return true
end

local function deliver(part)
    local prefix=part.id..':'..part.revision..':'
    if part.cmd=='editor_draft' then prefix=prefix..part.transfer..':' end
    downloads[part.transfer]=nil
    KnoxQuestBridge.receive(part.cmd,prefix..table.concat(part.chunks))
end

local function watch(revision)
    if revision>wanted then
        wanted,attempts,checkAt=revision,0,getTimestampMs()+30000
    end
end

-- The final packet may precede the numbered progress fragments. Keep only the newest snapshot.
local function snapshot(cmd,args)
    local rev=args.revision or 0
    if rev<wanted or type(args.data)~='string' then return end
    local serial=args.sequence or sequence+1
    if serial<=sequence or serial<(parts.serial or 0) then return end
    watch(rev)
    if serial~=parts.serial then parts={serial=serial,n=0} end
    local index=args.part or parts.n+1
    if parts[index] then return end
    parts[index]=args.data
    parts.n=parts.n+1
    if cmd=='snapshot' and args.serverActive==true then
        parts.last=index
        parts.header={admin=args.admin,canEdit=args.canEdit,trackLoot=args.trackLoot,revision=rev,publicationCount=args.publicationCount}
    end
    if parts.n~=parts.last or parts.overflow then
        checkAt=checkAt or getTimestampMs()+30000
        return
    end
    local header=parts.header
    header.updates=parts.updates
    header.data=table.concat(parts,'',1,parts.last)
    sequence,parts=serial,{}
    return header
end

function KnoxQuestReceive(module,cmd,args,recipient)
    if module~='KnoxQuest' or not args or not player then return end
    local base=args.afterSnapshot
    if base then
        if base<sequence or base<(parts.serial or 0) then return end
        if base>sequence then
            if base~=parts.serial then parts={serial=base,n=0} end
            parts.updates=parts.updates or {}
            if #parts.updates<1024 then parts.updates[#parts.updates+1]={cmd=cmd,args=args}
            else parts.overflow=true end
            checkAt=checkAt or getTimestampMs()+30000
            return
        end
    end
    if cmd=='track_loot' then
        if args.deltaSeq then
            if args.deltaSeq<=lootSeq then return end
            lootSeq=args.deltaSeq
        end
        KnoxQuestLootActive=args.enabled==true
    elseif cmd=='map_reveal' then
        WorldMapVisited.getInstance():setKnownInSquares(args.x,args.y,args.x2,args.y2)
    elseif KnoxQuestBridge then
        if cmd=='sync_part' or cmd=='snapshot' then
            args=snapshot(cmd,args)
            if not args then return end
            local first=not synced
            synced=true
            lootSeq=0
            KnoxQuestLootActive=args.trackLoot==true
            KnoxQuestBridge.receive(args.admin and 'admin_snapshot' or 'snapshot',args.data)
            for _,update in ipairs(args.updates or {}) do KnoxQuestReceive(module,update.cmd,update.args) end
            for _,data in ipairs(receipts) do KnoxQuestBridge.receive('reward_delivered',data) end
            receipts={}
            KnoxQuestBridge.receive('editor_access',tostring(args.canEdit==true)..':'..tostring(args.revision or 0)..':'..tostring(args.publicationCount or 0))
            if upload and not args.canEdit then
                if upload.cmd=='editor_save_draft' then KnoxQuestBridge.receive('editor_save_error',upload.transfer..':denied') end
                upload=nil
            end
            if first then
                for _,part in pairs(downloads) do if part.received==part.total then deliver(part) end end
            end
            if first and isClient() then checkInventory=true end
        elseif args.deltaSeq and args.data then
            KnoxQuestBridge.receive('delta',tostring(args.deltaSeq)..':'..cmd..':'..args.data)
        elseif cmd=='reward_delivered' then
            if (not recipient or recipient==player) and type(args.data)=='string' then
                if synced then KnoxQuestBridge.receive(cmd,args.data)
                else receipts[#receipts+1]=args.data end
            end
        elseif cmd=='editor_draft' or cmd=='pack_published' then
            if type(args.transfer)~='string' or not synced and cmd=='editor_draft' then return end
            local now=getTimestampMs()
            for key,part in pairs(downloads) do if now-part.start>30000 then downloads[key]=nil end end
            local part,done=K.packPart(downloads[args.transfer],cmd,args)
            if part and cmd=='pack_published' then watch(part.revision) end
            downloads[args.transfer]=part
            if done and synced then deliver(part) end
        elseif synced and args.data then
            if cmd=='editor_save_error' and upload and string.find(args.data,upload.transfer..':',1,true)==1 then upload=nil end
            KnoxQuestBridge.receive(cmd,args.data)
        end
    end
end
Events.OnServerCommand.Add(KnoxQuestReceive)

local function disconnect()
    lootRequests,lootRetry={},0
    if KnoxQuestLootLookup then KnoxQuestLootLookup.reset() end
    if KnoxQuestBridge and KnoxQuestBridge.disconnect then KnoxQuestBridge.disconnect() end
    player, synced, parts, retry, folders = nil, false, {}, 0, nil
    sequence,wanted,attempts,checkAt=0,0,0,nil
    lootSeq=0
    checkInventory=nil
    upload,downloads=nil,{}
    receipts={}
    pauseBook()
    KnoxQuestLootActive=false
end
Events.OnDisconnect.Add(disconnect)
Events.OnGameStart.Add(function()
    disconnect()
    if not KnoxQuestBridge then print('[KnoxQuest] Bridge unavailable') end
end)
Events.OnMainMenuEnter.Add(disconnect)

local function editorIntent(cmd,value,revision)
    if cmd~='editor_save_draft' and cmd~='editor_validate' then
        return send(player,cmd,{value=value,revision=revision})
    end
    local save=cmd=='editor_save_draft'
    local header=save and '^([^:]*):([^:]*):([^:]+):' or '^([^:]*):([^:]*):'
    local _,last,id,base,transfer=string.find(value,header)
    local chunks=last and K.packId(id) and string.match(base,'^[0-9]+$') and K.packChunks(string.sub(value,last+1))
    if not chunks or save and not K.transferId(transfer) then
        local message='invalid pack size or header'
        if save and K.transferId(transfer) then return KnoxQuestBridge.receive('editor_save_error',transfer..':'..message) end
        return KnoxQuestBridge.receive('editor_result',message)
    end
    upload={cmd=cmd,id=id,revision=tonumber(base),chunks=chunks,transfer=transfer or getRandomUUID(),part=1}
end

local function dispatch(raw)
    local revision=0
    if string.sub(raw,1,4)=='rev:' then
        local _,last,rev=string.find(raw,'^rev:([0-9]+):')
        if not last or last==#raw then return end
        raw,revision=string.sub(raw,last+1),tonumber(rev)
    end
    if string.sub(raw,1,7)=='editor_' then
        local cmd=string.match(raw,'^([^:]+)')
        return editorIntent(cmd,string.sub(raw,#cmd+2),revision)
    end
    local fields={}
    for word in string.gmatch(raw,'[^:]+') do fields[#fields+1]=word end
    local cmd=fields[1]
    if cmd=='map' then
        if ISWorldMap and ISWorldMap.IsAllowed() then
            KnoxQuestBridge.requestClose()
            ISWorldMap.ShowWorldMap(player:getPlayerNum(),tonumber(fields[2]),tonumber(fields[3]),16)
        end
        return
    end
    local value=string.sub(raw,#cmd+2)
    local args={revision=revision}
    if cmd=='request_sync' then
        local installed=KnoxQuestBridge and KnoxQuestBridge.installedRevision and tonumber(KnoxQuestBridge.installedRevision()) or -1
        if installed>=0 then args.haveRevision=installed end
        if installed<wanted then args.needPacks=true end
    elseif cmd=='suppress_autoclaim' then args.enabled=value=='true'
    elseif cmd=='team_create' or cmd=='team_rename' then args.name=value
    elseif cmd=='team_color' then args.color=value
    elseif cmd=='team_invite' or cmd=='team_kick' then args.target=value
    elseif cmd=='team_accept' or cmd=='team_decline' then args.teamId=value
    elseif cmd=='select_title' then args.title=value
    elseif cmd=='claim_emergency_item' then args.packId,args.itemId=fields[2],fields[3]
    elseif cmd=='claim_all' and value~='' then args.excludePacks=value
    elseif cmd=='open_crate' then args.itemId=tonumber(value)
    else args.questId=fields[2] end
    if cmd=='submit_task' then args.taskId=fields[3]
    elseif cmd=='claim_reward' then
        args.rewardId=fields[3]
        if fields[4] then args.choiceIndex=tonumber(fields[4]) end
    end
    send(player,cmd,args)
end

-- Leave headroom under the server's 64 commands/sec, including inventory and tracker traffic.
local sendAfter=0
local function flushUpload()
    local now=getTimestampMs()
    if isClient() then
        if now<sendAfter and now>=sendAfter-100 then return end
        sendAfter=now+100
    end
    local u=upload
    local last=isClient() and math.min(#u.chunks,u.part+3) or #u.chunks
    for i=u.part,last do
        send(player,u.cmd,{packId=u.id,baseRevision=u.revision,transfer=u.transfer,part=i,total=#u.chunks,data=u.chunks[i]})
        if upload~=u then return end
    end
    u.part=last+1
    if last==#u.chunks then upload=nil end
end

drain=function(bridge)
    if upload then flushUpload(); if upload then return end end
    for i=1,16 do
        local intent=bridge.pollIntent()
        if not intent then break end
        dispatch(intent)
        if upload then flushUpload(); if upload then return end end
    end
end

local function createAnchor()
    if not ISPanel then return nil end
    local panel = ISPanel:new(0, 0, 1, 1)
    panel:initialise()
    panel:instantiate()
    -- Recognized by Viewpoint GamePopups.TYPES without touching Viewpoint.jar
    panel.Type = "ISLiteratureUI"
    panel.background = false
    panel.borderColor = { r = 0, g = 0, b = 0, a = 0 }
    panel.backgroundColor = { r = 0, g = 0, b = 0, a = 0 }
    panel.moveWithMouse = false
    panel.prerender = function() end
    panel.render = function() end
    return panel
end

syncAnchor=function(isOpen)
    if isOpen == KnoxQuestBridgeLua.wasOpen then
        return
    end
    KnoxQuestBridgeLua.wasOpen = isOpen

    if isOpen then
        if not KnoxQuestBridgeLua.anchor then
            KnoxQuestBridgeLua.anchor = createAnchor()
        end
        if KnoxQuestBridgeLua.anchor then
            KnoxQuestBridgeLua.anchor:setVisible(true)
            KnoxQuestBridgeLua.anchor:addToUIManager()
        end
    else
        if KnoxQuestBridgeLua.anchor then
            KnoxQuestBridgeLua.anchor:setVisible(false)
            KnoxQuestBridgeLua.anchor:removeFromUIManager()
        end
    end
end

local function onTick()
    local bridge = KnoxQuestBridge
    if not bridge or not bridge.pollIntent then return end
    local p=getSpecificPlayer(0)
    if p and p:isDead() then p=nil end
    if p~=player then disconnect(); player=p end
    local isOpen = bridge.isOverlayOpen() == true
    if player then
        if not synced and (retry==0 or (isOpen and getTimestampMs()>=retry)) then
            retry=getTimestampMs()+5000
            parts={}
            folders=folders or (bridge.packFolders and bridge.packFolders()) or ''
            KnoxQuestIntent(player,'request_sync',{packs=folders,suppressAllAutoclaim=bridge.suppressAllAutoclaim and bridge.suppressAllAutoclaim()})
        end
        if synced then
            if checkAt and not upload and getTimestampMs()>=checkAt then
                local installed=bridge.installedRevision and tonumber(bridge.installedRevision()) or 0
                if not parts.serial and installed>=wanted then attempts,checkAt=0,nil
                elseif attempts<3 then
                    attempts,checkAt=attempts+1,getTimestampMs()+30000
                    KnoxQuestIntent(player,'request_sync',{haveRevision=installed>=0 and installed or nil,needPacks=installed<wanted})
                else checkAt=nil end
            end
            if isOpen and (checkInventory or not KnoxQuestBridgeLua.wasOpen) then
                checkInventory=not KnoxQuestIntent(player,'check_inventory',{})
            end
            drain(bridge)
        end
    end
    syncAnchor(isOpen)
end

Events.OnTick.Add(onTick)
