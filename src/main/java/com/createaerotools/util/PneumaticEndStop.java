package com.createaerotools.util;

/** Signed tensile load; compression is positive outward force on endpoint A's opposite. */
public final class PneumaticEndStop {
    /** Fixed material calibration interval; actual solver dt must not change fracture strength. */
    public static final double MATERIAL_REFERENCE_STEP = 0.01D;
    private PneumaticEndStop() {}

    public static double breakingLoad(double length, double radialVelocity, double minimum, double maximum,
                                      double stiffness, double damping, double inverseAnchorMass) {
        return stabilizedLoad(length, radialVelocity, minimum, maximum, stiffness, damping,
                inverseAnchorMass, MATERIAL_REFERENCE_STEP);
    }

    public static double stabilizedLoad(double length, double radialVelocity, double minimum, double maximum,
                                        double stiffness, double damping, double inverseAnchorMass, double dt) {
        if (!Double.isFinite(length) || !Double.isFinite(radialVelocity)
                || !Double.isFinite(minimum) || Double.isNaN(maximum) || maximum < minimum
                || !Double.isFinite(stiffness) || stiffness < 0 || !Double.isFinite(damping) || damping < 0
                || !Double.isFinite(inverseAnchorMass) || inverseAnchorMass < 0 || !Double.isFinite(dt) || dt <= 0) {
            throw new IllegalArgumentException("Invalid end-stop inputs");
        }
        double raw = load(length, radialVelocity, minimum, maximum, stiffness, damping);
        return raw / (1 + (damping * dt + stiffness * dt * dt) * inverseAnchorMass);
    }

    /** Positive pulls A towards B; negative pushes them apart. No damping before contact. */
    public static double load(double length, double radialVelocity, double minimum, double maximum,
                              double stiffness, double damping) {
        if (length > maximum) {
            return stiffness * (length - maximum) + damping * Math.max(0, radialVelocity);
        }
        if (length < minimum) {
            return -stiffness * (minimum - length) + damping * Math.min(0, radialVelocity);
        }
        return 0;
    }
}
