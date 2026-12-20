package com.createaerotools.util;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PhysicsStepGateTest {
    @Test void rejectsDuplicateActorsButAllowsFollowingSubstepsAndTicks() {
        PhysicsStepGate gate = new PhysicsStepGate();
        assertTrue(gate.enter(10, 0.25));
        assertFalse(gate.enter(10, 0.25));
        assertTrue(gate.enter(10, 0.5));
        assertTrue(gate.enter(11, 0.25));
        assertFalse(gate.enter(11, Double.NaN));
    }
}
