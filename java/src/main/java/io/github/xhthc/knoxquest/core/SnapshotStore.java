package io.github.xhthc.knoxquest.core;

import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import static io.github.xhthc.knoxquest.core.QuestModel.*;
import static io.github.xhthc.knoxquest.core.QuestModel.QuestState.*;

/** Single RenderThread writer, immutable snapshots for readers. No gameplay or inventory writes. */
public final class SnapshotStore implements ProgressStore {
    private final AtomicReference<RenderSnapshot> published = new AtomicReference<>();
    private final Set<String> claimed = new HashSet<>(), pins = new LinkedHashSet<>();
    private final Map<String,Integer> progress = new HashMap<>(), choices = new HashMap<>();
    private final Map<String,Camera> cameras = new HashMap<>();
    private final Deque<Toast> toasts = new ArrayDeque<>();
    private Book book;
    private long revision;
    private List<String> errors = List.of();
    private Filter filter = Filter.ALL;
    private String query = "";

    public RenderSnapshot getSnapshot() { return published.get(); }

    public RenderSnapshot reloadFromDisk(Path root, Set<String> mods) {
        try {
            var next = new PackLoader(mods).load(root);
            if (book != null) {
                for (var q : book.quests().values()) {
                    var replacement = next.quests().get(q.id());
                    if (!q.equals(replacement) || q.rewards().stream().anyMatch(r -> !Objects.equals(
                            book.tables().get(r.tableId()), next.tables().get(r.tableId())))) clear(q);
                }
            }
            book = next;
            pins.retainAll(book.quests().keySet());
            errors = List.of();
            revision++;
        } catch (Exception ex) {
            errors = List.of(ex.toString());
            if (book == null) book = new Book(root, PackLoader.theme(Map.of()), List.of(), List.of(), List.of(),
                    Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), 0);
        }
        return publish(false);
    }

    private void clear(Quest q) {
        claimed.remove(q.id());
        for (var t : q.tasks()) progress.remove(q.id()+":"+t.id());
        for (var r : q.rewards()) choices.remove(q.id()+":"+r.id());
        toasts.removeIf(t -> t.questId().equals(q.id()));
    }

    public void toggleCheck(String id, String task) {
        Quest q = book.quests().get(id);
        if (getSnapshot().state(id) == LOCKED || claimed.contains(id)) return;
        for (var t : q.tasks()) if (t.type() == TaskType.CHECKMARK && t.id().equals(task)) {
            String key = id+":"+task;
            if (progress.remove(key) == null) progress.put(key,1);
            publish(true);
        }
    }
    public void preview(String id) {
        if (getSnapshot().state(id) == LOCKED) return;
        Quest q = book.quests().get(id);
        if (getSnapshot().state(id).done()) clear(q);
        else for (var t : q.tasks()) progress.put(id+":"+t.id(), t.target());
        publish(true);
    }
    public void choose(String id, String reward, int index) {
        if (getSnapshot().state(id) != COMPLETE_UNCLAIMED) return;
        for (var r : book.quests().get(id).rewards()) if (r.id().equals(reward) && r.type() == RewardType.CHOICE
                && index >= 0 && index < book.tables().get(r.tableId()).entries().size()) {
            choices.put(id+":"+reward, index);
            publish(false);
        }
    }
    public void claim(String id) {
        var s = getSnapshot();
        if (s.state(id) != COMPLETE_UNCLAIMED) return;
        Quest q = book.quests().get(id);
        for (var r : q.rewards()) if (r.type() == RewardType.CHOICE && s.choice(q,r) < 0) return;
        claimed.add(id);
        publish(false);
    }
    public void claimAll() {
        var s = getSnapshot();
        for (var q : book.quests().values()) if (s.state(q.id()) == COMPLETE_UNCLAIMED && !q.choice()) claimed.add(q.id());
        publish(false);
    }
    public void pin(String id) {
        if (book.quests().containsKey(id) && !pins.remove(id)) pins.add(id);
        publish(false);
    }
    public void search(Filter next, String input) {
        if (filter == next && query.equals(input)) return;
        filter = next; query = input;
        publish(false);
    }
    public void remember(String chapter, Camera camera) {
        if (camera.equals(cameras.put(chapter,camera))) return;
        var s = getSnapshot();
        published.set(new RenderSnapshot(revision,book,errors,s.states(),s.progress(),s.choices(),s.counts(),s.claimable(),
                s.pinnedQuestIds(),s.toasts(),Map.copyOf(cameras),filter,query,s.results(),s.visible()));
    }

    private RenderSnapshot publish(boolean notify) {
        var states = new HashMap<String,QuestState>();
        int claimable = 0;
        for (var q : book.quests().values()) {
            String id = q.id();
            int done = 0;
            for (String parent : q.dependencies()) if (states.getOrDefault(parent,LOCKED).done()) done++;
            QuestState state = LOCKED;
            if (done < q.needed()) clear(q);
            else {
                boolean started = false, complete = true;
                for (TaskSpec t : q.tasks()) {
                    int n = progress.getOrDefault(id+":"+t.id(),0);
                    started |= n > 0;
                    if (!t.optional() && n < t.target()) complete = false;
                }
                if (complete && started) {
                    if (q.autoClaim() && !q.choice()) claimed.add(id);
                    state = claimed.contains(id) ? CLAIMED : COMPLETE_UNCLAIMED;
                    if (state == COMPLETE_UNCLAIMED && !q.choice()) claimable++;
                    if (notify && !getSnapshot().state(id).done()) {
                        if (toasts.size() >= 4) toasts.removeFirst();
                        toasts.add(new Toast(id,System.nanoTime(),state == COMPLETE_UNCLAIMED));
                    }
                } else state = started ? IN_PROGRESS : AVAILABLE;
            }
            states.put(id,state);
        }
        toasts.removeIf(t -> !states.getOrDefault(t.questId(),LOCKED).done());
        var results = new ArrayList<String>();
        var visible = new HashSet<String>();
        var counts = new HashMap<String,Count>();
        for (var c : book.chapters()) {
            int done = 0, total = 0, ready = 0;
            boolean unlocked = !c.hideUntilUnlocked();
            for (Node node : c.nodes()) if (!node.link()) {
                var q = node.quest();
                var state = states.get(q.id());
                unlocked |= state != LOCKED;
                if (!q.optional()) { total++; if (state.done()) done++; }
                if (state == COMPLETE_UNCLAIMED) ready++;
            }
            counts.put(c.id(),new Count(done,total,ready));
            if (!unlocked) continue;
            for (Node node : c.nodes()) if (!node.link()) {
                var q = node.quest();
                var state = states.get(q.id());
                if (q.hideUntilDepsComplete() && state == LOCKED) continue;
                visible.add(q.id());
                boolean hit = switch (filter) {
                    case ALL -> true;
                    case READY -> state == COMPLETE_UNCLAIMED;
                    case ACTIVE -> state == AVAILABLE || state == IN_PROGRESS;
                    case OPTIONAL -> q.optional();
                };
                if (hit && (query.isBlank() || matches(c,q))) results.add(q.id());
            }
        }
        var s = new RenderSnapshot(revision,book,errors,Map.copyOf(states),Map.copyOf(progress),Map.copyOf(choices),
                Map.copyOf(counts),claimable,List.copyOf(pins),List.copyOf(toasts),Map.copyOf(cameras),filter,query,
                List.copyOf(results),Set.copyOf(visible));
        published.set(s);
        return s;
    }

    private boolean matches(Chapter c, Quest q) {
        if (key(c.titleKey()) || key(q.titleKey()) || key(q.subtitleKey()) || fuzzy(q.icon())) return true;
        for (var t : q.tasks()) if (key(t.labelKey()) || key("IGUI_KnoxQuest_"+t.type()) || fuzzy(t.icon()) || fuzzy(t.type().name())) return true;
        for (var r : q.rewards()) {
            if (key(r.labelKey()) || fuzzy(r.icon())) return true;
            if (!r.tableId().isEmpty()) for (var e : book.tables().get(r.tableId()).entries()) if (fuzzy(e.icon()) || key(e.labelKey())) return true;
        }
        return false;
    }
    private boolean key(String k) { return fuzzy(book.tr(k,false)) || fuzzy(book.tr(k,true)); }
    private boolean fuzzy(String text) {
        String needle = query.strip().toLowerCase(Locale.ROOT);
        int i = 0;
        for (int j = 0; j < text.length(); j++) if (Character.toLowerCase(text.charAt(j)) == needle.charAt(i) && ++i == needle.length()) return true;
        return false;
    }
}
