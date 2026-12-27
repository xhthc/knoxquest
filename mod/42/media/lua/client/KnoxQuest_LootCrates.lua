local function reachable(player,square)
    local origin=player:getCurrentSquare()
    return origin and square and origin:canReachTo(square)
        and (not isClient() or SafeHouse.isSafehouseAllowLoot(square,player))
end

local function open(p,args)
    KnoxQuestIntent(p,'open_crate',args)
end

local function add(context,player,item,square)
    if not KnoxQuestShared.canRemove(player,item) then
        local option=context:addOptionOnTop(getText('IGUI_KnoxQuest_EmptyCrate'),player,nil)
        option.notAvailable=true
        return
    end
    local args={itemId=item:getID()}
    if square then args.x,args.y,args.z=square:getX(),square:getY(),square:getZ() end
    context:addOptionOnTop(getText('IGUI_KnoxQuest_OpenCrate'),player,open,args)
end

Events.OnFillInventoryObjectContextMenu.Add(function(index,context,items)
    local player=getSpecificPlayer(index)
    if not player then return end
    for _,item in ipairs(ISInventoryPane.getActualItems(items)) do
        if item:getModData().KnoxQuestTable then
            local inv=item:getContainer()
            if inv and inv:isInCharacterInventory(player) then return add(context,player,item) end
            local world=item:getWorldItem()
            local parent=inv and inv:getOutermostContainer():getParent()
            local square=world and world:getSquare() or parent and parent:getSquare()
            if reachable(player,square) and (world or (not instanceof(parent,'IsoThumpable') or not parent:isLockedToCharacter(player))) then
                return add(context,player,item,square)
            end
        end
    end
end)

Events.OnFillWorldObjectContextMenu.Add(function(index,context,objects,test)
    local player=getSpecificPlayer(index)
    if not player then return end
    for _,object in ipairs(objects) do
        local square=object:getSquare()
        if reachable(player,square) then
            local floor=square:getWorldObjects()
            for i=0,floor:size()-1 do
                local item=floor:get(i):getItem()
                if item and item:getModData().KnoxQuestTable then
                    if test then return ISWorldObjectContextMenu.setTest() end
                    return add(context,player,item,square)
                end
            end
        end
    end
end)
