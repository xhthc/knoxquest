package io.github.questbook;

/**
 * Phase 0 placeholder for offline ZombieBuddy weaving smoke tests.
 *
 * <p>In Phase 1, this test will invoke:
 * {@code me.zed_0xff.zombie_buddy.PatchEngine.applyPatches("io.github.questbook", cl)}
 * against local {@code projectzomboid.jar} and {@code ZombieBuddy.jar} without launching the game.
 */
public final class OfflineWeaveSmokeTest {
    private OfflineWeaveSmokeTest() {
    }

    public static void main(String[] args) {
        if (!"QuestBook".equals(QuestBookMarker.MOD_ID)) {
            throw new AssertionError("Unexpected MOD_ID: " + QuestBookMarker.MOD_ID);
        }
        System.out.println("[PASS] Phase 0 QuestBook offline smoke placeholder OK (no @Patch hooks registered yet).");
    }
}
