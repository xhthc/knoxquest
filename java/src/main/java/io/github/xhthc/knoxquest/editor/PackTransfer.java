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
    private static Map<String,Object> json(byte[] bytes) throws IOException {
        return MiniJson.parseObject(UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString());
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
                if (match.group(2)!=null) modRoot=Objects.toString(match.group(1),"");
            }
            require(base!=null,"Missing pack.json");
            var folders=new HashSet<String>();
            for (String name:names) if (!name.endsWith("/")) {
                for (int i=name.indexOf('/');i>=0;i=name.indexOf('/',i+1)) folders.add(name.substring(0,i+1));
                if (modRoot!=null && (name.equals(modRoot+"42/mod.info") || name.equals(modRoot+MOD+"index.json"))) continue;
                require(name.startsWith(base) && DATA.matcher(name.substring(base.length())).matches(),"Unexpected ZIP entry: "+name);
            }
            var files=new TreeMap<String,Map<String,Object>>(); int remaining=TOTAL;
            for (ZipEntry entry;(entry=zip.getNextEntry())!=null;) {
                String name=entry.getName();
                require(names.remove(name),"Local ZIP entry disagrees with directory");
                byte[] bytes=bounded(zip,Math.min(remaining,ENTRY)); remaining-=bytes.length;
                var header=directory.getEntry(name);
                require(header.getCrc()==crc(bytes) && header.getSize()==bytes.length && header.getMethod()==entry.getMethod()
                        && header.getCompressedSize()==entry.getCompressedSize(),"ZIP metadata mismatch");
                if (entry.isDirectory()) require(bytes.length==0 && folders.contains(name),"Unexpected directory");
                else if (name.startsWith(base)) files.put(name.substring(base.length()),json(bytes));
            }
            require(names.isEmpty(),"Incomplete ZIP");
            var doc=new LinkedHashMap<String,Object>();
            var manifest=files.get("pack.json");
            require(id==null || id.equals(manifest.get("id")),"Wrong pack folder");
            doc.put("pack",manifest);
            doc.put("groups",unwrap(files.get("chapter_groups.json"),"groups"));
            doc.put("emergency",files.containsKey("emergency_items.json")?unwrap(files.get("emergency_items.json"),"items"):List.of());
            var chapters=new ArrayList<>(); var tables=new ArrayList<>();
            doc.put("chapters",chapters); doc.put("tables",tables);
            files.forEach((name,value)->{
                int slash=name.indexOf('/'); if (slash<0) return;
                String key=name.substring(slash+1,name.length()-5);
                if (name.startsWith("lang/")) {
                    require(ClientPrefs.validLanguage(key),"Invalid language"); doc.put(key,value);
                } else {
                    require(key.equals(value.get("id")),"File ID mismatch: "+key);
                    (name.startsWith("chapters/")?chapters:tables).add(value);
                }
            });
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
        require(bytes.length<=ENTRY,"Share limit exceeded");
        var out=new ByteArrayOutputStream();
        try (var gzip=new GZIPOutputStream(out)) { gzip.write(bytes); }
        return "KXQ1:"+Base64.getEncoder().encodeToString(out.toByteArray());
    }
    private static Map<String,Object> decode(String text) throws IOException {
        require(text.length()<=3*1024*1024,"Clipboard too large");
        text=text.strip();
        if (!text.startsWith("KXQ1:")) {
            byte[] bytes=text.getBytes(UTF_8); require(bytes.length<=ENTRY,"Clipboard too large");
            return copy(json(bytes));
        }
        String encoded=text.substring(5);
        byte[] raw=Base64.getDecoder().decode(encoded);
        require(Base64.getEncoder().encodeToString(raw).equals(encoded),"Invalid Base64");
        // KXQ1 uses one gzip member with the fixed header emitted by GZIPOutputStream.
        require(raw.length>=18 && raw[3]==0,"Unsupported gzip header");
        try (var gzip=new GZIPInputStream(new ByteArrayInputStream(raw)) {
            long compressedBytes() { return inf.getBytesRead(); }
        }) {
            var bytes=bounded(gzip,ENTRY);
            require(gzip.compressedBytes()+18==raw.length,"Trailing gzip data");
            var tail=ByteBuffer.wrap(raw,raw.length-8,8).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            require(tail.getInt()==(int)crc(bytes) && tail.getInt()==bytes.length,"Invalid gzip trailer");
            var payload=copy(json(bytes));
            Object check=payload.remove("crc32");
            require(check instanceof Number n && n.doubleValue()==crc(MiniJsonWriter.compact(payload).getBytes(UTF_8)),"Invalid share checksum");
            require(payload.containsKey("version"),"Missing share version");
            return payload;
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
            String code=entry.getKey(); require(ClientPrefs.validLanguage(code),"Invalid language");
            if (!doc.containsKey(code)) addLanguage(doc,code);
            object(entry.getValue()).forEach((key,value)->{
                require(keys.contains(key) && !key.isBlank() && value instanceof String,"Invalid share translation");
                String name=names.computeIfAbsent(key,k->fresh(doc,"text"));
                lang(doc,code).put(name,links((String)value,questIds));
            });
        }
        translate(part,names); translate(tables,names);
        PackSchema.validate(doc);
        return doc;
    }
}
