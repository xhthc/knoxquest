-- B42 calls checkQueueList before creating an MP transaction and before SP transfers.
local function witness(a)
    local group=a.queueList[1]
    if not group then return end
    local outbound=a.srcContainer:isInCharacterInventory(a.character)
    if not outbound and not KnoxQuestLootActive then return end
    if outbound==a.destContainer:isInCharacterInventory(a.character) then return end
    local parent=outbound and a.destContainer:getParent()
    local deposit=KnoxQuestLootActive and parent and instanceof(parent,'IsoCompost') or false
    local ids,batches={},{}
    for _,item in ipairs(group.items) do
        if #ids>=20 then break end
        local square
        if outbound then square=a.destContainer:getSourceGrid() or a.character:getCurrentSquare()
        else
            local world=item:getWorldItem()
            square=world and world:getSquare() or a.srcContainer:getSourceGrid()
        end
        if square then
            local id=item:getID()
            ids[#ids+1]=id
            local batch=batches[square] or {}
            batch[#batch+1]=id
            batches[square]=batch
        end
    end
    for square,batch in pairs(batches) do
        KnoxQuestIntent(a.character,'loot_source',{itemIds=batch,x=square:getX(),y=square:getY(),z=square:getZ(),
            deposit=deposit,outbound=outbound})
    end
    if #ids>0 and (not outbound or deposit) then a.knoxQuestLoot=ids end
end

local warned={}
local function safeCall(tag,fn,...)
    local ok,res=pcall(fn,...)
    if ok then return res end
    if not warned[tag] then
        warned[tag]=true
        print('[KnoxQuest] Client tracker skipped ('..tag..'): '..tostring(res))
    end
end

Events.OnGameStart.Add(function()
    local class=ISInventoryTransferAction
    if not class or class.knoxQuestHook then return end
    local check,perform=class.checkQueueList,class.perform
    if not check or not perform then return end
    class.knoxQuestHook=true
    class.checkQueueList=function(a)
        local result=check(a)
        safeCall('witness',witness,a)
        return result
    end
    class.perform=function(a)
        local ids=a.knoxQuestLoot
        a.knoxQuestLoot=nil
        local result=perform(a)
        if not isClient() then ids=a.knoxQuestLoot; a.knoxQuestLoot=nil end
        if ids then safeCall('loot',KnoxQuestIntent,a.character,'loot',{itemIds=ids}) end
        return result
    end
end)
