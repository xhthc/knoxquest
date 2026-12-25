package io.github.xhthc.knoxquest.core;

import io.github.xhthc.knoxquest.core.QuestModel.ChapterData;
import io.github.xhthc.knoxquest.core.QuestModel.QuestNode;
import io.github.xhthc.knoxquest.core.QuestModel.RenderSnapshot;
import io.github.xhthc.knoxquest.core.QuestModel.RewardSpec;
import io.github.xhthc.knoxquest.core.QuestModel.TaskSpec;
import io.github.xhthc.knoxquest.core.QuestModel.ThemeData;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Loads external KnoxQuest JSON files (theme, example_pack, EN/RU translations) from disk
 * and validates DAG integrity (unique IDs, valid dependencies, no cycles, max depth).
 * Never throws out of {@link #loadFromModRoot(Path, long)}.
 */
public final class PackLoader {
    private PackLoader() {
    }

    public static RenderSnapshot loadFromModRoot(Path modRoot, long revision) {
        List<String> errors = new ArrayList<>();
        ThemeData theme = ThemeData.defaults();
        Map<String, String> enStrings = Collections.emptyMap();
        Map<String, String> ruStrings = Collections.emptyMap();
        List<ChapterData> chapters = new ArrayList<>();
        int totalNodes = 0;
        int maxDepth = 0;

        if (modRoot == null || !Files.isDirectory(modRoot)) {
            errors.add("Mod root directory not found: " + modRoot);
            return new RenderSnapshot(revision, System.currentTimeMillis(), modRoot, theme,
                    chapters, enStrings, ruStrings, 0, 0, errors);
        }

        Path mediaDir = modRoot.resolve("media");
        Path dataDir = mediaDir.resolve("data");

        // 1. Load theme.json
        Path themeFile = dataDir.resolve("theme.json");
        if (Files.isRegularFile(themeFile)) {
            try {
                Map<String, Object> obj = MiniJson.parseObject(readUtf8(themeFile));
                theme = parseTheme(obj);
            } catch (Exception ex) {
                errors.add("theme.json: " + ex.getMessage());
            }
        } else {
            errors.add("Missing theme.json at " + themeFile);
        }

        // 2. Load EN / RU IG_UI.json translations
        Path trBase = mediaDir.resolve("lua").resolve("shared").resolve("Translate");
        enStrings = loadTranslationMap(trBase.resolve("EN").resolve("IG_UI.json"), "EN/IG_UI.json", errors);
        ruStrings = loadTranslationMap(trBase.resolve("RU").resolve("IG_UI.json"), "RU/IG_UI.json", errors);

        // 3. Load external pack (example_pack)
        Path packDir = dataDir.resolve("example_pack");
        if (!Files.isDirectory(packDir)) {
            errors.add("Missing pack directory: " + packDir);
        } else {
            loadPack(packDir, theme, chapters, errors);
        }

        // 4. Validate DAG across all loaded chapters
        DagCheckResult dag = validateDag(chapters);
        errors.addAll(dag.errors);
        totalNodes = dag.nodeCount;
        maxDepth = dag.maxDepth;

        return new RenderSnapshot(revision, System.currentTimeMillis(), modRoot, theme,
                chapters, enStrings, ruStrings, totalNodes, maxDepth, errors);
    }

    public static final class DagCheckResult {
        public final int nodeCount;
        public final int maxDepth;
        public final List<String> errors;

        public DagCheckResult(int nodeCount, int maxDepth, List<String> errors) {
            this.nodeCount = nodeCount;
            this.maxDepth = maxDepth;
            this.errors = Collections.unmodifiableList(errors);
        }
    }

    public static DagCheckResult validateDag(List<ChapterData> chapters) {
        List<String> errors = new ArrayList<>();
        Map<String, QuestNode> allNodes = new LinkedHashMap<>();
        for (ChapterData ch : chapters) {
            for (QuestNode q : ch.quests) {
                if (allNodes.containsKey(q.id)) {
                    errors.add("Duplicate quest id: " + q.id);
                } else {
                    allNodes.put(q.id, q);
                }
            }
        }

        for (QuestNode q : allNodes.values()) {
            for (String dep : q.dependencies) {
                if (q.id.equals(dep)) {
                    errors.add("Self-dependency on quest: " + q.id);
                } else if (!allNodes.containsKey(dep)) {
                    errors.add("Quest '" + q.id + "' depends on missing quest '" + dep + "'");
                }
            }
        }

        // 3-color DFS for cycle detection & longest-path depth computation
        Map<String, Integer> color = new HashMap<>(); // 0=unvisited, 1=visiting, 2=done
        Map<String, Integer> depth = new HashMap<>();
        int maxDepth = 0;
        for (String id : allNodes.keySet()) {
            if (color.getOrDefault(id, 0) == 0) {
                int d = dfsDepth(id, allNodes, color, depth, new ArrayList<>(), errors);
                if (d > maxDepth) {
                    maxDepth = d;
                }
            }
        }
        return new DagCheckResult(allNodes.size(), maxDepth, errors);
    }

    private static int dfsDepth(
            String id,
            Map<String, QuestNode> allNodes,
            Map<String, Integer> color,
            Map<String, Integer> depth,
            List<String> stack,
            List<String> errors) {
        color.put(id, 1);
        stack.add(id);
        int bestDep = 0;
        QuestNode node = allNodes.get(id);
        if (node != null) {
            for (String dep : node.dependencies) {
                if (!allNodes.containsKey(dep) || id.equals(dep)) {
                    continue;
                }
                int st = color.getOrDefault(dep, 0);
                if (st == 1) {
                    int idx = stack.indexOf(dep);
                    StringBuilder cycle = new StringBuilder();
                    for (int i = Math.max(0, idx); i < stack.size(); i++) {
                        cycle.append(stack.get(i)).append(" -> ");
                    }
                    cycle.append(dep);
                    errors.add("DAG cycle detected: " + cycle);
                } else if (st == 0) {
                    int dd = dfsDepth(dep, allNodes, color, depth, stack, errors);
                    if (dd > bestDep) {
                        bestDep = dd;
                    }
                } else {
                    int dd = depth.getOrDefault(dep, 1);
                    if (dd > bestDep) {
                        bestDep = dd;
                    }
                }
            }
        }
        stack.remove(stack.size() - 1);
        color.put(id, 2);
        int myDepth = bestDep + 1;
        depth.put(id, myDepth);
        return myDepth;
    }

    private static void loadPack(Path packDir, ThemeData theme, List<ChapterData> outChapters, List<String> errors) {
        Set<String> validGroups = new HashSet<>();
        Path cgFile = packDir.resolve("chapter_groups.json");
        if (Files.isRegularFile(cgFile)) {
            try {
                Map<String, Object> cg = MiniJson.parseObject(readUtf8(cgFile));
                for (Object item : asList(cg.get("groups"))) {
                    Map<String, Object> gm = asMap(item);
                    String gid = asString(gm.get("id"), "");
                    if (!gid.isEmpty()) {
                        validGroups.add(gid);
                    }
                }
            } catch (Exception ex) {
                errors.add("chapter_groups.json: " + ex.getMessage());
            }
        } else {
            errors.add("Missing chapter_groups.json");
        }

        // Validate reward tables JSON syntax
        Path rtDir = packDir.resolve("reward_tables");
        Set<String> rewardTables = new HashSet<>();
        if (Files.isDirectory(rtDir)) {
            for (Path file : listJsonFiles(rtDir, errors)) {
                try {
                    Map<String, Object> rt = MiniJson.parseObject(readUtf8(file));
                    String rid = asString(rt.get("id"), "");
                    if (!rid.isEmpty()) {
                        rewardTables.add(rid);
                    }
                } catch (Exception ex) {
                    errors.add(file.getFileName() + ": " + ex.getMessage());
                }
            }
        }

        Path chDir = packDir.resolve("chapters");
        if (!Files.isDirectory(chDir)) {
            errors.add("Missing chapters directory");
            return;
        }

        for (Path file : listJsonFiles(chDir, errors)) {
            try {
                Map<String, Object> ch = MiniJson.parseObject(readUtf8(file));
                String cid = asString(ch.get("id"), "");
                String gid = asString(ch.get("group_id"), "");
                if (!validGroups.isEmpty() && !validGroups.contains(gid)) {
                    errors.add("Chapter '" + cid + "' references unknown group_id '" + gid + "'");
                }
                String defShape = normalizeShape(asString(ch.get("default_quest_shape"), theme.defaultShape));
                List<QuestNode> nodes = new ArrayList<>();
                for (Object qObj : asList(ch.get("quests"))) {
                    Map<String, Object> qm = asMap(qObj);
                    String qid = asString(qm.get("id"), "");
                    if (qid.isEmpty()) {
                        errors.add(file.getFileName() + ": quest missing id");
                        continue;
                    }
                    List<String> deps = new ArrayList<>();
                    for (Object d : asList(qm.get("dependencies"))) {
                        if (d instanceof String) {
                            deps.add((String) d);
                        }
                    }
                    List<TaskSpec> tasks = new ArrayList<>();
                    for (Object tObj : asList(qm.get("tasks"))) {
                        Map<String, Object> tm = asMap(tObj);
                        String tid = asString(tm.get("id"), "task");
                        String ttype = asString(tm.get("type"), "checkmark");
                        tasks.add(new TaskSpec(tid, ttype, summarizeTask(ttype, tm)));
                    }
                    List<RewardSpec> rewards = new ArrayList<>();
                    for (Object rObj : asList(qm.get("rewards"))) {
                        Map<String, Object> rm = asMap(rObj);
                        String rid = asString(rm.get("id"), "reward");
                        String rtype = asString(rm.get("type"), "item");
                        if ("loot_crate".equals(rtype)) {
                            String tableId = asString(rm.get("table_id"), "");
                            if (!rewardTables.contains(tableId)) {
                                errors.add("Quest '" + qid + "' references unknown reward table '" + tableId + "'");
                            }
                        }
                        rewards.add(new RewardSpec(rid, rtype, summarizeReward(rtype, rm)));
                    }
                    nodes.add(new QuestNode(
                            qid,
                            asString(qm.get("title_key"), ""),
                            asString(qm.get("desc_key"), ""),
                            asString(qm.get("icon"), ""),
                            normalizeShape(asString(qm.get("shape"), defShape)),
                            asFloat(qm.get("size"), 1.0f),
                            asFloat(qm.get("x"), 0.0f),
                            asFloat(qm.get("y"), 0.0f),
                            deps,
                            asString(qm.get("dependency_requirement"), "all_completed"),
                            tasks,
                            rewards
                    ));
                }
                outChapters.add(new ChapterData(
                        cid,
                        gid,
                        asString(ch.get("title_key"), ""),
                        asString(ch.get("title_fallback"), cid),
                        asString(ch.get("icon"), ""),
                        asInt(ch.get("order"), 0),
                        defShape,
                        nodes
                ));
            } catch (Exception ex) {
                errors.add(file.getFileName() + ": " + ex.getMessage());
            }
        }
        outChapters.sort(Comparator.comparingInt((ChapterData c) -> c.order).thenComparing(c -> c.id));
    }

    private static String normalizeShape(String shape) {
        if ("rsquare".equals(shape)) {
            return "rounded_square";
        }
        return shape == null || shape.isEmpty() ? "rounded_square" : shape;
    }

    private static String summarizeTask(String type, Map<String, Object> tm) {
        if ("checkmark".equals(type)) {
            return "Checkmark (click to complete)";
        }
        if ("item".equals(type)) {
            return "Item: " + asString(tm.get("item"), "?") + " x" + asInt(tm.get("count"), 1);
        }
        if ("build".equals(type)) {
            return "Build: " + asString(tm.get("target"), "ANY") + " x" + asInt(tm.get("count"), 1);
        }
        return type + " x" + asInt(tm.get("count"), 1);
    }

    private static String summarizeReward(String type, Map<String, Object> rm) {
        if ("item".equals(type)) {
            return "Item: " + asString(rm.get("item"), "?") + " x" + asInt(rm.get("count"), 1);
        }
        if ("xp".equals(type)) {
            return "XP: " + asString(rm.get("perk"), "?") + " +" + asInt(rm.get("amount"), 0);
        }
        if ("loot_crate".equals(type)) {
            return "Loot Crate: " + asString(rm.get("table_id"), "?");
        }
        if ("choice".equals(type)) {
            return "Choice (" + asList(rm.get("choices")).size() + " options)";
        }
        return type;
    }

    private static ThemeData parseTheme(Map<String, Object> obj) {
        ThemeData d = ThemeData.defaults();
        Map<String, Object> pal = asMap(obj.get("palette"));
        Map<String, Object> typ = asMap(obj.get("typography"));
        Map<String, Object> nod = asMap(obj.get("nodes"));
        Map<String, Object> mot = asMap(obj.get("motion"));
        return new ThemeData(
                asString(obj.get("name"), d.name),
                QuestModel.parseHexAbgr(asString(pal.get("canvas_bg"), null), d.canvasBg),
                QuestModel.parseHexAbgr(asString(pal.get("canvas_grid"), null), d.canvasGrid),
                QuestModel.parseHexAbgr(asString(pal.get("panel_bg"), null), d.panelBg),
                QuestModel.parseHexAbgr(asString(pal.get("panel_elevated"), null), d.panelElevated),
                QuestModel.parseHexAbgr(asString(pal.get("border_subtle"), null), d.borderSubtle),
                QuestModel.parseHexAbgr(asString(pal.get("border_strong"), null), d.borderStrong),
                QuestModel.parseHexAbgr(asString(pal.get("text_primary"), null), d.textPrimary),
                QuestModel.parseHexAbgr(asString(pal.get("text_secondary"), null), d.textSecondary),
                QuestModel.parseHexAbgr(asString(pal.get("text_muted"), null), d.textMuted),
                QuestModel.parseHexAbgr(asString(pal.get("accent_primary"), null), d.accentPrimary),
                QuestModel.parseHexAbgr(asString(pal.get("state_locked"), null), d.stateLocked),
                QuestModel.parseHexAbgr(asString(pal.get("state_available"), null), d.stateAvailable),
                QuestModel.parseHexAbgr(asString(pal.get("state_in_progress"), null), d.stateInProgress),
                QuestModel.parseHexAbgr(asString(pal.get("state_claimable"), null), d.stateClaimable),
                QuestModel.parseHexAbgr(asString(pal.get("state_completed"), null), d.stateCompleted),
                QuestModel.parseHexAbgr(asString(pal.get("edge_locked"), null), d.edgeLocked),
                QuestModel.parseHexAbgr(asString(pal.get("edge_unlocked"), null), d.edgeUnlocked),
                QuestModel.parseHexAbgr(asString(pal.get("edge_completed"), null), d.edgeCompleted),
                asString(typ.get("font_file"), d.fontFile),
                asFloat(typ.get("base_size_px"), d.baseSizePx),
                asFloat(typ.get("title_size_px"), d.titleSizePx),
                asFloat(typ.get("label_size_px"), d.labelSizePx),
                normalizeShape(asString(nod.get("default_shape"), d.defaultShape)),
                asFloat(nod.get("base_size_px"), d.baseNodeSizePx),
                asFloat(nod.get("border_thickness_px"), d.borderThicknessPx),
                asFloat(nod.get("edge_thickness_px"), d.edgeThicknessPx),
                asBool(mot.get("reduced_motion_default"), d.reducedMotionDefault),
                asFloat(mot.get("hover_scale"), d.hoverScale)
        );
    }

    private static Map<String, String> loadTranslationMap(Path file, String label, List<String> errors) {
        if (!Files.isRegularFile(file)) {
            errors.add("Missing translation file: " + label);
            return Collections.emptyMap();
        }
        try {
            Map<String, Object> raw = MiniJson.parseObject(readUtf8(file));
            Map<String, String> out = new LinkedHashMap<>();
            for (Map.Entry<String, Object> e : raw.entrySet()) {
                if (e.getValue() instanceof String) {
                    out.put(e.getKey(), (String) e.getValue());
                }
            }
            return Collections.unmodifiableMap(out);
        } catch (Exception ex) {
            errors.add(label + ": " + ex.getMessage());
            return Collections.emptyMap();
        }
    }

    private static List<Path> listJsonFiles(Path dir, List<String> errors) {
        List<Path> files = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*.json")) {
            for (Path p : stream) {
                if (Files.isRegularFile(p)) {
                    files.add(p);
                }
            }
        } catch (IOException ex) {
            errors.add("Failed listing " + dir + ": " + ex.getMessage());
        }
        files.sort(Comparator.comparing(p -> p.getFileName().toString()));
        return files;
    }

    private static String readUtf8(Path file) throws IOException {
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object v) {
        return v instanceof Map ? (Map<String, Object>) v : Collections.emptyMap();
    }

    @SuppressWarnings("unchecked")
    private static List<Object> asList(Object v) {
        return v instanceof List ? (List<Object>) v : Collections.emptyList();
    }

    private static String asString(Object v, String def) {
        return v instanceof String ? (String) v : def;
    }

    private static float asFloat(Object v, float def) {
        return v instanceof Number ? ((Number) v).floatValue() : def;
    }

    private static int asInt(Object v, int def) {
        return v instanceof Number ? ((Number) v).intValue() : def;
    }

    private static boolean asBool(Object v, boolean def) {
        return v instanceof Boolean ? (Boolean) v : def;
    }
}
