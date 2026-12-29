package io.github.xhthc.knoxquest.ui.fx;

import imgui.ImDrawList;
import imgui.flag.ImDrawFlags;

/**
 * Reusable zero-allocation {@link FxDraw} bridge backed by a Dear ImGui {@link ImDrawList}.
 * Keep one instance per renderer and call {@link #bind(ImDrawList)} each frame.
 */
public final class ImGuiFx implements FxDraw {
    private ImDrawList target;

    public ImGuiFx bind(ImDrawList drawList) {
        this.target = drawList;
        return this;
    }

    @Override
    public void line(float x1, float y1, float x2, float y2, int color, float thickness) {
        // AddLine adds half a logical pixel internally. Paths and fills use the supplied coordinates.
        target.addLine(x1-.5f, y1-.5f, x2-.5f, y2-.5f, color, thickness);
    }

    @Override
    public void rect(float x1, float y1, float x2, float y2, int color, float rounding, float thickness) {
        target.addRect(x1, y1, x2, y2, color, rounding, 0, thickness);
    }

    @Override
    public void rectFilled(float x1, float y1, float x2, float y2, int color, float rounding) {
        if (rounding <= 0f) {
            target.addRectFilled(x1, y1, x2, y2, color);
        } else {
            target.addRectFilled(x1, y1, x2, y2, color, rounding);
        }
    }

    @Override
    public void circle(float cx, float cy, float radius, int color, int segments, float thickness) {
        target.addCircle(cx, cy, radius, color, segments, thickness);
    }

    @Override
    public void circleFilled(float cx, float cy, float radius, int color, int segments) {
        target.addCircleFilled(cx, cy, radius, color, segments);
    }

    @Override
    public void triangleFilled(float x1, float y1, float x2, float y2, float x3, float y3, int color) {
        target.addTriangleFilled(x1, y1, x2, y2, x3, y3, color);
    }

    @Override
    public void pathLineTo(float x, float y) {
        target.pathLineTo(x, y);
    }

    @Override
    public void pathStroke(int color, boolean closed, float thickness) {
        target.pathStroke(color, closed ? ImDrawFlags.Closed : 0, thickness);
    }

    @Override
    public void pathFillConvex(int color) {
        target.pathFillConvex(color);
    }
}
