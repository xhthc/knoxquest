package io.github.xhthc.knoxquest.editor;

import io.github.xhthc.knoxquest.core.MiniJson;
import io.github.xhthc.knoxquest.core.ClientPrefs;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import static java.nio.file.StandardCopyOption.*;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Local files are written only on explicit author actions. Never interpret a document key as a path. */
public final class PackWriter {
    private static final java.util.regex.Pattern RESERVED_WIN=java.util.regex.Pattern.compile("(?i)(?:con|prn|aux|nul|com[1-9]|lpt[1-9])");
    private PackWriter() {}
    public static boolean isReservedWindowsName(String name) {
        return name!=null && RESERVED_WIN.matcher(name).matches();
    }
    public static String id(Object value) {
        if (!(value instanceof String s) || !s.matches("[a-z0-9_]{1,64}") || isReservedWindowsName(s))
            throw new IllegalArgumentException("Invalid ID: "+value);
        return s;
    }
    private static void rejectWorkshop(Path path) throws IOException {
        String s="/"+path.toString().replace('\\','/').toLowerCase(Locale.ROOT)+"/";
        if (s.contains("/steamapps/workshop/content/108600/")) throw new IOException("Workshop content is read-only");
    }
    static Path checked(Path root,Path path) throws IOException {
        Path target=path.toAbsolutePath().normalize();
        rejectWorkshop(target);
        if (!target.startsWith(root) || target.equals(root)) throw new IOException("Outside pack root");
        for (Path p=target;!p.equals(root);p=p.getParent()) {
            if (Files.isSymbolicLink(p) || Files.exists(p,NOFOLLOW_LINKS) && !p.toRealPath().equals(p))
                throw new IOException("Redirected pack path: "+p.getFileName());
        }
        return target;
    }
    public static Path users(Path cache) throws IOException {
        Path base=cache.toRealPath();
        if (Files.exists(base.resolve("mod_storage/knoxquest/KnoxQuest/packs"),NOFOLLOW_LINKS))
            throw new IOException("Conflicting KnoxQuest/packs under mod_storage/knoxquest");
        return checked(base,base.resolve("Lua/KnoxQuest/packs"));
    }
    public static Path authoringRoot(Path cache,boolean multiplayer) throws IOException {
        if (!multiplayer) return users(cache);
        Path base=cache.toRealPath();
        return checked(base,base.resolve("KnoxQuest/drafts"));
    }
    public static List<?> index(Path cache) throws IOException { return readIndex(users(cache)); }
    private static List<?> readIndex(Path root) throws IOException {
        Path file=checked(root,root.resolve("index.json"));
        if (Files.notExists(file,NOFOLLOW_LINKS)) return List.of();
        var index=MiniJson.parseObject(Files.readString(file));
        if (index.size()!=1 || !(index.get("packs") instanceof List<?> ids)) throw new IOException("Invalid user index.json");
        return ids;
    }
    public static void checkUserTree(Path root,Path dir) throws IOException {
        checked(root,dir);
        for (String file:List.of("pack.json","chapter_groups.json","emergency_items.json")) checked(root,dir.resolve(file));
        boolean dictionary=false;
        for (String part:List.of("chapters","reward_tables","lang")) {
            Path folder=checked(root,dir.resolve(part));
            if (Files.isDirectory(folder)) try (var files=Files.newDirectoryStream(folder,"*.json")) {
                for (Path file:files) {
                    checked(root,file);
                    if (part.equals("lang")) dictionary=true;
                }
            }
        }
        if (!dictionary) throw new IOException("Missing language files: "+dir.getFileName());
    }
    private static boolean editable(Path dir) throws IOException {
        Path manifest=checked(dir,dir.resolve("pack.json"));
        return Files.isRegularFile(manifest,NOFOLLOW_LINKS) && Files.isWritable(dir) && Files.isWritable(manifest);
    }
    public static boolean writable(Path cache,Path dir) {
        try {
            Path base=cache.toRealPath(), real=checked(base,dir).toRealPath();
            boolean local=real.startsWith(base.resolve("mods")) && base.relativize(real).getNameCount()>=3;
            return (local || real.getParent().equals(users(cache))) && editable(real);
        } catch (IOException | SecurityException ex) { return false; }
    }
    /** Publish the fully staged directory first and its index last. Keep replaced trees intact. */
    public static synchronized Revision install(Path cache,String name,Map<String,Object> data,boolean overwrite,boolean multiplayer) throws IOException {
        Path root=authoringRoot(cache,multiplayer),dest=checked(root,root.resolve(id(name)));
        Files.createDirectories(root);
        var revision=new Revision(root);
        revision.lock=java.nio.channels.FileChannel.open(checked(root,root.resolve(".index.lock")),StandardOpenOption.CREATE,StandardOpenOption.WRITE,NOFOLLOW_LINKS);
        try {
            if (revision.lock.tryLock()==null) throw new IOException("User pack index is busy");
            var ids=new TreeSet<String>();
            for (Object value:readIndex(root)) if (!ids.add(id(value))) throw new IOException("Duplicate user pack ID");
            boolean exists=Files.exists(dest,NOFOLLOW_LINKS);
            if (!overwrite && (exists || ids.contains(name))) throw new FileAlreadyExistsException(name);
            if (exists && !editable(dest)) throw new IOException("Read-only pack: "+name);
            ids.add(name);
            Path file=checked(root,root.resolve("index.json")), stage=Files.createTempDirectory(root,".kq-");
            Path primaryBackup=root.resolve(name+".bak");
            Path backup=Files.exists(primaryBackup,NOFOLLOW_LINKS)?root.resolve(name+"-"+UUID.randomUUID()+".bak"):primaryBackup;
            revision.prunePrefix=name;
            revision.primaryBackup=primaryBackup;
            boolean moved=false;
            try {
                save(stage,name,data);
                Path temp=stage.resolve("index.tmp");
                Files.writeString(temp,MiniJsonWriter.write(Map.of("packs",List.copyOf(ids))),StandardOpenOption.CREATE_NEW);
                if (Files.exists(file,NOFOLLOW_LINKS)) {
                    Path old=Files.copy(file,stage.resolve("index.bak"),NOFOLLOW_LINKS);
                    revision.backups.put(file,Files.move(old,checked(root,root.resolve("index.json.bak")),ATOMIC_MOVE,REPLACE_EXISTING));
                }
                if (exists) {
                    revision.backups.put(dest,Files.move(checked(root,dest),backup,ATOMIC_MOVE));
                    revision.backupDir=backup;
                }
                try {
                    Files.move(stage.resolve(name),dest,ATOMIC_MOVE); moved=true;
                    Files.move(temp,checked(root,file),ATOMIC_MOVE,REPLACE_EXISTING);
                    revision.replaced.add(dest); revision.replaced.add(file);
                } catch (IOException ex) {
                    if (moved) {
                        try { Files.move(dest,stage.resolve(name),ATOMIC_MOVE); }
                        catch (IOException restoreFail) { ex.addSuppressed(restoreFail); }
                    }
                    if (exists && !Files.exists(dest,NOFOLLOW_LINKS) && Files.exists(backup,NOFOLLOW_LINKS)) {
                        try {
                            Files.move(backup,dest,ATOMIC_MOVE);
                            revision.backups.remove(dest);
                            revision.backupDir=null;
                        } catch (IOException restoreFail) { ex.addSuppressed(restoreFail); }
                    }
                    throw ex;
                }
            } finally {
                deleteTreeQuietly(stage);
            }
            return revision;
        } catch (IOException | RuntimeException failure) {
            try { revision.rollback(); } catch (IOException rollback) { failure.addSuppressed(rollback); }
            throw failure;
        }
    }
    public static void export(Path cache,String packId,Map<String,Object> data) throws IOException {
        Path root=cache.toRealPath();
        Path target=checked(root,root.resolve("KnoxQuest/exports"));
        Files.createDirectories(target);
        Path index=checked(root,target.resolve(".kq-"+id(packId)+"-languages.json"));
        Set<String> previous=Files.exists(index,NOFOLLOW_LINKS)?MiniJson.parseObject(Files.readString(index)).keySet():Set.of();
        write(checked(root,target),packId,data,previous,index);
    }
    private static void deleteTreeQuietly(Path dir) {
        if (dir==null || Files.notExists(dir,NOFOLLOW_LINKS)) return;
        try {
            if (Files.isSymbolicLink(dir)) { Files.deleteIfExists(dir); return; }
            try (var paths=Files.walk(dir)) {
                for (var p:paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
            }
        } catch (IOException ex) { System.err.println("[KnoxQuest] Cleanup skipped for "+dir.getFileName()+": "+ex); }
    }
    /** Retain the completed move list until the SP server accepts the new files. */
    public static final class Revision {
        private final Path root;
        private java.nio.channels.FileChannel lock;
        private final Map<Path,Path> backups=new HashMap<>();
        private final List<Path> replaced=new ArrayList<>();
        private String prunePrefix;
        private Path primaryBackup, backupDir;
        private Revision(Path root) { this.root=root; }
        public void commit() {
            if (backupDir!=null) {
                try {
                    if (!backupDir.equals(primaryBackup)) {
                        if (Files.exists(primaryBackup,NOFOLLOW_LINKS))
                            Files.move(primaryBackup,root.resolve(prunePrefix+"-"+UUID.randomUUID()+".bak"),ATOMIC_MOVE);
                        Files.move(backupDir,primaryBackup,ATOMIC_MOVE);
                    }
                    String staleHead=prunePrefix+"-";
                    try (var entries=Files.list(root)) {
                        for (Path entry:entries.toList()) {
                            String fname=entry.getFileName().toString();
                            if (fname.startsWith(staleHead) && fname.substring(staleHead.length()).matches("[0-9a-f-]{36}\\.bak")) {
                                deleteTreeQuietly(entry);
                            }
                        }
                    }
                } catch (IOException ex) { System.err.println("[KnoxQuest] Backup prune skipped: "+ex); }
                prunePrefix=null; primaryBackup=null; backupDir=null;
            }
            if (lock!=null) try { lock.close(); } catch (IOException ex) { System.err.println("[KnoxQuest] Index lock: "+ex); }
            lock=null;
        }
        public void rollback() throws IOException {
            IOException error=null;
            // A retry must not move away a directory whose backup has already been consumed.
            for (int i=replaced.size()-1;i>=0;i--) try {
                Path dest=replaced.get(i);
                if (Files.isDirectory(checked(root,dest),NOFOLLOW_LINKS)) {
                    Files.move(dest,root.resolve(".rejected-"+UUID.randomUUID()+".bak"),ATOMIC_MOVE);
                }
                if (backups.containsKey(dest)) Files.move(checked(root,backups.get(dest)),checked(root,dest),ATOMIC_MOVE,REPLACE_EXISTING);
                else Files.deleteIfExists(checked(root,dest));
                replaced.remove(i);
            } catch (IOException failure) {
                if (error==null) error=failure; else error.addSuppressed(failure);
            }
            if (error!=null) throw error;
            backupDir=null;
            commit();
        }
    }
    public static Revision save(Path packs,String packId,Map<String,Object> data) throws IOException {
        return save(packs,packId,data,Set.of());
    }
    public static Revision save(Path packs,String packId,Map<String,Object> data,Set<String> previous) throws IOException {
        return write(packs,packId,data,previous,null);
    }
    public static Map<String,Object> files(Map<String,Object> data) {
        var files=new LinkedHashMap<String,Object>();
        files.put("pack.json",data.get("pack"));
        files.put("chapter_groups.json",Map.of("groups",data.get("groups")));
        var emergency=(List<?>)data.get("emergency");
        files.put("emergency_items.json",emergency.isEmpty()?null:Map.of("items",emergency));
        var languages=EditSession.languages(data);
        for (String locale:languages) {
            if (isReservedWindowsName(locale)) throw new IllegalArgumentException("Invalid language: "+locale);
            files.put("lang/"+locale+".json",data.get(locale));
        }
        for (String part:List.of("chapters","tables")) for (Object obj:(List<?>)data.get(part)) {
            String name=(part.equals("tables")?"reward_tables/":"chapters/")+id(((Map<?,?>)obj).get("id"))+".json";
            if (files.put(name,obj)!=null) throw new IllegalArgumentException("Duplicate file: "+name);
        }
        return files;
    }
    private static Revision write(Path packs,String packId,Map<String,Object> data,Set<String> previous,Path index) throws IOException {
        if (!id(packId).equals(((Map<?,?>)data.get("pack")).get("id"))) throw new IllegalArgumentException("Wrong pack");
        var files=files(data);
        // Only remove languages owned by the previous save or export.
        for (String code:previous) if (ClientPrefs.validLanguage(code) && !isReservedWindowsName(code) && !data.containsKey(code)) files.put("lang/"+code+".json",null);
        Path root=packs.toAbsolutePath().normalize();
        if (!root.equals(root.toRealPath()) || Files.isSymbolicLink(root)) throw new IOException("Redirected packs root");
        Path dir=checked(root,root.resolve(packId));
        var targets=new LinkedHashMap<Path,Object>();
        for (var entry:files.entrySet()) targets.put(checked(root,dir.resolve(entry.getKey())),entry.getValue());
        for (String part:List.of("chapters","reward_tables")) {
            Path folder=checked(root,dir.resolve(part));
            if (Files.isDirectory(folder)) try (var found=Files.newDirectoryStream(folder,"*.json")) {
                for (Path p:found) targets.putIfAbsent(checked(root,p),null);
            }
        }
        if (index!=null) {
            var exported=new TreeMap<String,Boolean>();
            for (String code:EditSession.languages(data)) exported.put(code,true);
            targets.put(checked(root,index),exported);
        }
        var staged=new LinkedHashMap<Path,Path>();
        var revision=new Revision(root);
        try {
            for (var entry:targets.entrySet()) {
                Path dest=checked(root,entry.getKey());
                if (Files.exists(dest) && (!Files.isRegularFile(dest,NOFOLLOW_LINKS) || !Files.isWritable(dest))) throw new IOException("Not writable: "+dest.getFileName());
                if (entry.getValue()==null) { if (Files.exists(dest)) staged.put(dest,null); continue; }
                Files.createDirectories(dest.getParent());
                checked(root,dest);
                Path temp=Files.createTempFile(dest.getParent(),".kq-",".tmp");
                staged.put(dest,temp);
                String json=MiniJsonWriter.write(entry.getValue());
                Files.writeString(temp,json,NOFOLLOW_LINKS);
                if (!json.equals(MiniJsonWriter.write(MiniJson.parseObject(Files.readString(temp))))) throw new IOException("JSON round trip failed");
            }
            for (Path dest:staged.keySet()) if (Files.exists(checked(root,dest))) {
                Path backup=checked(root,dest.resolveSibling(dest.getFileName()+".bak"));
                Path temp=Files.createTempFile(dest.getParent(),".kq-backup-",".tmp");
                try {
                    Files.copy(dest,temp,REPLACE_EXISTING,NOFOLLOW_LINKS);
                    Files.move(checked(root,temp),backup,ATOMIC_MOVE,REPLACE_EXISTING);
                } finally { Files.deleteIfExists(checked(root,temp)); }
                revision.backups.put(dest,backup);
            }
            for (var entry:staged.entrySet()) {
                Path dest=checked(root,entry.getKey());
                if (entry.getValue()==null) Files.delete(dest);
                else Files.move(checked(root,entry.getValue()),dest,ATOMIC_MOVE,REPLACE_EXISTING);
                revision.replaced.add(dest);
            }
            return revision;
        } catch (IOException | RuntimeException failure) {
            try { revision.rollback(); } catch (IOException rollback) { failure.addSuppressed(rollback); }
            throw failure;
        } finally {
            for (Path temp:staged.values()) if (temp!=null) Files.deleteIfExists(checked(root,temp));
        }
    }
}
