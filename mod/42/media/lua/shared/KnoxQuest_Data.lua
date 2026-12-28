require "KnoxQuest_Schema"
KnoxQuestData = {}
local D, K = KnoxQuestData, KnoxQuestShared
local USER,BASE='$user','KnoxQuest/packs/'

local function read(mod, path, optional)
    local reader
    if mod==USER then reader=getFileReader(path,false) else reader=getModFileReader(mod,path) end
    if not reader and optional then return end
    assert(reader, 'Missing '..mod..'/'..path)
    local lines = {}
    local line = reader:readLine()
    while line do
        lines[#lines+1] = line
        line = reader:readLine()
    end
    reader:close()
    return K.json(table.concat(lines,'\n'))
end

local function filesAt(mod,path)
    if mod==USER then return listFilesInZomboidLuaDirectory(path) end
    return listFilesInModDirectory(mod,path)
end

local function documents(mod, path)
    local list = filesAt(mod,path)
    local seen,names,result = {},{},K.newArray()
    for i=0,list:size()-1 do
        local file = list:get(i)
        if not seen[file] and string.match(file,'^[^/\\]+%.json$') then
            seen[file] = true
            names[#names+1] = file
        end
    end
    table.sort(names)
    for _,name in ipairs(names) do result[#result+1] = read(mod,path..'/'..name) end
    return result
end

local function rows(mod,path,key,optional,strict)
    local wrapper=read(mod,path,optional)
    if wrapper==nil then return K.newArray() end
    assert(K.isObject(wrapper) and K.isArray(wrapper[key]) and #wrapper[key]>0,'Missing '..key)
    if strict then for field in pairs(wrapper) do assert(field==key,'Invalid '..key..' wrapper') end end
    return wrapper[key]
end

local function register(ids,id,value)
    assert(K.packId(id) and ids[id]==nil, 'Invalid or duplicate ID: '..tostring(id))
    ids[id]=value
end

local function checkQuest(q, tables)
    local tasks, rewards, deps = {},{},{}
    assert(q.sequentialTasks==nil or type(q.sequentialTasks)=='boolean','Invalid task sequence flag')
    assert(q.hideExcludedDependents==nil or type(q.hideExcludedDependents)=='boolean','Invalid exclusion flag')
    local cap=q.maxCompletableDependents
    assert(cap==nil or type(cap)=='number' and cap>0 and cap<=2147483647 and cap==math.floor(cap),'Invalid dependent limit')
    assert(q.repeatable==nil or type(q.repeatable)=='boolean','Invalid repeat flag')
    local delay=q.cooldownSeconds==nil and 0 or q.cooldownSeconds
    assert(type(delay)=='number' and delay>=0 and delay<=2147483647 and delay==math.floor(delay),'Invalid cooldown')
    assert(q.schedule==nil or q.schedule=='none' or q.schedule=='daily' or q.schedule=='weekly','Invalid schedule')
    local function reward(r)
        register(rewards,r.id,true)
        assert(r.teamReward==nil or type(r.teamReward)=='boolean','Invalid reward scope')
        if r.tableId then assert(tables[r.tableId], 'Unknown reward table') end
    end
    for _,r in ipairs(q.rewards or {}) do reward(r) end
    assert(#q.tasks>0, 'Missing tasks')
    for _,t in ipairs(q.tasks) do
        register(tasks,t.id,true)
        assert(t.optional==nil or type(t.optional)=='boolean','Invalid optional task flag')
        local n=K.target(t)
        assert(type(n)=='number' and n>0 and n==math.floor(n) and n<=2147483647, 'Invalid target')
        if t.type=='CHECKMARK' then assert(n==1) end
        for _,r in ipairs(t.bonusRewards or {}) do assert(t.optional==true); reward(r) end
    end
    for _,id in ipairs(q.dependencies or {}) do register(deps,id,true) end
    local n=q.minRequiredDependencies or 0
    assert(n>=0 and n==math.floor(n) and n<=#(q.dependencies or {}), 'Invalid dependency threshold')
    assert(not q.dependencyMode or q.dependencyMode=='all' or q.dependencyMode=='one')
end

-- Keep a candidate registry detached until the whole replacement has passed validation.
local function build(extra,published,strict,userIds)
    local mods, roots, packs, packIds,overrides = {}, {}, {}, {}, {}
    local active=getActivatedMods()
    for i=0,active:size()-1 do mods[active:get(i)]=true end
    local function discover(mod, base, users)
        local index
        if mod==USER then index={packs=users} else index=read(mod,base..'index.json',true) end
        -- B42 lists files only. A single named pack can omit the index.
        local ids=index and index.packs or {string.lower(mod)}
        local required,known=#ids,{}
        for _,id in ipairs(ids) do known[id]=true end
        if mod~=USER and extra and extra[mod] then
            for id in pairs(extra[mod]) do if not known[id] then ids[#ids+1]=id; known[id]=true end end
        end
        for id,record in pairs(published) do
            if mod~=USER and record.mod==mod and not known[id] and K.packId(id) then ids[#ids+1]=id end
        end
        for i,id in ipairs(ids) do
            if K.packId(id) then
                local path=base..id..'/'
                local record=published[id]
                local pack
                if mod~=USER or not record or record.mod~=USER then pack=read(mod,path..'pack.json',not index or i>required) end
                if record and record.mod==mod and (mod==USER or pack and K.enabled(pack,mods)) then
                    local text=table.concat(record.chunks)
                    assert(#text<=K.maxPack,'Pack too large')
                    local doc=K.json(text)
                    K.validatePack(doc,id)
                    if strict==id then assert(K.enabled(doc.pack,mods),'Missing required mod') end
                    pack,overrides[id]=doc.pack,doc
                end
                if pack and K.enabled(pack,mods) then
                    assert(not record or record.mod==mod,'Pack owner changed')
                    assert(pack.id==id, 'Pack folder mismatch')
                    register(packIds,id,true)
                    roots[id]={mod=mod,path=path}
                    packs[#packs+1]=pack
                end
            end
        end
    end
    discover('KnoxQuest','media/data/packs/')
    for mod in pairs(mods) do if mod~='KnoxQuest' then discover(mod,'media/data/knoxquest_packs/') end end
    local users,known={},{}
    for _,id in ipairs(userIds) do users[#users+1]=id; known[id]=true end
    for id,record in pairs(published) do
        if record.mod==USER and not known[id] then assert(K.packId(id)); users[#users+1]=id end
    end
    discover(USER,BASE,users)
    table.sort(packs,function(a,b)
        if a.priority==b.priority then return a.id<b.id end
        return a.priority>b.priority
    end)
    local quests,tables,order,all,groupIds,chapterIds,emergency,tableOwners = {},{},{},{},{},{},{},{}
    for _,pack in ipairs(packs) do
        local mod,path=roots[pack.id].mod,roots[pack.id].path
        local doc=overrides[pack.id]
        if not doc then
            local check=mod==USER or strict==true or strict==pack.id
            doc={pack=pack,groups=rows(mod,path..'chapter_groups.json','groups',false,check),
                chapters=documents(mod,path..'chapters'),tables=documents(mod,path..'reward_tables'),
                emergency=rows(mod,path..'emergency_items.json','items',true,check)}
            if check then
                local names=filesAt(mod,path..'lang')
                local any=false
                for i=0,names:size()-1 do
                    local file=names:get(i)
                    if string.match(file,'%.json$') then
                        local code=string.match(file,'^([A-Z]+)%.json$')
                        assert(K.language(code),'Invalid language file')
                        if not doc[code] then doc[code]=read(mod,path..'lang/'..file) end
                        any=true
                    end
                end
                if not any then assert(mod~=USER,'Missing user pack language'); doc.EN={} end
                K.validatePack(doc,pack.id)
            end
        end
        if #doc.emergency>0 then
            local items={}
            for _,item in ipairs(doc.emergency) do
                register(items,item.id,item)
                local delay=item.cooldownSeconds
                assert(type(delay)=='number' and delay>0 and delay<=2147483647 and delay==math.floor(delay),'Invalid emergency cooldown')
                local count=item.count
                assert(count==nil or type(count)=='number' and count>0 and count<=2147483647 and count==math.floor(count),'Invalid emergency count')
                assert(type(item.item)=='string' and item.item~='','Missing emergency item')
            end
            emergency[pack.id]=items
        end
        local groups,localTables,localQuests,enabled,ids = {},{},{},{},{}
        for _,g in ipairs(doc.groups) do
            register(groupIds,g.id,true)
            groups[g.id]=K.enabled(g,mods)
        end
        for _,t in ipairs(doc.tables) do
            register(tables,t.id,t)
            tableOwners[t.id]=pack.id
            localTables[t.id]=true
            assert(#t.entries>0)
            for _,e in ipairs(t.entries) do assert(e.weight>0 and not e.tableId) end
        end
        for _,ch in ipairs(doc.chapters) do
            register(chapterIds,ch.id,true)
            assert(groups[ch.groupId]~=nil, 'Unknown group')
            assert(ch.sequentialTasks==nil or type(ch.sequentialTasks)=='boolean','Invalid chapter sequence flag')
            for _,q in ipairs(ch.quests) do
                register(all,q.id,true)
                q.packId=pack.id
                q.chapterId=ch.id
                if q.sequentialTasks==nil then q.sequentialTasks=ch.sequentialTasks end
                checkQuest(q,localTables)
                localQuests[q.id]=q
                enabled[q.id]=groups[ch.groupId] and K.enabled(ch,mods) and K.enabled(q,mods)
                ids[#ids+1]=q.id
            end
        end
        -- Iterative topological walk also handles long chains in Kahlua.
        local children,pending = {},{}
        local queue = {}
        for _,id in ipairs(ids) do
            local deps=localQuests[id].dependencies or {}
            pending[id]=#deps
            if #deps==0 then queue[#queue+1]=id end
            for _,parent in ipairs(deps) do
                assert(localQuests[parent], 'Unknown dependency')
                local list=children[parent] or {}
                list[#list+1]=id
                children[parent]=list
            end
        end
        local i=1
        while i<=#queue do
            local id=queue[i]
            local q=localQuests[id]
            if enabled[id] and K.unlocked(q,quests) then quests[id]=q; order[#order+1]=q end
            for _,child in ipairs(children[id] or {}) do
                pending[child]=pending[child]-1
                if pending[child]==0 then queue[#queue+1]=child end
            end
            i=i+1
        end
        assert(#queue==#ids,'Quest cycle')
    end
    return {quests=quests,tables=tables,tableOwners=tableOwners,order=order,packs=packs,emergency=emergency,
        mods=mods,ids=packIds,extra=extra or {},roots=roots,published=published}
end

local function indexIds()
    local index=read(USER,BASE..'index.json',true)
    if not index then return {} end
    assert(K.isObject(index) and K.isArray(index.packs),'Invalid user index.json')
    for key in pairs(index) do assert(key=='packs','Invalid user index field') end
    local ids,seen={},{}
    for _,id in ipairs(index.packs) do
        if K.packId(id) and not seen[id] then ids[#ids+1]=id; seen[id]=true
        else print('[KnoxQuest] Invalid or duplicate user pack ID') end
    end
    return ids
end

function D.indexed(id)
    for _,key in ipairs(indexIds()) do if id==key then return true end end
    return false
end

function D.prepare(extra,published,strict)
    local ok,ids=pcall(indexIds)
    if not ok then
        if type(strict)=='string' then error(ids) end
        print('[KnoxQuest] User pack index: '..tostring(ids))
        ids={}
    end
    local valid,result=pcall(build,extra,published,strict,ids)
    if valid then return result end
    if #ids==0 or type(strict)=='string' then error(result) end
    local accepted={}
    local catalog=build(extra,published,strict,accepted)
    for _,id in ipairs(ids) do
        accepted[#accepted+1]=id
        local good,candidate=pcall(build,extra,published,strict,accepted)
        if good then catalog=candidate else
            accepted[#accepted]=nil
            print('[KnoxQuest] Skipped '..id..': '..tostring(candidate))
        end
    end
    return catalog
end

function D.install(catalog)
    for k,v in pairs(catalog) do D[k]=v end
end

function D.load(extra,published,strict)
    D.install(D.prepare(extra,published or D.published or {},strict))
end

-- Client hints cannot supply paths or pack data. Only an active mod's server files qualify.
function D.include(hints)
    if type(hints)~='string' or #hints>4096 then return end
    local extra,changed={},false
    for mod,ids in pairs(D.extra) do
        extra[mod]={}
        for id in pairs(ids) do extra[mod][id]=true end
    end
    local count=0
    for field in string.gmatch(hints,'[^;]+') do
        local mod,id=string.match(field,'^([^:]+):([a-z0-9_]+)$')
        if K.packId(id) and D.mods[mod] and not D.ids[id] then
            count=count+1
            if count>32 then break end
            local base=mod=='KnoxQuest' and 'media/data/packs/' or 'media/data/knoxquest_packs/'
            local manifest=read(mod,base..id..'/pack.json',true)
            if manifest and manifest.id==id and K.enabled(manifest,D.mods) then
                extra[mod]=extra[mod] or {}
                extra[mod][id]=true
                changed=true
            end
        end
    end
    if changed then D.load(extra) end
end
