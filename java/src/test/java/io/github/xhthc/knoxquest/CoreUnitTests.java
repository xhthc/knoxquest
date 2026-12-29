package io.github.xhthc.knoxquest;

import io.github.xhthc.knoxquest.core.*;
import io.github.xhthc.knoxquest.editor.*;
import io.github.xhthc.knoxquest.runtime.RecipeIndex;
import io.github.xhthc.knoxquest.ui.fx.IconGlyphs;
import io.github.xhthc.knoxquest.runtime.RecipeIndex.*;
import static io.github.xhthc.knoxquest.editor.EditSession.*;
import io.github.xhthc.knoxquest.core.QuestModel.*;
import static io.github.xhthc.knoxquest.core.QuestModel.QuestState.*;
import java.nio.file.*;
import java.util.zip.*;
import java.io.*;
import java.util.*;

/** CI runs this suite without any game classes or native libraries. */
public final class CoreUnitTests {
    private static final Path MOD = Path.of(System.getProperty("knoxquest.mod.dir", "mod/42"));
    private static Path ROOT;
    private static int passed;

    public static void main(String[] args) throws Exception {
        var sandbox=Files.createTempDirectory("knoxquest-test").toRealPath();
        ROOT=Files.createDirectories(sandbox.resolve("mods/Test/42"));
        try {
            for (String file:List.of("media/data/theme.json","media/lua/shared/Translate/EN/IG_UI.json","media/lua/shared/Translate/RU/IG_UI.json")) {
                Files.createDirectories(ROOT.resolve(file).getParent()); Files.copy(MOD.resolve(file),ROOT.resolve(file));
            }
            Path tests=Path.of(System.getProperty("knoxquest.tests","tests"));
            try (var files=Files.walk(tests.resolve("packs"))) {
                for (var p:files.toList()) Files.copy(p,ROOT.resolve("media/data").resolve(tests.relativize(p)));
            }
            alignment();
            welcome();
            orderedDeltas();
            polish();
            run();
            editor();
            inspect();
            vanilla();
            userPacks();
            transfer();
            boundaries();
            System.out.println("[PASS] CoreUnitTests: " + passed + " assertion groups passed.");
        } finally {
            try (var paths=Files.walk(sandbox)) {
                for (var p:paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
            }
        }
    }

    private static void welcome() throws IOException {
        var file=ROOT.resolve("welcome/KnoxQuest/prefs.json");
        var prefs=ClientPrefs.load(file);
        eq(false,prefs.welcomeSeen);
        prefs.openWelcome(false);
        eq(true,prefs.welcomeOpen); eq(true,prefs.dismissWelcome()); eq(false,prefs.dismissWelcome());
        prefs.save(file); prefs=ClientPrefs.load(file);
        eq(true,prefs.welcomeSeen); prefs.openWelcome(false); eq(false,prefs.welcomeOpen); passed++;
        for (String lang:List.of("EN","RU")) {
            var strings=MiniJson.parseObject(Files.readString(ROOT.resolve("media/lua/shared/Translate/"+lang+"/IG_UI.json")));
            prefs.openWelcome(true); eq(true,prefs.welcomeOpen); eq(true,prefs.welcomeSeen);
            for (String key:ClientPrefs.TOGGLE_KEYS) {
                prefs.toggleKey=key;
                String text=prefs.withToggleKey((String)strings.get("IGUI_KnoxQuest_WelcomeNavigationText"));
                eq(true,text.startsWith(key+" ")); eq(false,text.contains("{key}"));
            }
            eq(true,prefs.dismissWelcome()); eq(false,prefs.dismissWelcome()); passed++;
        }
    }

    private static void alignment() {
        var sink=new MotionFxTests.RecordingDraw();
        for (float scale:ClientPrefs.SCALES) for (int base:List.of(16,20,24,32)) {
            for (var glyph:IconGlyphs.Glyph.values()) {
                sink.reset();
                float size=base;
                IconGlyphs.draw(sink,glyph,80,60,size,-1,1/scale);
                if (Math.abs(sink.maxX+sink.minX-160)>.05f || Math.abs(sink.maxY+sink.minY-120)>.05f
                        || sink.maxX-sink.minX>size || sink.maxY-sink.minY>size)
                    throw new AssertionError("Off-center glyph: "+glyph+" at "+size+" x "+scale);
            }
        }
        passed++;
        for (String shape:QuestModel.SHAPES) for (float size:List.of(.75f,1f,1.5f,2f)) {
            float radius=34*size, side=NodeShape.iconSize(shape,radius,.68f,2);
            float dx=NodeShape.cornerX(shape,radius,false);
            eq(true,dx-7>radius && dx+7<=radius+20 && side>0 && side<=1.36f*radius);
            if (shape.equals("none")) continue;
            for (int i=0;i<360;i++) {
                float x=(float)Math.cos(Math.toRadians(i)),y=(float)Math.sin(Math.toRadians(i));
                float edge=radius*NodeShape.rim(shape,x,y,radius);
                if (side/2/Math.max(Math.abs(x),Math.abs(y))+1>edge)
                    throw new AssertionError("Sprite crosses "+shape+" rim at "+i);
                float outer=(radius+5)*NodeShape.rim(shape,x,y,radius+5);
                if (Math.abs(x)*outer+.7f>=dx-7 && Math.abs(y)*outer+.7f>=radius-7)
                    throw new AssertionError("Corner mark clips selected "+shape+" at "+i);
            }
        }
        for (String shape:QuestModel.SHAPES) for (float radius:new float[]{12,16,20,25.5f,34,51,68}) {
            float dx=NodeShape.cornerX(shape,radius,true);
            if (Math.hypot(dx-7,radius-7)<=radius+10.8f)
                throw new AssertionError("Corner mark clips optional ring at radius "+radius);
        }
        passed++;
    }

    private static void orderedDeltas() {
        var client=new LiveProgressStore(); client.reloadFromDisk(ROOT,Set.of());
        client.receive("snapshot","");
        client.receive("delta","3:progress_delta:h:triage:t0=2");
        client.receive("delta","2:online_players:Pat;Lee;");
        client.receive("delta","1:progress_delta:h:triage:t0=5"); client.drain();
        eq(2,client.getSnapshot().progress().get("h:triage:t0"));
        eq(List.of("Lee","Pat"),client.getSnapshot().profile().onlinePlayers());
        client.receive("delta","1:progress_delta:h:triage:t0=5"); client.drain();
        eq(2,client.getSnapshot().progress().get("h:triage:t0")); passed++;
        client.receive("delta","5:quest_reset:triage"); client.drain();
        client.receive("delta","4:progress_delta:t:triage:t0=7"); client.drain();
        eq(Map.of(),client.getSnapshot().progress()); eq(null,client.poll());
        client.receive("delta","5000:online_players:Old"); client.drain(); eq("request_sync",client.poll());
        client.receive("snapshot",""); client.receive("delta","1:progress_delta:t:triage:t0=1"); client.drain();
        eq(Map.of("triage:t0",1),client.getSnapshot().progress()); passed++;
    }

    private static void userPacks() throws Exception {
        var prefs=new ClientPrefs();
        eq(true,prefs.menuEdit(false,false)); eq(false,prefs.menuEdit(false,true)); eq(false,prefs.menuEdit(true,false));
        prefs.allowInMainMenu=false; eq(false,prefs.menuEdit(false,false)); passed++;
        var cache=Files.createDirectory(ROOT.resolve("cache"));
        var store=new LiveProgressStore(); store.cache(cache); store.mainMenu(true);
        store.reloadFromDisk(MOD,Set.of());
        var data=EditSession.create("camp","Lager","Author","DE",true,"Start","Confirm");
        store.installUser(data,false);
        var dir=cache.resolve("Lua/KnoxQuest/packs/camp");
        eq(List.of("camp"),PackWriter.index(cache)); eq(dir,store.directory("camp"));
        eq(1,store.getSnapshot().book().quests().size());
        eq(TaskType.CHECKMARK,store.getSnapshot().book().quests().values().iterator().next().tasks().getFirst().type());
        eq(List.of("DE","EN"),languages(store.document("camp")));
        eq(true,PackWriter.writable(cache,dir)); eq(false,PackWriter.writable(cache,store.directory("vanilla_b42")));
        eq(true,store.modOwned("vanilla_b42")); eq(false,store.modOwned("camp")); eq(false,store.modOwned("unknown"));
        reject(()->store.installUser(store.document("vanilla_b42"),true)); passed++;
        var dev=Files.createDirectories(cache.resolve("mods/Local/42/media/data/knoxquest_packs/camp"));
        Files.copy(dir.resolve("pack.json"),dev.resolve("pack.json")); eq(true,PackWriter.writable(cache,dev));
        var workshop=Files.createDirectories(cache.resolve("mods/SteamApps/Workshop/Content/108600/1/42/media/data/knoxquest_packs/camp"));
        Files.copy(dir.resolve("pack.json"),workshop.resolve("pack.json")); eq(false,PackWriter.writable(cache,workshop)); passed++;
        try { store.installUser(data,false); throw new AssertionError("Overwrote pack"); } catch (java.io.IOException expected) {}
        var revised=copy(data); lang(revised,"DE").put("name","Haus");
        store.installUser(revised,true);
        eq("Lager",lang(PackLoader.document(dir.resolveSibling("camp.bak")),"DE").get("name"));
        eq("Haus",lang(store.document("camp"),"DE").get("name")); passed++;
        var copy=EditSession.asCopy(store.document("vanilla_b42"),"my_guide");
        store.installUser(copy,false); eq(98,store.getSnapshot().book().quests().size());
        eq(List.of("camp","my_guide"),PackWriter.index(cache));
        eq(true,Files.exists(dir.resolveSibling("index.json.bak"))); passed++;
        Files.writeString(dir.resolve("pack.json"),"{");
        var last=store.getSnapshot().book();
        eq(last,store.reload().book()); eq(false,store.getSnapshot().errors().isEmpty());
        var cold=new LiveProgressStore(); cold.cache(cache);
        var snap=cold.reloadFromDisk(MOD,Set.of()); eq(194,snap.book().quests().size()); eq(false,snap.errors().isEmpty());
        Files.writeString(dir.resolveSibling("index.json"),"{\"packs\":[\"../bad\",\"my_guide\"]}");
        var clean=new LiveProgressStore(); clean.cache(cache);
        eq(194,clean.reloadFromDisk(MOD,Set.of()).book().quests().size()); passed++;
    }

    private interface Attempt { void run() throws Exception; }
    private static void reject(Attempt action) throws Exception {
        try { action.run(); throw new AssertionError("Invalid transfer accepted"); }
        catch (IOException | IllegalArgumentException expected) { passed++; }
    }
    private static void archive(Path path,Map<String,byte[]> files) throws Exception {
        try (var zip=new ZipOutputStream(Files.newOutputStream(path))) {
            for (var entry:files.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey())); zip.write(entry.getValue()); zip.closeEntry();
            }
        }
    }
    private static void transfer() throws Exception {
        var cache=Files.createDirectory(ROOT.resolve("exchange"));
        var doc=copy(PackLoader.document(MOD.resolve("media/data/packs/vanilla_b42")));
        doc.put("PTBR",new HashMap<>(lang(doc,"EN"))); doc.put("FR",new HashMap<>(lang(doc,"RU")));
        Path zip=cache.resolve("pack.zip");
        for (boolean mod:List.of(false,true)) {
            Path out=PackTransfer.export(cache,doc,mod);
            var received=PackTransfer.read(out);
            eq(new EditSession(doc).wireJson(),new EditSession(received).wireJson()); passed++;
        }
        var valid=new LinkedHashMap<String,byte[]>();
        for (var entry:PackWriter.files(doc).entrySet()) if (entry.getValue()!=null)
            valid.put(entry.getKey(),MiniJsonWriter.write(entry.getValue()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        archive(zip,valid); PackTransfer.read(zip);
        for (String file:List.of("../pack.json","/pack.json","C:/pack.json","\\pack.json","chapters/../../pack.json","a.lua","a.JAR","x/evil.ps1","lang/ru.json","index.json","mod.info","odd.json")) {
            valid.put(file,new byte[0]); archive(zip,valid); valid.remove(file); reject(()->PackTransfer.read(zip));
        }
        var bomb=new LinkedHashMap<>(valid);
        for (int i=0;i<8;i++) bomb.put("lang/Z"+(char)('A'+i)+".json",("{}"+" ".repeat(2097150)).getBytes());
        archive(zip,bomb); reject(()->PackTransfer.read(zip));
        bomb=new LinkedHashMap<>(valid); bomb.put("lang/DE.json",("{}"+" ".repeat(2097152)).getBytes());
        archive(zip,bomb); reject(()->PackTransfer.read(zip));
        bomb=new LinkedHashMap<>(valid);
        for (int i=0;i<257;i++) bomb.put("lang/Z"+(char)('A'+i/26)+(char)('A'+i%26)+".json","{}".getBytes());
        archive(zip,bomb); reject(()->PackTransfer.read(zip));
        var ch=find(doc,"chapters","v_day_one"); var q=find(ch,"quests","v_first_page");
        var session=new EditSession(doc); String before=session.wireJson();
        var wrong=new ByteArrayOutputStream();
        try (var gzip=new GZIPOutputStream(wrong)) { gzip.write("{\"version\":1,\"crc32\":0}".getBytes()); }
        reject(()->PackTransfer.paste(doc,"v_day_one","KXQ1:"+Base64.getEncoder().encodeToString(wrong.toByteArray())));
        for (var part:List.of(q,ch)) {
            String code=PackTransfer.share(doc,part==ch?"chapter":"quest",(String)part.get("id"));
            eq(true,code.startsWith("KXQ1:"));
            reject(()->PackTransfer.paste(doc,"v_day_one",code.substring(0,code.length()-5)+"AAAAA"));
            var draft=PackTransfer.paste(session.draft(),"v_day_one",code);
            var book=new PackLoader(Set.of()).load(MOD,Map.of("vanilla_b42",draft));
            eq(97+(part==ch?rows(ch,"quests").size():1),book.quests().size());
            for (String lang:languages(doc)) eq(true,lang(draft,lang).size()>lang(doc,lang).size());
            session.apply(draft); eq(true,session.undo()); eq(before,session.wireJson()); eq(false,session.undo()); passed++;
        }
        eq(98,new PackLoader(Set.of()).load(MOD,Map.of("vanilla_b42",PackTransfer.paste(doc,"v_day_one",MiniJsonWriter.write(q)))).quests().size());
        var fresh=create("fresh","Title","A","EN",false,"Step","Check");
        for (var c:rows(doc,"chapters")) {
            var imported=PackTransfer.paste(fresh,"fresh",PackTransfer.share(doc,"chapter",(String)c.get("id")));
            eq(languages(doc),languages(imported));
            eq(rows(c,"quests").size(),rows(rows(imported,"chapters").getLast(),"quests").size());
        }
        passed++;
        var compressed=new ByteArrayOutputStream();
        try (var gz=new GZIPOutputStream(compressed)) { gz.write(new byte[2097153]); }
        reject(()->PackTransfer.paste(doc,"v_day_one","KXQ1:"+Base64.getEncoder().encodeToString(compressed.toByteArray())));
        q.put("dependencies",List.of("v_first_page"));
        valid.put("chapters/v_day_one.json",MiniJsonWriter.write(ch).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        archive(zip,valid); reject(()->PackTransfer.read(zip));
        q.remove("dependencies"); q.put("script","x");
        valid.put("chapters/v_day_one.json",MiniJsonWriter.write(ch).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        archive(zip,valid); reject(()->PackTransfer.read(zip));
        eq(false,Files.exists(cache.resolve("Lua")));
        var client=new LiveProgressStore(); client.cache(cache); client.reloadFromDisk(MOD,Set.of());
        var added=create("network_pack","Title","A","EN",false,"First","Tick");
        client.receive("snapshot","f:user=Alex;"); client.receive("editor_access","false:1:1");
        client.receive("pack_published","network_pack:1:"+MiniJsonWriter.write(added)); client.drain();
        eq(98,client.getSnapshot().book().quests().size()); eq(false,client.canEdit());
        eq(false,Files.exists(cache.resolve("Lua"))); client.disconnect(); client.drain();
        eq(97,client.getSnapshot().book().quests().size()); passed++;
    }

    @SuppressWarnings("unchecked")
    private static void boundaries() throws Exception {
        var cache=Files.createDirectory(ROOT.resolve("boundaries"));
        var store=new LiveProgressStore(); store.cache(cache); store.mainMenu(true); store.drain(); store.reloadFromDisk(MOD,Set.of());
        var doc=create("offline","Local","A","EN",true,"Read","Tick"); store.installUser(doc,false);
        var dir=store.directory("offline"); Path index=dir.resolveSibling("index.json");
        String old=Files.readString(index),before=Files.readString(dir.resolve("lang/EN.json"));
        var revised=copy(doc); lang(revised,"EN").put("name","Changed");
        Files.writeString(index,"{\"packs\":[\"offline\",\"missing\"]}");
        eq(false,store.saveMenu("offline",revised)); eq(before,Files.readString(dir.resolve("lang/EN.json")));
        Files.writeString(index,old); store.reload(); store.mainMenu(false);
        store.receive("admin_snapshot","f:user=Alex;"); store.receive("editor_access","true:0:0"); store.drain();
        var original=store.getSnapshot().book(); passed++;
        store.installUser(revised,true); eq("editor_reload:offline",store.poll());
        eq(true,original==store.getSnapshot().book()); eq(true,original==store.reload().book());
        store.receive("editor_reload_failed","offline:rejected"); store.drain();
        eq(old,Files.readString(index)); eq(before,Files.readString(dir.resolve("lang/EN.json"))); passed++;
        // Simulate an unavailable index backup while the directory can still be restored.
        store.installUser(revised,true); eq("editor_reload:offline",store.poll());
        var backup=index.resolveSibling("index.json.bak");
        var held=Files.move(backup,cache.resolve("held"));
        store.receive("editor_reload_failed","offline:rejected"); store.drain();
        eq(before,Files.readString(dir.resolve("lang/EN.json")));
        boolean locked=false;
        try (var channel=java.nio.channels.FileChannel.open(index.resolveSibling(".index.lock"),StandardOpenOption.WRITE)) {
            try (var lock=channel.tryLock()) { locked=lock==null; }
            catch (java.nio.channels.OverlappingFileLockException busy) { locked=true; }
        }
        Files.move(held,backup); store.disconnect(); store.drain();
        eq(before,Files.readString(dir.resolve("lang/EN.json"))); eq(old,Files.readString(index)); eq(true,locked); passed++;
        store.receive("admin_snapshot","f:user=Alex;"); store.receive("editor_access","true:0:0"); store.drain();
        var previous=store.getSnapshot().book();
        store.installUser(revised,true); eq("editor_reload:offline",store.poll());
        store.receive("admin_snapshot","f:user=Alex;"); store.receive("editor_access","true:1:0"); store.drain();
        eq(true,previous==store.getSnapshot().book()); eq(false,store.ready());
        store.disconnect(); store.drain(); eq(before,Files.readString(dir.resolve("lang/EN.json"))); passed++;
        store.receive("admin_snapshot","f:user=Alex;"); store.receive("editor_access","true:0:0"); store.drain();
        var extra=create("added","Extra","A","EN",false,"Read","Tick");
        store.installUser(extra,false); store.disconnect(); store.drain();
        eq(false,Files.exists(dir.resolveSibling("added"))); eq(old,Files.readString(index)); passed++;
        var unsupported=copy(extra); ((Map<String,Object>)unsupported.get("pack")).put("requiresMods",List.of("Absent"));
        store.mainMenu(true); store.drain(); reject(()->store.installUser(unsupported,false)); eq(old,Files.readString(index));
        store.mainMenu(false); store.multiplayer(true);
        store.receive("admin_snapshot","f:user=Alex;"); store.receive("editor_access","true:0:0"); store.drain();
        eq(97,store.getSnapshot().book().quests().size()); store.claimAll(); eq("claim_all",store.poll());
        store.installUser(extra,false); eq(97,store.reload().book().quests().size());
        eq(true,store.validate("added",extra).quests().containsKey("added"));
        String packet="added:0:token-1:"+MiniJsonWriter.write(extra);
        var saved=store.readDraft("added",packet);
        eq("token-1",saved.token()); eq(0L,saved.revision()); eq(true,saved.preview().quests().containsKey("added"));
        eq(false,store.hasPack("added")); eq(false,store.user("added"));
        reject(()->store.readDraft("other",packet)); reject(()->store.readDraft("added","added:0:t:{}"));
        store.receive("snapshot","f:user=Alex;"); store.receive("editor_access","true:0:0"); store.drain();
        reject(()->store.readDraft("added",packet));
        store.receive("admin_snapshot","f:user=Alex;"); store.receive("editor_access","true:0:0"); store.drain(); passed++;
        var priorBook=store.getSnapshot().book();
        eq(0L,store.installedRevision());
        Files.delete(index);
        store.claimAll(); store.action("editor_publish","added:0:token"); store.action("local_chat","notice");
        store.receive("admin_snapshot","f:user=Alex;p:offline=1;"); eq(-1L,store.installedRevision());
        store.receive("editor_access","true:0:0"); store.drain(); eq(-1L,store.installedRevision());
        eq("local_chat:notice",store.poll()); eq(null,store.poll());
        eq(false,store.ready()); eq(true,priorBook==store.getSnapshot().book());
        eq(true,store.getSnapshot().errors().getFirst().contains("offline")); store.claimAll(); eq(null,store.poll());
        Files.writeString(index,old); passed++;
        Files.delete(dir.resolve("lang/EN.json"));
        store.receive("admin_snapshot","f:user=Alex;p:offline=1;"); store.receive("editor_access","true:0:0"); store.drain();
        eq(false,store.ready()); eq(false,store.reload().errors().isEmpty()); eq(false,store.ready());
        Files.writeString(dir.resolve("lang/EN.json"),before);
        eq(1,store.reloadFromDisk(MOD,Set.of(),Map.of()).book().quests().size());
        eq(true,store.ready()); eq(0L,store.packRevision()); eq(0L,store.installedRevision()); passed++;
        store.claimAll(); eq("claim_all:vanilla_b42",store.poll()); passed++;
        store.packVisibility(true,true);
        eq(List.of("offline"),store.getSnapshot().book().packs().stream().map(Pack::id).toList());
        store.claimAll(); eq("claim_all:vanilla_b42",store.poll());
        store.packVisibility(true,false); eq(98,store.getSnapshot().book().quests().size());
        store.packVisibility(false,false); eq(1,store.getSnapshot().book().quests().size()); passed++;
        store.installUser(revised,true); store.reload();
        eq("Local",lang(store.document("offline"),"EN").get("name"));
        var draft=cache.resolve("KnoxQuest/drafts/offline");
        eq("Changed",lang(PackLoader.document(draft),"EN").get("name"));
        reject(()->store.installUser(revised,false)); store.installUser(revised,true);
        eq("Changed",lang(PackLoader.document(draft.resolveSibling("offline.bak")),"EN").get("name"));
        store.disconnect(); store.drain();
        store.receive("admin_snapshot","f:user=Alex;p:offline=1;"); store.receive("editor_access","true:0:0"); store.drain();
        eq("Local",lang(store.document("offline"),"EN").get("name")); eq(old,Files.readString(index));
        eq(false,Files.exists(dir.resolveSibling("added"))); passed++;
        store.pin("offline"); var active=store.getSnapshot().book();
        store.claimAll(); store.receive("admin_snapshot","f:user=Alex;p:offline=1;"); eq(null,store.poll());
        store.receive("editor_access","true:0:0"); store.drain();
        store.claimAll();
        store.receive("admin_snapshot","f:user=Alex;"); store.drain();
        eq(true,active==store.getSnapshot().book()); eq(false,store.ready());
        store.receive("editor_access","true:1:2"); store.drain();
        store.receive("pack_published","added:1:"+MiniJsonWriter.write(extra)); store.drain();
        eq(true,active==store.getSnapshot().book()); eq(List.of("offline"),store.getSnapshot().pinnedQuestIds());
        store.receive("pack_published","offline:1:{}"); store.drain();
        eq(true,active==store.getSnapshot().book()); eq(0L,store.packRevision()); eq(false,store.ready());
        eq(true,store.user("offline")); eq(List.of("offline"),store.getSnapshot().pinnedQuestIds()); passed++;
        store.action("editor_publish","offline:0:t"); store.action("editor_reset","offline"); eq(null,store.poll());
        store.retryCatalog(); eq("request_sync",store.poll()); eq(true,active==store.getSnapshot().book()); passed++;
        store.receive("pack_published","offline:1:"+MiniJsonWriter.write(revised)); store.drain();
        eq(2,store.getSnapshot().book().quests().size()); eq(1L,store.packRevision());
        eq("Changed",lang(store.document("offline"),"EN").get("name")); eq(false,store.user("offline"));
        eq(List.of("offline"),store.getSnapshot().pinnedQuestIds()); eq(true,store.ready()); passed++;
        Files.delete(dir.resolve("lang/EN.json"));
        store.mainMenu(true); store.multiplayer(false); store.drain();
        eq(false,store.hasPack("added")); eq(false,store.hasPack("offline")); eq(97,store.getSnapshot().book().quests().size());
        eq(false,store.getSnapshot().errors().isEmpty()); passed++;
        Files.writeString(dir.resolve("lang/EN.json"),before); store.reload();
        store.mainMenu(false); eq(false,store.canEdit()); eq(null,store.poll()); passed++;
        Files.writeString(index,"{\"packs\":[\"bad/\",\"offline\"]}");
        var prior=store.getSnapshot().book();
        store.receive("snapshot","f:user=Alex;"); store.receive("editor_access","true:1:1");
        store.receive("pack_published","offline:1:"+MiniJsonWriter.write(revised)); store.drain();
        eq(0L,store.packRevision()); eq(true,prior==store.getSnapshot().book()); eq("Local",lang(store.document("offline"),"EN").get("name")); passed++;
        Files.writeString(index,old);
        Files.delete(dir.resolve("lang/EN.json"));
        var cold=new LiveProgressStore(); cold.cache(cache); var failed=cold.reloadFromDisk(MOD,Set.of());
        eq(false,failed.errors().isEmpty()); eq(97,failed.book().quests().size()); passed++;
        Files.writeString(dir.resolve("lang/EN.json"),before);
        var chapters=dir.resolve("chapters"); var outside=Files.move(chapters,cache.resolve("moved_chapters"));
        try {
            try { Files.createSymbolicLink(chapters,outside); }
            catch (FileSystemException denied) {
                if (!System.getProperty("os.name").startsWith("Windows")) throw denied;
                eq(0,new ProcessBuilder("cmd.exe","/c","mklink","/J",chapters.toString(),outside.toString()).start().waitFor());
            }
            eq(97,cold.reload().book().quests().size()); eq(false,cold.getSnapshot().errors().isEmpty()); passed++;
        } finally { Files.deleteIfExists(chapters); Files.move(outside,chapters); }
        var task=rows(rows(rows(revised,"chapters").getFirst(),"quests").getFirst(),"tasks").getFirst();
        task.put("z",.5); reject(()->PackSchema.validate(revised)); task.remove("z");
        task.put("radius",-1); reject(()->PackSchema.validate(revised)); task.remove("radius");
        task.put("unit","minutes"); reject(()->PackSchema.validate(revised)); task.remove("unit");
        lang(revised,"EN").put("name","X".repeat(65537)); reject(()->PackSchema.validate(revised));
        var zip=PackTransfer.export(cache,doc,false);
        byte[] raw=Files.readAllBytes(zip);
        int i=0;
        while (!(raw[i]==80 && raw[i+1]==75 && raw[i+2]==1 && raw[i+3]==2)) i++;
        for (int delta:List.of(10,20,24)) {
            raw[i+delta]^=1; Files.write(zip,raw); reject(()->PackTransfer.read(zip)); raw[i+delta]^=1;
        }
        String code=PackTransfer.share(doc,"quest","offline");
        byte[] body=Base64.getDecoder().decode(code.substring(5));
        var longer=Arrays.copyOf(body,body.length+10); System.arraycopy(body,body.length-8,longer,body.length+2,8);
        reject(()->PackTransfer.paste(doc,"offline","KXQ1:"+Base64.getEncoder().encodeToString(longer)));
    }

    private static void inspect() throws Exception {
        var tool=new IngredientInfo(RecipeIndex.matches(List.of("Base.Saw"),List.of("Base.Saw","Base.GardenSaw")),"Saw",1,1,true,false,false);
        var water=new IngredientInfo(List.of(),"Water",.5f,.5f,false,false,true);
        var out=new OutputInfo(List.of("Base.Plank","Base.ScrapWood"),"",2,2,false);
        var recipe=new RecipeInfo("Cut",List.of(tool,water,tool),List.of(out),List.of(new SkillReq("Woodwork",2)),true,true,"","");
        var index=new RecipeIndex();
        index.add(()->{throw new LinkageError("broken mod");});
        index.add(()->recipe);
        eq(1,index.indexedRecipes()); eq(1,index.skippedRecipes());
        eq(List.of(recipe),index.recipes("Base.Plank")); eq(List.of(recipe),index.recipes("Base.ScrapWood"));
        var spots=List.of("Garage","Garage","Storage","Workshop");
        eq("Garage, Storage",ItemInspection.previewPlaces(!index.recipes("Base.Plank").isEmpty(),spots,s->s,"Other"));
        eq("Garage, Storage, Workshop",ItemInspection.previewPlaces(false,spots,s->s,"Other")); passed++;
        eq(List.of(recipe),index.uses("Base.GardenSaw")); eq(List.of(recipe),index.uses("Base.Saw"));
        eq(true,index.uses("Base.Saw").getFirst().inputs().getFirst().keep());
        eq(true,water.fluid()); eq(.5f,water.count()); eq(List.of(),index.uses("Water"));
        index.add(()->new RecipeInfo(null,List.of(tool),List.of(out),List.of(),false,false,"",""));
        index.add(()->new RecipeInfo("bad",List.of(tool),List.of(new OutputInfo(List.of("Base.Pen"),"",Float.NaN,1,false)),List.of(),false,false,"",""));
        eq(3,index.skippedRecipes()); eq(List.of(),index.recipes("Base.Pen")); eq(List.of(recipe),index.uses("Base.Saw"));
        eq(256,RecipeIndex.matches(List.of(),java.util.stream.IntStream.range(0,400).mapToObj(i->"Base.T"+i).toList()).size()); passed++;
        var cotton=java.util.stream.IntStream.range(0,482).mapToObj(i->"Base.T"+i).toList();
        var clothing=new IngredientInfo(cotton,"Cotton",1,1,false,false,false);
        index.add(()->new RecipeInfo("Rip",List.of(clothing),List.of(out),List.of(),false,false,"",""));
        eq(482,index.uses("Base.T481").getFirst().inputs().getFirst().items().size()); passed++;
        eq("Garage",new LootSpotInfo("GarageTools",3).location(k->k));
        eq("Mechanic",new LootSpotInfo("CrateMechanics",2).location(k->k));
        eq("Vehicle",new LootSpotInfo("Vehicle:Trunk",1).location(k->k));
        eq("Custom Gear Box",new LootSpotInfo("CustomGearBox",1).location(k->k)); passed++;
        var sourceBook=new PackLoader(Set.of()).load(MOD);
        for (String lang:List.of("EN","RU")) {
            java.util.function.Function<String,String> place=k->sourceBook.optional("IGUI_KnoxQuest_Place_"+k,lang);
            String unknown=place.apply("Unknown"), shop=place.apply("Room_pawnshop"), repair=place.apply("Room_clockrepair");
            eq(false,shop.isBlank() || repair.isBlank() || place.apply("Parcel_ExtraSmall").isBlank() || place.apply("Present_ExtraSmall").isBlank());
            eq(shop+", "+repair,ItemInspection.previewPlaces(true,List.of(unknown,shop,unknown,repair),s->s,unknown));
            eq(unknown,ItemInspection.previewPlaces(false,List.of(unknown),s->s,unknown)); passed++;
            var bank=new LootSpotInfo("BankDeposit",10);
            var parcel=new LootSpotInfo("Parcel_ExtraSmall",10);
            var mixed=List.of(bank,parcel);
            eq(unknown,ItemInspection.location(bank,place));
            eq(List.of(parcel),ItemInspection.visibleSpots(mixed,s->ItemInspection.location(s,place),unknown,false));
            eq(mixed,ItemInspection.visibleSpots(mixed,s->ItemInspection.location(s,place),unknown,true));
            eq(mixed,ItemInspection.visibleSpots(mixed,s->unknown,unknown,false)); passed++;
            var soap=new HashSet<String>();
            for (String key:List.of("GasStoreToiletries","GigamartBathing","GigamartToiletries","BathroomCounterMotel",
                    "SpaCounter","Bag_SurvivorBag","ChangeroomCounters","ClassroomMisc","ClassroomSecondaryMisc","DaycareCounter")) {
                String caption=ItemInspection.location(new LootSpotInfo(key+"|gigamart:shelves",3),place);
                eq(place.apply(key),caption); soap.add(caption);
            }
            eq(10,soap.size());
            eq(place.apply("Room_garage")+" · "+place.apply("Bin_shelves"),ItemInspection.location(new LootSpotInfo("Other|garage:shelves",2),place));
            eq(place.apply("Vehicle_Fire")+" · "+place.apply("TruckBed"),ItemInspection.location(new LootSpotInfo("Vehicle:FireTruckBed",3),place));
            eq(place.apply("Bag"),ItemInspection.location(new LootSpotInfo("Bag_ExtraBag",2),place));
            eq(place.apply("FloorGeneratorHint"),ItemInspection.location(new LootSpotInfo("Floor:Generator",0),place)); passed++;
        }
        eq("Water / Petrol",RecipeIndex.alternatives(List.of("Water","Petrol"),s->s));
        String liquids=RecipeIndex.alternatives(Collections.nCopies(512,"Water"),s->s);
        eq(true,liquids.endsWith("(+508)"));
        eq(true,RecipeIndex.alternatives(List.of("x".repeat(5000)),s->s).length()<=160); passed++;
        var nav=new ItemInspection();
        nav.open("Base.Plank","tip",0); nav.page().query="cut"; nav.open("Base.Saw","",1); nav.open("Base.Plank","",2);
        nav.back(); eq("Base.Saw",nav.page().item); nav.back(); eq("cut",nav.page().query); eq("tip",nav.page().hint);
        eq(true,nav.escape()); eq(false,nav.escape()); eq(false,nav.canBack());
        eq(false,ItemInspection.activate(true,true,false,false,false)); eq(true,ItemInspection.activate(true,false,true,false,false));
        eq(false,ItemInspection.activate(false,false,false,true,true)); eq(true,ItemInspection.activate(false,false,false,true,false)); passed++;
        var data=PackLoader.document(ROOT.resolve("media/data/packs/example_pack"));
        var session=new EditSession(data); String initial=session.json(); var draft=session.draft();
        var quest=find(find(draft,"chapters","getting_started"),"quests","ex_welcome");
        var task=rows(quest,"tasks").getFirst();
        task.putAll(Map.of("type","ITEM","item","Base.Plank","items",List.of("Base.Plank","Base.Log"),"labelKey","IGUI_KnoxQuest_ITEM","hintKey","Find"));
        rows(quest,"rewards").getFirst().putAll(Map.of("labelKey","Tool","hintKey","Find"));
        lang(draft,"EN").put("Find","**Look**\nhere"); lang(draft,"RU").put("Find","**RU**\nhint"); lang(draft,"EN").put("Tool","Prize");
        session.apply(draft); String json=session.json(); session.undo(); eq(initial,session.json()); session.redo(); eq(json,session.json());
        String wire=session.wireJson(); eq(false,wire.contains("\n")); eq(json,MiniJsonWriter.write(MiniJson.parse(wire)));
        eq(json,MiniJsonWriter.write(MiniJson.parse(json))); eq(true,json.indexOf("\"hintKey\"")<json.indexOf("\"items\"",json.indexOf("\"hintKey\"")));
        var book=new PackLoader(Set.of()).load(ROOT,Map.of("example_pack",MiniJson.parseObject(json)));
        var q=book.quests().get("ex_welcome"); var spec=q.tasks().getFirst(); var reward=q.rewards().getFirst();
        eq("**RU**\nhint",book.tr(spec.hintKey(),"RU")); eq("**Look**\nhere",book.tr(reward.hintKey(),"EN")); eq("Prize",book.tr(reward.labelKey(),"RU"));
        eq("Plank (+1)",ItemInspection.title(spec,book,k->book.optional(k,"RU"),id->"Plank",""));
        eq("",ItemInspection.alternatives(ItemInspection.accepted(spec),id->"Plank"));
        var watches=java.util.stream.IntStream.range(0,16).mapToObj(i->"Base.Watch"+i).toList();
        eq("Watch1, Watch2, Watch3, Watch4, Watch5",ItemInspection.alternatives(watches,id->"Watch"+(watches.indexOf(id)%6)));
        var watch=new TaskSpec("watch",TaskType.ITEM,"","","",1,false,false,List.of(),Map.of("item",watches.getFirst(),"items",watches));
        eq(16,ItemInspection.accepted(watch).size());
        String title=ItemInspection.title(watch,book,k->book.optional(k,"EN"),id->"Gold wrist watch","");
        eq("Gold wrist watch (+15)",title);
        eq("Gold… (+15)",ItemInspection.fitTitle(title,11,String::length,(text,n)->text.substring(0,n.intValue()-1)+"…")); passed++;
        var timed=new TaskSpec("snack",TaskType.EAT,"","","",1,false,false,List.of(),
                Map.of("item","Base.Apple","items",List.of("Base.Pear","Base.Plum"),"window","20-4"));
        String snack=ItemInspection.title(timed,book,k->book.optional(k,"EN"),id->"Very long localized fruit name","");
        eq(true,snack.contains("20:00–4:00"));
        for (int limit:List.of(14,32)) {
            String row=ItemInspection.fitTitle(snack,limit,String::length,(text,n)->text.length()<=n?text:text.substring(0,n.intValue()-1)+"…");
            eq(true,row.length()<=limit && row.contains("(+2)"));
            if (limit==32) eq(true,row.contains("20:00–4:00"));
        } passed++;
        task.put("labelKey","Tool");
        var custom=new PackLoader(Set.of()).load(ROOT,Map.of("example_pack",draft));
        eq("Prize",ItemInspection.title(custom.quests().get("ex_welcome").tasks().getFirst(),custom,k->custom.optional(k,"RU"),id->id,"")); passed++;
        lang(draft,"EN").remove("Find"); lang(draft,"EN").remove("Tool"); lang(draft,"RU").put("Tool","RU title");
        quest.put("titleKey","Tool");
        var ruOnly=new PackLoader(Set.of()).load(ROOT,Map.of("example_pack",draft));
        eq("RU title",ruOnly.tr(ruOnly.quests().get("ex_welcome").titleKey(),"EN"));
        var ruTask=ruOnly.quests().get("ex_welcome").tasks().getFirst();
        eq("RU title",ItemInspection.title(ruTask,ruOnly,k->ruOnly.optional(k,"EN"),id->"Plank",""));
        eq("**RU**\nhint",ruOnly.optional(ruTask.hintKey(),"EN"));
        eq("**RU**\nhint",ruOnly.optional(ruTask.hintKey(),"RU"));
        eq("RU title",ItemInspection.title(ruTask,ruOnly,k->ruOnly.optional(k,"RU"),id->"Plank",""));
        task.put("labelKey","Firewood"); lang(draft,"EN").put("Firewood","Firewood");
        rows(quest,"rewards").add(Map.of("type","TITLE","id","rank","title","scout","labelKey","Tool"));
        var translated=new PackLoader(Set.of()).load(ROOT,Map.of("example_pack",draft));
        var firewood=translated.quests().get("ex_welcome").tasks().getFirst();
        eq("Firewood",ItemInspection.title(firewood,translated,k->translated.optional(k,"EN"),id->"Plank",""));
        eq("RU title",translated.title("scout","EN")); eq("RU title",translated.title("scout","RU"));
        for (String kind:List.of("BUILD","CRAFT")) {
            task.put("type",kind); task.put("target",42);
            try { new PackLoader(Set.of()).load(ROOT,Map.of("example_pack",draft)); throw new AssertionError("Accepted numeric target"); }
            catch (IllegalArgumentException expected) { eq(true,expected.getMessage().contains("target")); }
        }
        passed++;
        for (var type:List.of(TaskType.SKILL,TaskType.FLUID,TaskType.BUILD,TaskType.CRAFT)) {
            var row=new TaskSpec("step",type,"","","",2,false,false,List.of(),Map.of());
            String suffix=type==TaskType.SKILL?"  2":type==TaskType.FLUID?"  2 "+book.tr("IGUI_KnoxQuest_Litre","RU"):"";
            eq("Name"+suffix,ItemInspection.title(row,book,k->book.optional(k,"RU"),id->id,"Name"));
        }
        passed++;
    }

    private static void vanilla() throws Exception {
        var book=new PackLoader(Set.of()).load(MOD);
        eq(List.of("vanilla_b42"),book.packs().stream().map(Pack::id).toList());
        var live=new LiveProgressStore(); live.reloadFromDisk(MOD,Set.of());
        live.receive("snapshot","f:user=Test;"); live.drain(); live.pin("v_first_page");
        live.receive("quest_completed","d:v_first_page=1;c:v_first_page:reward_2=1"); live.drain();
        eq(1,live.getSnapshot().claimable()); eq(false,live.getSnapshot().toasts().isEmpty());
        for (boolean show:List.of(false,true)) {
            live.packVisibility(show,true);
            var hidden=live.getSnapshot();
            eq(List.of(),hidden.book().packs()); // PackDialog open list
            eq(List.of(),hidden.book().groups()); eq(List.of(),hidden.book().chapters()); eq(Map.of(),hidden.book().quests());
            eq(List.of(),hidden.book().emergency()); eq(List.of(),hidden.pinnedQuestIds()); eq(List.of(),hidden.toasts());
            eq(List.of(),hidden.results()); eq(0,hidden.claimable());
            live.claimAll(); eq("claim_all:vanilla_b42",live.poll());
        }
        live.receive("quest_completed","d:v_curtains=1"); live.drain(); eq(List.of(),live.getSnapshot().toasts());
        live.packVisibility(true,false); eq(2,live.getSnapshot().claimable()); eq(book.packs(),live.getSnapshot().book().packs()); passed++;
        eq(6,book.groups().size()); eq(12,book.chapters().size()); eq(97,book.quests().size());
        var tasks=EnumSet.noneOf(TaskType.class); var rewards=EnumSet.noneOf(RewardType.class);
        for (var q:book.quests().values()) {
            for (var task:q.tasks()) { tasks.add(task.type()); for (var bonus:task.bonusRewards()) rewards.add(bonus.type()); }
            for (var reward:q.rewards()) rewards.add(reward.type());
        }
        eq(EnumSet.allOf(TaskType.class),tasks); eq(EnumSet.complementOf(EnumSet.of(RewardType.LOOT_CRATE)),rewards);
        var starter=book.quests().get("v_first_page").rewards().getFirst();
        eq(RewardType.RANDOM,starter.type()); eq("starter_crate",starter.tableId());
        var data=PackLoader.document(MOD.resolve("media/data/packs/vanilla_b42"));
        eq(lang(data,"EN").keySet(),lang(data,"RU").keySet());
        String json=new EditSession(data).wireJson(); eq(true,json.length()<=LiveProgressStore.MAX_PACK_UNITS);
        eq(book.quests().size(),new PackLoader(Set.of()).load(MOD,Map.of("vanilla_b42",MiniJson.parseObject(json))).quests().size());
        System.out.println("[PASS] PackLoader: 6 groups, 12 chapters, 97 quests, 20 task/10 reward types (no guide crates), "+json.length()+" draft characters");
        passed++;
    }

    private static void run() throws Exception {
        var json = MiniJson.parseObject("{\"s\":\"\\u041f\",\"n\":-12.5,\"ok\":true,\"nil\":null,\"arr\":[1,2,3]}");
        eq("\u041f", json.get("s")); eq(-12.5, json.get("n")); eq(true, json.get("ok"));
        eq(null, json.get("nil")); eq(3, ((List<?>)json.get("arr")).size());
        try { MiniJson.parse("[1,]"); throw new AssertionError("trailing comma"); }
        catch (IllegalArgumentException expected) { passed++; }
        eq(0xFF332211, QuestModel.parseHexAbgr("#112233", 0));
        eq(0x80332211, QuestModel.parseHexAbgr("#11223380", 0)); passed++;
        camera();
        prefs();
        navigation();
        showcase();
        example();
        live();
        progression();
        teams();
        packs();
    }

    private static void editor() throws Exception {
        String text=MiniJsonWriter.write(MiniJson.parse("{\"z\":1.0,\"a\":[true,null,{\"b\":\"Я\\n\\t\\\"\"}]}"));
        eq(true,text.startsWith("{\n  \"a\": [")); eq(text,MiniJsonWriter.write(MiniJson.parse(text))); passed++;
        var root=ROOT.resolve("media/data/packs");
        var data=PackLoader.document(root.resolve("example_pack"));
        var original=MiniJsonWriter.write(data);
        var saving=new EditSession(data);
        var edited=saving.draft(); edited.put("test",1); saving.apply(edited);
        var ack=saving.beginSave(); saving.undo(); ack.run(); eq(true,saving.dirty());
        saving.redo(); eq(false,saving.dirty()); passed++;
        var e=new EditSession(data);
        for (int i=1;i<=101;i++) { var d=e.draft(); d.put("test",i); e.apply(d); }
        for (int i=0;i<100;i++) eq(true,e.undo());
        eq(false,e.undo()); eq(1,e.draft().get("test"));
        for (int i=0;i<100;i++) eq(true,e.redo());
        eq(false,e.redo()); eq(101,e.draft().get("test")); e.undo(); e.apply(copy(data)); eq(false,e.redo()); passed++;
        var d=e.draft(); var ch=find(d,"chapters","getting_started");
        String retired=fresh(d,"quest");
        eq(true,retired.startsWith("example_pack_")); eq(false,retired.equals(fresh(d,"quest")));
        PackWriter.id(fresh(d,"a".repeat(64))); passed++;
        e.copyQuest(ch,"ex_water");
        String id=e.paste(d,ch,1,1,false,false);
        eq(List.of("ex_welcome"),find(ch,"quests",id).get("dependencies"));
        var fresh=e.paste(d,ch,2,2,true,false);
        eq(false,find(ch,"quests",fresh).containsKey("dependencies"));
        var other=find(d,"chapters","roads");
        e.paste(d,other,1,2,false,true);
        eq("ex_water",rows(other,"quest_links").getLast().get("questId"));
        find(ch,"quests",fresh).put("dependencies",new ArrayList<>(List.of("ex_water")));
        e.apply(d); String before=e.json(); d=e.draft(); deleteQuest(d,"ex_water"); e.apply(d);
        eq(false,e.json().contains("\"ex_water\"")); eq(true,e.undo()); eq(before,e.json()); eq(original,MiniJsonWriter.write(data)); passed++;
        d=e.draft(); ch=find(d,"chapters","getting_started"); int n=rows(ch,"quests").size();
        generate(d,ch,Map.of("Base.Pencil","Pencil","Base.Bandage","Bandage"),2,3);
        eq(n+2,rows(ch,"quests").size()); e.apply(d); e.undo(); eq(before,e.json()); passed++;
        for (String bad:List.of("../x","C:/temp","/pack","a.b","UP","a".repeat(65),"")) {
            try { PackWriter.save(root,bad,data); throw new AssertionError(bad); }
            catch (IllegalArgumentException expected) { }
            d=copy(data); rows(d,"chapters").getFirst().put("id",bad);
            try { PackWriter.save(root,"example_pack",d); throw new AssertionError(bad); }
            catch (IllegalArgumentException expected) { }
        }
        passed++;
        for (String field:List.of("dependencies","shape","titleKey","chapterId","id")) {
            d=copy(data); ch=find(d,"chapters","getting_started");
            find(ch,"quests","ex_welcome").put(field,field.equals("dependencies")?List.of("ex_water"):field.equals("titleKey")?" ":"BAD");
            try { new PackLoader(Set.of()).load(ROOT,Map.of("example_pack",d)); throw new AssertionError(field); }
            catch (IllegalArgumentException expected) { }
        }
        passed++;
        var roads=root.resolve("example_pack/chapters/roads.json");
        Files.move(roads,roads.resolveSibling("Roads.json"));
        PackWriter.save(root,"example_pack",data);
        eq(true,Files.isRegularFile(roads));
        eq(22,new PackLoader(Set.of()).load(ROOT).quests().size());
        eq(true,Files.exists(root.resolve("example_pack/pack.json.bak"))); passed++;
        var link=root.resolve("example_pack/lang");
        Path outside=ROOT.resolve("outside"); Files.move(link,outside);
        Files.writeString(outside.resolve("EN.json.bak"),"outside sentinel");
        try {
            try { Files.createSymbolicLink(link,outside.toAbsolutePath()); }
            catch (FileSystemException denied) {
                if (!System.getProperty("os.name").startsWith("Windows")) throw denied;
                eq(0,new ProcessBuilder("cmd.exe","/c","mklink","/J",link.toString(),outside.toString()).start().waitFor());
            }
            try { PackWriter.save(root,"example_pack",data); throw new AssertionError("Redirected directory accepted"); }
            catch (java.io.IOException expected) { eq("outside sentinel",Files.readString(outside.resolve("EN.json.bak"))); }
            Path redirect=ROOT.resolve("KnoxQuest"); Files.move(link,redirect);
            try { PackWriter.export(ROOT,"example_pack",data); throw new AssertionError("Redirected export"); }
            catch (java.io.IOException expected) { eq(false,Files.exists(outside.resolve("exports"))); }
            finally { Files.delete(redirect); }
        } finally { Files.deleteIfExists(link); Files.move(outside,link); }
        passed++;
        var store=new LiveProgressStore(); store.cache(ROOT.getParent().getParent().getParent());
        var book=store.reloadFromDisk(ROOT,Set.of()).book();
        store.receive("snapshot","f:user=Alex;"); store.drain(); eq(false,store.canEdit());
        store.receive("editor_access","true:0:0"); store.drain(); eq(true,store.canEdit()); eq(false,store.admin());
        d=store.document("example_pack"); find(find(d,"chapters","getting_started"),"quests","ex_welcome").put("size",1.25);
        eq(1.25f,store.validate("example_pack",d).quests().get("ex_welcome").size());
        eq(true,book==store.getSnapshot().book()); eq(2f,book.quests().get("ex_welcome").size());
        String disk=Files.readString(roads);
        store.saveLocal(root,"example_pack",d); eq("editor_reload:example_pack",store.poll());
        store.receive("editor_reload_failed","example_pack:bad schema"); store.drain();
        eq(disk,Files.readString(roads)); eq(true,book==store.getSnapshot().book());
        eq(2f,new PackLoader(Set.of()).load(ROOT).quests().get("ex_welcome").size()); passed++;
        if (System.getProperty("os.name").startsWith("Windows")) {
            // Force a real replacement failure after the manifest has already moved.
            Path manifest=root.resolve("example_pack/pack.json");
            String bytes=Files.readString(manifest)+"\n"; Files.writeString(manifest,bytes);
            try (var locked=Files.newByteChannel(roads,StandardOpenOption.READ,com.sun.nio.file.ExtendedOpenOption.NOSHARE_DELETE)) {
                try { PackWriter.save(root,"example_pack",d); throw new AssertionError("Replaced locked file"); }
                catch (java.io.IOException expected) { eq(true,expected.toString().contains("roads.json")); }
            }
            eq(bytes,Files.readString(manifest)); eq(disk,Files.readString(roads));
        }
        store.claimAll(); store.receive("editor_access","true:1:1"); store.drain();
        eq(null,store.poll()); store.claimAll(); eq(null,store.poll()); eq(0L,store.packRevision());
        String packet=MiniJsonWriter.write(d);
        packet+=" ".repeat(1048576-packet.length());
        store.receive("pack_published","example_pack:1:"+packet+" "); store.drain(); eq(0L,store.packRevision());
        store.receive("pack_published","example_pack:1:"+packet); store.drain(); eq(1L,store.packRevision());
        store.claimAll(); eq("rev:1:claim_all",store.poll());
        eq(1.25f,store.getSnapshot().book().quests().get("ex_welcome").size());
        eq(1L,store.packRevision());
        store.receive("editor_reloaded","example_pack"); store.drain();
        eq(1.25f,store.getSnapshot().book().quests().get("ex_welcome").size());
        store.receive("pack_published","example_pack:2:"+MiniJsonWriter.write(d)); store.drain();
        eq(1L,store.packRevision()); store.receive("editor_access","true:2:1"); store.drain(); eq(2L,store.packRevision());
        store.receive("pack_published","example_pack:1:"+original); store.drain();
        eq(1.25f,store.getSnapshot().book().quests().get("ex_welcome").size());
        store.receive("editor_access","false:2:1"); store.drain(); eq(false,store.canEdit());
        store.disconnect(); store.drain(); eq(2f,store.getSnapshot().book().quests().get("ex_welcome").size()); passed++;
        store.receive("snapshot","f:user=Alex;"); store.receive("editor_access","true:3:2"); store.drain();
        store.receive("pack_published","example_pack:3:"+MiniJsonWriter.write(d)); store.drain();
        eq(false,store.ready()); eq(0L,store.packRevision()); store.claimAll(); eq(null,store.poll());
        eq(2f,store.getSnapshot().book().quests().get("ex_welcome").size());
        store.receive("editor_access","true:4:1"); store.receive("pack_published","example_pack:4:"+original); store.drain();
        eq(true,store.ready()); eq(4L,store.packRevision());
        store.receive("editor_access","false:3:2"); store.drain(); eq(true,store.canEdit());
        store.saveLocal(root,"example_pack",d); eq("editor_reload:example_pack",store.poll());
        store.receive("editor_access","true:5:0"); store.drain();
        eq(false,store.ready()); eq(4L,store.packRevision());
        store.receive("editor_reloaded","example_pack:5"); store.drain(); eq(true,store.ready());
        var installed=store.getSnapshot().book(); eq(1.25f,installed.quests().get("ex_welcome").size());
        store.saveLocal(root,"example_pack",data); eq("editor_reload:example_pack",store.poll());
        Path theme=ROOT.resolve("media/data/theme.json"), hidden=theme.resolveSibling("theme.hidden");
        Files.move(theme,hidden);
        try {
            store.receive("editor_access","true:6:0"); store.receive("editor_reloaded","example_pack:6"); store.drain();
            eq(false,store.ready()); eq(true,installed==store.getSnapshot().book());
        } finally { Files.move(hidden,theme); }
        store.receive("editor_access","true:6:0"); store.drain(); eq(true,store.ready());
        eq(2f,store.getSnapshot().book().quests().get("ex_welcome").size());
        store.saveLocal(root,"example_pack",d); eq("editor_reload:example_pack",store.poll()); passed++;
        store.receive("editor_access","true:7:0"); store.receive("editor_reloaded","example_pack:7");
        store.disconnect(); store.drain();
        eq(1.25f,new PackLoader(Set.of()).load(ROOT).quests().get("ex_welcome").size());
        eq(1.25f,store.getSnapshot().book().quests().get("ex_welcome").size());
        store.receive("snapshot","f:user=Other;"); store.receive("editor_access","true:0:0"); store.drain();
        store.saveLocal(root,"example_pack",data); store.disconnect(); store.drain();
        eq(1.25f,new PackLoader(Set.of()).load(ROOT).quests().get("ex_welcome").size()); passed++;
        for (String invalid:List.of("consume","action","window","amount")) {
            var invalidData=copy(data);
            var task=rows(find(find(invalidData,"chapters","getting_started"),"quests","ex_welcome"),"tasks").getFirst();
            if (invalid.equals("action")) task.put("type","FARM");
            task.put(invalid,switch (invalid) {case "consume" -> true; case "amount" -> 0; default -> "BAD";});
            try { store.validate("example_pack",invalidData); throw new AssertionError("Accepted invalid "+invalid); }
            catch (IllegalArgumentException expected) { }
        }
        passed++;
        for (String bad:List.of("table","count","rolls","window","markup","emergency")) {
            d=copy(data); var quest=find(find(d,"chapters","getting_started"),"quests","ex_welcome");
            switch (bad) {
                case "table" -> rows(d,"tables").getFirst().put("id","../x");
                case "count" -> rows(quest,"rewards").getFirst().put("count",1025);
                case "rolls" -> rows(d,"tables").getFirst().put("rolls",129);
                case "window" -> rows(quest,"tasks").getFirst().put("window","9-09");
                case "markup" -> lang(d,"EN").put((String)quest.get("descKey"),"[[quest:broken");
                case "emergency" -> rows(d,"emergency").getFirst().put("count",1025);
            }
            try { store.validate("example_pack",d); throw new AssertionError("Accepted invalid "+bad); }
            catch (IllegalArgumentException expected) { }
        }
        passed++;
    }

    private static void live() throws Exception {
        var store=new LiveProgressStore();
        store.reloadFromDisk(ROOT,Set.of());
        store.toggleCheck("ex_welcome","t_read_intro"); store.claimAll();
        eq(null,store.poll()); eq(false,store.active());
        store.receive("progress_delta","t:ex_welcome:t_read_intro=1"); store.drain();
        eq(AVAILABLE,store.getSnapshot().state("ex_welcome"));
        store.receive("snapshot",""); store.drain(); eq(true,store.active());
        store.toggleCheck("ex_welcome","t_read_intro"); store.claimAll();
        eq("submit_task:ex_welcome:t_read_intro",store.poll()); eq("claim_all",store.poll());
        eq(AVAILABLE,store.getSnapshot().state("ex_welcome")); passed++;
        var before=store.getSnapshot();
        var thread=new Thread(() -> {
            store.receive("progress_delta","t:ex_welcome:t_read_intro=1");
            store.receive("quest_completed","d:ex_welcome=1");
            store.receive("reward_claimed","c:ex_welcome:r0=1");
        });
        thread.start(); thread.join(); eq(before,store.getSnapshot()); store.drain();
        eq(AVAILABLE,before.state("ex_welcome")); eq(COMPLETE_UNCLAIMED,store.getSnapshot().state("ex_welcome"));
        eq(1,store.getSnapshot().toasts().size()); store.claim("ex_welcome");
        eq("claim_reward:ex_welcome:r1",store.poll()); eq(null,store.poll());
        store.receive("reward_claimed","c:ex_welcome:r1=1"); store.drain(); eq(CLAIMED,store.getSnapshot().state("ex_welcome"));
        store.receive("snapshot","d:ex_welcome=1;t:ex_tools:t0=1;d:ex_tools=1"); store.drain();
        eq(3,store.getSnapshot().claimable());
        var currentChapter=store.getSnapshot().book().chapters().getFirst();
        store.claimAll(currentChapter);
        var intent=store.poll(); eq(true,intent.startsWith("claim_chapter:"));
        eq(currentChapter.id(),store.getSnapshot().book().quests().get(intent.substring(14)).chapterId());
        eq(null,store.poll()); passed++;
        store.claimReward("ex_welcome","r1"); eq("claim_reward:ex_welcome:r1",store.poll()); eq(null,store.poll());
        store.claimReward("ex_tools","r_choice_tool"); eq(null,store.poll()); passed++;
        store.claim("ex_tools"); eq(null,store.poll()); store.choose("ex_tools","r_choice_tool",0); store.claim("ex_tools");
        eq("claim_reward:ex_tools:r_choice_tool:1",store.poll());
        store.reloadFromDisk(ROOT,Set.of()); store.claimReward("ex_tools","r_choice_tool");
        eq(null,store.poll()); eq(Map.of(),store.getSnapshot().choices()); passed++;
        var camera=new Camera(3,5,1.5f);
        store.pin("ex_welcome"); store.remember("getting_started",camera); store.reload();
        store.receive("snapshot","d:ex_welcome=1;"); store.drain();
        eq(List.of("ex_welcome"),store.getSnapshot().pinnedQuestIds());
        eq(camera,store.getSnapshot().cameras().get("getting_started"));
        store.search(Filter.READY,"ex_welcome");
        eq(List.of("ex_welcome"),store.getSnapshot().results());
        store.claimAll(); store.disconnect(); store.drain(); eq(null,store.poll());
        eq(Filter.ALL,store.getSnapshot().filter()); eq("",store.getSnapshot().query());
        eq(store.getSnapshot().visible(),Set.copyOf(store.getSnapshot().results())); passed++;
        eq(List.of(),store.getSnapshot().pinnedQuestIds()); eq(Map.of(),store.getSnapshot().cameras()); passed++;
        eq(false,store.active()); eq(AVAILABLE,store.getSnapshot().state("ex_welcome")); passed++;

        store.receive("reward_delivered","Base.Stale=1"); store.drain();
        eq(List.of(),store.getSnapshot().toasts());
        store.receive("snapshot","f:user=Alex;"); store.drain();
        var snapshot=store.getSnapshot();
        store.receive("reward_delivered","Base.Bandage=2;Base.Beans=1;invalid;Base.Bad=-4");
        store.receive("reward_delivered","Base.Beans=1;Custom.Key%3B%3D%25=1");
        store.drain();
        eq(List.of(),snapshot.toasts());
        eq(1,store.getSnapshot().toasts().size());
        var receipt=store.getSnapshot().toasts().getFirst();
        eq(Map.of("Base.Bandage",2,"Base.Beans",2,"Custom.Key;=%",1),receipt.delivered());
        eq(List.of("Base.Bandage","Base.Beans","Custom.Key;=%"),List.copyOf(receipt.delivered().keySet()));
        store.receive("snapshot","f:user=Alex;d:ex_welcome=1;"); store.drain();
        eq(List.of(receipt),store.getSnapshot().toasts());
        store.receive("snapshot","f:user=Robin;"); store.drain();
        eq(List.of(),store.getSnapshot().toasts()); passed++;
    }

    private static void progression() {
        var store=new LiveProgressStore();
        var book=store.reloadFromDisk(ROOT,Set.of()).book();
        var q=book.quests().get("triage");
        store.receive("snapshot","d:ex_welcome=1;"); store.drain();
        eq(1,store.getSnapshot().tasks(q).size());
        store.toggleCheck("triage","t1"); eq(null,store.poll());
        store.receive("progress_delta","t:triage:t0=1;"); store.drain();
        eq(2,store.getSnapshot().tasks(q).size());
        store.receive("quest_completed","d:triage=1;t:triage:t1=1;d:clean=1;"); store.drain();
        var s=store.getSnapshot(); eq(3,s.tasks(q).size()); eq(EXCLUDED,s.state("guard"));
        eq(AVAILABLE,s.state("night")); eq(3,s.counts().get("first_aid").total());
        store.toggleCheck("guard","t0"); store.claim("guard"); eq(null,store.poll());
        store.receive("snapshot","d:ex_welcome=1;d:triage=1;"); store.drain();
        eq(AVAILABLE,store.getSnapshot().state("guard")); passed++;
        store.receive("quest_completed","d:ex_water=1;d:ex_tools=1;d:ex_first_shelter=1;"); store.drain();
        var chapter=store.getSnapshot().toasts().stream().filter(Toast::chapter).findFirst().orElseThrow();
        store.receive("quest_completed","d:ex_route=1;"); store.drain();
        eq(List.of(chapter),store.getSnapshot().toasts().stream().filter(Toast::chapter).toList()); passed++;
        String base="f:user=Alex;d:ex_welcome=1;d:triage=1;d:clean=1;";
        store.receive("snapshot",base); store.drain();
        store.receive("quest_completed","d:night=1"); store.receive("reward_claimed","c:night:r0=1");
        store.receive("snapshot",base+"d:night=1;c:night:r0=1;u:0=night_watch;"); store.drain();
        eq(1L,store.getSnapshot().toasts().stream().filter(Toast::chapter).count());
        store.receive("snapshot",base+"d:night=1;c:night:r0=1;"); store.drain();
        eq(1L,store.getSnapshot().toasts().stream().filter(Toast::chapter).count()); passed++;
    }

    private static void teams() {
        var store=new LiveProgressStore();
        store.reloadFromDisk(ROOT,Set.of());
        store.action("team_create","Solo"); eq(null,store.poll());
        store.receive("snapshot","f:user=A;f:name=Camp%3B%25;f:owner=A;f:color=#abcdef;m:0=B;m:1=A;"
                +"i:t2=Other;f:title=Title: Scout;u:0=Title: Scout;r:signal=9;e:example_pack:pencil=12;");
        store.drain(); var original=store.getSnapshot(); var profile=original.profile();
        eq("A",profile.user()); eq("Camp;%",profile.name()); eq("A",profile.owner()); eq("#abcdef",profile.color());
        eq(List.of("A","B"),profile.members()); eq(Map.of("t2","Other"),profile.invites());
        eq("Title: Scout",profile.title()); eq(List.of(profile.title()),profile.titles());
        eq("Title: Night watch",original.book().title("night_watch","EN"));
        eq("Title: Scout",original.book().title(profile.title(),"EN"));
        long due=original.deadlines().get("r:signal");
        eq(1,original.remaining("r:signal",due-1)); eq(0,original.remaining("r:signal",due));
        eq(3,original.remaining("e:example_pack:pencil",due));
        store.remember("first",new Camera(0,0,1)); eq(profile,store.getSnapshot().profile()); passed++;
        for (String action:List.of("team_invite:B","team_kick:B","team_rename:Base: A","team_color:#aabbcc",
                "team_invite_safehouse:","team_leave:","team_accept:t2","team_decline:t2","select_title:Title: Scout",
                "claim_emergency_item:example_pack:pencil")) {
            int colon=action.indexOf(':'); store.action(action.substring(0,colon),action.substring(colon+1)); eq(action,store.poll());
        }
        store.receive("progress_delta","e:example_pack:pencil=0"); store.drain();
        eq(false,store.getSnapshot().deadlines().containsKey("e:example_pack:pencil"));
        store.receive("snapshot","f:user=B;"); store.drain(); eq(List.of(),store.getSnapshot().profile().members());
        eq("Camp;%",original.profile().name()); eq(2,original.deadlines().size());
        store.receive("snapshot","f:user=B;i:t1=Base%3B%25;j:t1=A;o:0=A;"); store.drain();
        eq(List.of("A"),store.getSnapshot().profile().onlinePlayers());
        eq("A",store.getSnapshot().toasts().getFirst().inviter());
        store.receive("online_players","D;A%3BB"); store.drain();
        eq(List.of("A;B","D"),store.getSnapshot().profile().onlinePlayers());
        store.receive("snapshot","f:user=B;f:owner=A;m:0=A;m:0=B;"); store.drain();
        eq(List.of(),store.getSnapshot().toasts());
        store.receive("quest_completed","d:ex_welcome=1"); store.drain();
        eq(true,store.getSnapshot().toasts().getFirst().team()); eq(2,store.getSnapshot().claimable());
        store.receive("quest_completed","d:triage=1"); store.drain();
        int gifts=store.getSnapshot().claimable();
        store.receive("progress_delta","t:triage:spare=1"); store.drain();
        store.receive("team_optional","triage:spare"); store.drain();
        eq(true,store.getSnapshot().toasts().getLast().optional()); eq(gifts+1,store.getSnapshot().claimable());
        eq(true,store.getSnapshot().bonusReady(store.getSnapshot().toasts().getLast()));
        store.receive("reward_claimed","c:triage:aid_xp=1"); store.drain();
        eq(false,store.getSnapshot().bonusReady(store.getSnapshot().toasts().getLast()));
        store.receive("reward_claimed","c:triage:shared=1"); store.receive("progress_delta","r:triage=1");
        store.receive("quest_reset","triage"); store.drain();
        eq(AVAILABLE,store.getSnapshot().state("triage")); eq(false,store.getSnapshot().progress().containsKey("triage:spare"));
        eq(false,store.getSnapshot().claimedRewards().contains("triage:shared")); eq(Map.of(),store.getSnapshot().deadlines()); passed++;
        // A directly completed parent still counts when its own repeatable prerequisite resets.
        store.receive("snapshot","d:ex_tools=1;"); store.drain();
        eq(AVAILABLE,store.getSnapshot().state("roadkit")); passed++;
        store.disconnect(); store.drain(); eq("",store.getSnapshot().profile().user()); passed++;
    }

    @SuppressWarnings("unchecked")
    private static void polish() throws Exception {
        var settings=new ClientPrefs(); settings.notificationStyle="chat";
        eq("toast",settings.notifications(false)); eq("chat",settings.notifications(true));
        settings.notificationStyle="off"; eq("off",settings.notifications(false)); passed++;
        var input=new Navigation.Escape(); input.consume();
        eq(false,input.swallow(false)); eq(true,input.swallow(true)); input.released();
        eq(true,input.swallow(true)); eq(false,input.swallow(false));
        eq(false,input.swallow(true)); passed++;
        eq(true,Navigation.canTake(true,0,0,0)); eq(false,Navigation.canTake(true,-1,0,1));
        eq(false,Navigation.canTake(true,0,6,5)); eq(false,Navigation.canTake(false,0,0,0)); passed++;
        var book=new PackLoader(Set.of()).load(MOD);
        var labels=new HashSet<String>(); var choices=new ArrayList<TaskSpec>();
        for (String action:List.of("PET","SHEAR","KILL","MILK","FEED","BUTCHER")) {
            var task=new TaskSpec(action,TaskType.ANIMAL,"","","",1,false,true,List.of(),Map.of("action",action));
            choices.add(task); labels.add(ItemInspection.title(task,book,k->book.optional(k,"EN"),id->id,""));
        }
        eq(6,labels.size()); eq(true,ItemInspection.anyOne(choices));
        for (var type:List.of(TaskType.CRAFT,TaskType.BUILD,TaskType.LOOT,TaskType.READ,TaskType.EAT)) {
            boolean recipe=type==TaskType.CRAFT || type==TaskType.BUILD;
            var task=new TaskSpec("timed",type,"","","",1,false,false,List.of(),Map.of("item","Base.Apple","window","20-4"));
            String caption=ItemInspection.title(task,book,k->book.optional(k,"EN"),id->"Apple",recipe?"Recipe":"");
            eq(true,caption.contains("20:00–4:00") && caption.contains(recipe?"Recipe":"Apple"));
        } passed++;
        for (var type:List.of(TaskType.FARM,TaskType.HARVEST,TaskType.DRIVE,TaskType.STAGE)) {
            var params=new HashMap<String,Object>();
            if (type==TaskType.FARM) params.put("action","WATER");
            String filter=switch(type) {case DRIVE -> "Base.Car"; case STAGE -> "autumn"; default -> "Tomato";};
            params.put(type==TaskType.STAGE?"stage":"target",filter);
            var task=new TaskSpec("filtered",type,"","","",1,false,false,List.of(),params);
            String caption=ItemInspection.title(task,book,k->book.optional(k,"EN"),id->id,"");
            eq(true,caption.contains(filter));
        } passed++;
        choices.add(new TaskSpec("required",TaskType.CHECKMARK,"","","",1,false,false,List.of(),Map.of()));
        eq(false,ItemInspection.anyOne(choices)); passed++;
        var arrows=new Book(MOD,book.theme(),List.of(),List.of(),List.of(),Map.of(),Map.of(),Map.of(),
                Map.of("EN",Map.of("route","Menu \u2192 Options")),Map.of(),0,List.of());
        eq("Menu > Options",arrows.tr("route","EN")); passed++;
        var prefs=new ClientPrefs();
        eq("AUTO",prefs.lang); eq("FR",prefs.language("FR")); eq("EN",prefs.language("../DE"));
        eq(true,prefs.canOpen(false)); eq("MainMenuPreview",ClientPrefs.notice(false,false,false,false));
        eq("LocalSyncMissing",ClientPrefs.notice(true,false,false,false)); eq("ServerMissing",ClientPrefs.notice(true,true,false,false));
        prefs.allowInMainMenu=false; prefs.lang="PTBR";
        Path file=ROOT.resolve("prefs.json"); prefs.save(file); prefs=ClientPrefs.load(file);
        eq(false,prefs.canOpen(false)); eq(true,prefs.canOpen(true)); eq("PTBR",prefs.language("RU")); passed++;
        var live=new LiveProgressStore(); live.reloadFromDisk(ROOT,Set.of());
        live.receive("snapshot","f:user=Test;"); live.receive("editor_access","true:0:0"); live.drain();
        eq(true,live.canEdit()); live.mainMenu(true); eq(false,live.active()); eq(false,live.canEdit());
        live.action("claim_all",""); eq(null,live.poll()); live.mainMenu(false); eq(false,live.canEdit()); passed++;
        live.drain(); live.receive("admin_snapshot","f:user=Old;"); live.receive("editor_access","true:0:0");
        live.mainMenu(true); live.drain(); live.mainMenu(false); eq(false,live.canEdit()); eq(false,live.active()); passed++;
        eq(new ItemInspection.Rect(10,31,44,22),ItemInspection.icon(6,16,52,44,2));
        eq(new ItemInspection.Rect(21,20,22,44),ItemInspection.icon(6,16,52,44,.5f));
        eq("",ItemInspection.stack(1)); eq("2",ItemInspection.stack(2)); eq("42",ItemInspection.stack(42));
        eq(614f,ItemInspection.anchor(600,392,1920)); eq(1394f,ItemInspection.anchor(1800,392,1920)); passed++;
        eq(false,ItemInspection.details(false,false,false)); eq(true,ItemInspection.details(true,false,false));
        eq(true,ItemInspection.details(false,true,false)); eq(true,ItemInspection.details(false,false,true));
        eq(.2f,ItemInspection.weight(4,100)); eq(1f,ItemInspection.weight(100,100));
        for (String part:List.of("CannedFood","Dishes","Pots"))
            eq("Kitchen · "+part,new LootSpotInfo("Kitchen"+part,1).location(k->k)); passed++;
        var session=new EditSession(PackLoader.document(ROOT.resolve("media/data/packs/example_pack")));
        var d=session.draft();
        for (String bad:List.of("../FR","F","fr","PL.json","ABCDEFG","EN","A/B","AA\n","AUTO")) {
            try { addLanguage(d,bad); throw new AssertionError(bad); } catch (IllegalArgumentException expected) { }
        }
        addLanguage(d,"FR"); addLanguage(d,"DE"); lang(d,"DE").put("local","Deutsch");
        lang(d,"EN").put("local","English"); lang(d,"DE").put("only","Straße");
        session.apply(d); var json=session.wireJson(); eq(true,session.undo()); eq(false,session.draft().containsKey("FR"));
        eq(true,session.redo()); eq(json,session.wireJson());
        var root=Files.createDirectories(ROOT.resolve("roundtrip"));
        PackWriter.save(root,"example_pack",session.draft());
        eq(json,new EditSession(PackLoader.document(root.resolve("example_pack"))).wireJson()); passed++;
        var extra=root.resolve("example_pack/lang/PL.json"); Files.writeString(extra,"{}");
        PackWriter.save(root,"example_pack",session.draft()); eq(true,Files.exists(extra));
        PackWriter.export(root,"example_pack",session.draft());
        var copy=root.resolve("KnoxQuest/exports/example_pack");
        Files.writeString(copy.resolve("lang/PL.json"),"{}");
        eq(true,session.undo()); PackWriter.export(root,"example_pack",new EditSession(session.draft()).draft());
        eq(List.of("EN","PL","RU"),languages(PackLoader.document(copy)));
        eq("{}",Files.readString(copy.resolve("lang/PL.json")));
        eq(true,Files.isRegularFile(copy.resolve("lang/DE.json.bak")));
        eq(true,session.redo()); passed++;
        var bad=session.draft(); bad.put("../FR",Map.of());
        try { PackWriter.save(root,"example_pack",bad); throw new AssertionError("Invalid filename accepted"); }
        catch (IllegalArgumentException expected) { eq(false,Files.exists(root.resolve("example_pack/FR.json"))); }
        passed++;
        var fr=Files.createDirectories(ROOT.resolve("media/lua/shared/Translate/FR")).resolve("IG_UI.json");
        Files.writeString(fr,"{\"hello\":\"Bonjour\"}");
        var b=new PackLoader(Set.of()).load(ROOT,Map.of("example_pack",d));
        eq("English",b.tr("example_pack:local","FR")); eq("Straße",b.tr("example_pack:only","FR"));
        eq("hello2",b.tr("hello2","FR")); eq("Bonjour",b.tr("hello","FR"));
        ((Map<String,Object>)d.get("pack")).put("defaultLanguage","DE");
        b=new PackLoader(Set.of()).load(ROOT,Map.of("example_pack",d));
        eq("Deutsch",b.tr("example_pack:local","FR")); eq("English",b.tr("example_pack:local","EN"));
        Files.delete(fr); passed++;
        var q=find(find(d,"chapters","getting_started"),"quests","ex_welcome");
        q.put("rewards",List.of(Map.of("type","XP","id","xp","amount",30,"count",2,"perk","Doctor"),
                Map.of("type","ITEM","id","pencil","amount",10,"item","Base.Pencil")));
        var rewards=new PackLoader(Set.of()).load(ROOT,Map.of("example_pack",d)).quests().get("ex_welcome").rewards();
        eq(30,rewards.getFirst().count()); eq(1,rewards.getLast().count()); passed++;
        var ch=find(d,"chapters","getting_started");
        generate(d,ch,Map.of("Base.Pencil","Pencil"),0,0);
        String title=(String)rows(ch,"quests").getLast().get("titleKey");
        eq("Pencil",lang(d,"DE").get(title)); eq(false,lang(d,"FR").containsKey(title)); passed++;
    }

    private static void prefs() throws Exception {
        Path dir=Files.createTempDirectory("kq-prefs");
        Path file=dir.resolve("prefs.json");
        try {
            eq("ftb_tactile",ClientPrefs.load(file).themePreset);
            eq("bezier",ClientPrefs.load(file).edgeStyle);
            eq("hover",ClientPrefs.load(file).showLabelsMode);
            eq("F9",ClientPrefs.load(file).toggleKey);
            Files.writeString(file,"{\"toggleKey\":\"A\",\"lang\":\"RU\"}");
            eq("ftb_tactile",ClientPrefs.load(file).themePreset);
            eq("bezier",ClientPrefs.load(file).edgeStyle);
            eq(false,ClientPrefs.load(file).hideVanilla);
            eq("F9",ClientPrefs.load(file).toggleKey); eq("RU",ClientPrefs.load(file).lang);
            var defaults=new ClientPrefs(); defaults.themePreset="field_manual"; defaults.edgeStyle="straight";
            eq("field_manual",ClientPrefs.load(file,defaults).themePreset); eq("straight",ClientPrefs.load(file,defaults).edgeStyle);
            for (String key:List.of("F9","K","J","F8","Home")) {
                var keys=new ClientPrefs(); keys.toggleKey=key; keys.showReplacedPacks=keys.hideVanilla=true; keys.save(file);
                eq(true,ClientPrefs.load(file).hideVanilla);
                eq(key,ClientPrefs.load(file).toggleKey); eq(true,ClientPrefs.load(file).showReplacedPacks);
            }
            passed++;
            Files.writeString(file,"{\"edgeStyle\":\"chevron\",\"showLabelsMode\":\"auto\",\"canvasPattern\":\"tile\",\"canvasOpacity\":0.86}");
            var canvas=ClientPrefs.load(file);
            eq("auto",canvas.showLabelsMode); eq("chevron",canvas.edgeStyle); canvas.save(file);
            eq("tile",ClientPrefs.load(file).canvasPattern); eq(.86f,ClientPrefs.load(file).canvasOpacity); passed++;
            canvas.notificationStyle="chat"; canvas.pinnedHudMode="titles_only"; canvas.pinnedHudScale=1.4f;
            canvas.suppressAllAutoclaim=canvas.pauseInSingleplayer=true; canvas.save(file);
            var read=ClientPrefs.load(file); eq("chat",read.notificationStyle); eq("titles_only",read.pinnedHudMode);
            eq(1.4f,read.pinnedHudScale); eq(true,read.pauseInSingleplayer && read.suppressAllAutoclaim);
            Files.writeString(file,"{\"canvasOpacity\":0,\"pinnedHudScale\":90}");
            eq(.65f,ClientPrefs.load(file).canvasOpacity); eq(1.4f,ClientPrefs.load(file).pinnedHudScale); passed++;
            for (String preset:ClientPrefs.THEMES) {
                Files.writeString(file,"{\"themePreset\":\""+preset+"\"}");
                var saved=ClientPrefs.load(file);
                eq(preset,saved.themePreset); eq(preset.equals("ftb_tactile")?"bezier":"orthogonal",saved.edgeStyle);
                saved.edgeStyle="bezier"; saved.save(file);
                eq(preset,ClientPrefs.load(file).themePreset); eq("bezier",ClientPrefs.load(file).edgeStyle);
            }
            passed++;
            for (String legacy:List.of("ftb_classic","knox_atlas","blueprint")) {
                Files.writeString(file,"{\"themePreset\":\""+legacy+"\",\"edgeStyle\":\"bezier\",\"lang\":\"RU\",\"sidebarPinned\":false}");
                var migrated=ClientPrefs.load(file);
                eq(legacy.equals("blueprint")?"tactical_slate":"knox_native",migrated.themePreset);
                eq(legacy.equals("ftb_classic")?"orthogonal":"bezier",migrated.edgeStyle);
                eq("RU",migrated.lang); eq(false,migrated.sidebarPinned);
                migrated.save(file); eq(migrated.themePreset,ClientPrefs.load(file).themePreset);
                eq(migrated.edgeStyle,ClientPrefs.load(file).edgeStyle);
            }
            passed++;
            Files.writeString(file,"{\"x\":0.25,\"y\":0.75,\"enabled\":false}");
            var prefs=ClientPrefs.load(file);
            eq(5,prefs.autoPinLimit); eq(.25f,prefs.x); eq(false,prefs.hudVisible());
            prefs.collapsedGroups.add("basics"); prefs.themePreset="field_manual"; prefs.uiScale=1.25f;
            prefs.sidebarPinned=false; prefs.showLabelsMode="hover"; prefs.edgeStyle="straight";
            prefs.reducedMotion=true; prefs.lang="RU"; prefs.autoPinLimit=3;
            prefs.save(file); var loaded=ClientPrefs.load(file);
            eq("field_manual",loaded.themePreset); eq(1.25f,loaded.uiScale); eq(false,loaded.sidebarPinned);
            eq(Set.of("basics"),loaded.collapsedGroups); eq("hover",loaded.showLabelsMode); eq("straight",loaded.edgeStyle);
            eq(true,loaded.reducedMotion); eq("RU",loaded.lang); eq(3,loaded.autoPinLimit); eq(.75f,loaded.y);
            eq(false,loaded.hudVisible()); passed++;
            Files.writeString(file,"{\"x\":-2,\"y\":0,\"enabled\":false}");
            eq(.98f,ClientPrefs.load(file).x);
            Files.writeString(file,"{\"uiScale\":0}"); eq(1f,ClientPrefs.load(file).uiScale);
            Files.writeString(file,"{"); eq(5,ClientPrefs.load(file).autoPinLimit); passed++;
        } finally { Files.deleteIfExists(file); Files.delete(dir); }
    }

    private static void navigation() {
        var history=new Navigation();
        history.visit("a",null); history.visit("a","q"); history.visit("b","r"); history.visit("b","r");
        eq("q",history.goBack().quest()); eq(null,history.goBack().quest()); eq(false,history.canBack());
        eq("q",history.goForward().quest()); history.visit("b",null); eq(false,history.canForward()); passed++;
        var spans=Markup.parse("**Bold**{#112233}ink{}\n[[quest:ex_water|Water reserve]]");
        eq(true,spans.getFirst().bold()); eq(0xff332211,spans.get(1).color()); eq("\n",spans.get(2).text());
        eq("ex_water",spans.getLast().quest()); eq("Water reserve",spans.getLast().text());
        eq("[[quest:bad",Markup.parse("[[quest:bad").getFirst().text()); passed++;
        eq(true,GraphCamera.canPan(false,false)); eq(false,GraphCamera.canPan(true,false));
        eq(false,GraphCamera.canPan(false,true)); eq(108f,GraphCamera.WORLD_UNIT_PX); passed++;
        eq(1f,NodeShape.rim("diamond",1,0,40));
        float diagonal=(float)Math.sqrt(.5);
        eq(true,NodeShape.rim("rsquare",diagonal,diagonal,40)>1.39f);
        eq(true,NodeShape.rim("diamond",diagonal,diagonal,40)<.71f);
        eq(true,Math.abs(NodeShape.rim("hexagon",1,0,40)-.866f)<.001f);
        eq(true,NodeShape.rim("heart",0,-1,40)<.6f); eq(true,NodeShape.rim("gear",1,0,40)>.79f); passed++;
        for (String shape:QuestModel.SHAPES) for (int angle=0;angle<360;angle++) {
            double a=Math.toRadians(angle);
            float rim=NodeShape.rim(shape,(float)Math.cos(a),(float)Math.sin(a),40);
            eq(true,rim>.35f && rim<1.42f);
        }
        passed++;
    }

    private static double luminance(int abgr) {
        double result=.05;
        for (double weight:new double[]{.2126,.7152,.0722}) {
            double c=(abgr&255)/255.; abgr>>>=8;
            result+=weight*(c<=.04045?c/12.92:Math.pow((c+.055)/1.055,2.4));
        }
        return result;
    }

    private static void showcase() {
        var store=new SnapshotStore(); var s=store.reloadFromDisk(ROOT,Set.of()); eq(List.of(),s.errors());
        var book=s.book(); var theme=book.theme();
        var first=book.chapters().getFirst();
        eq("ex_welcome",first.autofocusQuestId()); eq(2f,book.quests().get(first.autofocusQuestId()).scale());
        eq(true,first.canvasLabels().size()>=2); eq(.68f,book.quests().get("ex_tools").iconScale());
        var framed=new GraphCamera();
        framed.approach(GraphCamera.fit(first.nodes(),first.zones(),first.canvasLabels(),l->200,800,614),1);
        eq(true,framed.worldToScreenY(first.canvasLabels().getFirst().y(),307)>30);
        eq(true,first.edges().stream().anyMatch(e -> e.to().quest().hideDependencyLines())); passed++;
        eq(List.of("ftb_tactile","knox_native","field_manual","tactical_slate"),ClientPrefs.THEMES);
        eq("ftb_tactile",theme.themePreset()); eq("bezier",theme.edgeStyle());
        eq(theme.presets().get("ftb_tactile"),theme.palette());
        eq("FiraSans-Regular.ttf",theme.fonts().get("ftb_tactile").body());
        eq(0xff3b3632,theme.color("iconWellBg"));
        eq("Obsidian",book.tr("IGUI_KnoxQuest_knox_native","EN"));
        eq("\u041e\u0431\u0441\u0438\u0434\u0438\u0430\u043d",book.tr("IGUI_KnoxQuest_knox_native","RU")); passed++;
        eq(4,theme.presets().values().stream().map(p -> p.get("canvas_bg")).distinct().toList().size()); passed++;
        for (var p:theme.presets().values()) {
            eq(p.get("accent_primary"),p.get("state_claimable"));
            for (String surface:List.of("panel_elevated","canvas_bg","panel_bg")) {
                int bg=p.get(surface);
                for (int color:List.of(bg,0xff808080,0xff001111,0xffeeeeff,first.titleColor(),book.groups().getFirst().titleColor())) {
                    int adapted=QuestModel.readable(color,bg);
                    double ratio=luminance(adapted)/luminance(bg);
                    eq(true,Math.max(ratio,1/ratio)>=4.5);
                }
            }
            for (String key:List.of("edge_locked","edge_unlocked","edge_completed","dependencyRequiresColor","dependencyRequiredForColor")) {
                double ratio=luminance(p.get(key))/luminance(p.get("canvas_bg"));
                eq(true,Math.max(ratio,1/ratio)>=3);
                for (float opacity:List.of(.65f,.75f,.86f,1f)) {
                    int bg=p.get("canvas_bg");
                    int edge=QuestModel.canvasEdge(p.get(key),bg,opacity,p.get("border_strong"));
                    for (int world:List.of(0,255)) for (int pattern:List.of(0,27,40)) {
                        int surface=0xff000000;
                        for (int shift=0;shift<24;shift+=8) {
                            int channel=Math.round((bg>>shift&255)*opacity+world*(1-opacity));
                            int grid=p.get("border_strong")>>shift&255;
                            for (int i=0;i<2;i++) channel=Math.round(channel+(grid-channel)*pattern/255f);
                            surface|=channel<<shift;
                        }
                        ratio=luminance(edge)/luminance(surface);
                        if (Math.max(ratio,1/ratio)<3) throw new AssertionError(key+" opacity="+opacity+" pattern="+pattern);
                    }
                }
            }
            for (int color:p.values()) eq(255,color>>>24);
            double bar=luminance(p.get("text_secondary"))/luminance(p.get("border_subtle"));
            eq(true,Math.max(bar,1/bar)>=3);
            eq(true,p.containsKey("iconWellBg") && !p.get("slot_bg").equals(p.get("iconWellBg")));
            for (String bg:List.of("canvas_bg","panel_bg","panel_elevated","slot_bg","iconWellBg"))
                for (String key:List.of("text_primary","text_secondary","text_muted","accent_primary","state_locked",
                        "state_completed","state_available","state_in_progress","border_strong")) {
                    double ratio=luminance(p.get(key))/luminance(p.get(bg));
                    if (Math.max(ratio,1/ratio)<(key.equals("border_strong")?3:4.5)) throw new AssertionError(key+" vs "+bg);
                }
        }
        passed++;
        eq("Base.Pencil",book.emergency().getFirst().item()); eq(3600,book.emergency().getFirst().cooldownSeconds());
        var daily=book.quests().get("signal"); eq("daily",daily.schedule()); eq(86400,daily.cooldownSeconds());
        var zone=book.chapters().getLast().zones().getLast(); eq(false,s.shown(zone)); eq(false,s.visible().contains("visit"));
        store.toggleCheck("ex_welcome","t_read_intro"); store.smartPin(book.chapters().getFirst(),1);
        store.smartPin(book.chapters().getFirst(),1); eq(1,store.getSnapshot().pinnedQuestIds().size());
        store.smartPin(book.chapters().getFirst(),5); eq(Set.of("ex_water","ex_tools"),Set.copyOf(store.getSnapshot().pinnedQuestIds())); passed++;
        store.preview("ex_tools"); store.preview("roadkit"); eq(true,store.getSnapshot().shown(zone));
        store.search(Filter.REPEATABLE,""); eq(true,store.getSnapshot().results().contains("signal")); passed++;
        Quest q=book.quests().get("triage"); store.toggleCheck(q.id(),"t0"); store.toggleCheck(q.id(),"t1");
        eq(COMPLETE_UNCLAIMED,store.getSnapshot().state(q.id())); eq(1,store.getSnapshot().rewards(q).size());
        store.toggleCheck(q.id(),"spare"); eq(2,store.getSnapshot().rewards(q).size());
        eq(RewardType.XP,q.tasks().getLast().bonusRewards().getFirst().type()); passed++;
        var nodes=new ArrayList<Node>(); var edges=new ArrayList<Edge>();
        for (int i=0;i<625;i++) {
            Node n=new Node(q,2*(i%25),2*(i/25),false); nodes.add(n);
            if (i%25>0) edges.add(new Edge(nodes.get(i-1),n));
            if (i>=25) edges.add(new Edge(nodes.get(i-25),n));
        }
        eq(1200,edges.size()); var camera=new GraphCamera();
        camera.approach(GraphCamera.fit(nodes,List.of(),List.of(),l->0,1060,620),1);
        eq(true,GraphCamera.compact(theme.baseNodeSizePx()*.5f*q.scale()*camera.getZoom())); eq(false,GraphCamera.compact(12));
        for (var n:nodes) eq(true,GraphCamera.isNodeVisible(camera.worldToScreenX(n.x(),530),camera.worldToScreenY(n.y(),310),0,0,0,1060,620));
        passed++;
    }

    private static void camera() {
        GraphCamera c = new GraphCamera();
        c.reset(2, 0); eq(500f, c.worldToScreenX(2, 500)); eq(300f, c.worldToScreenY(0, 300));
        float x = c.screenToWorldX(640, 500), y = c.screenToWorldY(210, 300);
        c.zoomAtCursor(3, 640, 210, 500, 300);
        eq(true, Math.abs(x - c.screenToWorldX(640, 500)) < .001 && Math.abs(y - c.screenToWorldY(210, 300)) < .001);
        c.zoomAtCursor(100, 640, 210, 500, 300); eq(GraphCamera.MAX_ZOOM, c.getZoom());
        c.zoomAtCursor(-100, 640, 210, 500, 300); eq(GraphCamera.MIN_ZOOM, c.getZoom());
        c.approach(new Camera(0,0,.1f),1);
        c.zoomAtCursor(1,500,300,500,300); eq(true, Math.abs(.114f-c.getZoom()) < .0001);
        eq(true, GraphCamera.isNodeVisible(100, 100, 24, 0, 0, 400, 300));
        eq(false, GraphCamera.isNodeVisible(-50, 100, 24, 0, 0, 400, 300)); passed++;
    }

    private static void example() {
        SnapshotStore store = new SnapshotStore();
        var s = store.reloadFromDisk(ROOT, Set.of());
        eq(List.of(), s.errors()); eq(1L, s.revision()); eq(22, s.book().quests().size());
        eq(3,s.book().groups().size()); eq(5,s.book().chapters().size());
        var shapes=new HashSet<String>();
        for (var q : s.book().quests().values()) shapes.add(q.shape());
        eq(QuestModel.SHAPES,shapes);
        eq(true,s.book().chapters().stream().allMatch(c -> !c.zones().isEmpty()));
        eq(true,s.book().chapters().stream().flatMap(c -> c.nodes().stream()).anyMatch(Node::link));
        eq(true,s.book().depth()>=3); passed++;
        eq("example_pack", s.book().packs().getFirst().id());
        eq(true, s.book().strings().get("RU").containsKey("example_pack:IGUI_KnoxQuest_Example_Q_Welcome_Title"));
        eq(Set.of("ex_welcome","ex_water","ex_first_shelter"),s.book().chain("ex_water"));
        store.search(Filter.ALL,"ex_first_shelter"); eq("ex_first_shelter",store.getSnapshot().results().getFirst());
        store.search(Filter.ALL,"#combat"); eq(List.of("guard"),store.getSnapshot().results());
        store.search(Filter.ALL,"taps run dry"); eq("ex_water",store.getSnapshot().results().getFirst()); passed++;
        store.search(Filter.ALL,"scrwdr"); eq(List.of("ex_tools","storehouse"), store.getSnapshot().results());
        store.search(Filter.ALL,"kit"); eq("triage",store.getSnapshot().results().getFirst());
        store.search(Filter.READY,""); eq(List.of(), store.getSnapshot().results());
        store.remember("getting_started",new Camera(4,5,2));
        eq(2f,store.getSnapshot().cameras().get("getting_started").zoom());
        eq(true,s.cameras().isEmpty()); passed++;
        eq(2L, store.reloadFromDisk(ROOT, Set.of()).revision());
        eq(AVAILABLE, s.state("ex_welcome")); eq(LOCKED, s.state("ex_water"));
        store.toggleCheck("ex_welcome", "t_read_intro");
        eq("ex_welcome",store.getSnapshot().toasts().getFirst().questId());
        eq(true,store.getSnapshot().toasts().getFirst().ready());
        eq(List.of("ex_welcome"), store.getSnapshot().results());
        eq(COMPLETE_UNCLAIMED, store.getSnapshot().state("ex_welcome")); eq(AVAILABLE, s.state("ex_welcome"));
        store.claim("ex_welcome"); eq(CLAIMED, store.getSnapshot().state("ex_welcome"));
        store.preview("ex_water"); eq(LOCKED, store.getSnapshot().state("ex_first_shelter"));
        store.preview("ex_tools"); eq(AVAILABLE, store.getSnapshot().state("ex_first_shelter"));
        store.claimAll(); eq(CLAIMED, store.getSnapshot().state("ex_water"));
        store.choose("ex_tools", "r_choice_tool", 99); store.claim("ex_tools");
        eq(COMPLETE_UNCLAIMED, store.getSnapshot().state("ex_tools"));
        store.choose("ex_tools", "r_choice_tool", 1); store.claim("ex_tools");
        eq(CLAIMED, store.getSnapshot().state("ex_tools")); passed++;
    }

    private static void packs() throws Exception {
        Path root = Files.createTempDirectory("kq-test");
        try {
            Path data = Files.createDirectories(root.resolve("media/data/packs"));
            for (String file : List.of("media/data/theme.json", "media/lua/shared/Translate/EN/IG_UI.json", "media/lua/shared/Translate/RU/IG_UI.json")) {
                Files.createDirectories(root.resolve(file).getParent()); Files.copy(ROOT.resolve(file), root.resolve(file));
            }
            for (String id : List.of("a", "b")) {
                Path pack = data.resolve(id);
                Files.createDirectories(pack.resolve("chapters"));
                Files.writeString(pack.resolve("pack.json"), """
                        {"id":"%s","nameKey":"k","author":"test","version":"1","priority":%d,"requiresMods":%s}
                        """.formatted(id, id.equals("b") ? 5 : 1, id.equals("b") ? "[\"Extra\"]" : "[]"));
                Files.writeString(pack.resolve("chapter_groups.json"), """
                        {"groups":[{"id":"%s","titleKey":"k","order":1,"icon":"Base.Hammer"}]}
                        """.formatted(id));
                Files.writeString(pack.resolve("chapters/first.json"), """
                        {"id":"%1$s","groupId":"%1$s","titleKey":"k","icon":"Base.Hammer","order":1,
                        "zones":[{"id":"z","labelKey":"k","x":-1,"y":0,"w":4,"h":2,"tintHex":"#ABCDEF"}],
                        "quests":[{"id":"%1$s","titleKey":"k","descKey":"k","icon":"Base.Hammer","x":0,"y":1,
                        "tasks":[{"id":"t","type":"CHECKMARK"},{"id":"u","type":"CHECKMARK"}],"autoClaim":true}]}
                        """.formatted(id));
            }
            Path extra = data.resolve("a/chapters/second.json");
            String fixture = """
                    {"id":"c","groupId":"a","titleKey":"k","order":2,"icon":"Base.Hammer",
                     "quest_links":[{"questId":"a","x":-2,"y":0}],"quests":[%s]}
                    """.formatted(String.join(",", List.of(q("d", "", "\"optional\":true"),
                    q("any", "\"a\",\"d\"", "\"dependencyMode\":\"one\""),
                    q("two", "\"a\",\"d\"", "\"dependencyMode\":\"one\",\"minRequiredDependencies\":2"),
                    q("all", "\"a\",\"d\"", "\"dependencyMode\":\"all\""),
                    q("mod", "", "\"requiresMods\":[\"Extra\"]"), q("child", "\"mod\"", "\"optional\":true"))));
            Files.writeString(extra, fixture);
            var store = new SnapshotStore();
            var s = store.reloadFromDisk(root, Set.of());
            eq(List.of(), s.errors()); eq(1, s.book().packs().size()); eq(5, s.book().quests().size());
            eq(4f, s.book().chapters().getFirst().zones().getFirst().w());
            Path first=data.resolve("a/chapters/first.json");
            String original=Files.readString(first);
            Files.writeString(extra,fixture.replace("\"groupId\":\"a\"", "\"groupId\":\"a\",\"hideUntilUnlocked\":true")
                    .replace("\"dependencies\":[],\"optional\":true","\"dependencies\":[\"a\"],\"optional\":true"));
            var hidden=store.reloadFromDisk(root,Set.of());
            eq(Set.of("a"),hidden.visible()); eq(List.of(),hidden.wingIds(hidden.book().quests().get("a"),1));
            Files.writeString(first,original.replace("\"autoClaim\":true","\"autoClaim\":true,\"maxCompletableDependents\":1,\"hideExcludedDependents\":true"));
            Files.writeString(extra,fixture); var capped=new LiveProgressStore(); capped.reloadFromDisk(root,Set.of());
            capped.receive("snapshot","d:a=1;d:any=1;"); capped.drain();
            eq(EXCLUDED,capped.getSnapshot().state("all")); eq(false,capped.getSnapshot().visible().contains("all"));
            eq(List.of("any"),capped.getSnapshot().wingIds(capped.getSnapshot().book().quests().get("a"),1));
            Files.writeString(first,Files.readString(first).replace("\"hideExcludedDependents\":true","\"hideExcludedDependents\":false"));
            Files.writeString(extra,fixture.replace("\"dependencyMode\":\"all\"","\"dependencyMode\":\"all\",\"hideUntilDepsComplete\":true"));
            var masked=capped.reloadFromDisk(root,Set.of());
            eq(EXCLUDED,masked.state("all")); eq(false,masked.visible().contains("all"));
            capped.receive("quest_completed","d:d=1"); capped.drain(); eq(true,capped.getSnapshot().visible().contains("all")); passed++;
            Files.writeString(first,original);
            Files.writeString(extra,fixture); passed++;
            Files.writeString(first,original.replace("\"x\":0,\"y\":1,",""));
            var log=new java.io.ByteArrayOutputStream(); var err=System.err;
            try (var capture=new java.io.PrintStream(log)) {
                System.setErr(capture); eq(List.of(),store.reloadFromDisk(root,Set.of()).errors());
            } finally { System.setErr(err); }
            eq(true,log.toString().contains("explicit zones with automatic x/y"));
            Files.writeString(first,original);
            passed++;
            var chapter = s.book().chapters().getLast();
            eq(3, s.counts().get("c").total()); eq(5, chapter.nodes().size());
            eq(true, chapter.nodes().stream().anyMatch(n -> n.link() && n.quest().id().equals("a")));
            var nodes = chapter.nodes();
            eq(nodes, store.reloadFromDisk(root, Set.of()).book().chapters().getLast().nodes());
            for (var n : nodes) for (var m : nodes) if (n != m) eq(true, Math.hypot(n.x()-m.x(), n.y()-m.y()) >= 1);
            passed++;
            eq(LOCKED, s.state("any")); store.preview("any"); eq(LOCKED, store.getSnapshot().state("any"));
            store.toggleCheck("a", "t"); eq(IN_PROGRESS, store.getSnapshot().state("a"));
            store.toggleCheck("a", "t"); eq(AVAILABLE, store.getSnapshot().state("a"));
            store.preview("d"); eq(AVAILABLE, store.getSnapshot().state("any")); eq(LOCKED, store.getSnapshot().state("all"));
            store.preview("d"); eq(LOCKED, store.getSnapshot().state("any"));
            store.toggleCheck("a", "t"); store.toggleCheck("a", "u");
            eq(CLAIMED, store.getSnapshot().state("a")); eq(AVAILABLE, store.getSnapshot().state("any"));
            eq(LOCKED, store.getSnapshot().state("two")); eq(LOCKED, store.getSnapshot().state("all"));
            store.preview("d"); eq(AVAILABLE, store.getSnapshot().state("two")); eq(AVAILABLE, store.getSnapshot().state("all"));
            store.pin("d"); eq(List.of("d"), store.getSnapshot().pinnedQuestIds()); passed++;
            s = store.reloadFromDisk(root, Set.of("Extra")); eq(List.of(), s.errors());
            eq("b", s.book().packs().getFirst().id()); eq(8, s.book().quests().size()); passed++;
            Path manifest=data.resolve("b/pack.json"); String source=Files.readString(manifest);
            var live=new LiveProgressStore();
            Files.writeString(manifest,source.replace("\"priority\"","\"replacesPacks\":[\"a\",\"absent\"],\"priority\""));
            eq(5,live.reloadFromDisk(root,Set.of()).book().quests().size());
            eq(Set.of("b"),live.reloadFromDisk(root,Set.of("Extra")).book().quests().keySet());
            live.receive("snapshot","d:a=1;d:b=1;"); live.drain(); live.claimAll(); eq("claim_all:a",live.poll());
            eq(List.of("b"),live.getSnapshot().results());
            live.packVisibility(true,false); eq(8,live.getSnapshot().book().quests().size()); eq(CLAIMED,live.getSnapshot().state("a"));
            live.claimAll(); eq("claim_all",live.poll()); live.packVisibility(false,false); eq(1,live.getSnapshot().book().chapters().size());
            Path firstPack=data.resolve("a/pack.json"); String firstManifest=Files.readString(firstPack);
            Files.writeString(firstPack,firstManifest.replace("\"priority\"","\"replacesPacks\":[\"b\"],\"priority\""));
            eq(8,live.reload().book().quests().size()); live.claimAll(); eq("claim_all",live.poll());
            Files.writeString(firstPack,firstManifest); passed++;
            Path group=data.resolve("a/chapter_groups.json"), emergency=data.resolve("a/emergency_items.json");
            String savedGroup=Files.readString(group);
            Files.writeString(group,savedGroup.replace("\"icon\"","\"requiresMods\":[\"Missing\"],\"icon\""));
            Files.writeString(emergency,"{\"items\":[{\"id\":\"spare\",\"item\":\"Base.Saw\",\"labelKey\":\"k\",\"cooldownSeconds\":1}]}");
            eq(List.of(),live.reloadFromDisk(root,Set.of("Extra")).errors()); eq(List.of(),live.getSnapshot().book().emergency());
            live.packVisibility(true,false); eq(1,live.getSnapshot().book().emergency().size());
            Files.writeString(group,savedGroup); Files.delete(emergency);
            for (String bad:List.of("[\"b\"]","[\"a\",\"a\"]","[\"A\"]","42")) {
                Files.writeString(manifest,source.replace("\"priority\"","\"replacesPacks\":"+bad+",\"priority\""));
                eq(false,live.reloadFromDisk(root,Set.of("Extra")).errors().isEmpty());
            }
            Files.writeString(manifest,source); passed++;
            for (String broken : List.of(fixture.replace("\"mod\"],", "\"child\"],"), fixture.replace("\"questId\":\"a\"", "\"questId\":\"bad\""),
                    fixture.replace("\"mod\"],", "\"missing\"],"), fixture.replace("\"minRequiredDependencies\":2", "\"minRequiredDependencies\":3"),
                    fixture.replace("[\"Extra\"]", "false"),fixture.replace("\"optional\":true","\"schedule\":\"hourly\""),
                    fixture.replace("\"optional\":true","\"cooldownSeconds\":-1"))) {
                Files.writeString(extra, broken);
                var invalid = store.reloadFromDisk(root, Set.of("Extra"));
                eq(false, invalid.errors().isEmpty()); eq(true, invalid.book() == s.book());
            }
            passed++;
            Files.writeString(extra,fixture.replace("\"groupId\":\"a\"", "\"groupId\":\"a\",\"requiresMods\":[\"Chapter\"]"));
            var gated=store.reloadFromDisk(root,Set.of("Extra"));
            eq(List.of(),gated.errors()); eq(2,gated.book().quests().size()); eq(List.of(),gated.pinnedQuestIds());
            Path groups=data.resolve("b/chapter_groups.json");
            Files.writeString(groups,Files.readString(groups).replace("\"order\":1", "\"order\":1,\"requiresMods\":[\"Group\"]"));
            gated=store.reloadFromDisk(root,Set.of("Extra"));
            eq(List.of(),gated.errors()); eq(1,gated.book().groups().size()); eq(1,gated.book().quests().size());
            Files.writeString(extra,fixture.replace("\"dependencies\":[]", "\"dependencies\":[\"any\"]"));
            eq(true,store.reloadFromDisk(root,Set.of()).errors().getFirst().contains("cycle"));
            passed++;
            Files.writeString(extra,fixture);
            Path alpha=root.resolve("alpha/42"), beta=root.resolve("beta/42");
            var roots=Map.of("Alpha",alpha,"Beta",beta);
            var a=Files.createDirectories(alpha.resolve("media/data/knoxquest_packs"));
            var b=Files.createDirectories(beta.resolve("media/data/knoxquest_packs"));
            Files.move(data.resolve("a"),a.resolve("a")); Files.move(data.resolve("b"),b.resolve("b"));
            var hints=PackLoader.folderHints(root,roots);
            eq(true,hints.contains("Alpha:a;") && hints.contains("Beta:b;"));
            var lang=Files.createDirectories(a.resolve("a/lang"));
            Files.writeString(lang.resolve("EN.json"),"{\"k\":\"Alpha EN\"}");
            Files.writeString(lang.resolve("RU.json"),"{\"k\":\"Alpha RU\"}");
            Files.createDirectories(b.resolve("b/lang"));
            Files.writeString(b.resolve("b/lang/EN.json"),"{\"k\":\"Beta EN\"}");
            eq(0,new PackLoader(Set.of(),roots).load(root).packs().size());
            eq(1,new PackLoader(Set.of("Alpha","Beta"),roots).load(root).packs().size());
            var combined=new PackLoader(Set.of("Alpha","Beta","Extra","Group"),roots).load(root);
            eq(List.of("b","a"),combined.packs().stream().map(Pack::id).toList());
            eq(8,combined.quests().size()); passed++;
            eq("Alpha RU",combined.tr(combined.quests().get("a").titleKey(),"RU"));
            eq("Alpha EN",combined.tr(combined.quests().get("a").titleKey(),"EN"));
            eq("Beta EN",combined.tr(combined.quests().get("b").titleKey(),"RU"));
            eq("Claim reward",combined.tr("IGUI_KnoxQuest_Claim","EN")); passed++;

            Path themeFile=root.resolve("media/data/theme.json");
            var config=new HashMap<>(MiniJson.parseObject(Files.readString(themeFile)));
            config.remove("edgeStyle"); config.remove("themePreset");
            Files.writeString(themeFile,MiniJsonWriter.write(config));
            var defaults=new PackLoader(Set.of()).load(root).theme();
            eq("ftb_tactile",defaults.themePreset()); eq("bezier",defaults.edgeStyle());
            config.put("themePreset","knox_native");
            Files.writeString(themeFile,MiniJsonWriter.write(config));
            var obsidian=new PackLoader(Set.of()).load(root).theme();
            eq("knox_native",obsidian.themePreset()); eq("orthogonal",obsidian.edgeStyle());
            eq(obsidian.presets().get("knox_native"),obsidian.palette()); passed++;
        } finally {
            try (var paths = Files.walk(root)) {
                for (Path file : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
            }
        }
    }

    private static String q(String id, String deps, String flags) {
        return """
                {"id":"%s","titleKey":"k","descKey":"k","icon":"Base.Hammer","dependencies":[%s],%s,
                 "tasks":[{"type":"CHECKMARK","id":"check"}]}
                """.formatted(id, deps, flags);
    }

    private static void eq(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) throw new AssertionError("Expected " + expected + ", got " + actual);
    }
}
