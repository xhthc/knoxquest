package io.github.xhthc.knoxquest.core;

import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Immutable data models for KnoxQuest themes, chapters, quests, and RenderThread snapshots.
 */
public final class QuestModel {
    private QuestModel() {
    }

    public enum QuestState {
        LOCKED,
        AVAILABLE,
        COMPLETE,
        CLAIMED
    }

    /**
     * Converts "#RRGGBB" or "#RRGGBBAA" to ImGui packed ABGR (0xAABBGGRR).
     */
    public static int parseHexAbgr(String hex, int fallbackAbgr) {
        if (hex == null) {
            return fallbackAbgr;
        }
        String s = hex.trim();
        if (s.startsWith("#")) {
            s = s.substring(1);
        }
        if (s.length() != 6 && s.length() != 8) {
            return fallbackAbgr;
        }
        try {
            int r = Integer.parseInt(s.substring(0, 2), 16);
            int g = Integer.parseInt(s.substring(2, 4), 16);
            int b = Integer.parseInt(s.substring(4, 6), 16);
            int a = s.length() == 8 ? Integer.parseInt(s.substring(6, 8), 16) : 255;
            return ((a & 0xFF) << 24) | ((b & 0xFF) << 16) | ((g & 0xFF) << 8) | (r & 0xFF);
        } catch (NumberFormatException ex) {
            return fallbackAbgr;
        }
    }

    public static int withAlpha(int abgr, int alpha0To255) {
        return (abgr & 0x00FFFFFF) | ((alpha0To255 & 0xFF) << 24);
    }

    public static final class ThemeData {
        public final String name;
        public final int canvasBg;
        public final int canvasGrid;
        public final int panelBg;
        public final int panelElevated;
        public final int borderSubtle;
        public final int borderStrong;
        public final int textPrimary;
        public final int textSecondary;
        public final int textMuted;
        public final int accentPrimary;
        public final int stateLocked;
        public final int stateAvailable;
        public final int stateInProgress;
        public final int stateClaimable;
        public final int stateCompleted;
        public final int edgeLocked;
        public final int edgeUnlocked;
        public final int edgeCompleted;
        public final String fontFile;
        public final float baseSizePx;
        public final float titleSizePx;
        public final float labelSizePx;
        public final String defaultShape;
        public final float baseNodeSizePx;
        public final float borderThicknessPx;
        public final float edgeThicknessPx;
        public final boolean reducedMotionDefault;
        public final float hoverScale;

        public ThemeData(
                String name,
                int canvasBg, int canvasGrid, int panelBg, int panelElevated,
                int borderSubtle, int borderStrong,
                int textPrimary, int textSecondary, int textMuted, int accentPrimary,
                int stateLocked, int stateAvailable, int stateInProgress, int stateClaimable, int stateCompleted,
                int edgeLocked, int edgeUnlocked, int edgeCompleted,
                String fontFile, float baseSizePx, float titleSizePx, float labelSizePx,
                String defaultShape, float baseNodeSizePx, float borderThicknessPx, float edgeThicknessPx,
                boolean reducedMotionDefault, float hoverScale) {
            this.name = name;
            this.canvasBg = canvasBg;
            this.canvasGrid = canvasGrid;
            this.panelBg = panelBg;
            this.panelElevated = panelElevated;
            this.borderSubtle = borderSubtle;
            this.borderStrong = borderStrong;
            this.textPrimary = textPrimary;
            this.textSecondary = textSecondary;
            this.textMuted = textMuted;
            this.accentPrimary = accentPrimary;
            this.stateLocked = stateLocked;
            this.stateAvailable = stateAvailable;
            this.stateInProgress = stateInProgress;
            this.stateClaimable = stateClaimable;
            this.stateCompleted = stateCompleted;
            this.edgeLocked = edgeLocked;
            this.edgeUnlocked = edgeUnlocked;
            this.edgeCompleted = edgeCompleted;
            this.fontFile = fontFile;
            this.baseSizePx = baseSizePx;
            this.titleSizePx = titleSizePx;
            this.labelSizePx = labelSizePx;
            this.defaultShape = defaultShape;
            this.baseNodeSizePx = baseNodeSizePx;
            this.borderThicknessPx = borderThicknessPx;
            this.edgeThicknessPx = edgeThicknessPx;
            this.reducedMotionDefault = reducedMotionDefault;
            this.hoverScale = hoverScale;
        }

        public static ThemeData defaults() {
            return new ThemeData(
                    "KnoxQuest Dark Slate (Fallback)",
                    parseHexAbgr("#11151C", 0xFF1C1511),
                    parseHexAbgr("#1B222E", 0xFF2E221B),
                    parseHexAbgr("#171C26", 0xFF261C17),
                    parseHexAbgr("#202736", 0xFF362720),
                    parseHexAbgr("#2B3447", 0xFF47342B),
                    parseHexAbgr("#3E4C66", 0xFF664C3E),
                    parseHexAbgr("#E8EEF7", 0xFFF7EEE8),
                    parseHexAbgr("#A7B4C9", 0xFFC9B4A7),
                    parseHexAbgr("#6E7C94", 0xFF947C6E),
                    parseHexAbgr("#4EA1FF", 0xFFFFA14E),
                    parseHexAbgr("#3B4252", 0xFF52423B),
                    parseHexAbgr("#4EA1FF", 0xFFFFA14E),
                    parseHexAbgr("#F59E0B", 0xFF0B9EF5),
                    parseHexAbgr("#10B981", 0xFF81B910),
                    parseHexAbgr("#22C55E", 0xFF5EC522),
                    parseHexAbgr("#2D3648", 0xFF48362D),
                    parseHexAbgr("#64748B", 0xFF8B7464),
                    parseHexAbgr("#22C55E", 0xFF5EC522),
                    "media/fonts/ui-regular.ttf",
                    15f, 20f, 13f,
                    "rounded_square", 48f, 2.0f, 2.5f,
                    false, 1.06f
            );
        }
    }

    public static final class TaskSpec {
        public final String id;
        public final String type;
        public final String summary;

        public TaskSpec(String id, String type, String summary) {
            this.id = id;
            this.type = type;
            this.summary = summary;
        }
    }

    public static final class RewardSpec {
        public final String id;
        public final String type;
        public final String summary;

        public RewardSpec(String id, String type, String summary) {
            this.id = id;
            this.type = type;
            this.summary = summary;
        }
    }

    public static final class QuestNode {
        public final String id;
        public final String titleKey;
        public final String descKey;
        public final String icon;
        public final String shape;
        public final float size;
        public final float x;
        public final float y;
        public final List<String> dependencies;
        public final String dependencyRequirement;
        public final List<TaskSpec> tasks;
        public final List<RewardSpec> rewards;

        public QuestNode(
                String id, String titleKey, String descKey, String icon,
                String shape, float size, float x, float y,
                List<String> dependencies, String dependencyRequirement,
                List<TaskSpec> tasks, List<RewardSpec> rewards) {
            this.id = id;
            this.titleKey = titleKey;
            this.descKey = descKey;
            this.icon = icon;
            this.shape = shape;
            this.size = size;
            this.x = x;
            this.y = y;
            this.dependencies = Collections.unmodifiableList(dependencies);
            this.dependencyRequirement = dependencyRequirement;
            this.tasks = Collections.unmodifiableList(tasks);
            this.rewards = Collections.unmodifiableList(rewards);
        }
    }

    public static final class ChapterData {
        public final String id;
        public final String groupId;
        public final String titleKey;
        public final String titleFallback;
        public final String icon;
        public final int order;
        public final String defaultShape;
        public final List<QuestNode> quests;
        public final Map<String, QuestNode> questById;

        public ChapterData(
                String id, String groupId, String titleKey, String titleFallback,
                String icon, int order, String defaultShape, List<QuestNode> quests) {
            this.id = id;
            this.groupId = groupId;
            this.titleKey = titleKey;
            this.titleFallback = titleFallback;
            this.icon = icon;
            this.order = order;
            this.defaultShape = defaultShape;
            this.quests = Collections.unmodifiableList(quests);
            Map<String, QuestNode> index = new LinkedHashMap<>();
            for (QuestNode q : quests) {
                index.put(q.id, q);
            }
            this.questById = Collections.unmodifiableMap(index);
        }
    }

    /**
     * Immutable snapshot swapped atomically between disk loader and RenderThread.
     */
    public static final class RenderSnapshot {
        public final long revision;
        public final long loadedAtMs;
        public final Path modRoot;
        public final ThemeData theme;
        public final List<ChapterData> chapters;
        public final Map<String, String> enStrings;
        public final Map<String, String> ruStrings;
        public final int totalNodes;
        public final int maxDagDepth;
        public final List<String> errors;

        public RenderSnapshot(
                long revision, long loadedAtMs, Path modRoot, ThemeData theme,
                List<ChapterData> chapters, Map<String, String> enStrings, Map<String, String> ruStrings,
                int totalNodes, int maxDagDepth, List<String> errors) {
            this.revision = revision;
            this.loadedAtMs = loadedAtMs;
            this.modRoot = modRoot;
            this.theme = theme;
            this.chapters = Collections.unmodifiableList(chapters);
            this.enStrings = Collections.unmodifiableMap(enStrings);
            this.ruStrings = Collections.unmodifiableMap(ruStrings);
            this.totalNodes = totalNodes;
            this.maxDagDepth = maxDagDepth;
            this.errors = Collections.unmodifiableList(errors);
        }

        public String tr(String key, String fallback, boolean russian) {
            if (key != null && !key.isEmpty()) {
                Map<String, String> primary = russian ? ruStrings : enStrings;
                String val = primary.get(key);
                if (val != null && !val.isEmpty()) {
                    return val;
                }
                String enVal = enStrings.get(key);
                if (enVal != null && !enVal.isEmpty()) {
                    return enVal;
                }
            }
            return fallback != null && !fallback.isEmpty() ? fallback : (key != null ? key : "");
        }
    }
}
