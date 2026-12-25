package io.github.xhthc.knoxquest;

import io.github.xhthc.knoxquest.ui.KnoxQuestOverlay;
import me.zed_0xff.zombie_buddy.Exposer;

/**
 * Minimal static bridge exposed to Lua ({@code mod/42/media/lua/client/KnoxQuest_Bridge.lua})
 * solely to coordinate Viewpoint cursor unlock and modal lifecycle without touching Viewpoint.jar.
 * Resides in exact {@code javaPkgName} because ZombieBuddy 2.3.4 {@code @LuaClass} skips subpackages.
 */
@Exposer.LuaClass(name = "KnoxQuestBridge")
public final class KnoxQuestBridge {
    private KnoxQuestBridge() {
    }

    public static boolean isOverlayOpen() {
        return KnoxQuestOverlay.isOpen();
    }

    public static void requestClose() {
        KnoxQuestOverlay.setOpen(false);
    }

    public static void requestToggle() {
        KnoxQuestOverlay.toggleOpen();
    }
}
