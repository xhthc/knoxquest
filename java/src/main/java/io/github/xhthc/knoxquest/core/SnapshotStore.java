package io.github.xhthc.knoxquest.core;

import java.nio.file.Path;
import java.io.IOException;
import io.github.xhthc.knoxquest.editor.EditSession;
import io.github.xhthc.knoxquest.editor.PackWriter;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import static io.github.xhthc.knoxquest.core.QuestModel.*;
import static io.github.xhthc.knoxquest.core.QuestModel.QuestState.*;

/** Single RenderThread writer, immutable snapshots for readers. No gameplay or inventory writes. */
public class SnapshotStore implements ProgressStore {
    private final AtomicReference<RenderSnapshot> published = new AtomicReference<>();
    private final Set<String> claimed = new HashSet<>(), pins = new LinkedHashSet<>();
    final Map<String,Integer> progress = new HashMap<>(), choices = new HashMap<>();
    final Set<String> claimedRewards = new HashSet<>();
    Profile profile=Profile.EMPTY;
    final Map<String,Long> deadlines=new HashMap<>();
    Set<String> serverDone;
    private final Map<String,Camera> cameras = new HashMap<>();
    final Deque<Toast> toasts = new ArrayDeque<>();
    private Book book, catalog;
    private boolean showReplaced, hideVanilla;
    final Set<String> hiddenPacks=new TreeSet<>();
    private Map<String,Map<String,Object>> documents=Map.of();
    private Map<String,Path> directories=Map.of();
    private Path cache,users;
    private Set<String> indexed=Set.of();
    Set<String> serverUsers;
    public void cache(Path path) { cache=path; }
    public Path cache() { return cache; }
    public boolean user(String id) { return indexed.contains(id); }
    public boolean hasPack(String id) { return documents.containsKey(id); }
    public boolean modOwned(String id) {
        var path=directories.get(id);
        return path!=null && !path.startsWith(".server") && (users==null || !users.resolve(id).equals(path));
    }
    final Map<String,Map<String,Object>> publishedPacks=new HashMap<>();
    private Set<String> mods=Set.of();
    private Map<String,Path> roots=Map.of();
    private long revision;
    private List<String> errors = List.of();
    private Filter filter = Filter.ALL;
    private String query = "";

    public RenderSnapshot getSnapshot() { return published.get(); }
    public boolean active() { return true; }
    public boolean admin() { return true; }
    public boolean previewOnly() { return serverDone==null; }
    public void inspect(String id) {}
    public void reset() {}
    public void map(int x,int y) {}
    public void action(String command,String value) {}

    public Map<String,Object> document(String pack) { return EditSession.copy(Objects.requireNonNull(documents.get(pack))); }
    public Path directory(String pack) { return Objects.requireNonNull(directories.get(pack)); }
    public Book validate(String id,Map<String,Object> data) throws IOException {
        var source=new HashMap<>(documents);
        source.put(id,data);
        var overrides=new HashSet<>(publishedPacks.keySet());
        if (!documents.containsKey(id)) overrides.add(id);
        return new PackLoader(mods,roots).publications(overrides).users(users,indexed).preview(book.root(),source,id);
    }
    public RenderSnapshot reload() { return reloadFromDisk(book.root(),mods,roots); }
    void clearView() { pins.clear(); cameras.clear(); filter=Filter.ALL; query=""; }
    void resetCatalog() {
        publishedPacks.clear();
        if (book==null) return;
        Path root=book.root();
        book=catalog=null; users=null; indexed=Set.of(); hiddenPacks.clear();
        documents=Map.of(); directories=Map.of();
        reloadFromDisk(root,mods,roots);
    }

    PackWriter.Revision stageUser(Map<String,Object> data,boolean overwrite) throws IOException {
        String id=PackWriter.id(((Map<?,?>)data.get("pack")).get("id"));
        Path root=PackWriter.users(cache);
        if (modOwned(id))
            throw new IOException("Mod owns pack: "+id);
        io.github.xhthc.knoxquest.editor.PackSchema.validate(data);
        var ids=new LinkedHashSet<String>();
        if (serverUsers==null) for (Object value:PackWriter.index(cache)) ids.add(PackWriter.id(value));
        else ids.addAll(indexed);
        ids.add(id);
        var source=new HashMap<>(publishedPacks); source.put(id,data);
        var candidate=new PackLoader(mods,roots).publications(publishedPacks.keySet()).users(root,ids).load(book.root(),source);
        if (candidate.groups().stream().noneMatch(g->id.equals(g.packId()))) throw new IOException("Missing required mods: "+id);
        validate(id,data);
        return PackWriter.install(cache,id,data,overwrite,serverUsers!=null);
    }

    public boolean multiplePacks() { return catalog!=null && catalog.packs().size()>1; }
    public void packVisibility(boolean showReplaced,boolean hideVanilla) {
        if (this.showReplaced==showReplaced && this.hideVanilla==hideVanilla) return;
        this.showReplaced=showReplaced; this.hideVanilla=hideVanilla;
        if (catalog!=null) { filterPacks(); revision++; publish(false); }
    }

    private void filterPacks() {
        book=catalog; hiddenPacks.clear();
        if (hideVanilla && catalog.packs().stream().anyMatch(p->p.id().equals("vanilla_b42"))) hiddenPacks.add("vanilla_b42");
        if (!showReplaced && multiplePacks()) {
            var active=new HashSet<String>();
            for (var c:catalog.chapters()) if (!c.nodes().isEmpty()) active.add(c.groupId());
            var enabled=new HashSet<String>();
            for (var g:catalog.groups()) if (active.contains(g.id()) && !hiddenPacks.contains(g.packId())) enabled.add(g.packId());
            var replaced=new HashSet<String>();
            for (var pack:catalog.packs()) if (enabled.contains(pack.id())) replaced.addAll(pack.replacesPacks());
            if (!replaced.containsAll(enabled)) hiddenPacks.addAll(replaced);
            hiddenPacks.retainAll(catalog.packs().stream().map(Pack::id).toList());
        }
        if (hiddenPacks.isEmpty()) return;
        var packs=catalog.packs().stream().filter(p->!hiddenPacks.contains(p.id())).toList();
        var groups=catalog.groups().stream().filter(g->!hiddenPacks.contains(g.packId())).toList();
        var groupIds=new HashSet<String>();
        groups.forEach(g->groupIds.add(g.id()));
        var chapters=catalog.chapters().stream().filter(c->groupIds.contains(c.groupId())).toList();
        var chapterIds=new HashSet<String>();
        chapters.forEach(c->chapterIds.add(c.id()));
        var quests=new LinkedHashMap<>(catalog.quests());
        quests.values().removeIf(q->!chapterIds.contains(q.chapterId()));
        book=new Book(catalog.root(),catalog.theme(),packs,groups,chapters,Collections.unmodifiableMap(quests),
                catalog.tables(),catalog.unlocks(),catalog.strings(),catalog.fallback(),catalog.depth(),
                catalog.emergency().stream().filter(e->!hiddenPacks.contains(e.packId())).toList());
    }

    public RenderSnapshot reloadFromDisk(Path root, Set<String> mods) {
        return reloadFromDisk(root,mods,Map.of());
    }
    public RenderSnapshot reloadFromDisk(Path root, Set<String> mods, Map<String,Path> roots) {
        return reloadFromDisk(root,mods,roots,publishedPacks,serverUsers,false);
    }
    RenderSnapshot accept(Map<String,Map<String,Object>> source,Set<String> allowed) {
        return reloadFromDisk(book.root(),mods,roots,source,allowed,true);
    }
    RenderSnapshot reloadFromDisk(Path root, Set<String> mods, Map<String,Path> roots,Map<String,Map<String,Object>> source,Set<String> allowed,boolean strict) {
        try {
            var problems=new ArrayList<String>();
            var ids=new LinkedHashSet<String>();
            Path path=null;
            if (cache!=null && (allowed==null || !allowed.isEmpty())) try {
                path=PackWriter.users(cache);
                for (Object value:PackWriter.index(cache)) try {
                    if (allowed!=null && !allowed.contains(value)) continue;
                    if (!ids.add(PackWriter.id(value))) throw new IllegalArgumentException("Duplicate pack: "+value);
                } catch (IllegalArgumentException ex) { problems.add(ex.getMessage()); }
            } catch (Exception ex) { problems.add(ex.toString()); }
            if (strict && !problems.isEmpty()) throw new IOException(problems.getFirst());
            // A local reload cannot replace definitions already in use by this server session.
            var definitions=new HashMap<>(source);
            if (allowed!=null) for (String id:ids) if (indexed.contains(id) && documents.containsKey(id))
                definitions.putIfAbsent(id,documents.get(id));
            var loader=new PackLoader(mods,roots).publications(source.keySet()).users(path,ids);
            Book next;
            try { next=loader.load(root,definitions); }
            catch (Exception bad) {
                if (strict || ids.isEmpty() || catalog!=null && errors.isEmpty() || definitions.size()!=source.size()) throw bad;
                // Cold start: isolate malformed entries without discarding healthy neighbours.
                var accepted=new LinkedHashSet<String>();
                loader=new PackLoader(mods,roots).publications(publishedPacks.keySet()); next=loader.load(root,publishedPacks);
                for (String id:ids) {
                    accepted.add(id);
                    try {
                        var candidate=new PackLoader(mods,roots).publications(publishedPacks.keySet()).users(path,accepted);
                        next=candidate.load(root,publishedPacks); loader=candidate;
                    } catch (Exception ex) { accepted.remove(id); problems.add(id+": "+ex); }
                }
                ids=accepted;
            }
            if (allowed!=null && !allowed.isEmpty()) {
                var missing=new TreeSet<>(allowed);
                for (String id:ids) if (path.resolve(id).equals(loader.directories.get(id))) missing.remove(id);
                if (!missing.isEmpty()) throw new IOException("Missing server packs: "+String.join(", ",missing));
            }
            if (catalog!=null && !problems.isEmpty() && !ids.containsAll(indexed)) throw new IOException(problems.getFirst());
            users=path; indexed=Set.copyOf(ids); serverUsers=allowed;
            if (book != null && previewOnly()) {
                var nextTables=next.tables();
                for (var q : book.quests().values()) {
                    var replacement = next.quests().get(q.id());
                    if (!q.equals(replacement) || q.earned(progress).stream().anyMatch(r -> !Objects.equals(
                            book.tables().get(r.tableId()), nextTables.get(r.tableId())))) clear(q);
                }
            }
            catalog=next; filterPacks();
            this.mods=Set.copyOf(mods); this.roots=Map.copyOf(roots);
            documents=loader.documents; directories=loader.directories;
            if (source!=publishedPacks) { publishedPacks.clear(); publishedPacks.putAll(source); }
            choices.clear();
            pins.retainAll(book.quests().keySet());
            errors = List.copyOf(problems);
            revision++;
        } catch (Exception ex) {
            errors = List.of(ex.toString());
            if (book == null) book = new Book(root, PackLoader.theme(Map.of()), List.of(), List.of(), List.of(),
                    Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), 0,List.of());
        }
        return publish(false);
    }

    private void clear(Quest q) {
        claimed.remove(q.id());
        claimedRewards.removeIf(k -> k.startsWith(q.id()+":"));
        for (var t : q.tasks()) progress.remove(q.id()+":"+t.id());
        choices.keySet().removeIf(k -> k.startsWith(q.id()+":"));
        toasts.removeIf(t -> t.questId().equals(q.id()));
    }

    public void toggleCheck(String id, String task) {
        Quest q = book.quests().get(id);
        if (getSnapshot().state(id).blocked() || claimed.contains(id)) return;
        for (var t : getSnapshot().tasks(q)) if (t.type() == TaskType.CHECKMARK && t.id().equals(task)) {
            String key = id+":"+task;
            if (progress.remove(key) == null) progress.put(key,1);
            else for (var r:t.bonusRewards()) choices.remove(id+":"+r.id());
            publish(true);
        }
    }
    public void preview(String id) {
        if (getSnapshot().state(id).blocked()) return;
        Quest q = book.quests().get(id);
        if (getSnapshot().state(id).done()) clear(q);
        else for (var t : q.tasks()) progress.put(id+":"+t.id(), t.target());
        publish(true);
    }
    public void choose(String id, String reward, int index) {
        if (getSnapshot().state(id) != COMPLETE_UNCLAIMED) return;
        for (var r : book.quests().get(id).earned(progress)) if (r.id().equals(reward) && r.type() == RewardType.CHOICE
                && index >= 0 && index < book.tables().get(r.tableId()).entries().size()) {
            choices.put(id+":"+reward, index);
            publish(false);
        }
    }
    public void claim(String id) {
        var s = getSnapshot();
        if (s.state(id) != COMPLETE_UNCLAIMED) return;
        Quest q = book.quests().get(id);
        for (var r : s.rewards(q)) if (r.type() == RewardType.CHOICE && s.choice(q,r) < 0) return;
        claimed.add(id);
        publish(false);
    }
    public void claimReward(String id,String reward) {
        var s=getSnapshot();
        if (s.state(id)!=COMPLETE_UNCLAIMED) return;
        var q=book.quests().get(id);
        for (var r:s.rewards(q)) if (r.id().equals(reward) && (r.type()!=RewardType.CHOICE || s.choice(q,r)>=0)) {
            claimedRewards.add(id+":"+reward); publish(false); return;
        }
    }
    public void claimAll() { claimAll(null); }
    public void claimAll(Chapter chapter) {
        var s = getSnapshot();
        for (var q:book.quests().values()) if ((chapter==null || chapter.id().equals(q.chapterId())) && s.state(q.id())==COMPLETE_UNCLAIMED)
            for (var r:s.rewards(q)) if (r.type()!=RewardType.CHOICE) claimedRewards.add(q.id()+":"+r.id());
        publish(false);
    }
    public void pin(String id) {
        if (book.quests().containsKey(id) && !pins.remove(id)) pins.add(id);
        publish(false);
    }
    public void smartPin(Chapter chapter,int limit) {
        var snap=getSnapshot();
        var eligible=new ArrayList<String>();
        for (var n:chapter.nodes()) {
            String id=n.quest().id();
            if (n.link() || !snap.visible().contains(id) || snap.state(id).blocked() || snap.state(id).done()) continue;
            if (pins.contains(id)) limit--; else eligible.add(id);
        }
        if (limit>0 && pins.addAll(eligible.subList(0,Math.min(limit,eligible.size())))) publish(false);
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
                s.pinnedQuestIds(),s.toasts(),Map.copyOf(cameras),filter,query,s.results(),s.visible(),s.claimedRewards(),s.profile(),s.deadlines()));
    }

    void toast(String id,boolean ready,boolean chapter,Map<String,Integer> delivered,String optional,String inviter) {
        if (toasts.size()>=4) toasts.removeFirst();
        toasts.add(new Toast(id,System.nanoTime(),ready,chapter,delivered,!profile.owner().isEmpty(),optional,inviter));
    }
    RenderSnapshot publish(boolean notify) {
        return publish(notify,Map.of());
    }
    RenderSnapshot publish(boolean notify,Map<String,Integer> delivered) {
        var states = new HashMap<String,QuestState>();
        var hidden=new HashSet<String>();
        int claimable = 0;
        for (var q : book.quests().values()) {
            String id = q.id();
            int done = 0;
            for (String parent : q.dependencies()) {
                if (previewOnly() ? states.getOrDefault(parent,LOCKED).done() : serverDone.contains(parent)) done++;
            }
            QuestState state = LOCKED;
            if (done < q.needed()) {
                if (q.hideUntilDepsComplete()) hidden.add(id);
                if (previewOnly()) clear(q);
            }
            else {
                boolean started = false, complete = true;
                for (TaskSpec t : q.tasks()) {
                    int n = progress.getOrDefault(id+":"+t.id(),0);
                    started |= n > 0;
                    if (!t.optional() && n < t.target()) complete = false;
                }
                if (previewOnly() ? complete && started : serverDone.contains(id)) {
                    if (previewOnly() && q.autoClaim() && !q.choice(progress)) claimed.add(id);
                    state=CLAIMED;
                    if (!claimed.contains(id)) for (var r:q.earned(progress)) if (!claimedRewards.contains(id+":"+r.id()))
                        state=COMPLETE_UNCLAIMED;
                    if (notify && (!getSnapshot().state(id).done() || getSnapshot().state(id)==CLAIMED && state==COMPLETE_UNCLAIMED)) {
                        toast(id,state==COMPLETE_UNCLAIMED,false,Map.of(),"","");
                    }
                } else state = started ? IN_PROGRESS : AVAILABLE;
            }
            states.put(id,state);
        }
        for (var parent:book.quests().values()) if (parent.maxCompletableDependents()>0) {
            var children=book.unlocks().getOrDefault(parent.id(),List.of());
            int taken=0;
            for (String id:children) if (previewOnly()?states.get(id).done():serverDone.contains(id)) taken++;
            if (taken<parent.maxCompletableDependents()) continue;
            for (String id:children) if (previewOnly()?!states.get(id).done():!serverDone.contains(id)) {
                states.put(id,EXCLUDED);
                if (parent.hideExcludedDependents()) hidden.add(id);
            }
        }
        var results = new ArrayList<String>();
        var fuzzyHits=new ArrayList<String>();
        String needle=query.strip().toLowerCase(Locale.ROOT);
        var visible = new HashSet<String>();
        var counts = new HashMap<String,Count>();
        for (var c : book.chapters()) {
            int done = 0, total = 0, ready = 0;
            boolean unlocked = !c.hideUntilUnlocked();
            for (Node node : c.nodes()) if (!node.link()) {
                var q = node.quest();
                var state = states.get(q.id());
                unlocked |= !state.blocked();
                if (!q.optional() && state!=EXCLUDED) { total++; if (state.done()) done++; }
                if (state == COMPLETE_UNCLAIMED) ready++;
            }
            counts.put(c.id(),new Count(done,total,ready));
            if (!unlocked) continue;
            if (notify && total>0 && done==total) {
                Count before=getSnapshot().counts().get(c.id());
                if (before!=null && before.done()<before.total()) toast(c.id(),false,true,Map.of(),"","");
            }
            for (Node node : c.nodes()) if (!node.link()) {
                var q = node.quest();
                var state = states.get(q.id());
                if (hidden.contains(q.id())) continue;
                boolean zoned=false;
                for (var z:c.zones()) if (z.hideUntilUnlocked() && z.contains(node)
                        && !states.getOrDefault(z.unlockQuestId(),LOCKED).done()) { zoned=true; break; }
                if (zoned) continue;
                visible.add(q.id());
                if (state==COMPLETE_UNCLAIMED) for (var r:q.earned(progress)) if (!claimedRewards.contains(q.id()+":"+r.id())) claimable++;
                boolean hit = switch (filter) {
                    case ALL -> true;
                    case READY -> state == COMPLETE_UNCLAIMED;
                    case ACTIVE -> state == AVAILABLE || state == IN_PROGRESS;
                    case OPTIONAL -> q.optional();
                    case REPEATABLE -> q.repeatable();
                };
                if (!hit) continue;
                if (needle.startsWith("#")) {
                    if (q.tags().stream().anyMatch(t -> t.equalsIgnoreCase(needle.substring(1)))) results.add(q.id());
                } else if (needle.isEmpty() || q.id().equals(needle) || contains(q.titleKey(),needle)) results.add(q.id());
                else if (contains(q.descKey(),needle) || matches(c,q,needle)) fuzzyHits.add(q.id());
            }
        }
        results.addAll(fuzzyHits);
        toasts.removeIf(t -> !t.inviter().isEmpty() ? !profile.invites().containsKey(t.questId()) : t.delivered().isEmpty() && (t.chapter()
                ? !counts.containsKey(t.questId()) || counts.get(t.questId()).done()<counts.get(t.questId()).total()
                : !visible.contains(t.questId()) || !t.optional() && !states.get(t.questId()).done()));
        if (!delivered.isEmpty()) toast("",false,false,Collections.unmodifiableMap(delivered),"","");
        pins.retainAll(visible);
        var s = new RenderSnapshot(revision,book,errors,Map.copyOf(states),Map.copyOf(progress),Map.copyOf(choices),
                Map.copyOf(counts),claimable,List.copyOf(pins),List.copyOf(toasts),Map.copyOf(cameras),filter,query,
                List.copyOf(results),Set.copyOf(visible),Set.copyOf(claimedRewards),profile,Map.copyOf(deadlines));
        published.set(s);
        return s;
    }

    private boolean matches(Chapter c, Quest q, String needle) {
        if (key(c.titleKey(),needle) || key(q.titleKey(),needle) || key(q.subtitleKey(),needle) || fuzzy(q.icon(),needle) || fuzzy(q.id(),needle)
                || q.tags().stream().anyMatch(tag->fuzzy(tag,needle))) return true;
        for (var t : q.tasks()) if (key(t.labelKey(),needle) || key("IGUI_KnoxQuest_"+t.type(),needle) || fuzzy(t.icon(),needle) || fuzzy(t.type().name(),needle)
                || fuzzy(t.params().getOrDefault("item","").toString(),needle) || fuzzy(t.params().getOrDefault("items","").toString(),needle)) return true;
        for (var r : q.rewards()) {
            if (key(r.labelKey(),needle) || fuzzy(r.icon(),needle)) return true;
            if (!r.tableId().isEmpty()) for (var e : book.tables().get(r.tableId()).entries()) if (fuzzy(e.icon(),needle) || key(e.labelKey(),needle)) return true;
        }
        return false;
    }
    private boolean contains(String key,String needle) {
        for (var dict:book.strings().values()) if (dict.getOrDefault(key,"").toLowerCase(Locale.ROOT).contains(needle)) return true;
        return false;
    }
    private boolean key(String k,String needle) {
        for (var dict:book.strings().values()) if (fuzzy(dict.getOrDefault(k,""),needle)) return true;
        return false;
    }
    private static boolean fuzzy(String text,String needle) {
        int i = 0;
        for (int j = 0; j < text.length(); j++) if (Character.toLowerCase(text.charAt(j)) == needle.charAt(i) && ++i == needle.length()) return true;
        return false;
    }
}
