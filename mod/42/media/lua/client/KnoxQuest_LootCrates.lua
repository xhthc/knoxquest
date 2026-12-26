local function open(p,id)
    KnoxQuestIntent(p,'open_crate',{itemId=id})
end

Events.OnFillInventoryObjectContextMenu.Add(function(index,context,items)
    local player=getSpecificPlayer(index)
    for _,item in ipairs(ISInventoryPane.getActualItems(items)) do
        if item:getModData().KnoxQuestTable and item:getContainer() and item:getContainer():isInCharacterInventory(player) then
            context:addOption(getText('IGUI_KnoxQuest_OpenCrate'),player,open,item:getID())
            break
        end
    end
end)
