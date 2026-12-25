package io.github.xhthc.knoxquest;

import io.github.xhthc.knoxquest.ui.KnoxQuestOverlay;
import me.zed_0xff.zombie_buddy.Patch;

/**
 * Thin RenderThread hook on {@code org.lwjglx.opengl.Display.update()} (same safe stage as
 * Project Viewpoint 0.1.7.2). Must reside in exact {@code javaPkgName} ({@code io.github.xhthc.knoxquest})
 * because ZombieBuddy 2.3.4 {@code PatchEngine.collectPatches} skips subpackages.
 */
@Patch(className = "org.lwjglx.opengl.Display", methodName = "update", strictMatch = true)
public final class Patch_DisplayUpdate {
    private Patch_DisplayUpdate() {
    }

    @Patch.OnEnter
    public static void onEnter() {
        KnoxQuestOverlay.onDisplayUpdateEnter();
    }

    @Patch.OnExit
    public static void onExit() {
        KnoxQuestOverlay.onDisplayUpdateExit();
    }
}
