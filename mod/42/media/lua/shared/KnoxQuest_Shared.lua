KnoxQuestShared = {}
local K = KnoxQuestShared

-- Kahlua strings are Java strings. Parse data without executing pack code.
local escapes = {['"']='"', ['\\']='\\', ['/']='/', b='\b', f='\f', n='\n', r='\r', t='\t'}
local null = {}
function K.json(text)
    local pos = 1
    local function peek()
        local _,last = string.find(text, "^%s*", pos)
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
                parts[#parts+1] = string.char(tonumber(hex,16))
                pos = pos+4
            else parts[#parts+1] = assert(escapes[ch], 'Invalid escape') end
        end
    end
    local function parse(depth)
        assert(depth<64, 'JSON nesting limit')
        local ch = peek()
        if ch=='"' then return quoted() end
        if ch=='{' or ch=='[' then
            local out,close = {}, ch=='{' and '}' or ']'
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
        local n = tonumber(word)
        assert(n and n==n and math.abs(n)<1e308 and not string.match(word,'^%-?0%d'), 'Invalid number')
        return n
    end
    local value = parse(0)
    assert(peek()=='', 'Trailing JSON')
    return value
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
