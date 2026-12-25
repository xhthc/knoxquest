package io.github.xhthc.knoxquest;

import io.github.xhthc.knoxquest.ui.KnoxQuestOverlay;
import me.zed_0xff.zombie_buddy.Patch;

/**
 * Thin keyboard input swallow hook on {@code zombie.input.KeyboardState.isKeyDown(int)} while
 * KnoxQuest overlay is open. Resides in exact {@code javaPkgName} per ZombieBuddy 2.3.4 rules.
 */
@Patch(className = "zombie.input.KeyboardState", methodName = "isKeyDown", strictMatch = true)
public final class Patch_KeyboardState {
    private Patch_KeyboardState() {
    }

    @Patch.OnExit
    public static void onExit(@Patch.Argument(0) int key, @Patch.Return(readOnly = false) boolean result) {
        if (result && KnoxQuestOverlay.shouldSwallowInput()) {
            result = false;
        }
    }
}
