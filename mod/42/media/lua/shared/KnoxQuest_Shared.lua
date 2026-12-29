KnoxQuestShared = {}
local K = KnoxQuestShared

-- Kahlua strings are Java strings. Parse data without executing pack code.
local escapes = {['"']='"', ['\\']='\\', ['/']='/', b='\b', f='\f', n='\n', r='\r', t='\t'}
local null,array = {},{}
function K.newArray() return setmetatable({},array) end
function K.isArray(v) return type(v)=='table' and getmetatable(v)==array end
function K.isObject(v) return type(v)=='table' and v~=null and not K.isArray(v) end
function K.json(text)
    local pos = 1
    local function peek()
        local _,last = string.find(text, "^[ \t\r\n]*", pos)
        pos = (last or pos-1)+1
        return string.sub(text,pos,pos)
    end
    local function quoted()
        assert(peek()=='"', 'Expected JSON string')
        local parts = {}
        pos = pos+1
        while true do
            local at = assert(string.find(text,'["\\%c]',pos), 'Unclosed JSON string')
            parts[#parts+1] = string.sub(text,pos,at-1)
            local ch = string.sub(text,at,at)
            pos = at+1
            if ch=='"' then return table.concat(parts) end
            assert(ch=='\\', 'Control character')
            ch = string.sub(text,pos,pos)
            pos = pos+1
            if ch=='u' then
                local hex = string.sub(text,pos,pos+3)
                assert(string.match(hex,'^%x%x%x%x$'), 'Invalid Unicode escape')
                local code=tonumber(hex,16)
                pos = pos+4
                if code>=55296 and code<=56319 then
                    local low=string.match(text,'^\\u([dD][c-fC-F]%x%x)',pos)
                    assert(low,'Invalid surrogate pair')
                    parts[#parts+1]=string.char(code,tonumber(low,16))
                    pos=pos+6
                else
                    assert(code<56320 or code>57343,'Invalid surrogate')
                    parts[#parts+1]=string.char(code)
                end
            else parts[#parts+1] = assert(escapes[ch], 'Invalid escape') end
        end
    end
    local function parse(depth)
        assert(depth<64, 'JSON nesting limit')
        local ch = peek()
        if ch=='"' then return quoted() end
        if ch=='{' or ch=='[' then
            local out,close = ch=='[' and K.newArray() or {}, ch=='{' and '}' or ']'
            pos = pos+1
            if peek()~=close then
                while true do
                    local key = #out+1
                    if ch=='{' then
                        key = quoted()
                        assert(out[key]==nil and peek()==':', 'Invalid or duplicate JSON key')
                        pos = pos+1
                    end
                    out[key] = parse(depth+1)
                    if peek()==close then break end
                    assert(peek()==',', 'Expected comma')
                    pos = pos+1
                end
            end
            pos = pos+1
            return out
        end
        local word = assert(string.match(text,'^[%w%.%+%-]+',pos),'Invalid JSON value')
        pos = pos+#word
        if word=='true' then return true end
        if word=='false' then return false end
        if word=='null' then return null end
        local decimal=string.match(word,'^([^eE]+)[eE][%+%-]?[0-9]+$') or word
        assert((string.match(decimal,'^%-?[0-9]+$') or string.match(decimal,'^%-?[0-9]+%.[0-9]+$'))
            and not string.match(decimal,'^%-?0[0-9]'),'Invalid number')
        local n = tonumber(word)
        assert(n and n==n and math.abs(n)<1e308, 'Invalid number')
        return n
    end
    local value = parse(0)
    assert(peek()=='', 'Trailing JSON')
    return value
end

-- Both ModData and command strings use a signed short byte count. Kahlua indexes UTF-16.
local chunkSize,maxPack=6000,1048576
K.maxPack=maxPack
function K.packChunks(text)
    if #text==0 or #text>maxPack then return end
    local chunks,at={},1
    while at<=#text do
        local last=math.min(at+chunkSize-1,#text)
        local code=string.byte(text,last)
        if code>=55296 and code<=56319 then last=last-1 end
        if last<at then return end
        chunks[#chunks+1]=string.sub(text,at,last)
        at=last+1
    end
    return chunks
end

local reserved={con=true,prn=true,aux=true,nul=true}
for i=1,9 do reserved['com'..i]=true; reserved['lpt'..i]=true end
function K.isReservedName(name)
    return type(name)=='string' and reserved[string.lower(name)]==true
end

function K.packId(id)
    return type(id)=='string' and #id<=64 and string.match(id,'^[a-z0-9_]+$')~=nil and not K.isReservedName(id)
end

function K.transferId(id)
    return type(id)=='string' and #id<=64 and string.match(id,'^[%w_%-]+$')~=nil
end

-- ClientCommand is RELIABLE, not RELIABLE_ORDERED. Never retain the packet table itself.
function K.packPart(current,cmd,a)
    local i,n,rev=a.part,a.total,a.baseRevision
    if not K.packId(a.packId) or type(a.data)~='string' or #a.data<1 or #a.data>chunkSize
        or type(rev)~='number' or not (rev>=0 and rev<=2147483647 and rev==math.floor(rev))
        or type(i)~='number' or type(n)~='number' or not (i>=1 and i<=n and n<=math.ceil(maxPack/(chunkSize-1))
            and i==math.floor(i) and n==math.floor(n))
        or not K.transferId(a.transfer) then return end
    local now=getTimestampMs()
    if not current or i==1 and current.transfer~=a.transfer then
        current={cmd=cmd,id=a.packId,revision=rev,transfer=a.transfer,total=n,chunks={},received=0,length=0,start=now}
    end
    if current.cmd~=cmd or current.id~=a.packId or current.revision~=rev or current.transfer~=a.transfer
        or n~=current.total or current.chunks[i] or now<current.start or now-current.start>30000 then return end
    current.length=current.length+#a.data
    if current.length>maxPack then return end
    current.chunks[i]=a.data
    current.received=current.received+1
    return current,current.received==n
end

function K.enabled(def, mods)
    for _,id in ipairs(def.requiresMods or {}) do if not mods[id] then return false end end
    return true
end

function K.unlocked(q, done)
    local deps = q.dependencies or {}
    local need = q.minRequiredDependencies or 0
    if need==0 then need = q.dependencyMode=='one' and math.min(1,#deps) or #deps end
    for _,id in ipairs(deps) do if done[id] then need=need-1 end end
    return need<=0
end

function K.target(t) return t.count or t.level or t.amount or 1 end

function K.canRemove(p,item)
    return not p:isEquipped(item) and not p:isAttachedItem(item)
        and (not instanceof(item,'InventoryContainer') or item:getItemContainer():getItems():size()==0)
end

function K.weighted(entries, fraction)
    local total = 0
    for _,entry in ipairs(entries) do total=total+entry.weight end
    local at = total*fraction
    for _,entry in ipairs(entries) do
        at=at-entry.weight
        if at<0 then return entry end
    end
    return entries[#entries]
end

function K.trait(player, name, planned)
    local trait = CharacterTrait.get(ResourceLocation.of(name))
    local def = trait and CharacterTraitDefinition.getCharacterTraitDefinition(trait)
    if not def then return end
    local conflicts = def:getMutuallyExclusiveTraits()
    for i=0,conflicts:size()-1 do
        local conflict=conflicts:get(i)
        if planned[conflict] or player:hasTrait(conflict) then return end
    end
    planned[trait]=true
    return trait
end
