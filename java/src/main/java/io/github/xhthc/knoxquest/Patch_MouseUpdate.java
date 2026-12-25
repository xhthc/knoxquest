package io.github.xhthc.knoxquest;

import io.github.xhthc.knoxquest.ui.KnoxQuestOverlay;
import me.zed_0xff.zombie_buddy.Patch;

/**
 * Thin mouse input swallow hook on {@code zombie.input.Mouse.update()} while KnoxQuest overlay
 * is open. Resides in exact {@code javaPkgName} per ZombieBuddy 2.3.4 package-discovery rules.
 */
@Patch(className = "zombie.input.Mouse", methodName = "update", strictMatch = true)
public final class Patch_MouseUpdate {
    private Patch_MouseUpdate() {
    }

    @Patch.OnExit
    public static void onExit() {
        KnoxQuestOverlay.swallowGameMouse();
    }
}
