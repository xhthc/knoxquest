package io.github.xhthc.knoxquest;

import io.github.xhthc.knoxquest.core.GraphCamera;
import io.github.xhthc.knoxquest.core.MiniJson;
import io.github.xhthc.knoxquest.core.PackLoader;
import io.github.xhthc.knoxquest.core.QuestModel;
import io.github.xhthc.knoxquest.core.QuestModel.ChapterData;
import io.github.xhthc.knoxquest.core.QuestModel.QuestNode;
import io.github.xhthc.knoxquest.core.QuestModel.QuestState;
import io.github.xhthc.knoxquest.core.QuestModel.RenderSnapshot;
import io.github.xhthc.knoxquest.core.SnapshotStore;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Pure-Java unit tests requiring ZERO Project Zomboid or ZombieBuddy JARs (CI-safe).
 */
public final class CoreUnitTests {
    private static int passed;

    private CoreUnitTests() {
    }

    public static void main(String[] args) {
        testMiniJson();
        testColorParsing();
        testDagValidation();
        testCameraTransformAndZoom();
        testSnapshotStoreAndExamplePack();
        testDependencyRequirements();
        System.out.println("[PASS] CoreUnitTests: " + passed + " assertion groups passed.");
    }

    private static void testMiniJson() {
        Map<String, Object> obj = MiniJson.parseObject(
                "{\"name\":\"KnoxQuest\",\"ru\":\"\\u041f\\u0440\\u0438\\u0432\\u0435\\u0442\",\"num\":-12.5,\"ok\":true,\"nil\":null,\"arr\":[1,2,3]}");
        assertEq("KnoxQuest", obj.get("name"), "json string");
        assertEq("\u041f\u0440\u0438\u0432\u0435\u0442", obj.get("ru"), "json unicode escape");
        assertEq(-12.5, ((Number) obj.get("num")).doubleValue(), "json negative float");
        assertEq(Boolean.TRUE, obj.get("ok"), "json bool");
        assertEq(null, obj.get("nil"), "json null");
        assertEq(3, ((List<?>) obj.get("arr")).size(), "json array size");

        boolean threw = false;
        try {
            MiniJson.parseObject("{\"broken\": [1, 2,]}");
        } catch (IllegalArgumentException expected) {
            threw = true;
        }
        assertTrue(threw, "malformed json must throw");
        passed++;
    }

    private static void testColorParsing() {
        // #112233 -> ABGR 0xFF332211
        int abgr = QuestModel.parseHexAbgr("#112233", 0);
        assertEq(0xFF332211, abgr, "hex rgb to abgr");
        int abgrAlpha = QuestModel.parseHexAbgr("#11223380", 0);
        assertEq(0x80332211, abgrAlpha, "hex rgba to abgr");
        passed++;
    }

    private static void testDagValidation() {
        QuestNode a = node("a", Collections.singletonList("b"));
        QuestNode b = node("b", Collections.singletonList("a"));
        ChapterData cyclic = new ChapterData("c1", "g1", "", "C1", "", 1, "circle", Arrays.asList(a, b));
        PackLoader.DagCheckResult res = PackLoader.validateDag(Collections.singletonList(cyclic));
        assertTrue(!res.errors.isEmpty(), "cycle must produce DAG error");

        QuestNode r1 = node("r1", Collections.emptyList());
        QuestNode r2 = node("r2", Collections.singletonList("r1"));
        QuestNode r3 = node("r3", Collections.singletonList("r2"));
        ChapterData chain = new ChapterData("c2", "g1", "", "C2", "", 1, "circle", Arrays.asList(r1, r2, r3));
        PackLoader.DagCheckResult ok = PackLoader.validateDag(Collections.singletonList(chain));
        assertEq(0, ok.errors.size(), "valid chain has 0 errors");
        assertEq(3, ok.nodeCount, "chain node count");
        assertEq(3, ok.maxDepth, "chain max depth");

        QuestNode missingDep = node("x", Collections.singletonList("nonexistent"));
        ChapterData bad = new ChapterData("c3", "g1", "", "C3", "", 1, "circle", Collections.singletonList(missingDep));
        PackLoader.DagCheckResult badRes = PackLoader.validateDag(Collections.singletonList(bad));
        assertTrue(!badRes.errors.isEmpty(), "missing dep must fail");
        passed++;
    }

    private static void testCameraTransformAndZoom() {
        GraphCamera cam = new GraphCamera();
        cam.reset(2.0f, 0.0f);
        float cx = 500f, cy = 300f;
        float sx = cam.worldToScreenX(2.0f, cx);
        float sy = cam.worldToScreenY(0.0f, cy);
        assertNear(cx, sx, 0.01f, "centered world x");
        assertNear(cy, sy, 0.01f, "centered world y");

        // Zoom at an off-center cursor must keep world point under cursor fixed
        float cursorX = 640f, cursorY = 210f;
        float wxBefore = cam.screenToWorldX(cursorX, cx);
        float wyBefore = cam.screenToWorldY(cursorY, cy);
        cam.zoomAtCursor(3.0f, cursorX, cursorY, cx, cy);
        float wxAfter = cam.screenToWorldX(cursorX, cx);
        float wyAfter = cam.screenToWorldY(cursorY, cy);
        assertNear(wxBefore, wxAfter, 0.001f, "zoom-to-cursor invariant X");
        assertNear(wyBefore, wyAfter, 0.001f, "zoom-to-cursor invariant Y");

        // Clamp bounds [0.3, 3.0]
        cam.zoomAtCursor(100.0f, cursorX, cursorY, cx, cy);
        assertNear(GraphCamera.MAX_ZOOM, cam.getZoom(), 0.0001f, "max zoom clamp");
        cam.zoomAtCursor(-100.0f, cursorX, cursorY, cx, cy);
        assertNear(GraphCamera.MIN_ZOOM, cam.getZoom(), 0.0001f, "min zoom clamp");

        assertTrue(GraphCamera.isNodeVisible(100f, 100f, 24f, 0f, 0f, 400f, 300f), "inside frustum");
        assertTrue(!GraphCamera.isNodeVisible(-50f, 100f, 24f, 0f, 0f, 400f, 300f), "outside frustum");
        passed++;
    }

    private static void testSnapshotStoreAndExamplePack() {
        Path modRoot = Paths.get(System.getProperty("knoxquest.mod.dir", "mod/42")).toAbsolutePath();
        SnapshotStore store = new SnapshotStore();
        RenderSnapshot snap1 = store.reloadFromDisk(modRoot);
        assertEq(1L, snap1.revision, "first snapshot rev");
        assertEq(0, snap1.errors.size(), "example_pack errors: " + snap1.errors);
        assertEq(1, snap1.chapters.size(), "example_pack chapter count");
        assertEq(4, snap1.totalNodes, "example_pack 4 nodes");
        assertEq(3, snap1.maxDagDepth, "example_pack DAG depth 3");
        assertTrue(!snap1.tr("IGUI_KnoxQuest_Example_Q_Welcome_Title", "", true).isEmpty(), "RU translation loaded");

        // Atomic reload swap increments revision
        RenderSnapshot snap2 = store.reloadFromDisk(modRoot);
        assertEq(2L, snap2.revision, "second snapshot rev");
        assertTrue(store.getSnapshot() == snap2, "atomic reference updated");

        // State machine transitions across 4-node DAG
        ChapterData ch = snap2.chapters.get(0);
        QuestNode welcome = ch.questById.get("ex_welcome");
        QuestNode water = ch.questById.get("ex_water");
        QuestNode tools = ch.questById.get("ex_tools");
        QuestNode shelter = ch.questById.get("ex_first_shelter");

        assertEq(QuestState.AVAILABLE, store.evaluateState(ch, welcome), "welcome starts available");
        assertEq(QuestState.LOCKED, store.evaluateState(ch, water), "water starts locked");
        assertEq(QuestState.LOCKED, store.evaluateState(ch, shelter), "shelter starts locked");

        store.markComplete("ex_welcome");
        assertEq(QuestState.COMPLETE, store.evaluateState(ch, welcome), "welcome complete");
        assertEq(QuestState.AVAILABLE, store.evaluateState(ch, water), "water unlocked");
        assertEq(QuestState.AVAILABLE, store.evaluateState(ch, tools), "tools unlocked");
        assertEq(QuestState.LOCKED, store.evaluateState(ch, shelter), "shelter still locked");

        store.markClaimed("ex_welcome");
        assertEq(QuestState.CLAIMED, store.evaluateState(ch, welcome), "welcome claimed");

        store.markComplete("ex_water");
        assertEq(QuestState.LOCKED, store.evaluateState(ch, shelter), "shelter needs both water & tools");
        store.markComplete("ex_tools");
        assertEq(QuestState.AVAILABLE, store.evaluateState(ch, shelter), "shelter unlocked after both deps");
        passed++;
    }

    private static void testDependencyRequirements() {
        QuestNode d1 = node("d1", Collections.emptyList());
        QuestNode d2 = node("d2", Collections.emptyList());
        QuestNode orNode = node("or_node", Arrays.asList("d1", "d2"), "one_completed");
        QuestNode andNode = node("and_node", Arrays.asList("d1", "d2"), "all_completed");
        ChapterData ch = new ChapterData("c_req", "g1", "", "Req", "", 1, "circle",
                Arrays.asList(d1, d2, orNode, andNode));

        SnapshotStore store = new SnapshotStore();
        assertEq(QuestState.LOCKED, store.evaluateState(ch, orNode), "one_completed with 0 done");
        assertEq(QuestState.LOCKED, store.evaluateState(ch, andNode), "all_completed with 0 done");

        store.markComplete("d1");
        assertEq(QuestState.AVAILABLE, store.evaluateState(ch, orNode), "one_completed with 1 completed");
        assertEq(QuestState.LOCKED, store.evaluateState(ch, andNode), "all_completed with 1 completed");

        store.markClaimed("d1");
        assertEq(QuestState.AVAILABLE, store.evaluateState(ch, orNode), "one_completed with 1 claimed");
        assertEq(QuestState.LOCKED, store.evaluateState(ch, andNode), "all_completed with 1 claimed");

        store.resetAllProgress();
        store.markComplete("d2");
        assertEq(QuestState.AVAILABLE, store.evaluateState(ch, orNode), "one_completed with second completed");
        assertEq(QuestState.LOCKED, store.evaluateState(ch, andNode), "all_completed with second completed");

        store.markComplete("d1");
        assertEq(QuestState.AVAILABLE, store.evaluateState(ch, andNode), "all_completed with both done");
        passed++;
    }

    private static QuestNode node(String id, List<String> deps) {
        return node(id, deps, "all_completed");
    }

    private static QuestNode node(String id, List<String> deps, String depRequirement) {
        return new QuestNode(id, "", "", "", "circle", 1f, 0f, 0f, deps, depRequirement,
                Collections.emptyList(), Collections.emptyList());
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) {
            throw new AssertionError("Assertion failed: " + msg);
        }
    }

    private static void assertEq(Object expected, Object actual, String msg) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError("Assertion failed (" + msg + "): expected=" + expected + ", actual=" + actual);
        }
    }

    private static void assertNear(float expected, float actual, float eps, String msg) {
        if (Math.abs(expected - actual) > eps) {
            throw new AssertionError("Assertion failed (" + msg + "): expected=" + expected + ", actual=" + actual);
        }
    }
}
