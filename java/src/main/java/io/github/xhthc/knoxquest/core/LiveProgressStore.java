package io.github.xhthc.knoxquest.core;

import java.util.HashSet;
import java.util.concurrent.ConcurrentLinkedQueue;
import static io.github.xhthc.knoxquest.core.QuestModel.*;

/** MainThread owns session changes, poll and receive. Only the RenderThread mutates the book. */
public final class LiveProgressStore extends SnapshotStore {
    private record Reply(String type,String data) {}
    private static final class Session {
        final ConcurrentLinkedQueue<String> intents=new ConcurrentLinkedQueue<>();
        final ConcurrentLinkedQueue<Reply> replies=new ConcurrentLinkedQueue<>();
    }
    private volatile Session current=new Session();
    private Session rendered=current;
    private boolean connected, admin;

    public LiveProgressStore() { serverDone=new HashSet<>(); }
    public String poll() { return current.intents.poll(); }
    public void disconnect() { current=new Session(); }
    public void receive(String type,String data) { current.replies.add(new Reply(type,data)); }
    public boolean pending() { return rendered!=current || !current.replies.isEmpty(); }
    public boolean needsBook() { return !active() && !current.replies.isEmpty(); }
    @Override public boolean active() { return connected && rendered==current; }
    @Override public boolean admin() { return active() && admin; }

    private void clearState() {
        connected=admin=false;
        serverDone.clear(); progress.clear(); choices.clear(); claimedRewards.clear(); toasts.clear();
    }

    public void drain() {
        boolean dirty=false, notify=false;
        if (rendered!=current) { rendered=current; clearState(); dirty=true; }
        if (getSnapshot()==null) return;
        for (Reply reply;(reply=rendered.replies.poll())!=null;) {
            switch (reply.type()) {
                case "snapshot", "admin_snapshot" -> {
                    clearState(); connected=true; admin=reply.type().equals("admin_snapshot"); notify=false;
                }
                case "quest_completed", "reward_ready" -> notify=true;
                case "progress_delta", "reward_claimed" -> {}
                default -> { continue; }
            }
            if (!connected) continue;
            for (String token:reply.data().split(";")) {
                int sep=token.indexOf('=');
                if (sep<3 || token.charAt(1)!=':') continue;
                String key=token.substring(2,sep);
                int value;
                try { value=Integer.parseInt(token.substring(sep+1)); }
                catch (NumberFormatException ignored) { continue; }
                switch (token.charAt(0)) {
                    case 't' -> progress.put(key,value);
                    case 'h' -> progress.put("h:"+key,value);
                    case 'd' -> serverDone.add(key);
                    case 'c' -> claimedRewards.add(key);
                }
            }
            dirty=true;
        }
        if (dirty) publish(notify);
    }

    private void send(String intent) { if (active()) rendered.intents.add(intent); }
    @Override public void toggleCheck(String id,String task) { send("submit_task:"+id+":"+task); }
    @Override public void inspect(String id) { send("check_inventory:"+id); }
    @Override public void preview(String id) { if (admin()) send("dev_complete:"+id); }
    @Override public void reset() { if (admin()) send("reset_progress"); }
    @Override public void map(int x,int y) { send("map:"+x+":"+y); }
    @Override public void claimAll() { send("claim_all"); }
    @Override public void claim(String id) {
        var s=getSnapshot();
        if (!active() || s.state(id)!=QuestState.COMPLETE_UNCLAIMED) return;
        var q=s.book().quests().get(id);
        for (var r:s.rewards(q)) if (!s.claimed(q,r) && r.type()==RewardType.CHOICE && s.choice(q,r)<0) return;
        for (var r:s.rewards(q)) if (!s.claimed(q,r)) {
            String option=r.type()==RewardType.CHOICE ? ":"+(s.choice(q,r)+1) : "";
            send("claim_reward:"+id+":"+r.id()+option);
        }
    }
}
