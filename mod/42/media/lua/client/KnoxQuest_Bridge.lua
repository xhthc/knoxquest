require "ISUI/ISPanel"
require "KnoxQuest_Shared"

local KnoxQuestBridgeLua = {}
KnoxQuestBridgeLua.anchor = nil
KnoxQuestBridgeLua.wasOpen = false

local player, synced, parts, retry, folders = nil, false, {}, 0, nil
local resumeSpeed,drain

local function pauseBook()
    if isClient() or isServer() then resumeSpeed=nil; return end
    local bridge=KnoxQuestBridge
    if player and synced and bridge and bridge.pauseInSingleplayer and bridge.pauseInSingleplayer() and bridge.isOverlayOpen()
        and getSpecificPlayer(0)==player and not player:isDead() then
        if not resumeSpeed and getGameSpeed()>0 then
            resumeSpeed=getGameSpeed()
            setGameSpeed(0)
        elseif resumeSpeed and getGameSpeed()==0 then
            drain(bridge)
        end
    elseif resumeSpeed then
        if getGameSpeed()==0 then setGameSpeed(resumeSpeed) end
        resumeSpeed=nil
    end
end
Events.OnTickEvenPaused.Add(pauseBook)

function KnoxQuestIntent(p,cmd,args)
    if isClient() then sendClientCommand(p,'KnoxQuest',cmd,args)
    elseif not isServer() and KnoxQuestServer then KnoxQuestServer.handle(p,cmd,args) end
end

function KnoxQuestReceive(module,cmd,args)
    if module~='KnoxQuest' or not args or not player then return end
    if cmd=='track_loot' then KnoxQuestLootActive=args.enabled==true
    elseif cmd=='map_reveal' then
        WorldMapVisited.getInstance():setKnownInSquares(args.x,args.y,args.x2,args.y2)
    elseif KnoxQuestBridge then
        if cmd=='sync_part' then parts[#parts+1]=args.data
        elseif cmd=='snapshot' and args.serverActive==true then
            local first=not synced
            synced=true
            KnoxQuestLootActive=args.trackLoot==true
            parts[#parts+1]=args.data
            KnoxQuestBridge.receive(args.admin and 'admin_snapshot' or 'snapshot',table.concat(parts))
            parts={}
            if first and KnoxQuestBridge.isOverlayOpen() and isClient() then KnoxQuestIntent(player,'check_inventory',{}) end
        elseif synced and args.data then KnoxQuestBridge.receive(cmd,args.data) end
    end
end
Events.OnServerCommand.Add(KnoxQuestReceive)

local function disconnect()
    if KnoxQuestBridge and KnoxQuestBridge.disconnect then KnoxQuestBridge.disconnect() end
    player, synced, parts, retry, folders = nil, false, {}, 0, nil
    pauseBook()
    KnoxQuestLootActive=false
end
Events.OnDisconnect.Add(disconnect)
Events.OnGameStart.Add(disconnect)
Events.OnMainMenuEnter.Add(disconnect)

local function dispatch(raw)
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
    if cmd=='suppress_autoclaim' then return KnoxQuestIntent(player,cmd,{enabled=value=='true'}) end
    if cmd=='team_create' or cmd=='team_rename' then return KnoxQuestIntent(player,cmd,{name=value}) end
    if cmd=='team_color' then return KnoxQuestIntent(player,cmd,{color=value}) end
    if cmd=='team_invite' or cmd=='team_kick' then return KnoxQuestIntent(player,cmd,{target=value}) end
    if cmd=='team_accept' or cmd=='team_decline' then return KnoxQuestIntent(player,cmd,{teamId=value}) end
    if cmd=='select_title' then return KnoxQuestIntent(player,cmd,{title=value}) end
    if cmd=='claim_emergency_item' then return KnoxQuestIntent(player,cmd,{packId=fields[2],itemId=fields[3]}) end
    local args={questId=fields[2]}
    if cmd=='submit_task' then args.taskId=fields[3] end
    if cmd=='claim_reward' then
        args.rewardId=fields[3]
        if fields[4] then args.choiceIndex=tonumber(fields[4]) end
    end
    KnoxQuestIntent(player,cmd,args)
end

drain=function(bridge)
    for i=1,16 do
        local intent=bridge.pollIntent()
        if not intent then break end
        dispatch(intent)
    end
end

local function createAnchor()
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
            if isOpen and not KnoxQuestBridgeLua.wasOpen then KnoxQuestIntent(player,'check_inventory',{}) end
            drain(bridge)
        end
    end
    if isOpen == KnoxQuestBridgeLua.wasOpen then
        return
    end
    KnoxQuestBridgeLua.wasOpen = isOpen

    if isOpen then
        if not KnoxQuestBridgeLua.anchor then
            KnoxQuestBridgeLua.anchor = createAnchor()
        end
        KnoxQuestBridgeLua.anchor:setVisible(true)
        KnoxQuestBridgeLua.anchor:addToUIManager()
    else
        if KnoxQuestBridgeLua.anchor then
            KnoxQuestBridgeLua.anchor:setVisible(false)
            KnoxQuestBridgeLua.anchor:removeFromUIManager()
        end
    end
end

Events.OnTick.Add(onTick)
