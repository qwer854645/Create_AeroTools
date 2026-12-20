package com.createaerotools.util;

/** Implicit scalar spring/damper step. Positive impulse pulls A towards B. */
public final class PneumaticSpring {
    private PneumaticSpring() {}

    public static double impulse(double error, double radialSpeed, double stiffness, double damping,
                                 double inverseEffectiveMass, double maximumForce, double dt) {
        if (!Double.isFinite(error) || !Double.isFinite(radialSpeed)
                || !Double.isFinite(stiffness) || stiffness < 0
                || !Double.isFinite(damping) || damping < 0
                || !Double.isFinite(inverseEffectiveMass) || inverseEffectiveMass < 0
                || !Double.isFinite(maximumForce) || maximumForce < 0
                || !Double.isFinite(dt) || dt <= 0) {
            throw new IllegalArgumentException("Invalid spring inputs");
        }
        double denominator = 1 + (damping * dt + stiffness * dt * dt) * inverseEffectiveMass;
        double impulse = (stiffness * error + (damping + stiffness * dt) * radialSpeed) * dt / denominator;
        return Math.clamp(impulse, -maximumForce * dt, maximumForce * dt);
    }

    /** Relative anchor speed after applying +J to A and -J to B along the axis. */
    public static double speedAfterImpulse(double radialSpeed, double impulse, double inverseAnchorMass) {
        return radialSpeed - impulse * inverseAnchorMass;
    }
}
