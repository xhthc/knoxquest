package io.github.xhthc.knoxquest;

import io.github.xhthc.knoxquest.ui.KnoxQuestOverlay;
import me.zed_0xff.zombie_buddy.Patch;

@Patch(className = "zombie.ui.UIManager", methodName = "isModalVisible", strictMatch = true)
public final class Patch_ModalVisible {
    @Patch.OnExit
    public static void onExit(@Patch.Return(readOnly = false) boolean visible) {
        try {
            if (!visible && KnoxQuestOverlay.needsModalCursor()) visible = true;
        } catch (Throwable ignored) {
            // Preserve the vanilla result if any client class is unavailable.
        }
    }
}
