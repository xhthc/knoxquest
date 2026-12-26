-- In-memory B42 boundary. The harness loads the shipped Lua and JSON.
local mp, saved, packets = true, {}, {}
function isClient() return false end
function isServer() return mp end
local time=100000
function getTimestampMs() return time end
function ZombRand(n) return 0 end
function require() end
function instanceof(o, name) return o.class == name end
Events = setmetatable({}, { __index = function(t, k)
    local event = {}
    event.Add = function(fn) event.fire = fn end
    t[k] = event
    return event
end })
ModData = {getOrCreate = function(key) assert(key == "KnoxQuest_State"); return saved end}
function sendServerCommand(p, cmd, event, args)
    assert(cmd == "KnoxQuest")
    packets[event] = args
end
local function list(t)
    function t:size() return #self end
    function t:get(i) return self[i+1] end
    return t
end
function getActivatedMods() return list({"KnoxQuest"}) end
function getModFileReader(mod, path)
    assert(mod == "KnoxQuest")
    local data = files[path]
    if not data then return end
    return {readLine=function() local s=data; data=nil; return s end, close=function() end}
end
function listFilesInModDirectory(mod, path)
    local names = list({})
    for key in pairs(files) do
        local name = string.match(key, "^" .. path .. "/([^/]+%.json)$")
        if name then names[#names+1] = name end
    end
    return names
end
local serial = 0
function instanceItem(name)
    serial = serial + 1
    local i = {name=name, id=serial, data={}}
    function i:getFullType() return self.name end
    function i:getID() return self.id end
    function i:getContainer() return self.owner end
    function i:getFluidContainer() return self.fluid end
    function i:getModData() return self.data end
    return i
end
function sendRemoveItemFromContainer(inv, i) assert(not i.owner) end
Actions = {addOrDropItem=function(p, item) p:getInventory():AddItem(item) end}
Perks = {FromString=function(s) return s end}
function addXpNoMultiplier(p,perk,n) p:AddXP(perk,n,false,false) end
local function player(name)
    local inv = {items=list({})}
    function inv:getItems() return self.items end
    function inv:contains(i) return i.owner==self end
    function inv:AddItem(i) self.items[#self.items+1]=i; i.owner=self; return i end
    function inv:Remove(i)
        for n=1,#self.items do if self.items[n]==i then table.remove(self.items,n); i.owner=nil; return end end
        error("missing item")
    end
    function inv:getItemById(id) for _,i in ipairs(self.items) do if i.id==id then return i end end end
    function inv:isInCharacterInventory(p) return p:getInventory()==self end
    local p={class="IsoPlayer", xp=0}
    function p:getInventory() return inv end
    function p:getUsername() return name end
    function p:getPlayerNum() return self.slot or name end
    function p:isDead() return false end
    function p:getRole() return nil end
    function p:getCurrentSquare() return {} end
    function p:getXp() return self end
    function p:AddXP(perk,n,_,boost) assert(not boost); self.xp=self.xp+n end
    function p:getXP() return self.xp end
    function p:getPerkLevel() return self.level or 0 end
    function p:getHoursSurvived() return 0 end
    return p
end
local function load(name) loadModule("media/lua/"..name..".lua")() end
load("shared/KnoxQuest_Shared")
load("shared/KnoxQuest_Data")
KnoxQuestData.load()
assert(#KnoxQuestData.order==22 and KnoxQuestData.quests.triage.tasks[3].optional)
local K=KnoxQuestShared
assert(K.json('{"k":["a\\nb",false,-2.5]}').k[1]=='a\nb')
assert(K.weighted(KnoxQuestData.tables.starter_crate.entries,0.4).count==2)
assert(K.weighted(KnoxQuestData.tables.starter_crate.entries,0.75).item=='Base.Battery')
assert(not K.unlocked(KnoxQuestData.quests.joinery,{bench=true}))
load("server/KnoxQuest_ServerState")
load("server/KnoxQuest_ServerNet")
local p=player("tester")
local function command(cmd,q,t,r,c)
    return KnoxQuestServer.handle(p,cmd,{questId=q,taskId=t,rewardId=r,choiceIndex=c,admin=true,username="other"})
end
command("request_sync")
assert(packets.snapshot.serverActive and saved.tester and not saved.other)
local state,inv=saved.tester,p:getInventory()
command("dev_complete","ex_tools")
command("submit_task","triage","t0")
assert(not state.done.ex_tools and not state.progress["triage:t0"])
command("submit_task","ex_welcome","t_read_intro")
assert(state.done.ex_welcome and packets.quest_completed)
command("claim_reward","ex_welcome",nil,"r0")
command("claim_reward","ex_welcome",nil,"r0")
assert(#inv.items==2 and packets.reward_claimed)
command("reset_progress")
assert(saved.tester==state and state.done.ex_welcome)
command("submit_task","triage","t0")
command("submit_task","triage","t1")
local reward=KnoxQuestData.quests.triage.rewards[1].id
for _,i in ipairs({0,-1,1.5,4,"1"}) do command("claim_reward","triage",nil,reward,i) end
assert(#inv.items==2 and not state.claims["triage:"..reward])
inv:Remove(inv.items[1])
command("submit_task","clean","t0")
assert(#inv.items==1 and not state.progress["clean:t0"])
command("claim_reward","triage",nil,reward,1)
command("submit_task","clean","t0")
assert(#inv.items==2 and state.progress["clean:t0"]==2)
command("submit_task","bench","t0")
assert(#inv.items==12 and inv.items[12].name=="Base.Nails")
command("claim_all")
command("claim_all")
assert(#inv.items==14 and state.claims['clean:r0'] and state.claims['ex_welcome:r1'])
p=player("tester")
command("request_sync")
command("claim_reward","ex_welcome",nil,"r0")
assert(saved.tester.done.ex_welcome and #p:getInventory().items==0)
mp=false
command("dev_complete","ex_water")
command("claim_reward","ex_water",nil,"r0")
assert(p.xp==100)
command('dev_complete','ex_tools')
command('dev_complete','ex_first_shelter')
command('claim_reward','ex_first_shelter',nil,'r0')
local pack=p:getInventory().items
local crate=pack[1]
assert(crate.name=='KnoxQuest.LootCrate' and crate.data.KnoxQuestTable=='starter_crate')
local forged=p:getInventory():AddItem(instanceItem(crate.name))
forged.data.KnoxQuestTable=crate.data.KnoxQuestTable
for _,item in ipairs({forged,crate,crate}) do KnoxQuestServer.handle(p,'open_crate',{itemId=item.id}) end
assert(#pack==3 and pack[1]==forged and pack[2].name=='Base.TinnedBeans')
local user=player('fluid')
local bottle=user:getInventory():AddItem(instanceItem('Base.WaterBottle'))
local fluid={amount=0.5}
function fluid:getPrimaryFluid() return self end
function fluid:getFluidTypeString() return 'Water' end
function fluid:isPureFluid() return true end
function fluid:getAmount() return self.amount end
function fluid:removeFluid(n) self.amount=self.amount-n end
function syncItemFields(owner,item) assert(owner==user and item==bottle) end
bottle.fluid=fluid
p=user
local task=KnoxQuestData.quests.ex_water.tasks[2]
task.consume=true
command('submit_task','ex_welcome','t_read_intro')
command('check_inventory')
command('submit_task','ex_water','t1')
assert(fluid.amount==0.5 and not saved.fluid.done.ex_water)
fluid.amount=1.5
command('check_inventory')
assert(fluid.amount==1.5 and not saved.fluid.done.ex_water)
command('submit_task','ex_water','t1')
command('submit_task','ex_water','t1')
assert(fluid.amount==0.5 and saved.fluid.done.ex_water)
task.consume=nil
local incoming={'submit_task:ex_welcome:t_read_intro','claim_reward:ex_welcome:r0'}
local replies={}
KnoxQuestBridge={isOverlayOpen=function() return false end, disconnect=function() end,
    pollIntent=function() return table.remove(incoming,1) end,
    receive=function(cmd,data) replies[cmd]=data end}
function getSpecificPlayer() return p end
load('client/KnoxQuest_Bridge')
p=player('local')
Events.OnTick.fire()
assert(replies.admin_snapshot and replies.reward_claimed=='c:ex_welcome:r0=1' and #p:getInventory().items==2)
Events.OnTick.fire()
assert(#p:getInventory().items==2)
p=player('replacement')
p.slot='local'
Events.OnTick.fire()
command('claim_reward','ex_welcome',nil,'r0')
assert(#p:getInventory().items==0 and KnoxQuestServer.context(p).state.done.ex_welcome)
local S,D=KnoxQuestServer,KnoxQuestData
function getPlayer() return p end
function p:getX() return self.x or 0 end
function p:getY() return 0 end
function p:getZ() return 0 end
function p:getVehicle() return self.vehicle end
function p:getPlayerCraftHistory() return self end
function p:getCraftHistoryFor() return self end
function p:getCraftCount() return self.crafted or 0 end
ISHandcraftAction={performRecipe=function(a) if a.success then a.character.crafted=1 end end}
ISPickupFishAction={PickupFishUpdate=function(a) a.fishInInv=true end}
ISFixGenerator={complete=function(a) a.generator.condition=50; return true end}
ISFeedAnimalFromHand={complete=function(a) return true end}
ISBarricadeAction={complete=function(a) return true end}
ISBuildIsoEntity={create=function(a) a.character.crafted=a.character.crafted+1 end}
ISEatFoodAction={complete=function(a) return true end}
ISApplyBandage={complete=function(a) return true end}
ISReadABook={complete=function(a) return true end}
ISSeedActionNew={complete=function(a) a.plant.state='seeded'; return true end}
ISHarvestPlantAction={complete=function(a) return true end}
ISMilkAnimal={milk=function(a) a.animal.milk=a.animal.milk-1 end}
ISShearAnimal={update=function(a) a.animal.wool=a.animal.wool-1 end}
ISPetAnimal={complete=function(a) return true end}
ISKillAnimal={complete=function(a) return true end}
ISButcherAnimal={complete=function(a) return true end}
load('server/KnoxQuest_Trackers')
Events.OnGameStart.fire()
command('submit_task','bench','t0')
local tracker=S.context(p).state
local make={character=p,craftRecipe={getName=function() return 'SawLogs' end}}
ISHandcraftAction.performRecipe(make)
assert(not tracker.done.sawing)
make.success=true
ISHandcraftAction.performRecipe(make)
assert(tracker.done.sawing and not tracker.done.joinery)
p.level=2
Events.AddXP.fire(p,'Woodwork',1)
assert(tracker.done.joinery)
local crateScript={getName=function() return 'Wood_Crate_Lvl1' end}
ISBuildIsoEntity.create({character=p,craftRecipe=crateScript,objectInfo={getScript=function() return crateScript end}})
assert(tracker.done.storehouse)
command('dev_complete','triage')
local function zombie()
    local data={}
    return {getAttackedBy=function() return p end,getModData=function() return data end}
end
local z=zombie()
Events.OnZombieDead.fire(z); Events.OnZombieDead.fire(z)
assert(tracker.progress['guard:t0']==1)
Events.OnZombieDead.fire(zombie()); Events.OnZombieDead.fire(zombie())
assert(tracker.done.guard)
command('dev_complete','yard')
ISFeedAnimalFromHand.complete({character=p,animal={getAnimalType=function() return 'cow' end}})
assert(tracker.done.flock)
local catch={character=p,item=p:getInventory():AddItem(instanceItem('Base.Fish'))}
ISPickupFishAction.PickupFishUpdate(catch)
assert(not tracker.done.fish)
catch.fishInInv=false; catch.item.data.fishing_FishSize=1
ISPickupFishAction.PickupFishUpdate(catch)
assert(tracker.done.fish)
command('dev_complete','ex_tools'); command('dev_complete','roadkit')
local generator={condition=20,getCondition=function(self) return self.condition end}
ISFixGenerator.complete({character=p,generator=generator})
assert(tracker.done.repair)
local all={id='test',tasks={},rewards={}}
for _,kind in ipairs({'VISIT','DRIVE','STAGE','SURVIVE','LOOT','EAT','HEAL','FARM','HARVEST','READ'}) do
    all.tasks[#all.tasks+1]={id=kind,type=kind}
end
all.tasks[1].x=5; all.tasks[1].y=0; all.tasks[1].radius=1
all.tasks[2].count=5; all.tasks[3].stage='home'; all.tasks[5].item='Base.Saw'
for _,kind in ipairs({'PET','KILL','BUTCHER','SHEAR','MILK'}) do
    all.tasks[#all.tasks+1]={id=kind,type='ANIMAL',action=kind}
end
D.quests.test=all; D.order[#D.order+1]=all
S.context(p).active=nil
tracker.stages.home=true
function p:getHoursSurvived() return 24 end
command('request_sync')
assert(tracker.progress['test:STAGE']==1 and tracker.progress['test:SURVIVE']==1)
p.vehicle={getDriver=function() return p end,getScriptName=function() return 'Base.Car' end}
Events.OnEnterVehicle.fire(p); p.x=5; time=time+2100; Events.OnTick.fire()
assert(tracker.progress['test:DRIVE']==5 and tracker.progress['test:VISIT']==1)
local saw=p:getInventory():AddItem(instanceItem('Base.Saw'))
S.handle(p,'loot',{itemId=saw.id})
assert(not tracker.progress['test:LOOT'])
local sq={}
function sq:getX() return 5 end
function sq:getY() return 0 end
function sq:getZ() return 0 end
function sq:getWorldObjects() return list({{getItem=function() return saw end}}) end
function getCell() return {getGridSquare=function() return sq end} end
function saw:getWorldItem() return {getSquare=function() return sq end} end
p:getInventory():Remove(saw)
ISInventoryTransferAction={checkQueueList=function() end,perform=function(a)
    ISInventoryTransferAction.checkQueueList(a); a.destContainer:AddItem(saw)
end}
load('client/KnoxQuest_ClientTrackers'); Events.OnGameStart.fire()
KnoxQuestLootActive=true
local transfer={character=p,srcContainer={isInCharacterInventory=function() return false end},destContainer=p:getInventory(),queueList={{items={saw}}}}
ISInventoryTransferAction.perform(transfer)
assert(tracker.progress['test:LOOT']==1)
local plant={state='plow',typeOfSeed='Potato'}
SFarmingSystem={instance={getLuaObjectAt=function() return plant end}}
ISSeedActionNew.complete({character=p,plant=plant,typeOfSeed='Potato'})
ISHarvestPlantAction.complete({character=p,plant=plant})
ISEatFoodAction.complete({character=p,item=catch.item,percentage=1})
ISReadABook.complete({character=p,item=instanceItem('Base.Book'),forceStopped=true})
ISApplyBandage.complete({character=p,doIt=false})
assert(not tracker.progress['test:READ'] and not tracker.progress['test:HEAL'])
ISReadABook.complete({character=p,item=instanceItem('Base.Book')})
ISApplyBandage.complete({character=p,doIt=true})
local animal={milk=3,wool=3,getAnimalType=function() return 'sheep' end,getData=function(self) return self end,
    getMilkQuantity=function(self) return self.milk end,getWoolQuantity=function(self) return self.wool end}
ISMilkAnimal.milk({character=p,animal=animal})
ISShearAnimal.update({character=p,animal=animal})
ISPetAnimal.complete({character=p,animal=animal})
ISKillAnimal.complete({character=p,animal=animal})
ISButcherAnimal.complete({character=p,body=animal})
assert(tracker.done.test)
local traitCount=0
local syncFields={}
function sendSyncPlayerFields(owner,mask) assert(owner==p); syncFields[mask]=true end
ResourceLocation={of=function(v) return v end}
CharacterTrait={get=function(v) if v=='test:known' then return v end end}
CharacterTraitDefinition={getCharacterTraitDefinition=function() return {getMutuallyExclusiveTraits=function() return list({}) end} end}
function p:hasTrait() return traitCount>0 end
function p:getCharacterTraits() return self end
function p:add() traitCount=traitCount+1 end
function getScriptManager() return {getCraftRecipe=function(_,name) return name=='MakeWoodenBoxTrap' end} end
function p:learnRecipe(name) self.recipe=name end
local reveal
WorldMapVisited={getInstance=function() return {setKnownInSquares=function(_,x,y,x2,y2) reveal={x,y,x2,y2} end} end}
all.rewards={{id='bad',type='TRAIT',trait='invalid'}, {id='title',type='TITLE',title='test'},
    {id='stage',type='STAGE',stage='next_stage'}, {id='trait',type='TRAIT',trait='test:known'},
    {id='trait2',type='TRAIT',trait='test:known'}, {id='area',type='MAP_REVEAL',x=50,y=40,w=10,h=20},
    {id='random',type='RANDOM',tableId='starter_crate'}}
local initial=#p:getInventory().items
command('claim_all')
assert(not tracker.claims['test:bad'] and #p:getInventory().items==initial and not tracker.titles.test)
table.remove(all.rewards,1)
command('claim_all'); command('claim_all')
assert(traitCount==1 and tracker.titles.test and tracker.stages.next_stage and tracker.claims['test:random'])
assert(tracker.claims['storehouse:r0'] and tracker.claims['triage:aid_xp'] and not tracker.claims['triage:r0'])
assert(reveal[1]==45 and reveal[4]==49 and p.recipe=='MakeWoodenBoxTrap')
assert(syncFields[1] and syncFields[2])

mp=true
local admin=player('admin')
function admin:getRole() return {getDefaults=function() return {contains=function(_,s) return s=='Admin' end} end} end
Events.OnClientCommand.fire('KnoxQuest','dev_complete',admin,{questId='ex_welcome'})
assert(saved.admin.done.ex_welcome)
Events.OnClientCommand.fire('KnoxQuest','reset_progress',admin,{})
assert(not saved.admin.done.ex_welcome)
mp=false

local base='media/data/knoxquest_packs/extra/'
local remote={}
remote[base..'pack.json']='{"id":"extra","priority":99,"requiresMods":["Extra"]}'
remote[base..'chapter_groups.json']='{"groups":[{"id":"eg"}]}'
remote[base..'chapters/demo.json']='{"id":"ec","groupId":"eg","quests":[{"id":"eq","tasks":[{"type":"CHECKMARK","id":"t"}]}]}'
local readLocal,listLocal=getModFileReader,listFilesInModDirectory
function getActivatedMods() return list({'KnoxQuest','Story','Extra'}) end
function getModFileReader(mod,path)
    if mod=='KnoxQuest' then return readLocal(mod,path) end
    assert(mod=='Story' or mod=='Extra')
    assert(not string.find(path,'%.%.'))
    local s=mod=='Story' and remote[path]
    if s then return {readLine=function() local value=s; s=nil; return value end,close=function() end} end
end
function listFilesInModDirectory(mod,path)
    if mod=='KnoxQuest' then return listLocal(mod,path) end
    if path==base..'chapters' then return list({'demo.json','demo.json'}) end
    return list({})
end
D.load()
assert(not D.quests.eq)
time=time+31000
S.handle(p,'request_sync',{packs='Inactive:extra;Story:../escape;Story:extra;'})
assert(#D.order==23 and D.quests.eq and D.packs[1].id=='extra')
command('submit_task','eq','t')
assert(tracker.done.eq)
local create=instanceItem
local filled=false
Fluid={Get=function(name) if name=='Water' then return name end end}
function instanceItem(name)
    local item=create(name)
    if name=='Base.WaterBottle' then
        local f={amount=1,kind='CarbonatedWater'}
        function f:getCapacity() return 1 end
        function f:Empty() self.amount=0; self.kind=nil end
        function f:canAddFluid() return not self.kind end
        function f:addFluid(kind,amount) self.kind=kind; self.amount=amount end
        function f:getAmount() return self.amount end
        function f:isPureFluid(kind) return self.kind==kind end
        item.fluid=f
    end
    return item
end
function syncItemFields(owner,item)
    assert(owner==p and item.fluid.kind=='Water' and item.fluid.amount==0.5)
    filled=true
end
local water={type='ITEM',id='water',item='Base.WaterBottle',fluid='Water',fluidAmount=2}
D.quests.eq.rewards={water}
local beforeFill=#p:getInventory().items
command('claim_reward','eq',nil,'water')
assert(not tracker.claims['eq:water'] and #p:getInventory().items==beforeFill)
water.fluidAmount=0.5
command('claim_reward','eq',nil,'water')
assert(filled and tracker.claims['eq:water'] and #p:getInventory().items==beforeFill+1)
local total=0
D.quests.eq.rewards={{type='ITEM',id='reserved',item='Base.Pencil'}}
Actions.addOrDropItem=function() total=total+1; error('Injected failure after grant') end
command('claim_reward','eq',nil,'reserved')
command('claim_reward','eq',nil,'reserved')
assert(total==1 and tracker.pending['eq:reserved'] and not tracker.claims['eq:reserved'])
return true
