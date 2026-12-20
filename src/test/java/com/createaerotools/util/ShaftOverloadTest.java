package com.createaerotools.util;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ShaftOverloadTest {
    @Test
    void briefImpactsRecoverButPersistentLoadBreaksAtDifferentSubsteps() {
        for (double dt : new double[]{0.05, 0.01, 0.005}) {
            ShaftOverload guard = new ShaftOverload();
            for (int i = 0; i < (int) (0.2 / dt); i++) assertFalse(guard.update(true, dt, 0.5));
            for (int i = 0; i < (int) (0.3 / dt); i++) assertFalse(guard.update(false, dt, 0.5));
            boolean broken = false;
            for (int i = 0; i < (int) (0.6 / dt); i++) broken |= guard.update(true, dt, 0.5);
            assertTrue(broken);
            guard.reset();
            assertFalse(guard.update(true, dt, 0.5));
        }
    }
}
