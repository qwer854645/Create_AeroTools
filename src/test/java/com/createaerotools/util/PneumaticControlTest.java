package com.createaerotools.util;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PneumaticControlTest {
    @Test
    void externalDisplacementDoesNotMoveHoldingTarget() {
        assertEquals(2, PneumaticControl.advance(2, 2, 4, 2, 0.05, 8));
        assertEquals(4, PneumaticControl.advance(4, 4, 2, 2, 0.05, 8));
        assertEquals(2.1, PneumaticControl.advance(2, 3, 4, 2, 0.05, 8), 1.0E-9);
    }
    @Test
    void commandMovesInBothDirectionsAtConfiguredSpeed() {
        assertEquals(2.1D, PneumaticControl.advance(2, 8, 2, 2, 0.05, 8), 1.0E-9);
        assertEquals(1.9D, PneumaticControl.advance(2, 0.5, 2, 2, 0.05, 8), 1.0E-9);
    }

    @Test
    void stalledActuatorDoesNotAccumulateErrorAndCanReverse() {
        double command = 2;
        for (int i = 0; i < 1000; i++) command = PneumaticControl.advance(command, 8, 2, 2, 0.05, 8);
        assertEquals(2.35D, command, 1.0E-9);
        assertEquals(2.25D, PneumaticControl.advance(command, 0.5, 2, 2, 0.05, 8), 1.0E-9);
    }

    @Test
    void targetDoesNotOvershootTravelAndHoldingStaysUnchanged() {
        assertEquals(8, PneumaticControl.advance(8, 99, 8, 2, 0.05, 8));
        assertEquals(0.5, PneumaticControl.advance(0.5, 0, 0.5, 2, 0.05, 8));
        assertEquals(3, PneumaticControl.advance(3, 3, 3, 2, 0.05, 8));
    }

    @Test
    void massAndForceAreSymmetricAndCapped() {
        assertEquals(10, PneumaticControl.effectiveMass(10, Double.POSITIVE_INFINITY));
        assertEquals(10, PneumaticControl.effectiveMass(Double.POSITIVE_INFINITY, 10));
        assertEquals(5, PneumaticControl.effectiveMass(10, 10));
        assertEquals(PneumaticControl.effectiveMass(12, 30), PneumaticControl.effectiveMass(30, 12));
        assertEquals(600, PneumaticControl.force(10, 32, 16, 64000));
        assertEquals(64000, PneumaticControl.force(1_000_000, 2, 4, 64000));
    }
}
