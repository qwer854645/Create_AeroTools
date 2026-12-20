package com.createaerotools.util;

/** Force-setting smoothing; independent of game state and constraint ownership. */
public final class PneumaticMotor {
    private PneumaticMotor() {}

    public static double ramp(double current, double target, double reference, double seconds, double dt) {
        if (!Double.isFinite(current) || current < 0 || !Double.isFinite(target) || target < 0
                || !Double.isFinite(reference) || reference < 0 || !Double.isFinite(seconds) || seconds < 0
                || !Double.isFinite(dt) || dt <= 0) throw new IllegalArgumentException("Invalid force ramp");
        if (seconds <= 0) return target;
        double step = Math.max(reference, Math.max(current, target)) * dt / seconds;
        return current + Math.clamp(target - current, -step, step);
    }

    public static double damping(double baselineForce, double effectiveMass, double multiplier) {
        return 2.0D * Math.sqrt(baselineForce / PneumaticControl.MAX_LEAD * effectiveMass) * multiplier;
    }
}
