-- Read the active distribution tables only after the first item request.
KnoxQuestLootLookup={}
local index,jobs,cursor,procedural,rooms,vehicles
local generators={['Base.Generator']=true,['Base.Generator_Blue']=true,['Base.Generator_Yellow']=true,['Base.Generator_Old']=true}

local function fullType(id)
    if string.find(id,'.',1,true) then return id end
    return 'Base.'..id
end

local function add(key,items)
    if type(items)~='table' then return end
    for i,name in pairs(items) do
        if type(i)=='number' and i>0 and i%2==1 and type(name)=='string' and name~='' then
            local w=items[i+1]
            if type(w)=='number' and w>0 and w<1e30 then
                local id=fullType(name)
                local spots=index[id] or {}
                spots[key]=(spots[key] or 0)+w
                index[id]=spots
            end
        end
    end
end

local function container(key,row)
    -- Preserve exact table names; never merge truncated or escaped keys on the bridge.
    if #key==0 or #key>256 or string.find(key,'%c') then return end
    add(key,rawget(row,'items'))
    local junk=rawget(row,'junk')
    if type(junk)=='table' then add(key,rawget(junk,'items')) end
end

local function walk(root,visit)
    if type(root)~='table' then return end
    for name,row in pairs(root) do
        if type(row)=='table' and (type(name)=='string' or type(name)=='number') then
            visit(tostring(name),row)
        end
    end
end

local function populated(rows)
    if type(rows)=='table' then
        for _,row in pairs(rows) do if type(row)=='table' then return true end end
    end
end

local function prepare(list)
    procedural,rooms,vehicles=list,SuburbsDistributions,VehicleDistributions
    index,jobs,cursor={},{},1
    local function queue(visit)
        return function(name,row) jobs[#jobs+1]={visit,name,row} end
    end
    -- One weighted source per list. Referencing rooms must not multiply its weight or occupy extra rows.
    local references={}
    walk(rooms,queue(function(room,row)
        container(room,row)
        walk(row,function(name,bin)
            if name=='junk' or name=='items' then return end
            local place=room..':'..name
            container(place,bin)
            if string.find(place,'[%c|]') or #place>254 then return end
            walk(rawget(bin,'procList'),function(_,entry)
                local key=rawget(entry,'name')
                if type(key)~='string' then return end
                local refs=references[key] or {}
                refs[place]=string.find(string.lower(key),string.lower(room),1,true)==1
                references[key]=refs
            end)
        end)
    end))
    walk(procedural,queue(function(key,row)
        local refs=references[key]
        if refs then
            local places={}
            for place in pairs(refs) do places[#places+1]=place end
            table.sort(places,function(a,b)
                if refs[a]~=refs[b] then return refs[a] end
                return a<b
            end)
            for _,place in ipairs(places) do
                if #key+#place<256 then key=key..'|'..place end
            end
        end
        container(key,row)
    end))
    -- Prefer named bins over the many vehicle aliases referencing the same table.
    local seen={}
    local function vehicle(key,row,depth)
        if seen[row] or depth>7 then return end
        seen[row]=true
        if rawget(row,'items') or rawget(row,'junk') then container('Vehicle:'..key,row); return end
        walk(row,function(name,child) vehicle(key..':'..name,child,depth+1) end)
    end
    walk(vehicles,queue(function(name,row)
        if rawget(row,'items') or rawget(row,'junk') then vehicle(name,row,0) end
    end))
    walk(vehicles,queue(function(name,row) vehicle(name,row,0) end))
end

function KnoxQuestLootLookup.reset() index,jobs,cursor,procedural,rooms,vehicles=nil,nil,nil,nil,nil,nil end

function KnoxQuestLootLookup.find(id)
    local list=type(ProceduralDistributions)=='table' and ProceduralDistributions.list
    if not index or list~=procedural or rooms~=SuburbsDistributions or vehicles~=VehicleDistributions then
        KnoxQuestLootLookup.reset()
        if not populated(list) or not populated(SuburbsDistributions) or not populated(VehicleDistributions) then return nil end
        prepare(list)
    end
    -- Keep the first request pending until every source has contributed its weights.
    if jobs then
        local deadline=getTimestampMs()+4
        local last=math.min(cursor+63,#jobs)
        while cursor<=last do
            local job=jobs[cursor]
            job[1](job[2],job[3])
            cursor=cursor+1
            if getTimestampMs()>=deadline then break end
        end
        if cursor<=#jobs then return nil end
        jobs=nil
    end
    local best={}
    id=fullType(id)
    if generators[id] then best[1]={key='Floor:Generator',weight=0} end
    for key,weight in pairs(index[id] or {}) do
        local i=generators[id] and 2 or 1
        while best[i] and (best[i].weight>weight or best[i].weight==weight and best[i].key<key) do i=i+1 end
        if i<=10 then
            table.insert(best,i,{key=key,weight=weight})
            best[11]=nil
        end
    end
    return best
end
