package io.github.xhthc.knoxquest.ui;

import imgui.ImGui;
import io.github.xhthc.knoxquest.core.ClientPrefs;
import io.github.xhthc.knoxquest.core.LiveProgressStore;
import io.github.xhthc.knoxquest.editor.MiniJsonWriter;
import io.github.xhthc.knoxquest.runtime.ItemTextureCache;
import java.nio.file.Path;
import java.util.*;
import static io.github.xhthc.knoxquest.editor.EditSession.*;

/** Use the already bound native test context. All changes stay in the in-memory publication. */
public final class ItemInspectorTest {
    private final LiveProgressStore store=new LiveProgressStore();
    private final FieldAtlas atlas=new FieldAtlas(store,new ItemTextureCache());

    private void frame(float wheel) {
        ImGui.newFrame();
        atlas.draw(store.getSnapshot(),wheel,false,0,0,0);
        ImGui.render(); ImGui.freeDrawData(ImGui.getDrawData());
    }

    public static void run(Path root) {
        new ItemInspectorTest().welcome(root);
        new ItemInspectorTest().welcomeChat(root);
        new ItemInspectorTest().exercise(root,false);
        new ItemInspectorTest().exercise(root,true);
        new ItemInspectorTest().synchronization(root);
        new ItemInspectorTest().closedBook(root);
        new ItemInspectorTest().moveHud(root);
        System.out.println("[PASS] Native item inspector: Esc, stale scroll and teammate presses dropped, fresh claims delivered");
        System.out.println("[PASS] Session reset: closed-book toast, Move HUD and fresh search click");
    }

    private void welcome(Path root) {
        try {
            var file=java.nio.file.Files.createTempDirectory("welcome").resolve("KnoxQuest/prefs.json");
            store.reloadFromDisk(root,Set.of());
            atlas.inGame=true;
            ImGui.getIO().setDisplaySize(1366,768);
            atlas.loadPrefs(file);
            if (java.nio.file.Files.exists(file)) throw new AssertionError("Welcome saved before opening");
            frame(0); atlas.press(1347,112); frame(0); atlas.find();
            if (atlas.searching || atlas.canPan() || !atlas.escape() || atlas.escape() || !ClientPrefs.load(file).welcomeSeen)
                throw new AssertionError("Welcome must intercept input and consume one Esc");
            atlas.loadPrefs(file); frame(0);
            if (!atlas.canPan()) throw new AssertionError("Welcome repeated");
            for (float[] point:new float[][]{{233,870,140},{704,1180,302}}) {
                atlas.press(1347,point[0]); frame(0);
                atlas.press(point[1],point[2]); frame(0); frame(0);
                atlas.press(1347,112); frame(0);
                if (atlas.searching || atlas.canPan()) throw new AssertionError("Welcome missing at "+point[0]);
                atlas.press(980,616); frame(0);
                if (!atlas.canPan() || atlas.escape()) throw new AssertionError("Welcome button did not return to book");
            }
            System.out.println("[PASS] Welcome: first opening, Esc, saved preference, Guide and Settings");
        } catch (java.io.IOException e) { throw new AssertionError(e); }
    }

    private void welcomeChat(Path root) {
        try {
            var file=java.nio.file.Files.createTempDirectory("welcome-chat").resolve("prefs.json");
            var prefs=new ClientPrefs(); prefs.notificationStyle="chat"; prefs.save(file);
            store.multiplayer(true); store.reloadFromDisk(root,Set.of());
            atlas.inGame=atlas.multiplayer=true; atlas.loadPrefs(file);
            store.receive("snapshot","f:user=Alex;"); atlas.drainUpdates(); frame(0);
            store.receive("reward_delivered","Base.Nails=2"); atlas.drainUpdates();
            for (int i=0;i<2;i++) {
                ImGui.newFrame(); atlas.overlay(store.getSnapshot(),true); ImGui.render(); ImGui.freeDrawData(ImGui.getDrawData());
            }
            var message=store.poll();
            if (message==null || !message.startsWith("local_chat:") || !message.contains("×2") || store.poll()!=null || !atlas.escape())
                throw new AssertionError("Expected one MP receipt during welcome: "+message);
            System.out.println("[PASS] Welcome preserves MP reward chat exactly once");
        } catch (java.io.IOException e) { throw new AssertionError(e); }
    }

    private void moveHud(Path root) {
        ImGui.getIO().setDisplaySize(1366,768);
        store.reloadFromDisk(root,Set.of());
        atlas.inGame=true;
        store.receive("snapshot","f:user=Alex;"); atlas.drainUpdates();
        store.pin("v_first_page"); frame(0);
        atlas.press(1347,704); frame(0); // Settings at 1366 x 768 without editor access.
        atlas.press(1080,601); frame(0);
        if (atlas.canPan() || atlas.typing()) throw new AssertionError("Expected Move HUD mode");
        store.disconnect(); store.receive("snapshot","f:user=Alex;"); atlas.drainUpdates();
        frame(0);
        if (!atlas.canPan()) throw new AssertionError("Move HUD blocked the new world's graph without pins");
        atlas.press(1347,110); frame(0);
        if (!atlas.searching) throw new AssertionError("Search click blocked after disconnect");
    }

    private void closedBook(Path root) {
        store.reloadFromDisk(root,Set.of());
        atlas.inGame=true;
        frame(0);
        atlas.chapter=atlas.book.chapters().stream().filter(c->c.id().equals("v_first_aid")).findFirst().orElseThrow();
        atlas.camera.set(1300,999,1.3f);
        var data=store.document("vanilla_b42");
        var aid=find(data,"chapters","v_first_aid");
        aid.put("hideUntilUnlocked",true);
        find(aid,"quests","v_medicine").put("dependencies",List.of("v_first_page"));
        store.disconnect();
        store.receive("snapshot","f:user=Alex;"); store.receive("editor_access","true:1:1");
        store.receive("pack_published","vanilla_b42:1:"+MiniJsonWriter.write(data));
        store.receive("reward_delivered","Base.Nails=1"); atlas.drainUpdates();
        var snap=store.getSnapshot();
        if (!atlas.hasOverlay(snap) || snap.visible().contains("v_medicine")) throw new AssertionError("Expected toast and hidden chapter");
        ImGui.newFrame(); atlas.overlay(snap,false); ImGui.render(); ImGui.freeDrawData(ImGui.getDrawData());
        if (!store.getSnapshot().cameras().isEmpty()) throw new AssertionError("Toast restored the previous world's camera");
    }

    private void synchronization(Path root) {
        store.multiplayer(true); store.reloadFromDisk(root,Set.of());
        store.receive("admin_snapshot","f:user=Alex;d:v_first_page=1;"); store.receive("editor_access","true:0:0"); store.drain();
        atlas.inGame=atlas.multiplayer=true;
        var io=ImGui.getIO(); io.setDisplaySize(1366,768); io.setMousePos(500,500); frame(0);
        atlas.press(1347,704); frame(0); frame(0);
        if (atlas.editor==null) throw new AssertionError("Missing editor");
        var editor=atlas.editor;
        var q=find(find(editor.draft(),"chapters","v_day_one"),"quests","v_first_page");
        try { editor.pasteCode(MiniJsonWriter.write(q)); }
        catch (java.io.IOException ex) { throw new AssertionError(ex); }
        atlas.packs=new PackDialog(atlas,store,false);
        store.receive("editor_access","true:1:1"); store.drain(); frame(0);
        if (atlas.editor!=editor || !editor.dirty() || atlas.packs!=null) throw new AssertionError("Incomplete publication lost the draft");
        store.receive("editor_access","false:1:1"); store.drain(); frame(0);
        if (atlas.editor!=null) throw new AssertionError("Role revocation left the editor open");
    }

    private void exercise(Path root,boolean teammate) {
        store.reloadFromDisk(root,Set.of());
        var data=store.document("vanilla_b42");
        var q=find(find(data,"chapters","v_day_one"),"quests","v_first_page");
        var rewards=rows(q,"rewards"); rewards.clear();
        for (int i=0;i<4;i++) rewards.add(Map.of("id","xp"+i,"type","XP","perk","Doctor","amount",10));
        rewards.add(Map.of("id","nails","type","ITEM","item","Base.Nails"));
        if (teammate) {
            q.put("sequentialTasks",true);
            for (int i=2;i<=3;i++) rows(q,"tasks").add(Map.of("id","step_"+i,"type","CHECKMARK","optional",true));
        }
        store.receive("snapshot",teammate?"f:user=Alex;":"f:user=Alex;d:v_first_page=1;");
        store.receive("editor_access","true:1:1");
        store.receive("pack_published","vanilla_b42:1:"+MiniJsonWriter.write(data)); store.drain();
        var io=ImGui.getIO(); io.setDisplaySize(1366,768); io.setDisplayFramebufferScale(1,1);
        int y=teammate?560:541;
        io.setMousePos(755,y); frame(0);
        atlas.find(); "v_first_page".codePoints().forEach(atlas::type); atlas.enter();
        io.setDeltaTime(1f/60);
        for (int i=0;i<8;i++) frame(0); // Fixed coordinates refer to the open 120 ms sheet.
        while (store.poll()!=null) { }
        if (atlas.inspector.hover==null || !atlas.inspector.hover.id().equals("Base.Nails")) throw new AssertionError("Missing slot");
        atlas.inspectKey='R'; frame(0); frame(0);
        if (!atlas.inspector.modal() || !atlas.escape()) throw new AssertionError("Inspector escape");
        frame(0); atlas.press(755,y);
        if (teammate) {
            store.receive("progress_delta","t:v_first_page:step_1=1");
            store.receive("quest_completed","d:v_first_page=1"); store.drain();
        }
        frame(teammate?0:-1);
        String stale=store.poll();
        if (stale!=null || atlas.inspector.modal()) throw new AssertionError("Stale press after "+(teammate?"team update":"scroll")+": "+stale);
        atlas.press(755,y); frame(0);
        if (!"rev:1:claim_reward:v_first_page:xp0".equals(store.poll())) throw new AssertionError("Fresh press lost");
        if (!atlas.escape() || atlas.escape()) throw new AssertionError("Quest / book escape order");
    }
}
