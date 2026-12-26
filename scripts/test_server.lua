-- In-memory B42 boundary. The harness loads the shipped Lua and JSON.
local mp, saved, packets = true, {}, {}
function isClient() return false end
function isServer() return mp end
function getTimestampMs() return 100000 end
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
local function player(name)
    local inv = {items=list({})}
    function inv:getItems() return self.items end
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
return true
