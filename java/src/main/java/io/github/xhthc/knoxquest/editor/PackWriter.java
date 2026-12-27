package io.github.xhthc.knoxquest.editor;

import io.github.xhthc.knoxquest.core.MiniJson;
import io.github.xhthc.knoxquest.core.ClientPrefs;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import static java.nio.file.StandardCopyOption.*;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Only explicit SP Save and local export reach this class. Never interpret a document key as a path. */
public final class PackWriter {
    private PackWriter() {}
    public static String id(Object value) {
        if (!(value instanceof String s) || !s.matches("[a-z0-9_]{1,64}")) throw new IllegalArgumentException("Invalid ID: "+value);
        return s;
    }
    private static Path checked(Path root,Path path) throws IOException {
        Path target=path.toAbsolutePath().normalize();
        if (!target.startsWith(root) || target.equals(root)) throw new IOException("Outside pack root");
        for (Path p=target;!p.equals(root);p=p.getParent()) {
            if (Files.isSymbolicLink(p) || Files.exists(p,NOFOLLOW_LINKS) && !p.toRealPath().equals(p))
                throw new IOException("Redirected pack path: "+p.getFileName());
        }
        return target;
    }
    public static void export(Path cache,String packId,Map<String,Object> data) throws IOException {
        Path root=cache.toRealPath();
        Path target=checked(root,root.resolve("KnoxQuest/exports"));
        Files.createDirectories(target);
        Path index=checked(root,target.resolve(".kq-"+id(packId)+"-languages.json"));
        Set<String> previous=Files.exists(index,NOFOLLOW_LINKS)?MiniJson.parseObject(Files.readString(index)).keySet():Set.of();
        write(checked(root,target),packId,data,previous,index);
    }
    /** Retain the completed move list until the SP server accepts the new files. */
    public static final class Revision {
        private final Path root;
        private final Map<Path,Path> backups=new HashMap<>();
        private final List<Path> replaced=new ArrayList<>();
        private Revision(Path root) { this.root=root; }
        public void rollback() throws IOException {
            IOException error=null;
            for (Path dest:replaced.reversed()) try {
                if (backups.containsKey(dest)) Files.move(checked(root,backups.get(dest)),checked(root,dest),ATOMIC_MOVE,REPLACE_EXISTING);
                else Files.delete(checked(root,dest));
            } catch (IOException failure) {
                if (error==null) error=failure; else error.addSuppressed(failure);
            }
            if (error!=null) throw error;
            replaced.clear();
        }
    }
    public static Revision save(Path packs,String packId,Map<String,Object> data) throws IOException {
        return save(packs,packId,data,Set.of());
    }
    public static Revision save(Path packs,String packId,Map<String,Object> data,Set<String> previous) throws IOException {
        return write(packs,packId,data,previous,null);
    }
    private static Revision write(Path packs,String packId,Map<String,Object> data,Set<String> previous,Path index) throws IOException {
        if (!id(packId).equals(((Map<?,?>)data.get("pack")).get("id"))) throw new IllegalArgumentException("Wrong pack");
        var files=new LinkedHashMap<String,Object>();
        files.put("pack.json",data.get("pack"));
        files.put("chapter_groups.json",Map.of("groups",data.get("groups")));
        var emergency=(List<?>)data.get("emergency");
        files.put("emergency_items.json",emergency.isEmpty()?null:Map.of("items",emergency));
        var languages=EditSession.languages(data);
        for (String locale:languages) files.put("lang/"+locale+".json",data.get(locale));
        // Only remove languages owned by the previous save or export.
        for (String code:previous) if (ClientPrefs.validLanguage(code) && !data.containsKey(code)) files.put("lang/"+code+".json",null);
        for (String part:List.of("chapters","tables")) for (Object obj:(List<?>)data.get(part)) {
            String name=(part.equals("tables")?"reward_tables/":"chapters/")+id(((Map<?,?>)obj).get("id"))+".json";
            if (files.put(name,obj)!=null) throw new IllegalArgumentException("Duplicate file: "+name);
        }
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
            for (String code:languages) exported.put(code,true);
            targets.put(checked(root,index),exported);
        }
        var staged=new LinkedHashMap<Path,Path>();
        var revision=new Revision(root);
        try {
            for (var entry:targets.entrySet()) {
                Path dest=checked(root,entry.getKey());
                if (Files.exists(dest) && !Files.isRegularFile(dest,NOFOLLOW_LINKS)) throw new IOException("Not a file: "+dest.getFileName());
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
