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

function S.now(root)
    local now=math.max(root['$clock'] or 0,getTimestampMs())
    root['$clock']=now
    return now
end

function S.duration(q)
    local seconds=math.max(q.cooldownSeconds or 0,q.schedule=='daily' and 86400 or q.schedule=='weekly' and 604800 or 0)
    if seconds>0 or q.repeatable then return math.max(1,seconds)*1000 end
end

local function timer(group,q,now)
    local delay=S.duration(q)
    if not delay then return end
    group.finished[q.id]=group.finished[q.id] or now
    local due=now+delay
    group.expires[q.id]=math.max(group.expires[q.id] or 0,due)
    group.nextReset=math.min(group.nextReset or due,due)
    return due
end

function S.expire(root,group,progress,done)
    if not group.nextReset then return end
    local now=S.now(root)
    if now<group.nextReset then return end
    group.nextReset=nil
    local expired,changed={},false
    for id,due in pairs(group.expires) do
        if due<=now then expired[id],changed=true,true
        else group.nextReset=math.min(group.nextReset or due,due) end
    end
    if not changed then return end
    -- Definitions can change mid-cycle. Expire removed tasks and quests too.
    for key in pairs(progress) do
        if expired[string.match(key,'^([^:]+):')] then progress[key]=nil end
    end
    for id in pairs(expired) do
        group.retainedBy[id]=nil
        done[id],group.expires[id],group.finished[id]=nil,nil,nil
    end
    for _,sess in pairs(sessions) do
        if sess.group==group and sess.held then
            for key in pairs(sess.held) do
                if expired[string.match(key,'^([^:]+):')] then sess.held[key]=nil end
            end
        end
    end
    group.version=(group.version or 0)+1
    if group.members and isServer() then S.resetQuests(group,expired) end
    return true
end

-- Keep the phase 3 username layout without colliding with the team registry or metadata.
function S.userKey(name)
    if name=='teams' or name=='questmasters' or name=='packRevision' or string.sub(name,1,1)=='$' then return '$user:'..name end
    return name
end

-- Old saves lack timestamps; a companion pack may first appear during request_sync.
function S.restoreTimers(c)
    if c.catalog==D.order then return end
    c.catalog=D.order
    local group=c.group
    local migrated
    for id in pairs(c.done) do
        local q=D.quests[id]
        if q and S.duration(q) then
            local due=group.expires[id]
            if due then group.nextReset=math.min(group.nextReset or due,due)
            else
                migrated=migrated or {}
                migrated[id]=timer(group,q,S.now(c.root))
            end
        end
    end
    if not migrated then return end
    local function restore(claims)
        for key,value in pairs(claims) do
            local due=migrated[string.match(key,'^([^:]+):')]
            if value==true and due then claims[key]=due end
        end
    end
    if c.team then for _,claims in pairs(group.playerClaims) do restore(claims) end
    else restore(c.claims) end
end

function S.context(p, reset)
    if not p or p:isDead() then return end
    local name=p:getUsername()
    if not name or name=='' then return end
    if not S.editor then S.loadCatalog() end
    local root=ModData.getOrCreate('KnoxQuest_State')
    -- In SP updateUsername derives the name from the current character, including after death.
    if not isServer() then
        local slot='$local:'..tostring(p:getPlayerNum())
        root[slot]=root[slot] or name
        name=root[slot]
    end
    if not root.teams or root.teams.progress then
        local moved={}
        for old,record in pairs(root) do
            if type(record)=='table' and S.userKey(old)~=old and (old~='questmasters' or type(record.progress)=='table' or record.teamId) then moved[old]=record end
        end
        for old in pairs(moved) do root[old]=nil end
        for old,record in pairs(moved) do root[S.userKey(old)]=record end
        root.teams={}
    end
    if not root['$editorKeys'] then
        for _,name in ipairs({'questmasters','packRevision'}) do
            local old=root[name]
            if type(old)=='table' and (type(old.progress)=='table' or type(old.teamId)=='string') then
                assert(not root[S.userKey(name)],'Conflicting player history')
                root[S.userKey(name)],root[name]=old,nil
            end
        end
        root.questmasters=root.questmasters or {}
        root.packRevision=S.editor.revision
        root['$editorKeys']=true
    end
    assert(root.packRevision==S.editor.revision and type(root.questmasters)=='table','Inconsistent editor state')
    if not root['$seen'] then
        local legacy={}
        local function retain(record)
            if type(record)=='table' and type(record.seen)=='table' then
                for id,owned in pairs(record.seen) do if owned then legacy[id]=true end end
                record.seen=nil
            end
        end
        -- Old item IDs remain protected across team splits; new evidence lives only on the item.
        for _,record in pairs(root) do retain(record) end
        for _,record in pairs(root.teams) do retain(record) end
        root['$seen']=legacy
    end
    local key=S.userKey(name)
    local c=sessions[name]
    if not c or c.state~=root[key] or reset then
        for id,record in pairs(root.teams) do
            if (record.members[name] or record.playerClaims[name]) and
                (not root[key] or root[key].teamId~=id or reset) then return end
        end
    end
    if not root[key] then
        root[key]={progress={},done={},claims={},pending={},stages={},titles={},crates={},emergency={}}
    end
    local user=root[key]
    local team=user.teamId and root.teams[user.teamId]
    if user.teamId and (not team or not team.members[name] or not team.playerClaims[name] or not team.claimedTeamRewards) then return end
    if not team and (user.expires or user.finished or user.retainedBy) and not user.claimedTeamRewards then return end
    if reset then
        -- The legacy admin reset may clear progress, never replay evidence or reservations.
        user.progress,user.done={},{}
        c=nil
    end
    if not c or c.state~=user or c.team~=team then
        user.emergency=user.emergency or {}
        local group=team or user
        group.expires=group.expires or {}
        group.finished=group.finished or {}
        -- Only a new or pre-team solo record can legitimately lack this ledger.
        group.claimedTeamRewards=group.claimedTeamRewards or {}
        group.retainedBy=group.retainedBy or {}
        c={state=user,name=name,root=root,team=team,group=team or user,
            progress=team and team.taskProgress or user.progress,done=team and team.completedQuests or user.done,
            claims=team and team.playerClaims[name] or user.claims}
        sessions[name]=c
    end
    if c.upload and c.upload.actor~=p then c.upload=nil end
    S.restoreTimers(c)
    if not c.busy and S.expire(root,c.group,c.progress,c.done) and not (team and isServer()) then S.syncGroup(p,c) end
    if c.version~=c.group.version then c.active=nil; c.refresh=true end
    return c
end

-- Each active completion occupies a slot under every direct parent, even an alternative.
function S.childCounts(done)
    local counts={}
    for id in pairs(done) do
        local child=D.quests[id]
        if child and child.dependencies then
            for _,parent in ipairs(child.dependencies) do
                if D.quests[parent] and D.quests[parent].maxCompletableDependents then
                    counts[parent]=(counts[parent] or 0)+1
                end
            end
        end
    end
    return counts
end

function S.available(c,q,counts)
    if not K.unlocked(q,c.done) then return false end
    if c.done[q.id] or not q.dependencies then return true end
    for _,id in ipairs(q.dependencies) do
        local cap=D.quests[id] and D.quests[id].maxCompletableDependents
        if cap then
            counts=counts or S.childCounts(c.done)
            if (counts[id] or 0)>=cap then return false end
        end
    end
    return true
end

local function taskOpen(c,q,t,steps)
    if not S.available(c,q) then return false end
    if not q.sequentialTasks then return true end
    if steps and steps[q] and not t.optional then return false end
    for _,prior in ipairs(q.tasks) do
        if prior==t then return true end
        if not prior.optional and (c.progress[q.id..':'..prior.id] or 0)<K.target(prior) then return false end
    end
    return false
end

function S.index(c)
    if c.active and c.order==D.order and c.version==c.group.version then return c.active end
    local active,counts={},S.childCounts(c.done)
    for _,q in ipairs(D.order) do
        if S.available(c,q,counts) then
            for _,t in ipairs(q.tasks) do
                local key=q.id..':'..t.id
                if (c.progress[key] or 0)<K.target(t) then
                    local list=active[t.type] or {}
                    list[#list+1]={q=q,t=t,key=key}
                    active[t.type]=list
                    if t.type=='FARM' and (not t.action or t.action=='COMPOST') then active.compost=true end
                    if q.sequentialTasks and not t.optional then break end
                end
            end
        end
    end
    c.active,c.order,c.version=active,D.order,c.group.version
    return active
end

local function positive(n) return type(n)=='number' and n>0 and n<=2147483647 and n==math.floor(n) end
local function text(s) return type(s)=='string' and #s>0 end
local function roll(tab) return K.weighted(tab.entries,ZombRand(1000000)/1000000) end

-- Build a complete grant plan before changing inventory, flags or claim keys.
local function plan(p, batch, r, choice)
    if #batch>=4096 then return false end
    local kind,tab=r.type,D.tables[r.tableId]
    if kind=='CHOICE' then
        return tab and positive(choice) and choice<=#tab.entries and plan(p,batch,tab.entries[choice])
    end
    if choice~=nil then return false end
    if kind=='RANDOM' or kind=='ALL_TABLE' then
        if not tab then return false end
        local count=kind=='RANDOM' and (tab.rolls or 1) or #tab.entries
        if not positive(count) or count>4096 then return false end
        for i=1,count do
            if not plan(p,batch,kind=='RANDOM' and roll(tab) or tab.entries[i]) then return false end
        end
        return true
    end
    local grant={reward=r}
    if kind=='ITEM' or kind=='LOOT_CRATE' then
        if kind=='LOOT_CRATE' then
            grant.pack=D.tableOwners[r.tableId]
            if not tab or not grant.pack then return false end
            grant.mod=D.roots[grant.pack].mod
        end
        local name=r.item or (kind=='LOOT_CRATE' and 'KnoxQuest.LootCrate')
        local count=r.count or 1
        if not text(name) or not positive(count) or not p:getCurrentSquare() then return false end
        batch.itemCount=(batch.itemCount or 0)+count
        if batch.itemCount>4096 then return false end
        local fluid=r.fluid and Fluid.Get(r.fluid)
        if (r.fluid or r.fluidAmount) and (not fluid or kind~='ITEM') then return false end
        grant.items={}
        for i=1,count do
            local item=instanceItem(name)
            if not item or item:getFullType()~=name then return false end
            -- AddWorldInventoryItem replaces these items with an IsoGenerator, losing the crate ID.
            if string.find(name,'.Generator',1,true) or item:hasTag(ItemTag.GENERATOR) and item:getWorldObjectSprite() then
                if kind=='LOOT_CRATE' then return false end
                grant.generator=true
            end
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
                    c.state.crates[tostring(item:getID())]={id=r.tableId,item=item:getFullType(),pack=g.pack,mod=g.mod}
                end
                local objects=g.generator and p:getCurrentSquare():getSpecialObjects()
                local first=objects and objects:size()
                Actions.addOrDropItem(p,item)
                if objects then
                    for i=first,objects:size()-1 do
                        local obj=objects:get(i)
                        if instanceof(obj,'IsoGenerator') and obj:getModData().generatorFullType==item:getFullType() then
                            g.dropped=g.dropped or {}
                            g.dropped[item]=true
                            break
                        end
                    end
                end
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
        elseif r.type=='TITLE' then c.state.titles[r.title]=true; c.profileChanged=true
        elseif r.type=='STAGE' then c.group.stages[r.stage]=true; c.refresh=true end
    end
end

local function pay(p,c,batch)
    local ok,err=pcall(apply,p,c,batch)
    -- Check placement after apply so a partial engine failure never reports undelivered items.
    local inventory,counts,types=p:getInventory(),{},{}
    for _,grant in ipairs(batch) do
        for _,item in ipairs(grant.items or {}) do
            local world=item:getWorldItem()
            if item:getContainer()==inventory or (world and world:getWorldObjectIndex()>=0) or (grant.dropped and grant.dropped[item]) then
                local name=item:getFullType()
                if not counts[name] then types[#types+1]=name end
                counts[name]=(counts[name] or 0)+1
            end
        end
    end
    local parts,len={},0
    for _,name in ipairs(types) do
        local key=string.gsub(string.gsub(string.gsub(name,'%%','%%25'),';','%%3B'),'=','%%3D')
        local entry=key..'='..tostring(counts[name])
        if len+(len>0 and 1 or 0)+#entry>=6000 and len>0 then
            S.send(p,'reward_delivered',{data=table.concat(parts,';')})
            parts,len={},0
        end
        parts[#parts+1]=entry
        len=len+(#parts>1 and 1 or 0)+#entry
    end
    if #parts>0 then S.send(p,'reward_delivered',{data=table.concat(parts,';')}) end
    if not ok then error(err) end
end

function S.emergency(p,c,packId,id)
    local items=D.emergency[packId]
    local item=items and items[id]
    if not item then return end
    local key=packId..':'..id
    local now=S.now(c.root)
    local due=c.state.emergency[key] or 0
    if now>=due then
        local batch={}
        if not plan(p,batch,{type='ITEM',item=item.item,count=item.count}) then return end
        due=now+item.cooldownSeconds*1000
        c.state.emergency[key]=due
        S.delta(p,'progress_delta','e:'..key,item.cooldownSeconds)
        apply(p,c,batch)
    else S.delta(p,'progress_delta','e:'..key,math.ceil((due-now)/1000)) end
end

local function remove(p,item)
    local container=item:getContainer()
    container:Remove(item)
    assert(not container:contains(item),'Item removal failed')
    sendRemoveItemFromContainer(container,item)
end

local function crateAt(p,id,a)
    local x,y,z=a.x,a.y,a.z
    local origin=p:getCurrentSquare()
    if not origin or type(x)~='number' or x~=math.floor(x) or type(y)~='number' or y~=math.floor(y)
        or z~=origin:getZ() or math.abs(x-origin:getX())>1 or math.abs(y-origin:getY())>1 then return end
    local square=getCell():getGridSquare(x,y,z)
    if not square or not origin:canReachTo(square) or (isServer() and not SafeHouse.isSafehouseAllowLoot(square,p)) then return end
    local floor=square:getWorldObjects()
    for i=0,floor:size()-1 do
        local world=floor:get(i)
        local item=world:getItem()
        if item and item:getID()==id and world:getSquare()==square and world:getWorldObjectIndex()>=0 then
            return item,world,square
        end
    end
    local objects=square:getObjects()
    for i=0,objects:size()-1 do
        local object=objects:get(i)
        if not instanceof(object,'IsoThumpable') or not object:isLockedToCharacter(p) then
            for j=0,object:getContainerCount()-1 do
                local container=object:getContainerByIndex(j)
                local item=container and container:getItemById(id)
                if item then return item end
            end
        end
    end
end

function S.openCrate(p,c,a)
    local id=a.itemId
    if type(id)~='number' then return end
    local key=tostring(id)
    local record=c.state.crates[key]
    -- A table ID alone cannot distinguish an old crate from a new pack reusing the ID.
    local root=record and D.roots[record.pack]
    if not root or not D.tables[record.id] or D.tableOwners[record.id]~=record.pack or root.mod~=record.mod then return end
    local item=p:getInventory():getItemById(id)
    local world,square
    if not item and a.x~=nil then item,world,square=crateAt(p,id,a) end
    if not item or item:getFullType()~=record.item or item:getModData().KnoxQuestTable~=record.id or not K.canRemove(p,item)
        or (not world and (not item:getContainer() or not item:getContainer():contains(item))) then return end
    local batch={}
    if not plan(p,batch,{type='RANDOM',tableId=record.id}) then return end
    c.state.crates[key]=nil
    if world then
        square:transmitRemoveItemFromSquare(world)
        assert(world:getWorldObjectIndex()==-1,'World item removal failed')
    else remove(p,item) end
    pay(p,c,batch)
    if c.profileChanged then c.profileChanged=nil; S.snapshot(p,c) end
end

function S.earned(q,c)
    local list={}
    for _,r in ipairs(q.rewards or {}) do list[#list+1]=r end
    for _,t in ipairs(q.tasks) do
        if t.bonusRewards and (c.progress[q.id..':'..t.id] or 0)>=K.target(t) then
            for _,r in ipairs(t.bonusRewards) do list[#list+1]=r end
        end
    end
    return list
end

-- Expired numeric reservations still block importing an older completion from another team.
function S.claimed(c,id,key,teamReward)
    if teamReward and c.group.retainedBy[id] then return true end
    local shared,personal=c.group.claimedTeamRewards[key],c.claims[key]
    if c.state.pending[key] or shared==true or personal==true then return true end
    return math.max(shared or 0,personal or 0)>(c.group.finished[id] or 0)
end

function S.claim(p,c,quests,rewardId,choice)
    local batch,keys={},{}
    local counts=#quests>1 and S.childCounts(c.done) or nil
    for _,q in ipairs(quests) do
        if c.done[q.id] and S.available(c,q,counts) then
            for _,r in ipairs(S.earned(q,c)) do
                local key=q.id..':'..r.id
                if (r.id==rewardId or (not rewardId and r.type~='CHOICE')) and not S.claimed(c,q.id,key,r.teamReward) then
                    if not plan(p,batch,r,choice) then return false end
                    keys[#keys+1]={key=key,q=q,team=r.teamReward}
                end
            end
        end
    end
    if #keys==0 then return false end
    -- A failed engine call may already have mutated the world. Keep uncertain grants reserved.
    for _,entry in ipairs(keys) do
        if entry.team then c.group.claimedTeamRewards[entry.key]=true
        else c.state.pending[entry.key]=true end
    end
    pay(p,c,batch)
    local parts,len,now={},0,S.now(c.root)
    for _,entry in ipairs(keys) do
        local key=entry.key
        local due=timer(c.group,entry.q,now)
        if entry.team then c.group.claimedTeamRewards[key]=due or true
        else c.claims[key]=due or true; c.state.pending[key]=nil end
        if entry.team then S.peers(c,'reward_claimed',{data='c:'..key..'=1'}) end
        if due then S.delta(p,'progress_delta','r:'..entry.q.id,math.ceil((due-now)/1000),c) end
        if len>6000 then
            S.send(p,'reward_claimed',{data=table.concat(parts,';')})
            parts,len={},0
        end
        local item='c:'..key..'=1'
        parts[#parts+1]=item
        len=len+(#parts>1 and 1 or 0)+#item
    end
    S.send(p,'reward_claimed',{data=table.concat(parts,';')})
    if c.profileChanged then c.profileChanged=nil; S.snapshot(p,c) end
    return true
end

function S.ready(q,progress,other)
    local any=false
    for _,task in ipairs(q.tasks) do
        local key=q.id..':'..task.id
        local target=K.target(task)
        if (progress[key] or 0)>=target or (other and (other[key] or 0)>=target) then any=true
        elseif not task.optional then return false end
    end
    return any
end

function S.finish(p,c,q)
    if not S.available(c,q) then return end
    -- A grant can snapshot the tracker between complementary completions on join.
    c.active=nil
    c.group.version=(c.group.version or 0)+1
    if not c.done[q.id] then
        if not S.ready(q,c.progress) then return end
        c.done[q.id]=true
        c.refresh=true
        S.delta(p,'quest_completed','d:'..q.id,1,c)
        if S.duration(q) then
            local now=S.now(c.root)
            local due=timer(c.group,q,now)
            S.delta(p,'progress_delta','r:'..q.id,math.ceil((due-now)/1000),c)
        end
    end
    if q.autoClaim and not c.state.suppressAllAutoclaim then
        -- Creation and tracker events can precede the first preference handshake.
        if c.state.suppressAllAutoclaim==nil and not c.busy then
            c.deferred=c.deferred or {}
            c.deferred[q.id]=q
        else S.claim(p,c,{q}) end
    end
    for _,r in ipairs(S.earned(q,c)) do
        if not S.claimed(c,q.id,q.id..':'..r.id,r.teamReward) then S.delta(p,'reward_ready','d:'..q.id,1); break end
    end
end

function S.advance(p,c,q,t,value,steps)
    local key,target=q.id..':'..t.id,K.target(t)
    local current=c.progress[key] or 0
    value=math.min(target,value)
    if current>=target or value==current or (c.team and value<current) or not taskOpen(c,q,t,steps) then return end
    c.progress[key]=value
    S.delta(p,'progress_delta','t:'..key,math.floor(value),c)
    if value<target then return end
    -- Refresh can rebuild the index during this same event. Keep its frontier fixed.
    if q.sequentialTasks and not t.optional then
        if steps then steps[q]=true end
        c.refresh=true
    end
    local wasDone=c.done[q.id]
    S.finish(p,c,q)
    if t.optional and (wasDone or not c.done[q.id]) then S.peers(c,'team_optional',{data=key}) end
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

function S.matchesItem(t,name)
    if not t.item and not t.items or t.item and name==t.item then return true end
    if t.items then
        for _,id in ipairs(t.items) do if name==id then return true end end
    end
    return false
end

local function check(p,c,entry,items,submit,steps)
    local t,key=entry.t,entry.key
    local target,found,parts=K.target(t),0,{}
    for _,item in ipairs(items) do
        local amount,fluid=0,nil
        if t.type=='ITEM' and t.item and S.matchesItem(t,item:getFullType()) then
            amount=1
        elseif t.type=='FLUID' and S.matchesItem(t,item:getFullType()) then
            fluid=item:getFluidContainer()
            local primary=fluid and fluid:getPrimaryFluid()
            if primary and primary:getFluidTypeString()==t.fluid and fluid:isPureFluid(primary) then
                amount=math.min(target-found,fluid:getAmount())
            end
        end
        if amount>0 and (not t.consume or K.canRemove(p,item)) then
            parts[#parts+1]={item=item,amount=amount,fluid=fluid}
            found=found+amount
            if fluid and target-found<=0.00001 then found=target end
            if found>=target then break end
        end
    end
    if t.consume or t.type=='FLUID' then
        local volume=t.type=='FLUID'
        -- Keep inventory readings separate from authoritative task progress.
        local held=math.floor(found)
        if volume then
            local cap=target*1000-(found<target and 1 or 0)
            held=math.min(2147483647,cap,math.floor(found*1000+0.5))
        end
        c.held=c.held or {}
        local prev=c.held[key]
        if prev~=held and (prev~=nil or held>0) then
            c.held[key]=held
            S.delta(p,'progress_delta',(volume and 'v:' or 'h:')..key,held)
        end
    end
    if submit and found<target then S.send(p,'task_unmet',{data=key}) end
    if t.consume then
        if not submit or found<target then return end
        for _,part in ipairs(parts) do
            if part.fluid then
                local expected=part.fluid:getAmount()-part.amount
                part.fluid:removeFluid(part.amount)
                syncItemFields(p,part.item)
                if math.abs(part.fluid:getAmount()-expected)>0.00001 then return end
            else remove(p,part.item) end
        end
        c.held[key]=nil
    end
    S.advance(p,c,entry.q,t,found,steps)
end

function S.inventory(p,c,questId,taskId,steps)
    local index,items=S.index(c),nil
    for _,kind in ipairs({'ITEM','FLUID'}) do
        for _,entry in ipairs(index[kind] or {}) do
            if (not questId or questId==entry.q.id) and (not taskId or taskId==entry.t.id)
                and taskOpen(c,entry.q,entry.t,steps) then
                if not items then items={}; collect(p:getInventory(),items) end
                check(p,c,entry,items,taskId~=nil,steps)
            end
        end
    end
end
