package io.github.xhthc.knoxquest;

import io.github.xhthc.knoxquest.core.QuestModel;
import io.github.xhthc.knoxquest.ui.fx.FxDraw;
import io.github.xhthc.knoxquest.ui.fx.IconGlyphs;
import io.github.xhthc.knoxquest.ui.fx.QuestFxLayer;
import io.github.xhthc.knoxquest.ui.fx.SpringMotion;

import java.util.List;

/**
 * Pure-Java unit tests for {@link SpringMotion}, {@link QuestFxLayer}, and {@link IconGlyphs}.
 * Compiles and runs under {@code javac --release 21} with zero Project Zomboid or ImGui JARs.
 */
public final class MotionFxTests {
    private static int checks;

    private static void assertTrue(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("FAIL: " + message);
        }
    }

    private static void assertNear(float actual, float expected, float tolerance, String message) {
        checks++;
        if (!Float.isFinite(actual) || Math.abs(actual - expected) > tolerance) {
            throw new AssertionError("FAIL: " + message + " (actual=" + actual + ", expected=" + expected + ")");
        }
    }

    public static void main(String[] args) {
        testSpringStabilityAcrossFramerates();
        testSpringLagSpikesAndNonFiniteInputs();
        testSpringReducedMotionInstantSnap();
        testEasingAndModalCurves();
        testFxRingBufferOverflowAndExpiry();
        testFxReducedMotionContract();
        testFxShapesAndEdgeFlowCap();
        testFxToastMotionAndTimerBar();
        testIconGlyphsCatalogAndBounds();
        System.out.println("MotionFxTests PASSED (" + checks + " assertions)");
    }

    private static void testSpringStabilityAcrossFramerates() {
        float[] dts = { 1.0f / 144.0f, 1.0f / 75.0f, 1.0f / 60.0f, 1.0f / 30.0f };
        float[] midValues = new float[dts.length];
        float[] dampValues = new float[dts.length];

        for (int i = 0; i < dts.length; i++) {
            float dt = dts[i];
            int stepsHalfSec = Math.round(0.25f / dt);
            SpringMotion.Spring1D sidebar = new SpringMotion.Spring1D(18.0f, SpringMotion.OMEGA_SIDEBAR);
            float damped = 18.0f;
            float prev = 18.0f;

            for (int s = 0; s < stepsHalfSec; s++) {
                float val = sidebar.step(254.0f, dt, false);
                assertTrue(Float.isFinite(val), "Spring value finite at dt=" + dt);
                assertTrue(Float.isFinite(sidebar.velocity()), "Spring velocity finite at dt=" + dt);
                // Critically damped spring from rest must never overshoot target or move backwards.
                assertTrue(val >= prev - 1e-4f, "Monotonic increase at dt=" + dt);
                assertTrue(val <= 254.0f + 1e-4f, "Zero overshoot at dt=" + dt);
                prev = val;
                damped = SpringMotion.damp(damped, 254.0f, SpringMotion.LAMBDA_MEDIUM, dt, false);
                assertTrue(damped <= 254.0f + 1e-4f, "Damp bounded at dt=" + dt);
            }
            midValues[i] = sidebar.value();
            dampValues[i] = damped;

            // Step another 1.0s and verify clean convergence.
            int settleSteps = Math.round(1.0f / dt);
            for (int s = 0; s < settleSteps; s++) {
                sidebar.step(254.0f, dt, false);
            }
            assertTrue(sidebar.isSettled(254.0f), "Sidebar spring settled at dt=" + dt);
            assertNear(sidebar.value(), 254.0f, 1e-3f, "Sidebar converged at dt=" + dt);
            assertNear(sidebar.velocity(), 0.0f, 1e-3f, "Sidebar velocity zero at dt=" + dt);
        }

        // Exact analytical solution must match closely across 144Hz, 75Hz, 60Hz, and 30Hz.
        for (int i = 1; i < midValues.length; i++) {
            assertNear(midValues[i], midValues[0], 2.5f, "Frame-rate independent spring across rates index " + i);
            assertNear(dampValues[i], dampValues[0], 2.5f, "Frame-rate independent damp across rates index " + i);
        }

        // Static stepSpring / stepSpringVelocity parity with Spring1D.
        float v0 = 0.0f;
        float pos = SpringMotion.stepSpring(0.0f, 100.0f, v0, 20.0f, 1.0f / 60.0f);
        float vel = SpringMotion.stepSpringVelocity(0.0f, 100.0f, v0, 20.0f, 1.0f / 60.0f);
        SpringMotion.Spring1D holder = new SpringMotion.Spring1D(0.0f, 20.0f);
        holder.step(100.0f, 1.0f / 60.0f, false);
        assertNear(pos, holder.value(), 1e-5f, "Static stepSpring matches Spring1D value");
        assertNear(vel, holder.velocity(), 1e-5f, "Static stepSpringVelocity matches Spring1D velocity");

        // Spring2D camera convergence.
        SpringMotion.Spring2D cam = new SpringMotion.Spring2D(0.0f, 0.0f, SpringMotion.OMEGA_CAMERA);
        for (int i = 0; i < 90; i++) {
            cam.step(-420.0f, 180.0f, 1.0f / 60.0f, false);
        }
        assertTrue(cam.isSettled(-420.0f, 180.0f), "Spring2D camera settled");
        assertNear(cam.x(), -420.0f, 1e-3f, "Spring2D x converged");
        assertNear(cam.y(), 180.0f, 1e-3f, "Spring2D y converged");
    }

    private static void testSpringLagSpikesAndNonFiniteInputs() {
        // dt = 0 must leave state unchanged.
        SpringMotion.Spring1D s = new SpringMotion.Spring1D(18.0f, SpringMotion.OMEGA_SIDEBAR);
        assertNear(s.step(254.0f, 0.0f, false), 18.0f, 1e-6f, "dt=0 leaves spring unchanged");

        // Huge lag spike dt = 2.0s must clamp to 0.05s and never explode or overshoot.
        assertNear(SpringMotion.clampDt(2.0f), SpringMotion.MAX_DT, 1e-6f, "dt=2.0 clamped to MAX_DT");
        assertNear(SpringMotion.clampDt(-0.5f), 0.0f, 1e-6f, "Negative dt clamped to 0");
        assertNear(SpringMotion.clampDt(Float.NaN), 0.0f, 1e-6f, "NaN dt clamped to 0");
        assertNear(SpringMotion.clampDt(Float.POSITIVE_INFINITY), 0.0f, 1e-6f, "Inf dt clamped to 0");

        float afterSpike = s.step(254.0f, 2.0f, false);
        assertTrue(Float.isFinite(afterSpike) && afterSpike > 18.0f && afterSpike <= 254.0f,
                "Huge dt=2.0s lag spike stays finite and bounded: " + afterSpike);
        assertTrue(Float.isFinite(s.velocity()), "Velocity finite after lag spike");

        // Repeated 2.0s lag spikes still converge cleanly without overshoot.
        for (int i = 0; i < 30; i++) {
            float v = s.step(254.0f, 2.0f, false);
            assertTrue(Float.isFinite(v) && v <= 254.0f + 1e-4f, "Bounded after spike #" + i);
        }
        assertNear(s.value(), 254.0f, 1e-2f, "Converges after repeated lag spikes");

        // Non-finite current/velocity recover gracefully.
        float recovered = SpringMotion.stepSpring(Float.NaN, 50.0f, Float.POSITIVE_INFINITY, 20.0f, 0.016f);
        assertNear(recovered, 50.0f, 1e-6f, "NaN current recovers to target");
        float dampRecovered = SpringMotion.damp(Float.NaN, 12.0f, 10.0f, 0.016f);
        assertNear(dampRecovered, 12.0f, 1e-6f, "NaN damp recovers to target");
    }

    private static void testSpringReducedMotionInstantSnap() {
        SpringMotion.Spring1D rail = new SpringMotion.Spring1D(18.0f, SpringMotion.OMEGA_SIDEBAR);
        rail.step(254.0f, 1.0f / 60.0f, false);
        assertTrue(rail.velocity() > 0.0f, "Spring has velocity before reducedMotion snap");

        float snapped = rail.step(254.0f, 1.0f / 144.0f, true);
        assertNear(snapped, 254.0f, 1e-6f, "Spring1D snaps immediately under reducedMotion");
        assertNear(rail.velocity(), 0.0f, 1e-6f, "Spring1D velocity resets to 0 under reducedMotion");

        SpringMotion.Spring2D cam = new SpringMotion.Spring2D(10.0f, 20.0f, SpringMotion.OMEGA_CAMERA);
        cam.step(300.0f, -150.0f, 1.0f / 144.0f, true);
        assertNear(cam.x(), 300.0f, 1e-6f, "Spring2D X snaps immediately under reducedMotion");
        assertNear(cam.y(), -150.0f, 1e-6f, "Spring2D Y snaps immediately under reducedMotion");
        assertNear(cam.vx(), 0.0f, 1e-6f, "Spring2D vx resets to 0 under reducedMotion");
        assertNear(cam.vy(), 0.0f, 1e-6f, "Spring2D vy resets to 0 under reducedMotion");

        assertNear(SpringMotion.damp(18.0f, 254.0f, 14.0f, 1.0f / 144.0f, true), 254.0f, 1e-6f, "damp snaps");
        assertNear(SpringMotion.stepSpring(0.0f, 10.0f, 5.0f, 20.0f, 0.016f, true), 10.0f, 1e-6f, "stepSpring snaps");
        assertNear(SpringMotion.stepSpringVelocity(0.0f, 10.0f, 5.0f, 20.0f, 0.016f, true), 0.0f, 1e-6f, "stepSpringVelocity 0");
        assertNear(SpringMotion.modalScale(0.0f, true), 1.0f, 1e-6f, "modalScale snaps to 1.0");
        assertNear(SpringMotion.modalAlpha(0.0f, true), 1.0f, 1e-6f, "modalAlpha snaps to 1.0");
    }

    private static void testEasingAndModalCurves() {
        assertNear(SpringMotion.easeOutCubic(0.0f), 0.0f, 1e-6f, "easeOutCubic(0)");
        assertNear(SpringMotion.easeOutCubic(1.0f), 1.0f, 1e-6f, "easeOutCubic(1)");
        assertNear(SpringMotion.easeOutQuint(0.0f), 0.0f, 1e-6f, "easeOutQuint(0)");
        assertNear(SpringMotion.easeOutQuint(1.0f), 1.0f, 1e-6f, "easeOutQuint(1)");
        assertTrue(SpringMotion.easeOutQuint(0.3f) > SpringMotion.easeOutCubic(0.3f), "Quint rises faster than cubic");
        assertNear(SpringMotion.modalScale(0.0f, false), 0.96f, 1e-6f, "modalScale starts at 0.96");
        assertNear(SpringMotion.modalScale(1.0f, false), 1.0f, 1e-6f, "modalScale ends at 1.0");
        assertNear(SpringMotion.modalAlpha(0.12f, false), 1.0f, 1e-6f, "modalAlpha reaches 1.0 at 120ms");
    }

    private static void testFxRingBufferOverflowAndExpiry() {
        QuestFxLayer fx = new QuestFxLayer();
        assertTrue(fx.capacity() == 32, "Ring buffer fixed capacity is 32");
        assertTrue(fx.activeCount() == 0, "Starts empty");

        String[] shapes = {
            "circle", "square", "rsquare", "diamond", "pentagon",
            "hexagon", "octagon", "heart", "gear", "none"
        };
        for (int i = 0; i < 100; i++) {
            int mod = i % 3;
            if (mod == 0) {
                fx.spawnCompletionPulse(100 + i, 200, 34, shapes[i % shapes.length], 0xFF82CADF);
            } else if (mod == 1) {
                fx.spawnClaimFlash(300, 400, 52, 52, 0xFF75B8E5);
            } else {
                fx.spawnNodeUnlock("q_" + i, 500, 200, 34, shapes[i % shapes.length], 0xFFA1C7A1);
            }
            assertTrue(fx.activeCount() <= 32, "Active FX never exceeds cap 32 after spawn #" + i);
        }
        assertTrue(fx.activeCount() == 32, "Buffer saturated cleanly at exactly 32");

        // Step past the longest duration (380ms) and verify clean expiry to 0.
        for (int frame = 0; frame < 30; frame++) {
            fx.step(1.0f / 60.0f, false);
        }
        assertTrue(fx.activeCount() == 0, "All FX expire cleanly to 0 active (actual=" + fx.activeCount() + ")");
        assertNear(fx.nodeUnlockScale("q_98"), 1.0f, 1e-6f, "Expired unlock returns scale 1.0");
        assertNear(fx.nodeUnlockAlpha("q_98"), 1.0f, 1e-6f, "Expired unlock returns alpha 1.0");
    }

    private static void testFxReducedMotionContract() {
        QuestFxLayer fx = new QuestFxLayer();
        fx.spawnCompletionPulse(100, 100, 34, "hexagon", 0xFF82CADF);
        fx.spawnClaimFlash(200, 200, 52, 52, 0xFF75B8E5);
        fx.spawnNodeUnlock("q_unlock", 300, 300, 34, "diamond", 0xFFA1C7A1);
        assertTrue(fx.activeCount() == 3, "Three active FX before enabling reducedMotion");
        assertTrue(fx.nodeUnlockScale("q_unlock") < 1.0f, "Unlock starts scaled down (< 1.0)");

        // Enabling reducedMotion must immediately purge active transient FX and snap unlock.
        fx.step(1.0f / 60.0f, true);
        assertTrue(fx.activeCount() == 0, "reducedMotion clears all active transient FX");
        assertNear(fx.nodeUnlockScale("q_unlock"), 1.0f, 1e-6f, "reducedMotion snaps unlock scale to 1.0");
        assertNear(fx.nodeUnlockAlpha("q_unlock"), 1.0f, 1e-6f, "reducedMotion snaps unlock alpha to 1.0");

        // Subsequent spawns under reducedMotion must spawn 0 effects.
        fx.spawnCompletionPulse(100, 100, 34, "hexagon", 0xFF82CADF);
        fx.spawnCompletionPulseWorld(1.0f, 2.0f, 34, "octagon", 0xFF82CADF);
        fx.spawnClaimFlash(200, 200, 52, 52, 0xFF75B8E5);
        fx.spawnNodeUnlock("q_next", 300, 300, 34, "square", 0xFFA1C7A1);
        assertTrue(fx.activeCount() == 0, "Spawning under reducedMotion adds 0 FX");

        // Edge flow must emit 0 primitives under reducedMotion.
        RecordingDraw sink = new RecordingDraw();
        fx.renderStraightEdgeFlow(sink, 0, 0, 500, 0, true, 0xFF76BCF1, 2.0f, 1.0f, true);
        assertTrue(sink.primitives == 0, "Edge flow emits 0 primitives under reducedMotion");
    }

    private static void testFxShapesAndEdgeFlowCap() {
        QuestFxLayer fx = new QuestFxLayer();
        RecordingDraw sink = new RecordingDraw();

        // Every QuestModel shape must render cleanly without NaN/Inf.
        for (String shape : QuestModel.SHAPES) {
            fx.clear();
            sink.reset();
            fx.spawnCompletionPulse(400.0f, 300.0f, 34.0f, shape, 0xFF82CADF);
            fx.step(0.08f, false);
            fx.renderScreen(sink);
            assertTrue(sink.primitives > 0, "Completion pulse drew primitives for shape=" + shape);
            assertTrue(sink.allFinite, "All vertices finite for shape=" + shape);
        }

        // World-space graph FX rendering.
        fx.clear();
        sink.reset();
        fx.spawnCompletionPulseWorld(2.0f, -1.0f, 34.0f, "hexagon", 0xFFA1C7A1);
        fx.spawnNodeUnlockWorld("q_world", 3.0f, 0.0f, 34.0f, "diamond", 0xFF75B8E5);
        fx.step(0.05f, false);
        assertTrue(fx.nodeUnlockScale("q_world") > 0.88f && fx.nodeUnlockScale("q_world") < 1.0f,
                "Mid-flight unlock scale between 0.88 and 1.0");
        fx.renderGraph(sink, 0.0f, 0.0f, 1.0f, 960.0f, 540.0f);
        assertTrue(sink.primitives > 0 && sink.allFinite, "World-space graph FX rendered cleanly");

        // Edge chain flow hard cap check on an absurdly long 50,000px polyline.
        sink.reset();
        float[] xs = { 0.0f, 25000.0f, 25000.0f, 50000.0f };
        float[] ys = { 0.0f, 0.0f, 1000.0f, 1000.0f };
        fx.renderEdgeFlow(sink, xs, ys, 4, true, 0xFF76BCF1, 2.0f, 1.0f, false);
        assertTrue(sink.primitives > 0 && sink.primitives <= QuestFxLayer.MAX_EDGE_PULSES * 3,
                "Edge flow respects MAX_EDGE_PULSES cap (primitives=" + sink.primitives + ")");

        // Orthogonal helper.
        sink.reset();
        fx.renderOrthogonalEdgeFlow(sink, 100, 100, 220, 340, 240, false, 0xFFEAC981, 1.8f, 1.0f, false);
        assertTrue(sink.primitives > 0 && sink.allFinite, "Orthogonal edge flow drew cleanly");
    }

    private static void testFxToastMotionAndTimerBar() {
        assertNear(QuestFxLayer.toastOffsetY(0.0f, 3.6f, true), 0.0f, 1e-6f, "Toast offset 0 under reducedMotion");
        assertNear(QuestFxLayer.toastAlpha(0.0f, 3.6f, true), 1.0f, 1e-6f, "Toast alpha 1 under reducedMotion");
        assertTrue(QuestFxLayer.toastOffsetY(0.0f, 3.6f, false) < -15.0f, "Toast enters from above");
        assertNear(QuestFxLayer.toastOffsetY(1.0f, 3.6f, false), 0.0f, 1e-6f, "Toast rests at y-offset 0");
        assertNear(QuestFxLayer.toastRemainingFraction(1.8f, 3.6f), 0.5f, 1e-5f, "Half remaining at midpoint");

        RecordingDraw sink = new RecordingDraw();
        QuestFxLayer.renderToastTimerBar(sink, 400, 20, 344, 56, 1.2f, 3.6f, 0xFF3A3D42, 0xFF75B8E5, 1.0f);
        assertTrue(sink.primitives == 2 && sink.allFinite, "Toast hairline timer bar draws track + fill");
    }

    private static void testIconGlyphsCatalogAndBounds() {
        List<String> requiredKeys = List.of(
            "gift", "pin", "pinFilled", "search", "teams", "filter", "info",
            "emergency", "settings", "pencil", "close", "chevronLeft", "chevronRight",
            "lock", "check", "link", "undo", "redo", "save", "folder",
            "exportIcon", "importIcon", "mapPin", "recipeBook", "compass"
        );
        assertTrue(IconGlyphs.Glyph.values().length == requiredKeys.size(),
                "Exact 25 required IconGlyphs entries present");
        for (String key : requiredKeys) {
            IconGlyphs.Glyph g = IconGlyphs.fromKey(key);
            assertTrue(g != null && g.key().equals(key), "Glyph key resolves cleanly: " + key);
        }
        assertTrue(IconGlyphs.fromToolName("ClaimAll") == IconGlyphs.Glyph.GIFT, "FieldAtlas ClaimAll -> GIFT");
        assertTrue(IconGlyphs.fromToolName("Guide") == IconGlyphs.Glyph.INFO, "FieldAtlas Guide -> INFO");
        assertTrue(IconGlyphs.fromToolName("Edit") == IconGlyphs.Glyph.PENCIL, "FieldAtlas Edit -> PENCIL");

        float[] sizes = { 16.0f, 20.0f, 24.0f, 32.0f };
        float[] scales = { 0.85f, 1.0f, 1.15f, 1.25f };
        RecordingDraw sink = new RecordingDraw();

        for (IconGlyphs.Glyph glyph : IconGlyphs.Glyph.values()) {
            for (float baseSize : sizes) {
                for (float uiScale : scales) {
                    float size = baseSize * uiScale;
                    float cx = 128.0f;
                    float cy = 96.0f;
                    sink.reset();
                    IconGlyphs.draw(sink, glyph, cx, cy, size, 0xFFEBF0F1);
                    assertTrue(sink.primitives > 0, "Glyph drew primitives: " + glyph.key() + " @" + size);
                    assertTrue(sink.allFinite, "Glyph coordinates finite: " + glyph.key() + " @" + size);
                    float pad = size * 0.5f + 1.6f;
                    assertTrue(sink.minX >= cx - pad && sink.maxX <= cx + pad,
                            "Glyph X within bounds (" + sink.minX + ".." + sink.maxX + " vs " + (cx - pad) + ".." + (cx + pad)
                                    + ") for " + glyph.key() + " @" + size);
                    assertTrue(sink.minY >= cy - pad && sink.maxY <= cy + pad,
                            "Glyph Y within bounds (" + sink.minY + ".." + sink.maxY + " vs " + (cy - pad) + ".." + (cy + pad)
                                    + ") for " + glyph.key() + " @" + size);
                }
            }
        }
    }

    private static final class RecordingDraw implements FxDraw {
        int primitives;
        boolean allFinite = true;
        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;

        void reset() {
            primitives = 0;
            allFinite = true;
            minX = Float.POSITIVE_INFINITY;
            minY = Float.POSITIVE_INFINITY;
            maxX = Float.NEGATIVE_INFINITY;
            maxY = Float.NEGATIVE_INFINITY;
        }

        private void point(float x, float y) {
            if (!Float.isFinite(x) || !Float.isFinite(y)) {
                allFinite = false;
                return;
            }
            if (x < minX) minX = x;
            if (x > maxX) maxX = x;
            if (y < minY) minY = y;
            if (y > maxY) maxY = y;
        }

        @Override
        public void line(float x1, float y1, float x2, float y2, int color, float thickness) {
            point(x1, y1);
            point(x2, y2);
            if (!Float.isFinite(thickness)) allFinite = false;
            primitives++;
        }

        @Override
        public void rect(float x1, float y1, float x2, float y2, int color, float rounding, float thickness) {
            point(x1, y1);
            point(x2, y2);
            primitives++;
        }

        @Override
        public void rectFilled(float x1, float y1, float x2, float y2, int color, float rounding) {
            point(x1, y1);
            point(x2, y2);
            primitives++;
        }

        @Override
        public void circle(float cx, float cy, float radius, int color, int segments, float thickness) {
            point(cx - radius, cy - radius);
            point(cx + radius, cy + radius);
            primitives++;
        }

        @Override
        public void circleFilled(float cx, float cy, float radius, int color, int segments) {
            point(cx - radius, cy - radius);
            point(cx + radius, cy + radius);
            primitives++;
        }

        @Override
        public void triangleFilled(float x1, float y1, float x2, float y2, float x3, float y3, int color) {
            point(x1, y1);
            point(x2, y2);
            point(x3, y3);
            primitives++;
        }

        @Override
        public void pathLineTo(float x, float y) {
            point(x, y);
        }

        @Override
        public void pathStroke(int color, boolean closed, float thickness) {
            if (!Float.isFinite(thickness)) allFinite = false;
            primitives++;
        }

        @Override
        public void pathFillConvex(int color) {
            primitives++;
        }
    }
}
