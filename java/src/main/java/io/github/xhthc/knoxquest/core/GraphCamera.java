package io.github.xhthc.knoxquest.core;

/**
 * Pure 2D graph camera supporting smooth pan, zoom-to-cursor (0.3x..3.0x), and frustum culling.
 */
public final class GraphCamera {
    public static final float MIN_ZOOM = 0.3f;
    public static final float MAX_ZOOM = 3.0f;
    public static final float WORLD_UNIT_PX = 108.0f;

    private float panX;
    private float panY;
    private float zoom = 1.0f;

    public QuestModel.Camera position() { return new QuestModel.Camera(panX,panY,zoom); }

    public void approach(QuestModel.Camera goal, float amount) {
        zoom += (goal.zoom() - zoom) * amount;
        panX += (goal.panX() - panX) * amount;
        panY += (goal.panY() - panY) * amount;
    }

    public float getPanX() {
        return panX;
    }

    public float getPanY() {
        return panY;
    }

    public float getZoom() {
        return zoom;
    }

    public void reset(float centerWorldX, float centerWorldY) {
        this.zoom = 1.0f;
        this.panX = -centerWorldX * WORLD_UNIT_PX;
        this.panY = -centerWorldY * WORLD_UNIT_PX;
    }

    public void panByScreenDelta(float dx, float dy) {
        this.panX += dx;
        this.panY += dy;
    }

    public float worldToScreenX(float wx, float canvasCenterX) {
        return canvasCenterX + panX + wx * WORLD_UNIT_PX * zoom;
    }

    public float worldToScreenY(float wy, float canvasCenterY) {
        return canvasCenterY + panY + wy * WORLD_UNIT_PX * zoom;
    }

    public float screenToWorldX(float sx, float canvasCenterX) {
        return (sx - canvasCenterX - panX) / (WORLD_UNIT_PX * zoom);
    }

    public float screenToWorldY(float sy, float canvasCenterY) {
        return (sy - canvasCenterY - panY) / (WORLD_UNIT_PX * zoom);
    }

    /**
     * Zooms smoothly around the cursor screen position so the world coordinate under the cursor
     * stays pinned to the exact same screen pixel.
     */
    public void zoomAtCursor(float wheelDelta, float cursorX, float cursorY, float canvasCenterX, float canvasCenterY) {
        if (wheelDelta == 0.0f) {
            return;
        }
        float wxBefore = screenToWorldX(cursorX, canvasCenterX);
        float wyBefore = screenToWorldY(cursorY, canvasCenterY);
        float factor = (float) Math.pow(1.14, wheelDelta);
        float nextZoom = clamp(zoom * factor, MIN_ZOOM, MAX_ZOOM);
        if (nextZoom == zoom) {
            return;
        }
        zoom = nextZoom;
        panX = cursorX - canvasCenterX - wxBefore * WORLD_UNIT_PX * zoom;
        panY = cursorY - canvasCenterY - wyBefore * WORLD_UNIT_PX * zoom;
    }

    public static boolean isNodeVisible(
            float screenX, float screenY, float radius,
            float clipMinX, float clipMinY, float clipMaxX, float clipMaxY) {
        return screenX + radius >= clipMinX
                && screenX - radius <= clipMaxX
                && screenY + radius >= clipMinY
                && screenY - radius <= clipMaxY;
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
