package io.github.xhthc.knoxquest.core;

import java.nio.file.Path;
import java.util.*;

public final class QuestModel {
    private QuestModel() {}

    public enum QuestState {
        LOCKED, AVAILABLE, IN_PROGRESS, COMPLETE_UNCLAIMED, CLAIMED;
        public boolean done() { return this == COMPLETE_UNCLAIMED || this == CLAIMED; }
    }
    public enum TaskType { CHECKMARK, ITEM, FLUID, SKILL, KILL, CRAFT, BUILD, EAT, SURVIVE, ANIMAL,
        LOOT, VISIT, READ, FARM, FISH, HARVEST, REPAIR, DRIVE, HEAL, STAGE }
    public enum RewardType { ITEM, XP, CHOICE, RANDOM, ALL_TABLE, LOOT_CRATE, TITLE, RECIPE, TRAIT, MAP_REVEAL, STAGE }
    public enum Filter { ALL, READY, ACTIVE, OPTIONAL, REPEATABLE }
    public static final Set<String> SHAPES = Set.of("circle", "square", "rsquare", "diamond", "pentagon",
            "hexagon", "octagon", "heart", "gear", "none");

    public static int parseHexAbgr(String hex, int fallback) {
        if (hex == null || !hex.matches("#[a-fA-F0-9]{6}([a-fA-F0-9]{2})?")) return fallback;
        return Integer.reverseBytes(Integer.parseUnsignedInt(hex.substring(1) + (hex.length() == 7 ? "ff" : ""), 16));
    }
    public static int withAlpha(int color, int alpha) { return (color & 0xffffff) | (alpha << 24); }

    public record FontFiles(String heading, String body, String bold) {}
    public record ThemeData(Map<String,Integer> palette, Map<String,FontFiles> fonts, float baseSizePx, float titleSizePx,
            float labelSizePx, String defaultShape, float baseNodeSizePx, float borderThicknessPx, float edgeThicknessPx,
            String edgeStyle, boolean reducedMotionDefault, float hoverScale, Map<String,Map<String,Integer>> presets) {
        public int color(String key) { return palette.getOrDefault(key, 0xff808080); }
    }
    public record Pack(String id, String nameKey, String author, String version, int priority, List<String> requiresMods) {}
    public record Group(String id, String packId, String titleKey, int order, String icon, int accent,
                        boolean defaultCollapsed, List<String> requiresMods) {}
    public record Zone(String id, String labelKey, float x, float y, float w, float h, int tint,
                       String unlockQuestId, boolean hideUntilUnlocked) {
        public boolean contains(Node n) { return n.x>=x && n.x<=x+w && n.y>=y && n.y<=y+h; }
    }
    public record EmergencyItem(String packId,String id,String item,String labelKey,int count,int cooldownSeconds) {}
    public record TaskSpec(String id, TaskType type, String labelKey, String icon, int target, boolean consume,
                           boolean optional, List<RewardSpec> bonusRewards, Map<String,Object> params) {}
    public record RewardSpec(String id, RewardType type, String labelKey, String icon, int count, String tableId,
                             boolean teamReward, float weight, Map<String,Object> params) {}
    public record RewardTable(String id, String titleKey, int rolls, List<RewardSpec> entries) {}
    public record Quest(String id, String chapterId, String titleKey, String subtitleKey, String descKey,
                        float size, String shape, String icon, boolean optional, String tier, List<String> dependencies,
                        String dependencyMode, int minRequiredDependencies, boolean hideUntilDepsComplete,
                        boolean hideDependencyLines, boolean hideLockIcon, boolean autoClaim, boolean repeatable,
                        int cooldownSeconds, String schedule, List<String> requiresMods, List<TaskSpec> tasks, List<RewardSpec> rewards) {
        public float scale() { return size * (tier.equals("key") ? 1.24f : tier.equals("milestone") ? 1.14f : 1); }
        public int needed() {
            if (minRequiredDependencies > 0) return minRequiredDependencies;
            return dependencyMode.equals("one") ? Math.min(1, dependencies.size()) : dependencies.size();
        }
        public List<RewardSpec> earned(Map<String,Integer> progress) {
            List<RewardSpec> result=rewards;
            for (var t:tasks) if (!t.bonusRewards.isEmpty() && progress.getOrDefault(id+":"+t.id,0)>=t.target) {
                if (result==rewards) result=new ArrayList<>(rewards);
                result.addAll(t.bonusRewards);
            }
            return result;
        }
        public boolean choice(Map<String,Integer> progress) {
            for (var r:earned(progress)) if (r.type==RewardType.CHOICE) return true;
            return false;
        }
    }
    public record Node(Quest quest, float x, float y, boolean link) {}
    public record Edge(Node from, Node to) {}
    public record Chapter(String id, String groupId, String titleKey, String icon, int order, String defaultShape,
                          float defaultSize, int bgTint, boolean hideUntilUnlocked, List<String> requiresMods,
                          List<Zone> zones, List<Node> nodes, List<Edge> edges) {}
    public record Book(Path root, ThemeData theme, List<Pack> packs, List<Group> groups, List<Chapter> chapters,
                       Map<String,Quest> quests, Map<String,RewardTable> tables, Map<String,List<String>> unlocks,
                       Map<String,String> en, Map<String,String> ru, int depth, List<EmergencyItem> emergency) {
        public String tr(String key, boolean russian) {
            return (russian ? ru : en).getOrDefault(key, en.getOrDefault(key, key));
        }
        public String title(String id,boolean russian) {
            String key="$title:"+id;
            return (russian ? ru : en).getOrDefault(key,en.getOrDefault(key,id));
        }
        public Set<String> chain(String id) {
            var chain = new HashSet<String>();
            var pending = new ArrayDeque<String>();
            pending.add(id);
            while (!pending.isEmpty()) {
                var q = quests.get(pending.remove());
                if (q != null && chain.add(q.id())) pending.addAll(q.dependencies());
            }
            chain.addAll(unlocks.getOrDefault(id, List.of()));
            return chain;
        }
    }
    public record Camera(float panX, float panY, float zoom) {}
    public record Toast(String questId, long started, boolean ready) {}
    public record Count(int done, int total, int ready) {}
    public record Profile(String user,String name,String owner,String color,List<String> members,
                          Map<String,String> invites,String title,List<String> titles) {
        static final Profile EMPTY=new Profile("","","","",List.of(),Map.of(),"",List.of());
        public boolean leader() { return !owner.isEmpty() && owner.equals(user); }
    }
    public record RenderSnapshot(long revision, Book book, List<String> errors, Map<String,QuestState> states,
            Map<String,Integer> progress, Map<String,Integer> choices, Map<String,Count> counts, int claimable,
            List<String> pinnedQuestIds, List<Toast> toasts, Map<String,Camera> cameras,
            Filter filter, String query, List<String> results, Set<String> visible, Set<String> claimedRewards,
            Profile profile, Map<String,Long> deadlines) {
        public int remaining(String key,long nowNanos) {
            Long due=deadlines.get(key);
            return due==null ? 0 : (int)((Math.max(0,due-nowNanos)+999_999_999L)/1_000_000_000L);
        }
        public QuestState state(String id) { return states.getOrDefault(id, QuestState.LOCKED); }
        public boolean shown(Zone z) { return !z.hideUntilUnlocked || state(z.unlockQuestId).done(); }
        public List<RewardSpec> rewards(Quest q) { return q.earned(progress); }
        public int value(Quest q, TaskSpec t) { return progress.getOrDefault(q.id + ":" + t.id, 0); }
        public boolean claimed(Quest q, RewardSpec r) { return claimedRewards.contains(q.id+":"+r.id); }
        public int choice(Quest q, RewardSpec r) { return choices.getOrDefault(q.id + ":" + r.id, -1); }
        public float fraction(Quest q) {
            if (state(q.id).done()) return 1;
            float sum = 0; int required=0;
            for (var t : q.tasks) if (!t.optional) { sum += (float)value(q,t) / t.target; required++; }
            return sum / Math.max(1,required);
        }
    }
}
