require "KnoxQuest_Shared"
local K=KnoxQuestShared

-- Closed schemas for editable documents. The registry also checks global IDs and the DAG.
local function number(v) return type(v)=='number' and math.abs(v)<=3.4e38 end
local function integer(v) return number(v) and v>=-2147483648 and v<=2147483647 and v==math.floor(v) end
local function positive(v) return number(v) and v>0 end
local function count(v) return integer(v) and v>0 end
local function text(v) return type(v)=='string' and #v<=1024 and string.find(v,'%S') and not string.find(v,'%c') end
local function optionalKey(v) return type(v)=='string' and #v<=1024 and not string.find(v,'%c') end
local id=K.packId
local function flag(v) return type(v)=='boolean' end
local function rgb(v) return type(v)=='string' and string.match(v,'^#%x%x%x%x%x%x$') end
local function color(v) return rgb(v) or type(v)=='string' and string.match(v,'^#%x%x%x%x%x%x%x%x$') end
local function size(v) return number(v) and v>=0.75 and v<=2.5 end
local function scale(v) return number(v) and v>=0.5 and v<=3 end
local function iconScale(v) return number(v) and v>=0.3 and v<=1 end
local function nonempty(v) return K.isArray(v) and #v>0 end
local function strings(v)
    if not K.isArray(v) then return false end
    local seen={}
    for _,s in ipairs(v) do
        if not text(s) or seen[s] then return false end
        seen[s]=true
    end
    return true
end
local function alternatives(v) return nonempty(v) and strings(v) end
local function enum(words)
    local valid={}
    for word in string.gmatch(words,'%S+') do valid[word]=true end
    return function(v) return valid[v] end
end
local function window(v)
    if type(v)~='string' then return false end
    local a,b=string.match(v,'^([0-9][0-9]?)%-([0-9][0-9]?)$')
    return a and tonumber(a)<24 and tonumber(b)<=24 and tonumber(a)~=tonumber(b)
end
local shape=enum('circle square rsquare diamond pentagon hexagon octagon heart gear none')
local function fields(row,required,schema)
    assert(K.isObject(row),'Expected object')
    for key,value in pairs(row) do
        assert(schema[key] and schema[key](value),'Invalid field: '..string.sub(key,1,48))
    end
    for key in string.gmatch(required,'%S+') do assert(row[key]~=nil,'Missing field: '..key) end
end

local array,object=K.isArray,K.isObject
function K.language(code)
    return type(code)=='string' and code~='AUTO' and #code>=2 and #code<=6
        and string.match(code,'^[A-Z]+$')~=nil and not K.isReservedName(code)
end
local manifest={id=K.packId,nameKey=text,author=text,version=text,priority=integer,requiresMods=strings,replacesPacks=strings,nodePresets=object,defaultLanguage=K.language}
local preset={shape=shape,size=size,iconScale=iconScale}
local group={id=id,titleKey=text,order=integer,icon=text,accentHex=color,titleColor=rgb,defaultCollapsed=flag,requiresMods=strings}
local chapter={id=id,groupId=id,titleKey=text,icon=text,order=integer,titleColor=rgb,nodePresets=object,
    autofocusQuestId=id,sequentialTasks=flag,canvasLabels=array,defaultShape=shape,defaultSize=scale,bgTint=color,
    hideUntilUnlocked=flag,requiresMods=strings,zones=array,quest_links=array,quests=nonempty}
local label={id=id,textKey=text,x=number,y=number,color=rgb,scale=scale,lockPosition=flag,clickQuestId=id}
local zone={id=id,labelKey=text,unlockQuestId=id,hideUntilUnlocked=flag,x=number,y=number,w=positive,h=positive,tintHex=color}
local link={questId=id,x=number,y=number}
local quest={id=id,chapterId=id,titleKey=text,subtitleKey=text,descKey=text,icon=text,x=number,y=number,size=size,shape=shape,
    nodePreset=id,iconScale=iconScale,hideDependentLines=flag,sequentialTasks=flag,maxCompletableDependents=count,
    hideExcludedDependents=flag,tags=strings,optional=flag,tier=enum('standard milestone key'),dependencies=strings,
    dependencyMode=enum('all one'),minRequiredDependencies=integer,hideUntilDepsComplete=flag,hideDependencyLines=flag,
    hideLockIcon=flag,autoClaim=flag,repeatable=flag,requiresMods=strings,cooldownSeconds=integer,
    schedule=enum('none daily weekly'),tasks=nonempty,rewards=array}
local task={id=id,type=enum('CHECKMARK ITEM FLUID SKILL KILL CRAFT BUILD EAT SURVIVE ANIMAL LOOT VISIT READ FARM FISH HARVEST REPAIR DRIVE HEAL STAGE'),
    labelKey=optionalKey,hintKey=optionalKey,icon=text,item=text,count=count,items=alternatives,targets=alternatives,window=window,level=count,amount=count,
    perk=text,fluid=text,stage=text,action=text,x=number,y=number,z=integer,radius=number,consume=flag,optional=flag,
    bonusRewards=array,target=text,animalType=text,unit=enum('hours days'),orGroup=text,location=text}
local rewards={id=id,type=enum('ITEM XP CHOICE RANDOM ALL_TABLE LOOT_CRATE TITLE RECIPE TRAIT MAP_REVEAL STAGE'),
    teamReward=flag,weight=positive,tableId=id,count=count,amount=count,perk=text,labelKey=optionalKey,hintKey=optionalKey,icon=text,item=text,
    recipe=text,fluid=text,fluidAmount=positive,title=text,stage=text,trait=text,x=number,y=number,w=count,h=count}
local rewardTable={id=id,titleKey=text,rolls=count,entries=nonempty}
local emergency={id=id,item=text,labelKey=text,count=count,cooldownSeconds=count}
local viaTable=enum('CHOICE RANDOM ALL_TABLE LOOT_CRATE')
local actions={ANIMAL=enum('KILL BUTCHER PET MILK SHEAR FEED'),HEAL=enum('BANDAGE DISINFECT STITCH'),
    FARM=enum('SEED WATER PLOW FERTILIZE CURE COMPOST'),DRIVE=enum('ARRIVE'),BUILD=enum('ENTITY BARRICADE')}

local function checkReward(r,entry)
    fields(r,entry and 'type weight' or 'type id',rewards)
    local kind=r.type
    assert((not r.fluidAmount or r.fluid) and (not r.fluid or kind=='ITEM'),'Invalid fluid')
    assert((r.count or 1)<=1024,'Reward batch limit')
    if viaTable(kind) then assert(not entry and r.tableId,'Invalid table reference')
    else
        assert(not r.tableId,'Unexpected table reference')
        if kind=='ITEM' then assert(r.item,'Missing reward item')
        elseif kind=='XP' then assert(r.amount and r.perk,'Missing XP fields')
        elseif kind=='MAP_REVEAL' then
            assert(r.x and r.y and r.w and r.h and math.abs(r.x)+r.w<=2147483647
                and math.abs(r.y)+r.h<=2147483647 and r.w<=4096 and r.h<=4096,'Invalid reveal')
        else assert(r[string.lower(kind)],'Missing reward fields') end
    end
end

local function checkTask(t)
    fields(t,'id type',task)
    assert(not t.consume or t.type=='ITEM' or t.type=='FLUID','Invalid consumption')
    assert((t.x==nil)==(t.y==nil) and (t.radius or 0)>=0,'Invalid task coordinates')
    if t.type=='ITEM' or t.type=='FLUID' then assert(t[string.lower(t.type)],'Missing task resource')
    elseif t.type=='SKILL' then assert(t.perk,'Missing perk')
    elseif t.type=='STAGE' then assert(t.stage,'Missing stage') end
    if t.action and actions[t.type] then assert(actions[t.type](t.action),'Invalid task action') end
    if t.type=='VISIT' or t.action=='ARRIVE' then assert(t.x and t.y,'Missing location') end
    for _,r in ipairs(t.bonusRewards or {}) do checkReward(r,false) end
end

local function presets(rows)
    for key,p in pairs(rows or {}) do assert(id(key),'Invalid preset ID'); fields(p,'',preset) end
end

local function checkLinks(s,owners)
    if not s then return end
    local at=1
    while true do
        at=string.find(s,'[[quest:',at,true)
        if not at then return end
        local _,last,target=string.find(s,'^%[%[quest:([a-z0-9_]+)|[^%]\r\n]+%]%]',at)
        assert(target and owners[target],'Invalid description link')
        at=last+1
    end
end

function K.validatePack(doc,packId)
    local document={pack=object,groups=nonempty,chapters=nonempty,tables=array,emergency=array}
    local dictionaries={}
    for code,dict in pairs(doc) do
        if K.language(code) then
            document[code]=object
            dictionaries[#dictionaries+1]=dict
        end
    end
    fields(doc,'pack groups chapters tables emergency',document)
    assert(#dictionaries>0,'Missing pack language')
    fields(doc.pack,'id nameKey author version priority',manifest)
    assert(doc.pack.id==packId,'Pack mismatch')
    for _,other in ipairs(doc.pack.replacesPacks or {}) do assert(id(other) and other~=packId,'Invalid replacement') end
    presets(doc.pack.nodePresets)
    for _,dict in ipairs(dictionaries) do
        for key,value in pairs(dict) do assert(text(key) and type(value)=='string' and #value<=65536 and string.find(value,'%S'),'Invalid translation') end
    end
    for _,g in ipairs(doc.groups) do fields(g,'id titleKey order icon',group) end
    for _,item in ipairs(doc.emergency) do
        fields(item,'id item labelKey cooldownSeconds',emergency)
        assert((item.count or 1)<=1024,'Emergency batch limit')
    end
    for _,tab in ipairs(doc.tables) do
        fields(tab,'id titleKey entries',rewardTable)
        assert((tab.rolls or 1)<=128,'Roll limit')
        for _,r in ipairs(tab.entries) do checkReward(r,true) end
    end
    local owners,checked={},{}
    for _,ch in ipairs(doc.chapters) do
        fields(ch,'id groupId titleKey icon order quests',chapter)
        presets(ch.nodePresets)
        for _,q in ipairs(ch.quests) do
            fields(q,'id titleKey descKey icon tasks',quest)
            assert((q.x==nil)==(q.y==nil) and (not q.chapterId or q.chapterId==ch.id),'Invalid quest placement')
            assert(not q.nodePreset or (ch.nodePresets or {})[q.nodePreset] or (doc.pack.nodePresets or {})[q.nodePreset],'Unknown preset')
            for _,t in ipairs(q.tasks) do checkTask(t) end
            for _,r in ipairs(q.rewards or {}) do checkReward(r,false) end
            owners[q.id]=ch.id
        end
    end
    for _,ch in ipairs(doc.chapters) do
        assert(not ch.autofocusQuestId or owners[ch.autofocusQuestId]==ch.id,'Invalid autofocus')
        local labels,zones,links={},{},{}
        for _,l in ipairs(ch.canvasLabels or {}) do
            fields(l,'id textKey x y',label)
            assert(not labels[l.id] and (not l.clickQuestId or owners[l.clickQuestId]),'Invalid canvas label')
            labels[l.id]=true
        end
        for _,z in ipairs(ch.zones or {}) do
            fields(z,'id labelKey x y w h tintHex',zone)
            assert(not zones[z.id] and (not z.unlockQuestId and not z.hideUntilUnlocked or owners[z.unlockQuestId]),'Invalid zone')
            zones[z.id]=true
        end
        for _,l in ipairs(ch.quest_links or {}) do
            fields(l,'questId x y',link)
            assert(not links[l.questId] and owners[l.questId] and owners[l.questId]~=ch.id,'Invalid quest link')
            links[l.questId]=true
        end
        for _,q in ipairs(ch.quests) do
            if not checked[q.descKey] then
                for _,dict in ipairs(dictionaries) do checkLinks(dict[q.descKey],owners) end
                checked[q.descKey]=true
            end
        end
    end
end
