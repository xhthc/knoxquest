package io.github.xhthc.knoxquest.runtime;

/**
 * Passive Project Viewpoint detection.
 * Never mutates Viewpoint classes or state.
 */
public final class ViewpointCompat {
    private static volatile Boolean viewpointDetected;

    private ViewpointCompat() {
    }

    public static boolean isViewpointDetected() {
        Boolean cached = viewpointDetected;
        if (cached != null) {
            return cached;
        }
        boolean found = false;
        try {
            ClassLoader cl = ViewpointCompat.class.getClassLoader();
            Class.forName("viewpoint.Patch_FrameSwap", false, cl);
            found = true;
        } catch (Throwable ignored) {
            try {
                Class.forName("viewpoint.Patch_FrameSwap", false, Thread.currentThread().getContextClassLoader());
                found = true;
            } catch (Throwable ignored2) {
                found = false;
            }
        }
        viewpointDetected = found;
        return found;
    }

}
