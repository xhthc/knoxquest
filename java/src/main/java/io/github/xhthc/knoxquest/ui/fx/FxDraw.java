package io.github.xhthc.knoxquest.ui.fx;

/**
 * Minimal primitive-only vector drawing sink decoupled from Dear ImGui so pure-Java unit tests
 * can verify FX geometry and glyph bounds without native libraries or PZ JARs.
 */
public interface FxDraw {
    void line(float x1, float y1, float x2, float y2, int color, float thickness);

    void rect(float x1, float y1, float x2, float y2, int color, float rounding, float thickness);

    void rectFilled(float x1, float y1, float x2, float y2, int color, float rounding);

    void circle(float cx, float cy, float radius, int color, int segments, float thickness);

    void circleFilled(float cx, float cy, float radius, int color, int segments);

    void triangleFilled(float x1, float y1, float x2, float y2, float x3, float y3, int color);

    void pathLineTo(float x, float y);

    void pathStroke(int color, boolean closed, float thickness);

    void pathFillConvex(int color);
}
