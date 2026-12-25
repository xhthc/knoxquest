-- KnoxQuest Phase 1 Client Bridge (Pure 7-bit ASCII, Kahlua / Lua 5.1 safe)
-- Coordinates Viewpoint 0.1.7.2 first-person cursor unlock via a lightweight invisible
-- UIManager popup anchor (Type = "ISLiteratureUI" in Viewpoint GamePopups.TYPES).
-- Zero inventory scans, zero Viewpoint.jar mutation, safely no-ops if Java client is absent.

require "ISUI/ISPanel"

local KnoxQuestBridgeLua = {}
KnoxQuestBridgeLua.anchor = nil
KnoxQuestBridgeLua.wasOpen = false

local function getJavaBridge()
    return _G.KnoxQuestBridge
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
    local bridge = getJavaBridge()
    if not bridge or not bridge.isOverlayOpen then
        return
    end

    local isOpen = bridge.isOverlayOpen() == true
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
