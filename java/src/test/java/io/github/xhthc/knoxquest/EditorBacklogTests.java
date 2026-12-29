package io.github.xhthc.knoxquest;

import io.github.xhthc.knoxquest.core.*;
import io.github.xhthc.knoxquest.editor.*;
import java.io.*;
import java.nio.file.Path;
import java.util.*;
import java.util.zip.*;
import static io.github.xhthc.knoxquest.editor.EditSession.*;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Clipboard transfers without a game, native clipboard or filesystem writes. */
public final class EditorBacklogTests {
    private static final Path MOD=Path.of(System.getProperty("knoxquest.mod.dir","mod/42"));

    private static Map<String,Object> pack(String id) {
        return copy(create(id,"Title","Author","EN",false,"First","Confirm"));
    }
    private static void check(boolean ok,String message) {
        if (!ok) throw new AssertionError(message);
    }
    private static void clipboardLimit() throws IOException {
        var doc=pack("large");
        var random=new Random(32);
        byte[] bytes=new byte[37500];
        for (String key:List.of("first","confirm")) {
            random.nextBytes(bytes);
            lang(doc,"EN").put(key,Base64.getEncoder().encodeToString(bytes));
        }
        var quest=find(find(doc,"chapters","large"),"quests","large");
        var payload=new HashMap<String,Object>(Map.of("version",1,"kind","quest","data",quest,"tables",List.of(),
                "lang",Map.of("EN",Map.of("first",lang(doc,"EN").get("first"),"confirm",lang(doc,"EN").get("confirm")))));
        var crc=new CRC32(); crc.update(new EditSession(payload).wireJson().getBytes(UTF_8));
        payload.put("crc32",crc.getValue());
        var out=new ByteArrayOutputStream();
        try (var gzip=new GZIPOutputStream(out)) { gzip.write(new EditSession(payload).wireJson().getBytes(UTF_8)); }
        String old="KXQ1:"+Base64.getEncoder().encodeToString(out.toByteArray());
        var imported=PackTransfer.paste(pack("target"),"target",old);
        check(old.length()>65536 && lang(imported,"EN").containsValue(lang(doc,"EN").get("confirm")),"Large legacy code lost on import");
        for (String kind:List.of("quest","chapter")) {
            try {
                String code=PackTransfer.share(doc,kind,"large");
                throw new AssertionError("BUG-032: exported "+code.length()+" clipboard characters");
            } catch (PackTransfer.ShareTooLargeException expected) { check(expected.getMessage().contains("ZIP"),"Missing ZIP alternative"); }
        }
        lang(doc,"EN").replaceAll((key,value)->"a".repeat(50000));
        check(PackTransfer.share(doc,"quest","large").startsWith("KXQ1:"),"Limit applied before compression");
        // P1-5: reject oversized clipboard text (>256 KiB) and non-canonical Base64 without allocating twice.
        try {
            PackTransfer.paste(pack("target"),"target","KXQ1:"+"A".repeat(256*1024));
            throw new AssertionError("P1-5: accepted >256 KiB KXQ1 payload");
        } catch (IllegalArgumentException | IOException expected) {}
        try {
            PackTransfer.paste(pack("target"),"target","KXQ1:AB==");
            throw new AssertionError("P1-5: accepted non-canonical Base64");
        } catch (IllegalArgumentException | IOException expected) {}
    }
    private static void sequential() throws IOException {
        var source=pack("source"); var destination=pack("target");
        var parent=find(source,"chapters","source");
        var quest=find(parent,"quests","source");
        for (boolean sequence:List.of(true,false)) {
            if (sequence) parent.put("sequentialTasks",true); else parent.remove("sequentialTasks");
            for (boolean override:List.of(false,true)) {
                if (override) quest.put("sequentialTasks",!sequence); else quest.remove("sequentialTasks");
                boolean expected=override?!sequence:sequence;
                find(destination,"chapters","target").put("sequentialTasks",!expected);
                var result=PackTransfer.paste(destination,"target",PackTransfer.share(source,"quest","source"));
                var added=rows(find(result,"chapters","target"),"quests").getLast();
                check(Boolean.valueOf(expected).equals(added.get("sequentialTasks")),"BUG-036: lost effective sequence "+expected);
                check(quest.containsKey("sequentialTasks")==override,"Share changed source quest");
            }
        }
    }
    private static void localClipboard() throws IOException {
        var doc=pack("source");
        var from=find(doc,"chapters","source");
        var to=find(pack("target"),"chapters","target");
        to.put("groupId","source"); rows(doc,"chapters").add(to);
        var quest=find(from,"quests","source");
        quest.put("size",2.5); quest.put("x",0); quest.put("y",0);
        var session=new EditSession(doc);
        var store=new SnapshotStore(); store.reloadFromDisk(MOD,Set.of());
        for (boolean sequence:List.of(true,false)) {
            from.put("sequentialTasks",sequence); to.put("sequentialTasks",!sequence);
            session.copyQuest(from,"source");
            String id=session.paste(doc,to,sequence?8:-8,0,!sequence,false);
            check(Boolean.valueOf(sequence).equals(find(to,"quests",id).get("sequentialTasks")),"BUG-036: local paste lost "+sequence);
        }
        String duplicate=session.paste(doc,from,1.5f,0,false,false,store.validate("source",doc));
        var added=find(from,"quests",duplicate);
        check(!added.containsKey("sequentialTasks"),"Duplicate stopped inheriting the chapter setting");
        check(((Number)added.get("x")).floatValue()>1.5f,"BUG-035: duplicate overlaps the source footprint");
        quest.put("sequentialTasks",true); session.copyQuest(from,"source");
        String override=session.paste(doc,from,10.125f,0,false,false);
        check(Boolean.TRUE.equals(find(from,"quests",override).get("sequentialTasks")),"Local copy dropped an explicit override");
        check(find(from,"quests",override).get("x").equals(10.125f),"Free local position moved");
        check(session.paste(doc,to,0,0,false,true,store.validate("source",doc)).equals("source"),"Link target changed");
        var link=rows(to,"quest_links").getLast();
        float x=((Number)link.get("x")).floatValue();
        check(x>=2 && link.keySet().equals(Set.of("questId","x","y")),"BUG-035: link displaced the automatic quest or copied extra fields");
        var preview=store.validate("source",doc);
        String pasted=session.paste(doc,to,x,0,false,false,preview);
        float px=((Number)find(to,"quests",pasted).get("x")).floatValue();
        check(px-x>=2.5*preview.theme().baseNodeSizePx()/GraphCamera.WORLD_UNIT_PX,"BUG-035: local paste covered a link");
        var book=store.validate("source",doc);
        check(book.quests().get(pasted).sequentialTasks(),"Local paste loaded with the wrong sequence");
    }
    private static void placement() throws IOException {
        var target=pack("target");
        var source=pack("source");
        var quest=find(find(source,"chapters","source"),"quests","source");
        quest.put("x",0); quest.put("y",0);
        var store=new SnapshotStore(); store.reloadFromDisk(MOD,Set.of());
        var preview=store.validate("target",target);
        for (String text:List.of(MiniJsonWriter.write(quest),PackTransfer.share(target,"quest","target"))) {
            var pasted=PackTransfer.paste(target,"target",text,preview);
            var chapter=store.validate("target",pasted).chapters().stream().filter(c->c.id().equals("target")).findFirst().orElseThrow();
            var original=chapter.nodes().stream().filter(n->n.quest().id().equals("target")).findFirst().orElseThrow();
            check(original.x()==0 && original.y()==0,"BUG-035: pasted quest displaced the automatic node: "+text.substring(0,5));
        }
    }
    private static void guide() throws IOException {
        var doc=copy(PackLoader.document(MOD.resolve("media/data/packs/vanilla_b42")));
        String code=PackTransfer.share(doc,"quest","v_first_page");
        var preview=new PackLoader(Set.of()).load(MOD);
        var result=PackTransfer.paste(doc,"v_day_one",code,preview);
        var added=rows(find(result,"chapters","v_day_one"),"quests").getLast();
        var book=new PackLoader(Set.of()).load(MOD,Map.of("vanilla_b42",result));
        var nodes=book.chapters().stream().filter(c->c.id().equals("v_day_one")).findFirst().orElseThrow().nodes();
        var copy=nodes.stream().filter(n->n.quest().id().equals(added.get("id"))).findFirst().orElseThrow();
        check(copy.x()%.5f==0 && copy.y()%.5f==0,"Paste missed the grid");
        for (var n:nodes) if (n!=copy) {
            float span=(n.quest().scale()+copy.quest().scale())*book.theme().baseNodeSizePx()/(2*GraphCamera.WORLD_UNIT_PX);
            check(Math.max(Math.abs(copy.x()-n.x()),Math.abs(copy.y()-n.y()))>=span,"BUG-035: covered "+n.quest().id());
        }
        var detached=PackTransfer.paste(doc,"v_day_one",code);
        var point=rows(find(detached,"chapters","v_day_one"),"quests").getLast();
        check(((Number)point.get("x")).floatValue()!=0 || ((Number)point.get("y")).floatValue()!=0,"Detached paste covered original");
        var quest=copy(find(find(doc,"chapters","v_day_one"),"quests","v_first_page"));
        var link=rows(find(doc,"chapters","v_day_one"),"quest_links").getFirst();
        quest.put("x",((Number)link.get("x")).doubleValue()+.25); quest.put("y",link.get("y"));
        var linked=PackTransfer.paste(doc,"v_day_one",MiniJsonWriter.write(quest),preview);
        var last=rows(find(linked,"chapters","v_day_one"),"quests").getLast();
        check(Math.abs(((Number)last.get("x")).doubleValue()-((Number)link.get("x")).doubleValue())>.5,"Pasted on a quest link");
        quest.put("x",10.125);
        var free=PackTransfer.paste(doc,"v_day_one",MiniJsonWriter.write(quest),preview);
        check(rows(find(free,"chapters","v_day_one"),"quests").getLast().get("x").equals(10.125),"Moved a free point");
        var destination=preview.chapters().getLast();
        var group=PackTransfer.paste(doc,destination.id(),PackTransfer.share(doc,"chapter","v_day_one"),preview);
        var addedChapter=rows(group,"chapters").getLast();
        check(addedChapter.get("groupId").equals(destination.groupId()),"Chapter pasted in the wrong group");
        check(!rows(addedChapter,"quests").getFirst().containsKey("sequentialTasks"),"Chapter share flattened quest inheritance");
    }
    public static void main(String[] args) throws IOException {
        clipboardLimit();
        sequential();
        localClipboard();
        placement();
        guide();
        System.out.println("[PASS] EditorBacklogTests: KXQ1 limit, sequential tasks and paste placement");
    }
}
