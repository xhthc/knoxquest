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
local private={}
ModData = {getOrCreate = function(key)
    if key=='KnoxQuest_State' then return saved end
    private[key]=private[key] or {}
    return private[key]
end}
function sendServerCommand(p, cmd, event, args)
    assert(cmd == "KnoxQuest")
    packets[event] = args
    p.messages[event]=args.data
    if p.log then p.log[event..':'..(args.data or '')]=true end
end
local function list(t)
    function t:size() return #self end
    function t:isEmpty() return #self==0 end
    function t:get(i) return self[i+1] end
    return t
end
function getOnlinePlayers() return list({}) end
function ModData.getTableNames()
    local names=list({'KnoxQuest_State'})
    for key in pairs(private) do names[#names+1]=key end
    return names
end
function getActivatedMods() return list({"KnoxQuest"}) end
local userFiles={}
function getFileReader(path,create)
    assert(create==false and string.find(path,'KnoxQuest/packs/',1,true)==1)
    local data=userFiles[path]
    if data then return {readLine=function() local s=data; data=nil; return s end,close=function() end} end
end
function listFilesInZomboidLuaDirectory(path)
    local names=list({})
    for key in pairs(userFiles) do
        local name=string.match(key,'^'..path..'/([^/]+%.json)$')
        if name then names[#names+1]=name end
    end
    return names
end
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
ItemTag={GENERATOR='generator',SMOKABLE='smokable'}
function instanceItem(name)
    serial = serial + 1
    local i = {name=name, id=serial, data={}}
    function i:getFullType() return self.name end
    function i:getID() return self.id end
    function i:getContainer() return self.owner end
    function i:getWorldItem() return self.world end
    function i:getFluidContainer() return self.fluid end
    function i:getModData() return self.data end
    function i:hasTag(tag) return self.tag==tag end
    function i:getWorldObjectSprite() return self.sprite end
    function i:getItemContainer() return self.child end
    return i
end
function sendRemoveItemFromContainer(inv, i) assert(not i.owner) end
Actions = {addOrDropItem=function(p, item) p:getInventory():AddItem(item) end}
Perks = {FromString=function(s) return s end}
function addXpNoMultiplier(p,perk,n) p:AddXP(perk,n,false,false) end
local function container()
    local inv = {items=list({})}
    function inv:getItems() return self.items end
    function inv:contains(i) return i.owner==self end
    function inv:AddItem(i) self.items[#self.items+1]=i; i.owner=self; return i end
    function inv:Remove(i)
        for n=1,#self.items do if self.items[n]==i then table.remove(self.items,n); i.owner=nil; return end end
        error("missing item")
    end
    function inv:getItemById(id)
        for _,item in ipairs(self.items) do
            if item.id==id then return item end
            if item.class=='InventoryContainer' then
                local found=item:getInventory():getItemById(id)
                if found then return found end
            end
        end
    end
    function inv:getParent() return self.parent end
    function inv:getOutermostContainer()
        local outer=self.bag and self.bag:getContainer()
        return outer and outer:getOutermostContainer() or self
    end
    function inv:isInCharacterInventory(p) return p:getInventory()==self:getOutermostContainer() end
    return inv
end
local function player(name)
    local inv=container()
    local p={class="IsoPlayer", xp=0,messages={}}
    function p:getInventory() return inv end
    function p:isEquipped(item) return item.worn or item.held end
    function p:isAttachedItem(item) return item.attached end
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
    function p:getPlayerCraftHistory() return self end
    function p:getCraftHistoryFor() return historyEntry end
    return p
end
local function load(name) loadModule("media/lua/"..name..".lua")() end
load("shared/KnoxQuest_Shared")
load('shared/KnoxQuest_Schema')
load("shared/KnoxQuest_Data")
KnoxQuestData.load(nil,{},true)
assert(#KnoxQuestData.order==22 and KnoxQuestData.quests.triage.tasks[3].optional)
do
    local path='KnoxQuest/packs/'
    userFiles[path..'index.json']='{"packs":["broken","../bad","camp"]}'
    userFiles[path..'broken/pack.json']='{'
    userFiles[path..'camp/pack.json']='{"id":"camp","nameKey":"title","author":"Test","priority":0,"version":"1"}'
    userFiles[path..'camp/chapter_groups.json']='{"groups":[{"id":"camp_g","titleKey":"title","icon":"Base.Pen","order":1}]}'
    userFiles[path..'camp/chapters/camp_ch.json']='{"id":"camp_ch","groupId":"camp_g","titleKey":"title","icon":"Base.Pen","order":1,"quests":[{"id":"camp_q","titleKey":"title","icon":"Base.Pen","descKey":"title","tasks":[{"id":"tick","type":"CHECKMARK"}]}]}'
    userFiles[path..'camp/lang/PTBR.json']='{"title":"Livro"}'
    for _,server in ipairs({true,false}) do
        mp=server
        local candidate=KnoxQuestData.prepare(nil,{})
        assert(candidate.quests.camp_q and #candidate.order==23 and not candidate.ids.broken,'user packs')
    end
    userFiles[path..'camp/lang/PTBR.json']='{"title":1}'
    assert(not KnoxQuestData.prepare(nil,{}).quests.camp_q,'bad user translation')
    userFiles[path..'camp/lang/PTBR.json']=nil
    assert(not KnoxQuestData.prepare(nil,{}).quests.camp_q,'user pack lacks dictionaries')
    userFiles={}; mp=true
end
local K=KnoxQuestShared
assert(K.json('{"k":["a\\nb",false,-2.5]}').k[1]=='a\nb')
assert(K.weighted(KnoxQuestData.tables.starter_crate.entries,0.4).count==2)
assert(K.weighted(KnoxQuestData.tables.starter_crate.entries,0.75).item=='Base.Battery')
assert(not K.unlocked(KnoxQuestData.quests.joinery,{bench=true}))
load("server/KnoxQuest_ServerState")
load('server/KnoxQuest_ServerTeams')
load('server/KnoxQuest_ServerEditor')
load("server/KnoxQuest_ServerNet")
local p=player("tester")
local function command(cmd,q,t,r,c)
    return KnoxQuestServer.handle(p,cmd,{questId=q,taskId=t,rewardId=r,choiceIndex=c,admin=true,username="other"})
end
command("request_sync")
assert(packets.snapshot.serverActive and saved.tester and not saved.other)
assert(packets.snapshot.canEdit==false and packets.snapshot.revision==0,'missing editor authorization on sync')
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
assert((KnoxQuestServer.context(user).held or {})['ex_water:t1']==500,'half-liter preview on a consume task')
command('submit_task','ex_water','t1')
assert(fluid.amount==0.5 and not saved.fluid.done.ex_water)
fluid.amount=1.5
command('check_inventory')
assert(fluid.amount==1.5 and not saved.fluid.done.ex_water)
    command('submit_task','ex_water','t1')
command('submit_task','ex_water','t1')
assert(fluid.amount==0.5 and saved.fluid.done.ex_water)
task.consume=nil
local drinker=player('partial_drink')
drinker:getInventory():AddItem(instanceItem('Base.WaterBottle')).fluid=fluid
p=drinker
fluid.amount=0.9
command('submit_task','ex_welcome','t_read_intro')
command('submit_task','ex_water','t1')
assert((KnoxQuestServer.context(drinker).held or {})['ex_water:t1']==900 and not saved.partial_drink.done.ex_water,'partial fluid check')
local incoming={'submit_task:ex_welcome:t_read_intro','claim_reward:ex_welcome:r0'}
local replies={}
KnoxQuestBridge={isOverlayOpen=function() return false end, disconnect=function() end,
    installedRevision=function() return '0' end,
    suppressAllAutoclaim=function() return true end,
    pollIntent=function() return table.remove(incoming,1) end,
    receive=function(cmd,data) replies[cmd]=data end}
function getSpecificPlayer() return p end
do
    assert(files['media/lua/client/KnoxQuest_LootLookup.lua'],'missing loot lookup')
    load('client/KnoxQuest_LootLookup')
    assert(KnoxQuestLootLookup.find('Base.Nails')==nil,'024 missing tables')
    local bad=setmetatable({},{__index=function() error('broken mod') end})
    ProceduralDistributions={list={Broken=bad,GarageTools={items={'Nails',4,'Base.Nails',8,'Demo.Nails',99,'Nails','invalid','Nails'}},
        Cabinet={junk={items={'Demo.Paste',5}}},Odd={items=42,junk='no'}}}
    SuburbsDistributions={warehouse={crate={items={'Nails',2},junk={items={'Base.Nails',4}}},bad=false}}
    assert(not KnoxQuestLootLookup.find('Base.Nails'),'024 partial tables')
    local trunk={items={'Nails',9}}
    VehicleDistributions={Trunk=trunk,[1]={Car={Normal={TruckBed=trunk}}}}
    trunk.cycle=trunk
    for i=1,14 do ProceduralDistributions.list['Store'..i]={items={'Pen',i}} end
    for _,name in ipairs({'KitchenCannedFood','KitchenDishes','KitchenPots','KitchenPots\t','KitchenPots\n'}) do
        ProceduralDistributions.list[name]={items={'TinOpener',8}}
    end
    local findLoot=KnoxQuestLootLookup.find
    local nails=findLoot('Base.Nails')
    assert(#nails==3 and nails[1].key=='GarageTools' and nails[1].weight==12)
    assert(nails[2].key=='Vehicle:Trunk' and nails[3].key=='warehouse:crate' and nails[3].weight==6)
    assert(#findLoot('Demo.Nails')==1 and findLoot('Demo.Paste')[1].weight==5)
    local pens=findLoot('Pen')
    local cans=findLoot('TinOpener')
    assert(#cans==3 and cans[1].key=='KitchenCannedFood' and cans[2].key=='KitchenDishes' and cans[3].key=='KitchenPots')
    assert(#pens==10 and pens[1].weight==14 and pens[10].weight==5)
    trunk.items={}
    assert(#findLoot('Nails')==3,'repeated lookup scanned the tables again')
end
load('client/KnoxQuest_Bridge')
local function roomLabels()
    local lookup=KnoxQuestLootLookup
    local function find(name)
        for i=1,300 do local result=lookup.find(name); if result then return result end end
        error('024 lookup stalled: '..name)
    end
    lookup.reset()
    assert(#distributions==13,'vanilla B42 distribution files')
    for _,run in ipairs(distributions) do run() end
    local soap=find('Base.Soap2')
    local spots={}
    for _,spot in ipairs(soap) do
        local key=string.match(spot.key,'^[^|]+')
        assert(not spots[key] and #spot.key<=256,'017 inflated or truncated source '..spot.key)
        spots[key]=spot
    end
    assert(#soap==10 and spots.GigamartBathing.weight==30 and spots.GigamartToiletries.weight==30,'017 soap weights')
    assert(spots.GigamartBathing.key=='GigamartBathing|gigamart:shelves' and
        string.find(spots.GigamartToiletries.key,'GigamartToiletries|gigamart:shelves',1,true)==1
        and string.find(spots.GigamartToiletries.key,'|generalstore:shelves',1,true),'017 incorrect procList join')
    local en=K.json(files['media/lua/shared/Translate/EN/IG_UI.json'])
    local ru=K.json(files['media/lua/shared/Translate/RU/IG_UI.json'])
    local function label(key)
        local id='IGUI_KnoxQuest_Place_'..key
        assert(en[id] and ru[id] and #ru[id]>0 and #en[id]>0,'022 missing '..key)
        return ru[id]
    end
    for key in pairs(en) do assert(ru[key],key) end
    for key in pairs(ru) do assert(en[key],key) end
    local seen={}
    for key,spot in pairs(spots) do
        local text=label(key)
        assert(not seen[text],'022 indistinguishable soap source '..key); seen[text]=true
        for room,bin in string.gmatch(spot.key,'|([^:|]+):([^|]+)') do label('Room_'..room); label('Bin_'..bin) end
    end
    local roots='Crate All Bag University Serving Clothing Car Safehouse Produce Store Key Fridge Gun Sport Wild Liquor Music Bakery Laundry Spiffos Butcher Freezer Bin Comic Electronic Knife Prison Bar Bedroom Cafe Cafeteria Drug Jewelry Magazine Ranger Ammo Golf Jays Living Medieval Shotgun Tool Anthropology Art Backstage Chinese Classroom Gym Hollow Pizza Post Sushi Tobacco Band Brewery'
    local n=0
    for root in string.gmatch(roots,'%S+') do label(root); n=n+1 end
    assert(n==55,'022 roots')
    local tackle={}
    for _,spot in ipairs(find('Base.FishingTackle')) do tackle[spot.key]=spot.weight end
    assert(tackle['Vehicle:FishermanGloveBox']==30 and tackle['Vehicle:FishermanSeatFront']==30
        and label('GloveBox')~=label('SeatFront'),'022 fishing tackle compartments')
    for _,tag in ipairs({'GloveBox','Seat','SeatFront','SeatRear','TruckBed','TrunkStandard','TrunkSports','TrunkHeavy',
        'Vehicle_Fisherman','Room_electronicstore','Bin_other','CrateGenerator','FloorGenerator','FloorGeneratorHint'}) do label(tag) end
    for _,key in ipairs({'shed','garage','garagestorage','storageunit','farmstorage'}) do label('Room_'..key) end
    for _,suffix in ipairs({'','_Blue','_Yellow','_Old'}) do
        local rows=find('Base.Generator'..suffix)
        assert(#rows==(suffix=='' and 10 or 2) and rows[1].key=='Floor:Generator' and rows[1].weight==0,'017 floor '..suffix)
        assert(rows[2].key=='CrateGenerator|electronicstore:other' and rows[2].weight==(suffix=='_Old' and 40 or 10),'017 crate '..suffix)
        for i=3,#rows do
            local vehicle=string.match(rows[i].key,'^Vehicle:(.+)TruckBed$')
            assert(vehicle and rows[i].weight>0,'017 unexpected vehicle '..rows[i].key)
            label('Vehicle_'..vehicle)
        end
    end
    assert(#find('Demo.Generator')==0,'017 non-vanilla generator hint')
    local bridge,raw=KnoxQuestBridge,nil
    bridge.pollLoot=function() return 'Base.Generator' end
    bridge.receiveLoot=function(id,data) assert(id=='Base.Generator'); raw=data end
    Events.OnPreUIDraw.fire()
    assert(string.find(raw,'Floor:Generator\t0\nCrateGenerator|electronicstore:other\t10',1,true)==1,'017 bridge encoding')
    lookup.reset()
    local long=string.rep('x',245)
    ProceduralDistributions={list={[long]={items={'Demo.Pen',1}}}}
    SuburbsDistributions={warehouse={counter={procList={{name=long}}}}}
    assert(find('Demo.Pen')[1].key==long,'017 truncated a raw key to add a room')
    lookup.reset()
end
do
    local bridge=KnoxQuestBridge
    local result
    bridge.pollLoot=function() return 'Base.Nails' end
    bridge.receiveLoot=function(id,raw) assert(id=='Base.Nails'); result=raw end
    Events.OnPreUIDraw.fire()
    assert(string.find(result,'GarageTools',1,true))
    roomLabels()
    bridge.receiveLoot=function(id,raw) assert(id=='Base.Nails'); result=raw end
    bridge.pollLoot=function() return 'Base.Nails' end
    Events.OnMainMenuEnter.fire()
    ProceduralDistributions,SuburbsDistributions,VehicleDistributions=nil,nil,nil
    result=nil
    Events.OnPreUIDraw.fire()
    assert(not result,'024 menu cached unavailable data')
    local calls=0
    ProceduralDistributions={list={}}
    for i=1,300 do ProceduralDistributions.list['Room'..i]={items={'Nails',i}} end
    bridge.pollLoot=function() calls=calls+1 end
    SuburbsDistributions={room={}}
    VehicleDistributions={}
    for i=1,10 do Events.OnPreUIDraw.fire() end
    assert(not result,'024 partial index frozen')
    VehicleDistributions.Trunk={items={'Nails',1000}}
    local find=KnoxQuestLootLookup.find
    KnoxQuestLootLookup.find=function() error('transient lookup failure') end
    Events.OnPreUIDraw.fire()
    assert(not result,'024 exception cached as empty')
    KnoxQuestLootLookup.find=find
    time=time+1100; Events.OnPreUIDraw.fire()
    assert(not result,'large distribution index blocked a single callback')
    ProceduralDistributions={list={Room301={items={'Nails',301}}}}
    for i=1,20 do if not result then Events.OnPreUIDraw.fire() end end
    assert(calls>0 and result and string.find(result,'Room301',1,true) and not string.find(result,'Room300',1,true)
        and string.find(result,'Vehicle:Trunk',1,true),'024 retry or partial replacement')
    result=nil
    bridge.pollLoot=function() return 'Unknown' end
    bridge.receiveLoot=function(id,raw) assert(id=='Unknown'); result=raw end
    Events.OnPreUIDraw.fire(); assert(result=='','024 completed empty result')
    ProceduralDistributions,SuburbsDistributions,VehicleDistributions=nil,nil,nil
    Events.OnMainMenuEnter.fire()
    bridge.pollLoot=nil
end
local clientTick=Events.OnTick.fire
do
    local bridge,log,warnings=KnoxQuestBridge,print,0
    print=function(message) if message=='[KnoxQuest] Bridge unavailable' then warnings=warnings+1 end end
    Events.OnGameStart.fire()
    assert(warnings==0,'healthy bridge warning')
    KnoxQuestBridge=nil
    Events.OnGameStart.fire()
    clientTick(); clientTick()
    assert(warnings==1,'missing or repeated bridge warning')
    KnoxQuestBridge,print=bridge,log
end
p=player('local')
Events.OnTick.fire()
assert(replies.admin_snapshot and replies.reward_claimed=='c:ex_welcome:r0=1' and #p:getInventory().items==2)
assert(replies.editor_access=='true:0:0','SP editor unavailable')
assert(saved['local'].suppressAllAutoclaim==true,'missing sync preference')
do
    local speed,reads,writes,open=3,0,0,false
    function getGameSpeed() reads=reads+1; return speed end
    function setGameSpeed(n) writes=writes+1; speed=n end
    function KnoxQuestBridge.pauseInSingleplayer() return true end
    function KnoxQuestBridge.isOverlayOpen() return open end
    local function pauseTick(visible) open=visible; Events.OnTickEvenPaused.fire() end
    incoming={'suppress_autoclaim:false'}
    pauseTick(true); pauseTick(true)
    assert(speed==0 and writes==1 and #incoming==0 and not saved['local'].suppressAllAutoclaim,'paused book stalled or rewrote speed')
    pauseTick(false); assert(speed==3 and writes==2,'failed to restore fast-forward')
    speed=0; pauseTick(true); pauseTick(false)
    assert(speed==0 and writes==2,'book took ownership of an existing pause')
    -- P1-6: manual SP F2 pause (pauseInSingleplayer=false, resumeSpeed=nil) must still drain intents.
    function KnoxQuestBridge.pauseInSingleplayer() return false end
    incoming={'suppress_autoclaim:true'}
    speed=0; pauseTick(true)
    assert(speed==0 and writes==2 and #incoming==0 and saved['local'].suppressAllAutoclaim==true,'P1-6: manual SP pause stalled intent drain')
    incoming={'suppress_autoclaim:false'}
    pauseTick(true)
    assert(#incoming==0 and saved['local'].suppressAllAutoclaim==false,'P1-6: manual SP pause failed second drain')
    pauseTick(false)
    function KnoxQuestBridge.pauseInSingleplayer() return true end
    local before,client=reads,isClient
    speed=2; mp=true; pauseTick(true); pauseTick(false); mp=false
    isClient=function() return true end; pauseTick(true); pauseTick(false); isClient=client
    assert(reads==before and writes==2 and speed==2,'multiplayer touched game speed')
    getGameSpeed,setGameSpeed,KnoxQuestBridge.pauseInSingleplayer=nil,nil,nil
end
Events.OnTick.fire()
assert(#p:getInventory().items==2)
assert(saved['local'].suppressAllAutoclaim==false,'toggle did not re-enable autoclaim')
incoming={'suppress_autoclaim:true'}; Events.OnTick.fire()
assert(saved['local'].suppressAllAutoclaim==true and not saved.tester.suppressAllAutoclaim,'toggle not bound to sender')
KnoxQuestBridge.suppressAllAutoclaim=nil
p=player('replacement')
p.slot='local'
Events.OnTick.fire()
assert(saved['local'].suppressAllAutoclaim==true,'missing optional bridge getter cleared preference')
incoming={'suppress_autoclaim:false'}; Events.OnTick.fire()
command('claim_reward','ex_welcome',nil,'r0')
assert(#p:getInventory().items==0 and KnoxQuestServer.context(p).state.done.ex_welcome)
local S,D=KnoxQuestServer,KnoxQuestData
do
    mp=true
    local who=player('chapter_claims')
    local c=S.context(who)
    c.done.ex_welcome,c.done.triage,c.done.clean=true,true,true
    c.progress['triage:spare']=1
    local function send(cmd,id,revision)
        Events.OnClientCommand.fire('KnoxQuest',cmd,who,{questId=id,revision=revision or S.editor.revision,
            chapterId='getting_started',rewardId='r0',choiceIndex=1})
    end
    local function count() return #who:getInventory().items end
    send('claim_chapter')
    for _,id in ipairs({'','invalid','first_aid',123,{}}) do time=time+150; send('claim_chapter',id) end
    time=time+150; send('claim_chapter','triage',S.editor.revision+1)
    assert(count()==0 and who.xp==0,'invalid, missing or stale chapter representative')
    time=time+150; send('claim_chapter','triage'); send('claim_all')
    assert(count()==1 and who.xp==50 and c.claims['clean:r0'] and c.claims['triage:aid_xp']
        and not c.claims['triage:r0'] and not c.claims['ex_welcome:r0'],'chapter scope, choices or shared limit')
    time=time+150; send('claim_chapter','clean')
    assert(count()==1 and who.xp==50,'chapter replay')
    time=time+150; send('claim_chapter','ex_welcome')
    assert(count()==4 and c.claims['ex_welcome:r0'] and c.claims['ex_welcome:r1'],'second chapter')
    time=time+150; send('claim_all')
    assert(count()==4 and who.xp==50 and not c.claims['triage:r0'],'bulk replay or auto-choice')
    for _,first in ipairs({'claim_all','claim_chapter'}) do
        who=player('boundary_'..first)
        c=S.context(who)
        local second=first=='claim_all' and 'claim_chapter' or 'claim_all'
        send('check_inventory')
        time=time+999; send(first,'triage')
        c.done.ex_welcome=true
        time=time+1; send(second,'ex_welcome')
        assert(count()==0,'bulk cooldown crossed a second: '..first)
        time=time+149; send(second,'ex_welcome')
        assert(count()==3,'bulk cooldown did not expire: '..first)
    end
    mp=false
end
do
    mp=true
    local a,b=player('delta_one'),player('delta_two')
    local shared={data='t:fixture=1'}
    S.snapshot(a,S.context(a)); local base=packets.snapshot.sequence
    S.snapshot(b,S.context(b))
    for i,cmd in ipairs({'progress_delta','reward_claimed','quest_completed','quest_reset','team_optional','reward_ready','online_players'}) do
        S.send(a,cmd,shared)
        assert(packets[cmd].afterSnapshot==base and packets[cmd].deltaSeq==i,'008 combined delta '..cmd)
        S.send(a,'track_loot',{enabled=true})
        assert(packets.track_loot.deltaSeq==i,'008 track_loot consumed a progress number')
    end
    S.send(b,'progress_delta',shared)
    assert(packets.progress_delta.deltaSeq==1 and not shared.deltaSeq,'008 recipient isolation')
    S.snapshot(a,S.context(a)); S.send(a,'track_loot',{enabled=false}); S.send(a,'quest_reset',shared)
    assert(packets.track_loot.deltaSeq==1 and packets.quest_reset.deltaSeq==1 and packets.quest_reset.afterSnapshot>base,'008 snapshot reset')
    mp=false
end
function getPlayer() return p end
function p:getX() return self.x or 0 end
function p:getY() return 0 end
function p:getZ() return 0 end
function p:getVehicle() return self.vehicle end
ISPickupFishAction={PickupFishUpdate=function(a) a.fishInInv=true end}
ISFixGenerator={complete=function(a) a.generator.condition=50; return true end}
ISFeedAnimalFromHand={complete=function(a) return true end}
ISBarricadeAction={complete=function(a) return true end}
ISBuildIsoEntity={create=function(a)
    if a.invalid then return false end
    if a.noMaterials then return end
    local square=a.square or {objects=list({}),getObjects=function(self) return self.objects end}
    for i=1,a.tiles or 1 do ISBuildIsoEntity.setInfo(a,square) end
end,setInfo=function(a,square)
    if a.objectInfo:getScript():getOnCreate()~='BuildRecipeCode.barricade.OnCreate' then
        if not a.noPlacement then square.objects[1]={class='IsoThumpable'} end
        return
    end
    local temporary={getSquare=function() return square end,hasModData=function() return false end}
    BuildRecipeCode.barricade.OnCreate({character=a.character,thumpable=temporary,craftRecipeData=a.craftRecipe,facing='n'})
end}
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
ISKillAnimal={complete=function(a) return true end}
ISDropVehicleItemAction={complete=function(a) a.character:getInventory():Remove(a.item); return true end}
ISDropWorldItemAction={complete=ISDropVehicleItemAction.complete}
ISBaseTimedAction={derive=function() return {} end}
loadModule('vanilla/shared/Entity/TimedActions/ISHandcraftAction')()
loadModule('vanilla/shared/TimedActions/ISCraftAction')()
do
    local perform=ISHandcraftAction.performRecipe
    function ISHandcraftAction:performRecipe()
        if self.inspect then self.observed=self.logic:getRecipeData() end
        if self.cancel then return false end
        return perform(self)
    end
end
ISBaseTimedAction.perform=function() end
ISInventoryPage={dirtyUI=function() end}
ArrayList={new=function() return list({}) end}
RecipeManager={}
local function handcraft(who,success,products)
    local logic={calls=0,created=list({})}
    function logic:performCurrentRecipe()
        self.calls=self.calls+1
        if success then self.created=list(products or {}) end
        return success
    end
    function logic:getCreatedOutputItems(items)
        for _,item in ipairs(self.created) do items[#items+1]=item end
    end
    function logic:getRecipeData() return self end
    function logic:getAllCreatedItems() return self.created end
    function logic:getAllConsumedItems() return list({}) end
    function logic:luaCallOnCreate() end
    function logic:processDestroyAndUsedItems() end
    return setmetatable({character=who,logic=logic,eatPercentage=0,craftRecipe={getName=function() return 'SawLogs' end}},
        {__index=ISHandcraftAction})
end
loadModule('vanilla/server/BuildRecipeCode/buildRecipeCode')()
loadModule('vanilla/server/Farming/farmingCommands')()
loadModule('vanilla/shared/Farming/TimedActions/ISWaterPlantAction')()
for _,name in ipairs({'ISPetAnimal','ISButcherAnimal','ISRemoveMeatFromAnimal'}) do
    loadModule('vanilla/shared/TimedActions/Animals/'..name)()
end
ISWaterPlantAction.start=function() end
ISWaterPlantAction.stop=function() end
ButcheringUtil={butcherAnimalFromGround=function(body,who)
    if body.unsupported then return end
    if not body.empty then who:getInventory():AddItem(instanceItem('Base.Meat')) end
    if body.remove then body.index=-1 else body.data.parts=nil end
end}
local function corpse()
    local body={class='IsoDeadBody',index=0,data={parts=true,AnimalType='sheep',BloodQty=0}}
    function body:getStaticMovingObjectIndex() return self.index end
    function body:getModData() return self.data end
    function body:getAnimalType() return self.data.AnimalType end
    function body:getTypeAndBreed() return 'sheep' end
    function body:transmitModData() end
    return body
end
load('server/KnoxQuest_Trackers')
Events.OnGameStart.fire()
do
    mp=true
    local order,quests=D.order,D.quests
    local q={id='craft',tasks={
        {id='any',type='CRAFT',count=20},{id='saw',type='CRAFT',target='SawLogs',count=20},
        {id='jar',type='CRAFT',item='Base.EmptyJar',count=20},{id='lid',type='CRAFT',target='Base.JarLid',count=20},
        {id='both',type='CRAFT',items={'Base.EmptyJar','Base.JarLid'},count=20},
        {id='recipe',type='CRAFT',target='OpenBoxOfJars',item='Base.JarLid',count=20},
        {id='old',type='CRAFT',item='Base.Pen',count=20},{id='build',type='BUILD',action='ENTITY',count=20}}}
    D.order,D.quests={q},{craft=q}
    local who=player('dedicated_craft')
    assert(type(who:getPlayerCraftHistory():getCraftHistoryFor('SawLogs'))=='userdata','real B42 craft history entry required')
    local c=S.context(who)
    local action=handcraft(who,true,{instanceItem('Base.Plank')})
    local log,warning=print,nil
    print=function(message) if string.find(message,'Tracker skipped',1,true) then warning=message end end
    local result=action:complete()
    print=log
    assert(not warning,tostring(warning))
    assert(result and action.logic.calls==1 and c.progress['craft:saw']==1,'dedicated handcraft')
    local function expect(id,n)
        local value=c.progress['craft:'..id] or 0
        assert(value==n,'craft '..id..': expected '..n..', got '..value)
    end
    local function jars() return {instanceItem('Base.EmptyJar'),instanceItem('Base.JarLid'),instanceItem('Base.JarLid')} end
    local recipe={getName=function() return 'OpenBoxOfJars' end}
    recipe.getOriginalname=recipe.getName
    local function products(n)
        expect('jar',n); expect('lid',n); expect('both',n); expect('recipe',n); expect('old',0)
    end
    for _,server in ipairs({true,false}) do
        mp=server
        local n=server and 0 or 1
        local failed=handcraft(who,false)
        failed.logic.created=list(jars())
        if not server then failed:perform() end
        assert(failed:complete() and failed.logic.calls==1)
        expect('any',1+n); products(n)
        local batch=handcraft(who,true,jars())
        local logic=batch.logic
        batch.craftRecipe,batch.inspect=recipe,true
        if not server then batch:perform() end
        assert(batch:complete() and batch.logic==logic and batch.observed==logic and logic.calls==1)
        products(n+1); expect('any',2+n)
        batch:performRecipe()
        products(n+1); expect('any',2+n)
    end
    mp=true
    local broken=handcraft(who,true)
    local logic=broken.logic
    broken.cancel=true
    assert(broken:performRecipe()==false and broken.logic==logic and logic.calls==0)
    broken.cancel=nil
    function logic:performCurrentRecipe() error('craft engine exception') end
    local ok,err=pcall(broken.complete,broken)
    assert(not ok and string.find(tostring(err),'craft engine exception',1,true) and broken.logic==logic)
    expect('any',3)
    local floor=container()
    function floor:getType() return 'floor' end
    function who:getCurrentSquare() return {AddWorldInventoryItem=function() end} end
    function who:getX() return 0 end
    who.getY,who.getZ=who.getX,who.getX
    who:getInventory().getType=function() return 'inventory' end
    local oldRand=ZombRandFloat
    ZombRandFloat=function() return 0.1 end
    -- B42.23 ItemRecipe.perform returns null. Exercise the vanilla Lua delivery branches with supplied products.
    RecipeManager.PerformMakeItem=function() return list(jars()) end
    local legacy={character=who,recipe=recipe,container=who:getInventory()}
    assert(ISCraftAction.complete(legacy)); products(3); expect('any',4)
    floor:AddItem(instanceItem('Base.Pen'))
    for i=1,3 do floor:AddItem(instanceItem('Base.BoxOfJars')) end
    legacy={character=who,recipe=recipe,container=floor}
    RecipeManager.PerformMakeItem=function()
        for i=1,3 do floor:Remove(floor.items[2]) end
        return list(jars())
    end
    assert(ISCraftAction.complete(legacy) and #floor.items==4); products(4); expect('any',5)
    RecipeManager.PerformMakeItem=function() end
    assert(ISCraftAction.complete({character=who,recipe=recipe,container=floor})); products(4); expect('any',5)
    ZombRandFloat=oldRand
    local build={character=who,objectInfo={getScript=function() return {getName=recipe.getName,getOnCreate=function() end} end},
        square={objects=list({{}}),getObjects=function(self) return self.objects end},tiles=2}
    for _,key in ipairs({'invalid','noMaterials','noPlacement'}) do
        build[key]=true; ISBuildIsoEntity.create(build); build[key]=nil; expect('build',0)
    end
    ISBuildIsoEntity.create(build); expect('build',1)
    ISBuildIsoEntity.create(build); expect('build',2)
    D.order,D.quests,mp=order,quests,false
end
command('submit_task','bench','t0')
local tracker=S.context(p).state
assert(tracker.claims['bench:r0'] and #p:getInventory().items==10,'client toggle failed to resume automatic grants')
local make=handcraft(p,false)
make:perform()
assert(not tracker.done.sawing)
make=handcraft(p,true)
make:perform()
assert(tracker.done.sawing and not tracker.done.joinery)
p.level=2
Events.AddXP.fire(p,'Woodwork',1)
assert(tracker.done.joinery)
local crateScript={getName=function() return 'Wood_Crate_Lvl1' end,getOnCreate=function() end}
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
    if a.moveGroup then return a:moveGroup() end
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
    getMilkQuantity=function(self) return self.milk end,getWoolQuantity=function(self) return self.wool end,petAnimal=function() end}
ISMilkAnimal.milk({character=p,animal=animal})
ISShearAnimal.update({character=p,animal=animal})
ISPetAnimal.complete({character=p,animal=animal})
ISKillAnimal.complete({character=p,animal=animal})
ISButcherAnimal.complete({character=p,body=corpse()})
table.remove(p:getInventory().items)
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
    D.tableOwners.title_box='example_pack'
    local box=c:getInventory():AddItem(instanceItem('KnoxQuest.LootCrate'))
    box.data.KnoxQuestTable='title_box'
    saved.C.crates[tostring(box.id)]={id='title_box',item=box.name,pack='example_pack',mod='KnoxQuest'}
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
local function dedicated()
    local world,order,quests,house,players=saved,D.order,D.quests,SafeHouse,getOnlinePlayers
    mp,saved,D.order,D.quests=true,{},{},{}
    assert(isServer() and not isClient())
    local a,b=player('North'),player('South')
    local online=list({a,b})
    function getOnlinePlayers() return online end
    local function send(who,cmd,args)
        Events.OnClientCommand.fire('KnoxQuest',cmd,who,args or {})
    end
    local function add(id,task)
        task.id='t'
        local q={id=id,tasks={task}}
        D.quests[id]=q; D.order[#D.order+1]=q
        return q
    end
    local kill=add('hunt',{type='KILL'})
    kill.tasks[2]={id='bonus',type='CHECKMARK',optional=true}
    kill.rewards={{id='mine',type='ITEM',item='Base.Pencil',teamReward=false},
        {id='ours',type='ITEM',item='Base.Saw',teamReward=true},{id='unlock',type='STAGE',stage='camp'}}
    add('tool',{type='ITEM',item='Base.Hammer',consume=true})
    add('drink',{type='FLUID',fluid='Water'})
    add('saw',{type='CRAFT',target='SawLogs'})
    add('train',{type='SKILL',perk='Woodwork',level=2})
    add('camp',{type='STAGE',stage='camp'})
    add('again',{type='CHECKMARK'}).repeatable=true
    send(a,'request_sync'); send(b,'request_sync')
    assert(string.find(a.messages.snapshot,'o:0=South;',1,true) and not string.find(a.messages.snapshot,'o:0=North;',1,true)
        and string.find(b.messages.snapshot,'o:0=North;',1,true),'dedicated picker: both endpoints')
    send(a,'team_create',{name='Camp;%'})
    send(a,'team_invite',{target='South'})
    assert(string.find(b.messages.snapshot,'j:t1=North;',1,true),'invite toast missing')
    for _,owner in ipairs({'North','South'}) do
        time=time+2000
        send(b,'team_decline',{teamId='t1'})
        SafeHouse={hasSafehouse=function(name)
            assert(name=='North')
            return {getOwner=function() return owner end,getPlayers=function() return list({owner=='North' and 'South' or 'North'}) end}
        end}
        b.messages={}; send(a,'team_invite_safehouse')
        assert(string.find(b.messages.snapshot,'j:t1=North;',1,true),'safehouse invitation: '..owner)
    end
    online=list({a}); send(a,'team_online'); assert(a.messages.online_players=='')
    saved=copySave(saved); b=player('South'); online=list({b,a}); time=time+200
    send(b,'request_sync'); assert(string.find(b.messages.snapshot,'i:t1=Camp%3B%25;',1,true) and not string.find(b.messages.snapshot,'j:t1=',1,true))
    send(b,'team_accept',{teamId='t1'}); assert(not string.find(a.messages.snapshot,'o:0=',1,true))
    local function submit(id,t) send(a,'submit_task',{questId=id,taskId=t or 't'}) end
    local function claim(who,r) send(who,'claim_reward',{questId='hunt',rewardId=r}) end
    local function completed(id,n)
        assert(b.log['progress_delta:t:'..id..':t='..(n or '1')] and b.log['quest_completed:d:'..id..'=1'],'live progress: '..id)
        b.log={}
    end
    b.log={}
    local victim=zombie(); function victim:getAttackedBy() return a end
    Events.OnZombieDead.fire(victim); completed('hunt')
    submit('hunt','bonus'); assert(b.log['team_optional:hunt:bonus'] and b.log['progress_delta:t:hunt:bonus=1'])
    a:getInventory():AddItem(instanceItem('Base.Hammer')); submit('tool'); completed('tool')
    assert(#a:getInventory().items==0 and not b.log['progress_delta:h:tool:t=1'])
    a:getInventory():AddItem(instanceItem('Base.WaterBottle')).fluid=fluid; fluid.amount=1
    submit('drink'); completed('drink')
    handcraft(a,true):complete(); completed('saw')
    a.level=2; Events.AddXP.fire(a,'Woodwork',1); completed('train','2')
    claim(a,'unlock'); completed('camp')
    claim(a,'mine'); claim(a,'mine'); assert(not b.log['reward_claimed:c:hunt:mine=1'])
    claim(b,'mine'); claim(b,'mine'); assert(#a:getInventory().items==2 and #b:getInventory().items==1)
    local grant=Actions.addOrDropItem
    Actions.addOrDropItem=function(who,item) claim(b,'ours'); grant(who,item) end
    claim(a,'ours'); Actions.addOrDropItem=grant; claim(b,'ours')
    assert(#a:getInventory().items==3 and #b:getInventory().items==1 and b.log['reward_claimed:c:hunt:ours=1'])
    D.quests.again.rewards={{id='reserved',type='ITEM',item='Base.Saw',teamReward=true},
        {id='own',type='ITEM',item='Base.Pencil'}}
    submit('again'); completed('again')
    Actions.addOrDropItem=function() error('Interrupted grant') end
    send(a,'claim_reward',{questId='again',rewardId='reserved'})
    send(a,'claim_reward',{questId='again',rewardId='own'})
    Actions.addOrDropItem=grant
    time=time+2100; Events.OnTick.fire()
    assert(b.log['quest_reset:again'] and a.messages.quest_reset=='again','missing live reset')
    for _,who in ipairs({a,b}) do
        assert(string.find(who.messages.snapshot,'c:again:reserved=1;',1,true),'uncertain team grant lost at expiry')
        assert((string.find(who.messages.snapshot,'c:again:own=1;',1,true)~=nil)==(who==a),'personal pending key leaked or lost')
    end
    submit('again'); completed('again')
    send(b,'claim_reward',{questId='again',rewardId='reserved'}); assert(#b:getInventory().items==1)
    local other=add('hidden',{type='CHECKMARK'})
    other.packId='guide'; other.rewards={{id='gift',type='ITEM',item='Base.Pencil'}}
    submit('hidden'); send(a,'claim_all',{excludePacks='guide'})
    assert(#a:getInventory().items==3,'bulk collection included a hidden pack')
    time=time+200; send(a,'claim_all'); assert(#a:getInventory().items==4)
    function b:isDead() return true end
    b.messages={}; send(b,'request_sync'); assert(not b.messages.snapshot)
    b=player('South'); online=list({b,a}); time=time+200; send(b,'request_sync')
    for _,token in ipairs({'m:0=North;','d:hunt=1;','d:train=1;','c:hunt:ours=1;','c:hunt:mine=1;'}) do
        assert(string.find(b.messages.snapshot,token,1,true),'respawn lost '..token)
    end
    claim(b,'ours'); claim(b,'mine'); assert(#b:getInventory().items==0)
    -- Drive the remaining tracker hooks with a second online recipient and a non-member.
    local peer,guest=player('West'),player('East')
    online=list({peer,a,guest,b}); send(peer,'request_sync'); send(a,'team_invite',{target='West'}); send(peer,'team_accept',{teamId='t1'})
    local types={'BUILD','EAT','SURVIVE','ANIMAL','LOOT','VISIT','READ','FARM','FISH','HARVEST','REPAIR','DRIVE','HEAL'}
    for _,kind in ipairs(types) do add(string.lower(kind),{type=kind}) end
    D.quests.visit.tasks[1].x=5; D.quests.visit.tasks[1].y=0
    for _,who in ipairs(online) do
        who.log={}; who.getX,who.getY,who.getZ,who.getVehicle=make.character.getX,make.character.getY,make.character.getZ,make.character.getVehicle
        S.context(who).active=nil
    end
    function a:getHoursSurvived() return 24 end
    a.vehicle={getDriver=function() return a end,getScriptName=function() return 'Base.Car' end}
    Events.EveryOneMinute.fire(); Events.OnEnterVehicle.fire(a); a.x=5; time=time+2100; Events.OnTick.fire()
    ISBuildIsoEntity.create({character=a,craftRecipe=crateScript,objectInfo={getScript=function() return crateScript end}})
    ISPetAnimal.complete({character=a,animal=animal})
    ISReadABook.complete({character=a,item=instanceItem('Base.Book')})
    ISApplyBandage.complete({character=a,doIt=true})
    generator.condition=1; ISFixGenerator.complete({character=a,generator=generator})
    local fish=a:getInventory():AddItem(instanceItem('Base.Fish')); fish.data.fishing_FishSize=1
    ISPickupFishAction.PickupFishUpdate({character=a,item=fish}); ISEatFoodAction.complete({character=a,item=fish,percentage=1})
    plant.state='plow'; ISSeedActionNew.complete({character=a,plant=plant,typeOfSeed='Potato'}); ISHarvestPlantAction.complete({character=a,plant=plant})
    saw.data.KnoxQuestSeen=nil
    send(a,'loot_source',{x=5,y=0,z=0,itemId=saw.id}); a:getInventory():AddItem(saw); send(a,'loot',{itemId=saw.id})
    for _,kind in ipairs(types) do
        local id=string.lower(kind)
        for _,who in ipairs({b,peer}) do
            assert(who.log['progress_delta:t:'..id..':t=1'] and who.log['quest_completed:d:'..id..'=1'],'peer broadcast: '..kind)
        end
        assert(not guest.log['quest_completed:d:'..id..'=1'],'non-member broadcast: '..kind)
    end
    guest.getRole=admin.getRole
    kill.rewards[#kill.rewards+1]={id='title',type='TITLE',title='North Star'}
    send(guest,'dev_complete',{questId='hunt'})
    for _,id in ipairs({'unlock','title','mine'}) do send(guest,'claim_reward',{questId='hunt',rewardId=id}) end
    local record=saved.East
    record.crates['1']={item='KnoxQuest.LootCrate'}; record.pending['hunt:uncertain']=true
    send(guest,'reset_progress')
    assert(record.stages.camp and record.titles['North Star'] and record.crates['1'] and not record.done.hunt,'permanent grant lost on reset')
    for _,id in ipairs({'unlock','title','mine','uncertain'}) do
        assert(string.find(guest.messages.snapshot,'c:hunt:'..id..'=1;',1,true),'missing reset reservation: '..id)
    end
    send(guest,'dev_complete',{questId='hunt'}); send(guest,'claim_reward',{questId='hunt',rewardId='mine'})
    assert(record.done.camp and #guest:getInventory().items==1,'recompletion lost stage gate or duplicated grant')
    saved,D.order,D.quests,SafeHouse,getOnlinePlayers=world,order,quests,house,players
end
dedicated()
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
        {id='drive',type='DRIVE',action='ARRIVE',target='Base.Car',window='20-4',x=15,y=0,z=1,radius=1},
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
    assert(not has('drive'),'wrong elevation counted for driver arrival')
    local failures={}
    q.tasks[4].z=0; q.tasks[4].target='Base.Van'; p.x=14; time=time+2100; Events.OnTick.fire()
    if has('drive') then failures[#failures+1]='029 wrong vehicle' end
    q.tasks[4].target='Base.Car'; hour=4; p.x=15; time=time+2100; Events.OnTick.fire()
    if has('drive') then failures[#failures+1]='029 outside window' end
    hour=3; p.x=14; time=time+2100; Events.OnTick.fire()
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
    local generic={id='generic',tasks={{id='any',type='FARM'},{id='seed',type='FARM',action='SEED'}}}
    local order=D.order
    D.order={generic}; D.quests.generic=generic
    S.refresh(p,ctx)
    if not ctx.trackLoot then failures[#failures+1]='028 generic FARM transfer disabled' end
    put(p:getInventory():AddItem(instanceItem('Base.Apple')))
    if ctx.progress['generic:any']~=1 then failures[#failures+1]='028 standalone generic FARM missed compost' end
    assert(not ctx.progress['generic:seed'] and not ctx.trackLoot,'028 SEED counted compost or kept transfers enabled')
    D.order,D.quests.generic=order,nil
    assert(#failures==0,table.concat(failures,', '))
end
filters()
local total=0
D.quests.eq.rewards={{type='ITEM',id='reserved',item='Base.Pencil'}}
local grant=Actions.addOrDropItem
Actions.addOrDropItem=function() total=total+1; error('Injected failure after grant') end
command('claim_reward','eq',nil,'reserved')
command('claim_reward','eq',nil,'reserved')
assert(total==1 and tracker.pending['eq:reserved'] and not tracker.claims['eq:reserved'])
Actions.addOrDropItem=grant

local function progression()
    mp=true
    local failures={}
    local function verify(ok,msg) if not ok then failures[#failures+1]=msg end end
    local function demo(fields)
        remote[base..'chapters/demo.json']='{"id":"ec","groupId":"eg",'..fields..'}'
        return pcall(D.load,{Story={extra=true}})
    end
    local quest='"quests":[{"id":"eq","tasks":[{"type":"CHECKMARK","id":"t"}]'
    verify(not demo('"sequentialTasks":1,'..quest..'}]'),'invalid chapter sequence')
    verify(not demo(string.gsub(quest,'"id":"t"','"id":"t","optional":"false"')..'}]'),'invalid optional gate')
    for _,field in ipairs({'"sequentialTasks":"false"','"hideExcludedDependents":1',
        '"maxCompletableDependents":0','"maxCompletableDependents":-1','"maxCompletableDependents":1.5','"maxCompletableDependents":"2"'}) do
        verify(not demo(quest..','..field..'}]'),'accepted '..field)
    end
    assert(demo(quest..',"sequentialTasks":true}]'))
    verify(D.quests.eq.sequentialTasks,'quest opt-in')
    assert(demo([["sequentialTasks":true,"quests":[
        {"id":"trail","tasks":[{"type":"KILL","id":"a"},{"type":"CHECKMARK","id":"extra","optional":true},
            {"type":"KILL","id":"b"}]},
        {"id":"free","sequentialTasks":false,"tasks":[{"type":"KILL","id":"a"},{"type":"KILL","id":"b"}]},
        {"id":"take","tasks":[{"type":"CHECKMARK","id":"a"},{"type":"LOOT","id":"b"}]},
        {"id":"supply","tasks":[{"type":"CHECKMARK","id":"a"},{"type":"ITEM","id":"b","item":"Base.Pencil"},
            {"type":"ITEM","id":"c","item":"Base.Pencil"},{"type":"ITEM","id":"d","item":"Base.Pencil","consume":true}]},
        {"id":"passive","tasks":[{"type":"CHECKMARK","id":"a"},{"type":"SKILL","id":"b","perk":"Woodwork"},
            {"type":"STAGE","id":"c","stage":"base"}]},
        {"id":"manual","repeatable":true,"tasks":[{"type":"CHECKMARK","id":"a"},{"type":"STAGE","id":"b","stage":"base"}]}
    ] ]]))
    local a,b=player('lead'),player('guest')
    function getOnlinePlayers() return list({a,b}) end
    local function send(who,cmd,fields)
        fields=fields or {}; fields.username=who==a and 'guest' or 'lead'; fields.admin=true
        S.handle(who,cmd,fields)
    end
    local function submit(who,id,t) send(who,'submit_task',{questId=id,taskId=t or 'a'}) end
    local function claim(who,id,r,i) send(who,'claim_reward',{questId=id,rewardId=r,choiceIndex=i}) end
    local function count(who) return #who:getInventory().items end
    local function kill(who)
        local victim=zombie(); function victim:getAttackedBy() return who end
        Events.OnZombieDead.fire(victim); Events.OnZombieDead.fire(victim)
    end
    local function create()
        send(a,'team_create',{name='Camp'}); send(b,'request_sync')
        send(a,'team_invite',{target='guest'})
        return saved.teams.t1
    end
    local function accept() send(b,'team_accept',{teamId='t1'}) end
    saved={}
    local team=create(); accept()
    local progress=team.taskProgress
    local function listed(kind,id)
        for _,e in ipairs(S.index(S.context(b))[kind] or {}) do if e.key==id then return true end end
    end
    verify(D.quests.trail.sequentialTasks and D.quests.free.sequentialTasks==false,'chapter inheritance or override')
    verify(listed('KILL','trail:a') and not listed('KILL','trail:b') and not listed('CHECKMARK','trail:extra'),'tracker revealed later task')
    send(a,'request_sync'); packets.track_loot=nil; submit(a,'take')
    verify(packets.track_loot and packets.track_loot.enabled,'loot tracker stayed off after reveal')
    submit(b,'trail','extra'); kill(a)
    verify(progress['trail:a']==1 and not progress['trail:b'] and not progress['trail:extra'] and team.completedQuests.free,'single kill or optional gate')
    verify(listed('KILL','trail:b') and listed('CHECKMARK','trail:extra'),'stale peer frontier')
    kill(b); verify(team.completedQuests.trail and not progress['trail:extra'],'optional blocked sequence')
    submit(a,'trail','extra'); verify(progress['trail:extra']==1,'late optional task')
    b:getInventory():AddItem(instanceItem('Base.Pencil'))
    send(b,'check_inventory'); submit(b,'supply','d')
    verify(count(b)==1 and not progress['supply:b'] and not progress['supply:d'],'early inventory or consumption')
    submit(a,'supply'); send(b,'check_inventory',{questId='supply'})
    verify(progress['supply:b']==1 and not progress['supply:c'],'one scan advanced twice')
    send(b,'check_inventory'); submit(b,'supply','d'); submit(b,'supply','d')
    verify(team.completedQuests.supply and count(b)==0,'ordered consumption')
    team.stages.base=true; b.level=3
    send(b,'request_sync'); submit(b,'manual','b')
    verify(not progress['passive:b'] and not progress['passive:c'] and not progress['manual:b'],'passive or explicit recheck skipped gate')
    submit(b,'passive'); verify(not progress['passive:b'],'one submit also credited skill')
    Events.AddXP.fire(b,'Woodwork',1)
    verify(progress['passive:b']==1 and not progress['passive:c'],'passive chain advanced twice')
    send(a,'request_sync'); submit(a,'manual'); submit(b,'manual','b')
    verify(team.completedQuests.passive and team.completedQuests.manual,'passive frontier did not reopen')

    assert(demo([["quests":[
        {"id":"root","maxCompletableDependents":1,"hideExcludedDependents":false,"cooldownSeconds":2,"tasks":[{"type":"CHECKMARK","id":"a"}]},
        {"id":"alt","tasks":[{"type":"CHECKMARK","id":"a"}]},
        {"id":"left","dependencies":["root","alt"],"dependencyMode":"one","cooldownSeconds":5,
            "tasks":[{"type":"KILL","id":"a"}],"rewards":[{"type":"XP","id":"r","perk":"Woodwork","amount":1}]},
        {"id":"right","dependencies":["root","alt"],"minRequiredDependencies":1,"tasks":[{"type":"KILL","id":"a"},
            {"type":"ITEM","id":"b","item":"Base.Pencil","consume":true},{"type":"CHECKMARK","id":"c"},
            {"type":"STAGE","stage":"base","id":"d"}],"rewards":[{"type":"XP","id":"r","perk":"Woodwork","amount":10}]},
        {"id":"other","dependencies":["root"],"tasks":[{"type":"CHECKMARK","id":"a"}]},
        {"id":"grandchild","dependencies":["left"],"tasks":[{"type":"CHECKMARK","id":"a"}]}
    ] ]]))
    saved={}; team=create(); accept(); progress=team.taskProgress
    submit(a,'alt'); verify(listed('KILL','right:a'),'missing alternative dependency')
    kill(a); team.stages.base=true; submit(a,'root'); submit(b,'grandchild')
    b:getInventory():AddItem(instanceItem('Base.Pencil'))
    send(b,'request_sync'); submit(b,'right','b'); submit(b,'right','c'); submit(a,'other')
    local role=b.getRole; b.getRole=admin.getRole; send(b,'dev_complete',{questId='right'}); b.getRole=role
    claim(b,'right','r'); claim(b,'left','r'); send(b,'claim_all')
    verify(team.completedQuests.left and team.completedQuests.grandchild and not team.completedQuests.other
        and not progress['right:a'] and not progress['right:b'] and not progress['right:c'] and not progress['right:d']
        and count(b)==1 and b.xp==1 and not listed('KILL','right:a'),'cap bypass or stale tracker')
    time=time+2000; submit(b,'right','c'); verify(not team.completedQuests.root and not progress['right:c'],'parent reset released child slot')
    time=time+3000; submit(b,'right','c')
    verify(not team.completedQuests.left and progress['right:c']==1 and team.completedQuests.grandchild,'child expiry kept slot')

    saved={}; team=create(); submit(a,'root'); submit(a,'other'); submit(b,'alt'); kill(b); claim(b,'left','r')
    local version,claims=team.version,saved.guest.claims
    accept()
    verify(not saved.guest.teamId and saved.guest.claims==claims and saved.guest.done.left and not team.members.guest
        and team.invites.guest and not team.playerClaims.guest and not team.completedQuests.alt and not team.taskProgress['left:a']
        and not team.expires.left and team.version==version,'conflicting join mutated state')
    time=time+5000; accept(); verify(team.members.guest and not team.completedQuests.left,'expired branch blocked join')
    saved={}; team=create(); submit(a,'alt'); kill(a); submit(b,'root'); submit(b,'other')
    time=time+5000; accept()
    verify(team.members.guest and not team.completedQuests.left and team.completedQuests.other,'offline team expiry blocked join')
    D.quests.root.maxCompletableDependents=2
    saved={}; team=create(); submit(a,'root'); submit(a,'other'); submit(b,'alt'); kill(b); accept(); submit(b,'right','c')
    verify(team.members.guest and team.completedQuests.other and team.completedQuests.left and not team.taskProgress['right:c'],'two slots or alternative cap')
    D.quests.root.maxCompletableDependents=1
    for _,id in ipairs({'left','right'}) do
        D.quests[id].tasks={{id='a',type='CHECKMARK'},{id='b',type='CHECKMARK'}}
    end
    saved={}; team=create(); submit(a,'alt'); submit(b,'alt')
    for _,id in ipairs({'left','right'}) do submit(a,id); submit(b,id,'b') end
    accept()
    verify(not team.members.guest and team.invites.guest and not team.taskProgress['left:b'] and not team.completedQuests.left
        and not team.completedQuests.right,'complementary progress exceeded cap')
    -- An automatic title grant takes a snapshot between two complementary completions.
    D.quests.alt.tasks[2]={id='b',type='CHECKMARK'}
    D.quests.alt.autoClaim=true; D.quests.alt.rewards={{id='name',type='TITLE',title='Camp'}}
    saved={}; team=create(); submit(a,'root'); submit(b,'root')
    for _,id in ipairs({'alt','left'}) do submit(a,id); submit(b,id,'b') end
    accept()
    verify(team.completedQuests.left and saved.guest.titles.Camp and listed('CHECKMARK','grandchild:a')
        and not listed('CHECKMARK','right:a'),'mid-join snapshot cached stale branches')

    -- Both permanent branches were legal before this pack acquired a cap.
    saved={}; team=create(); local legacy=S.context(b)
    legacy.done.ex_welcome=true; legacy.done.triage=true; legacy.done.clean=true; legacy.done.guard=true
    legacy.claims['guard:r0']=true
    saved=copySave(saved); team=saved.teams.t1; accept()
    verify(team.members.guest and team.completedQuests.clean and team.completedQuests.guard
        and team.playerClaims.guest['guard:r0'],'legacy completions or claims lost on join')
    send(b,'team_leave'); claim(b,'guard','r0')
    verify(saved.guest.claims['guard:r0'] and saved.guest.done.clean and saved.guest.done.guard,'legacy split replay')

    assert(demo([["quests":[{"id":"early","autoClaim":true,"tasks":[{"type":"SKILL","id":"a","perk":"Woodwork"}],
        "rewards":[{"type":"ITEM","id":"r","item":"Base.Pencil"}]}] ]]))
    for _,suppress in ipairs({true,false}) do
        saved={}; local fresh=player('fresh'); fresh.level=2
        Events.OnCreatePlayer.fire(0,fresh)
        verify(count(fresh)==0,'passive payout before preference sync')
        send(fresh,'request_sync',{suppressAllAutoclaim=suppress}); send(fresh,'request_sync')
        verify(saved.fresh.done.early and count(fresh)==(suppress and 0 or 1),'initial preference or deferred replay')
    end

    assert(demo([["quests":[
        {"id":"camp","autoClaim":true,"tasks":[{"type":"CHECKMARK","id":"a"}],"rewards":[
            {"type":"STAGE","id":"flag","teamReward":true,"stage":"camp"},
            {"type":"XP","id":"xp","perk":"Woodwork","amount":4}]},
        {"id":"welcome","autoClaim":true,"tasks":[{"type":"STAGE","id":"a","stage":"camp"}],
            "rewards":[{"type":"ITEM","id":"r","item":"Base.Pencil"}]},
        {"id":"again","autoClaim":true,"tasks":[{"type":"CHECKMARK","id":"a"}],
            "rewards":[{"type":"ITEM","id":"r","item":"Base.Pencil"}]}
    ] ]]))
    D.quests.camp.rewards[3]={type='CHOICE',id='pick',tableId='starter_crate'}
    saved={}; a=player('lead'); b=player('guest')
    send(a,'request_sync',{suppressAllAutoclaim=true}); team=create(); accept()
    send(a,'suppress_autoclaim',{enabled='false'}); send(a,'request_sync',{suppressAllAutoclaim=0})
    submit(a,'camp')
    verify(not team.stages.camp and a.xp==0 and count(a)==0 and not team.claimedTeamRewards['camp:flag'],'sync suppression lost or invalid toggle')
    for i=1,2 do claim(a,'camp','xp'); claim(a,'camp','pick',1) end
    local picks=D.tables.starter_crate.entries[1].count
    verify(a.xp==4 and count(a)==picks and not team.stages.camp,'single reward or choice replay')
    S.index(S.context(a)); claim(b,'camp','flag')
    verify(team.stages.camp and team.completedQuests.welcome and team.claimedTeamRewards['camp:flag']
        and count(b)==1 and count(a)==picks and a.messages.reward_claimed=='c:camp:flag=1'
        and a.messages.quest_completed=='d:welcome=1','peer stage or sender isolation')
    a.messages.reward_claimed=nil; claim(a,'camp','flag'); verify(not a.messages.reward_claimed,'team stage replay')
    send(b,'suppress_autoclaim',{enabled=true}); submit(b,'again')
    verify(count(b)==1 and not team.playerClaims.guest['again:r'],'toggle ignored')
    for i=1,2 do send(a,'claim_all'); send(b,'claim_all') end
    verify(a.xp==4 and b.xp==4 and count(a)==picks+2 and count(b)==2 and not team.playerClaims.guest['camp:pick'],'claim all replay or implicit choice')
    send(b,'team_leave'); saved=copySave(saved); send(b,'claim_all'); claim(b,'camp','flag'); claim(b,'camp','pick',1); claim(b,'camp','pick',2)
    verify(saved.guest.stages.camp and count(b)==2+picks and b.xp==4,'stage or choice replay after split')
    saved={}; send(a,'request_sync',{suppressAllAutoclaim=true}); send(a,'suppress_autoclaim',{enabled=false}); submit(a,'again')
    verify(count(a)==picks+3,'boolean false did not resume autoclaim')
    saved={}; a=player('lead'); a.getRole=admin.getRole; S.context(a).group.stages.camp=true
    send(a,'request_sync',{suppressAllAutoclaim=true})
    verify(saved.lead.done.welcome and count(a)==0,'sync applied preference after passive reward')
    send(a,'reset_progress'); submit(a,'again'); verify(count(a)==0,'progress reset lost autoclaim preference')
    send(a,'request_sync',{suppressAllAutoclaim=false}); submit(a,'camp')
    verify(a.xp==4 and count(a)==0 and saved.lead.done.welcome and not saved.lead.claims['welcome:r'],
        'sync false must resume new grants without back-paying a suppressed stage completion')
    claim(a,'welcome','r'); claim(a,'welcome','r'); verify(count(a)==1,'suppressed stage reward must remain claimable once')
    assert(#failures==0,table.concat(failures,', '))
end
progression()

local function savedKey(message,transfer)
    local key,ack=string.match(assert(message,'missing save confirmation'),'^([^:]+:[0-9]+:[^:]+):([^:]+)$')
    assert(ack==transfer,'uncorrelated save confirmation')
    return key
end

local function expiryPublication()
    mp,saved,private=true,{},{}
    S.loadCatalog()
    local role=admin.getRole
    local admin=player('admin'); admin.getRole=role
    local sender,ally=player('cycle'),player('ally')
    function getOnlinePlayers() return list({admin,sender,ally}) end
    local function publish(task,rev)
        local text=[=[{"pack":{"id":"example_pack","priority":0,"nameKey":"book","author":"tester","version":"1"},
            "groups":[{"id":"g","titleKey":"group","order":0,"icon":"Base.Pen"}],"tables":[],"emergency":[],"EN":{},"RU":{},
            "chapters":[{"id":"ch","groupId":"g","titleKey":"chapter","icon":"Base.Pen","order":1,"quests":[
            {"id":"first","titleKey":"one","descKey":"d","icon":"Base.Pen","cooldownSeconds":2,"tasks":[]=]..task..[=[]}]}]}]=]
        local transfer=getRandomUUID()
        S.handle(admin,'editor_save_draft',{packId='example_pack',baseRevision=rev,transfer=transfer,part=1,total=1,data=text})
        S.handle(admin,'editor_publish',{value=savedKey(admin.messages.editor_saved,transfer)})
        assert(saved.packRevision==rev+1)
    end
    local consume='{"id":"give","type":"ITEM","consume":true,"item":"Base.Pen"}'
    publish(consume,0)
    sender:getInventory():AddItem(instanceItem('Base.Pen'))
    sender.messages.progress_delta=nil
    S.handle(sender,'check_inventory',{})
    assert(not sender.messages.progress_delta,'stale inventory command')
    S.handle(sender,'check_inventory',{revision=1})
    assert(sender.messages.progress_delta=='h:first:give=1','installed inventory command rejected')
    for _,rev in ipairs({0,2,'1',false}) do
        S.handle(sender,'submit_task',{revision=rev,questId='first',taskId='give'})
    end
    S.handle(sender,'submit_task',{questId='first',taskId='give'})
    assert(not saved.cycle.done.first and #sender:getInventory().items==1,'stale command consumed inventory')
    S.handle(sender,'submit_task',{revision=1,questId='first',taskId='give'})
    assert(saved.cycle.done.first and #sender:getInventory().items==0)
    saved.cycle.progress['first_other:give']=1
    publish('{"id":"other","type":"CHECKMARK"}',1)
    time=time+2000; S.handle(sender,'request_sync',{})
    assert(not saved.cycle.progress['first:give'] and saved.cycle.progress['first_other:give'],'expiry retained removed submission')
    publish(consume,2)
    S.handle(ally,'team_create',{name='join',revision=3}); S.handle(ally,'team_invite',{target='cycle',revision=3})
    local team=saved.ally.teamId
    assert(saved.teams[team].invites.cycle,'missing invite')
    S.handle(sender,'team_accept',{teamId=team,revision=2}); assert(not saved.cycle.teamId,'stale team reconciliation')
    S.handle(sender,'team_accept',{teamId=team,revision=3})
    assert(saved.cycle.teamId==team and not saved.teams[team].completedQuests.first,'team reconciled an expired submission')
    local tags=private
    private={}
    assert(not pcall(S.loadCatalog) and not S.editor and ModData.getTableNames():size()==1,'missing private store silently reset')
    private=tags; saved.packRevision=2
    assert(not pcall(S.loadCatalog) and not S.editor and saved.packRevision==2,'mismatched revision accepted')
    saved.packRevision=nil
    assert(not pcall(S.loadCatalog) and not S.editor,'lost public revision accepted')
    saved,private={packRevision=0},{}
    assert(not pcall(S.loadCatalog) and not S.editor,'lost private store with revision zero')
    saved={packRevision={progress={},done={}},questmasters={progress={},done={}},teams={}}
    S.loadCatalog(); S.context(admin)
    assert(saved['$user:packRevision'].done and saved['$user:questmasters'].done,'legacy usernames no longer migrate')
end
expiryPublication()

local function editor()
    mp,saved,private=true,{},{}
    Events.OnInitGlobalModData.fire()
    local author,viewer=player('author'),player('viewer')
    function getOnlinePlayers() return list({admin,author,viewer}) end
    local function send(who,cmd,a)
        a=a or {}; a.admin=true; a.canEdit=true; a.username='admin'
        if a.revision==nil then a.revision=saved.packRevision or 0 end
        who.messages.editor_result,who.messages.editor_save_error=nil,nil
        S.handle(who,cmd,a)
        if cmd=='editor_save_draft' then
            assert(not who.messages.editor_result,'uncorrelated save failure')
            if who.messages.editor_save_error then
                local transfer,message=string.match(who.messages.editor_save_error,'^([^:]+):(.+)$')
                assert(transfer==a.transfer and message,'wrong save error transfer')
                return message
            end
        end
        return who.messages.editor_result
    end
    local function action(who,cmd,value) return send(who,'editor_'..cmd,{value=value or ''}) end
    local id='example_pack'
    local json=[=[{"pack":{"id":"example_pack","priority":0,"nameKey":"book","author":"tester","version":"1"},
        "groups":[{"id":"g","titleKey":"group","order":0,"icon":"Base.Pen"}],"tables":[],"emergency":[],"EN":{},"RU":{},
        "chapters":[{"id":"ch","groupId":"g","titleKey":"chapter","icon":"Base.Pen","order":1,"quests":[
        {"id":"first","titleKey":"one","descKey":"d","icon":"Base.Pen","tasks":[{"id":"t","type":"CHECKMARK"}],
         "rewards":[{"id":"r","type":"ITEM","item":"Base.Pen"},{"id":"share","type":"ITEM","teamReward":true,"item":"Base.Pen"}]},
        {"id":"second","titleKey":"two","descKey":"d","icon":"Base.Pen","dependencies":["first"],"tasks":[{"id":"a","type":"KILL"}]}]}]}]=]
    local function upload(who,text,cmd,rev)
        who.messages.editor_saved=nil
        return send(who,cmd or 'editor_save_draft',{packId=id,baseRevision=rev or 0,transfer='test',part=1,total=1,data=text})
    end
    for _,who in ipairs({admin,author,viewer}) do send(who,'request_sync') end
    assert(upload(author,json)=='denied' and not author.messages.editor_saved)
    action(admin,'activity_log'); assert(string.find(admin.messages.editor_log,'author denied editor_save_draft'),'denial missing from activity log')
    assert(action(author,'grant_role','author')=='denied')
    action(admin,'grant_role','author'); assert(packets.snapshot.canEdit and not packets.snapshot.admin)
    assert(saved.questmasters.author and not saved.drafts,'role or draft isolation')
    for _,name in ipairs({'questmasters','packRevision','progress'}) do
        local user=player(name); send(user,'request_sync')
        assert(not packets.snapshot.canEdit and saved[S.userKey(name)].done,'reserved user key')
    end
    assert(action(author,'grant_role','viewer')=='denied' and upload(viewer,json)=='denied')
    local old=D.order
    assert(upload(author,json,'editor_validate')=='valid' and D.order==old)
    action(admin,'activity_log'); assert(string.find(admin.messages.editor_log,'author editor_validate example_pack'))
    local early=string.gsub(json,'"type":"CHECKMARK"','"type":"ANIMAL"')
    assert(upload(author,early,'editor_validate')=='valid','unfiltered animal task')
    local linked=string.gsub(json,'"RU":{}','"RU":{"d":"[[quest:first|jump]]"}')
    assert(upload(author,linked,'editor_validate')=='valid','valid description link')
    local annotated=string.gsub(json,'"type":"CHECKMARK"','"type":"CHECKMARK","hintKey":"tip","orGroup":"a","location":"station"')
    assert(upload(author,annotated,'editor_validate')=='valid','pack task metadata rejected')
    action(author,'load_draft',id); assert(not author.messages.editor_draft)
    local function part(who,i,transfer,body,total)
        return send(who,'editor_save_draft',{packId=id,transfer=transfer,baseRevision=0,part=i,total=total or 2,data=body})
    end
    assert(not part(author,2,'a',json) and not author.messages.editor_saved)
    assert(not part(author,1,'a',' ') and author.messages.editor_saved,'out-of-order upload')
    author.messages.editor_saved=nil
    assert(part(author,1,'a',json,176)=='invalid transfer')
    assert(part(author,1,'a',string.rep('x',6001))=='invalid transfer')
    assert(part(author,1,'a',json,1.5)=='invalid transfer')
    part(author,1,'a',' '); assert(part(author,1,'a',' ')=='invalid transfer','duplicate first chunk')
    part(author,1,'a',' '); part(player('author'),2,'a',json); assert(not author.messages.editor_saved,'mixed sessions')
    part(author,1,'a',' '); part(admin,2,'a',json); assert(not admin.messages.editor_saved,'mixed senders')
    send(admin,'request_sync')
    assert(part(author,2,'b',json)=='invalid transfer','mixed uploads')
    part(author,1,'a',' '); time=time+31000; assert(part(author,2,'a',json)=='invalid transfer','expired transfer')
    part(author,1,'a',' '); action(admin,'revoke_role','author'); action(admin,'grant_role','author')
    part(author,2,'a',json); assert(not author.messages.editor_saved,'revoked transfer resumed')
    send(author,'request_sync')
    part(author,1,'partial',' '); saved.questmasters.author=nil
    assert(part(author,2,'partial',json)=='denied' and not author.messages.editor_saved,'authorization was cached')
    saved.questmasters.author=true
    local original=S.editorCommand
    S.editorCommand=function() error('mock dispatch failure') end
    assert(upload(author,json)=='editor error' and not author.messages.editor_saved)
    S.editorCommand=original
    local context=S.context(author); context.busy=true
    assert(upload(author,json)=='unavailable'); context.busy=false
    author.messages.editor_save_error=nil
    S.handle(author,'editor_save_draft',{packId=id,transfer={},baseRevision=0,part=1,total=1,data=json})
    assert(not author.messages.editor_save_error and not author.messages.editor_saved,'malformed correlation echoed')
    time=time+1000
    for i=1,65 do Events.OnClientCommand.fire('KnoxQuest','none',author,{}) end
    Events.OnClientCommand.fire('KnoxQuest','editor_save_draft',author,{transfer='busy'})
    assert(author.messages.editor_save_error=='busy:rate limit','throttled save stranded pending UI')
    time=time+1000
    local function invalid(pattern,sub)
        local bad,n=string.gsub(json,pattern,sub,1)
        assert(n==1,pattern)
        assert(upload(author,bad) and not author.messages.editor_saved and D.order==old,'accepted '..sub)
    end
    invalid('"priority":0','"priority":+1')
    invalid('"priority":0','"priority":0,"priority":0')
    invalid('"priority":0','"priority":1.')
    invalid('"priority":0','"priority":1e999')
    invalid('"id":"example_pack"','"id":"other"')
    invalid('"EN":{}','"EN":[]')
    invalid('"tables":%[%]','"tables":{}')
    invalid('"emergency":%[%]','"emergency":[{"id":"bad","item":"Base.Pen","labelKey":"bad","cooldownSeconds":0}]')
    invalid('"tables":%[%]','"tables":[{"id":"loop","titleKey":"a","entries":[{"type":"RANDOM","tableId":"loop","weight":1}]}]')
    invalid('"type":"CHECKMARK"','"type":"UNSUPPORTED"')
    invalid('"type":"CHECKMARK"','"type":"ITEM"')
    invalid('"type":"CHECKMARK"','"type":"ANIMAL","action":"MISSING"')
    invalid('"type":"CHECKMARK"','"type":"HEAL","action":"UNKNOWN"')
    invalid('"type":"CHECKMARK"','"type":"FARM","action":"UNKNOWN"')
    invalid('"type":"CHECKMARK"','"type":"DRIVE","action":"UNKNOWN"')
    invalid('"type":"CHECKMARK"','"type":"STAGE","target":"missing"')
    invalid('"type":"CHECKMARK"','"type":"CHECKMARK","optional":1')
    invalid('"type":"CHECKMARK"','"type":"CHECKMARK","hintKey":123')
    invalid('"type":"CHECKMARK"','"type":"CHECKMARK","orGroup":{}')
    invalid('"type":"CHECKMARK"','"type":"CHECKMARK","location":false')
    invalid('"type":"CHECKMARK"','"type":"CHECKMARK","bonusRewards":[{"type":"ITEM","id":"b","item":"Base.Pen"}]')
    invalid('"type":"CHECKMARK"','"type":"CHECKMARK","count":null')
    invalid('"type":"CHECKMARK"','"type":"CHECKMARK","consume":true')
    invalid('"id":"r"','"id":"share"')
    invalid('"id":"r"','"id":"'..string.rep('x',65)..'"')
    invalid('"item":"Base.Pen"','"count":2147483647,"item":"Base.Pen"')
    invalid('"type":"ITEM"','"type":"CHOICE","tableId":"bad"')
    invalid('"id":"first"','"id":"first","dependencies":["second"]')
    invalid('"id":"first"','"id":"first","x":0')
    invalid('"id":"first"','"id":"first","typo":true')
    invalid('"groupId":"g"','"groupId":"other"')
    invalid('"groupId":"g"','"groupId":"g","autofocusQuestId":"other"')
    invalid('"dependencies":%["first"%]','"dependencies":["bad"]')
    invalid('"RU":{}','"RU":{"d":"[[quest:bad|jump]]"}')
    invalid('"RU":{}','"RU":{"d":""}')
    assert(not upload(author,json) and D.order==old)
    local stale=savedKey(author.messages.editor_saved,'test')
    assert(not upload(author,json))
    local key=savedKey(author.messages.editor_saved,'test'); assert(key~=stale)
    local draft=S.editor.drafts[id].author
    local owner=draft.mod; draft.mod='OtherMod'
    assert(action(author,'publish',key) and D.order==old,'draft crossed mod ownership')
    draft.mod=owner
    local chunks=draft.chunks; draft.chunks=nil
    assert(action(author,'publish',key) and D.order==old,'missing chunks published as a disk reload')
    draft.chunks=chunks
    draft.chunks[1]='{}'; assert(action(author,'publish',key) and D.order==old,'publish failed to revalidate')
    draft.chunks[1]=json
    action(admin,'load_draft',id); assert(not admin.messages.editor_draft,'draft escaped author')
    upload(admin,json); local competing=savedKey(admin.messages.editor_saved,'test')
    action(admin,'publish',key); action(author,'publish',stale)
    assert(D.order==old and not viewer.messages.pack_published,'foreign or replaced draft published')
    action(admin,'revoke_role','author'); assert(not packets.snapshot.canEdit)
    assert(action(author,'publish',key)=='denied' and not D.quests.first)
    action(admin,'grant_role','author')
    saved,private=copySave(saved),copySave(private); Events.OnInitGlobalModData.fire()
    action(author,'load_draft',id); assert(author.messages.editor_draft==json)
    action(author,'publish',key)
    assert(D.quests.first and #D.order==2 and viewer.messages.pack_published==json and packets.snapshot.revision==1)
    assert(saved.packRevision==1 and packets.snapshot.publicationCount==1 and not saved.drafts)
    local live=D.order
    action(author,'publish',key); action(admin,'publish',competing); action(author,'reload',id)
    assert(D.order==live and not author.messages.editor_reloaded,'stale publish or MP reload')
    assert(upload(author,json) and not author.messages.editor_saved,'stale save')
    saved,private=copySave(saved),copySave(private); Events.OnInitGlobalModData.fire()
    viewer=player('viewer'); send(viewer,'request_sync')
    assert(viewer.messages.pack_published==json and packets.snapshot.revision==1 and not packets.snapshot.canEdit)
    S.handle(admin,'dev_complete',{questId='first'}); S.handle(author,'editor_complete',{value='first'})
    assert(not saved.admin.done.first and not saved.author.done.first,'stale completion')
    action(viewer,'complete','first'); action(author,'complete','second'); assert(not saved.viewer.done.first and not saved.author.done.second)
    action(author,'complete','first')
    S.handle(author,'editor_reset',{value='first',revision=0})
    S.handle(author,'claim_reward',{questId='first',rewardId='r',revision=0}); S.handle(author,'claim_all',{})
    assert(saved.author.done.first and #author:getInventory().items==0,'stale reset or claim')
    send(author,'claim_all')
    local function count() return #author:getInventory().items end
    assert(saved.author.done.first and count()==2 and not saved.admin.done.first)
    saved.author.progress['first:oldtask']=1; saved.author.progress['first_other:oldtask']=1
    action(author,'reset','first'); assert(not saved.author.done.first and not saved.author.progress['first:t'])
    assert(not saved.author.progress['first:oldtask'] and saved.author.progress['first_other:oldtask'],'reset retained removed task')
    action(author,'complete','first'); send(author,'claim_all'); assert(count()==2,'editor reset erased claim')
    local q=D.quests.second
    q.cooldownSeconds=10; q.rewards={{id='xp',type='XP',perk='Woodwork',amount=1}}
    action(author,'complete','second'); send(author,'claim_all')
    action(author,'reset','second'); action(author,'complete','second'); send(author,'claim_all')
    assert(author.xp==1 and saved.author.expires.second==time+10000,'repeat reservation reopened before deadline')
    time=time+10000; action(author,'complete','second'); send(author,'claim_all'); assert(author.xp==2)
    time=time+10000; q.rewards=nil; q.cooldownSeconds=nil
    send(author,'team_create',{name='test'}); local team=saved.teams[saved.author.teamId]
    action(author,'reset','first'); action(author,'complete','second'); send(author,'claim_all')
    assert(team.completedQuests.first and not team.completedQuests.second and count()==2)
    action(admin,'inspect_player','author'); assert(string.find(admin.messages.editor_log,'first'))
    action(author,'inspect_player','author'); assert(string.find(author.messages.editor_log,'first'),'editor inspect unavailable')
    action(admin,'activity_log'); assert(string.find(admin.messages.editor_log,'author editor_inspect_player author'))
    action(viewer,'inspect_player','author'); action(viewer,'activity_log'); assert(not viewer.messages.editor_log)
    send(author,'team_leave'); send(author,'claim_all'); assert(count()==2,'replay after team split')
    action(admin,'activity_log'); assert(string.find(admin.messages.editor_log,'editor_publish') and string.find(admin.messages.editor_log,'author'))
    for i=1,80 do action(author,'reset','first'); action(author,'complete','first') end
    action(admin,'activity_log'); assert(#admin.messages.editor_log<=6000 and not string.find(admin.messages.editor_log,'editor_publish'))
    assert(string.match(admin.messages.editor_log,'^[^\n]+editor_complete first\n'),'newest activity must come first')

    -- Reset and a new team must not turn a split into two rights to the same shared payout.
    send(admin,'team_create',{name='origin'}); action(admin,'complete','first')
    send(admin,'submit_task',{questId='first',taskId='t'})
    send(admin,'team_invite',{target='viewer'}); send(viewer,'team_accept',{teamId=saved.admin.teamId})
    send(viewer,'team_leave'); action(admin,'grant_role','viewer')
    assert(saved.viewer.retainedBy.first and saved.viewer.done.first)
    action(viewer,'reset','first'); send(viewer,'team_create',{name='copy'}); send(viewer,'team_leave')
    action(viewer,'complete','first'); send(viewer,'claim_reward',{questId='first',rewardId='share'})
    assert(#viewer:getInventory().items==0,'editor reset cloned shared redemption rights')
    action(admin,'revoke_role','viewer'); send(admin,'team_leave')
    S.handle(admin,'reset_progress',{revision=0}); assert(saved.admin.done.first,'stale full reset')
    local deliveries,deliver=0,Actions.addOrDropItem
    Actions.addOrDropItem=function() deliveries=deliveries+1; error('Uncertain payout') end
    send(admin,'claim_all'); action(admin,'reset','first'); action(admin,'complete','first'); send(admin,'claim_all')
    assert(deliveries==1 and saved.admin.pending['first:r'] and saved.admin.claimedTeamRewards['first:share'])
    send(admin,'reset_progress'); action(admin,'complete','first'); send(admin,'claim_all')
    assert(deliveries==1 and saved.admin.pending['first:r'] and saved.admin.claimedTeamRewards['first:share'],
        'legacy reset reopened uncertain grants')
    Actions.addOrDropItem=deliver

    -- Simulate separate client/server VMs at their command boundary, keeping the real rate limiter.
    p=author
    local original=sendServerCommand
    local sent,maxBurst,burst=0,0,0
    local client=false
    function isClient() return client end
    function sendServerCommand(to,module,cmd,args)
        original(to,module,cmd,args)
        if to==p then KnoxQuestReceive(module,cmd,args) end
    end
    function sendClientCommand(from,module,cmd,args)
        if cmd=='editor_save_draft' then
            sent,burst=sent+1,burst+1; maxBurst=math.max(maxBurst,burst)
            assert(#args.data<=6000 and args.part==sent)
        end
        client=false; Events.OnClientCommand.fire(module,cmd,from,args); client=true
    end
    local function tick() client=true; clientTick(); client=false; time=time+25 end
    local transfer=getRandomUUID()
    local prefix='editor_save_draft:'..id..':1:'..transfer..':'
    local unicode=string.char(55357,56832)..string.char(1046)
    local text=string.gsub(json,'"RU":{}','"RU":{"a":"'..unicode..'"}')
    text=string.rep(' ',6000-string.find(text,unicode,1,true))..text
    assert(string.byte(text,6000)==55357 and #K.packChunks(text)[1]==5999,'split a surrogate pair')
    text=text..string.rep(' ',1048576-#text)
    assert(not K.packChunks(text..' '),'accepted oversized pack')
    incoming={prefix..text,'editor_load_draft:'..id}; replies={}; time=time+1000
    for i=1,240 do if i%40==1 then burst=0 end; tick() end
    assert(sent>64 and maxBurst<64 and replies.editor_saved and replies.editor_access=='true:1:1','large upload stalled')
    local savedDraft=savedKey(replies.editor_saved,transfer)
    assert(replies.editor_draft==savedDraft..':'..text,'Unicode chunk mismatch')
    saved,private=copySave(saved),copySave(private); Events.OnInitGlobalModData.fire()
    incoming={'editor_publish:'..savedDraft}; tick()
    assert(replies.pack_published==id..':2:'..text and replies.editor_access=='true:2:1')
    send(author,'claim_all'); assert(count()==2 and saved.author.claims['first:r'],'publication reset claim history')
    Events.OnDisconnect.fire(); replies={}; time=time+1000
    local queue={}
    function sendServerCommand(to,module,cmd,args)
        if to==p then queue[#queue+1]={cmd=cmd,args=args} end
    end
    tick()
    for i=#queue,1,-1 do KnoxQuestReceive('KnoxQuest',queue[i].cmd,queue[i].args) end
    assert(replies.pack_published==id..':2:'..text and replies.editor_access=='true:2:1','reconnect missing publication')
    do
        queue={}
        local context=S.context(author)
        for i=1,850 do context.progress['bulk:'..i]=i end
        S.snapshot(author,context)
        local middle=#queue
        context.progress['bulk:501']=12345
        S.snapshot(author,context)
        for i=1,850 do context.progress['bulk:'..i]=nil end
        assert(middle>2 and #queue==2*middle,'expected two multipart snapshots')
        local expected=''
        for i=middle+1,#queue do expected=expected..queue[i].args.data end
        replies.snapshot=nil
        local function deliver(i) KnoxQuestReceive('KnoxQuest',queue[i].cmd,queue[i].args) end
        deliver(#queue); deliver(1); deliver(#queue)
        local last=#queue
        local receive,deltas=KnoxQuestBridge.receive,{}
        function KnoxQuestBridge.receive(cmd,data)
            if cmd=='delta' then deltas[#deltas+1]=data end
            receive(cmd,data)
        end
        S.send(author,'reward_claimed',{data='c:bulk:shared=1'})
        S.send(author,'quest_reset',{data='repeat_test'})
        S.send(author,'track_loot',{enabled=true}); S.send(author,'track_loot',{enabled=false})
        replies.reward_claimed,replies.quest_reset=nil,nil
        deliver(last+2); deliver(last+1); deliver(last+4); deliver(last+3)
        assert(#deltas==0 and not replies.reward_claimed and not replies.quest_reset,'applied deltas before their snapshot')
        assert(not replies.snapshot,'applied incomplete progress')
        for i=last-1,middle+1,-1 do deliver(i) end
        assert(#deltas==2 and deltas[1]=='2:quest_reset:repeat_test' and deltas[2]=='1:reward_claimed:c:bulk:shared=1','008 buffered envelope')
        assert(not KnoxQuestLootActive,'008 stale buffered switch')
        S.send(author,'progress_delta',{data='h:bulk:k=0'}); deliver(#queue)
        assert(deltas[3]=='3:progress_delta:h:bulk:k=0','008 immediate envelope')
        S.send(author,'track_loot',{enabled=true}); deliver(#queue); deliver(last+4)
        assert(KnoxQuestLootActive,'008 late switch')
        KnoxQuestReceive('KnoxQuest','progress_delta',{data='old=0'})
        assert(replies.progress_delta=='old=0' and #deltas==3,'008 legacy delta')
        assert(replies.snapshot==expected,'reordered progress fragments')
        queue[middle].args.admin=true
        for i=1,middle do deliver(i) end
        assert(not replies.admin_snapshot and replies.snapshot==expected,'old snapshot replaced access or progress')
        queue={}; replies.quest_reset,replies.quest_completed=nil,nil
        S.resetQuests({members={[author:getUsername()]=true}},{repeat_test=true})
        S.delta(author,'quest_completed','d:repeat_test',1)
        assert(#queue==3 and queue[1].cmd=='quest_reset' and queue[2].cmd=='snapshot','missing cycle boundary')
        deliver(3); deliver(1); assert(#deltas==3 and not replies.quest_completed and not replies.quest_reset,'new cycle accepted an old reset')
        deliver(2); deliver(1); assert(#deltas==4 and deltas[4]=='1:quest_completed:d:repeat_test=1' and not replies.quest_reset,'late reset erased new cycle')
        S.send(author,'track_loot',{enabled=true}); deliver(#queue)
        assert(KnoxQuestLootActive and queue[#queue].args.deltaSeq==1,'008 loot sequence after snapshot')
        KnoxQuestBridge.receive=receive
        local relay,requests=sendClientCommand,0
        function sendClientCommand(from,module,cmd,args) assert(cmd=='request_sync'); requests=requests+1 end
        function KnoxQuestBridge.installedRevision() return '1' end
        for i=1,6 do time=time+31000; tick() end
        assert(requests==3,'incomplete publication needs bounded retry')
        function KnoxQuestBridge.installedRevision() return '2' end
        time=time+31000; tick(); assert(requests==3,'retried an installed publication')
        sendClientCommand=relay; KnoxQuestBridge.installedRevision=nil
    end
    incoming={prefix..text..' '}; tick()
    assert(not replies.editor_saved and sent==#K.packChunks(text) and string.find(replies.editor_save_error,transfer..':',1,true)==1)
    sendServerCommand=original
    local validateCmd=sendClientCommand
    function sendClientCommand(from,module,cmd,args)
        assert(cmd=='editor_validate' and args.baseRevision==2 and args.data==json,'validate framing changed')
        validateCmd(from,module,cmd,args)
    end
    incoming={'editor_validate:'..id..':2:'..json}; tick(); assert(author.messages.editor_result=='valid')
    sendClientCommand=validateCmd
    local wire={}
    local relay=sendClientCommand
    function sendClientCommand(from,module,cmd,args)
        wire[cmd]=args.revision
        if cmd=='claim_chapter' then wire.representative=args.questId end
    end
    function KnoxQuestBridge.installedRevision() return '2' end
    incoming={'submit_task:first:t','rev:1:claim_reward:first:r','rev:2:claim_all','rev:2:claim_chapter:first','rev:1:editor_complete:first',
        'rev:2:editor_reset:first','rev:1:claim_emergency_item:example_pack:pencil','check_inventory:first','rev:2:team_accept:t1'}
    tick()
    assert(wire.submit_task==0 and wire.claim_reward==1 and wire.claim_all==2 and wire.editor_complete==1 and wire.editor_reset==2
        and wire.claim_emergency_item==1 and wire.check_inventory==0 and wire.team_accept==2,'queued intent acquired a different revision')
    assert(wire.claim_chapter==2 and wire.representative=='first','chapter bridge framing')
    client=true; KnoxQuestIntent(p,'open_crate',{itemId=1}); assert(wire.open_crate==2)
    function KnoxQuestBridge.installedRevision() return '-1' end
    wire={}
    KnoxQuestIntent(p,'check_inventory',{}); KnoxQuestIntent(p,'open_crate',{itemId=1}); KnoxQuestIntent(p,'request_sync',{})
    assert(wire.check_inventory==nil and wire.open_crate==nil and wire.request_sync~=nil,'009 direct commands before catalog acceptance')
    local bridge=KnoxQuestBridge; KnoxQuestBridge=nil; KnoxQuestIntent(p,'loot',{itemId=1}); assert(wire.loot==nil)
    KnoxQuestBridge=bridge; KnoxQuestBridge.installedRevision=nil; client=false; sendClientCommand=relay
    sendServerCommand=original
    D.include('Story:extra;')
    assert(D.quests.first and D.quests.again,'late discovery lost published catalog')
    local other=string.gsub(json,'example_pack','extra')
    local function saveExtra(doc)
        return send(author,'editor_save_draft',{packId='extra',transfer='edit',part=1,total=1,data=doc,baseRevision=2})
    end
    assert(saveExtra(other) and D.quests.again,'cross-pack collision')
    other=string.gsub(other,'"g"','"g2"'); other=string.gsub(other,'"ch"','"ch2"')
    other=string.gsub(other,'first','first2'); other=string.gsub(other,'second','second2')
    assert(not saveExtra(other)); action(author,'publish',savedKey(author.messages.editor_saved,'edit'))
    saved,private=copySave(saved),copySave(private); Events.OnInitGlobalModData.fire()
    assert(D.quests.first and D.quests.first2,'missing companion override after restart')
    local published={}
    function sendServerCommand(to,module,cmd,args)
        if cmd=='pack_published' then published[args.packId]=args.baseRevision end
    end
    send(viewer,'request_sync'); sendServerCommand=original
    assert(published[id]==3 and published.extra==3,'reconnect dropped earlier publication')
    send(viewer,'request_sync'); assert(packets.snapshot.publicationCount==2)
    local active=getActivatedMods
    function getActivatedMods() return list({'KnoxQuest'}) end
    S.loadCatalog(); send(viewer,'request_sync')
    assert(not D.quests.first2 and packets.snapshot.publicationCount==1,'inactive publication counted')
    getActivatedMods=active; S.loadCatalog()
    local pub=S.editor.published.extra
    pub.mod='OtherMod'
    assert(not pcall(D.prepare,{Story={extra=true}},S.editor.published),'published pack crossed mod ownership')
    pub.mod='Story'
    local function receive(pack,index)
        KnoxQuestReceive('KnoxQuest','pack_published',{packId=pack,transfer=pack,baseRevision=3,part=index,total=2,data=pack..index})
    end
    receive(id,1); receive('extra',2); receive(id,2)
    assert(replies.pack_published==id..':3:'..id..'1'..id..'2','interleaved pack missing')
    receive('extra',1); assert(replies.pack_published=='extra:3:extra1extra2','out-of-order companion missing')
    mp=false; p=player('solo')
    local long=string.rep('x',65)
    incoming={'editor_reload:'..long}; clientTick()
    assert(replies.editor_reload_failed==long..':unknown pack','invalid pack ID did not roll back')
    incoming={'editor_reload:missing'}; clientTick()
    assert(replies.editor_reload_failed=='missing:unknown pack','missing rollback for rejected reload')
    local originalCommand=S.editorCommand
    S.editorCommand=function() error('mock reload failure') end
    incoming={'editor_reload:'..id}; clientTick(); S.editorCommand=originalCommand
    assert(replies.editor_reload_failed==id..':editor error','missing rollback for handler failure')
    replies.editor_reload_failed=nil
    local path='media/data/packs/example_pack/chapters/getting_started.json'
    local originalChapter=files[path]; files[path]='{}'
    incoming={'editor_reload:'..id}; clientTick()
    assert(not replies.editor_reloaded and D.quests.first and not D.quests.ex_welcome and string.find(replies.editor_reload_failed,id..':',1,true)==1,'failed reload replaced live registry')
    files[path]=originalChapter
    local items='media/data/packs/example_pack/emergency_items.json'
    local originalItems=files[items]
    files[items]='{"items":[]}'
    incoming={'editor_reload:'..id}; clientTick()
    assert(not replies.editor_reloaded and D.quests.first,'invalid emergency wrapper accepted')
    files[items]=originalItems
    incoming={'editor_reload:'..id}; clientTick()
    assert(replies.editor_reloaded==id..':4' and replies.editor_access=='true:4:1' and D.quests.ex_welcome and not D.quests.first)
    assert(D.quests.first2 and not saved.solo.done.first,'disk reload dropped another pack or inherited progress')
    incoming={'editor_grant_role:viewer'}; clientTick(); assert(saved.questmasters.viewer==true)
    incoming={'editor_revoke_role:viewer'}; clientTick(); assert(not saved.questmasters.viewer)
    S.editor.revision=-1
    assert(not pcall(S.loadCatalog) and not S.editor,'accepted corrupt revision')
end
editor()

local function phase52()
    mp,saved,private=true,{},{}
    S.loadCatalog()
    S.editor.revision,saved.packRevision=1,1
    local owner,peer=player('crate_owner'),player('crate_peer')
    function getOnlinePlayers() return list({owner,peer}) end
    local delivery,failures={},{}
    local function verify(ok,msg) if not ok then failures[#failures+1]=msg end end
    local send=sendServerCommand
    function sendServerCommand(to,module,cmd,args)
        send(to,module,cmd,args)
        if cmd=='reward_delivered' then delivery[#delivery+1]={to=to,data=args.data} end
    end
    local function intent(who,cmd,args)
        time=time+150
        Events.OnClientCommand.fire('KnoxQuest',cmd,who,args)
    end
    local function run(label,who,cmd,args,items,data)
        local inventory=who:getInventory().items
        local start=#inventory
        delivery={}
        intent(who,cmd,args)
        local granted={}
        for i=start+1,#inventory do granted[#granted+1]=inventory[i]:getFullType() end
        verify(table.concat(granted,';')==items,label..' grants: '..table.concat(granted,';'))
        if data then
            verify(#delivery==1 and delivery[1].to==who and delivery[1].data==data,label..' recipient or payload')
        else verify(#delivery==0,label..' emitted a delivery') end
    end
    D.tables.delivery={rolls=3,entries={
        {type='ITEM',item='Base.AlcoholBandage',weight=1}, {type='ITEM',item='Base.Bandage',weight=1},
        {type='ITEM',item='Base.AlcoholBandage',weight=1}, {type='ITEM',item='Base.Battery',weight=1}}}
    D.tableOwners.delivery='example_pack'
    local q={id='delivery',tasks={{id='t',type='CHECKMARK'}},rewards={
        {id='item',type='ITEM',item='Base.Pencil',count=2,teamReward=true},
        {id='random',type='RANDOM',tableId='delivery'}, {id='choice',type='CHOICE',tableId='delivery'},
        {id='all',type='ALL_TABLE',tableId='delivery'}, {id='crate',type='LOOT_CRATE',tableId='delivery',count=3}}}
    D.order,D.quests={q},{delivery=q}
    intent(owner,'team_create',{name='Rewards',revision=1})
    intent(peer,'request_sync',{})
    intent(owner,'team_invite',{target=peer:getUsername(),revision=1})
    intent(peer,'team_accept',{teamId=saved.crate_owner.teamId,revision=1})
    intent(owner,'submit_task',{questId=q.id,taskId='t',revision=1})
    assert(saved.crate_peer.teamId and saved.crate_peer.teamId==saved.crate_owner.teamId
        and peer.messages.quest_completed=='d:delivery=1','delivery test requires teammates')
    local function claim(label,who,id,items,data,choice)
        run(label,who,'claim_reward',{questId=q.id,rewardId=id,choiceIndex=choice,revision=1},items,data)
    end
    local random,cursor=ZombRand,0
    local rolls={300000,50000,300000}
    function ZombRand(n)
        assert(n==1000000)
        cursor=cursor+1
        return rolls[(cursor-1)%#rolls+1]
    end
    local rolled='Base.Bandage;Base.AlcoholBandage;Base.Bandage'
    local payload='Base.Bandage=2;Base.AlcoholBandage=1'
    claim('ITEM',owner,'item','Base.Pencil;Base.Pencil','Base.Pencil=2')
    claim('shared replay',peer,'item','')
    claim('RANDOM',owner,'random',rolled,payload)
    claim('RANDOM replay',owner,'random','')
    verify(cursor==3,'RANDOM replay rolled again')
    claim('invalid CHOICE',owner,'choice','',nil,0)
    claim('CHOICE',owner,'choice','Base.Bandage','Base.Bandage=1',2)
    claim('CHOICE replay',owner,'choice','',nil,1)
    claim('ALL_TABLE',owner,'all','Base.AlcoholBandage;Base.Bandage;Base.AlcoholBandage;Base.Battery',
        'Base.AlcoholBandage=2;Base.Bandage=1;Base.Battery=1')
    claim('ALL_TABLE replay',owner,'all','')
    local inv=owner:getInventory()
    local firstCrate=#inv.items+1
    claim('LOOT_CRATE grant',owner,'crate','KnoxQuest.LootCrate;KnoxQuest.LootCrate;KnoxQuest.LootCrate','KnoxQuest.LootCrate=3')
    claim('LOOT_CRATE grant replay',owner,'crate','')
    local nested,floor,stored=inv.items[firstCrate],inv.items[firstCrate+1],inv.items[firstCrate+2]
    local records=saved.crate_owner.crates
    assert(stored and records[tostring(nested.id)] and records[tostring(floor.id)] and records[tostring(stored.id)])
    local bags=inv:AddItem(instanceItem('Base.Bag_Schoolbag'))
    bags.class,bags.child='InventoryContainer',container()
    bags.child.bag=bags
    function bags:getInventory() return self.child end
    inv:Remove(nested); bags.child:AddItem(nested)

    local squares,lookups={},0
    local function square(x,y,z)
        local sq={world=list({}),objects=list({})}
        function sq:getX() return x end
        function sq:getY() return y end
        function sq:getZ() return z end
        function sq:getWorldObjects() return self.world end
        function sq:getObjects() return self.objects end
        function sq:canReachTo(target)
            assert(z==target:getZ() and math.abs(x-target:getX())<=1 and math.abs(y-target:getY())<=1)
            return not self.blocked
        end
        function sq:transmitRemoveItemFromSquare(world)
            assert(world:getSquare()==self and world:getWorldObjectIndex()==0)
            table.remove(self.world,1)
            world.square,world.item.world=nil,nil
        end
        squares[x..':'..y..':'..z]=sq
        return sq
    end
    function getCell() return {getGridSquare=function(_,x,y,z)
        lookups=lookups+1
        return squares[x..':'..y..':'..z]
    end} end
    local ground,near,far,up=square(100,200,1),square(101,200,1),square(103,200,1),square(100,200,2)
    local oldSafeHouse=SafeHouse
    SafeHouse={isSafehouseAllowLoot=function(sq,who)
        assert(who==owner or who==peer)
        return not sq.protected
    end}
    owner.square,peer.square=ground,ground
    function owner:getCurrentSquare() return self.square end
    peer.getCurrentSquare=owner.getCurrentSquare
    local drop={class='IsoWorldInventoryObject',item=floor,square=ground}
    function drop:getItem() return self.item end
    function drop:getSquare() return self.square end
    function drop:getWorldObjectIndex() return self.square and not self.stale and 0 or -1 end
    inv:Remove(floor); floor.world=drop; ground.world[1]=drop
    local bin=container()
    local cabinet={class='IsoObject',getSquare=function() return near end}
    function cabinet:getContainerCount() return 2 end
    local empty=container()
    function cabinet:getContainerByIndex(i) if i==0 then return empty elseif i==1 then return bin end end
    bin.parent=cabinet
    near.objects[1]=cabinet
    local lootBag=bin:AddItem(instanceItem('Base.Bag_Schoolbag'))
    lootBag.class,lootBag.child,lootBag.getInventory='InventoryContainer',container(),bags.getInventory
    lootBag.child.bag=lootBag
    inv:Remove(stored); lootBag.child:AddItem(stored)

    -- Drive both menu callbacks and the actual client intent framing.
    do
        local client,specific,clientCommand=isClient,getSpecificPlayer,sendClientCommand
        local request
        function isClient() return true end
        function getSpecificPlayer(index) assert(index==0); return owner end
        function sendClientCommand(who,module,cmd,args) request={who,module,cmd,args} end
        function KnoxQuestBridge.installedRevision() return '1' end
        function getText(key) return key end
        ISInventoryPane={getActualItems=function(selected) return selected end}
        load('client/KnoxQuest_LootCrates')
        local function menu(label,event,selection,id,x,y,z)
            local context={options={{name='vanilla'}}}
            function context:addOption(name,target,onSelect,...)
                local option={name=name,target=target,onSelect=onSelect,args={...}}
                table.insert(self.options,option)
                return option
            end
            function context:addOptionOnTop(name,target,onSelect,...)
                local option=self:addOption(name,target,onSelect,...)
                table.remove(self.options)
                table.insert(self.options,1,option)
                return option
            end
            request=nil
            if event.fire then event.fire(0,context,selection,false) end
            local first=context.options[1]
            if not id then
                verify(first.notAvailable and not first.onSelect and first.name=='IGUI_KnoxQuest_EmptyCrate',label)
                return
            end
            if first.onSelect then first.onSelect(first.target,unpack(first.args)) end
            verify(#context.options==2 and first.name=='IGUI_KnoxQuest_OpenCrate' and request and request[1]==owner
                and request[2]=='KnoxQuest' and request[3]=='open_crate' and request[4].itemId==id
                and request[4].x==x and request[4].y==y and request[4].z==z and request[4].revision==1,label)
        end
        local pane,world=Events.OnFillInventoryObjectContextMenu,Events.OnFillWorldObjectContextMenu
        menu('inventory menu top',pane,{bags,nested},nested.id)
        nested.held=true; menu('001 equipped crate menu',pane,{nested}); nested.held=nil
        nested.class,nested.child='InventoryContainer',container(); nested.child:AddItem(instanceItem('Base.Nails'))
        menu('001 nonempty crate menu',pane,{nested}); nested.class,nested.child=nil,nil
        local floorPane=container()
        floorPane:AddItem(floor)
        menu('loot floor menu top',pane,{floor},floor.id,100,200,1)
        floorPane:Remove(floor)
        menu('loot container menu top',pane,{stored},stored.id,101,200,1)
        menu('world menu top',world,{drop},floor.id,100,200,1)
        isClient,getSpecificPlayer,sendClientCommand=client,specific,clientCommand
        KnoxQuestBridge.installedRevision,getText,ISInventoryPane=nil,nil,nil
    end

    local function open(label,who,item,sq,ok,revision)
        local args={itemId=item.id,revision=revision or 1}
        if sq then args.x,args.y,args.z=sq:getX(),sq:getY(),sq:getZ() end
        run(label,who,'open_crate',args,ok and rolled or '',ok and payload or nil)
    end
    local key=tostring(nested.id)
    bags.child:Remove(nested); peer:getInventory():AddItem(nested)
    open('teammate with crate',peer,nested)
    assert(nested:getContainer()==peer:getInventory() and records[key])
    peer:getInventory():Remove(nested); bags.child:AddItem(nested)
    open('stale crate intent',owner,nested,nil,false,0)
    local record,tab=records[key],D.tables.delivery
    records[key]={id=record.id,item=record.item}
    open('legacy crate has no origin',owner,nested)
    records[key]=record; record.pack='other_pack'
    open('foreign pack crate',owner,nested)
    record.pack='example_pack'; D.tables.delivery=nil
    open('crate table missing',owner,nested)
    assert(records[key]==record and bags.child:contains(nested),'invalid crate was consumed')
    D.tables.delivery=tab
    open('nested crate',owner,nested,nil,true)
    verify(not bags.child:contains(nested) and not records[key],'nested crate not consumed')
    if not nested.owner then bags.child:AddItem(nested) end
    open('nested crate replay',owner,nested)

    local floorKey=tostring(floor.id)
    open('teammate at floor crate',peer,floor,ground)
    owner.square=far; lookups=0
    open('distant floor crate',owner,floor,ground)
    verify(lookups==0,'distant crate queried the cell')
    owner.square=up; lookups=0
    open('wrong-floor crate',owner,floor,ground)
    verify(lookups==0,'wrong-floor crate queried the cell')
    owner.square=ground; lookups=0
    run('incomplete crate coordinates',owner,'open_crate',{itemId=floor.id,x=100,z=1,revision=1},'')
    run('fractional crate coordinates',owner,'open_crate',{itemId=floor.id,x=100.5,y=200,z=1,revision=1},'')
    verify(lookups==0,'invalid coordinates queried the cell')
    drop.stale=true
    open('unattached floor crate',owner,floor,ground)
    drop.stale=false; ground.protected=true
    open('protected floor crate',owner,floor,ground)
    assert(records[floorKey] and ground.world[1]==drop,'invalid floor crate was consumed')
    ground.protected=false
    open('same-square floor crate',owner,floor,ground,true)
    verify(#ground.world==0 and not records[floorKey],'floor crate not removed from square')
    open('floor crate replay',owner,floor,ground)

    local storedKey=tostring(stored.id)
    ground.blocked=true
    open('blocked container crate',owner,stored,near)
    ground.blocked=false; near.protected=true
    open('protected container crate',owner,stored,near)
    near.protected=false
    open('container crate at wrong square',owner,stored,ground)
    assert(bin:getItemById(stored.id)==stored and records[storedKey],'invalid container crate was consumed')
    open('adjacent container crate',owner,stored,near,true)
    verify(not bin:getItemById(stored.id) and not records[storedKey],'container crate not removed')
    open('container crate replay',owner,stored,near)
    ZombRand,sendServerCommand,SafeHouse=random,send,oldSafeHouse
    assert(#failures==0,table.concat(failures,', '))
end
phase52()

local function safeHandIns()
    local failures={}
    local function verify(ok,msg) if not ok then failures[#failures+1]=msg end end
    local who=player('hand_ins')
    local c,bag=S.context(who),who:getInventory()
    local q={id='hand_ins',tasks={
        {id='watch',type='ITEM',item='Base.WristWatch_Left_DigitalBlack',consume=false},
        {id='keep',type='ITEM',item='Base.Bag_Schoolbag',consume=true},
        {id='find',type='FLUID',fluid='Water'}, {id='pour',type='FLUID',fluid='Water',consume=true}}}
    D.order,D.quests={q},{hand_ins=q}
    local function check(id) S.inventory(who,c,q.id,id,{}) end
    for _,slot in ipairs({'held','worn','attached'}) do
        local item=bag:AddItem(instanceItem('Base.Bag_Schoolbag'))
        item.class,item.child,item[slot]='InventoryContainer',container(),true
        function item:getInventory() return self.child end
    end
    check('keep')
    verify(not c.progress['hand_ins:keep'] and #bag.items==3,'030 equipped item consumed')
    local spare=bag:AddItem(instanceItem('Base.Bag_Schoolbag'))
    check('keep')
    verify(not bag:contains(spare) and c.progress['hand_ins:keep']==1,'030 did not select spare')
    local watch=bag:AddItem(instanceItem('Base.WristWatch_Left_DigitalBlack'))
    watch.worn=true
    check('watch')
    verify(c.progress['hand_ins:watch']==1 and bag:contains(watch) and watch.worn,'030 worn watch detection')
    local sync=syncItemFields
    function syncItemFields() end
    local function addWater(n)
        local i=bag:AddItem(instanceItem('Base.WaterBottle'))
        i.fluid=setmetatable({amount=n},{__index=fluid})
        return i
    end
    local a,b=addWater(0.8999999761581421),addWater(0.10000000149011612)
    b.held=true; check('pour')
    verify(not c.progress['hand_ins:pour'] and a.fluid.amount>0,'030 equipped fluid consumed')
    check('find')
    verify(c.progress['hand_ins:find']==1,'006 split detection')
    b.held=nil; b.fluid.amount=0.099
    check('pour')
    verify(not c.progress['hand_ins:pour'] and b.fluid.amount==0.099,'006 real shortage')
    b.fluid.amount=0.10000000149011612
    S.inventory(who,c,q.id,nil,{})
    verify(who.messages.progress_delta=='v:hand_ins:pour=1000','006 fractional hint')
    check('pour')
    verify(c.progress['hand_ins:pour']==1 and a.fluid.amount==0 and b.fluid.amount==0,'006 split consumption')
    c.done[q.id],c.progress['hand_ins:pour'],c.active=nil,nil,nil
    a.fluid.amount=1; a.fluid.removeFluid=function() end
    check('pour')
    verify(not c.progress['hand_ins:pour'],'006 unchanged fluid credited')
    syncItemFields=sync

    local squares={}
    local specials=list({})
    local function square(x)
        local sq={floor=list({}),objects=list({})}
        function sq:getX() return x end
        function sq:getY() return 0 end
        function sq:getZ() return 0 end
        function sq:canReachTo() return true end
        function sq:getWorldObjects() return self.floor end
        function sq:getObjects() return self.objects end
        function sq:getSpecialObjects() return specials end
        function sq:transmitRemoveItemFromSquare(world) self.floor[1]=nil; world.removed=true end
        squares[x]=sq
        return sq
    end
    local origin,near=square(0),square(1)
    function who:getCurrentSquare() return origin end
    local cell,houses=getCell,SafeHouse
    function getCell() return {getGridSquare=function(_,x) return squares[x] end} end
    SafeHouse={isSafehouseAllowLoot=function() return true end}
    local shelf=container()
    near.objects[1]={getContainerCount=function() return 1 end,getContainerByIndex=function() return shelf end}
    for i,where in ipairs({'inventory','floor','shelf'}) do
        local item=instanceItem('Base.Bag_Schoolbag')
        item.class,item.child,item.data.KnoxQuestTable='InventoryContainer',container(),'delivery'
        function item:getInventory() return self.child end
        local pen=item.child:AddItem(instanceItem('Base.Pen'))
        local key=tostring(item.id)
        local record={id='delivery',item=item.name,pack='example_pack',mod='KnoxQuest'}
        c.state.crates[key]=record
        local args={itemId=item.id,x=i==3 and 1 or 0,y=0,z=0}
        if i==1 then bag:AddItem(item)
        elseif i==2 then origin.floor[1]={getItem=function() return item end,getSquare=function() return origin end,
            getWorldObjectIndex=function(self) return self.removed and -1 or 0 end}
        else shelf:AddItem(item) end
        who.messages.reward_delivered=nil
        S.openCrate(who,c,args)
        verify(c.state.crates[key]==record and item.child:contains(pen) and not who.messages.reward_delivered
            and (item.owner or origin.floor[1]),'001 nonempty '..where)
        item.child:Remove(pen); S.openCrate(who,c,args)
        verify(not c.state.crates[key] and who.messages.reward_delivered,'001 empty '..where)
    end
    getCell,SafeHouse=cell,houses
    local add,make=Actions.addOrDropItem,instanceItem
    function instanceItem(name)
        local item=make(name)
        if name=='Test.Portable' then item.tag,item.sprite=ItemTag.GENERATOR,'power' end
        return item
    end
    c.done[q.id]=true
    for _,name in ipairs({'Base.Generator_Old','Test.Portable'}) do
        q.rewards={{id=name,type='LOOT_CRATE',item=name,tableId='delivery'}}
        verify(not S.claim(who,c,{q},name) and not c.claims[q.id..':'..name] and not c.state.pending[q.id..':'..name],
            '044 reserved identity-losing crate '..name)
    end
    local function spawn(name)
        specials[#specials+1]={class='IsoGenerator',getModData=function() return {generatorFullType=name} end}
    end
    spawn('Base.Generator')
    Actions.addOrDropItem=function() end
    who.messages.reward_delivered=nil
    q.rewards={{id='missing',type='ITEM',item='Base.Generator'}}
    S.claim(who,c,{q},'missing')
    verify(not who.messages.reward_delivered,'044 pre-existing generator')
    Actions.addOrDropItem=function(_,item) spawn(item.name) end
    q.rewards={{id='power',type='ITEM',item='Base.Generator',count=2}}
    S.claim(who,c,{q},'power')
    verify(who.messages.reward_delivered=='Base.Generator=2','044 dropped generator receipt')
    Actions.addOrDropItem,instanceItem=add,make
    assert(#failures==0,table.concat(failures,', '))
end
safeHandIns()

local function successfulActions()
    local failures={}
    local who=player('actions')
    local q={id='actions',tasks={}}
    local function task(id,kind,action,extra)
        local t=extra or {}
        t.id,t.type,t.action,t.count=id,kind,action,20
        q.tasks[#q.tasks+1]=t
    end
    task('any','BUILD'); task('entity','BUILD','ENTITY')
    task('wood','BUILD','BARRICADE',{targets={'Planks'}}); task('board','BUILD','BARRICADE')
    task('water','FARM','WATER',{target='Peas'})
    task('pet','ANIMAL','PET',{animalType='sheep'}); task('meat','ANIMAL','BUTCHER',{animalType='sheep'})
    task('food','EAT'); task('smoke','EAT',nil,{item='Base.CigaretteSingle'})
    task('apple','EAT',nil,{items={'Base.Apple'}})
    D.order,D.quests={q},{actions=q}
    local c=S.context(who)
    local function expect(id,n,reason)
        local got=c.progress['actions:'..id] or 0
        if got~=n then failures[#failures+1]=reason..' '..id..'='..got end
    end
    local square={objects=list({}),special=list({})}
    function square:getObjects() return self.objects end
    function square:getSpecialObjects() return self.special end
    function square:RemoveTileObject() end
    local script={getOnCreate=function() return 'BuildRecipeCode.barricade.OnCreate' end,
        getName=function() return 'BarricadePlanks' end,getAllRecordedConsumedItems=function() return list({true}) end}
    local build={character=who,objectInfo={getScript=function() return script end},craftRecipe=script,square=square}
    ISBuildIsoEntity.create(build)
    expect('any',0,'002 failed placement')
    local window={class='IsoWindow',getNorth=function() return true end,getOppositeSquare=function() end,
        getBarricadeOnSameSquare=function() return square.special[1] end}
    function window:addBarricadesFromCraftRecipe()
        square.special[1]={class='IsoBarricade',n=1,canAddPlank=function() return true end,
            getNumPlanks=function(self) return self.n end,addPlank=function(self) self.n=self.n+1 end,
            isMetal=function() return false end,isMetalBar=function() return false end,
            transmitCompleteItemToClients=function() end,sendObjectChange=function() end}
        return square.special[1]
    end
    square.objects[1]=window; IsoObjectChange={STATE=1}
    ISBuildIsoEntity.create(build); ISBuildIsoEntity.create(build)
    expect('wood',2,'002 target and added plank'); expect('board',2,'002 normal placement')
    expect('any',2,'002 duplicate'); expect('entity',0,'002 generic duplicate')
    local crop={waterLvl=90,typeOfSeed='Peas'}
    function crop:water(_,uses) self.waterLvl=math.min(100,self.waterLvl+uses*10) end
    SFarmingSystem={instance={getLuaObjectAt=function(_,x) if x==3 then return crop end end,
        getLuaObjectOnSquare=function(_,sq) if sq==square then return crop end end,noise=function() end}}
    function square:getX() return 3 end
    function square:getY() return 2 end
    function square:getZ() return 0 end
    local function watering(uses)
        return {character=who,sq=square,item={setJobDelta=function() end,getContainer=function() end},uses=uses,useItemOneUnit=function() end}
    end
    local function increment(actor,x) SFarmingSystemCommands.water(actor,{x=x or 3,y=2,z=0,uses=1}) end
    increment(who); expect('water',0,'003 no action')
    crop.waterLvl=80
    local water=watering(0)
    ISWaterPlantAction.start(water); increment(who); increment(who)
    ISWaterPlantAction.complete(water); expect('water',1,'003 incremental only')
    crop.waterLvl=70; water=watering(1)
    ISWaterPlantAction.start(water); increment(who); ISWaterPlantAction.complete(water)
    expect('water',2,'003 incremental and remainder')
    water=watering(0); ISWaterPlantAction.start(water); increment(player('other')); increment(who,4); ISWaterPlantAction.complete(water)
    expect('water',2,'003 foreign or wrong square')
    water=watering(1); ISWaterPlantAction.start(water); increment(who); ISWaterPlantAction.complete(water)
    expect('water',2,'003 capped')
    crop.waterLvl=50; water=watering(0)
    ISWaterPlantAction.start(water); ISWaterPlantAction.stop(water); increment(who)
    expect('water',2,'003 stopped')
    ISWaterPlantAction.complete(watering(1)); expect('water',3,'003 complete only')
    if ISWaterPlantAction.serverStart then ISWaterPlantAction.serverStart(water) end
    increment(who); ISWaterPlantAction.complete(water); expect('water',4,'003 MP start')
    local pet={character=who,animal=animal,forceStop=function(self) self.stopped=true end}
    mp=false
    local pending
    CFarmingSystem={instance={sendCommand=function(_,actor,cmd,args)
        assert(actor==who and cmd=='water'); pending=args
    end}}
    Metabolics={}; ISFarmingMenu={getWaterUsesInteger=function() return 1 end}
    who.faceLocation,who.setMetabolicTarget=function() end,function() end
    water=watering(1)
    water.usesUsed,water.deltaPerUse,water.getJobDelta=0,1,function() return 1 end
    crop.waterLvl=40
    ISWaterPlantAction.start(water); ISWaterPlantAction.update(water); ISWaterPlantAction.complete(water)
    expect('water',4,'003 queued request alone')
    assert(water.uses==0 and pending and crop.waterLvl==40)
    SFarmingSystemCommands.water(who,pending); SFarmingSystemCommands.water(who,pending)
    expect('water',5,'003 final SP update after complete')
    ISPetAnimal.animEvent(pet,'other'); expect('pet',0,'004 wrong event')
    ISPetAnimal.animEvent(pet,'pettingFinished'); assert(pet.stopped)
    expect('pet',1,'004 SP forceStop')
    mp=true
    ISPetAnimal.animEvent(pet,'pettingFinished'); ISPetAnimal.complete(pet); expect('pet',1,'004 replay')
    ISPetAnimal.complete({character=who,animal=animal}); expect('pet',2,'004 fallback')
    local cut={character=who,body=corpse()}
    cut.body.unsupported=true; ISButcherAnimal.complete(cut)
    cut.body=corpse(); cut.body.empty=true; ISButcherAnimal.complete(cut); expect('meat',0,'005 no yield')
    for _,remove in ipairs({true,false}) do
        local body=corpse(); body.remove=remove
        local action={character=who,body=body}
        ISButcherAnimal.complete(action); ISButcherAnimal.complete(action)
    end
    expect('meat',2,'005 ground')
    local function noop() end
    syncVisuals,syncClothingFields,sendHumanVisual,addBloodSplat,ZombRandFloat,who.addBlood=noop,noop,noop,noop,noop,noop
    ButcheringUtil.isHookUsingSameCharacter=function(h) return h.allowed end
    ButcheringUtil.getAllPartsDef=function() return {'meat'} end
    ButcheringUtil.addAnimalPart=function(_,actor,body) if not body.empty then actor:getInventory():AddItem(instanceItem('Base.Meat')) end end
    ButcheringUtil.updateCorpseDatas,ButcheringUtil.setUsingPlayerForHook=noop,noop
    local hanging={character=who,body=corpse(),hook={getSquare=noop},perkLevel=1}
    ISRemoveMeatFromAnimal.complete(hanging); hanging.hook.allowed=true; hanging.body.empty=true
    ISRemoveMeatFromAnimal.complete(hanging); expect('meat',2,'005 denied or empty hook')
    hanging.body=corpse(); ISRemoveMeatFromAnimal.complete(hanging); ISRemoveMeatFromAnimal.complete(hanging)
    expect('meat',3,'005 hanging and replay')
    local cigarette=instanceItem('Base.CigaretteSingle'); cigarette.tag=ItemTag.SMOKABLE
    ISEatFoodAction.complete({character=who,item=cigarette,percentage=1})
    expect('food',0,'026 generic'); expect('smoke',1,'026 explicit'); expect('apple',0,'026 explicit alternatives')
    ISEatFoodAction.complete({character=who,item=instanceItem('Base.Pear'),percentage=1})
    expect('food',1,'025 wildcard'); expect('apple',0,'025 list only')
    ISEatFoodAction.complete({character=who,item=instanceItem('Base.Apple'),percentage=1})
    expect('food',2,'026 food'); expect('apple',1,'025 list match')
    assert(#failures==0,table.concat(failures,', '))
end
successfulActions()

local function transferEvidence()
    local oldCell,client,relay=getCell,isClient,sendClientCommand
    local who,other=player('bulk'),player('bystander')
    for _,actor in ipairs({who,other}) do
        function actor:getX() return 5 end
        function actor:getY() return 0 end
        function actor:getZ() return 0 end
    end
    local q={id='bulk',tasks={{id='take',type='LOOT',count=1000},{id='put',type='FARM',action='COMPOST',count=1000}}}
    D.order,D.quests={q},{bulk=q}
    local c,bag=S.context(who),who:getInventory()
    local shelf,bin=container(),container()
    do
        c.trackLoot=true
        D.order={}; S.snapshot(who,c)
        assert(not packets.snapshot.trackLoot,'008 snapshot should disable loot')
        D.order={q}; packets.track_loot=nil; S.refresh(who,c)
        assert(packets.track_loot and packets.track_loot.enabled and packets.track_loot.deltaSeq==1,'008 unlock after disabled snapshot')
    end
    local square={getX=who.getX,getY=who.getY,getZ=who.getZ}
    function square:getWorldObjects() return list({}) end
    function square:getStaticMovingObjects() return list({}) end
    function square:getVehicleContainer() end
    local function object(inv,class)
        local obj={class=class,getContainerCount=function() return 1 end,getContainerByIndex=function() return inv end,
            getContainer=function() return inv end}
        inv.parent=obj
        function inv:getSourceGrid() return square end
        return obj
    end
    local objects=list({object(shelf,'IsoObject'),object(bin,'IsoCompost')})
    function square:getObjects() return objects end
    function getCell() return {getGridSquare=function() return square end} end
    local function intent(cmd,args,actor)
        args.revision=S.editor.revision
        Events.OnClientCommand.fire('KnoxQuest',cmd,actor or who,args)
    end
    local function source(item,extra)
        local args=extra or {}
        args.itemId,args.x,args.y,args.z=item.id,5,0,0
        intent('loot_source',args)
    end
    local function move(item,dest) item.owner:Remove(item); dest:AddItem(item) end
    local function take(item,actor) intent('loot',{itemId=item.id},actor) end
    local function found() return c.progress['bulk:take'] or 0 end
    local errors={}
    local function check(ok,msg) if not ok then errors[#errors+1]=msg end end
    local old=shelf:AddItem(instanceItem('Base.Nails')); source(old)
    time=time+59900
    local fresh=shelf:AddItem(instanceItem('Base.Nails')); source(fresh)
    time=time+200
    local newest=shelf:AddItem(instanceItem('Base.Nails')); source(newest)
    move(old,bag); take(old); check(found()==0,'007 expired')
    move(fresh,bag); take(fresh,other); check(found()==0,'007 wrong sender')
    take(fresh); take(fresh); check(found()==1,'007 independent expiry')
    move(newest,bag); newest.name='Base.Pen'; take(newest); check(found()==1,'007 type mismatch')
    newest.name='Base.Nails'; take(newest); check(found()==1,'007 mismatch replay')
    local own=bag:AddItem(instanceItem('Base.Nails'))
    local action={character=who,srcContainer=bag,destContainer=shelf,queueList={{items={own}}}}
    KnoxQuestLootActive=true
    function KnoxQuestBridge.installedRevision() return tostring(S.editor.revision) end
    local sent=0
    function isClient() return true end
    function sendClientCommand(actor,module,cmd,args)
        sent=sent+1
        Events.OnClientCommand.fire(module,cmd,actor,args)
    end
    KnoxQuestLootActive=false; D.order={}
    ISInventoryTransferAction.checkQueueList(action)
    KnoxQuestLootActive=true; D.order={q}
    check(own.data.KnoxQuestSeen==true and not c.group.seen and not c.sources[own.id],'031/P1-1 outbound ownership before unlock should tag item without ModData bloat')
    move(own,shelf); source(own); move(own,bag); take(own)
    check(not c.sources[own.id] and own.data.KnoxQuestSeen==true and found()==1,'031 returned shelf item')
    local drop=bag:AddItem(instanceItem('Base.Nails'))
    if Events.OnProcessTransaction.fire then
        Events.OnProcessTransaction.fire('dropOnFloor',who,drop,{getContainer=function() return bag end})
    end
    move(drop,shelf); source(drop); move(drop,bag); take(drop)
    check(drop.data.KnoxQuestSeen==true and found()==1,'031 authoritative floor drop')
    for _,class in ipairs({ISDropVehicleItemAction,ISDropWorldItemAction}) do
        local placed=bag:AddItem(instanceItem('Base.Nails'))
        class.complete({character=who,item=placed})
        check(placed.data.KnoxQuestSeen==true,'031 direct drop')
    end
    local foreign=shelf:AddItem(instanceItem('Base.Nails'))
    source(foreign,{outbound=true}); check(not foreign.data.KnoxQuestSeen and not c.group.seen,'031 forged outbound')
    sent=0
    action.destContainer=bag
    ISInventoryTransferAction.checkQueueList(action)
    check(sent==0,'031 carried transfers')
    function action:moveGroup()
        local group=table.remove(self.queueList,1)
        for _,item in ipairs(group.items) do move(item,self.destContainer) end
        ISInventoryTransferAction.checkQueueList(self)
    end
    local function bulk(src,dest)
        action.srcContainer,action.destContainer,action.queueList=src,dest,{}
        for j=1,4 do
            local items={}
            for i=1,20 do items[i]=src:AddItem(instanceItem('Base.Apple')) end
            action.queueList[j]={items=items}
        end
        time=time+1100; sent=0
        for i=1,16 do intent('unrelated',{}) end
        ISInventoryTransferAction.checkQueueList(action)
        for i=1,4 do ISInventoryTransferAction.perform(action) end
        check(sent==8,'007 four groups used '..sent..' commands')
    end
    local start=found()
    bulk(shelf,bag); check(found()==start+80,'007 incomplete bulk pickup')
    bulk(bag,bin); check(c.progress['bulk:put']==80,'007 incomplete bulk compost')
    time=time+1100
    start=found()
    local ids={}
    for i=1,21 do ids[i]=shelf:AddItem(instanceItem('Base.Pen')).id end
    local function batch(values) intent('loot_source',{itemIds=values,x=5,y=0,z=0}) end
    batch(ids); batch({ids[1],false}); batch({[21]=ids[1]})
    check(not c.sources[ids[1]],'007 oversized or malformed')
    batch({ids[1],ids[1]}); move(shelf:getItemById(ids[1]),bag)
    intent('loot',{itemIds={ids[1],ids[1]}}); take(bag:getItemById(ids[1]))
    check(found()==start+1,'007 replay or duplicated ID')
    time=time+1100
    for i=1,64 do intent('unrelated',{}) end
    batch({ids[2]}); check(not c.sources[ids[2]],'007 64 commands/sec bypass')
    time=time+1100
    local batches={}
    for i=1,8 do
        local group={}
        for j=1,20 do group[j]=shelf:AddItem(instanceItem('Base.Pen')).id end
        batches[i]=group; batch(group)
    end
    check(c.sources[batches[1][1]] and not c.sources[batches[8][1]],'007 ID budget')
    KnoxQuestBridge.installedRevision=nil
    getCell,isClient,sendClientCommand=oldCell,client,relay
    assert(#errors==0,table.concat(errors,', '))
end
transferEvidence()

-- Run production data through the strict disk loader without the legacy fixture or test companion.
local function vanilla()
    function getActivatedMods() return list({'KnoxQuest'}) end
    files=shipped
    local root='media/data/packs/'
    assert(files[root..'vanilla_b42/pack.json'],'missing survival guide')
    D.load(nil,{},true)
    assert(D.ids.vanilla_b42 and #D.order==97 and #D.packs==1,'wrong survival guide')
    local total=0
    for path,body in pairs(files) do
        local pack=string.match(path,'^'..root..'([^/]+)/chapters/[^/]+%.json$')
        if pack and D.ids[pack] then
            for _,q in ipairs(K.json(body).quests) do
                assert(D.quests[q.id],'missing vanilla quest: '..q.id)
                total=total+1
            end
        end
    end
    assert(total==#D.order)
    local folder=root..'vanilla_b42/'
    local function rows(path)
        local names,source=listFilesInModDirectory('KnoxQuest',folder..path),{}
        table.sort(names)
        for _,name in ipairs(names) do source[#source+1]=files[folder..path..'/'..name] end
        return '['..table.concat(source,',')..']'
    end
    local function unwrap(file)
        return assert(string.match(files[folder..file],'(%[.*%])'))
    end
    local doc='{"pack":'..files[folder..'pack.json']..',"groups":'..unwrap('chapter_groups.json')
        ..',"chapters":'..rows('chapters')..',"tables":'..rows('reward_tables')..',"emergency":'..unwrap('emergency_items.json')
        ..',"EN":'..files[folder..'lang/EN.json']..',"RU":'..files[folder..'lang/RU.json']..'}'
    local community=K.json(doc)
    community.PTBR,community.EN,community.RU,community.pack.defaultLanguage=community.EN,nil,nil,'PTBR'
    K.validatePack(community,'vanilla_b42')
    community.AUTO={}
    assert(not pcall(K.validatePack,community,'vanilla_b42'))
    community.AUTO=nil
    community.pack.defaultLanguage='AUTO'
    assert(not pcall(K.validatePack,community,'vanilla_b42'))
    community.pack.defaultLanguage='PTBR'
    community['../DE']=community.PTBR
    assert(not pcall(K.validatePack,community,'vanilla_b42'))
    community['../DE']=nil
    community.PTBR[community.chapters[1].quests[1].descKey]='[[quest:missing|Broken]]'
    assert(not pcall(K.validatePack,community,'vanilla_b42'))
    saved,private,mp={},{},true
    Events.OnInitGlobalModData.fire()
    local role=admin.getRole
    local admin=player('admin')
    admin.getRole=role
    function getOnlinePlayers() return list({admin}) end
    assert(string.find(doc,'"hintKey"',1,true),'guide draft lacks item hints')
    local chunks=assert(K.packChunks(doc))
    for i,chunk in ipairs(chunks) do
        S.handle(admin,'editor_save_draft',{packId='vanilla_b42',baseRevision=0,transfer='vanilla',part=i,total=#chunks,data=chunk})
    end
    assert(admin.messages.editor_saved,admin.messages.editor_result or 'no vanilla token')
    S.handle(admin,'editor_publish',{value=savedKey(admin.messages.editor_saved,'vanilla')})
    assert(#D.order==total and packets.snapshot.revision==1 and packets.pack_published.total==#chunks)
    local function firstPage()
        S.handle(admin,'submit_task',{questId='v_first_page',taskId='step_1',revision=1})
        S.handle(admin,'claim_all',{revision=1})
    end
    firstPage()
    local bag=admin:getInventory().items
    assert(#bag==3 and bag[1].name=='Base.GranolaBar' and bag[2].name=='Base.GranolaBar' and bag[3].name=='Base.Pencil',
        'vanilla starter rolls did not grant items immediately')
    assert(admin.messages.reward_delivered=='Base.GranolaBar=2;Base.Pencil=1','vanilla starter delivery payload')
    admin.messages.reward_delivered=nil
    firstPage()
    assert(#bag==3 and not admin.messages.reward_delivered,'vanilla starter replay')
    S.handle(admin,'claim_emergency_item',{packId='vanilla_b42',itemId='dressing',revision=0})
    assert(#bag==3 and not admin.messages.reward_delivered,'stale emergency payout')
    saved,private=copySave(saved),copySave(private); Events.OnInitGlobalModData.fire()
    S.handle(admin,'editor_reset',{value='v_first_page',revision=1}); firstPage()
    assert(#bag==3 and #D.order==total and not admin.messages.reward_delivered,'replay after vanilla publish and save')
    local oldCrate=admin:getInventory():AddItem(instanceItem('KnoxQuest.LootCrate'))
    local key=tostring(oldCrate.id)
    oldCrate.data.KnoxQuestTable='starter_crate'
    saved.admin.crates[key]={id='starter_crate',item=oldCrate.name,pack='vanilla_b42',mod='KnoxQuest'}
    saved,private=copySave(saved),copySave(private); Events.OnInitGlobalModData.fire()
    S.handle(admin,'open_crate',{itemId=oldCrate.id,revision=1})
    assert(#bag==5 and not saved.admin.crates[key] and admin.messages.reward_delivered=='Base.GranolaBar=2',
        'Phase 5.1 crate did not redeem after loading the Phase 5.2 guide')
    local shippedCount=#D.packs
    local localPack=[=[{"pack":{"id":"camp","priority":0,"nameKey":"title","author":"tester","version":"1"},
        "groups":[{"id":"camp_g","titleKey":"title","order":0,"icon":"Base.Pen"}],"tables":[],"emergency":[],"DE":{"title":"Lager"},
        "chapters":[{"id":"camp_ch","groupId":"camp_g","titleKey":"title","icon":"Base.Pen","order":1,"quests":[
        {"id":"camp_q","titleKey":"title","descKey":"title","icon":"Base.Pen","tasks":[{"id":"t","type":"CHECKMARK"}]}]}]}]=]
    local badUnit=K.json(localPack)
    badUnit.chapters[1].quests[1].tasks[1].unit='minutes'
    assert(not pcall(K.validatePack,badUnit,'camp'),'CHECKMARK with invalid time unit')
    local author=player('author')
    S.handle(author,'request_sync',{})
    function getOnlinePlayers() return list({admin,author}) end
    S.handle(admin,'editor_grant_role',{value='author'})
    assert(saved.questmasters.author and packets.snapshot.canEdit and not packets.snapshot.admin,'expected Questmaster')
    local args={packId='camp',baseRevision=1,transfer='camp',part=1,total=1,data=localPack}
    S.handle(author,'editor_save_draft',args)
    assert(not author.messages.editor_saved and not D.ids.camp,'new MP pack needs admin')
    admin.messages.editor_saved=nil
    S.handle(admin,'editor_save_draft',args)
    assert(admin.messages.editor_saved and not D.ids.camp,'admin draft should stay private')
    S.handle(author,'editor_publish',{value=savedKey(admin.messages.editor_saved,'camp')})
    assert(not D.ids.camp and author.messages.editor_result=='unknown pack','Questmaster cannot add a pack')
    S.handle(admin,'editor_publish',{value=savedKey(admin.messages.editor_saved,'camp')})
    assert(D.quests.camp_q.chapterId=='camp_ch' and packets.snapshot.revision==2,'missing chapter on user publication')
    saved,private=copySave(saved),copySave(private); Events.OnInitGlobalModData.fire()
    assert(D.quests.camp_q and #D.order==total+1,'user publication lost on restart')
    local disabled=string.gsub(localPack,'"priority":0','"priority":0,"requiresMods":["MissingMod"]')
    local inactive={camp={mod='$user',chunks={disabled}}}
    local loaded=D.prepare(nil,inactive)
    assert(not loaded.ids.camp and loaded.quests.v_first_page and loaded.published.camp,'disabled user publication')
    assert(not pcall(D.prepare,nil,inactive,'camp'),'published with missing dependency')
    return 'shipped packs='..shippedCount..', quests='..total..', user discovery and admin publication'
end
local summary=vanilla()
do
    local original,listing=getModFileReader,listFilesInModDirectory
    function getActivatedMods() return list({'KnoxQuest','MyQuestPack'}) end
    function getModFileReader(mod,path)
        assert(mod=='KnoxQuest' or mod=='MyQuestPack')
        if mod=='MyQuestPack' then assert(string.find(path,'media/data/knoxquest_packs/',1,true)==1) end
        return original('KnoxQuest',path)
    end
    for path,body in pairs(starter) do files[path]=body end
    function listFilesInModDirectory(mod,path) return listing('KnoxQuest',path) end
    local candidate=KnoxQuestData.prepare(nil,{},true)
    assert(candidate.ids.starter_pack and candidate.roots.starter_pack.mod=='MyQuestPack')
    assert(#candidate.order==104 and candidate.quests.st_watch and candidate.tables.st_tools and candidate.emergency.starter_pack)
    saved,private,mp={},{},true
    Events.OnInitGlobalModData.fire()
    local reader=player('reader')
    local bag=reader:getInventory()
    function getOnlinePlayers() return list({reader}) end
    S.handle(reader,'request_sync',{})
    S.handle(reader,'submit_task',{questId='st_note',taskId='read'})
    bag:AddItem(instanceItem('Base.TinOpener'))
    local water=bag:AddItem(instanceItem('Base.WaterBottle'))
    fluid.amount=1; water.fluid=fluid
    S.handle(reader,'check_inventory',{})
    for _,quest in ipairs({'st_opener','st_water'}) do
        S.handle(reader,'claim_reward',{questId=quest,rewardId='nails'})
    end
    assert(fluid.amount==1 and #bag.items==10,'starter detection or nails')
    S.handle(reader,'submit_task',{questId='st_box',taskId='hand_in'})
    assert(#bag.items==2 and saved.reader.done.st_box,'starter hand-in')
    for i=1,2 do S.handle(reader,'claim_reward',{questId='st_box',rewardId='tool',choiceIndex=i}) end
    assert(#bag.items==3 and bag.items[3].name=='Base.Hammer','starter choice replay')
end

local function hardening()
    -- P1-4: Windows reserved device names rejected in Lua packId and language validators.
    for _,bad in ipairs({'con','prn','aux','nul','com1','com9','lpt1','lpt9','CON','NUL'}) do
        assert(not K.packId(bad),'P1-4 packId accepted '..bad)
    end
    for _,bad in ipairs({'CON','PRN','AUX','NUL'}) do
        assert(not K.language(bad),'P1-4 language accepted '..bad)
    end
    assert(K.packId('con_pack') and K.language('EN') and K.language('PTBR'))

    -- P1-1: migrate old evidence once; new items carry their own evidence.
    saved,private,mp={},{},true
    saved.offline_witness={progress={},seen={['10']=true,['compost:11']=true}}
    Events.OnInitGlobalModData.fire()
    local qLoot={id='hloot',tasks={{id='t',type='LOOT',item='Base.Nails',count=10}}}
    local qConsume={id='hcons',tasks={{id='t',type='ITEM',item='Base.Pen',count=2,consume=true}}}
    local qFluid={id='hfluid',tasks={{id='t',type='FLUID',fluid='Water',items={'Base.WaterBottle','Base.Canteen'},amount=1}}}
    D.order={qConsume,qFluid}; D.quests={hcons=qConsume,hfluid=qFluid}
    local leader,m1,m2,guest=player('h_leader'),player('h_m1'),player('h_m2'),player('h_guest')
    local online=list({leader,m1,m2,guest})
    function getOnlinePlayers() return online end
    S.handle(leader,'request_sync',{})
    local ctx=S.context(leader)
    assert(saved['$seen'] and saved['$seen']['10'] and saved['$seen']['compost:11'] and not saved.offline_witness.seen,'legacy item evidence survives migration')
    -- No LOOT quest active: floor drop tags item ModData without adding world history.
    local it0=leader:getInventory():AddItem(instanceItem('Base.Nails'))
    Events.OnProcessTransaction.fire('dropOnFloor',leader,it0,{getContainer=function() return leader:getInventory() end})
    local seenN=0
    assert(it0.data.KnoxQuestSeen==true and not ctx.group.seen,'P1-1 wrote ModData seen with zero LOOT tasks')

    -- Active LOOT quest: new drops never grow the legacy registry.
    D.order={qLoot,qConsume,qFluid}; D.quests={hloot=qLoot,hcons=qConsume,hfluid=qFluid}
    ctx.active=nil
    for i=1,4500 do
        local it=leader:getInventory():AddItem(instanceItem('Base.Nails'))
        Events.OnProcessTransaction.fire('dropOnFloor',leader,it,{getContainer=function() return leader:getInventory() end})
        assert(it.data.KnoxQuestSeen,'new ownership was not recorded on the item')
        leader:getInventory():Remove(it)
    end
    seenN=0
    for _ in pairs(saved['$seen']) do seenN=seenN+1 end
    assert(not ctx.group.seen and seenN==2,'new drops grew the legacy registry')

    -- Disband across members must NOT clone team.seen into detached user records.
    S.handle(m1,'request_sync',{}); S.handle(m2,'request_sync',{})
    S.handle(leader,'team_create',{name='Bound'})
    S.handle(leader,'team_invite',{target='h_m1'})
    S.handle(leader,'team_invite',{target='h_m2'})
    S.handle(m1,'team_accept',{teamId=saved.h_leader.teamId})
    S.handle(m2,'team_accept',{teamId=saved.h_leader.teamId})
    S.handle(leader,'team_leave',{})
    for _,uname in ipairs({'h_leader','h_m1','h_m2'}) do
        assert(not saved[uname].seen,'P1-1 disband cloned seen into '..uname)
    end
    assert(copySave(saved)['$seen']['compost:11'],'legacy evidence did not survive a persisted team split')

    -- P1-12: h: packet deduplication on check_inventory.
    leader.messages.progress_delta=nil
    S.handle(leader,'check_inventory',{})
    assert(leader.messages.progress_delta==nil,'P1-12 sent unchanged h:=0 on open')
    local pen=leader:getInventory():AddItem(instanceItem('Base.Pen'))
    S.handle(leader,'check_inventory',{})
    assert(leader.messages.progress_delta=='h:hcons:t=1','P1-12 missed first nonzero h:')
    leader.messages.progress_delta=nil
    S.handle(leader,'check_inventory',{})
    assert(leader.messages.progress_delta==nil,'P1-12 resent unchanged h:=1')
    leader:getInventory():Remove(pen)
    S.handle(leader,'check_inventory',{})
    assert(leader.messages.progress_delta=='h:hcons:t=0','P1-12 missed h: drop back to 0')
    assert(not leader.messages.task_unmet,'background inventory check showed a refusal')
    S.handle(leader,'submit_task',{questId='hcons',taskId='t'})
    assert(leader.messages.task_unmet=='hcons:t','explicit empty hand-in returned no refusal')

    -- P3-5: FLUID task checks t.items alternative containers.
    local canteen=leader:getInventory():AddItem(instanceItem('Base.Canteen'))
    fluid.amount=1; canteen.fluid=fluid
    S.handle(leader,'check_inventory',{})
    assert(saved.h_leader.done.hfluid,'P3-5 FLUID ignored t.items alternative container')

    -- P1-2: request_sync haveRevision skip + 5s publication cooldown.
    local packJson=[=[{"pack":{"id":"pub_test","priority":0,"nameKey":"t","author":"a","version":"1"},
        "groups":[{"id":"pg","titleKey":"t","order":0,"icon":"Base.Pen"}],"tables":[],"emergency":[],"EN":{"t":"T"},
        "chapters":[{"id":"pc","groupId":"pg","titleKey":"t","icon":"Base.Pen","order":1,"quests":[
        {"id":"pq","titleKey":"t","descKey":"t","icon":"Base.Pen","tasks":[{"id":"t","type":"CHECKMARK"}]}]}]}]=]
    S.editor.published.pub_test={mod='$user',chunks={packJson}}
    S.editor.revision=1; saved.packRevision=1
    D.packs={{id='pub_test'}}
    local origSend=sendServerCommand
    local pubSends=0
    function sendServerCommand(who,mod,cmd,args)
        if cmd=='pack_published' then pubSends=pubSends+1 end
        origSend(who,mod,cmd,args)
    end
    time=time+10000
    S.handle(guest,'request_sync',{haveRevision=1})
    assert(pubSends==0,'P1-2 sent publications when haveRevision matched')
    S.handle(guest,'request_sync',{})
    assert(pubSends==1,'P1-2 missed initial publication send')
    time=time+200
    S.handle(guest,'request_sync',{needPacks=true})
    assert(pubSends==1,'P1-2 allowed publication spam inside 5s cooldown')
    time=time+5000
    S.handle(guest,'request_sync',{needPacks=true})
    assert(pubSends==2,'P1-2 did not allow publication resend after 5s cooldown')
    sendServerCommand=origSend

    -- P1-3: team cooldowns, max 16 pending invites, no snapshot broadcast to invitees on team_rename.
    time=time+10000
    Events.OnClientCommand.fire('KnoxQuest','team_create',leader,{name='Alpha',revision=1})
    assert(saved.h_leader.teamId,'P1-3 team_create failed')
    local tid=saved.h_leader.teamId
    local teamObj=saved.teams[tid]
    -- Cooldown blocks immediate second team_rename.
    Events.OnClientCommand.fire('KnoxQuest','team_rename',leader,{name='Beta',revision=1})
    assert(teamObj.name=='Beta','P1-3 first team_rename failed')
    time=time+200
    Events.OnClientCommand.fire('KnoxQuest','team_rename',leader,{name='Spam',revision=1})
    assert(teamObj.name=='Beta','P1-3 team_rename bypassed 1500ms cooldown')
    -- Invite guest and verify team_rename does NOT broadcast snapshot to non-member invitee.
    time=time+2000
    Events.OnClientCommand.fire('KnoxQuest','team_invite',leader,{target='h_guest',revision=1})
    assert(teamObj.invites.h_guest,'P1-3 invite failed')
    guest.messages.snapshot=nil
    time=time+2000
    Events.OnClientCommand.fire('KnoxQuest','team_rename',leader,{name='Gamma',revision=1})
    assert(teamObj.name=='Gamma' and guest.messages.snapshot==nil,'P1-3 team_rename broadcast snapshot to non-member invitee')
    local lastSnapshot=packets.snapshot
    Events.OnClientCommand.fire('KnoxQuest','team_color',leader,{color=teamObj.color,revision=1})
    assert(packets.snapshot==lastSnapshot,'unchanged team color sent a snapshot')
    time=time+1600
    Events.OnClientCommand.fire('KnoxQuest','team_color',leader,{color='#112233',revision=1})
    Events.OnClientCommand.fire('KnoxQuest','team_color',leader,{color='#223344',revision=1})
    assert(teamObj.color=='#112233','changed team color ignored cooldown')
    -- Cap team.invites at 16.
    for i=1,20 do
        local target='inv_'..i
        saved[target]={progress={},done={},claims={},pending={},stages={},titles={},crates={},seen={},emergency={}}
        S.handle(leader,'team_invite',{target=target,revision=1})
    end
    local invCount=0
    for _ in pairs(teamObj.invites) do invCount=invCount+1 end
    assert(invCount==16,'P1-3 team.invites exceeded 16: '..invCount)

    -- P2-7: gameplay events do not pollute S.editor.activity + denied logs rate-limited per player.
    S.editor.activity={}; S.editor.cursor=0
    local qDone={id='hdone',tasks={{id='t',type='CHECKMARK'}},rewards={{id='r',type='ITEM',item='Base.Pen'}}}
    D.order={qDone}; D.quests={hdone=qDone}
    S.handle(guest,'submit_task',{questId='hdone',taskId='t',revision=1})
    S.handle(guest,'claim_all',{revision=1})
    assert(#S.editor.activity==0,'P2-7 normal gameplay polluted S.editor.activity')
    time=time+20000
    for i=1,32 do S.handle(guest,'editor_grant_role',{value='h_guest'}) end
    assert(#S.editor.activity==1,'P2-7 denied spam flushed S.editor.activity: '..#S.editor.activity)
    time=time+10500
    S.handle(guest,'editor_grant_role',{value='h_guest'})
    assert(#S.editor.activity==2,'P2-7 denied log did not resume after 10s cooldown')
end
hardening()

return true,summary..', starter_pack=7, B42 action hooks, SP/MP craft, chapter claims, bulk transfers, receipts, sequenced bridge, 13 loot files, 55 roots, hardening'
