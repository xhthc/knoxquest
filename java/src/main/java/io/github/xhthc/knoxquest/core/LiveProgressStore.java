package io.github.xhthc.knoxquest.core;

import java.util.*;
import java.io.IOException;
import java.nio.file.Path;
import io.github.xhthc.knoxquest.editor.PackWriter;
import java.util.concurrent.ConcurrentLinkedQueue;
import static io.github.xhthc.knoxquest.core.QuestModel.*;

/** MainThread owns session changes, poll and receive. Only the RenderThread mutates the book. */
public final class LiveProgressStore extends SnapshotStore {
    public static final int MAX_PACK_UNITS=1_048_576;
    public record Reply(String type,String data) {}
    private final Deque<Reply> editor=new ArrayDeque<>();
    private final Map<Long,Reply> delayed=new HashMap<>();
    private long deltaSeq, highestDelta, resyncAt;
    private boolean editAccess;
    private long announced, receiving, generation;
    private volatile long revision;
    private int expected;
    private Set<String> snapshotUsers, incomingUsers;
    private final Map<String,Map<String,Object>> incoming=new HashMap<>();
    private PackWriter.Revision localSave;
    private String localPack;
    private long localVersion;
    public boolean ready() { return localSave==null && snapshotUsers==null && incomingUsers==null && revision==announced && receiving<=revision; }
    public void retryCatalog() {
        if (!active() || ready() || localSave!=null) return;
        if (incomingUsers!=null && announced==revision && receiving==revision) reload();
        else rendered.intents.add("request_sync");
    }
    public record Draft(long revision,String token,Map<String,Object> data,Book preview) {}
    public Draft readDraft(String pack,String payload) throws IOException {
        String[] parts=payload.split(":",4);
        if (!canEdit() || !ready() || !hasPack(pack) && !admin() || parts.length!=4 || !pack.equals(parts[0])
                || !parts[1].matches("[0-9]+") || !parts[2].matches("[a-zA-Z0-9_-]{1,64}") || parts[3].length()>MAX_PACK_UNITS)
            throw new IOException("Invalid draft reply");
        var data=MiniJson.parseObject(parts[3]);
        io.github.xhthc.knoxquest.editor.PackSchema.validate(data);
        return new Draft(Long.parseLong(parts[1]),parts[2],data,validate(pack,data));
    }
    @Override public RenderSnapshot reloadFromDisk(Path root,Set<String> mods,Map<String,Path> roots) {
        if (localSave!=null || snapshotUsers!=null) return getSnapshot();
        // A disk-only announcement at the installed revision has no network retry timer.
        if (incomingUsers!=null && announced==revision && receiving==revision) {
            var retry=reloadFromDisk(root,mods,roots,publishedPacks,incomingUsers,true);
            if (retry.errors().isEmpty()) { incomingUsers=null; rendered.accepted=rendered.processed; }
            return retry;
        }
        return super.reloadFromDisk(root,mods,roots);
    }
    public void installUser(Map<String,Object> data,boolean overwrite) throws IOException {
        if (!mainMenu && (!canEdit() || !ready() || serverUsers!=null && !admin()) || localSave!=null)
            throw new IOException("Pack installation unavailable");
        var change=stageUser(data,overwrite);
        if (mainMenu) {
            var result=accept(publishedPacks,null);
            if (!result.errors().isEmpty()) { change.rollback(); throw new IOException(result.errors().getFirst()); }
            change.commit();
        } else if (serverUsers!=null) change.commit(); // MP: local authoring only until publication.
        else requestReload(change,PackWriter.id(((Map<?,?>)data.get("pack")).get("id")));
    }
    private void requestReload(PackWriter.Revision change,String pack) {
        rendered.accepted=-1;
        localSave=change; localPack=pack; localVersion=revision+1; action("editor_reload",pack);
    }
    public boolean saveMenu(String pack,Map<String,Object> data) throws IOException {
        if (!mainMenu || !PackWriter.writable(cache(),directory(pack))) throw new IOException("Local pack unavailable");
        var change=PackWriter.save(directory(pack).getParent(),pack,data,document(pack).keySet());
        if (reload().errors().isEmpty()) { change.commit(); return true; }
        change.rollback(); reload(); return false;
    }
    public void saveLocal(Path root,String pack,Map<String,Object> data) throws IOException {
        if (serverUsers!=null || !canEdit() || !ready() || localSave!=null || !directory(pack).getParent().equals(root)
                || cache()==null || !PackWriter.writable(cache(),directory(pack)))
            throw new IOException("Local pack unavailable");
        validate(pack,data);
        requestReload(PackWriter.save(root,pack,data,document(pack).keySet()),pack);
    }
    private void rollback() {
        if (localSave==null) return;
        try { localSave.rollback(); localSave=null; }
        catch (IOException failure) {
            System.err.println("[KnoxQuest] Failed to roll back pack: "+failure);
            notice(new Reply("editor_result","Restore pack backups before saving again"));
        }
    }
    public boolean canEdit() { return active() && editAccess; }
    public long packRevision() { return revision; }
    public long installedRevision() {
        var session=current;
        return session.accepted==session.requested?revision:-1;
    }
    public long generation() { return generation; }
    public Reply editorReply() { return editor.poll(); }
    private static final class Session {
        // A disk pack list can change without a revision bump. Acknowledge the exact snapshot.
        volatile long requested,accepted=-1;
        long processed;
        final ConcurrentLinkedQueue<String> intents=new ConcurrentLinkedQueue<>();
        final ConcurrentLinkedQueue<Reply> replies=new ConcurrentLinkedQueue<>();
    }
    private volatile Session current=new Session();
    private Session rendered=current;
    private boolean connected, admin, mainMenu, menuReset, catalogReloaded;
    private String unmetTask;
    private volatile Boolean suppressAutoclaim;
    public Boolean suppressAutoclaimState() { return suppressAutoclaim; }
    public void suppressAutoclaim(boolean value) { suppressAutoclaim=value; }
    public String takeUnmetTask() { String task=unmetTask; unmetTask=null; return task; }
    public void mainMenu(boolean value) {
        if (value==mainMenu) return;
        mainMenu=value;
        if (value) {
            menuReset=true;
            rendered.accepted=-1;
        }
    }
    public void multiplayer(boolean value) {
        if (value==(serverUsers!=null)) return;
        serverUsers=value?Set.of():null;
        snapshotUsers=incomingUsers=null;
        if (rendered==current && localSave==null) resetCatalog();
    }

    public LiveProgressStore() { serverDone=new HashSet<>(); }
    private static boolean needsCatalog(String intent) {
        return !intent.equals("request_sync") && !intent.startsWith("local_") && !intent.startsWith("editor_reload:");
    }
    public String poll() {
        var session=current;
        if (session.accepted==session.requested) return session.intents.poll();
        // Hold gameplay clicks while a routine snapshot drains, without blocking catalog-independent intents.
        for (var it=session.intents.iterator(); it.hasNext();) {
            String intent=it.next();
            if (!needsCatalog(intent)) {
                it.remove();
                return intent;
            }
        }
        return null;
    }
    public void disconnect() { current=new Session(); }
    public void receive(String type,String data) {
        var session=current;
        if (type.equals("snapshot") || type.equals("admin_snapshot")) session.requested++;
        session.replies.add(new Reply(type,data));
    }
    public boolean pending() {
        return rendered!=current || menuReset || !mainMenu && !current.replies.isEmpty()
                || (active() && ready() && rendered.accepted!=rendered.processed)
                || resyncAt!=0 && System.nanoTime()>=resyncAt;
    }
    public boolean needsBook() { return !mainMenu && !active() && !current.replies.isEmpty(); }
    @Override public boolean active() { return !mainMenu && !menuReset && connected && rendered==current; }
    @Override public boolean admin() { return active() && admin; }

    private void clearState() {
        connected=admin=false; unmetTask=null;
        delayed.clear(); deltaSeq=highestDelta=resyncAt=0;
        serverDone.clear(); progress.clear(); choices.clear(); claimedRewards.clear();
        profile=Profile.EMPTY; deadlines.clear();
    }

    private static String unescape(String text) { return text.replace("%3B",";").replace("%25","%"); }
    private static Profile profile(String[] tokens) {
        var fields=new HashMap<String,String>();
        var invites=new TreeMap<String,String>();
        var members=new ArrayList<String>();
        var online=new TreeSet<String>();
        var titles=new ArrayList<String>();
        for (String token:tokens) {
            int sep=token.indexOf('=');
            if (sep<3 || token.charAt(1)!=':' || "fimuo".indexOf(token.charAt(0))<0) continue;
            String text=unescape(token.substring(sep+1));
            switch (token.charAt(0)) {
                case 'f' -> fields.put(token.substring(2,sep),text);
                case 'i' -> invites.put(token.substring(2,sep),text);
                case 'm' -> members.add(text);
                case 'o' -> online.add(text);
                case 'u' -> titles.add(text);
            }
        }
        Collections.sort(members); Collections.sort(titles);
        return new Profile(fields.getOrDefault("user",""),fields.getOrDefault("name",""),fields.getOrDefault("owner",""),
                fields.getOrDefault("color",""),List.copyOf(members),Collections.unmodifiableMap(invites),
                fields.getOrDefault("title",""),List.copyOf(titles),List.copyOf(online));
    }

    // The Lua bridge has already rejected packets from older snapshots. Preserve decreases and resets.
    private Reply nextReply() {
        while (true) {
            var next=delayed.remove(deltaSeq+1);
            if (next!=null) { deltaSeq++; return next; }
            var reply=rendered.replies.poll();
            if (reply==null || !reply.type().equals("delta")) return reply;
            String[] fields=reply.data().split(":",3);
            if (!connected || fields.length!=3) continue;
            long seq;
            try { seq=Long.parseLong(fields[0]); } catch (NumberFormatException invalid) { continue; }
            if (seq<=deltaSeq) continue;
            highestDelta=Math.max(highestDelta,seq);
            if (seq-deltaSeq>1024) {
                if (resyncAt==0) resyncAt=System.nanoTime();
                continue;
            }
            delayed.putIfAbsent(seq,new Reply(fields[1],fields[2]));
        }
    }

    public void drain() {
        boolean dirty=false, notify=false;
        catalogReloaded=false;
        var delivered=new LinkedHashMap<String,Integer>();
        if (rendered!=current || menuReset) {
            boolean switched=rendered!=current;
            boolean exitingToMenu=menuReset;
            menuReset=false;
            catalogReloaded=true;
            // Lua may have committed the SP save immediately before leaving the world.
            boolean refresh=localSave!=null || !publishedPacks.isEmpty() || cache()!=null;
            if (switched && localSave!=null && rendered.replies.contains(new Reply("editor_reloaded",localPack+":"+localVersion))) {
                localSave.commit(); localSave=null;
            }
            if (serverUsers!=null) serverUsers=Set.of();
            snapshotUsers=incomingUsers=null;
            rendered=current;
            if (exitingToMenu && !switched && connected) {
                // Discard in-flight replies/intents from the world we just left without mutating MainThread's current ref.
                rendered.replies.clear();
                rendered.intents.clear();
            }
            clearState(); clearView(); toasts.clear(); dirty=true;
            editAccess=false; revision=announced=receiving=0; generation++; editor.clear();
            incoming.clear(); rollback();
            if (refresh && localSave==null) resetCatalog();
        }
        if (getSnapshot()==null) return;
        if (mainMenu) {
            // Mouse.update publishes the world and MP mode together. Do not interpret a world snapshot as SP during login.
            if (dirty) publish(false);
            return;
        }
        for (Reply reply;(reply=nextReply())!=null;) {
            if (reply.type().startsWith("editor_") || reply.type().equals("pack_published")) {
                try { editorMessage(reply); }
                catch (RuntimeException invalid) { notice(new Reply("editor_result",invalid.toString())); }
                continue;
            }
            String[] tokens=reply.data().split(";");
            switch (reply.type()) {
                case "snapshot", "admin_snapshot" -> {
                    rendered.processed++;
                    if (serverUsers!=null) {
                        var ids=new HashSet<String>();
                        for (String token:tokens) if (token.matches("p:[a-z0-9_]{1,64}=1")) ids.add(token.substring(2,token.length()-2));
                        // The bridge sends the matching revision and count in the next editor_access.
                        snapshotUsers=Set.copyOf(ids);
                    }
                    var incoming=profile(tokens);
                    if (!connected || !profile.user().equals(incoming.user())) { toasts.clear(); delivered.clear(); notify=false; }
                    clearState(); connected=true; admin=reply.type().equals("admin_snapshot");
                    profile=incoming;
                    for (String token:tokens) if (token.startsWith("j:")) {
                        int sep=token.indexOf('=');
                        if (sep>2 && profile.invites().containsKey(token.substring(2,sep)))
                            toast(token.substring(2,sep),false,false,Map.of(),"",unescape(token.substring(sep+1)));
                    }
                }
                case "online_players" -> {
                    if (!connected) continue;
                    var names=Arrays.stream(tokens).filter(n->!n.isEmpty()).map(LiveProgressStore::unescape).distinct().sorted().toList();
                    profile=new Profile(profile.user(),profile.name(),profile.owner(),profile.color(),profile.members(),
                            profile.invites(),profile.title(),profile.titles(),names);
                    dirty=true; continue;
                }
                case "team_optional" -> {
                    String[] ids=reply.data().split(":",2);
                    if (connected && ids.length==2 && !ids[1].isEmpty() && getSnapshot().book().quests().containsKey(ids[0])) {
                        toast(ids[0],false,false,Map.of(),ids[1],""); dirty=true;
                    }
                    continue;
                }
                case "quest_reset" -> {
                    String id=reply.data(), prefix=id+":";
                    serverDone.remove(id); deadlines.remove("r:"+id);
                    progress.keySet().removeIf(k->k.startsWith(prefix) || k.startsWith("h:"+prefix) || k.startsWith("v:"+prefix));
                    choices.keySet().removeIf(k->k.startsWith(prefix));
                    claimedRewards.removeIf(k->k.startsWith(prefix));
                    toasts.removeIf(t->t.inviter().isEmpty() && !t.chapter() && t.questId().equals(id));
                    dirty=true; continue;
                }
                case "quest_completed", "reward_ready" -> notify=true;
                case "task_unmet" -> {
                    if (connected) unmetTask=reply.data();
                    continue;
                }
                case "progress_delta", "reward_claimed" -> {}
                case "reward_delivered" -> {
                    if (connected) for (String token:tokens) {
                        int sep=token.indexOf('=');
                        if (sep<1) continue;
                        String item=token.substring(0,sep).replace("%3D","=").replace("%3B",";").replace("%25","%");
                        try {
                            int count=Integer.parseInt(token.substring(sep+1));
                            if (count>0 && count<=4096) delivered.merge(item,count,Math::addExact);
                        } catch (NumberFormatException | ArithmeticException ignored) { }
                    }
                    continue;
                }
                default -> { continue; }
            }
            if (!connected) continue;
            long now=System.nanoTime();
            for (String token:tokens) {
                int sep=token.indexOf('=');
                if (sep<3 || token.charAt(1)!=':' || "thvdcre".indexOf(token.charAt(0))<0) continue;
                String key=token.substring(2,sep);
                int value;
                try { value=Integer.parseInt(token.substring(sep+1)); }
                catch (NumberFormatException ignored) { continue; }
                switch (token.charAt(0)) {
                    case 't' -> progress.put(key,value);
                    case 'h', 'v' -> progress.put(token.substring(0,sep),value);
                    case 'd' -> serverDone.add(key);
                    case 'c' -> claimedRewards.add(key);
                    case 'r', 'e' -> {
                        if (value<=0) deadlines.remove(token.substring(0,sep));
                        else deadlines.put(token.substring(0,sep),now+value*1_000_000_000L);
                    }
                }
            }
            dirty=true;
        }
        if (highestDelta==deltaSeq) resyncAt=0;
        else if (resyncAt==0) resyncAt=System.nanoTime()+2_000_000_000L;
        else if (System.nanoTime()>=resyncAt) {
            rendered.intents.add("request_sync"); resyncAt=System.nanoTime()+5_000_000_000L;
        }
        if (dirty || !delivered.isEmpty()) publish(notify,delivered);
        // Only drop queued gameplay clicks when inactive, not ready, or after an actual catalog change.
        if (!active() || !ready() || catalogReloaded) rendered.intents.removeIf(LiveProgressStore::needsCatalog);
        rendered.accepted=active() && ready()?rendered.processed:-1;
    }

    private void notice(Reply message) {
        if (editor.size()==24) editor.removeFirst();
        editor.addLast(message);
    }
    private void editorMessage(Reply reply) {
        switch (reply.type()) {
            case "editor_access" -> {
                String[] fields=reply.data().split(":",3);
                long version=Long.parseLong(fields[1]);
                var ids=snapshotUsers; snapshotUsers=null;
                if (version<announced) return;
                if (ids!=null || version>announced) incomingUsers=ids;
                editAccess=false;
                announced=version; expected=Integer.parseInt(fields[2]);
                editAccess=fields[0].equals("true");
                if (!editAccess) editor.clear();
                if (version>receiving) { incoming.clear(); receiving=version; }
                install();
            }
            case "pack_published" -> {
                String[] fields=reply.data().split(":",3);
                long version=Long.parseLong(fields[1]);
                if (version<=revision || version<receiving || fields[2].length()>MAX_PACK_UNITS) return;
                if (version>receiving) { incoming.clear(); receiving=version; }
                incoming.put(fields[0],MiniJson.parseObject(fields[2]));
                install();
            }
            case "editor_reload_failed" -> {
                if (localSave!=null && reply.data().startsWith(localPack+":")) {
                    incoming.clear(); announced=receiving=revision;
                    rollback(); notice(reply);
                }
            }
            case "editor_reloaded" -> {
                if (localSave==null || !reply.data().equals(localPack+":"+localVersion)) return;
                // Lua accepted the files. Only install() reloads them; a client read failure must not undo the save.
                localSave.commit(); localSave=null;
                announced=Math.max(announced,localVersion);
                install();
                if (revision==localVersion) notice(reply);
                else notice(new Reply("editor_client_reload_failed",localPack));
            }
            default -> { if (editAccess) notice(reply); }
        }
    }

    private void install() {
        if (localSave!=null || announced!=receiving || snapshotUsers!=null) return;
        boolean refresh=announced==revision;
        if (refresh && (incomingUsers==null || incomingUsers.equals(serverUsers))) { incomingUsers=null; return; }
        if (!refresh && incoming.size()!=expected) return;
        if (!accept(refresh?publishedPacks:incoming,incomingUsers==null?serverUsers:incomingUsers).errors().isEmpty()) {
            notice(new Reply("editor_result","Rejected publication: "+announced)); return;
        }
        catalogReloaded=true;
        incomingUsers=null;
        if (refresh) return;
        incoming.clear(); revision=announced;
        if (expected>0) notice(new Reply("pack_published",Long.toString(revision)));
    }

    private void send(String intent) {
        if (!active()) return;
        boolean gameplay=!intent.startsWith("local_") && (!intent.startsWith("editor_")
                || intent.startsWith("editor_complete:") || intent.startsWith("editor_reset:"));
        if (needsCatalog(intent) && !ready()) return;
        rendered.intents.add(gameplay && revision!=0?"rev:"+revision+":"+intent:intent);
    }
    @Override public void action(String command,String value) {
        if ("suppress_autoclaim".equals(command)) suppressAutoclaim="true".equals(value);
        send(command+":"+value);
    }
    @Override public void toggleCheck(String id,String task) {
        var s=getSnapshot();
        if (!active() || s.state(id).blocked()) return;
        var q=s.book().quests().get(id);
        for (var t:s.tasks(q)) if (t.id().equals(task)) send("submit_task:"+id+":"+task);
    }
    @Override public void inspect(String id) { send("check_inventory:"+id); }
    @Override public void preview(String id) { if (admin()) send("dev_complete:"+id); }
    @Override public void reset() { if (admin()) send("reset_progress"); }
    @Override public void map(int x,int y) { send("map:"+x+":"+y); }
    @Override public void claimAll() { send(hiddenPacks.isEmpty()?"claim_all":"claim_all:"+String.join(",",hiddenPacks)); }
    @Override public void claimAll(Chapter chapter) {
        if (chapter==null) { claimAll(); return; }
        var s=getSnapshot();
        for (var node:chapter.nodes()) if (!node.link() && s.visible().contains(node.quest().id())) {
            send("claim_chapter:"+node.quest().id());
            return;
        }
    }
    @Override public void claimReward(String id,String reward) {
        var s=getSnapshot();
        if (!active() || s.state(id)!=QuestState.COMPLETE_UNCLAIMED) return;
        var q=s.book().quests().get(id);
        for (var r:s.rewards(q)) if (r.id().equals(reward) && !s.claimed(q,r)) {
            if (r.type()==RewardType.CHOICE && s.choice(q,r)<0) return;
            String option=r.type()==RewardType.CHOICE ? ":"+(s.choice(q,r)+1) : "";
            send("claim_reward:"+id+":"+r.id()+option);
        }
    }
    @Override public void claim(String id) {
        var s=getSnapshot();
        if (!active() || s.state(id)!=QuestState.COMPLETE_UNCLAIMED) return;
        var q=s.book().quests().get(id);
        for (var r:s.rewards(q)) if (!s.claimed(q,r) && r.type()==RewardType.CHOICE && s.choice(q,r)<0) return;
        for (var r:s.rewards(q)) if (!s.claimed(q,r)) claimReward(id,r.id());
    }
}
