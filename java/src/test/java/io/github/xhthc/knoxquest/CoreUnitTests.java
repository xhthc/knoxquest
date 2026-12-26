package io.github.xhthc.knoxquest;

import io.github.xhthc.knoxquest.core.*;
import io.github.xhthc.knoxquest.core.QuestModel.*;
import static io.github.xhthc.knoxquest.core.QuestModel.QuestState.*;
import java.nio.file.*;
import java.util.*;

/** CI runs this suite without any game classes or native libraries. */
public final class CoreUnitTests {
    private static final Path ROOT = Path.of(System.getProperty("knoxquest.mod.dir", "mod/42"));
    private static int passed;

    public static void main(String[] args) throws Exception {
        var json = MiniJson.parseObject("{\"s\":\"\\u041f\",\"n\":-12.5,\"ok\":true,\"nil\":null,\"arr\":[1,2,3]}");
        eq("\u041f", json.get("s")); eq(-12.5, json.get("n")); eq(true, json.get("ok"));
        eq(null, json.get("nil")); eq(3, ((List<?>)json.get("arr")).size());
        try { MiniJson.parse("[1,]"); throw new AssertionError("trailing comma"); }
        catch (IllegalArgumentException expected) { passed++; }
        eq(0xFF332211, QuestModel.parseHexAbgr("#112233", 0));
        eq(0x80332211, QuestModel.parseHexAbgr("#11223380", 0)); passed++;
        camera();
        prefs();
        example();
        packs();
        System.out.println("[PASS] CoreUnitTests: " + passed + " assertion groups passed.");
    }

    private static void prefs() throws Exception {
        Path dir=Files.createTempDirectory("kq-prefs");
        Path file=dir.resolve("prefs.json");
        try {
            eq(HudPrefs.DEFAULT,HudPrefs.load(file));
            var prefs=new HudPrefs(.25f,.75f,false);
            prefs.save(file); eq(prefs,HudPrefs.load(file));
            Files.writeString(file,"{\"x\":-2,\"y\":0,\"enabled\":false}");
            eq(HudPrefs.DEFAULT,HudPrefs.load(file));
            Files.writeString(file,"{"); eq(HudPrefs.DEFAULT,HudPrefs.load(file)); passed++;
        } finally { Files.deleteIfExists(file); Files.delete(dir); }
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
        eq(true, s.book().ru().containsKey("IGUI_KnoxQuest_Example_Q_Welcome_Title"));
        eq(Set.of("ex_welcome","ex_water","ex_first_shelter"),s.book().chain("ex_water"));
        store.search(Filter.ALL,"scrwdr"); eq(List.of("ex_tools","storehouse"), store.getSnapshot().results());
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
                        "quests":[{"id":"%1$s","titleKey":"k","descKey":"k","icon":"Base.Hammer",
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
            for (String broken : List.of(fixture.replace("\"mod\"],", "\"child\"],"), fixture.replace("\"questId\":\"a\"", "\"questId\":\"bad\""),
                    fixture.replace("\"mod\"],", "\"missing\"],"), fixture.replace("\"minRequiredDependencies\":2", "\"minRequiredDependencies\":3"),
                    fixture.replace("[\"Extra\"]", "false"))) {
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
