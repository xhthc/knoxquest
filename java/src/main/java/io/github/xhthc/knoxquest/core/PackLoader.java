package io.github.xhthc.knoxquest.core;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import io.github.xhthc.knoxquest.editor.PackWriter;
import io.github.xhthc.knoxquest.editor.EditSession;
import static io.github.xhthc.knoxquest.core.QuestModel.*;

/** One transaction per reload. All IDs are data, never paths. */
public final class PackLoader {
    private final Set<String> mods;
    private final Map<String,Path> roots;
    private Path users;
    private Collection<String> indexed=List.of();
    private Set<String> remote=Set.of();
    PackLoader publications(Set<String> ids) { remote=ids; return this; }
    PackLoader users(Path path,Collection<String> ids) { users=path; indexed=ids; return this; }
    final Map<String,Path> directories=new HashMap<>();
    final Map<String,Map<String,Object>> documents=new HashMap<>();
    private Map<String,Map<String,Object>> overrides=Map.of();
    private String editing;
    private final Map<String,Map<String,Object>> nodePresets=new HashMap<>();
    private final Map<String,String> localKeys=new HashMap<>();
    private final Map<String,String> titles=new HashMap<>();
    private final List<Pack> packs = new ArrayList<>();
    private final List<EmergencyItem> emergency=new ArrayList<>();
    private final List<Group> groups = new ArrayList<>();
    private final List<Chapter> chapters = new ArrayList<>();
    private final Map<String,Quest> quests = new LinkedHashMap<>();
    private final Map<String,RewardTable> tables = new LinkedHashMap<>();
    private final Set<String> groupIds = new HashSet<>(), chapterIds = new HashSet<>(), questIds = new HashSet<>();

    public PackLoader(Set<String> mods) { this(mods,Map.of()); }
    public PackLoader(Set<String> mods, Map<String,Path> roots) {
        this.mods=Set.copyOf(mods);
        this.roots=Map.copyOf(roots);
    }

    private static List<Path> folders(Path dir) throws IOException {
        if (!Files.isDirectory(dir)) return List.of();
        try (var stream = Files.list(dir)) {
            return stream.filter(p -> Files.isRegularFile(p.resolve("pack.json"))).sorted().toList();
        }
    }

    /** B42 Lua lists files but omits directories. Send names only, never paths or definitions. */
    public static String folderHints(Path root,Map<String,Path> roots) throws IOException {
        var hints=new StringBuilder();
        if (root!=null) for (Path p:folders(root.resolve("media/data/packs")))
            hints.append("KnoxQuest:").append(p.getFileName()).append(';');
        for (var mod:roots.entrySet()) for (Path p:folders(mod.getValue().resolve("media/data/knoxquest_packs")))
            hints.append(mod.getKey()).append(':').append(p.getFileName()).append(';');
        return hints.toString();
    }

    private void discover(Path dir) throws IOException {
        for (Path path:folders(dir)) register(path,read(path.resolve("pack.json")));
    }
    private void register(Path path,Map<String,Object> m) throws IOException {
            String id = id(m);
            require(path.getFileName().toString().equals(id), "Pack folder mismatch: " + id);
            var replacement=overrides.get(id);
            if (replacement!=null) {
                m=map(replacement.get("pack"));
                require(id.equals(id(m)),"Pack ID changed");
            }
            var pack = new Pack(id, text(m,"nameKey"), text(m,"author"), text(m,"version"),
                    integer(m,"priority",0), strings(m,"requiresMods"),strings(m,"replacesPacks"));
            pack.replacesPacks().forEach(PackWriter::id);
            require(!pack.replacesPacks().contains(id),"Pack cannot replace itself: "+id);
            if (!mods.containsAll(pack.requiresMods()) && !id.equals(editing)) return;
            require(directories.putIfAbsent(id,path)==null,"Duplicate pack: "+id);
            nodePresets.put(id,presets(m));
            documents.put(id,replacement!=null?replacement:document(path));
            packs.add(pack);
    }

    public static Map<String,Object> document(Path dir) throws IOException {
        var m=new LinkedHashMap<String,Object>();
        m.put("pack",read(dir.resolve("pack.json")));
        m.put("groups",objects(read(dir.resolve("chapter_groups.json")),"groups"));
        m.put("chapters",files(dir.resolve("chapters")));
        m.put("tables",Files.isDirectory(dir.resolve("reward_tables"))?files(dir.resolve("reward_tables")):List.of());
        Path items=dir.resolve("emergency_items.json");
        m.put("emergency",Files.exists(items)?objects(read(items),"items"):List.of());
        require(!Files.exists(items) || !objects(m,"emergency").isEmpty(),"Empty emergency_items.json");
        Path lang=dir.resolve("lang");
        boolean found=false;
        if (Files.isDirectory(lang,LinkOption.NOFOLLOW_LINKS)) try (var files=Files.newDirectoryStream(lang,"*.json")) {
            for (Path path:files) {
                String file=path.getFileName().toString();
                String code=file.substring(0,file.length()-5);
                require(file.endsWith(".json") && ClientPrefs.validLanguage(code) && Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS),"Invalid language file: "+file);
                m.put(code,read(path)); found=true;
            }
        }
        // Legacy packs can rely entirely on engine keys.
        if (!found) m.put("EN",Map.of());
        return m;
    }

    public Book load(Path root) throws IOException { return load(root,Map.of()); }
    public Book load(Path root,Map<String,Map<String,Object>> overrides) throws IOException {
        this.overrides=overrides;
        return build(root);
    }
    Book preview(Path root,Map<String,Map<String,Object>> source,String id) throws IOException {
        editing=id;
        return load(root,source);
    }
    private Book build(Path root) throws IOException {
        require(root != null, "Missing mod root");
        Path data=root.resolve("media/data");
        ThemeData theme = theme(read(data.resolve("theme.json")));
        discover(data.resolve("packs"));
        for (String id:mods) if (roots.containsKey(id)) discover(roots.get(id).resolve("media/data/knoxquest_packs"));
        for (String id:indexed) {
            Path path=users.resolve(PackWriter.id(id));
            if (overrides.containsKey(id)) register(path,map(overrides.get(id).get("pack")));
            else {
                PackWriter.checkUserTree(users,path);
                register(path,read(path.resolve("pack.json")));
                if (documents.containsKey(id)) io.github.xhthc.knoxquest.editor.PackSchema.validate(documents.get(id));
            }
        }
        for (String id:remote) if (!directories.containsKey(id)) {
            var doc=overrides.get(id);
            io.github.xhthc.knoxquest.editor.PackSchema.validate(doc);
            register(Path.of(".server",PackWriter.id(id)),map(doc.get("pack")));
        }
        require(directories.keySet().containsAll(overrides.keySet()),"Unknown or disabled pack");
        packs.sort(Comparator.comparingInt(Pack::priority).reversed().thenComparing(Pack::id));
        Path tr = root.resolve("media/lua/shared/Translate");
        var strings=new TreeMap<String,Map<String,String>>();
        var fallback=new HashMap<String,String>();
        try (var folders=Files.newDirectoryStream(tr)) {
            for (var dir:folders) {
                String code=dir.getFileName().toString();
                Path path=dir.resolve("IG_UI.json");
                if (ClientPrefs.validLanguage(code) && Files.isDirectory(dir,LinkOption.NOFOLLOW_LINKS)
                        && Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)) strings.put(code,translations(path));
            }
        }
        require(strings.containsKey("EN"),"Missing English UI");
        fallback.putAll(strings.get("EN"));
        for (var dict:strings.values()) dict.forEach(fallback::putIfAbsent);
        for (int i=0;i<packs.size();i++) {
            Pack pack=packs.get(i);
            var doc=documents.get(pack.id());
            localKeys.clear();
            String primary=str(map(doc.get("pack")),"defaultLanguage","EN");
            require(ClientPrefs.validLanguage(primary),"Invalid defaultLanguage");
            for (String lang:EditSession.languages(doc)) {
                var target=strings.computeIfAbsent(lang,k->new HashMap<>());
                for (var entry:map(doc.get(lang)).entrySet()) {
                    String key=entry.getKey(), scoped=pack.id()+":"+key, value=(String)entry.getValue();
                    require(!key.isBlank() && !value.isBlank() && value.length()<=65536,"Invalid translation: "+key);
                    localKeys.put(key,scoped);
                    target.put(scoped,value);
                    if (lang.equals("EN")) fallback.put(scoped,value);
                    else fallback.putIfAbsent(scoped,value);
                }
            }
            var preferred=strings.getOrDefault(primary,Map.of());
            for (String key:localKeys.values()) if (preferred.containsKey(key)) fallback.put(key,preferred.get(key));
            packs.set(i,new Pack(pack.id(),key(pack.nameKey()),pack.author(),pack.version(),pack.priority(),pack.requiresMods(),pack.replacesPacks()));
            loadPack(doc,pack,theme,strings.values());
        }
        var children = new HashMap<String,List<String>>();
        var depth = new HashMap<String,Integer>();
        int longest = 0;
        for (var q : quests.values()) {
            int level = 1;
            for (String dep : q.dependencies()) if (quests.containsKey(dep)) {
                children.computeIfAbsent(dep, k -> new ArrayList<>()).add(q.id());
                level = Math.max(level, depth.get(dep) + 1);
            }
            longest = Math.max(longest, level);
            depth.put(q.id(), level);
        }
        children.replaceAll((id, list) -> List.copyOf(list));
        titles.forEach((id,label) -> {
            for (var dict:strings.values()) if (dict.containsKey(label)) dict.put("$title:"+id,dict.get(label));
            if (fallback.containsKey(label)) fallback.put("$title:"+id,fallback.get(label));
        });
        strings.replaceAll((code,dict)->Map.copyOf(dict));
        return new Book(root, theme, List.copyOf(packs), List.copyOf(groups), List.copyOf(chapters),
                Collections.unmodifiableMap(new LinkedHashMap<>(quests)), Map.copyOf(tables), Map.copyOf(children),
                Map.copyOf(strings),Map.copyOf(fallback),longest,List.copyOf(emergency));
    }

    private String key(String raw) { return localKeys.getOrDefault(raw,raw); }
    /** Validate a detached document before assigning a directory or filtering missing mods. */
    public static void validateDocument(Map<String,Object> doc) throws IOException {
        var loader=new PackLoader(Set.of());
        var manifest=map(doc.get("pack"));
        String id=id(manifest);
        loader.editing=id; loader.overrides=Map.of(id,doc);
        loader.register(Path.of(id),manifest);
        require(ClientPrefs.validLanguage(str(manifest,"defaultLanguage","EN")),"Invalid defaultLanguage");
        List<Map<String,String>> dicts=new ArrayList<>();
        for (String code:EditSession.languages(doc)) {
            var dict=EditSession.lang(doc,code);
            dict.forEach((key,value)->require(!key.isBlank() && key.length()<=1024 && key.chars().noneMatch(Character::isISOControl)
                    && value!=null && !value.isBlank() && value.length()<=65536,"Invalid translation: "+key));
            dicts.add(dict);
        }
        loader.loadPack(doc,loader.packs.getFirst(),theme(Map.of()),dicts);
    }
    private String optionalKey(Map<String,Object> row,String name) {
        Object raw=row.getOrDefault(name,"");
        require(raw instanceof String s && s.length()<=1024 && s.chars().noneMatch(c->c<32 || c==127),"Invalid "+name);
        return raw.toString().isBlank()?"":key(raw.toString());
    }

    private void loadPack(Map<String,Object> doc, Pack pack, ThemeData theme,Collection<Map<String,String>> locales) {
        boolean edit=pack.id().equals(editing);
        if (!objects(doc,"emergency").isEmpty()) {
            Set<String> ids=new HashSet<>();
            for (var m:objects(doc,"emergency")) emergency.add(new EmergencyItem(pack.id(),unique(ids,m),
                    text(m,"item"),key(text(m,"labelKey")),batch(m,"count",1024),positive(m,"cooldownSeconds",0)));
            require(!ids.isEmpty(),"Empty emergency_items.json");
        }
        var localGroups = new HashMap<String,Group>();
        for (var m : objects(doc,"groups")) {
            String id = unique(groupIds, m);
            localGroups.put(id, new Group(id, pack.id(), key(text(m,"titleKey")), integer(m,"order",0), text(m,"icon"),
                    color(m,"accentHex",theme.color("text_secondary")), rgb(m,"titleColor"), flag(m,"defaultCollapsed"), strings(m,"requiresMods")));
        }
        Set<String> tableIds = new HashSet<>();
        for (var m : objects(doc,"tables")) {
            String id = unique(tableIds, m);
            require(!tables.containsKey(id), "Duplicate table: " + id);
            var entries = objects(m,"entries").stream().map(e -> reward(e, true, tableIds)).toList();
            require(!entries.isEmpty(), "Empty reward table " + id);
            tables.put(id, new RewardTable(id, key(text(m,"titleKey")), batch(m,"rolls",128), entries));
        }
        var raw = new LinkedHashMap<String,Map<String,Object>>();
        var local = new LinkedHashMap<String,Quest>();
        var positions = new HashMap<String,Node>();
        var enabled = new HashSet<String>();
        require(!objects(doc,"chapters").isEmpty(),"Missing chapters");
        for (var m : objects(doc,"chapters")) {
            String cid = unique(chapterIds, m);
            require(!objects(m,"quests").isEmpty(),"Missing quests: "+cid);
            var group = localGroups.get(text(m,"groupId"));
            require(group != null, "Unknown group for " + cid);
            raw.put(cid, m);
            if (edit || mods.containsAll(group.requiresMods()) && mods.containsAll(strings(m,"requiresMods"))) enabled.add(cid);
            String shape = shape(m,"defaultShape",theme.defaultShape());
            float size = size(m,"defaultSize",1);
            var presets=new HashMap<>(nodePresets.get(pack.id()));
            presets.putAll(presets(m));
            for (var item : objects(m,"quests")) {
                unique(questIds, item);
                String name=str(item,"nodePreset","");
                require(name.isEmpty() || presets.containsKey(name),"Unknown node preset: "+name);
                var preset=map(presets.getOrDefault(name,Map.of()));
                Quest q = quest(item, cid, shape(preset,"shape",shape), size, preset, tableIds,flag(m,"sequentialTasks"));
                local.put(q.id(), q);
                positions.put(q.id(), node(item, q, false));
            }
        }
        var byChapter = new HashMap<String,List<Node>>();
        for (var q:local.values()) for (var locale:locales) {
            String desc=locale.getOrDefault(q.descKey(),"");
            if (desc.contains("[[quest:")) for (var span:Markup.parse(desc)) {
                require(!span.text().contains("[[quest:"),"Malformed quest link: "+q.id());
                if (span.quest()!=null) require(local.containsKey(span.quest()),"Unknown description link: "+span.quest());
            }
        }
        for (String id : DagLayout.order(local)) {
            Quest q = local.get(id);
            if (!enabled.contains(q.chapterId()) || !edit && !mods.containsAll(q.requiresMods())) continue;
            if (q.dependencies().stream().filter(quests::containsKey).count() < q.needed()) continue;
            quests.put(id, q);
            byChapter.computeIfAbsent(q.chapterId(), k -> new ArrayList<>()).add(positions.get(id));
        }
        var active = new ArrayList<Chapter>();
        for (var m : raw.values()) {
            String cid = id(m);
            var nodes = new ArrayList<Node>();
            Set<String> links = new HashSet<>(), zoneIds = new HashSet<>();
            for (var link : objects(m,"quest_links")) {
                String target = text(link,"questId");
                Quest q = local.get(target);
                require(q != null && !q.chapterId().equals(cid) && links.add(target), "Invalid quest link: " + target);
                if (quests.containsKey(target)) nodes.add(node(link, q, true));
            }
            nodes.addAll(byChapter.getOrDefault(cid,List.of()));
            var placed = DagLayout.place(nodes, theme.baseNodeSizePx());
            if (!objects(m,"zones").isEmpty() && nodes.stream().anyMatch(n -> Float.isNaN(n.x())))
                System.err.println("[KnoxQuest] "+cid+": explicit zones with automatic x/y; verify node positions after layout");
            var index = new HashMap<String,Node>();
            for (var n : placed) index.put(n.quest().id(), n);
            var edges = new ArrayList<Edge>();
            for (var n : placed) {
                for (String dep : n.quest().dependencies()) if (index.containsKey(dep)) edges.add(new Edge(index.get(dep), n));
            }
            var zones = new ArrayList<Zone>();
            for (var z : objects(m,"zones")) {
                String id = unique(zoneIds, z);
                float w = number(z,"w",0), h = number(z,"h",0);
                require(w > 0 && h > 0 && z.containsKey("tintHex"), "Bad zone bounds or tint: " + id);
                String unlock=str(z,"unlockQuestId","");
                boolean hide=z.containsKey("hideUntilUnlocked")?flag(z,"hideUntilUnlocked"):!unlock.isEmpty();
                require(unlock.isEmpty() ? !hide : local.containsKey(unlock),"Invalid zone unlock: "+id);
                zones.add(new Zone(id, key(text(z,"labelKey")), coord(z,"x"), coord(z,"y"), w,h,color(z,"tintHex",0),unlock,hide));
            }
            String focus=str(m,"autofocusQuestId","");
            require(focus.isEmpty() || local.containsKey(focus) && local.get(focus).chapterId().equals(cid),"Invalid autofocus: "+focus);
            var labels=new ArrayList<CanvasLabel>();
            var labelIds=new HashSet<String>();
            for (var l:objects(m,"canvasLabels")) {
                String target=str(l,"clickQuestId","");
                require(target.isEmpty() || local.containsKey(target),"Invalid canvas target: "+target);
                float scale=number(l,"scale",1);
                require(scale>=.5f && scale<=3,"Invalid canvas label scale");
                labels.add(new CanvasLabel(unique(labelIds,l),key(text(l,"textKey")),coord(l,"x"),coord(l,"y"),
                        rgb(l,"color"),scale,flag(l,"lockPosition"),target));
            }
            Chapter chapter=new Chapter(cid, text(m,"groupId"), key(text(m,"titleKey")), text(m,"icon"), integer(m,"order",0),
                    shape(m,"defaultShape",theme.defaultShape()), size(m,"defaultSize",1), color(m,"bgTint",0),
                    flag(m,"hideUntilUnlocked"), strings(m,"requiresMods"), List.copyOf(zones), placed, List.copyOf(edges),
                    rgb(m,"titleColor"),List.copyOf(labels),focus);
            if (enabled.contains(cid) && byChapter.containsKey(cid)) active.add(chapter);
        }
        active.sort(Comparator.comparingInt(Chapter::order).thenComparing(Chapter::id));
        localGroups.values().stream().sorted(Comparator.comparingInt(Group::order).thenComparing(Group::id)).forEach(g -> {
            var list = active.stream().filter(c -> c.groupId().equals(g.id())).toList();
            if (edit || !list.isEmpty()) { groups.add(g); chapters.addAll(list); }
        });
    }

    private static Node node(Map<String,Object> m, Quest q, boolean link) {
        if (!link && !m.containsKey("x") && !m.containsKey("y")) return new Node(q, Float.NaN, Float.NaN, false);
        return new Node(q, coord(m,"x"), coord(m,"y"), link);
    }

    private Quest quest(Map<String,Object> m, String cid, String shape, float size, Map<String,Object> preset, Set<String> tables,boolean sequential) {
        String id = id(m), tier = str(m,"tier","standard"), mode = str(m,"dependencyMode","all");
        var deps = strings(m,"dependencies");
        int min = integer(m,"minRequiredDependencies",0);
        require(str(m,"chapterId",cid).equals(cid) && Set.of("standard","milestone","key").contains(tier)
                && Set.of("one","all").contains(mode) && min >= 0 && min <= deps.size(), "Invalid quest settings: " + id);
        Set<String> taskIds = new HashSet<>(), rewardIds = new HashSet<>();
        var tasks = new ArrayList<TaskSpec>();
        for (var t : objects(m,"tasks")) {
            TaskType type = TaskType.valueOf(text(t,"type"));
            for (String field:List.of("target","location","orGroup")) if (t.containsKey(field)) text(t,field);
            require(!flag(t,"consume") || type==TaskType.ITEM || type==TaskType.FLUID,"Only ITEM and FLUID can be consumed");
            if (t.containsKey("window")) {
                String window=text(t,"window");
                require(window.matches("([01]?[0-9]|2[0-3])-([01]?[0-9]|2[0-4])"),"Invalid time window");
                String[] hours=window.split("-");
                require(Integer.parseInt(hours[0])!=Integer.parseInt(hours[1]),"Empty time window");
            }
            for (String list:List.of("items","targets")) if (t.containsKey(list)) require(!strings(t,list).isEmpty(),"Empty "+list);
            if (t.containsKey("unit")) require(Set.of("days","hours").contains(text(t,"unit")),"Invalid time unit");
            switch (type) {
                case ITEM -> text(t,"item");
                case SKILL -> text(t,"perk");
                case FLUID -> text(t,"fluid");
                case STAGE -> text(t,"stage");
                case ANIMAL -> require(Set.of("KILL","BUTCHER","PET","MILK","SHEAR","FEED").contains(str(t,"action","PET")),"Invalid animal action");
                case HEAL -> require(Set.of("BANDAGE","DISINFECT","STITCH").contains(str(t,"action","BANDAGE")),"Invalid heal action");
                case FARM -> require(Set.of("SEED","WATER","PLOW","FERTILIZE","CURE","COMPOST").contains(str(t,"action","SEED")),"Invalid farm action");
                case DRIVE -> require(str(t,"action","ARRIVE").equals("ARRIVE"),"Invalid drive action");
                case BUILD -> require(Set.of("ENTITY","BARRICADE").contains(str(t,"action","ENTITY")),"Invalid build action");
                default -> {}
            }
            if (type==TaskType.VISIT || "ARRIVE".equals(t.get("action")) || t.containsKey("x") || t.containsKey("y")) {
                coord(t,"x"); coord(t,"y");
            }
            integer(t,"z",0);
            require(number(t,"radius",0)>=0,"Invalid radius");
            int count = positive(t,"count",positive(t,"level",positive(t,"amount",1)));
            require(type != TaskType.CHECKMARK || count == 1, "CHECKMARK count must be 1");
            var bonuses=new ArrayList<RewardSpec>();
            for (var r:objects(t,"bonusRewards")) {
                require(flag(t,"optional"),"Bonus requires optional task: "+id);
                unique(rewardIds,r); bonuses.add(reward(r,false,tables));
            }
            tasks.add(new TaskSpec(unique(taskIds,t), type, optionalKey(t,"labelKey"), optionalKey(t,"hintKey"), str(t,"icon",str(t,"item","")),
                    count, flag(t,"consume"), flag(t,"optional"), List.copyOf(bonuses), t));
        }
        require(!tasks.isEmpty(), "Missing tasks: " + id);
        var rewards = new ArrayList<RewardSpec>();
        for (var r : objects(m,"rewards")) { unique(rewardIds,r); rewards.add(reward(r,false,tables)); }
        int cooldown=integer(m,"cooldownSeconds",0);
        String schedule=str(m,"schedule","none");
        require(cooldown>=0 && Set.of("none","daily","weekly").contains(schedule),"Invalid repeat settings: "+id);
        float iconScale=number(m,"iconScale",number(preset,"iconScale",.68f));
        require(iconScale>=.3f && iconScale<=1,"Invalid iconScale: "+id);
        if (!m.containsKey("size") && !preset.containsKey("size")) size*=tier.equals("key")?1.24f:tier.equals("milestone")?1.14f:1;
        return new Quest(id, cid, key(text(m,"titleKey")), key(str(m,"subtitleKey","")), key(text(m,"descKey")), size(m,"size",size(preset,"size",size)),
                shape(m,"shape",shape), text(m,"icon"), flag(m,"optional"), tier, deps, mode, min,
                flag(m,"hideUntilDepsComplete"), flag(m,"hideDependencyLines"), flag(m,"hideLockIcon"),
                flag(m,"autoClaim"), flag(m,"repeatable") || cooldown>0 || !schedule.equals("none"), cooldown,schedule,
                strings(m,"requiresMods"), List.copyOf(tasks), List.copyOf(rewards),iconScale,flag(m,"hideDependentLines"),strings(m,"tags"),
                (boolean)m.getOrDefault("sequentialTasks",sequential),m.containsKey("maxCompletableDependents")?positive(m,"maxCompletableDependents",0):0,
                flag(m,"hideExcludedDependents"));
    }

    private RewardSpec reward(Map<String,Object> m, boolean entry, Set<String> tables) {
        var type = RewardType.valueOf(text(m,"type"));
        if (m.containsKey("id")) id(m);
        String table = str(m,"tableId","");
        require(table.isEmpty() || !entry && tables.contains(table),"Invalid table: "+table);
        require(table.isEmpty() || Set.of(RewardType.CHOICE,RewardType.RANDOM,RewardType.ALL_TABLE,RewardType.LOOT_CRATE).contains(type),"Unexpected table: "+table);
        int count=batch(m,"count",1024);
        int amount=positive(m,"amount",type==RewardType.XP?0:1);
        if (m.containsKey("fluidAmount")) { text(m,"fluid"); require(number(m,"fluidAmount",0)>0,"Invalid fluid amount"); }
        if (m.containsKey("fluid")) { require(type==RewardType.ITEM,"Only ITEM can specify a fluid"); text(m,"fluid"); text(m,"item"); }
        switch (type) {
            case CHOICE, RANDOM, LOOT_CRATE, ALL_TABLE -> require(!entry && tables.contains(table), "Invalid table: " + table);
            case ITEM -> text(m,"item");
            case XP -> text(m,"perk");
            case MAP_REVEAL -> {
                int w=positive(m,"w",0),h=positive(m,"h",0);
                require(w<=4096 && h<=4096 && Math.abs((double)coord(m,"x"))+w<=Integer.MAX_VALUE
                        && Math.abs((double)coord(m,"y"))+h<=Integer.MAX_VALUE,"Invalid map bounds");
            }
            default -> text(m,type.name().toLowerCase(Locale.ROOT));
        }
        float weight = number(m,"weight",entry ? 0 : 1);
        require(weight > 0, "Invalid weight");
        String label=optionalKey(m,"labelKey");
        if (type==RewardType.TITLE && !label.isEmpty()) titles.putIfAbsent(text(m,"title"),label);
        return new RewardSpec(entry ? "" : id(m), type, label, optionalKey(m,"hintKey"), str(m,"icon",str(m,"item","")),
                type==RewardType.XP?amount:count, table, flag(m,"teamReward"), weight, m);
    }

    static ThemeData theme(Map<String,Object> m) {
        var colors = new HashMap<String,Integer>();
        var palette = map(m.getOrDefault("palette",Map.of()));
        for (String key : palette.keySet()) colors.put(key, color(palette,key,0));
        var presets=new HashMap<String,Map<String,Integer>>();
        var overrides=map(m.getOrDefault("presets",Map.of()));
        for (String name:ClientPrefs.THEMES) {
            var values=map(overrides.getOrDefault(name,Map.of()));
            var preset=new HashMap<>(colors);
            for (String key:values.keySet()) preset.put(key,color(values,key,0));
            presets.put(name,Map.copyOf(preset));
        }
        var t = map(m.getOrDefault("typography",Map.of()));
        var fonts=new HashMap<String,FontFiles>();
        for (String name:ClientPrefs.THEMES) {
            var f=map(t.getOrDefault(name,t));
            fonts.put(name,new FontFiles(str(f,"heading_file","PT_Sans-Narrow-Web-Bold.ttf"),
                    str(f,"font_file","IBMPlexSans-Regular.ttf"),str(f,"bold_file","IBMPlexSans-SemiBold.ttf")));
        }
        var n = map(m.getOrDefault("nodes",Map.of()));
        var a = map(m.getOrDefault("motion",Map.of()));
        String preset = str(m,"themePreset",ClientPrefs.THEMES.getFirst());
        require(ClientPrefs.THEMES.contains(preset), "Invalid themePreset");
        String edge = str(m,"edgeStyle",ClientPrefs.defaultEdge(preset));
        require(ClientPrefs.EDGES.contains(edge), "Invalid edgeStyle");
        var tags=map(m.getOrDefault("tagColors",Map.of()));
        var tagColors=new HashMap<String,Integer>();
        for (String tag:tags.keySet()) tagColors.put(tag,rgb(tags,tag));
        float diameter = number(n,"base_size_px",64);
        require(diameter >= 24 && diameter <= 96, "Invalid node diameter");
        return new ThemeData(preset,Map.copyOf(fonts),
                Math.clamp(number(t,"base_size_px",17),12f,22f), Math.clamp(number(t,"title_size_px",24),16f,28f), Math.clamp(number(t,"label_size_px",15),12f,18f),
                shape(n,"default_shape","rsquare"), diameter, number(n,"border_thickness_px",2), number(n,"edge_thickness_px",2),
                edge, flag(a,"reduced_motion_default"), number(a,"hover_scale",1.06f),Map.copyOf(presets),Map.copyOf(tagColors));
    }

    private static Map<String,String> translations(Path p) throws IOException {
        var out = new HashMap<String,String>();
        read(p).forEach((key,val) -> { if (!((String)val).isBlank()) out.put(key,(String)val); });
        return out;
    }
    private static Map<String,Object> read(Path p) throws IOException {
        try { return MiniJson.parseObject(Files.readString(p)); }
        catch (IllegalArgumentException ex) { throw new IOException(p.getFileName() + ": " + ex.getMessage(), ex); }
    }
    private static List<Map<String,Object>> files(Path path) throws IOException {
        var result = new ArrayList<Map<String,Object>>();
        try (var stream = Files.list(path)) {
            for (Path file : stream.filter(f -> f.toString().endsWith(".json")).sorted().toList()) result.add(read(file));
        }
        return result;
    }
    @SuppressWarnings("unchecked")
    private static Map<String,Object> map(Object obj) { return (Map<String,Object>)Objects.requireNonNull(obj); }
    private static List<Map<String,Object>> objects(Map<String,Object> m, String key) {
        return ((List<?>)m.getOrDefault(key,List.of())).stream().map(PackLoader::map).toList();
    }
    private static List<String> strings(Map<String,Object> m, String key) {
        var values = ((List<?>)m.getOrDefault(key,List.of())).stream().map(String.class::cast).toList();
        require(values.stream().noneMatch(String::isBlank) && new HashSet<>(values).size() == values.size(), "Invalid " + key);
        return values;
    }
    private static String unique(Set<String> ids, Map<String,Object> m) {
        String id = id(m); require(ids.add(id), "Duplicate id: " + id); return id;
    }
    private static String id(Map<String,Object> m) {
        return PackWriter.id(text(m,"id"));
    }
    private static Map<String,Object> presets(Map<String,Object> m) {
        var presets=map(m.getOrDefault("nodePresets",Map.of()));
        presets.forEach((key,value)->{
            PackWriter.id(key); var p=map(value);
            shape(p,"shape","circle"); size(p,"size",1);
            float scale=number(p,"iconScale",1);
            require(scale>=.3f && scale<=1,"Invalid preset: "+key);
        });
        return presets;
    }
    private static String str(Map<String,Object> m, String k, String fallback) { return m.containsKey(k) ? text(m,k) : fallback; }
    private static String text(Map<String,Object> m, String k) {
        require(m.get(k) instanceof String s && !s.isBlank(), "Missing or invalid " + k); return (String)m.get(k);
    }
    private static boolean flag(Map<String,Object> m, String k) { return (boolean)m.getOrDefault(k,false); }
    private static int integer(Map<String,Object> m, String k, int fallback) {
        Number n = (Number)m.getOrDefault(k,fallback); require(n.intValue() == n.doubleValue(), "Invalid " + k); return n.intValue();
    }
    private static int positive(Map<String,Object> m, String k, int fallback) {
        int n = integer(m,k,fallback); require(n > 0, "Invalid " + k); return n;
    }
    private static int batch(Map<String,Object> m,String key,int limit) {
        int n=positive(m,key,1); require(n<=limit,key+" exceeds "+limit); return n;
    }
    private static float number(Map<String,Object> m, String k, float fallback) {
        float n = ((Number)m.getOrDefault(k,fallback)).floatValue(); require(Float.isFinite(n), "Invalid " + k); return n;
    }
    private static float coord(Map<String,Object> m, String k) {
        require(m.containsKey(k),"Missing coordinate: "+k); return number(m,k,0);
    }
    private static float size(Map<String,Object> m, String k, float fallback) {
        if (!m.containsKey(k)) return fallback;
        float n = number(m,k,fallback);
        require(k.equals("defaultSize") ? n>=.5 && n<=3 : n>=.75 && n<=2.5, "Invalid " + k);
        return n;
    }
    private static String shape(Map<String,Object> m, String k, String fallback) {
        String s = str(m,k,fallback); require(SHAPES.contains(s), "Invalid shape: " + s); return s;
    }
    private static int rgb(Map<String,Object> m,String k) {
        require(!m.containsKey(k) || text(m,k).length()==7,"Invalid RGB: "+k);
        return color(m,k,0);
    }
    private static int color(Map<String,Object> m, String k, int fallback) {
        if (!m.containsKey(k)) return fallback;
        String v = text(m,k); require(v.matches("#[a-fA-F0-9]{6}([a-fA-F0-9]{2})?"), "Invalid " + k); return parseHexAbgr(v, fallback);
    }
    private static void require(boolean valid, String msg) { if (!valid) throw new IllegalArgumentException(msg); }
}
