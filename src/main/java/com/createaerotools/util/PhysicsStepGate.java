package com.createaerotools.util;

/** A link can be called by several actors, but may act only once per simulation substep. */
public final class PhysicsStepGate {
    private long tick = Long.MIN_VALUE;
    private long fraction;

    public boolean enter(long gameTick, double partialPhysicsTick) {
        if (!Double.isFinite(partialPhysicsTick)) return false;
        long bits = Double.doubleToLongBits(partialPhysicsTick);
        if (gameTick == tick && bits == fraction) return false;
        tick = gameTick;
        fraction = bits;
        return true;
    }
}
