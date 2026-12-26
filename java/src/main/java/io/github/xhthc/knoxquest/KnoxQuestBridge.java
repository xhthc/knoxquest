package io.github.xhthc.knoxquest;

import io.github.xhthc.knoxquest.ui.KnoxQuestOverlay;
import io.github.xhthc.knoxquest.core.PackLoader;
import io.github.xhthc.knoxquest.runtime.ModPathResolver;
import me.zed_0xff.zombie_buddy.Exposer;

/**
 * Queue immutable strings only. Lua tables and game objects stay on the MainThread.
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

    public static String pollIntent() { return KnoxQuestOverlay.STORE.poll(); }
    public static String packFolders() {
        try {
            return PackLoader.folderHints(ModPathResolver.resolveModRoot(),ModPathResolver.activeRoots(ModPathResolver.activeMods()));
        } catch (java.io.IOException | RuntimeException unavailable) { return ""; }
    }
    public static void receive(String command, String data) { KnoxQuestOverlay.STORE.receive(command,data); }
    public static void disconnect() { KnoxQuestOverlay.STORE.disconnect(); }
}
