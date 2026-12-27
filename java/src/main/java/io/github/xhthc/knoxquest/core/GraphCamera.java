package io.github.xhthc.knoxquest.core;

import java.util.List;
import static java.lang.Math.*;

/**
 * Pure 2D graph camera supporting smooth pan, zoom-to-cursor and frustum culling.
 */
public final class GraphCamera {
    public static final float MIN_ZOOM = 0.005f;
    public static final float MAX_ZOOM = 3.0f;
    public static final float WORLD_UNIT_PX = 108.0f;

    public static boolean canPan(boolean textInput, boolean searchOpen) { return !textInput && !searchOpen; }
    public static boolean compact(float radius) { return radius<12; }
    public static QuestModel.Camera fit(List<QuestModel.Node> nodes,List<QuestModel.Zone> zones,
            List<QuestModel.CanvasLabel> labels, java.util.function.ToDoubleFunction<QuestModel.CanvasLabel> labelWidth,
            float width,float height) {
        float x0=Float.MAX_VALUE,x1=-x0,y0=x0,y1=-x0;
        for (var n:nodes) {
            float r=max(.8f,n.quest().scale()*.45f);
            x0=min(x0,n.x()-r); x1=max(x1,n.x()+r); y0=min(y0,n.y()-r); y1=max(y1,n.y()+r+.2f);
        }
        for (var z:zones) {
            x0=min(x0,z.x()); x1=max(x1,z.x()+z.w()); y0=min(y0,z.y()); y1=max(y1,z.y()+z.h());
        }
        for (var l:labels) {
            float half=(float)labelWidth.applyAsDouble(l)*l.scale()/(2*WORLD_UNIT_PX);
            x0=min(x0,l.x()-half); x1=max(x1,l.x()+half);
            y0=min(y0,l.y()-.15f*l.scale()); y1=max(y1,l.y()+.15f*l.scale());
        }
        if (x1<x0) return new QuestModel.Camera(0,0,1);
        float zoom=clamp(min((width-68)/(x1-x0),(height-112)/(y1-y0))/WORLD_UNIT_PX,MIN_ZOOM,1.4f);
        float scale=-WORLD_UNIT_PX*zoom/2;
        return new QuestModel.Camera((x0+x1)*scale,(y0+y1)*scale,zoom);
    }

    private float panX;
    private float panY;
    private float zoom = 1.0f;

    public QuestModel.Camera position() { return new QuestModel.Camera(panX,panY,zoom); }

    public void set(float x,float y,float scale) {
        panX=x; panY=y; zoom=clamp(scale,MIN_ZOOM,MAX_ZOOM);
    }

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
