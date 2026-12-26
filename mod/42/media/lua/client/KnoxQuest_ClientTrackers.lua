-- B42 calls checkQueueList before creating an MP transaction and before SP transfers.
local function witness(a)
    local group=a.queueList[1]
    if not group then return end
    local deposit=a.srcContainer:isInCharacterInventory(a.character)
    if deposit then
        if not instanceof(a.destContainer:getParent(),'IsoCompost') then return end
    elseif not a.destContainer:isInCharacterInventory(a.character) then return end
    local ids={}
    for _,item in ipairs(group.items) do
        local square
        if deposit then square=a.destContainer:getSourceGrid()
        else
            local world=item:getWorldItem()
            square=world and world:getSquare() or a.srcContainer:getSourceGrid()
        end
        if square then
            ids[#ids+1]=item:getID()
            KnoxQuestIntent(a.character,'loot_source',{itemId=item:getID(),x=square:getX(),y=square:getY(),z=square:getZ(),deposit=deposit})
        end
    end
    a.knoxQuestLoot=ids
end

Events.OnGameStart.Add(function()
    local class=ISInventoryTransferAction
    if not class or class.knoxQuestHook then return end
    local check,perform=class.checkQueueList,class.perform
    if not check or not perform then return end
    class.knoxQuestHook=true
    class.checkQueueList=function(a)
        local result=check(a)
        if KnoxQuestLootActive then pcall(witness,a) end
        return result
    end
    class.perform=function(a)
        local ids=a.knoxQuestLoot
        a.knoxQuestLoot=nil
        local result=perform(a)
        if not isClient() then ids=a.knoxQuestLoot; a.knoxQuestLoot=nil end
        if ids then
            for _,id in ipairs(ids) do pcall(KnoxQuestIntent,a.character,'loot',{itemId=id}) end
        end
        return result
    end
end)
