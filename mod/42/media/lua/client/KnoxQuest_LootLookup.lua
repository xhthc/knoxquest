-- Read the active distribution tables only after the first item request.
KnoxQuestLootLookup={}
local index,jobs,cursor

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
    pcall(add,key,row.items)
    if type(row.junk)=='table' then pcall(add,key,row.junk.items) end
end

local function walk(root,visit)
    if type(root)~='table' then return end
    for name,row in pairs(root) do
        if type(row)=='table' and (type(name)=='string' or type(name)=='number') then
            pcall(visit,tostring(name),row)
        end
    end
end

local function prepare()
    index,jobs,cursor={},{},1
    local function queue(visit)
        return function(name,row) jobs[#jobs+1]={visit,name,row} end
    end
    if type(ProceduralDistributions)=='table' then
        pcall(function() walk(ProceduralDistributions.list,queue(container)) end)
    end
    pcall(walk,SuburbsDistributions,queue(function(room,row)
        container(room,row)
        walk(row,function(name,bin)
            if name~='junk' and name~='items' then container(room..':'..name,bin) end
        end)
    end))
    -- Prefer named bins over the many vehicle aliases referencing the same table.
    local seen={}
    local function vehicle(key,row,depth)
        if seen[row] or depth>7 then return end
        seen[row]=true
        if row.items or row.junk then container('Vehicle:'..key,row); return end
        walk(row,function(name,child) vehicle(key..':'..name,child,depth+1) end)
    end
    pcall(walk,VehicleDistributions,queue(function(name,row)
        if row.items or row.junk then vehicle(name,row,0) end
    end))
    pcall(walk,VehicleDistributions,queue(function(name,row) vehicle(name,row,0) end))
end

function KnoxQuestLootLookup.reset() index,jobs,cursor=nil,nil,nil end

function KnoxQuestLootLookup.find(id)
    if not index then
        if not (ProceduralDistributions or SuburbsDistributions or VehicleDistributions) then return {} end
        prepare()
    end
    -- Keep the first request pending until every source has contributed its weights.
    if jobs then
        local deadline=getTimestampMs()+4
        local last=math.min(cursor+63,#jobs)
        while cursor<=last do
            local job=jobs[cursor]
            pcall(job[1],job[2],job[3])
            cursor=cursor+1
            if getTimestampMs()>=deadline then break end
        end
        if cursor<=#jobs then return nil end
        jobs=nil
    end
    local best={}
    for key,weight in pairs(index[fullType(id)] or {}) do
        local i=1
        while best[i] and (best[i].weight>weight or best[i].weight==weight and best[i].key<key) do i=i+1 end
        if i<=10 then
            table.insert(best,i,{key=key,weight=weight})
            best[11]=nil
        end
    end
    return best
end
