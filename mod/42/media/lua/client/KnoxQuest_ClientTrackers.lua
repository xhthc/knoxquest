-- B42 calls checkQueueList before creating an MP transaction and before SP transfers.
local function witness(a)
    local group=a.queueList[1]
    if not group or not a.destContainer:isInCharacterInventory(a.character)
        or a.srcContainer:isInCharacterInventory(a.character) then return end
    local ids={}
    for _,item in ipairs(group.items) do
        local world=item:getWorldItem()
        local square=world and world:getSquare() or a.srcContainer:getSourceGrid()
        if square then
            ids[#ids+1]=item:getID()
            KnoxQuestIntent(a.character,'loot_source',{itemId=item:getID(),x=square:getX(),y=square:getY(),z=square:getZ()})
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
