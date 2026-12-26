package io.github.xhthc.knoxquest.core;

import io.github.xhthc.knoxquest.core.QuestModel.ChapterData;
import io.github.xhthc.knoxquest.core.QuestModel.QuestNode;
import io.github.xhthc.knoxquest.core.QuestModel.QuestState;
import io.github.xhthc.knoxquest.core.QuestModel.RenderSnapshot;

import java.nio.file.Path;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Thread-safe snapshot publisher ({@link AtomicReference}) plus local Phase 1 mock state machine
 * (Locked -> Available -> Complete -> Claimed). Authoritative Lua server replaces local state in Phase 2.
 */
public final class SnapshotStore {
    private final AtomicReference<RenderSnapshot> snapshotRef = new AtomicReference<>();
    private final AtomicLong revisionCounter = new AtomicLong(0);

    // Local Phase 1 demo state (immutable sets swapped atomically so RenderThread never mutates shared maps)
    private final AtomicReference<LocalProgress> progressRef = new AtomicReference<>(LocalProgress.EMPTY);

    public static final class LocalProgress {
        public static final LocalProgress EMPTY = new LocalProgress(Collections.emptySet(), Collections.emptySet());
        public final Set<String> completed;
        public final Set<String> claimed;

        public LocalProgress(Set<String> completed, Set<String> claimed) {
            this.completed = Collections.unmodifiableSet(completed);
            this.claimed = Collections.unmodifiableSet(claimed);
        }
    }

    public RenderSnapshot getSnapshot() {
        return snapshotRef.get();
    }

    public RenderSnapshot reloadFromDisk(Path modRoot) {
        long rev = revisionCounter.incrementAndGet();
        RenderSnapshot next = PackLoader.loadFromModRoot(modRoot, rev);
        snapshotRef.set(next);
        return next;
    }

    public void setSnapshotForTest(RenderSnapshot snapshot) {
        snapshotRef.set(snapshot);
    }

    public LocalProgress getProgress() {
        return progressRef.get();
    }

    public QuestState evaluateState(ChapterData chapter, QuestNode node) {
        return evaluateState(chapter, node, progressRef.get());
    }

    public static QuestState evaluateState(ChapterData chapter, QuestNode node, LocalProgress progress) {
        if (progress.claimed.contains(node.id)) {
            return QuestState.CLAIMED;
        }
        if (progress.completed.contains(node.id)) {
            return QuestState.COMPLETE;
        }
        if (node.dependencies.isEmpty()) {
            return QuestState.AVAILABLE;
        }
        boolean anyDone = false;
        boolean allDone = true;
        for (String depId : node.dependencies) {
            boolean depDone = progress.completed.contains(depId) || progress.claimed.contains(depId);
            if (depDone) {
                anyDone = true;
            } else {
                allDone = false;
            }
        }
        boolean unlocked = "one_completed".equals(node.dependencyRequirement) ? anyDone : allDone;
        return unlocked ? QuestState.AVAILABLE : QuestState.LOCKED;
    }

    public void markComplete(String questId) {
        while (true) {
            LocalProgress cur = progressRef.get();
            if (cur.completed.contains(questId) || cur.claimed.contains(questId)) {
                return;
            }
            Set<String> nextComp = new HashSet<>(cur.completed);
            nextComp.add(questId);
            if (progressRef.compareAndSet(cur, new LocalProgress(nextComp, cur.claimed))) {
                return;
            }
        }
    }

    public void markClaimed(String questId) {
        while (true) {
            LocalProgress cur = progressRef.get();
            if (cur.claimed.contains(questId)) {
                return;
            }
            Set<String> nextComp = new HashSet<>(cur.completed);
            nextComp.add(questId);
            Set<String> nextClaim = new HashSet<>(cur.claimed);
            nextClaim.add(questId);
            if (progressRef.compareAndSet(cur, new LocalProgress(nextComp, nextClaim))) {
                return;
            }
        }
    }

    public void resetQuest(String questId) {
        while (true) {
            LocalProgress cur = progressRef.get();
            Set<String> nextComp = new HashSet<>(cur.completed);
            nextComp.remove(questId);
            Set<String> nextClaim = new HashSet<>(cur.claimed);
            nextClaim.remove(questId);
            if (progressRef.compareAndSet(cur, new LocalProgress(nextComp, nextClaim))) {
                return;
            }
        }
    }

    public void resetAllProgress() {
        progressRef.set(LocalProgress.EMPTY);
    }
}
