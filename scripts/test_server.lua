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
    p.messages[event]=args.data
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
    local p={class="IsoPlayer", xp=0,messages={}}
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
load('server/KnoxQuest_ServerTeams')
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
local clientTick=Events.OnTick.fire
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
ISPlowAction={complete=function(a) a.gridSquare.state='plow'; return true end}
ISFertilizeAction={complete=function(a) if a.valid then a.plant.fertilizer=1 end; return true end}
ISCurePlantAction={complete=function(a) if a.valid then a.plant.mildewLvl=0 end; return true end}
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
saved.companion={done={eq=true},progress={['eq:t']=1},claims={['eq:r']=true},titles={},pending={},stages={},crates={},seen={}}
D.load()
assert(not D.quests.eq)
local companion=player('companion')
S.handle(companion,'request_sync',{})
time=time+31000
remote[base..'chapters/demo.json']='{"id":"ec","groupId":"eg","quests":[{"id":"eq","cooldownSeconds":3600,"tasks":[{"type":"CHECKMARK","id":"t"}]}]}'
S.handle(companion,'request_sync',{packs='Inactive:extra;Story:../escape;Story:extra;'})
assert(#D.order==23 and D.quests.eq and D.packs[1].id=='extra')
assert(saved.companion.expires.eq==time+3600000 and saved.companion.claims['eq:r']==time+3600000,'late pack skipped cooldown migration')
D.quests.eq.cooldownSeconds=nil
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

local function teams()
    time=1800000000999
    local a,b,c=player('A'),player('B'),player('C')
    local online=list({a,b,c})
    function getOnlinePlayers() return online end
    local function send(who,cmd,args)
        args=args or {}; args.username='A'; args.owner='A'; args.admin=true
        S.handle(who,cmd,args)
    end
    local function claim(who,id,reward,choice)
        send(who,'claim_reward',{questId=id,rewardId=reward,choiceIndex=choice})
    end
    local function submit(who,id) send(who,'submit_task',{questId=id,taskId='t'}) end
    local function count(who) return #who:getInventory().items end
    mp=true
    local reserved=player('teams')
    send(reserved,'request_sync'); submit(reserved,'eq')
    assert(saved['$user:teams'].done.eq and not saved.teams.done)
    local legacy=player('legacy')
    saved.legacy={done={signal=true},progress={['signal:t0']=1},claims={['signal:r0']=true},titles={},pending={},stages={},crates={},seen={}}
    send(legacy,'request_sync')
    assert(saved.legacy.expires.signal==time+86400000 and saved.legacy.claims['signal:r0']==time+86400000)
    for _,who in ipairs({a,b,c}) do send(who,'request_sync') end
    send(a,'team_create',{name='  '}); assert(not saved.A.teamId)
    send(a,'team_create',{name='Atlas'})
    assert(saved.teams and saved.A.teamId,'missing authoritative team')
    local id=saved.A.teamId
    local team=saved.teams[id]
    send(b,'team_accept',{teamId=id}); assert(not saved.B.teamId)
    send(a,'team_invite_safehouse'); assert(not team.invites.B)
    SafeHouse={hasSafehouse=function(name) assert(name=='A'); return nil end}
    send(a,'team_invite_safehouse'); assert(not team.invites.B)
    SafeHouse.hasSafehouse=function(name)
        assert(name=='A')
        return {getPlayers=function() return list({'A','B','B'}) end,getOwner=function() return 'C' end}
    end
    mp=false; send(a,'team_invite_safehouse'); assert(not team.invites.B); mp=true
    send(a,'team_invite_safehouse')
    assert(team.invites.B and team.invites.C and not team.invites.A)
    assert(string.find(b.messages.snapshot,'i:'..id..'=Atlas',1,true))
    send(c,'team_decline',{teamId=id}); send(c,'team_accept',{teamId=id}); assert(not saved.C.teamId)
    send(b,'team_accept',{teamId=id}); assert(saved.B.teamId==id)
    send(b,'team_kick',{target='A'}); send(b,'team_rename',{name='bad'}); send(b,'team_invite',{target='C'})
    send(b,'team_color',{color='#112233'}); send(b,'reset_progress')
    assert(team.owner=='A' and team.members.A and team.name=='Atlas' and team.color~='#112233' and not team.invites.C)
    send(a,'team_rename',{name='A;d:forged=1%'}); send(a,'team_color',{color='#112233'})
    assert(team.color=='#112233' and string.find(b.messages.snapshot,'A%3Bd:forged=1%25',1,true))
    send(a,'team_color',{color='#123'}); assert(team.color=='#112233')
    send(a,'team_rename',{name=string.char(1040)..' camp'}); assert(team.name==string.char(1040)..' camp')
    send(a,'team_kick',{target='A'}); assert(team.members.A)
    local q=D.quests.eq
    q.rewards={{type='ITEM',id='item',item='Base.Pencil'}, {type='XP',id='xp',perk='Woodwork',amount=10},
        {type='CHOICE',id='choice',tableId='starter_crate'}, {type='LOOT_CRATE',id='box',tableId='starter_crate'},
        {type='STAGE',id='stage',stage='camp'}, {type='TITLE',id='title',title='Title: Scout'},
        {type='ITEM',id='team',item='Base.Pencil',teamReward=true}}
    S.index(S.context(b))
    submit(a,'eq'); assert(team.completedQuests.eq and team.taskProgress['eq:t']==1)
    assert(b.messages.quest_completed=='d:eq=1')
    for _,entry in ipairs(S.index(S.context(b)).CHECKMARK or {}) do assert(entry.q.id~='eq') end
    for _,who in ipairs({a,b}) do
        for i=1,2 do
            claim(who,'eq','item'); claim(who,'eq','xp'); claim(who,'eq','choice',1); claim(who,'eq','box')
        end
        assert(who.xp==10 and count(who)==2+D.tables.starter_crate.entries[1].count)
        assert(team.playerClaims[who:getUsername()]['eq:box'])
    end
    local n=count(b)
    local crateB=b:getInventory().items[n]
    send(a,'open_crate',{itemId=crateB.id}); assert(count(b)==n and saved.B.crates[tostring(crateB.id)])
    D.tables.title_box={entries={{type='TITLE',weight=1,title='Book'}}}
    local box=c:getInventory():AddItem(instanceItem('KnoxQuest.LootCrate'))
    box.data.KnoxQuestTable='title_box'
    saved.C.crates[tostring(box.id)]={id='title_box',item=box.name}
    send(c,'open_crate',{itemId=box.id})
    assert(saved.C.titles.Book and string.find(c.messages.snapshot,'u:0=Book;',1,true),'crate unlock did not reach profile')
    claim(a,'eq','team'); claim(b,'eq','team'); send(a,'claim_all'); send(b,'claim_all')
    assert(count(a)==n+1 and count(b)==n and team.claimedTeamRewards['eq:team'] and team.stages.camp)
    send(a,'select_title',{title='forged'}); assert(not saved.A.activeTitle)
    send(a,'select_title',{title='Title: Scout'}); assert(saved.A.activeTitle=='Title: Scout' and not saved.B.activeTitle)
    assert(string.find(a.messages.snapshot,'f:title=Title: Scout',1,true))
    send(b,'team_leave'); assert(not saved.B.teamId and saved.B.done.eq and saved.B.stages.camp)
    send(b,'claim_all'); assert(count(b)==n and b.xp==10)
    local function join(owner,who)
        send(owner,'team_invite',{target=who:getUsername()})
        send(who,'team_accept',{teamId=saved[owner:getUsername()].teamId})
        assert(saved[who:getUsername()].teamId==saved[owner:getUsername()].teamId)
    end
    join(a,b); send(b,'claim_all'); assert(count(b)==n and b.xp==10)
    online=list({a,c}); send(a,'team_kick',{target='B'}); assert(not saved.B.teamId)
    b=player('B'); online=list({a,b,c}); send(b,'claim_all'); assert(count(b)==0 and b.xp==0)
    send(c,'team_create',{name='Second'}); join(c,b); send(b,'claim_all'); send(c,'claim_all')
    assert(count(b)==0 and b.xp==0 and count(c)==2 and c.xp==10)
    online=list({a,c}); send(c,'team_leave'); online=list({a,b,c})
    assert(not saved.B.teamId and not saved.C.teamId)
    send(b,'team_create',{name='New'}); send(b,'claim_all'); assert(count(b)==0 and b.xp==0)
    send(b,'team_leave'); join(a,b)
    local function emergency(who,packId)
        send(who,'claim_emergency_item',{packId=packId,itemId='pencil',item='Base.Saw',count=999})
    end
    emergency(b,'bad'); assert(count(b)==0)
    emergency(b,'example_pack'); emergency(b,'example_pack')
    assert(count(b)==1 and b:getInventory().items[1].name=='Base.Pencil')
    local start=time
    time=start-5000; emergency(b,'example_pack'); time=start+3599999
    assert(saved['$clock']==start and b.messages.progress_delta=='e:example_pack:pencil=3600')
    send(b,'team_leave'); emergency(b,'example_pack'); assert(count(b)==1)
    time=time+1; emergency(b,'example_pack'); assert(count(b)==2)
    emergency(admin,'example_pack'); send(admin,'reset_progress'); emergency(admin,'example_pack')
    assert(count(admin)==1,'admin quest reset also reset emergency cooldown')
    join(a,b)
    local function timer(id,seconds,schedule,delay)
        local task={id=id,tasks={{id='t',type='CHECKMARK'}},cooldownSeconds=seconds,schedule=schedule,
            rewards={{id='r',type='XP',perk='Woodwork',amount=5},{id='t',type='ITEM',item='Base.Pencil',teamReward=true}}}
        D.quests[id]=task; D.order[#D.order+1]=task
        local xp,bxp,items=a.xp,b.xp,count(b)
        submit(a,id); claim(a,id,'r'); claim(a,id,'t'); claim(b,id,'t'); claim(b,id,'r')
        assert(a.xp==xp+5 and b.xp==bxp+5 and count(b)==items)
        time=time+delay*1000-1; send(b,'team_leave'); submit(b,id); claim(b,id,'r'); claim(b,id,'t')
        assert(b.xp==bxp+5 and count(b)==items)
        join(a,b); send(b,'request_sync'); assert(string.find(b.messages.snapshot,'r:'..id..'=1;',1,true))
        time=time+1; claim(a,id,'r'); claim(b,id,'t'); assert(a.xp==xp+5 and count(b)==items)
        submit(b,id); claim(b,id,'r'); claim(a,id,'r'); claim(b,id,'t'); claim(a,id,'t')
        assert(a.xp==xp+10 and b.xp==bxp+10 and count(b)==items+1)
    end
    timer('repeat_test',7,'none',7); timer('daily_test',1,'daily',86400); timer('weekly_test',0,'weekly',604800)
    local function add(id,rewards,seconds)
        local task={id=id,tasks={{id='t',type='CHECKMARK'}},cooldownSeconds=seconds,rewards=rewards}
        D.quests[id]=task; D.order[#D.order+1]=task
        return task
    end
    local groupItem={id='s',type='ITEM',item='Base.Pencil',teamReward=true}
    add('overlap',{groupItem,{id='personal',type='XP',perk='Woodwork',amount=1}},10)
    submit(a,'overlap'); claim(a,'overlap','personal'); claim(a,'overlap','s')
    time=time+9000; claim(b,'overlap','personal')
    local prior,points=count(b),a.xp
    time=time+2000; submit(c,'overlap'); join(a,c)
    claim(b,'overlap','s'); claim(a,'overlap','personal')
    assert(count(b)==prior and a.xp==points,'overlapping windows reopened active claims')
    add('split',{groupItem}); submit(b,'split'); send(b,'team_leave'); claim(b,'split','s')
    assert(count(b)==prior,'a departure copied an unclaimed team payout')
    join(a,b); claim(b,'split','s'); assert(count(b)==prior+1)
    send(c,'team_leave')
    local together=add('union',{})
    together.tasks[2]={id='t2',type='CHECKMARK'}
    submit(c,'union'); send(a,'submit_task',{questId='union',taskId='t2'}); join(a,c)
    assert(team.completedQuests.union,'join did not reconcile complementary tasks')
    local branch=add('either',{})
    branch.tasks={{id='one',type='KILL',optional=true,count=3},{id='two',type='LOOT',optional=true,count=2}}
    send(c,'team_leave')
    S.advance(c,S.context(c),branch,branch.tasks[1],1)
    join(a,c)
    assert(not team.completedQuests.either,'join accepted a partial optional branch')
    S.advance(c,S.context(c),branch,branch.tasks[2],2)
    assert(team.completedQuests.either)
    local broken=add('failure',{groupItem})
    submit(c,broken.id)
    local grant=Actions.addOrDropItem
    local attempts=0
    Actions.addOrDropItem=function(who,item)
        attempts=attempts+1
        assert(team.claimedTeamRewards['failure:s'])
        claim(b,'failure','s')
        error('injected team failure')
    end
    claim(a,'failure','s'); claim(c,'failure','s'); assert(attempts==1)
    Actions.addOrDropItem=grant
    local original=saved
    saved=copySave(saved)
    send(a,'request_sync'); send(b,'request_sync')
    assert(saved.teams[id]~=team and saved.A.activeTitle=='Title: Scout' and saved.B.teamId==id)
    claim(a,'eq','xp'); claim(b,'failure','s'); claim(b,'eq','choice',2); claim(b,'overlap','s')
    assert(a.xp==points and count(b)==prior+1)
    send(a,'team_leave'); assert(not saved.teams[id] and not saved.B.teamId)
    claim(b,'failure','s'); assert(count(b)==prior+1)
    saved=original
    mp=false
    incoming={'team_create:Test: Name','team_rename:Base','team_color:#aabbcc','select_title:test',
        'claim_emergency_item:example_pack:pencil','claim_emergency_item:example_pack:pencil'}
    local previous=count(p)
    clientTick()
    local current=S.context(p)
    assert(current.team.name=='Base' and current.team.color=='#aabbcc' and current.state.activeTitle=='test')
    assert(count(p)==previous+1 and replies.progress_delta=='e:example_pack:pencil=3600')
    incoming={'team_leave:','select_title:'}; clientTick()
    assert(not current.state.activeTitle and not current.state.teamId)
end
teams()
local function recovery()
    local world,order,quests=saved,D.order,D.quests
    mp=true
    local a,b,c=player('owner'),player('guest'),player('third')
    function getOnlinePlayers() return list({a,b,c}) end
    local function send(who,cmd,fields) S.handle(who,cmd,fields or {}) end
    local function submit(who,id,task) send(who,'submit_task',{questId=id,taskId=task or 't'}) end
    local function invite(leader,guest)
        send(leader,'team_invite',{target=guest:getUsername()})
        send(guest,'team_accept',{teamId=saved[leader:getUsername()].teamId})
    end
    local function count(who) return #who:getInventory().items end
    local item={id='r',type='ITEM',item='Base.Pencil',teamReward=true}
    local check={id='t',type='CHECKMARK'}
    local pay={id='pay',tasks={check},rewards={item}}
    local cost={id='cost',cooldownSeconds=5,tasks={{id='sink',type='ITEM',item='Base.Saw',consume=true},check},
        rewards={{id='xp',type='XP',perk='Woodwork',amount=1}}}
    local batch={id='batch',tasks={check},rewards={item,{id='other',type='ITEM',item='Base.Saw'}}}
    D.order={pay,cost,batch}; D.quests={pay=pay,cost=cost,batch=batch}
    local failures={}
    local function verify(ok,msg) if not ok then failures[#failures+1]=msg end end
    local function start()
        saved={}; send(a,'team_create',{name='First'}); send(b,'request_sync'); invite(a,b)
        assert(saved.owner.teamId==saved.guest.teamId and saved.teams.t1)
    end
    start()
    a:getInventory():AddItem(instanceItem('Base.Saw')); submit(a,'cost','sink')
    assert(count(a)==0 and saved.teams.t1.taskProgress['cost:sink']==1)
    for i=1,2 do
        send(b,'team_leave'); submit(b,'cost'); send(b,'claim_all')
        time=time+5000; invite(a,b)
    end
    submit(a,'cost'); send(b,'claim_all')
    verify(b.xp==1,'reused consumption after split')
    start(); submit(a,'pay'); send(a,'team_leave')
    send(b,'team_create',{name='Second'}); invite(b,a)
    local before=count(a); send(a,'claim_all'); send(b,'claim_all')
    verify(count(a)==before+1 and count(b)==0,'owner rights lost on regroup')
    start(); submit(a,'pay'); send(a,'claim_all'); send(a,'team_leave')
    saved.owner.expires=nil; saved=copySave(saved); before=count(a)
    send(a,'claim_reward',{questId='pay',rewardId='r'})
    verify(count(a)==before and saved.owner.claimedTeamRewards['pay:r'],'lost reservation on migration')
    start(); local team=saved.teams.t1; saved['$serial']=nil
    send(c,'team_create',{name='Other'})
    verify(saved.teams.t1==team and saved.third.teamId~='t1','reused team ID')
    start(); saved.guest=nil; send(b,'request_sync')
    verify(not saved.guest,'orphaned member got a fresh ledger')
    start(); submit(a,'batch'); before=count(a)
    local grant=Actions.addOrDropItem
    Actions.addOrDropItem=function(who,it)
        if it.name=='Base.Saw' then error('after shared delivery') end
        grant(who,it)
    end
    send(a,'claim_all'); Actions.addOrDropItem=grant
    assert(count(a)==before+1 and saved.owner.pending['batch:other'])
    send(b,'team_leave'); send(a,'team_leave'); saved=copySave(saved)
    send(a,'claim_all'); send(b,'claim_all'); send(b,'claim_all')
    verify(count(a)==before+1 and count(b)==1 and b:getInventory().items[1].name=='Base.Saw','partial claim replay')
    start(); submit(a,'pay'); send(a,'claim_all'); before=count(b)
    send(c,'request_sync'); send(a,'team_invite',{target='third'}); assert(saved.teams.t1.invites.third)
    saved.teams.t1.claimedTeamRewards=nil; saved=copySave(saved)
    send(c,'team_accept',{teamId='t1'})
    verify(not saved.third.teamId and not saved.teams.t1.members.third,'joined team with missing ledger')
    send(b,'claim_all')
    verify(count(b)==before and not saved.teams.t1.claimedTeamRewards,'missing team ledger recreated')
    start()
    local flag={id='flag',repeatable=true,autoClaim=true,tasks={{id='t',type='STAGE',stage='camp'}},rewards={item}}
    D.order={flag}; D.quests={flag=flag}; saved.teams.t1.stages.camp=true
    before=count(a); submit(a,'flag'); send(a,'request_sync')
    assert(count(a)==before+1)
    time=time+2000; send(a,'request_sync'); send(b,'request_sync')
    verify(not saved.teams.t1.completedQuests.flag and count(a)==before+1 and count(b)==1,'passive payout on expiry')
    submit(a,'flag'); verify(count(a)==before+2,'explicit recheck rejected')
    for i=1,64 do Events.OnClientCommand.fire('KnoxQuest','request_sync',c,{}) end
    time=time-60000; c.messages.snapshot=nil
    Events.OnClientCommand.fire('KnoxQuest','request_sync',c,{})
    verify(c.messages.snapshot~=nil,'clock rollback blocked resync')
    time=time+60000
    local chapter=base..'chapters/demo.json'
    local valid=remote[chapter]
    remote[chapter]=string.gsub(valid,'"cooldownSeconds":3600','"repeatable":"false"')
    verify(not pcall(D.load,{Story={extra=true}}),'string repeatable accepted')
    remote[chapter]=valid
    saved,D.order,D.quests,mp=world,order,quests,false
    assert(#failures==0,table.concat(failures,', '))
end
recovery()
local function filters()
    local q={id='filters',tasks={
        {id='tools',type='ITEM',item='Base.Saw',items={'Base.Saw','Base.Pencil'},count=2},
        {id='meal',type='EAT',item='Base.Apple',items={'Base.Apple','Base.Pear'}},
        {id='wood',type='BUILD',targets={'shelf','crate'}},
        {id='drive',type='DRIVE',action='ARRIVE',x=15,y=0,radius=1},
        {id='night',type='KILL',window='20-4'}, {id='low',type='KILL',target='CRAWLER'},
        {id='plow',type='FARM',action='PLOW'}, {id='fert',type='FARM',action='FERTILIZE'},
        {id='cure',type='FARM',action='CURE'}}}
    D.order[#D.order+1]=q; D.quests[q.id]=q
    local ctx=S.context(p); ctx.active=nil
    local function has(id) return ctx.progress['filters:'..id]==1 end
    local hour=4
    function getGameTime() return {getTimeOfDay=function() return hour end} end
    local z1=zombie(); function z1:isCrawling() return false end
    Events.OnZombieDead.fire(z1)
    local farm={character=p,plant=plant,gridSquare=plant}
    plant.fertilizer=0; plant.mildewLvl=1
    function SFarmingSystem.instance:getLuaObjectOnSquare(square) return square end
    ISFertilizeAction.complete(farm); ISCurePlantAction.complete(farm)
    p.x=9; time=time+2100; Events.OnTick.fire()
    assert(not has('night') and not has('low') and not has('fert') and not has('cure') and not has('drive'))
    hour=20
    local z2=zombie(); function z2:isCrawling() return true end
    Events.OnZombieDead.fire(z2); farm.valid=true
    ISFertilizeAction.complete(farm); ISCurePlantAction.complete(farm); ISPlowAction.complete(farm)
    p.x=15; time=time+2100; Events.OnTick.fire()
    ISBuildIsoEntity.create({character=p,craftRecipe=crateScript,objectInfo={getScript=function() return crateScript end}})
    ISEatFoodAction.complete({character=p,item=instanceItem('Base.Pear'),percentage=1})
    p:getInventory():AddItem(instanceItem('Base.Pencil')); command('check_inventory','filters')
    assert(ctx.progress['filters:tools']==2 and has('meal') and has('wood'),'item alternatives or build keywords')
    assert(has('low') and has('night') and has('drive'),'crawler, night window or driver destination')
    assert(has('plow') and has('fert') and has('cure') and ctx.done.filters,'farm evidence')
    local deposit={id='deposit',tasks={{id='t',type='FARM',action='COMPOST',count=2}}}
    D.order[#D.order+1]=deposit; D.quests.deposit=deposit; ctx.active=nil
    S.refresh(p,ctx); p.x=5
    local bin=player('bin'):getInventory()
    local obj={class='IsoCompost',getContainer=function() return bin end}
    function bin:getParent() return obj end
    function bin:getSourceGrid() return sq end
    function sq:getObjects() return list({obj}) end
    local function put(item)
        local a={character=p,srcContainer=p:getInventory(),destContainer=bin,queueList={{items={item}}}}
        ISInventoryTransferAction.checkQueueList(a)
        p:getInventory():Remove(item); bin:AddItem(item)
        S.handle(p,'loot',{itemId=item.id}); S.handle(p,'loot',{itemId=item.id})
    end
    local apple=p:getInventory():AddItem(instanceItem('Base.Apple'))
    S.handle(p,'loot',{itemId=apple.id}); assert(not ctx.progress['deposit:t'])
    put(apple); assert(ctx.progress['deposit:t']==1,'missing compost deposit or duplicate credit')
    bin:Remove(apple); p:getInventory():AddItem(apple); put(apple); assert(not ctx.done.deposit)
    put(p:getInventory():AddItem(instanceItem('Base.Pear'))); assert(ctx.done.deposit)
end
filters()
local total=0
D.quests.eq.rewards={{type='ITEM',id='reserved',item='Base.Pencil'}}
Actions.addOrDropItem=function() total=total+1; error('Injected failure after grant') end
command('claim_reward','eq',nil,'reserved')
command('claim_reward','eq',nil,'reserved')
assert(total==1 and tracker.pending['eq:reserved'] and not tracker.claims['eq:reserved'])
return true
