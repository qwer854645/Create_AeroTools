package com.createaerotools.util;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PneumaticSpringTest {
    @Test void secondForceUsesVelocityAfterFirstImpulse() {
        double speed = PneumaticSpring.speedAfterImpulse(4, 2, 2);
        assertEquals(0, speed);
        assertEquals(0, PneumaticSpring.impulse(0, speed, 0, 100, 2, 1000, 0.05));
    }

    @Test void invalidInputsAreRejectedBeforeNativeCalls() {
        assertThrows(IllegalArgumentException.class, () -> PneumaticSpring.impulse(Double.NaN, 0, 1, 1, 1, 1, 0.05));
        assertThrows(IllegalArgumentException.class, () -> PneumaticSpring.impulse(0, 0, 1, 1, -1, 1, 0.05));
    }
    @Test void springPullsWhenLongAndPushesWhenShort() {
        assertTrue(PneumaticSpring.impulse(1, 0, 100, 10, 1, 1000, 0.01) > 0);
        assertTrue(PneumaticSpring.impulse(-1, 0, 100, 10, 1, 1000, 0.01) < 0);
    }
    @Test void dampingCannotIncreaseRadialKineticEnergy() {
        for (double dt : new double[]{0.005, 0.05, 0.2}) {
            for (double speed : new double[]{-100, -1, 1, 100}) {
                double impulse = PneumaticSpring.impulse(0, speed, 0, 10000, 2, 64000, dt);
                double after = speed - 2 * impulse;
                assertTrue(after * after <= speed * speed + 1e-9);
            }
        }
    }
    @Test void impulseIsLimitedByForceAndDisabledControlHasNoImpulse() {
        assertEquals(2, PneumaticSpring.impulse(100, 100, 100000, 1000, 0.1, 100, 0.02));
        assertEquals(0, PneumaticSpring.impulse(100, 100, 0, 0, 1, 0, 0.05));
    }
}
