package io.github.xhthc.knoxquest.ui.fx;

/**
 * Frame-rate independent, zero-allocation tactical motion primitives.
 *
 * <p>Uses the exact closed-form analytical solution for critically damped harmonic motion
 * (zero overshoot from rest, unconditional stability at 30 Hz, 75 Hz, 144 Hz, and 240 Hz)
 * with {@code dt} strictly clamped to {@code [0.0, 0.05]} seconds so lag spikes never diverge.
 */
public final class SpringMotion {
    public static final float MAX_DT = 0.05f;
    public static final float DEFAULT_EPSILON = 1e-4f;

    /** Restrained tactical angular frequencies (rad/s) tuned for crisp zero-bounce settling. */
    public static final float OMEGA_CAMERA = 18.0f;
    public static final float OMEGA_SIDEBAR = 24.0f;
    public static final float OMEGA_MODAL = 28.0f;
    public static final float OMEGA_HOVER = 32.0f;
    public static final float OMEGA_PROGRESS = 14.0f;

    /** Exponential decay rates (1/s) for {@link #damp(float, float, float, float)}. */
    public static final float LAMBDA_FAST = 22.0f;
    public static final float LAMBDA_MEDIUM = 14.0f;
    public static final float LAMBDA_SLOW = 8.0f;

    /** Standard tactical modal timing and subtle scale ramp. */
    public static final float MODAL_ALPHA_SEC = 0.12f;
    public static final float MODAL_START_SCALE = 0.96f;

    private SpringMotion() {
    }

    /** Clamps delta time to {@code [0.0, MAX_DT]}, treating non-finite or negative values as zero. */
    public static float clampDt(float dt) {
        if (!Float.isFinite(dt) || dt <= 0.0f) {
            return 0.0f;
        }
        return Math.min(dt, MAX_DT);
    }

    /** Clamps a normalized progress value to {@code [0.0, 1.0]}, mapping NaN/non-finite to 0. */
    public static float clamp01(float t) {
        if (!Float.isFinite(t) || t <= 0.0f) {
            return 0.0f;
        }
        return Math.min(t, 1.0f);
    }

    public static float lerp(float a, float b, float t) {
        return a + (b - a) * clamp01(t);
    }

    /** Cubic ease-out: crisp fast attack, steady deceleration, zero bounce. */
    public static float easeOutCubic(float t) {
        float inv = 1.0f - clamp01(t);
        return 1.0f - inv * inv * inv;
    }

    /** Quintic ease-out: decisive tactical snap-in for toasts and pulses. */
    public static float easeOutQuint(float t) {
        float inv = 1.0f - clamp01(t);
        float sq = inv * inv;
        return 1.0f - sq * sq * inv;
    }

    /** Smooth S-curve for reversible panel or camera transitions. */
    public static float easeInOutCubic(float t) {
        float u = clamp01(t);
        if (u < 0.5f) {
            return 4.0f * u * u * u;
        }
        float k = -2.0f * u + 2.0f;
        return 1.0f - (k * k * k) * 0.5f;
    }

    /** Frame-rate independent exponential smoothing toward {@code target}. */
    public static float damp(float current, float target, float lambda, float dt) {
        return damp(current, target, lambda, dt, false);
    }

    /** Frame-rate independent exponential smoothing with instant reduced-motion snap. */
    public static float damp(float current, float target, float lambda, float dt, boolean reducedMotion) {
        if (!Float.isFinite(target)) {
            return Float.isFinite(current) ? current : 0.0f;
        }
        if (reducedMotion || !Float.isFinite(current)) {
            return target;
        }
        float cdt = clampDt(dt);
        if (cdt == 0.0f || !Float.isFinite(lambda) || lambda <= 0.0f) {
            return current;
        }
        float factor = 1.0f - (float) Math.exp(-lambda * cdt);
        float next = current + (target - current) * factor;
        return Math.abs(target - next) <= DEFAULT_EPSILON ? target : next;
    }

    /**
     * Advances a critically damped spring position by {@code dt} using exact closed-form math.
     * Pair with {@link #stepSpringVelocity(float, float, float, float, float)} or use {@link Spring1D}.
     */
    public static float stepSpring(float current, float target, float velocity, float omega, float dt) {
        return stepSpring(current, target, velocity, omega, dt, false);
    }

    /** Advances a critically damped spring position; snaps directly to {@code target} under reduced motion. */
    public static float stepSpring(
            float current, float target, float velocity, float omega, float dt, boolean reducedMotion) {
        if (!Float.isFinite(target)) {
            return Float.isFinite(current) ? current : 0.0f;
        }
        if (reducedMotion || !Float.isFinite(current)) {
            return target;
        }
        float cdt = clampDt(dt);
        if (cdt == 0.0f || !Float.isFinite(omega) || omega <= 0.0f) {
            return current;
        }
        float v0 = Float.isFinite(velocity) ? velocity : 0.0f;
        double x0 = current - target;
        double w = omega;
        double exp = Math.exp(-w * cdt);
        double nextX = exp * (x0 + (v0 + w * x0) * cdt);
        float next = (float) (target + nextX);
        return Math.abs(next - target) <= DEFAULT_EPSILON && Math.abs(stepSpringVelocity(current, target, v0, omega, cdt, false)) <= DEFAULT_EPSILON * omega
                ? target
                : next;
    }

    /** Computes the exact critically damped velocity after {@code dt}. */
    public static float stepSpringVelocity(float current, float target, float velocity, float omega, float dt) {
        return stepSpringVelocity(current, target, velocity, omega, dt, false);
    }

    /** Computes the exact critically damped velocity; returns {@code 0} under reduced motion. */
    public static float stepSpringVelocity(
            float current, float target, float velocity, float omega, float dt, boolean reducedMotion) {
        if (reducedMotion || !Float.isFinite(target) || !Float.isFinite(current)) {
            return 0.0f;
        }
        float cdt = clampDt(dt);
        float v0 = Float.isFinite(velocity) ? velocity : 0.0f;
        if (cdt == 0.0f || !Float.isFinite(omega) || omega <= 0.0f) {
            return v0;
        }
        double x0 = current - target;
        double w = omega;
        double exp = Math.exp(-w * cdt);
        double nextV = exp * (v0 - w * (v0 + w * x0) * cdt);
        return Math.abs(nextV) <= DEFAULT_EPSILON && Math.abs(x0) <= DEFAULT_EPSILON ? 0.0f : (float) nextV;
    }

    /** Crisp modal entrance scale ({@code 0.96 -> 1.0}); snaps immediately under reduced motion. */
    public static float modalScale(float progress, boolean reducedMotion) {
        if (reducedMotion) {
            return 1.0f;
        }
        return MODAL_START_SCALE + (1.0f - MODAL_START_SCALE) * easeOutCubic(progress);
    }

    /** Crisp modal alpha ramp over {@link #MODAL_ALPHA_SEC} ({@code 120 ms}). */
    public static float modalAlpha(float elapsedSec, boolean reducedMotion) {
        if (reducedMotion) {
            return elapsedSec >= 0.0f ? 1.0f : 0.0f;
        }
        return easeOutCubic(elapsedSec / MODAL_ALPHA_SEC);
    }

    /**
     * Reusable primitive-backed 1D critically damped spring holder for sidebar width
     * ({@code 18 <-> 254}), modal progress, hover elevation, zoom, or progress bars.
     */
    public static final class Spring1D {
        private float value;
        private float velocity;
        private float omega;
        private final float epsilon;

        public Spring1D(float initialValue, float omega) {
            this(initialValue, omega, DEFAULT_EPSILON);
        }

        public Spring1D(float initialValue, float omega, float epsilon) {
            this.value = Float.isFinite(initialValue) ? initialValue : 0.0f;
            this.velocity = 0.0f;
            this.omega = Float.isFinite(omega) && omega > 0.0f ? omega : OMEGA_SIDEBAR;
            this.epsilon = Float.isFinite(epsilon) && epsilon > 0.0f ? epsilon : DEFAULT_EPSILON;
        }

        public float step(float target, float dt, boolean reducedMotion) {
            if (!Float.isFinite(target)) {
                return value;
            }
            if (reducedMotion || !Float.isFinite(value) || !Float.isFinite(velocity)) {
                value = target;
                velocity = 0.0f;
                return value;
            }
            float cdt = clampDt(dt);
            if (cdt == 0.0f) {
                return value;
            }
            double x0 = value - target;
            double v0 = velocity;
            double w = omega;
            double c = v0 + w * x0;
            double exp = Math.exp(-w * cdt);
            double nextX = exp * (x0 + c * cdt);
            double nextV = exp * (v0 - w * c * cdt);
            if (Math.abs(nextX) <= epsilon && Math.abs(nextV) <= epsilon * w) {
                value = target;
                velocity = 0.0f;
            } else {
                value = (float) (target + nextX);
                velocity = (float) nextV;
            }
            return value;
        }

        public void snap(float newValue) {
            this.value = Float.isFinite(newValue) ? newValue : 0.0f;
            this.velocity = 0.0f;
        }

        public void setOmega(float omega) {
            if (Float.isFinite(omega) && omega > 0.0f) {
                this.omega = omega;
            }
        }

        public float value() {
            return value;
        }

        public float velocity() {
            return velocity;
        }

        public boolean isSettled(float target) {
            return Math.abs(value - target) <= epsilon && Math.abs(velocity) <= epsilon * omega;
        }
    }

    /**
     * Reusable primitive-backed 2D critically damped spring holder for camera pan or pointer lag-free tracking.
     */
    public static final class Spring2D {
        private float x;
        private float y;
        private float vx;
        private float vy;
        private float omega;
        private final float epsilon;

        public Spring2D(float initialX, float initialY, float omega) {
            this(initialX, initialY, omega, DEFAULT_EPSILON);
        }

        public Spring2D(float initialX, float initialY, float omega, float epsilon) {
            this.x = Float.isFinite(initialX) ? initialX : 0.0f;
            this.y = Float.isFinite(initialY) ? initialY : 0.0f;
            this.omega = Float.isFinite(omega) && omega > 0.0f ? omega : OMEGA_CAMERA;
            this.epsilon = Float.isFinite(epsilon) && epsilon > 0.0f ? epsilon : DEFAULT_EPSILON;
        }

        public void step(float targetX, float targetY, float dt, boolean reducedMotion) {
            if (!Float.isFinite(targetX) || !Float.isFinite(targetY)) {
                return;
            }
            if (reducedMotion || !Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(vx) || !Float.isFinite(vy)) {
                x = targetX;
                y = targetY;
                vx = 0.0f;
                vy = 0.0f;
                return;
            }
            float cdt = clampDt(dt);
            if (cdt == 0.0f) {
                return;
            }
            double w = omega;
            double exp = Math.exp(-w * cdt);

            double x0 = x - targetX;
            double cx = vx + w * x0;
            double nextX = exp * (x0 + cx * cdt);
            double nextVx = exp * (vx - w * cx * cdt);
            if (Math.abs(nextX) <= epsilon && Math.abs(nextVx) <= epsilon * w) {
                x = targetX;
                vx = 0.0f;
            } else {
                x = (float) (targetX + nextX);
                vx = (float) nextVx;
            }

            double y0 = y - targetY;
            double cy = vy + w * y0;
            double nextY = exp * (y0 + cy * cdt);
            double nextVy = exp * (vy - w * cy * cdt);
            if (Math.abs(nextY) <= epsilon && Math.abs(nextVy) <= epsilon * w) {
                y = targetY;
                vy = 0.0f;
            } else {
                y = (float) (targetY + nextY);
                vy = (float) nextVy;
            }
        }

        public void snap(float newX, float newY) {
            this.x = Float.isFinite(newX) ? newX : 0.0f;
            this.y = Float.isFinite(newY) ? newY : 0.0f;
            this.vx = 0.0f;
            this.vy = 0.0f;
        }

        public void setOmega(float omega) {
            if (Float.isFinite(omega) && omega > 0.0f) {
                this.omega = omega;
            }
        }

        public float x() {
            return x;
        }

        public float y() {
            return y;
        }

        public float vx() {
            return vx;
        }

        public float vy() {
            return vy;
        }

        public boolean isSettled(float targetX, float targetY) {
            return Math.abs(x - targetX) <= epsilon
                    && Math.abs(y - targetY) <= epsilon
                    && Math.abs(vx) <= epsilon * omega
                    && Math.abs(vy) <= epsilon * omega;
        }
    }
}
