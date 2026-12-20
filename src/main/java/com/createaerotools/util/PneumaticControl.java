package com.createaerotools.util;

/** Pure control math shared by the direct guide and its regression checks. */
public final class PneumaticControl {
    public static final double MAX_LEAD = 0.35D;

    private PneumaticControl() {}

    public static double advance(double command, double target, double actual, double speed, double dt,
                                 double maximum) {
        double goal = Math.clamp(target, ControlInput.MIN_LENGTH, maximum);
        double next = command + Math.clamp(goal - command, -speed * dt, speed * dt);
        // Limit only motion that increases strain. External displacement must not drag
        // an established holding target along with it. Reversal/unloading stays possible.
        if (Math.abs(next - actual) > MAX_LEAD
                && Math.abs(next - actual) > Math.abs(command - actual)) {
            double edge = actual + Math.copySign(MAX_LEAD, next - actual);
            return Math.abs(command - actual) <= MAX_LEAD ? edge : command;
        }
        return next;
    }

    public static double effectiveMass(double a, double b) {
        if (Double.isInfinite(a)) return b;
        if (Double.isInfinite(b)) return a;
        return 1.0D / (1.0D / a + 1.0D / b);
    }

    public static double force(double mass, double speed, double multiplier, double maximumForce) {
        double acceleration = Math.min(60.0D, speed / 0.3D * 2.25D * multiplier);
        return Math.min(maximumForce, mass * acceleration);
    }
}
