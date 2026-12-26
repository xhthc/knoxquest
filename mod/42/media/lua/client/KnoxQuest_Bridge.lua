require "ISUI/ISPanel"
require "KnoxQuest_Shared"

local KnoxQuestBridgeLua = {}
KnoxQuestBridgeLua.anchor = nil
KnoxQuestBridgeLua.wasOpen = false

local player, synced, parts, retry = nil, false, {}, 0

function KnoxQuestIntent(p,cmd,args)
    if isClient() then sendClientCommand(p,'KnoxQuest',cmd,args)
    elseif not isServer() and KnoxQuestServer then KnoxQuestServer.handle(p,cmd,args) end
end

function KnoxQuestReceive(module,cmd,args)
    if module~='KnoxQuest' or not args or not player then return end
    if cmd=='map_reveal' then
        WorldMapVisited.getInstance():setKnownInSquares(args.x,args.y,args.x2,args.y2)
    elseif cmd=='grant_recipe' then player:learnRecipe(args.id)
    elseif cmd=='grant_trait' then
        local trait=KnoxQuestShared.trait(player,args.id)
        if trait and not player:hasTrait(trait) then player:getCharacterTraits():add(trait) end
    elseif KnoxQuestBridge then
        if cmd=='sync_part' then parts[#parts+1]=args.data
        elseif cmd=='snapshot' and args.serverActive==true then
            synced=true
            parts[#parts+1]=args.data
            KnoxQuestBridge.receive(args.admin and 'admin_snapshot' or 'snapshot',table.concat(parts))
            parts={}
            if KnoxQuestBridge.isOverlayOpen() and isClient() then KnoxQuestIntent(player,'check_inventory',{}) end
        elseif synced and args.data then KnoxQuestBridge.receive(cmd,args.data) end
    end
end
Events.OnServerCommand.Add(KnoxQuestReceive)

local function disconnect()
    if KnoxQuestBridge and KnoxQuestBridge.disconnect then KnoxQuestBridge.disconnect() end
    player, synced, parts, retry = nil, false, {}, 0
end
Events.OnDisconnect.Add(disconnect)
Events.OnGameStart.Add(disconnect)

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
    local args={questId=fields[2]}
    if cmd=='submit_task' then args.taskId=fields[3] end
    if cmd=='claim_reward' then
        args.rewardId=fields[3]
        if fields[4] then args.choiceIndex=tonumber(fields[4]) end
    end
    KnoxQuestIntent(player,cmd,args)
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
            KnoxQuestIntent(player,'request_sync',{})
        end
        if synced then
            if isOpen and not KnoxQuestBridgeLua.wasOpen then KnoxQuestIntent(player,'check_inventory',{}) end
            for i=1,16 do
                local intent=bridge.pollIntent()
                if not intent then break end
                dispatch(intent)
            end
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
