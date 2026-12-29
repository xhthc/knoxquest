package io.github.xhthc.knoxquest.editor;

import io.github.xhthc.knoxquest.core.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Pattern;
import java.util.zip.*;
import static io.github.xhthc.knoxquest.editor.EditSession.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Decode into documents. No archive entry is ever used as a filesystem destination. */
public final class PackTransfer {
    private PackTransfer() {}
    private static final int ENTRY=2*1024*1024, TOTAL=8*ENTRY, COUNT=256;
    private static final int SHARE_DECODE_LIMIT=256*1024, SHARE_JSON_LIMIT=512*1024, ARCHIVE_MAX_NODES=500_000;
    public static final class ShareTooLargeException extends IOException {
        private ShareTooLargeException() { super("Code too large for the clipboard. Export the pack as ZIP."); }
    }
    private static final String MOD="42/media/data/knoxquest_packs/";
    private static final Pattern ROOT=Pattern.compile("(?:(?:([a-zA-Z0-9_]{1,96}/)?("+MOD+"))?([a-z0-9_]{1,64})/)?pack\\.json");
    private static final Pattern DATA=Pattern.compile("(?:pack|chapter_groups|emergency_items|(?:chapters|reward_tables)/[a-z0-9_]{1,64}|lang/[A-Z]{2,6})\\.json");
    private static void require(boolean valid,String message) {
        if (!valid) throw new IllegalArgumentException(message);
    }
    public static List<Path> imports(Path cache) throws IOException {
        Path root=cache.toRealPath(),dir=PackWriter.checked(root,root.resolve("KnoxQuest/imports"));
        if (!Files.isDirectory(dir)) return List.of();
        try (var files=Files.list(dir)) {
            return files.filter(p->Files.isRegularFile(p,NOFOLLOW_LINKS) && p.toString().endsWith(".zip")).sorted().toList();
        }
    }
    public static Path export(Path cache,Map<String,Object> doc,boolean mod) throws IOException {
        PackSchema.validate(doc);
        String id=PackWriter.id(((Map<?,?>)doc.get("pack")).get("id"));
        String modId="KQ_"+id,base=mod?modId+"/"+MOD:"";
        var files=new TreeMap<String,String>();
        if (mod) {
            files.put(modId+"/42/mod.info","name="+modId+"\nid="+modId+"\nrequire=\\KnoxQuest\nversionMin=42.23\n");
            files.put(base+"index.json",MiniJsonWriter.write(Map.of("packs",List.of(id))));
        }
        PackWriter.files(doc).forEach((name,json)->{
            if (json!=null) files.put(base+id+"/"+name,MiniJsonWriter.write(json));
        });
        require(files.size()<=COUNT,"Too many files");
        Path root=cache.toRealPath(),dir=PackWriter.checked(root,root.resolve("KnoxQuest/exports"));
        Files.createDirectories(dir);
        String stamp=LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss",Locale.ROOT));
        Path temp=Files.createTempFile(dir,".kq-",".tmp");
        try {
            try (var zip=new ZipOutputStream(Files.newOutputStream(temp,NOFOLLOW_LINKS))) {
                int total=0;
                for (var file:files.entrySet()) {
                    byte[] bytes=file.getValue().getBytes(UTF_8);
                    require(bytes.length<=ENTRY && (total+=bytes.length)<=TOTAL,"Archive limit exceeded");
                    zip.putNextEntry(new ZipEntry(file.getKey())); zip.write(bytes); zip.closeEntry();
                }
            }
            for (int i=0;;i++) {
                Path out=dir.resolve(id+"-"+stamp+(i==0?"":"-"+i)+".zip");
                try { return Files.move(temp,out); } catch (FileAlreadyExistsException taken) { /* Keep both exports. */ }
            }
        } finally { Files.deleteIfExists(temp); }
    }

    private static byte[] bounded(InputStream stream,int limit) throws IOException {
        byte[] bytes=stream.readNBytes(limit+1);
        require(bytes.length<=limit,"Uncompressed byte limit exceeded");
        return bytes;
    }
    private static Map<String,Object> json(byte[] bytes,int[] nodeBudget) throws IOException {
        return MiniJson.parseObject(UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString(),nodeBudget);
    }
    private static int base64Value(char c) {
        if (c>='A' && c<='Z') return c-'A';
        if (c>='a' && c<='z') return c-'a'+26;
        if (c>='0' && c<='9') return c-'0'+52;
        if (c=='+') return 62;
        if (c=='/') return 63;
        return -1;
    }
    private static boolean isCanonicalBase64(String s) {
        int n=s.length();
        if (n==0 || (n&3)!=0) return false;
        int pad=0;
        if (s.charAt(n-1)=='=') pad++;
        if (pad==1 && s.charAt(n-2)=='=') pad++;
        int dataLen=n-pad;
        for (int i=0;i<dataLen;i++) if (base64Value(s.charAt(i))<0) return false;
        if (pad==1 && (base64Value(s.charAt(dataLen-1)) & 0x03)!=0) return false;
        if (pad==2 && (base64Value(s.charAt(dataLen-1)) & 0x0F)!=0) return false;
        return true;
    }
    private static void validateStreamedEntry(String rel,Map<String,Object> parsed,String expectedPackId,
                                              Map<String,Object> doc,Map<String,Object> chapters,Map<String,Object> tables) {
        switch (rel) {
            case "pack.json" -> {
                String manifestId=PackWriter.id(parsed.get("id"));
                require(expectedPackId==null || expectedPackId.equals(manifestId),"Wrong pack folder");
                require(parsed.containsKey("nameKey") && parsed.containsKey("author") && parsed.containsKey("version")
                        && parsed.get("priority") instanceof Number,"Invalid pack.json");
                doc.put("pack",parsed);
            }
            case "chapter_groups.json" -> {
                var groups=(List<?>)unwrap(parsed,"groups");
                for (Object row:groups) {
                    require(row instanceof Map<?,?> m,"Invalid group");
                    PackWriter.id(((Map<?,?>)row).get("id"));
                }
                doc.put("groups",groups);
            }
            case "emergency_items.json" -> {
                var items=(List<?>)unwrap(parsed,"items");
                for (Object row:items) {
                    require(row instanceof Map<?,?> m,"Invalid emergency item");
                    PackWriter.id(((Map<?,?>)row).get("id"));
                }
                doc.put("emergency",items);
            }
            default -> {
                int slash=rel.indexOf('/');
                require(slash>0,"Unexpected entry: "+rel);
                String key=rel.substring(slash+1,rel.length()-5);
                if (rel.startsWith("lang/")) {
                    require(ClientPrefs.validLanguage(key) && !PackWriter.isReservedWindowsName(key),"Invalid language");
                    for (var e:parsed.entrySet()) {
                        require(!e.getKey().isBlank() && e.getValue() instanceof String s && s.length()<=65536,"Invalid translation");
                    }
                    doc.put(key,parsed);
                } else {
                    PackWriter.id(key);
                    require(key.equals(parsed.get("id")),"File ID mismatch: "+key);
                    if (rel.startsWith("chapters/")) {
                        require(parsed.get("quests") instanceof List<?> qs && !qs.isEmpty(),"Invalid chapter");
                        chapters.put(key,parsed);
                    } else {
                        require(parsed.get("entries") instanceof List<?> es && !es.isEmpty(),"Invalid reward table");
                        tables.put(key,parsed);
                    }
                }
            }
        }
    }
    private static long crc(byte[] bytes) {
        var crc=new CRC32(); crc.update(bytes); return crc.getValue();
    }
    public static Map<String,Object> read(Path file) throws IOException {
        require(Files.isRegularFile(file,NOFOLLOW_LINKS) && file.toRealPath().equals(file.toAbsolutePath().normalize())
                && Files.size(file)<=TOTAL+4L*1024*1024,"Invalid ZIP file");
        try (var directory=new ZipFile(file.toFile()); var zip=new ZipInputStream(new BufferedInputStream(Files.newInputStream(file,NOFOLLOW_LINKS)))) {
            require(directory.size()>0 && directory.size()<=COUNT,"Invalid entry count");
            var names=new HashSet<String>(); String base=null,modRoot=null,id=null;
            for (var it=directory.entries();it.hasMoreElements();) {
                String name=it.nextElement().getName();
                require(name.length()<=320 && name.matches("[a-zA-Z0-9_./]+") && !name.startsWith("/") && !name.contains("..")
                        && !name.contains("//") && !name.contains("/./") && !name.startsWith("./") && names.add(name),"Unsafe or duplicate ZIP path");
                var match=ROOT.matcher(name);
                if (!match.matches()) continue;
                require(base==null,"Multiple pack roots");
                base=name.substring(0,name.length()-9); id=match.group(3);
                if (id!=null) PackWriter.id(id);
                if (match.group(2)!=null) {
                    modRoot=Objects.toString(match.group(1),"");
                    if (!modRoot.isEmpty()) require(!PackWriter.isReservedWindowsName(modRoot.substring(0,modRoot.length()-1)),"Reserved mod folder name");
                }
            }
            require(base!=null,"Missing pack.json");
            var folders=new HashSet<String>();
            for (String name:names) if (!name.endsWith("/")) {
                for (int i=name.indexOf('/');i>=0;i=name.indexOf('/',i+1)) folders.add(name.substring(0,i+1));
                if (modRoot!=null && (name.equals(modRoot+"42/mod.info") || name.equals(modRoot+MOD+"index.json"))) continue;
                require(name.startsWith(base),"Unexpected ZIP entry: "+name);
                String rel=name.substring(base.length());
                require(DATA.matcher(rel).matches(),"Unexpected ZIP entry: "+name);
                int slash=rel.indexOf('/');
                if (slash>0) {
                    String stem=rel.substring(slash+1,rel.length()-5);
                    if (rel.startsWith("lang/")) require(ClientPrefs.validLanguage(stem) && !PackWriter.isReservedWindowsName(stem),"Invalid language");
                    else PackWriter.id(stem);
                }
            }
            var doc=new LinkedHashMap<String,Object>();
            var chapters=new TreeMap<String,Object>();
            var tables=new TreeMap<String,Object>();
            int remaining=TOTAL;
            int[] nodeBudget={ARCHIVE_MAX_NODES};
            for (ZipEntry entry;(entry=zip.getNextEntry())!=null;) {
                String name=entry.getName();
                require(names.remove(name),"Local ZIP entry disagrees with directory");
                byte[] bytes=bounded(zip,Math.min(remaining,ENTRY)); remaining-=bytes.length;
                var header=directory.getEntry(name);
                require(header.getCrc()==crc(bytes) && header.getSize()==bytes.length && header.getMethod()==entry.getMethod()
                        && header.getCompressedSize()==entry.getCompressedSize(),"ZIP metadata mismatch");
                if (entry.isDirectory()) require(bytes.length==0 && folders.contains(name),"Unexpected directory");
                else if (name.startsWith(base)) {
                    String rel=name.substring(base.length());
                    validateStreamedEntry(rel,json(bytes,nodeBudget),id,doc,chapters,tables);
                }
            }
            require(names.isEmpty(),"Incomplete ZIP");
            require(doc.containsKey("pack") && doc.containsKey("groups"),"Missing required pack files");
            doc.putIfAbsent("emergency",List.of());
            doc.put("chapters",new ArrayList<>(chapters.values()));
            doc.put("tables",new ArrayList<>(tables.values()));
            PackSchema.validate(doc);
            return doc;
        }
    }
    private static Object unwrap(Map<String,Object> obj,String key) {
        require(obj!=null && obj.size()==1 && obj.get(key) instanceof List<?> list && !list.isEmpty(),"Invalid "+key);
        return obj.get(key);
    }

    private static void references(Object obj,Set<String> keys,Set<String> tables) {
        if (obj instanceof List<?> list) for (Object child:list) references(child,keys,tables);
        if (obj instanceof Map<?,?> map) map.forEach((key,value)->{
            if (value instanceof String text && key.toString().endsWith("Key")) keys.add(text);
            else if (key.equals("tableId")) tables.add(PackWriter.id(value));
            else references(value,keys,tables);
        });
    }
    @SuppressWarnings("unchecked")
    private static Map<String,Object> object(Object obj) {
        require(obj instanceof Map,"Expected object"); return (Map<String,Object>)obj;
    }
    /** A fragment is self-contained: detach references outside the copied selection. */
    public static String share(Map<String,Object> doc,String kind,String id) throws IOException {
        PackSchema.validate(doc);
        boolean chapter=kind.equals("chapter");
        require(chapter || kind.equals("quest"),"Invalid share kind");
        var parent=chapter?find(doc,"chapters",id):rows(doc,"chapters").stream()
                .filter(c->rows(c,"quests").stream().anyMatch(q->id.equals(q.get("id")))).findFirst().orElseThrow();
        var part=copy(chapter?parent:find(parent,"quests",id));
        if (!chapter) part.putIfAbsent("sequentialTasks",parent.getOrDefault("sequentialTasks",false));
        var quests=chapter?rows(part,"quests"):List.of(part);
        var local=new HashSet<String>();
        for (var q:quests) local.add(PackWriter.id(q.get("id")));
        var presets=new HashMap<>(object(object(doc.get("pack")).getOrDefault("nodePresets",Map.of())));
        presets.putAll(object(parent.getOrDefault("nodePresets",Map.of())));
        for (var q:quests) {
            if (q.remove("nodePreset") instanceof String name) object(presets.get(name)).forEach(q::putIfAbsent);
            if (q.get("dependencies") instanceof List<?> deps) {
                deps.removeIf(dep->!local.contains(dep)); trimThreshold(q,deps);
            }
        }
        if (chapter) {
            part.remove("quest_links");
            for (var l:rows(part,"canvasLabels")) if (!local.contains(l.get("clickQuestId"))) l.remove("clickQuestId");
            for (var z:rows(part,"zones")) if (!local.contains(z.get("unlockQuestId"))) { z.remove("unlockQuestId"); z.remove("hideUntilUnlocked"); }
        }
        var keys=new HashSet<String>(); var tables=new TreeSet<String>();
        references(part,keys,tables);
        var rewards=tables.stream().map(t->find(doc,"tables",t)).toList();
        references(rewards,keys,tables);
        var translations=new TreeMap<String,Map<String,String>>();
        var link=Pattern.compile("\\[\\[quest:([a-z0-9_]+)\\|([^]\\r\\n]+)]]");
        for (String code:languages(doc)) {
            var dict=new HashMap<String,String>(); translations.put(code,dict);
            lang(doc,code).forEach((key,value)->{
                if (keys.contains(key)) dict.put(key,link.matcher(value).replaceAll(m->java.util.regex.Matcher.quoteReplacement(local.contains(m.group(1))?m.group():m.group(2))));
            });
        }
        var payload=new TreeMap<String,Object>(Map.of("version",1,"kind",kind,"data",part,"tables",rewards,"lang",translations));
        payload.put("crc32",crc(MiniJsonWriter.compact(payload).getBytes(UTF_8)));
        var bytes=MiniJsonWriter.compact(payload).getBytes(UTF_8);
        if (bytes.length>SHARE_JSON_LIMIT) throw new ShareTooLargeException();
        var out=new ByteArrayOutputStream();
        try (var gzip=new GZIPOutputStream(out)) { gzip.write(bytes); }
        String code="KXQ1:"+Base64.getEncoder().encodeToString(out.toByteArray());
        // ASCII only. Leave room for the terminator and other allocations on LWJGL's default 64 KiB stack.
        if (code.length()>60*1024) throw new ShareTooLargeException();
        return code;
    }
    private static Map<String,Object> decode(String text) throws IOException {
        require(text!=null && text.length()<=SHARE_DECODE_LIMIT,"Clipboard too large");
        text=text.strip();
        int[] budget={MiniJson.MAX_NODES};
        if (!text.startsWith("KXQ1:")) {
            byte[] bytes=text.getBytes(UTF_8); require(bytes.length<=SHARE_DECODE_LIMIT,"Clipboard too large");
            return copy(json(bytes,budget));
        }
        String encoded=text.substring(5);
        require(isCanonicalBase64(encoded),"Invalid Base64");
        byte[] raw=Base64.getDecoder().decode(encoded);
        // KXQ1 uses one gzip member with the fixed header emitted by GZIPOutputStream.
        require(raw.length>=18 && raw[3]==0,"Unsupported gzip header");
        try (var gzip=new GZIPInputStream(new ByteArrayInputStream(raw)) {
            long compressedBytes() { return inf.getBytesRead(); }
        }) {
            var bytes=bounded(gzip,SHARE_JSON_LIMIT);
            require(gzip.compressedBytes()+18==raw.length,"Trailing gzip data");
            var tail=ByteBuffer.wrap(raw,raw.length-8,8).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            require(tail.getInt()==(int)crc(bytes) && tail.getInt()==bytes.length,"Invalid gzip trailer");
            var parsed=json(bytes,budget);
            Object check=parsed.get("crc32");
            require(check instanceof Number && parsed.containsKey("version"),"Invalid share checksum");
            var withoutCrc=new LinkedHashMap<>(parsed);
            withoutCrc.remove("crc32");
            require(((Number)check).doubleValue()==crc(MiniJsonWriter.compact(withoutCrc).getBytes(UTF_8)),"Invalid share checksum");
            return copy(withoutCrc);
        }
    }
    private static void translate(Object obj,Map<String,String> names) {
        if (obj instanceof List<?> list) for (Object child:list) translate(child,names);
        if (obj instanceof Map) object(obj).replaceAll((key,value)->{
            if (key.endsWith("Key") && names.containsKey(value)) return names.get(value);
            translate(value,names); return value;
        });
    }
    public static Map<String,Object> paste(Map<String,Object> original,String chapterId,String text) throws IOException {
        return paste(original,chapterId,text,null);
    }
    public static Map<String,Object> paste(Map<String,Object> original,String chapterId,String text,QuestModel.Book preview) throws IOException {
        var payload=decode(text); var doc=copy(original);
        var target=find(doc,"chapters",chapterId);
        boolean wrapped=payload.containsKey("version");
        if (wrapped) require(payload.keySet().equals(Set.of("version","kind","data","tables","lang")) && payload.get("version") instanceof Number n
                && n.doubleValue()==1 && payload.get("tables") instanceof List,"Unsupported share format");
        var part=wrapped?object(payload.get("data")):payload;
        boolean chapter=part.containsKey("quests");
        if (wrapped) require((chapter?"chapter":"quest").equals(payload.get("kind")),"Wrong share kind");
        var tables=wrapped?rows(payload,"tables"):List.<Map<String,Object>>of();
        var dicts=wrapped?object(payload.get("lang")):Map.<String,Object>of();
        var quests=chapter?rows(part,"quests"):List.of(part);
        var questIds=rename(doc,quests); var tableIds=rename(doc,tables);
        var chapterIds=chapter?rename(doc,List.of(part)):Map.<String,String>of();
        if (chapter) {
            PackWriter.id(part.get("groupId")); part.put("groupId",target.get("groupId"));
            rows(doc,"chapters").add(part);
        } else {
            if (part.containsKey("chapterId")) PackWriter.id(part.get("chapterId"));
            part.put("chapterId",chapterId); rows(target,"quests").add(part);
        }
        remap(part,chapterIds,questIds,tableIds);
        rows(doc,"tables").addAll(tables);
        var keys=new HashSet<String>(); var refs=new HashSet<String>();
        references(part,keys,refs); references(tables,keys,refs);
        var names=new HashMap<String,String>();
        for (var entry:dicts.entrySet()) {
            String code=entry.getKey(); require(ClientPrefs.validLanguage(code) && !PackWriter.isReservedWindowsName(code),"Invalid language");
            if (!doc.containsKey(code)) addLanguage(doc,code);
            object(entry.getValue()).forEach((key,value)->{
                require(keys.contains(key) && !key.isBlank() && value instanceof String,"Invalid share translation");
                String name=names.computeIfAbsent(key,k->fresh(doc,"text"));
                lang(doc,code).put(name,links((String)value,questIds));
            });
        }
        translate(part,names); translate(tables,names);
        PackSchema.validate(doc);
        if (!chapter) placeQuest(doc,target,part,questIds.keySet(),preview);
        return doc;
    }

    private static float scale(Map<String,Object> doc,Map<String,Object> chapter,Map<String,Object> quest) {
        if (quest.get("size") instanceof Number n) return n.floatValue();
        if (quest.get("nodePreset") instanceof String name) {
            var presets=object(chapter.getOrDefault("nodePresets",Map.of()));
            var defaults=object(object(doc.get("pack")).getOrDefault("nodePresets",Map.of()));
            if (object(presets.getOrDefault(name,defaults.get(name))).get("size") instanceof Number n) return n.floatValue();
        }
        float size=((Number)chapter.getOrDefault("defaultSize",1)).floatValue();
        return size*("key".equals(quest.get("tier"))?1.24f:"milestone".equals(quest.get("tier"))?1.14f:1);
    }
    private record Obstacle(float x,float y,float gap) {
        boolean overlaps(float px,float py) { return Math.abs(px-x)<gap && Math.abs(py-y)<gap; }
    }
    static void placeQuest(Map<String,Object> doc,Map<String,Object> target,Map<String,Object> part,Set<String> sources,QuestModel.Book preview) {
        var nodes=preview==null?List.<QuestModel.Node>of():preview.chapters().stream()
                .filter(c->c.id().equals(target.get("id"))).findFirst().orElseThrow().nodes();
        if (!part.containsKey("x")) {
            // A copy in the same chapter starts from its rendered position. Other imports keep automatic placement.
            var origin=nodes.stream().filter(n->!n.link() && sources.contains(n.quest().id())).findFirst().orElse(null);
            if (origin==null) return;
            part.put("x",origin.x()); part.put("y",origin.y());
        }
        float x=((Number)part.get("x")).floatValue(),y=((Number)part.get("y")).floatValue();
        float size;
        if (part.containsKey("questId")) {
            var linked=preview==null?null:preview.quests().get(part.get("questId"));
            size=linked==null?3*1.24f:linked.scale();
        } else size=scale(doc,target,part);
        var obstacles=new ArrayList<Obstacle>();
        if (preview!=null) {
            float diameter=preview.theme().baseNodeSizePx();
            float max=Math.max(1,size);
            for (var n:nodes) max=Math.max(max,n.quest().scale());
            var automatic=new HashSet<String>();
            for (var q:rows(target,"quests")) if (!q.containsKey("x")) automatic.add((String)q.get("id"));
            for (var n:nodes) {
                // Reserve the layout step so a new fixed node cannot displace an automatic one.
                float gap=automatic.contains(n.quest().id())?DagLayout.spacing(max,diameter):
                        (size+n.quest().scale())*diameter/(2*GraphCamera.WORLD_UNIT_PX);
                obstacles.add(new Obstacle(n.x(),n.y(),gap));
            }
        } else {
            // Detached imports use the largest supported diameter. Pass the editor preview for actual automatic positions.
            for (String field:List.of("quests","quest_links")) {
                if (!target.containsKey(field)) continue;
                for (var q:rows(target,field)) if (q!=part) {
                    float other=field.equals("quests")?scale(doc,target,q):3*1.24f;
                    float gap=q.containsKey("x")?(size+other)*96/(2*GraphCamera.WORLD_UNIT_PX):DagLayout.spacing(Math.max(size,other),96);
                    obstacles.add(new Obstacle(((Number)q.getOrDefault("x",0)).floatValue(),((Number)q.getOrDefault("y",0)).floatValue(),gap));
                }
            }
        }
        if (obstacles.stream().noneMatch(n->n.overlaps(x,y))) return;
        float px=(float)(Math.ceil(x*2d)/2),py=(float)(Math.rint(y*2d)/2);
        // Sweep right along the snapped row, skipping every occupied interval once.
        obstacles.sort(Comparator.comparingDouble(n->n.x-(double)n.gap));
        for (var n:obstacles) if (n.overlaps(px,py)) {
            px=(float)(Math.ceil((n.x+(double)n.gap)*2)/2);
            require(!n.overlaps(px,py),"Cannot place quest at this coordinate");
        }
        part.put("x",px); part.put("y",py);
    }
}
