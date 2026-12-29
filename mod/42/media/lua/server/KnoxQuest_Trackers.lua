if isClient() then return end
require "KnoxQuest_ServerNet"
local S,D,K=KnoxQuestServer,KnoxQuestData,KnoxQuestShared

local warned={}
local function safeKey(key,fn,...)
    local ok,result=pcall(fn,...)
    if ok then return result end
    local tag=key or fn
    if not warned[tag] then
        warned[tag]=true
        print('[KnoxQuest] Tracker skipped ('..tostring(tag)..'): '..tostring(result))
    end
end
local function safe(fn,...) return safeKey(nil,fn,...) end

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
    if t.type=='CRAFT' then
        if t.target and t.target~=target then return item[t.target] and S.matchesItem(t,t.target) end
        for name in pairs(item) do if S.matchesItem(t,name) then return true end end
        return S.matchesItem(t,nil)
    end
    if not S.matchesItem(t,item) then return false end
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
        if (not t.action or t.action==action)
            and (action~='SMOKE' or t.item or t.items or t.target==item)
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
                local vehicle=v:getScriptName()
                event(p,'DRIVE',nil,vehicle,nil,distance,nil,steps)
                for _,e in ipairs(index.DRIVE) do
                    local t=e.t
                    if t.action=='ARRIVE' and t.x and t.y and (not t.z or t.z==math.floor(p:getZ()))
                        and (x-t.x)^2+(y-t.y)^2<=(t.radius or 1)^2
                        and matchesTarget(t,vehicle) and inWindow(t.window) then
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
local sampled,pruneWater
Events.OnEnterVehicle.Add(function(p) safe(travel,p) end)
Events.OnTick.Add(function()
    local now=getTimestampMs()
    if sampled and now>=sampled and now-sampled<2000 then return end
    sampled=now
    eachPlayer(travel)
end)
Events.EveryOneMinute.Add(function()
    if pruneWater then safe(pruneWater) end
    eachPlayer(refresh)
end)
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

local MAX_SEEN=4096
local function markSeen(c,key)
    local tbl=c.group.seen
    if tbl[key] then return end
    if c.seenTable~=tbl then
        local n=0
        for _ in pairs(tbl) do n=n+1 end
        c.seenTable,c.seenCount=tbl,n
    end
    if c.seenCount>=MAX_SEEN then
        local drop=c.seenCount-math.floor(MAX_SEEN/2)+1
        local doomed={}
        for k in pairs(tbl) do
            doomed[#doomed+1]=k
            if #doomed>=drop then break end
        end
        for i=1,#doomed do tbl[doomed[i]]=nil end
        c.seenCount=c.seenCount-#doomed
    end
    tbl[key]=true
    c.seenCount=c.seenCount+1
end

local function owned(c,id,item)
    if item then
        local data=item:getModData()
        if data then data.KnoxQuestSeen=true end
    end
    local index=S.index(c)
    if index.LOOT or index.compost then markSeen(c,tostring(id)) end
    if c.sources then c.sources[id]=nil end
end

local function dropped(p,item,source)
    local container=source and source:getContainer() or item:getContainer()
    if not container or not container:isInCharacterInventory(p) then return end
    local c=S.context(p)
    if c then owned(c,item:getID(),item) end
end

-- MP transactions can arrive before the client witness. Placement and vehicle drops use separate actions.
Events.OnProcessTransaction.Add(function(action,p,item,source)
    if action=='dropOnFloor' and item then safe(dropped,p,item,source) end
end)

local function dropHook(class)
    local complete=class and class.complete
    if not complete then return end
    class.complete=function(a,...)
        if a.item then safe(dropped,a.character,a.item) end
        return complete(a,...)
    end
end

local function confirm(p,c,id)
    local src=c.sources[id]
    if not src then return end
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
    if not item then return end
    c.sources[id]=nil
    if item:getFullType()~=src.name then return end
    local tag=src.bin and 'KnoxQuestComposted' or 'KnoxQuestSeen'
    local key=(src.bin and 'compost:' or '')..tostring(id)
    local data=item:getModData()
    if (data and data[tag]) or c.group.seen[key] then return end
    if data then data[tag]=true end
    markSeen(c,key)
    if src.bin then event(p,'FARM','COMPOST',nil,src.name)
    else event(p,'LOOT',nil,src.name,src.name) end
end

function S.transfer(p,c,cmd,a)
    local ids=a.itemIds
    if ids==nil then ids={a.itemId} end
    if type(ids)~='table' then return end
    local count,last=0,0
    for i,id in pairs(ids) do
        if type(i)~='number' or i<1 or i>20 or i~=math.floor(i) or type(id)~='number'
            or id~=math.floor(id) or id< -2147483648 or id>2147483647 then return end
        count,last=count+1,math.max(last,i)
    end
    if count==0 or last~=count then return end
    local now=getTimestampMs()
    if isServer() then
        -- Source bursts must not exhaust the allowance for their own confirmations.
        if not c.transferAt or now<c.transferAt or now-c.transferAt>=1000 then
            c.transferAt,c.transferIds=now,{loot_source=0,loot=0}
        end
        c.transferIds[cmd]=c.transferIds[cmd]+count
        if c.transferIds[cmd]>128 then return end
    end
    c.sources=c.sources or {}
    local pending=0
    for id,src in pairs(c.sources) do
        if src.actor~=p or src.revision~=S.editor.revision or now<src.time or now-src.time>60000 then c.sources[id]=nil
        else pending=pending+1 end
    end
    if cmd=='loot' then
        for _,id in ipairs(ids) do confirm(p,c,id) end
        return
    end
    local index=S.index(c)
    local deposit=a.deposit==true
    local outbound=deposit or a.outbound==true
    if not outbound and not index.LOOT then return end
    if type(a.x)~='number' or type(a.y)~='number' or a.x~=math.floor(a.x) or a.y~=math.floor(a.y)
        or a.z~=math.floor(p:getZ()) or not ((a.x-p:getX())^2+(a.y-p:getY())^2<=16) then return end
    local sq=getCell():getGridSquare(a.x,a.y,a.z)
    if not sq then return end
    for _,id in ipairs(ids) do
        local item=p:getInventory():getItemById(id)
        if outbound then
            if item then owned(c,id,item) end
            if not deposit or not index.compost then item=nil end
        elseif item or c.group.seen[tostring(id)] then item=nil
        else
            item=atSource(sq,id)
            local data=item and item:getModData()
            if data and data.KnoxQuestSeen then item=nil end
        end
        if item and (pending<128 or c.sources[id]) then
            if not c.sources[id] then pending=pending+1 end
            c.sources[id]={name=item:getFullType(),bin=deposit and sq,revision=S.editor.revision,actor=p,time=now}
        end
    end
end

local function identities(list)
    local seen={}
    for i=0,list:size()-1 do seen[list:get(i)]=true end
    return seen
end
local function plantValue(a,action)
    local plant=SFarmingSystem.instance:getLuaObjectAt(a.plant.x,a.plant.y,a.plant.z)
    if not plant then return end
    if action=='FERTILIZE' then return plant.fertilizer+(plant.compost and 1 or 0) end
    return (plant.mildewLvl or 0)+(plant.slugsLvl or 0)+(plant.fliesLvl or 0)+(plant.aphidLvl or 0)
end
local function strength(board)
    if not board then return 0 end
    if board:isMetal() or board:isMetalBar() then return 1 end
    return board:getNumPlanks()
end
local function boards(square)
    local objects,n=square:getSpecialObjects(),0
    for i=0,objects:size()-1 do
        local obj=objects:get(i)
        if instanceof(obj,'IsoBarricade') then n=n+strength(obj) end
    end
    return n
end

local function before(a,kind,action,arg)
    if a.knoxQuestCounted then return end
    local c=S.context(a.character)
    if not c or not S.index(c)[kind] then return end
    if action=='ENTITY' then
        local script=a.objectInfo:getScript()
        a.knoxQuestBuild={target=script:getName(),barricade=script:getOnCreate()=='BuildRecipeCode.barricade.OnCreate'}
        return a.knoxQuestBuild
    end
    if action=='TILE' then
        local build=a.knoxQuestBuild
        if not build or build.placed then return end
        if build.barricade then return {square=arg,n=boards(arg)} end
        return {square=arg,seen=identities(arg:getObjects())}
    end
    if action=='BARRICADE' then return strength(a.item:getBarricadeForCharacter(a.character)) end
    if action=='LEGACY' then
        local floor=a.container:getType()=='floor' and a.container:getItems()
        return {actor=a.character,seen=floor and identities(floor)}
    end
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
        return plant and {plant=plant,level=plant.waterLvl}
    end
    if action=='SEED' or kind=='HARVEST' then
        local plant=SFarmingSystem.instance:getLuaObjectAt(a.plant.x,a.plant.y,a.plant.z)
        return plant and (action~='SEED' or plant.state=='plow') and plant
    end
    if action=='BUTCHER' then
        local data=a.body and a.body:getModData()
        if not data or not data.parts then return end
        return {target=data.AnimalType or a.body:getAnimalType(),size=a.character:getInventory():getItems():size(),
            index=not a.hook and a.body:getStaticMovingObjectIndex()}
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
    if action=='ENTITY' then
        a.knoxQuestBuild=nil
        if result==false or not prior.placed then return end
        action=prior.barricade and 'BARRICADE' or 'ENTITY'
        target=prior.target
    elseif action=='TILE' then
        if result==false then return end
        if prior.n then a.knoxQuestBuild.placed=boards(prior.square)>prior.n
        else
            local objects=prior.square:getObjects()
            for i=0,objects:size()-1 do
                if not prior.seen[objects:get(i)] then a.knoxQuestBuild.placed=true; break end
            end
        end
        return
    elseif action=='BARRICADE' then
        if not result or strength(a.item:getBarricadeForCharacter(p))<=prior then return end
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
    elseif action=='BUTCHER' then
        if p:getInventory():getItems():size()<=prior.size then return end
        if a.body:getModData().parts and not (prior.index and prior.index>=0 and a.body:getStaticMovingObjectIndex()<0) then return end
        a.knoxQuestCounted=true
        target=prior.target
    elseif kind=='ANIMAL' then
        if action=='PET' then a.knoxQuestCounted=true end
        target=prior
    elseif kind=='READ' or kind=='EAT' then
        if a.forceStopped or (kind=='EAT' and a.percentage<=0) then return end
        item=a.item:getFullType()
        if kind=='EAT' and a.item:hasTag(ItemTag.SMOKABLE) then action='SMOKE' end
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
        if a.knoxQuestCounted or plant~=prior.plant or plant.waterLvl<=prior.level then return end
        a.knoxQuestCounted=true
        target=plant.typeOfSeed
    elseif action=='SEED' then
        if prior.state=='plow' then return end
        target=a.typeOfSeed
    elseif kind=='HARVEST' then target=a.plant.typeOfSeed end
    event(p,kind,action,target,item)
end

local function hook(class,method,kind,action)
    if not class or not class[method] then return end
    local original=class[method]
    local tag=tostring(kind)..':'..tostring(action)
    class[method]=function(a,...)
        local prior=safeKey('before:'..tag,before,a,kind,action,...)
        local result=original(a,...)
        if prior then safeKey('after:'..tag,after,a,kind,action,prior,result) end
        return result
    end
end

local function waterHooks()
    local class=ISWaterPlantAction
    if not class or not SFarmingSystemCommands or not SFarmingSystemCommands.water then return end
    local watering,queued={},{}
    local function prune()
        local now=getTimestampMs()
        local online
        if isServer() then
            online={}
            local players=getOnlinePlayers()
            if players then
                for i=0,players:size()-1 do
                    local pl=players:get(i)
                    if pl then online[pl]=true end
                end
            end
        end
        for pl,entry in pairs(watering) do
            if not pl or pl:isDead() or (online and not online[pl])
                or (entry.knoxQuestWaterAt and (now<entry.knoxQuestWaterAt or now-entry.knoxQuestWaterAt>60000)) then
                watering[pl]=nil
            end
        end
        for pl,entry in pairs(queued) do
            if not pl or pl:isDead() or (online and not online[pl])
                or not entry.knoxQuestQueued or math.abs(now-entry.knoxQuestQueued)>1000 then
                queued[pl]=nil
            end
        end
    end
    local function bind(method,start)
        local original=class[method]
        class[method]=function(a,...)
            if start then
                prune()
                a.knoxQuestWaterAt=getTimestampMs()
                watering[a.character]=a
            elseif watering[a.character]==a then watering[a.character]=nil end
            if original then return original(a,...) end
        end
    end
    bind('start',true); bind('serverStart',true); bind('stop',false); bind('serverStop',false)
    pruneWater=prune
    local complete=class.complete
    class.complete=function(a)
        local p=a.character
        local active=watering[p]==a
        if active then watering[p]=nil end
        local result=complete(a)
        -- SP can enqueue the last use in update() and process it after complete().
        if active and not isServer() and result and (a.usesUsed or 0)>(a.knoxQuestWaterCalls or 0) then
            a.knoxQuestQueued=getTimestampMs()
            queued[p]=a
        end
        return result
    end
    local function matches(a,args)
        local sq=a and a.sq
        return sq and args and args.x==sq:getX() and args.y==sq:getY() and args.z==sq:getZ()
    end
    local water=SFarmingSystemCommands.water
    SFarmingSystemCommands.water=function(p,args)
        local a=queued[p]
        if a and math.abs(getTimestampMs()-a.knoxQuestQueued)>1000 then queued[p],a=nil,nil end
        if not matches(a,args) then a=watering[p] end
        if not matches(a,args) then return water(p,args) end
        a.knoxQuestWaterCalls=(a.knoxQuestWaterCalls or 0)+1
        if queued[p]==a and a.knoxQuestWaterCalls>=a.usesUsed then queued[p]=nil end
        local prior=safeKey('before:FARM:WATER',before,a,'FARM','WATER')
        local result=water(p,args)
        if prior then safeKey('after:FARM:WATER',after,a,'FARM','WATER',prior,true) end
        return result
    end
end

local function petHook()
    local anim=ISPetAnimal and ISPetAnimal.animEvent
    if not anim then return end
    ISPetAnimal.animEvent=function(a,name,...)
        local prior=name=='pettingFinished' and safeKey('before:ANIMAL:PET',before,a,'ANIMAL','PET')
        local result=anim(a,name,...)
        if prior and result~=false and not a.knoxQuestCounted then safeKey('after:ANIMAL:PET',after,a,'ANIMAL','PET',prior,true) end
        return result
    end
end

local function crafted(a,items,logic)
    local list=logic and logic:getRecipeData():getAllCreatedItems() or items.seen and a.container:getItems()
    if list then
        for i=0,list:size()-1 do
            local item=list:get(i)
            if not items.seen or not items.seen[item] then items[#items+1]=item end
        end
    end
    if not logic and #items==0 then return end
    local products={}
    for _,item in ipairs(items) do products[item:getFullType()]=true end
    local recipe=logic and a.craftRecipe:getName() or a.recipe:getOriginalname()
    a.knoxQuestCounted=true
    event(a.character,'CRAFT',nil,recipe,products)
end

local function handcraft()
    local perform=ISHandcraftAction and ISHandcraftAction.performRecipe
    if not perform then return end
    ISHandcraftAction.performRecipe=function(a,...)
        local logic,success=a.logic
        if not logic or not safe(before,a,'CRAFT') then return perform(a,...) end
        -- B42 complete() always returns true. Observe the one Java call and restore the receiver before it runs.
        local probe={}
        function probe:performCurrentRecipe()
            a.logic=logic
            success=logic:performCurrentRecipe()
            return success
        end
        -- Earlier wrappers may inspect the logic before delegating to vanilla.
        local function lookup(_,key)
            local method=logic[key]
            if type(method)~='function' then return method end
            local function forward(_,...) return method(logic,...) end
            return forward
        end
        a.logic=setmetatable(probe,{__index=lookup})
        local ok,result,trace=pcall(perform,a,...)
        if a.logic==probe then a.logic=logic end
        if not ok then error(result,trace) end
        if success==true and result~=false then safe(crafted,a,{},logic) end
        return result
    end
end

local function legacy()
    if not ISCraftAction or not Actions then return end
    local add,complete=Actions.addOrDropItem,ISCraftAction.complete
    local crafting
    Actions.addOrDropItem=function(p,item)
        local result=add(p,item)
        if crafting and crafting.actor==p then crafting[#crafting+1]=item end
        return result
    end
    ISCraftAction.complete=function(a,...)
        local outer,items=crafting,safe(before,a,'CRAFT','LEGACY')
        crafting=items
        local ok,result,trace=pcall(complete,a,...)
        crafting=outer
        if not ok then error(result,trace) end
        if items and result==true then safe(crafted,a,items) end
        return result
    end
end

local installed=false
local function install()
    if installed then return end
    installed=true
    dropHook(ISDropVehicleItemAction)
    dropHook(ISDropWorldItemAction)
    handcraft()
    hook(ISBuildIsoEntity,'create','BUILD','ENTITY')
    hook(ISBuildIsoEntity,'setInfo','BUILD','TILE')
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
    waterHooks()
    hook(ISHarvestPlantAction,'complete','HARVEST')
    hook(ISKillAnimal,'complete','ANIMAL','KILL')
    hook(ISKillAnimalInInventory,'complete','ANIMAL','KILL')
    hook(ISButcherAnimal,'complete','ANIMAL','BUTCHER')
    hook(ISRemoveMeatFromAnimal,'complete','ANIMAL','BUTCHER')
    hook(ISPetAnimal,'complete','ANIMAL','PET')
    petHook()
    hook(ISFeedAnimalFromHand,'complete','ANIMAL','FEED')
    hook(ISMilkAnimal,'milk','ANIMAL','MILK')
    hook(ISShearAnimal,isServer() and 'animEvent' or 'update','ANIMAL','SHEAR')
    legacy()
end
Events.OnGameStart.Add(install)
Events.OnServerStarted.Add(install)
Events.OnInitGlobalModData.Add(function() safe(S.loadCatalog) end)
