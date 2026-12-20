package com.createaerotools.util;

/** Simulated-time debounce, shared by physical rods and free pneumatic actuators. */
public final class ShaftOverload {
    private double age;
    private double duration;

    public boolean update(boolean overloaded, double dt, double breakAfter) {
        age += dt;
        duration = age <= 0.25D ? 0.0D
                : overloaded ? duration + dt : Math.max(0.0D, duration - 2.0D * dt);
        return duration >= Math.max(0.5D, breakAfter);
    }

    public boolean limited() { return duration > 0.1D; }
    public void reset() { age = 0; duration = 0; }
}
