package com.createaerotools.util;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PneumaticMotorTest {
    @Test
    void initialForceRampsWithoutJumpingOrOvershooting() {
        double force = 0;
        for (int i = 0; i < 10; i++) {
            force = PneumaticMotor.ramp(force, 1000, 1000, 0.5, 0.05);
            assertEquals((i + 1) * 100, force, 1.0E-8);
        }
        assertEquals(1000, PneumaticMotor.ramp(force, 1000, 1000, 0.5, 1));
        assertEquals(500, PneumaticMotor.ramp(1000, 500, 1000, 0, 0.05));
    }

    @Test
    void dampingCanBeAdjustedWithoutChangingStrength() {
        double baseline = PneumaticMotor.damping(1000, 20, 1);
        assertEquals(0, PneumaticMotor.damping(1000, 20, 0));
        assertEquals(baseline * 2, PneumaticMotor.damping(1000, 20, 2), 1.0E-8);
    }
}
