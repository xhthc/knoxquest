package io.github.xhthc.knoxquest;

/**
 * Phase 0 placeholder for offline ZombieBuddy weaving smoke tests.
 *
 * <p>In Phase 1, this test will invoke:
 * {@code me.zed_0xff.zombie_buddy.PatchEngine.applyPatches("io.github.xhthc.knoxquest", cl)}
 * against local {@code projectzomboid.jar} and {@code ZombieBuddy.jar} without launching the game.
 */
public final class OfflineWeaveSmokeTest {
    private OfflineWeaveSmokeTest() {
    }

    public static void main(String[] args) {
        if (!"KnoxQuest".equals(KnoxQuestMarker.MOD_ID)) {
            throw new AssertionError("Unexpected MOD_ID: " + KnoxQuestMarker.MOD_ID);
        }
        System.out.println("[PASS] Phase 0 KnoxQuest offline smoke placeholder OK (no @Patch hooks registered yet).");
    }
}
