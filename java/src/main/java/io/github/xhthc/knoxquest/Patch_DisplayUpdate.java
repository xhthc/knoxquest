package io.github.xhthc.knoxquest;

import io.github.xhthc.knoxquest.ui.KnoxQuestOverlay;
import me.zed_0xff.zombie_buddy.Patch;

/**
 * Thin RenderThread hook on {@code org.lwjglx.opengl.Display.update(boolean)} (the actual overload
 * invoked by PZ 42.23.0 {@code RenderThread}; {@code Display.update()} delegates to it and is not
 * called directly on the render loop). Must reside in exact {@code javaPkgName}
 * ({@code io.github.xhthc.knoxquest}) because ZombieBuddy 2.3.4 {@code PatchEngine.collectPatches}
 * skips subpackages.
 *
 * <p>With {@code strictMatch = true}, ZombieBuddy 2.3.4 {@code PatchEngine$2} rejects overloads with
 * {@code paramCount > 0} when the advice declares 0 parameters, so {@code @Patch.Argument(0) boolean}
 * is required to bind strictly to {@code Display.update(Z)V}. Because {@code Display.update(boolean)}
 * is non-recursive, no re-entrancy depth counter is needed.
 */
@Patch(className = "org.lwjglx.opengl.Display", methodName = "update", strictMatch = true)
public final class Patch_DisplayUpdate {
    private Patch_DisplayUpdate() {
    }

    @Patch.OnEnter
    public static void onEnter(@Patch.Argument(0) boolean processMessages) {
        KnoxQuestOverlay.onDisplayUpdate();
    }
}
