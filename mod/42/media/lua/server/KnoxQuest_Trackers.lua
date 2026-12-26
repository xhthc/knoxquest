if isClient() then return end
require "KnoxQuest_ServerNet"
local S,D,K=KnoxQuestServer,KnoxQuestData,KnoxQuestShared

local warned={}
local function safe(fn,...)
    local ok,result=pcall(fn,...)
    if ok then return result end
    if not warned[fn] then
        warned[fn]=true
        print('[KnoxQuest] Tracker skipped: '..tostring(result))
    end
end

local function inWindow(window)
    if not window then return true end
    local start,stop=string.match(window,'^(%d+)%-(%d+)$')
    start,stop=tonumber(start),tonumber(stop)
    if not start or start>=24 or not stop or stop>24 or start==stop then return false end
    local hour=getGameTime():getTimeOfDay()
    if start<stop then return hour>=start and hour<stop end
    return hour>=start or hour<stop
end

local function matchesTarget(t,target,item,action,crawler)
    if t.type=='BUILD' and t.targets then
        if not target then return false end
        local name=string.lower(target)
        for _,word in ipairs(t.targets) do
            if word~='' and string.find(name,string.lower(word),1,true) then return true end
        end
        return false
    end
    if t.type=='KILL' and t.target=='CRAWLER' then return crawler end
    return not t.target or t.target==target or t.target==item or t.target==action
end

local function event(p,kind,action,target,item,amount,crawler,steps)
    local c=S.context(p)
    if not c then return end
    local list=S.index(c)[kind]
    if not list then return end
    steps=steps or {}
    for _,e in ipairs(list) do
        local t=e.t
        if (not t.action or t.action==action) and S.matchesItem(t,item)
            and matchesTarget(t,target,item,action,crawler) and inWindow(t.window)
            and (not t.animalType or t.animalType==target) then
            S.advance(p,c,e.q,t,(c.progress[e.key] or 0)+(amount or 1),steps)
        end
    end
    if c.refresh then S.refresh(p,c,steps) end
end

-- A passive condition must not restart a repeatable quest on every timer expiry.
function S.condition(p,c,q,t,submitted,steps)
    if not submitted and S.duration(q) then return end
    if t.type=='SKILL' then
        local perk=Perks.FromString(t.perk)
        if perk and perk~=Perks.MAX and perk~=Perks.None then S.advance(p,c,q,t,p:getPerkLevel(perk),steps) end
    elseif t.type=='STAGE' then
        if c.group.stages[t.stage or t.target] then S.advance(p,c,q,t,K.target(t),steps) end
    elseif t.type=='SURVIVE' then
        S.advance(p,c,q,t,math.floor(p:getHoursSurvived()/(t.unit=='days' and 24 or 1)),steps)
    elseif t.type=='VISIT' and t.x and t.y and (not t.z or t.z==math.floor(p:getZ()))
        and (p:getX()-t.x)^2+(p:getY()-t.y)^2<=(t.radius or 1)^2 then S.advance(p,c,q,t,K.target(t),steps) end
end

function S.refresh(p,c,steps)
    steps=steps or {}
    repeat
        c.refresh=false
        local index=S.index(c)
        for _,kind in ipairs({'SKILL','STAGE','SURVIVE'}) do
            for _,e in ipairs(index[kind] or {}) do S.condition(p,c,e.q,e.t,false,steps) end
        end
    until not c.refresh
    local index=S.index(c)
    local track=index.LOOT~=nil or index.compost==true
    if track~=c.trackLoot then
        c.trackLoot=track
        S.send(p,'track_loot',{enabled=track})
    end
end

local function refresh(p)
    if not p or not instanceof(p,'IsoPlayer') then return end
    local c=S.context(p)
    if not c then return end
    if c.busy or c.refreshing then c.refresh=true; return end
    c.refreshing=true
    safe(S.refresh,p,c)
    c.refreshing=false
end
Events.AddXP.Add(function(p) safe(refresh,p) end)
Events.OnCreatePlayer.Add(function(_,p) safe(refresh,p) end)
Events.OnZombieDead.Add(function(zombie)
    local killer=zombie:getAttackedBy()
    if not killer or not instanceof(killer,'IsoPlayer') then return end
    local data=zombie:getModData()
    if data.KnoxQuestKill then return end
    data.KnoxQuestKill=true
    safe(event,killer,'KILL','KILL','ZOMBIE',nil,1,zombie.isCrawling and zombie:isCrawling())
end)

local function travel(p)
    local c=S.context(p)
    if not c then return end
    local steps={}
    if c.refresh then S.refresh(p,c,steps) end
    local index=S.index(c)
    if not index.VISIT and not index.DRIVE then c.last=nil; return end
    local x,y=p:getX(),p:getY()
    for _,e in ipairs(index.VISIT or {}) do S.condition(p,c,e.q,e.t,false,steps) end
    local v=index.DRIVE and p:getVehicle()
    local last,now=c.last,getTimestampMs()
    c.last=nil
    if v and v:getDriver()==p then
        c.last={x=x,y=y,vehicle=v,time=now}
        if last and last.vehicle==v and now>=last.time and now-last.time<=6000 then
            local distance=math.sqrt((x-last.x)^2+(y-last.y)^2)
            if distance>0 and distance<=(now-last.time)*0.1+2 then
                event(p,'DRIVE',nil,v:getScriptName(),nil,distance,nil,steps)
                for _,e in ipairs(index.DRIVE) do
                    local t=e.t
                    if t.action=='ARRIVE' and t.x and t.y and (not t.z or t.z==math.floor(p:getZ()))
                        and (x-t.x)^2+(y-t.y)^2<=(t.radius or 1)^2 then
                        S.advance(p,c,e.q,t,K.target(t),steps)
                    end
                end
            end
        end
    end
    if c.refresh then S.refresh(p,c,steps) end
end
local function eachPlayer(fn)
    if isServer() then
        local players=getOnlinePlayers()
        if players then for i=0,players:size()-1 do safe(fn,players:get(i)) end end
    else safe(fn,getPlayer()) end
end
local sampled
Events.OnEnterVehicle.Add(function(p) safe(travel,p) end)
Events.OnTick.Add(function()
    local now=getTimestampMs()
    if sampled and now>=sampled and now-sampled<2000 then return end
    sampled=now
    eachPlayer(travel)
end)
Events.EveryOneMinute.Add(function() eachPlayer(refresh) end)
Events.EveryDays.Add(function() eachPlayer(refresh) end)

-- Ordinary MP transfers bypass OnProcessTransaction. Witness the ID in a nearby world
-- container before the transaction, then resolve that same ID in the sender's inventory.
local function atSource(square,id)
    local floor=square:getWorldObjects()
    for i=0,floor:size()-1 do
        local item=floor:get(i):getItem()
        if item and item:getID()==id then return item end
    end
    for _,list in ipairs({square:getObjects(),square:getStaticMovingObjects()}) do
        for i=0,list:size()-1 do
            local obj=list:get(i)
            for j=0,obj:getContainerCount()-1 do
                local item=obj:getContainerByIndex(j):getItemById(id)
                if item then return item end
            end
        end
    end
    local vehicle=square:getVehicleContainer()
    if vehicle then
        for i=0,vehicle:getPartCount()-1 do
            local inv=vehicle:getPartByIndex(i):getItemContainer()
            local item=inv and inv:getItemById(id)
            if item then return item end
        end
    end
end

function S.source(p,c,a)
    local index=S.index(c)
    local deposit=a.deposit==true
    if (deposit and not index.compost) or (not deposit and not index.LOOT) or type(a.itemId)~='number' or type(a.x)~='number' or type(a.y)~='number'
        or a.z~=math.floor(p:getZ()) or not ((a.x-p:getX())^2+(a.y-p:getY())^2<=16) then return end
    local sq=getCell():getGridSquare(a.x,a.y,a.z)
    if not sq then return end
    local item
    if deposit then item=p:getInventory():getItemById(a.itemId)
    else item=atSource(sq,a.itemId) end
    if not item then return end
    local now=getTimestampMs()
    if not c.sources or now<c.sourceTime or now-c.sourceTime>60000 then c.sources={}; c.sourceTime=now end
    c.sources[a.itemId]={name=item:getFullType(),bin=deposit and sq,revision=S.editor.revision}
end

function S.loot(p,c,id)
    local src=c.sources and c.sources[id]
    local now=getTimestampMs()
    if not src or src.revision~=S.editor.revision or now<c.sourceTime or now-c.sourceTime>60000 then return end
    local item=p:getInventory():getItemById(id)
    if src.bin then
        if item or not S.index(c).compost or src.bin:getZ()~=math.floor(p:getZ())
            or (src.bin:getX()-p:getX())^2+(src.bin:getY()-p:getY())^2>16 then return end
        local list=src.bin:getObjects()
        for i=0,list:size()-1 do
            local obj=list:get(i)
            if instanceof(obj,'IsoCompost') then item=obj:getContainer():getItemById(id); if item then break end end
        end
    elseif not S.index(c).LOOT then return end
    if not item or item:getFullType()~=src.name then return end
    c.sources[id]=nil
    local key=(src.bin and 'compost:' or '')..tostring(id)
    if c.group.seen[key] then return end
    c.group.seen[key]=true
    if src.bin then event(p,'FARM','COMPOST',nil,src.name)
    else event(p,'LOOT',nil,src.name,src.name) end
end

local function history(a)
    return a.character:getPlayerCraftHistory():getCraftHistoryFor(a.craftRecipe:getName()):getCraftCount()
end
local function plantValue(a,action)
    local plant=SFarmingSystem.instance:getLuaObjectAt(a.plant.x,a.plant.y,a.plant.z)
    if not plant then return end
    if action=='FERTILIZE' then return plant.fertilizer+(plant.compost and 1 or 0) end
    return (plant.mildewLvl or 0)+(plant.slugsLvl or 0)+(plant.fliesLvl or 0)+(plant.aphidLvl or 0)
end
local function before(a,kind,action)
    if a.knoxQuestCounted then return end
    local c=S.context(a.character)
    if not c or not S.index(c)[kind] then return end
    if kind=='CRAFT' or action=='ENTITY' then return history(a) end
    if kind=='REPAIR' then return a.generator:getCondition() end
    if kind=='FISH' then return not a.fishInInv end
    if action=='MILK' then return a.animal:getData():getMilkQuantity() end
    if action=='SHEAR' then return a.animal:getData():getWoolQuantity() end
    if action=='PLOW' then
        local plant=SFarmingSystem.instance:getLuaObjectOnSquare(a.gridSquare)
        return not plant or plant.state~='plow'
    end
    if action=='CURE' or action=='FERTILIZE' then return plantValue(a,action) end
    if action=='WATER' then
        local plant=SFarmingSystem.instance:getLuaObjectOnSquare(a.sq)
        return plant and plant.waterLvl
    end
    if action=='SEED' or kind=='HARVEST' then
        local plant=SFarmingSystem.instance:getLuaObjectAt(a.plant.x,a.plant.y,a.plant.z)
        return plant and (action~='SEED' or plant.state=='plow') and plant
    end
    if kind=='ANIMAL' then
        local animal=a.animal or a.body or (a.animalItem and a.animalItem:getAnimal())
        return animal and animal:getAnimalType() or true
    end
    return true
end

local function after(a,kind,action,prior,result)
    local p=a.character
    local target,item
    if kind=='CRAFT' or action=='ENTITY' then
        if history(a)<=prior then return end
        target=a.craftRecipe:getName()
        if kind=='BUILD' then target=a.objectInfo:getScript():getName()
        elseif a.logic then
            local product=a.logic:getRecipeData():getFirstCreatedItem()
            item=product and product:getFullType()
        end
    elseif kind=='FISH' then
        if not a.fishInInv or not a.item:getModData().fishing_FishSize or a.item:getContainer()~=p:getInventory() then return end
        item=a.item:getFullType()
    elseif action=='MILK' or action=='SHEAR' then
        local data=a.animal:getData()
        local value=action=='MILK' and data:getMilkQuantity() or data:getWoolQuantity()
        if a.knoxQuestCounted or value>=prior then return end
        a.knoxQuestCounted=true
        target=a.animal:getAnimalType()
    elseif result~=true then return
    elseif kind=='REPAIR' then
        if a.generator:getCondition()<=prior then return end
        target='GENERATOR'
    elseif kind=='ANIMAL' then target=prior
    elseif kind=='READ' or kind=='EAT' then
        if a.forceStopped or (kind=='EAT' and a.percentage<=0) then return end
        item=a.item:getFullType()
    elseif kind=='HEAL' then
        if action~='DISINFECT' and not a.doIt then return end
        local used=a.item or a.alcohol
        item=used and used:getFullType()
    elseif action=='PLOW' then
        local plant=SFarmingSystem.instance:getLuaObjectOnSquare(a.gridSquare)
        if not plant or plant.state~='plow' then return end
    elseif action=='CURE' or action=='FERTILIZE' then
        local value=plantValue(a,action)
        if not value or (action=='CURE' and value>=prior) or (action=='FERTILIZE' and value<=prior) then return end
        target=a.plant.typeOfSeed
    elseif action=='WATER' then
        local plant=SFarmingSystem.instance:getLuaObjectOnSquare(a.sq)
        if not plant or plant.waterLvl<=prior then return end
        target=plant.typeOfSeed
    elseif action=='SEED' then
        if prior.state=='plow' then return end
        target=a.typeOfSeed
    elseif kind=='HARVEST' then target=a.plant.typeOfSeed
    elseif action=='BARRICADE' and not a.item:getBarricadeForCharacter(p) then return end
    event(p,kind,action,target,item)
end

local function hook(class,method,kind,action)
    if not class or not class[method] then return end
    local original=class[method]
    class[method]=function(a,...)
        local prior=safe(before,a,kind,action)
        local result=original(a,...)
        if prior then safe(after,a,kind,action,prior,result) end
        return result
    end
end

local function legacy()
    if not ISCraftAction or not Actions then return end
    local add,complete=Actions.addOrDropItem,ISCraftAction.complete
    local crafting,product
    Actions.addOrDropItem=function(p,item)
        local result=add(p,item)
        if crafting==p then product=item end
        return result
    end
    ISCraftAction.complete=function(a)
        local floor=a.container:getType()=='floor' and a.container:getItems()
        local size=floor and floor:size()
        crafting,product=a.character,nil
        local ok,result=pcall(complete,a)
        crafting=nil
        local made=product
        product=nil
        if not ok then error(result) end
        if floor and floor:size()>size then made=floor:get(floor:size()-1) end
        if made and result then safe(event,a.character,'CRAFT',nil,a.recipe:getOriginalname(),made:getFullType()) end
        return result
    end
end

local installed=false
local function install()
    if installed then return end
    installed=true
    hook(ISHandcraftAction,'performRecipe','CRAFT')
    hook(ISBuildIsoEntity,'create','BUILD','ENTITY')
    hook(ISBarricadeAction,'complete','BUILD','BARRICADE')
    hook(ISFixGenerator,'complete','REPAIR')
    hook(ISPickupFishAction,'PickupFishUpdate','FISH')
    hook(ISEatFoodAction,'complete','EAT')
    hook(ISReadABook,'complete','READ')
    hook(ISApplyBandage,'complete','HEAL','BANDAGE')
    hook(ISDisinfect,'complete','HEAL','DISINFECT')
    hook(ISStitch,'complete','HEAL','STITCH')
    hook(ISSeedActionNew,'complete','FARM','SEED')
    hook(ISPlowAction,'complete','FARM','PLOW')
    hook(ISFertilizeAction,'complete','FARM','FERTILIZE')
    hook(ISCurePlantAction,'complete','FARM','CURE')
    hook(ISWaterPlantAction,'complete','FARM','WATER')
    hook(ISHarvestPlantAction,'complete','HARVEST')
    hook(ISKillAnimal,'complete','ANIMAL','KILL')
    hook(ISKillAnimalInInventory,'complete','ANIMAL','KILL')
    hook(ISButcherAnimal,'complete','ANIMAL','BUTCHER')
    hook(ISPetAnimal,'complete','ANIMAL','PET')
    hook(ISFeedAnimalFromHand,'complete','ANIMAL','FEED')
    hook(ISMilkAnimal,'milk','ANIMAL','MILK')
    hook(ISShearAnimal,isServer() and 'animEvent' or 'update','ANIMAL','SHEAR')
    legacy()
end
Events.OnGameStart.Add(install)
Events.OnServerStarted.Add(install)
Events.OnInitGlobalModData.Add(function() safe(S.loadCatalog) end)
