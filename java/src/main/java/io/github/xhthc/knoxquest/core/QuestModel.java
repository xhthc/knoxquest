package io.github.xhthc.knoxquest.core;

import java.nio.file.Path;
import java.util.*;

public final class QuestModel {
    private QuestModel() {}

    public enum QuestState {
        LOCKED, AVAILABLE, IN_PROGRESS, COMPLETE_UNCLAIMED, CLAIMED, EXCLUDED;
        public boolean blocked() { return this==LOCKED || this==EXCLUDED; }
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

    private static double linear(int channel) {
        double c=(channel&255)/255.;
        return c<=.04045 ? c/12.92 : Math.pow((c+.055)/1.055,2.4);
    }
    private static double luminance(int c) { return .05+.2126*linear(c)+.7152*linear(c>>8)+.0722*linear(c>>16); }
    public static int readable(int color,int surface) {
        return contrast(color,surface,4.5,luminance(surface)>.229?0:255);
    }
    public static int canvasEdge(int color,int bg,float opacity,int rim) {
        // Include both hairlines at a tile intersection over the worst world backdrop.
        int world=luminance(bg)>.229?0:255, surface=0xff000000;
        for (int shift=0;shift<24;shift+=8) {
            int base=Math.round((bg>>shift&255)*opacity+world*(1-opacity)), channel=base;
            for (int i=0;i<2;i++) channel=Math.round(channel+((rim>>shift&255)-channel)*40/255f);
            surface|=(world==255?Math.max(base,channel):Math.min(base,channel))<<shift;
        }
        return contrast(color,surface,3.1,world);
    }
    private static int contrast(int color,int surface,double minimum,int target) {
        double bg=luminance(surface);
        int result=color;
        for (int step=1;step<=16;step++) {
            double ratio=luminance(result)/bg;
            if (target==255?ratio>=minimum:ratio<=1/minimum) break;
            result=0xff000000;
            for (int shift=0;shift<24;shift+=8)
                result|=(((color>>shift&255)*(16-step)+target*step)/16)<<shift;
        }
        return result;
    }

    public record FontFiles(String heading, String body, String bold) {}
    public record ThemeData(String themePreset, Map<String,FontFiles> fonts, float baseSizePx, float titleSizePx,
            float labelSizePx, String defaultShape, float baseNodeSizePx, float borderThicknessPx, float edgeThicknessPx,
            String edgeStyle, boolean reducedMotionDefault, float hoverScale, Map<String,Map<String,Integer>> presets,
            Map<String,Integer> tagColors) {
        public Map<String,Integer> palette() { return presets.get(themePreset); }
        public int color(String key) { return palette().getOrDefault(key, 0xff808080); }
    }
    public record Pack(String id, String nameKey, String author, String version, int priority, List<String> requiresMods,
                       List<String> replacesPacks) {}
    public record Group(String id, String packId, String titleKey, int order, String icon, int accent, int titleColor,
                        boolean defaultCollapsed, List<String> requiresMods) {}
    public record Zone(String id, String labelKey, float x, float y, float w, float h, int tint,
                       String unlockQuestId, boolean hideUntilUnlocked) {
        public boolean contains(Node n) { return n.x>=x && n.x<=x+w && n.y>=y && n.y<=y+h; }
    }
    public record EmergencyItem(String packId,String id,String item,String labelKey,int count,int cooldownSeconds) {}
    public record TaskSpec(String id, TaskType type, String labelKey, String hintKey, String icon, int target, boolean consume,
                           boolean optional, List<RewardSpec> bonusRewards, Map<String,Object> params) {}
    public record RewardSpec(String id, RewardType type, String labelKey, String hintKey, String icon, int count, String tableId,
                             boolean teamReward, float weight, Map<String,Object> params) {}
    public record RewardTable(String id, String titleKey, int rolls, List<RewardSpec> entries) {}
    public record Quest(String id, String chapterId, String titleKey, String subtitleKey, String descKey,
                        float size, String shape, String icon, boolean optional, String tier, List<String> dependencies,
                        String dependencyMode, int minRequiredDependencies, boolean hideUntilDepsComplete,
                        boolean hideDependencyLines, boolean hideLockIcon, boolean autoClaim, boolean repeatable,
                        int cooldownSeconds, String schedule, List<String> requiresMods, List<TaskSpec> tasks, List<RewardSpec> rewards,
                        float iconScale, boolean hideDependentLines, List<String> tags, boolean sequentialTasks,
                        int maxCompletableDependents, boolean hideExcludedDependents) {
        public float scale() { return size; }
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
    public record CanvasLabel(String id,String textKey,float x,float y,int color,float scale,boolean lockPosition,String clickQuestId) {}
    public record Chapter(String id, String groupId, String titleKey, String icon, int order, String defaultShape,
                          float defaultSize, int bgTint, boolean hideUntilUnlocked, List<String> requiresMods,
                          List<Zone> zones, List<Node> nodes, List<Edge> edges, int titleColor,
                          List<CanvasLabel> canvasLabels, String autofocusQuestId) {}
    public record Book(Path root, ThemeData theme, List<Pack> packs, List<Group> groups, List<Chapter> chapters,
                       Map<String,Quest> quests, Map<String,RewardTable> tables, Map<String,List<String>> unlocks,
                       Map<String,Map<String,String>> strings, Map<String,String> fallback, int depth, List<EmergencyItem> emergency) {
        public String tr(String key,String language) {
            String text=optional(key,language);
            return text.isEmpty()?key:text;
        }
        public String optional(String key,String language) {
            return strings.getOrDefault(language,Map.of()).getOrDefault(key,fallback.getOrDefault(key,"")).replace('\u2192','>');
        }
        public String title(String id,String language) {
            String text=optional("$title:"+id,language);
            return text.isEmpty()?id:text;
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
    public record Toast(String questId, long started, boolean ready, boolean chapter, Map<String,Integer> delivered,
                        boolean team, String optionalTask, String inviter) {
        public boolean optional() { return !optionalTask.isEmpty(); }
    }
    public record Count(int done, int total, int ready) {}
    public record Profile(String user,String name,String owner,String color,List<String> members,
                          Map<String,String> invites,String title,List<String> titles,List<String> onlinePlayers) {
        static final Profile EMPTY=new Profile("","","","",List.of(),Map.of(),"",List.of(),List.of());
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
        public boolean bonusReady(Toast toast) {
            if (state(toast.questId())!=QuestState.COMPLETE_UNCLAIMED) return false;
            var q=book.quests().get(toast.questId());
            for (var t:q.tasks()) if (t.id().equals(toast.optionalTask()) && value(q,t)>=t.target())
                for (var r:t.bonusRewards()) if (!claimed(q,r)) return true;
            return false;
        }
        public boolean shown(Zone z) { return !z.hideUntilUnlocked || state(z.unlockQuestId).done(); }
        public List<RewardSpec> rewards(Quest q) { return q.earned(progress); }
        public int value(Quest q, TaskSpec t) { return progress.getOrDefault(q.id + ":" + t.id, 0); }
        public List<TaskSpec> tasks(Quest q) {
            if (q.sequentialTasks) for (int i=0;i<q.tasks.size();i++) {
                var t=q.tasks.get(i);
                if (!t.optional && value(q,t)<t.target) return q.tasks.subList(0,i+1);
            }
            return q.tasks;
        }
        public List<String> wingIds(Quest q,int dir) {
            return (dir<0?q.dependencies:book.unlocks.getOrDefault(q.id,List.of())).stream().filter(visible::contains).toList();
        }
        public boolean claimed(Quest q, RewardSpec r) { return claimedRewards.contains(q.id+":"+r.id); }
        public int choice(Quest q, RewardSpec r) {
            int index=choices.getOrDefault(q.id+":"+r.id,-1);
            return index>=0 && r.type==RewardType.CHOICE && index<book.tables.get(r.tableId).entries.size()?index:-1;
        }
        public float fraction(Quest q) {
            if (state(q.id).done()) return 1;
            float sum = 0; int required=0;
            for (var t : q.tasks) if (!t.optional) { sum += (float)value(q,t) / t.target; required++; }
            return sum / Math.max(1,required);
        }
    }
}
