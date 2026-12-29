package io.github.xhthc.knoxquest;

import io.github.xhthc.knoxquest.core.*;
import io.github.xhthc.knoxquest.editor.*;
import io.github.xhthc.knoxquest.runtime.*;
import java.io.*;
import java.lang.reflect.Method;
import java.net.URL;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import static io.github.xhthc.knoxquest.editor.EditSession.*;
import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * Focused regression suite for v1.0.4 core hardening fixes
 * (P0-1, P1-4, P1-5, P1-7, P1-9, P1-12, P2-1, P2-8, P2-15).
 * Runs without modifying CoreUnitTests.java.
 */
public final class HardeningTests {
    private static final Path MOD = Path.of(System.getProperty("knoxquest.mod.dir", "mod/42"));
    private static Path root;
    private static int passed;

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void eq(Object expected, Object actual, String message) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError(message + " (expected=" + expected + ", actual=" + actual + ")");
        }
    }

    private interface Attempt { void run() throws Exception; }

    private static void reject(Attempt action, String label) throws Exception {
        try {
            action.run();
            throw new AssertionError("Expected rejection: " + label);
        } catch (IOException | IllegalArgumentException expected) {
            passed++;
        }
    }

    private static void archive(Path path, Map<String, byte[]> files) throws Exception {
        try (var zip = new ZipOutputStream(Files.newOutputStream(path))) {
            for (var entry : files.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
    }

    /** P0-1: MainMenu -> InGame transition must never deadlock installedRevision() at -1. */
    private static void mainMenuToInGameDeadlock() {
        var store = new LiveProgressStore();
        store.reloadFromDisk(MOD, Set.of());
        store.mainMenu(true);
        store.drain();

        // MainThread receives initial world snapshot + editor_access before game.inGame flips true.
        store.receive("snapshot", "f:user=Alex;");
        store.receive("editor_access", "false:0:0");
        store.drain();
        eq(-1L, store.installedRevision(), "P0-1: must remain unaccepted while in main menu");

        // The first world frame can now consume the queued snapshot.
        store.mainMenu(false);
        store.drain();
        eq(true, store.active(), "P0-1: store must become active on world entry");
        eq(0L, store.installedRevision(), "P0-1: installedRevision stayed deadlocked at -1");

        // Subsequent player clicks must enqueue and drain cleanly.
        store.claimAll();
        eq("claim_all", store.poll(), "P0-1: queued click was dropped after mainMenu->inGame");
        passed++;
    }

    private static void earlyMultiplayerCatalog() throws Exception {
        var store = new LiveProgressStore();
        Path cache=Files.createDirectory(root.resolve("early_mp"));
        PackWriter.install(cache,"field",create("field","Field","Author","EN",false,"Step","Check"),false,false).commit();
        store.cache(cache);
        store.reloadFromDisk(MOD, Set.of());
        // Login may deliver the complete batch before the first render frame sees a world.
        store.receive("snapshot", "f:user=Alex;p:field=1;");
        store.receive("editor_access", "false:1:1");
        store.receive("pack_published", "camp:1:"+MiniJsonWriter.write(create("camp","Camp","Author","EN",false,"Step","Check")));
        store.mainMenu(true);
        store.drain();
        eq(-1L,store.installedRevision(),"main menu must not acknowledge world data");
        store.mainMenu(false);
        store.multiplayer(true);
        store.drain();
        eq(1L,store.installedRevision(),"early MP catalog must be accepted");
        check(store.getSnapshot().book().quests().containsKey("camp"),"MP publication was discarded before login");
        check(store.getSnapshot().book().quests().containsKey("field"),"server-approved disk pack was discarded before login");
        passed++;
    }

    /** P1-9: Routine snapshots must preserve queued clicks; catalog changes invalidate stale clicks; mainMenu(true) must not race MainThread current session. */
    private static void routineSnapshotPreservesClicks() throws Exception {
        var store = new LiveProgressStore();
        store.reloadFromDisk(MOD, Set.of());
        store.receive("admin_snapshot", "f:user=Alex;");
        store.receive("editor_access", "true:0:0");
        store.drain();
        eq(0L, store.installedRevision(), "P1-9: initial sync");

        // Player queues a gameplay click and a local chat notice, then a routine snapshot arrives (same revision, no catalog change).
        store.claimAll();
        store.action("local_chat", "hi");
        store.receive("admin_snapshot", "f:user=Alex;f:title=Scout;");
        eq(-1L, store.installedRevision(), "P1-9: snapshot pending");

        // poll() before drain() must deliver catalog-independent intents and peek/hold gameplay clicks (NOT drop them!).
        eq("local_chat:hi", store.poll(), "P1-9: local intent blocked during snapshot");
        eq(null, store.poll(), "P1-9: gameplay click leaked before snapshot drained");

        // Drain routine snapshot with unchanged catalog revision -> queued click MUST survive!
        store.receive("editor_access", "true:0:0");
        store.drain();
        eq(0L, store.installedRevision(), "P1-9: routine snapshot accepted");
        eq("claim_all", store.poll(), "P1-9: routine snapshot wiped queued player click");

        // Mid-frame click after routine snapshot arrived on MainThread must also survive drain.
        store.receive("admin_snapshot", "f:user=Alex;");
        store.claimAll();
        store.receive("editor_access", "true:0:0");
        store.drain();
        eq("claim_all", store.poll(), "P1-9: mid-frame click lost during routine snapshot");

        // Real catalog revision change MUST still wipe stale queued clicks.
        var added = create("extra_rev", "Title", "Author", "EN", false, "Step", "Check");
        store.claimAll();
        store.receive("admin_snapshot", "f:user=Alex;");
        store.receive("editor_access", "true:1:1");
        store.receive("pack_published", "extra_rev:1:" + MiniJsonWriter.write(added));
        store.drain();
        eq(1L, store.installedRevision(), "P1-9: new revision installed");
        eq(null, store.poll(), "P1-9: stale click survived real catalog revision change");

        // RenderThread mainMenu(true) must NOT clobber MainThread's current session via disconnect().
        store.mainMenu(true);
        store.drain();
        store.receive("snapshot", "f:user=Alex;");
        store.receive("editor_access", "false:0:0");
        store.mainMenu(false);
        store.drain();
        eq(0L, store.installedRevision(), "P1-9: mainMenu reset lost concurrent MainThread receive");
        passed++;
    }

    /** P1-4: Windows reserved device names must be rejected in PackWriter & PackTransfer. */
    private static void windowsReservedDeviceNames() throws Exception {
        for (String bad : List.of("con", "prn", "aux", "nul", "com1", "com9", "lpt1", "lpt9")) {
            check(PackWriter.isReservedWindowsName(bad), "P1-4: should flag " + bad);
            check(PackWriter.isReservedWindowsName(bad.toUpperCase(Locale.ROOT)), "P1-4: case-insensitive " + bad);
            reject(() -> PackWriter.id(bad), "PackWriter.id(" + bad + ")");
        }
        check(!PackWriter.isReservedWindowsName("com0"), "com0 is not a DOS device");
        check(!PackWriter.isReservedWindowsName("con_pack"), "con_pack should remain valid");
        eq("con_pack", PackWriter.id("con_pack"), "P1-4: non-reserved prefix allowed");

        var doc = copy(create("safe_pack", "Title", "Author", "EN", false, "Step", "Check"));
        doc.put("CON", new HashMap<>(lang(doc, "EN")));
        reject(() -> PackWriter.files(doc), "PackWriter.files with lang/CON.json");
        doc.remove("CON");

        // Craft ZIPs containing reserved Windows names.
        var valid = new LinkedHashMap<String, byte[]>();
        for (var entry : PackWriter.files(doc).entrySet()) {
            if (entry.getValue() != null) {
                valid.put(entry.getKey(), MiniJsonWriter.write(entry.getValue()).getBytes(UTF_8));
            }
        }
        Path zip = root.resolve("reserved.zip");

        var badLang = new LinkedHashMap<>(valid);
        badLang.put("lang/NUL.json", "{\"name\":\"bad\"}".getBytes(UTF_8));
        archive(zip, badLang);
        reject(() -> PackTransfer.read(zip), "ZIP with lang/NUL.json");

        var badChapter = new LinkedHashMap<>(valid);
        badChapter.put("chapters/aux.json", "{\"id\":\"aux\",\"quests\":[{}]}".getBytes(UTF_8));
        archive(zip, badChapter);
        reject(() -> PackTransfer.read(zip), "ZIP with chapters/aux.json");

        var badFolder = new LinkedHashMap<String, byte[]>();
        for (var e : valid.entrySet()) badFolder.put("nul/" + e.getKey(), e.getValue());
        archive(zip, badFolder);
        reject(() -> PackTransfer.read(zip), "ZIP with nul/ pack folder");

        // Share code containing reserved Windows language code.
        var payload = new TreeMap<String, Object>(Map.of(
                "version", 1,
                "kind", "quest",
                "data", copy(find(find(doc, "chapters", "safe_pack"), "quests", "safe_pack")),
                "tables", List.of(),
                "lang", Map.of("AUX", Map.of("step", "Step", "check", "Check"))));
        var crc = new CRC32();
        crc.update(new EditSession(payload).wireJson().getBytes(UTF_8));
        payload.put("crc32", crc.getValue());
        var out = new ByteArrayOutputStream();
        try (var gz = new GZIPOutputStream(out)) { gz.write(new EditSession(payload).wireJson().getBytes(UTF_8)); }
        String code = "KXQ1:" + Base64.getEncoder().encodeToString(out.toByteArray());
        reject(() -> PackTransfer.paste(doc, "safe_pack", code), "KXQ1 with AUX language");
        passed++;
    }

    /** P1-5: MiniJson node cap, PackTransfer.decode 256 KiB cap, canonical Base64, streaming ZIP validation. */
    private static void transferAndJsonHardening() throws Exception {
        // MiniJson node limit
        StringBuilder arr = new StringBuilder("[");
        for (int i = 0; i < 600; i++) {
            if (i > 0) arr.append(',');
            arr.append('0');
        }
        arr.append(']');
        reject(() -> MiniJson.parse(arr.toString(), 500), "MiniJson custom node limit");
        check(((List<?>) MiniJson.parse(arr.toString(), 700)).size() == 600, "MiniJson within node limit");

        // PackTransfer.decode 256 KiB clipboard text cap
        var doc = copy(create("clip", "Title", "Author", "EN", false, "Step", "Check"));
        reject(() -> PackTransfer.paste(doc, "clip", "KXQ1:" + "A".repeat(256 * 1024)), "decode > 256 KiB KXQ1");
        reject(() -> PackTransfer.paste(doc, "clip", "{" + " ".repeat(256 * 1024) + "}"), "decode > 256 KiB raw JSON");

        // Non-canonical Base64 (trailing non-zero bits in padded quantum)
        String validCode = PackTransfer.share(doc, "quest", "clip");
        check(validCode.startsWith("KXQ1:"), "valid KXQ1 share");
        check(!PackTransfer.paste(doc,"clip",validCode).equals(doc),"generated share code can be pasted");
        var longDoc=copy(doc);
        var quest=rows(rows(longDoc,"chapters").getFirst(),"quests").getFirst();
        quest.put("descKey","long_desc");
        for (String code:List.of("EN","FR","DE","ES","RU","PL","IT","NL","SV")) {
            if (!longDoc.containsKey(code)) longDoc.put(code,new HashMap<String,String>());
            lang(longDoc,code).put("long_desc","a".repeat(60*1024));
        }
        reject(()->PackTransfer.share(longDoc,"quest","clip"),"writer rejects content beyond decoder limit");
        reject(() -> PackTransfer.paste(doc, "clip", "KXQ1:AB=="), "non-canonical Base64 trailing bits");
        reject(() -> PackTransfer.paste(doc, "clip", "KXQ1:AAAA\n"), "non-canonical Base64 whitespace");

        // Inflated gzip bomb (>512 KiB) inside small KXQ1 code
        var bomb = new ByteArrayOutputStream();
        try (var gz = new GZIPOutputStream(bomb)) { gz.write(new byte[600 * 1024]); }
        String bombCode = "KXQ1:" + Base64.getEncoder().encodeToString(bomb.toByteArray());
        check(bombCode.length() < 4096, "gzip bomb compact");
        reject(() -> PackTransfer.paste(doc, "clip", bombCode), "decode > 512 KiB inflated gzip");

        // Streaming ZIP validation rejects malformed entry immediately and rejects node-bomb ZIP
        Path zip = root.resolve("nodebomb.zip");
        var valid = new LinkedHashMap<String, byte[]>();
        for (var entry : PackWriter.files(doc).entrySet()) {
            if (entry.getValue() != null) {
                valid.put(entry.getKey(), MiniJsonWriter.write(entry.getValue()).getBytes(UTF_8));
            }
        }
        var badLang = new LinkedHashMap<>(valid);
        badLang.put("lang/DE.json", "{\"a\":123}".getBytes(UTF_8));
        archive(zip, badLang);
        reject(() -> PackTransfer.read(zip), "streaming ZIP rejects non-string translation");

        var nodeBomb = new LinkedHashMap<>(valid);
        StringBuilder huge = new StringBuilder("{");
        for (int i = 0; i < 60_000; i++) {
            if (i > 0) huge.append(',');
            huge.append("\"k").append(i).append("\":\"v\"");
        }
        huge.append('}');
        byte[] hugeBytes = huge.toString().getBytes(UTF_8);
        for (int i = 0; i < 10; i++) nodeBomb.put("lang/Z" + (char) ('A' + i) + ".json", hugeBytes);
        archive(zip, nodeBomb);
        reject(() -> PackTransfer.read(zip), "cumulative archive JSON node cap");
        passed++;
    }

    /** P2-1: PackWriter.install overwrite + commit prunes stale <pack>-<UUID>.bak directories. */
    private static void packWriterBackupPruning() throws Exception {
        Path cache = Files.createDirectory(root.resolve("prune_cache"));
        var v1 = copy(create("camp", "V1", "Author", "EN", false, "Step", "Check"));
        PackWriter.install(cache, "camp", v1, false, false).commit();
        Path packsRoot = PackWriter.users(cache);

        for (int i = 2; i <= 5; i++) {
            var next = copy(v1);
            lang(next, "EN").put("name", "V" + i);
            PackWriter.install(cache, "camp", next, true, false).commit();
        }
        List<String> bakDirs;
        try (var stream = Files.list(packsRoot)) {
            bakDirs = stream.map(p -> p.getFileName().toString())
                    .filter(name -> name.startsWith("camp") && name.endsWith(".bak"))
                    .sorted().toList();
        }
        eq(List.of("camp.bak"), bakDirs, "P2-1: leaked <pack>-<UUID>.bak directories");
        eq("V4", lang(PackLoader.document(packsRoot.resolve("camp.bak")), "EN").get("name"),
                "P2-1: camp.bak should retain the immediately previous revision");
        eq("V5", lang(PackLoader.document(packsRoot.resolve("camp")), "EN").get("name"),
                "P2-1: active camp dir should be latest revision");
        Path rejected=Files.createDirectory(packsRoot.resolve(".rejected-unrelated.bak"));
        Files.writeString(rejected.resolve("draft.json"),"unsaved draft");
        var candidate=PackWriter.install(cache,"camp",v1,true,false);
        var primary=candidate.getClass().getDeclaredField("primaryBackup"); primary.setAccessible(true);
        var backup=candidate.getClass().getDeclaredField("backupDir"); backup.setAccessible(true);
        Path latest=(Path)backup.get(candidate);
        primary.set(candidate,Files.writeString(packsRoot.resolve("blocked"),"blocked").resolve("camp.bak"));
        candidate.commit();
        eq("V5",lang(PackLoader.document(latest),"EN").get("name"),"retain complete backup if promotion fails");
        eq("unsaved draft",Files.readString(rejected.resolve("draft.json")),"unrelated rejected draft survives");
        passed++;
    }

    /** P1-12 & P2-8: LootSpotInfo.humanize parity & volatile suppressAutoclaim mirror. */
    private static void humanizeAndVolatilePrefs() {
        eq("Custom Gear Box", RecipeIndex.LootSpotInfo.humanize("CustomGearBox"), "P1-12: humanize CamelCase");
        eq("PDF Reader", RecipeIndex.LootSpotInfo.humanize("PDFReader"), "P1-12: humanize acronym");
        eq("Vehicle / Trunk", RecipeIndex.LootSpotInfo.humanize("Vehicle:Trunk"), "P1-12: humanize colon");

        var store = new LiveProgressStore();
        eq(null, store.suppressAutoclaimState(), "P2-8: unset before prefs load");
        store.suppressAutoclaim(true);
        eq(Boolean.TRUE, store.suppressAutoclaimState(), "P2-8: volatile mirror updated");
        store.action("suppress_autoclaim", "false");
        eq(Boolean.FALSE, store.suppressAutoclaimState(), "P2-8: action updates volatile mirror immediately");
        passed++;
    }

    /** P1-7 & P2-15: GLFW callback re-chain guard & ModPathResolver unescaped-space URL handling. */
    private static void overlayAndPathGuards() throws Exception {
        // Test ModPathResolver.toPath(URL) with unescaped spaces when runtime classes are on classpath.
        try {
            Class<?> resolver = Class.forName("io.github.xhthc.knoxquest.runtime.ModPathResolver");
            Method toPath = resolver.getMethod("toPath", URL.class);
            @SuppressWarnings("deprecation")
            URL spaced = new URL("file:/C:/Program Files/Project Zomboid/42/media/java/client/KnoxQuest_Client.jar");
            Path resolved = (Path) toPath.invoke(null, spaced);
            check(resolved != null && resolved.toString().contains("Program Files"),
                    "P2-15: ModPathResolver.toPath failed on unescaped spaces: " + resolved);
            passed++;
        } catch (ClassNotFoundException ignored) {
            // Pure-core run without PZ classpath; executed in full test pass below.
        }

        try {
            Class<?> overlay = Class.forName("io.github.xhthc.knoxquest.ui.KnoxQuestOverlay");
            Method shouldRechain = overlay.getDeclaredMethod("shouldRechainCallbacks", long.class, long.class);
            shouldRechain.setAccessible(true);
            eq(false, shouldRechain.invoke(null, 42L, 42L), "P1-7: must NOT re-chain on same GLFW window");
            eq(false, shouldRechain.invoke(null, 42L, 0L), "P1-7: must NOT chain on null window 0");
            eq(true, shouldRechain.invoke(null, 0L, 42L), "P1-7: initial window must chain");
            eq(true, shouldRechain.invoke(null, 42L, 99L), "P1-7: genuinely new window must re-chain");
            passed++;
        } catch (ClassNotFoundException ignored) {
            // Pure-core run without PZ classpath; executed in full test pass below.
        }
    }

    private static void invalidClientPreferences() throws Exception {
        check(!ClientPrefs.validLanguage("CON") && !ClientPrefs.validLanguage("NUL"), "P1-4: reserved language");
        check(ClientPrefs.validLanguage("PTBR"), "P1-4: valid language");
        var defaults = new ClientPrefs();
        Path prefs = root.resolve("prefs.json");
        var messages = new ByteArrayOutputStream();
        var stderr = System.err;
        try (var capture = new PrintStream(messages, true, UTF_8)) {
            System.setErr(capture);
            eq(defaults, ClientPrefs.load(prefs, defaults), "missing prefs use defaults");
            eq(0, messages.size(), "missing prefs are normal on first launch");
            Files.writeString(prefs, "{");
            eq(defaults, ClientPrefs.load(prefs, defaults), "corrupt prefs use defaults");
            eq(defaults, ClientPrefs.load(prefs, defaults), "corrupt prefs can be loaded again");
            eq(1L, messages.toString(UTF_8).lines().filter(line -> line.contains("prefs.json")).count(), "warn once for corrupt prefs");
        } finally { System.setErr(stderr); }
        passed += 2;
    }

    private static void fluidReadingIsSeparateFromCompletion() {
        var store = new LiveProgressStore();
        store.reloadFromDisk(MOD, Set.of());
        store.receive("snapshot", "");
        store.receive("progress_delta", "v:v_first_drink:step_1=900");
        store.drain();
        var snap = store.getSnapshot();
        eq(900, snap.progress().get("v:v_first_drink:step_1"), "fluid reading in milliliters");
        eq(null, snap.progress().get("v_first_drink:step_1"), "fluid reading cannot complete a task");
        store.receive("quest_reset", "v_first_drink");
        store.drain();
        eq(null, store.getSnapshot().progress().get("v:v_first_drink:step_1"), "reset clears fluid reading");
        passed++;
    }

    public static void main(String[] args) throws Exception {
        root = Files.createTempDirectory("knoxquest-hardening-");
        try {
            mainMenuToInGameDeadlock();
            earlyMultiplayerCatalog();
            routineSnapshotPreservesClicks();
            windowsReservedDeviceNames();
            transferAndJsonHardening();
            packWriterBackupPruning();
            humanizeAndVolatilePrefs();
            overlayAndPathGuards();
            invalidClientPreferences();
            fluidReadingIsSeparateFromCompletion();
            System.out.println("[PASS] HardeningTests: " + passed + " checks");
        } finally {
            try (var walk = Files.walk(root)) {
                for (var p : walk.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
            }
        }
    }
}
