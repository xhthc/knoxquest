if isClient() then return end
require "KnoxQuest_Data"
KnoxQuestServer = {}
local S,D,K = KnoxQuestServer,KnoxQuestData,KnoxQuestShared
local sessions = {}

function S.admin(p)
    if not isServer() then return not isClient() end
    local role=p:getRole()
    return role and role:getDefaults():contains('Admin') or false
end

function S.context(p, reset)
    if not p or p:isDead() then return end
    local name=p:getUsername()
    if not name or name=='' then return end
    if not D.order then D.load() end
    local root=ModData.getOrCreate('KnoxQuest_State')
    -- In SP updateUsername derives the name from the current character, including after death.
    if not isServer() then
        local slot='$local:'..tostring(p:getPlayerNum())
        root[slot]=root[slot] or name
        name=root[slot]
    end
    if reset or not root[name] then
        root[name]={progress={},done={},claims={},pending={},stages={},titles={},crates={},seen={}}
    end
    local c=sessions[name]
    if not c or c.state~=root[name] then
        c={state=root[name]}
        sessions[name]=c
    end
    return c
end

function S.index(c)
    if c.active and c.order==D.order then return c.active end
    local active,state={},c.state
    for _,q in ipairs(D.order) do
        if K.unlocked(q,state.done) then
            for _,t in ipairs(q.tasks) do
                local key=q.id..':'..t.id
                if (state.progress[key] or 0)<K.target(t) then
                    local list=active[t.type] or {}
                    list[#list+1]={q=q,t=t,key=key}
                    active[t.type]=list
                end
            end
        end
    end
    c.active,c.order=active,D.order
    return active
end

local function positive(n) return type(n)=='number' and n>0 and n<=2147483647 and n==math.floor(n) end
local function text(s) return type(s)=='string' and #s>0 end
local function roll(tab) return K.weighted(tab.entries,ZombRand(1000000)/1000000) end

-- Build a complete grant plan before changing inventory, flags or claim keys.
local function plan(p, batch, r, choice)
    if r.teamReward then return false end
    local kind,tab=r.type,D.tables[r.tableId]
    if kind=='CHOICE' then
        return tab and positive(choice) and choice<=#tab.entries and plan(p,batch,tab.entries[choice])
    end
    if choice~=nil then return false end
    if kind=='RANDOM' or kind=='ALL_TABLE' then
        if not tab then return false end
        local count=kind=='RANDOM' and (tab.rolls or 1) or #tab.entries
        if not positive(count) then return false end
        for i=1,count do
            if not plan(p,batch,kind=='RANDOM' and roll(tab) or tab.entries[i]) then return false end
        end
        return true
    end
    local grant={reward=r}
    if kind=='ITEM' or kind=='LOOT_CRATE' then
        if kind=='LOOT_CRATE' and not tab then return false end
        local name=r.item or (kind=='LOOT_CRATE' and 'KnoxQuest.LootCrate')
        local count=r.count or 1
        if not text(name) or not positive(count) or not p:getCurrentSquare() then return false end
        local fluid=r.fluid and Fluid.Get(r.fluid)
        if (r.fluid or r.fluidAmount) and (not fluid or kind~='ITEM') then return false end
        grant.items={}
        for i=1,count do
            local item=instanceItem(name)
            if not item or item:getFullType()~=name then return false end
            if fluid then
                local container=item:getFluidContainer()
                if not container then return false end
                local amount=r.fluidAmount or container:getCapacity()
                if type(amount)~='number' or amount<=0 or amount>container:getCapacity() then return false end
                container:Empty()
                if not container:canAddFluid(fluid) then return false end
                container:addFluid(fluid,amount)
                if not container:isPureFluid(fluid) or math.abs(container:getAmount()-amount)>0.00001 then return false end
            end
            if tab then item:getModData().KnoxQuestTable=r.tableId end
            grant.items[i]=item
        end
    elseif kind=='XP' then
        if not text(r.perk) or not positive(r.amount) then return false end
        grant.perk=Perks.FromString(r.perk)
        if not grant.perk or grant.perk==Perks.MAX or grant.perk==Perks.None then return false end
    elseif kind=='TRAIT' then
        if not text(r.trait) then return false end
        batch.traits=batch.traits or {}
        grant.trait=K.trait(p,r.trait,batch.traits)
        if not grant.trait then return false end
    elseif kind=='RECIPE' then
        if not text(r.recipe) or not (getScriptManager():getCraftRecipe(r.recipe) or getScriptManager():getRecipe(r.recipe)) then return false end
    elseif kind=='MAP_REVEAL' then
        if type(r.x)~='number' or type(r.y)~='number' or not positive(r.w) or not positive(r.h) then return false end
    elseif kind=='TITLE' then
        if not text(r.title) then return false end
    elseif kind=='STAGE' then
        if not text(r.stage) then return false end
    else return false end
    batch[#batch+1]=grant
    return true
end

local function apply(p,c,batch)
    for _,g in ipairs(batch) do
        local r=g.reward
        if g.items then
            for _,item in ipairs(g.items) do
                if r.type=='LOOT_CRATE' then
                    c.state.crates[tostring(item:getID())]={id=r.tableId,item=item:getFullType()}
                end
                Actions.addOrDropItem(p,item)
                if r.fluid and item:getContainer()==p:getInventory() then syncItemFields(p,item) end
            end
        elseif g.perk then
            addXpNoMultiplier(p,g.perk,r.amount)
        elseif g.trait then
            if not p:hasTrait(g.trait) then p:getCharacterTraits():add(g.trait) end
            sendSyncPlayerFields(p,2)
        elseif r.type=='RECIPE' then
            p:learnRecipe(r.recipe)
            sendSyncPlayerFields(p,1)
        elseif r.type=='MAP_REVEAL' then
            local x,y=math.floor(r.x-r.w/2),math.floor(r.y-r.h/2)
            if isServer() then WorldMapVisitedServer.getInstance():setKnownInSquares(p,x,y,x+r.w-1,y+r.h-1) end
            S.send(p,'map_reveal',{x=x,y=y,x2=x+r.w-1,y2=y+r.h-1})
        elseif r.type=='TITLE' then c.state.titles[r.title]=true
        elseif r.type=='STAGE' then c.state.stages[r.stage]=true; c.refresh=true end
    end
end

local function remove(p,item)
    local container=item:getContainer()
    container:Remove(item)
    assert(not container:contains(item),'Item removal failed')
    sendRemoveItemFromContainer(container,item)
end

function S.openCrate(p,c,id)
    if type(id)~='number' then return end
    local key=tostring(id)
    local record=c.state.crates[key]
    if not record then return end
    local item=p:getInventory():getItemById(id)
    if not item or item:getFullType()~=record.item or item:getModData().KnoxQuestTable~=record.id then return end
    local batch={}
    if not plan(p,batch,{type='RANDOM',tableId=record.id}) then return end
    c.state.crates[key]=nil
    remove(p,item)
    apply(p,c,batch)
end

local function earned(q,state)
    local list={}
    for _,r in ipairs(q.rewards or {}) do list[#list+1]=r end
    for _,t in ipairs(q.tasks) do
        if t.bonusRewards and (state.progress[q.id..':'..t.id] or 0)>=K.target(t) then
            for _,r in ipairs(t.bonusRewards) do list[#list+1]=r end
        end
    end
    return list
end

function S.claim(p,c,quests,rewardId,choice)
    local state,batch,keys=c.state,{},{}
    for _,q in ipairs(quests) do
        if state.done[q.id] and K.unlocked(q,state.done) then
            for _,r in ipairs(earned(q,state)) do
                local key=q.id..':'..r.id
                if (r.id==rewardId or (not rewardId and r.type~='CHOICE')) and not state.claims[key] and not state.pending[key] then
                    if not plan(p,batch,r,choice) then return false end
                    keys[#keys+1]=key
                end
            end
        end
    end
    if #keys==0 then return false end
    -- A failed engine call may already have mutated the world. Keep uncertain grants reserved.
    for _,key in ipairs(keys) do state.pending[key]=true end
    apply(p,c,batch)
    local data=''
    for _,key in ipairs(keys) do
        state.claims[key]=true
        state.pending[key]=nil
        if #data>6000 then S.send(p,'reward_claimed',{data=data}); data='' end
        data=data..(data=='' and '' or ';')..'c:'..key..'=1'
    end
    S.send(p,'reward_claimed',{data=data})
    return true
end

function S.advance(p,c,q,t,value)
    local state,key,target=c.state,q.id..':'..t.id,K.target(t)
    local current=state.progress[key] or 0
    value=math.min(target,value)
    if current>=target or value==current or not K.unlocked(q,state.done) then return end
    state.progress[key]=value
    S.delta(p,'progress_delta','t:'..key,math.floor(value))
    if value<target then return end
    c.active=nil
    if not state.done[q.id] then
        for _,task in ipairs(q.tasks) do
            if not task.optional and (state.progress[q.id..':'..task.id] or 0)<K.target(task) then return end
        end
        state.done[q.id]=true
        c.refresh=true
        S.delta(p,'quest_completed','d:'..q.id,1)
    end
    if q.autoClaim then S.claim(p,c,{q}) end
    for _,r in ipairs(earned(q,state)) do
        if not state.claims[q.id..':'..r.id] then S.delta(p,'reward_ready','d:'..q.id,1); break end
    end
end

-- One traversal per explicit request, including bags. Never trust a client count or item reference.
local function collect(container,items)
    local list=container:getItems()
    for i=0,list:size()-1 do
        local item=list:get(i)
        items[#items+1]=item
        if instanceof(item,'InventoryContainer') then collect(item:getItemContainer(),items) end
    end
end

local function check(p,c,entry,items,submit)
    local t,key=entry.t,entry.key
    local target,found,parts=K.target(t),0,{}
    for _,item in ipairs(items) do
        local amount,fluid=0,nil
        if t.type=='ITEM' and item:getFullType()==t.item and not (t.consume and instanceof(item,'InventoryContainer')
            and item:getItemContainer():getItems():size()>0) then
            amount=1
        elseif t.type=='FLUID' and (not t.item or item:getFullType()==t.item) then
            fluid=item:getFluidContainer()
            local primary=fluid and fluid:getPrimaryFluid()
            if primary and primary:getFluidTypeString()==t.fluid and fluid:isPureFluid(primary) then
                amount=math.min(target-found,fluid:getAmount())
            end
        end
        if amount>0 then
            parts[#parts+1]={item=item,amount=amount,fluid=fluid}
            found=found+amount
            if found>=target then break end
        end
    end
    if t.consume then
        S.delta(p,'progress_delta','h:'..key,math.floor(found))
        if not submit or found<target then return end
        for _,part in ipairs(parts) do
            if part.fluid then
                part.fluid:removeFluid(part.amount)
                syncItemFields(p,part.item)
            else remove(p,part.item) end
        end
    end
    S.advance(p,c,entry.q,t,found)
end

function S.inventory(p,c,questId,taskId)
    local index,items=S.index(c),nil
    for _,kind in ipairs({'ITEM','FLUID'}) do
        for _,entry in ipairs(index[kind] or {}) do
            if (not questId or questId==entry.q.id) and (not taskId or taskId==entry.t.id) then
                if not items then items={}; collect(p:getInventory(),items) end
                check(p,c,entry,items,taskId~=nil)
            end
        end
    end
end
