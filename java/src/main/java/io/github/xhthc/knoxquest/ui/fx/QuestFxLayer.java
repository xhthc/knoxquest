package io.github.xhthc.knoxquest.ui.fx;

import io.github.xhthc.knoxquest.core.NodeShape;

import java.util.List;

/**
 * Zero-allocation fixed-ring-buffer micro-FX layer for KnoxQuest.
 *
 * <p>Holds at most {@link #MAX_EFFECTS} ({@code 32}) concurrent transient effects in flat
 * primitive arrays (zero per-frame heap allocations). Respects {@code reducedMotion} strictly:
 * when enabled, {@link #step(float, boolean)} clears active transient rings and all spawn methods
 * become no-ops.
 */
public final class QuestFxLayer {
    public static final int MAX_EFFECTS = 32;
    public static final int MAX_EDGE_PULSES = 24;

    public static final float COMPLETION_DURATION_SEC = 0.38f;
    public static final float CLAIM_FLASH_DURATION_SEC = 0.26f;
    public static final float NODE_UNLOCK_DURATION_SEC = 0.22f;
    public static final float TOAST_DEFAULT_DURATION_SEC = 3.60f;
    public static final float WORLD_UNIT_PX = 108.0f;

    private static final byte KIND_EMPTY = 0;
    private static final byte KIND_COMPLETION_PULSE = 1;
    private static final byte KIND_CLAIM_FLASH = 2;
    private static final byte KIND_NODE_UNLOCK = 3;

    private static final String[] SHAPE_NAMES = {
        "circle", "square", "rsquare", "diamond", "pentagon",
        "hexagon", "octagon", "heart", "gear", "none"
    };
    private static final int SHAPE_CIRCLE = 0;
    private static final int SHAPE_SQUARE = 1;
    private static final int SHAPE_RSQUARE = 2;
    private static final int SHAPE_DIAMOND = 3;
    private static final int SHAPE_PENTAGON = 4;
    private static final int SHAPE_HEXAGON = 5;
    private static final int SHAPE_OCTAGON = 6;
    private static final int SHAPE_HEART = 7;
    private static final int SHAPE_GEAR = 8;
    private static final int SHAPE_NONE = 9;

    // Precomputed unit-circle radial directions for 4-tick and 8-tick tactical corner ticks.
    private static final float[] COS8 = new float[8];
    private static final float[] SIN8 = new float[8];
    static {
        for (int i = 0; i < 8; i++) {
            double angle = i * (Math.PI * 0.25) + (Math.PI * 0.25);
            COS8[i] = (float) Math.cos(angle);
            SIN8[i] = (float) Math.sin(angle);
        }
    }

    // Flat Struct-of-Arrays ring buffer (strictly 32 slots, zero runtime allocations).
    private final byte[] kind = new byte[MAX_EFFECTS];
    private final boolean[] worldSpace = new boolean[MAX_EFFECTS];
    private final float[] x = new float[MAX_EFFECTS];
    private final float[] y = new float[MAX_EFFECTS];
    private final float[] w = new float[MAX_EFFECTS];
    private final float[] h = new float[MAX_EFFECTS];
    private final float[] age = new float[MAX_EFFECTS];
    private final float[] duration = new float[MAX_EFFECTS];
    private final int[] color = new int[MAX_EFFECTS];
    private final int[] shapeCode = new int[MAX_EFFECTS];
    private final String[] questKey = new String[MAX_EFFECTS];

    private int ringCursor;
    private int activeCount;
    private float flowClock;
    private boolean reducedMotion;

    public int capacity() {
        return MAX_EFFECTS;
    }

    public int activeCount() {
        return activeCount;
    }

    public float flowClock() {
        return flowClock;
    }

    public boolean isReducedMotion() {
        return reducedMotion;
    }

    /** Clears every active transient effect slot immediately. */
    public void clear() {
        for (int i = 0; i < MAX_EFFECTS; i++) {
            kind[i] = KIND_EMPTY;
            questKey[i] = null;
        }
        activeCount = 0;
        ringCursor = 0;
    }

    /**
     * Advances all active FX timers and the edge-flow clock.
     * Under {@code reducedMotion}, clears all active transient rings and freezes flow immediately.
     */
    public void step(float dt, boolean reducedMotion) {
        this.reducedMotion = reducedMotion;
        if (reducedMotion) {
            if (activeCount > 0) {
                clear();
            }
            return;
        }
        float cdt = SpringMotion.clampDt(dt);
        if (cdt <= 0.0f) {
            return;
        }
        flowClock += cdt;
        if (flowClock > 3600.0f) {
            flowClock -= 3600.0f;
        }
        int remaining = 0;
        for (int i = 0; i < MAX_EFFECTS; i++) {
            if (kind[i] == KIND_EMPTY) {
                continue;
            }
            float nextAge = age[i] + cdt;
            if (nextAge >= duration[i]) {
                kind[i] = KIND_EMPTY;
                questKey[i] = null;
            } else {
                age[i] = nextAge;
                remaining++;
            }
        }
        activeCount = remaining;
    }

    /** Spawns a shape-matched completion contour pulse in screen space ({@code ~380 ms}). */
    public void spawnCompletionPulse(float cx, float cy, float baseRadius, String shape, int abgrColor) {
        if (reducedMotion || !Float.isFinite(cx) || !Float.isFinite(cy) || !Float.isFinite(baseRadius) || baseRadius <= 0f) {
            return;
        }
        int slot = allocateSlot();
        kind[slot] = KIND_COMPLETION_PULSE;
        worldSpace[slot] = false;
        x[slot] = cx;
        y[slot] = cy;
        w[slot] = baseRadius;
        h[slot] = 0.0f;
        age[slot] = 0.0f;
        duration[slot] = COMPLETION_DURATION_SEC;
        color[slot] = abgrColor;
        shapeCode[slot] = resolveShape(shape);
        questKey[slot] = null;
    }

    /** Spawns a shape-matched completion pulse anchored to world graph coordinates. */
    public void spawnCompletionPulseWorld(float worldX, float worldY, float baseNodeRadiusPx, String shape, int abgrColor) {
        if (reducedMotion || !Float.isFinite(worldX) || !Float.isFinite(worldY) || !Float.isFinite(baseNodeRadiusPx) || baseNodeRadiusPx <= 0f) {
            return;
        }
        int slot = allocateSlot();
        kind[slot] = KIND_COMPLETION_PULSE;
        worldSpace[slot] = true;
        x[slot] = worldX;
        y[slot] = worldY;
        w[slot] = baseNodeRadiusPx;
        h[slot] = 0.0f;
        age[slot] = 0.0f;
        duration[slot] = COMPLETION_DURATION_SEC;
        color[slot] = abgrColor;
        shapeCode[slot] = resolveShape(shape);
        questKey[slot] = null;
    }

    /** Spawns a crisp single-accent confirm border + upward confirm sweep on a reward tile ({@code ~260 ms}). */
    public void spawnClaimFlash(float rectX, float rectY, float rectW, float rectH, int accentAbgr) {
        if (reducedMotion || !Float.isFinite(rectX) || !Float.isFinite(rectY) || rectW <= 0f || rectH <= 0f) {
            return;
        }
        int slot = allocateSlot();
        kind[slot] = KIND_CLAIM_FLASH;
        worldSpace[slot] = false;
        x[slot] = rectX;
        y[slot] = rectY;
        w[slot] = rectW;
        h[slot] = rectH;
        age[slot] = 0.0f;
        duration[slot] = CLAIM_FLASH_DURATION_SEC;
        color[slot] = accentAbgr;
        shapeCode[slot] = SHAPE_SQUARE;
        questKey[slot] = null;
    }

    /** Spawns a crisp node unlock reveal ({@code scale 0.88 -> 1.0}, {@code ~220 ms}) in screen space. */
    public void spawnNodeUnlock(String questId, float cx, float cy, float baseRadius, String shape, int abgrColor) {
        spawnUnlockInternal(questId, false, cx, cy, baseRadius, shape, abgrColor);
    }

    /** Spawns a crisp node unlock reveal anchored to world graph coordinates. */
    public void spawnNodeUnlockWorld(String questId, float worldX, float worldY, float baseNodeRadiusPx, String shape, int abgrColor) {
        spawnUnlockInternal(questId, true, worldX, worldY, baseNodeRadiusPx, shape, abgrColor);
    }

    private void spawnUnlockInternal(
            String questId, boolean world, float px, float py, float baseRadius, String shape, int abgrColor) {
        if (reducedMotion || !Float.isFinite(px) || !Float.isFinite(py) || baseRadius <= 0f) {
            return;
        }
        // Reuse existing unlock slot for the same questId if present so rapid updates stay clean.
        int slot = -1;
        if (questId != null) {
            for (int i = 0; i < MAX_EFFECTS; i++) {
                if (kind[i] == KIND_NODE_UNLOCK && questId.equals(questKey[i])) {
                    slot = i;
                    break;
                }
            }
        }
        if (slot < 0) {
            slot = allocateSlot();
        }
        kind[slot] = KIND_NODE_UNLOCK;
        worldSpace[slot] = world;
        x[slot] = px;
        y[slot] = py;
        w[slot] = baseRadius;
        h[slot] = 0.0f;
        age[slot] = 0.0f;
        duration[slot] = NODE_UNLOCK_DURATION_SEC;
        color[slot] = abgrColor;
        shapeCode[slot] = resolveShape(shape);
        questKey[slot] = questId;
    }

    /**
     * Returns the active unlock reveal scale factor ({@code 0.88 -> 1.0}) for {@code questId},
     * or {@code 1.0} if no unlock animation is running or reduced motion is enabled.
     */
    public float nodeUnlockScale(String questId) {
        if (reducedMotion || questId == null || activeCount == 0) {
            return 1.0f;
        }
        for (int i = 0; i < MAX_EFFECTS; i++) {
            if (kind[i] == KIND_NODE_UNLOCK && questId.equals(questKey[i])) {
                float t = SpringMotion.easeOutCubic(age[i] / duration[i]);
                return 0.88f + 0.12f * t;
            }
        }
        return 1.0f;
    }

    /**
     * Returns the active unlock reveal alpha factor ({@code 0.0 -> 1.0}) for {@code questId},
     * or {@code 1.0} if no unlock animation is running or reduced motion is enabled.
     */
    public float nodeUnlockAlpha(String questId) {
        if (reducedMotion || questId == null || activeCount == 0) {
            return 1.0f;
        }
        for (int i = 0; i < MAX_EFFECTS; i++) {
            if (kind[i] == KIND_NODE_UNLOCK && questId.equals(questKey[i])) {
                return SpringMotion.easeOutCubic(age[i] / duration[i]);
            }
        }
        return 1.0f;
    }

    /** Renders all active screen-space effects (e.g. reward claim confirm flashes or lab previews). */
    public void renderScreen(FxDraw draw) {
        if (reducedMotion || activeCount == 0) {
            return;
        }
        for (int i = 0; i < MAX_EFFECTS; i++) {
            if (kind[i] == KIND_EMPTY || worldSpace[i]) {
                continue;
            }
            renderSlot(draw, i, x[i], y[i], w[i], h[i]);
        }
    }

    /**
     * Renders all active world-space graph effects transformed by the current camera pan/zoom
     * (using KnoxQuest's canonical {@code 108 px/world-unit} scale).
     */
    public void renderGraph(FxDraw draw, float panX, float panY, float zoom, float canvasCenterX, float canvasCenterY) {
        if (reducedMotion || activeCount == 0) {
            return;
        }
        float unit = WORLD_UNIT_PX * zoom;
        for (int i = 0; i < MAX_EFFECTS; i++) {
            if (kind[i] == KIND_EMPTY || !worldSpace[i]) {
                continue;
            }
            float sx = canvasCenterX + panX + x[i] * unit;
            float sy = canvasCenterY + panY + y[i] * unit;
            float sr = w[i] * zoom;
            if (sr < 4.0f) {
                continue;
            }
            renderSlot(draw, i, sx, sy, sr, h[i] * zoom);
        }
    }

    private void renderSlot(FxDraw draw, int slot, float px, float py, float pw, float ph) {
        float t = SpringMotion.clamp01(age[slot] / duration[slot]);
        switch (kind[slot]) {
            case KIND_COMPLETION_PULSE -> renderCompletionPulse(draw, px, py, pw, shapeCode[slot], color[slot], t);
            case KIND_CLAIM_FLASH -> renderClaimFlash(draw, px, py, pw, ph, color[slot], t);
            case KIND_NODE_UNLOCK -> renderNodeUnlock(draw, px, py, pw, shapeCode[slot], color[slot], t);
            default -> {
            }
        }
    }

    private void renderCompletionPulse(
            FxDraw draw, float cx, float cy, float baseRadius, int shape, int baseColor, float t) {
        float eased = SpringMotion.easeOutCubic(t);
        float alpha = (1.0f - eased) * 0.92f;
        if (alpha <= 0.02f) {
            return;
        }
        float expandedRadius = baseRadius * (1.04f + 0.44f * eased);
        float stroke = Math.max(0.85f, 1.85f - 0.9f * eased);
        int contourColor = scaleAlpha(baseColor, alpha);

        // Primary crisp shape-matched hairline contour (strictly flat line, zero bloom/glow).
        strokeShape(draw, shape, cx, cy, expandedRadius, contourColor, stroke);

        // Secondary tight inner echo only during first 55% of pulse for tactile mechanical crispness.
        if (t < 0.55f) {
            float innerT = SpringMotion.easeOutCubic(t / 0.55f);
            float innerR = baseRadius * (1.01f + 0.18f * innerT);
            int innerCol = scaleAlpha(baseColor, (1.0f - innerT) * 0.48f);
            strokeShape(draw, shape, cx, cy, innerR, innerCol, 1.0f);
        }

        // 4-8 crisp radial corner ticks traveling smoothly outward along exact shape vertices.
        float tickInner = baseRadius * (1.08f + 0.34f * eased);
        float tickLen = Math.max(3.0f, baseRadius * 0.18f * (1.0f - 0.45f * eased));
        int tickCol = scaleAlpha(baseColor, alpha * 0.88f);
        drawCornerTicks(draw, shape, cx, cy, tickInner, tickLen, tickCol, Math.max(1.0f, stroke * 0.9f));
    }

    private void renderClaimFlash(
            FxDraw draw, float rx, float ry, float rw, float rh, int accentColor, float t) {
        float eased = SpringMotion.easeOutQuint(t);
        float fade = 1.0f - SpringMotion.easeOutCubic(t);
        if (fade <= 0.02f) {
            return;
        }
        float x1 = snapEdge(rx);
        float y1 = snapEdge(ry);
        float x2 = snapEdge(rx + rw);
        float y2 = snapEdge(ry + rh);

        // Crisp single-accent border confirm flash hugging the slot edge.
        int borderCol = scaleAlpha(accentColor, fade * 0.95f);
        float thickness = 2.2f - 1.1f * eased;
        draw.rect(x1 - 1.0f, y1 - 1.0f, x2 + 1.0f, y2 + 1.0f, borderCol, 0.0f, thickness);

        // Brief flat surface confirm flash during the first 35% (strictly flat, zero gradient).
        if (t < 0.35f) {
            float fillAlpha = (1.0f - t / 0.35f) * 0.16f;
            draw.rectFilled(x1 + 1.0f, y1 + 1.0f, x2 - 1.0f, y2 - 1.0f, scaleAlpha(accentColor, fillAlpha), 0.0f);
        }

        // Subtle upward confirm hairline rising inside the tile + settling at the top rim.
        float sweepY = snapHalf(y2 - 2.0f - (y2 - y1 - 4.0f) * eased);
        int sweepCol = scaleAlpha(accentColor, fade * 0.85f);
        draw.line(x1 + 3.0f, sweepY, x2 - 3.0f, sweepY, sweepCol, 1.5f);

        // Small upward corner ticks rising 0..6 px above the top corners to confirm receipt.
        float lift = 6.0f * eased;
        float topY = snapHalf(y1 - 2.0f - lift);
        float cornerLen = Math.min(8.0f, rw * 0.18f);
        draw.line(x1, topY, x1 + cornerLen, topY, sweepCol, 1.25f);
        draw.line(x2 - cornerLen, topY, x2, topY, sweepCol, 1.25f);
    }

    private void renderNodeUnlock(
            FxDraw draw, float cx, float cy, float baseRadius, int shape, int baseColor, float t) {
        float eased = SpringMotion.easeOutCubic(t);
        float fade = 1.0f - eased;
        if (fade <= 0.02f) {
            return;
        }
        // Contracting crisp lock-in bracket from 1.18r -> 1.02r as node scales 0.88 -> 1.0.
        float frameR = baseRadius * (1.18f - 0.16f * eased);
        int col = scaleAlpha(baseColor, fade * 0.78f);
        strokeShape(draw, shape, cx, cy, frameR, col, 1.25f);
        drawCornerTicks(draw, shape, cx, cy, frameR + 2.0f, Math.max(3.0f, baseRadius * 0.12f), col, 1.1f);
    }

    /**
     * Renders bounded geometric pulse segments along an orthogonal or straight hovered dependency path.
     *
     * <p>Distinct calm cadences separate upstream prerequisites ({@code upstreamRequires == true})
     * from downstream unlocked children ({@code upstreamRequires == false}). Enforces a strict
     * {@link #MAX_EDGE_PULSES} cap per edge and emits zero draw calls under {@code reducedMotion}.
     */
    public void renderEdgeFlow(
            FxDraw draw,
            float[] xs,
            float[] ys,
            int pointCount,
            boolean upstreamRequires,
            int abgrColor,
            float thickness,
            float zoom,
            boolean reducedMotion) {
        if (reducedMotion || this.reducedMotion || pointCount < 2 || xs == null || ys == null) {
            return;
        }
        float safeZoom = Math.max(0.25f, Math.min(zoom, 3.0f));
        float totalLen = 0.0f;
        for (int i = 0; i < pointCount - 1; i++) {
            float dx = xs[i + 1] - xs[i];
            float dy = ys[i + 1] - ys[i];
            totalLen += (float) Math.hypot(dx, dy);
        }
        if (totalLen < 16.0f) {
            return;
        }

        // Distinct calm speed & pulse geometry: upstream requires (steady) vs downstream required_for (brisker).
        float speed = (upstreamRequires ? 44.0f : 64.0f) * safeZoom;
        float spacing = Math.max(40.0f, (upstreamRequires ? 68.0f : 56.0f) * safeZoom);
        float dashLen = Math.max(8.0f, (upstreamRequires ? 14.0f : 11.0f) * safeZoom);
        float step = Math.max(spacing, totalLen / MAX_EDGE_PULSES);
        float phase = (flowClock * speed) % step;
        float stroke = Math.max(1.5f, thickness + 0.8f);

        int emitted = 0;
        for (float headDist = phase; headDist < totalLen && emitted < MAX_EDGE_PULSES; headDist += step) {
            float tailDist = Math.max(0.0f, headDist - dashLen);
            float segLen = headDist - tailDist;
            if (segLen < 2.0f) {
                continue;
            }
            // Fade softly near both node ports so pulses emerge and enter cleanly.
            float edgeFade = Math.min(1.0f, Math.min(headDist / 16.0f, (totalLen - tailDist) / 16.0f));
            int col = scaleAlpha(abgrColor, 0.88f * edgeFade);
            drawPolylineSlice(draw, xs, ys, pointCount, tailDist, headDist, col, stroke);
            emitted++;
        }
    }

    /** Convenience overload for a straight two-point hovered edge (zero allocation). */
    public void renderStraightEdgeFlow(
            FxDraw draw,
            float x1,
            float y1,
            float x2,
            float y2,
            boolean upstreamRequires,
            int abgrColor,
            float thickness,
            float zoom,
            boolean reducedMotion) {
        if (reducedMotion || this.reducedMotion) {
            return;
        }
        float dx = x2 - x1;
        float dy = y2 - y1;
        float totalLen = (float) Math.hypot(dx, dy);
        if (totalLen < 16.0f) {
            return;
        }
        float ux = dx / totalLen;
        float uy = dy / totalLen;
        float safeZoom = Math.max(0.25f, Math.min(zoom, 3.0f));
        float speed = (upstreamRequires ? 44.0f : 64.0f) * safeZoom;
        float spacing = Math.max(40.0f, (upstreamRequires ? 68.0f : 56.0f) * safeZoom);
        float dashLen = Math.max(8.0f, (upstreamRequires ? 14.0f : 11.0f) * safeZoom);
        float step = Math.max(spacing, totalLen / MAX_EDGE_PULSES);
        float phase = (flowClock * speed) % step;
        float stroke = Math.max(1.5f, thickness + 0.8f);

        int emitted = 0;
        for (float headDist = phase; headDist < totalLen && emitted < MAX_EDGE_PULSES; headDist += step) {
            float tailDist = Math.max(0.0f, headDist - dashLen);
            if (headDist - tailDist < 2.0f) {
                continue;
            }
            float edgeFade = Math.min(1.0f, Math.min(headDist / 16.0f, (totalLen - tailDist) / 16.0f));
            int col = scaleAlpha(abgrColor, 0.88f * edgeFade);
            draw.line(x1 + ux * tailDist, y1 + uy * tailDist, x1 + ux * headDist, y1 + uy * headDist, col, stroke);
            emitted++;
        }
    }

    /** Convenience overload for a 3-segment orthogonal hovered edge (horizontal-vertical-horizontal). */
    public void renderOrthogonalEdgeFlow(
            FxDraw draw,
            float x1,
            float y1,
            float midX,
            float x2,
            float y2,
            boolean upstreamRequires,
            int abgrColor,
            float thickness,
            float zoom,
            boolean reducedMotion) {
        if (reducedMotion || this.reducedMotion) {
            return;
        }
        // Uses pre-allocated scratch arrays on this RenderThread instance (zero per-frame heap allocation).
        orthoX[0] = x1; orthoY[0] = y1;
        orthoX[1] = midX; orthoY[1] = y1;
        orthoX[2] = midX; orthoY[2] = y2;
        orthoX[3] = x2; orthoY[3] = y2;
        renderEdgeFlow(draw, orthoX, orthoY, 4, upstreamRequires, abgrColor, thickness, zoom, false);
    }

    private final float[] orthoX = new float[4];
    private final float[] orthoY = new float[4];

    /** Damped toast alpha curve ({@code 0.18s} crisp entrance, {@code 0.34s} calm exit). */
    public static float toastAlpha(float ageSec, float durationSec, boolean reducedMotion) {
        if (!Float.isFinite(ageSec) || !Float.isFinite(durationSec) || durationSec <= 0f || ageSec < 0f || ageSec >= durationSec) {
            return 0.0f;
        }
        if (reducedMotion) {
            return 1.0f;
        }
        float in = SpringMotion.easeOutCubic(ageSec / 0.18f);
        float out = SpringMotion.easeOutCubic((durationSec - ageSec) / 0.34f);
        return Math.min(in, out);
    }

    /** Damped top-center vertical slide offset in logical pixels ({@code -18 -> 0 -> -10}). */
    public static float toastOffsetY(float ageSec, float durationSec, boolean reducedMotion) {
        if (reducedMotion || !Float.isFinite(ageSec) || !Float.isFinite(durationSec) || durationSec <= 0f) {
            return 0.0f;
        }
        if (ageSec < 0.24f) {
            float t = SpringMotion.easeOutQuint(ageSec / 0.24f);
            return -18.0f * (1.0f - t);
        }
        float rem = durationSec - ageSec;
        if (rem < 0.34f) {
            float t = 1.0f - SpringMotion.clamp01(rem / 0.34f);
            return -10.0f * SpringMotion.easeOutCubic(t);
        }
        return 0.0f;
    }

    /** Normalized remaining toast lifetime in {@code [0.0, 1.0]}. */
    public static float toastRemainingFraction(float ageSec, float durationSec) {
        if (!Float.isFinite(ageSec) || !Float.isFinite(durationSec) || durationSec <= 0f) {
            return 0.0f;
        }
        return SpringMotion.clamp01(1.0f - ageSec / durationSec);
    }

    /**
     * Renders a pixel-snapped {@code 2px} hairline lifetime countdown bar flush along the bottom edge
     * of a toast card.
     */
    public static void renderToastTimerBar(
            FxDraw draw,
            float toastX,
            float toastY,
            float toastW,
            float toastH,
            float ageSec,
            float durationSec,
            int trackAbgr,
            int fillAbgr,
            float alpha) {
        if (toastW <= 2.0f || alpha <= 0.01f) {
            return;
        }
        float rem = toastRemainingFraction(ageSec, durationSec);
        float x1 = snapEdge(toastX + 1.0f);
        float x2 = snapEdge(toastX + toastW - 1.0f);
        float y2 = snapEdge(toastY + toastH - 1.0f);
        float y1 = y2 - 2.0f;
        draw.rectFilled(x1, y1, x2, y2, scaleAlpha(trackAbgr, alpha * 0.55f), 0.0f);
        float fillEnd = x1 + (x2 - x1) * rem;
        if (fillEnd > x1 + 0.5f) {
            draw.rectFilled(x1, y1, fillEnd, y2, scaleAlpha(fillAbgr, alpha), 0.0f);
        }
    }

    private int allocateSlot() {
        for (int i = 0; i < MAX_EFFECTS; i++) {
            int idx = (ringCursor + i) & (MAX_EFFECTS - 1);
            if (kind[idx] == KIND_EMPTY) {
                ringCursor = (idx + 1) & (MAX_EFFECTS - 1);
                activeCount++;
                return idx;
            }
        }
        // Buffer full: evict oldest slot at ringCursor while keeping activeCount capped at MAX_EFFECTS.
        int evicted = ringCursor;
        ringCursor = (ringCursor + 1) & (MAX_EFFECTS - 1);
        return evicted;
    }

    private static void drawPolylineSlice(
            FxDraw draw,
            float[] xs,
            float[] ys,
            int count,
            float startDist,
            float endDist,
            int color,
            float thickness) {
        float acc = 0.0f;
        for (int i = 0; i < count - 1; i++) {
            float x1 = xs[i];
            float y1 = ys[i];
            float x2 = xs[i + 1];
            float y2 = ys[i + 1];
            float segLen = (float) Math.hypot(x2 - x1, y2 - y1);
            if (segLen <= 1e-4f) {
                continue;
            }
            float segEnd = acc + segLen;
            if (segEnd > startDist && acc < endDist) {
                float a = Math.max(0.0f, (startDist - acc) / segLen);
                float b = Math.min(1.0f, (endDist - acc) / segLen);
                draw.line(
                        x1 + (x2 - x1) * a,
                        y1 + (y2 - y1) * a,
                        x1 + (x2 - x1) * b,
                        y1 + (y2 - y1) * b,
                        color,
                        thickness);
            }
            acc = segEnd;
            if (acc >= endDist) {
                break;
            }
        }
    }

    private static void strokeShape(FxDraw draw, int shape, float cx, float cy, float r, int color, float thickness) {
        if (shape == SHAPE_CIRCLE) {
            draw.circle(cx, cy, r, color, 40, thickness);
            return;
        }
        if (shape == SHAPE_SQUARE || shape == SHAPE_RSQUARE || shape == SHAPE_NONE) {
            float corner = shape == SHAPE_RSQUARE ? 2.0f : 0.0f;
            draw.rect(cx - r, cy - r, cx + r, cy + r, color, corner, thickness);
            return;
        }
        List<NodeShape.Point> path = NodeShape.path(SHAPE_NAMES[shape]);
        if (path == null || path.isEmpty()) {
            draw.rect(cx - r, cy - r, cx + r, cy + r, color, 0.0f, thickness);
            return;
        }
        for (int i = 0, n = path.size(); i < n; i++) {
            NodeShape.Point p = path.get(i);
            draw.pathLineTo(cx + r * p.x(), cy + r * p.y());
        }
        draw.pathStroke(color, true, thickness);
    }

    private static void drawCornerTicks(
            FxDraw draw, int shape, float cx, float cy, float innerR, float len, int color, float thickness) {
        switch (shape) {
            case SHAPE_SQUARE, SHAPE_RSQUARE, SHAPE_NONE -> {
                float outerR = innerR * 1.4142135f;
                for (int i = 0; i < 4; i++) {
                    float dirX = COS8[i * 2];
                    float dirY = SIN8[i * 2];
                    draw.line(
                            cx + dirX * outerR,
                            cy + dirY * outerR,
                            cx + dirX * (outerR + len),
                            cy + dirY * (outerR + len),
                            color,
                            thickness);
                }
            }
            case SHAPE_DIAMOND, SHAPE_PENTAGON, SHAPE_HEXAGON, SHAPE_OCTAGON -> {
                List<NodeShape.Point> path = NodeShape.path(SHAPE_NAMES[shape]);
                if (path != null) {
                    for (int i = 0, n = path.size(); i < n; i++) {
                        NodeShape.Point p = path.get(i);
                        float px = p.x();
                        float py = p.y();
                        float mag = (float) Math.hypot(px, py);
                        if (mag > 1e-4f) {
                            float ux = px / mag;
                            float uy = py / mag;
                            draw.line(
                                    cx + ux * innerR,
                                    cy + uy * innerR,
                                    cx + ux * (innerR + len),
                                    cy + uy * (innerR + len),
                                    color,
                                    thickness);
                        }
                    }
                }
            }
            default -> {
                // Circle, heart, gear: 8 calm radial ticks around the perimeter.
                for (int i = 0; i < 8; i++) {
                    float ux = COS8[i];
                    float uy = SIN8[i];
                    draw.line(
                            cx + ux * innerR,
                            cy + uy * innerR,
                            cx + ux * (innerR + len),
                            cy + uy * (innerR + len),
                            color,
                            thickness);
                }
            }
        }
    }

    private static int resolveShape(String shape) {
        if (shape == null) {
            return SHAPE_RSQUARE;
        }
        return switch (shape) {
            case "circle" -> SHAPE_CIRCLE;
            case "square" -> SHAPE_SQUARE;
            case "rsquare" -> SHAPE_RSQUARE;
            case "diamond" -> SHAPE_DIAMOND;
            case "pentagon" -> SHAPE_PENTAGON;
            case "hexagon" -> SHAPE_HEXAGON;
            case "octagon" -> SHAPE_OCTAGON;
            case "heart" -> SHAPE_HEART;
            case "gear" -> SHAPE_GEAR;
            case "none" -> SHAPE_NONE;
            default -> SHAPE_RSQUARE;
        };
    }

    /** Scales the existing alpha channel of an ABGR color by {@code factor} in {@code [0, 1]}. */
    public static int scaleAlpha(int abgr, float factor) {
        int baseAlpha = (abgr >>> 24) & 0xFF;
        int scaled = Math.round(baseAlpha * SpringMotion.clamp01(factor));
        return (abgr & 0x00FFFFFF) | (scaled << 24);
    }

    private static float snapHalf(float v) {
        return (float) Math.floor(v) + 0.5f;
    }

    private static float snapEdge(float v) {
        return Math.round(v);
    }
}
