package com.createaerotools.util;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PneumaticEndStopTest {
    @Test void fractureCalibrationDoesNotUseSolverStep() {
        double expected = PneumaticEndStop.breakingLoad(8.2, 3, 0.5, 8, 128000, 2000, 0.5);
        for (double dt : new double[]{0.005, 0.01, 0.025, 0.05}) {
            assertEquals(expected, PneumaticEndStop.breakingLoad(8.2, 3, 0.5, 8, 128000, 2000, 0.5));
            assertTrue(Double.isFinite(PneumaticEndStop.stabilizedLoad(8.2, 3, 0.5, 8, 128000, 2000, 0.5, dt)));
        }
    }
    @Test void offCenterComplianceReducesLoadAndNoContactRemainsZero() {
        double central = PneumaticEndStop.stabilizedLoad(8.1, 1, 0.5, 8, 128000, 2000, 0.5, 0.01);
        double offset = PneumaticEndStop.stabilizedLoad(8.1, 1, 0.5, 8, 128000, 2000, 2, 0.01);
        assertTrue(offset > 0 && offset < central);
        assertEquals(0, PneumaticEndStop.stabilizedLoad(4, 20, 0.5, 8, 128000, 2000, 2, 0.01));
    }

    @Test void invalidEffectiveMassIsRejected() {
        assertThrows(IllegalArgumentException.class, () ->
                PneumaticEndStop.stabilizedLoad(9, 1, 0.5, 8, 128000, 2000, Double.NaN, 0.01));
    }
    @Test void noLoadInsideTravelEvenAtHighSpeed() {
        assertEquals(0, PneumaticEndStop.load(4, 100, 0.5, 8, 128000, 2000));
    }
    @Test void extensionPullsAndCompressionPushes() {
        assertEquals(12800, PneumaticEndStop.load(8.1, 0, 0.5, 8, 128000, 2000), 1e-7);
        assertEquals(-12800, PneumaticEndStop.load(0.4, 0, 0.5, 8, 128000, 2000), 1e-7);
    }
    @Test void dampingOnlyOpposesFurtherPenetration() {
        assertEquals(14800, PneumaticEndStop.load(8.1, 1, 0.5, 8, 128000, 2000), 1e-7);
        assertEquals(12800, PneumaticEndStop.load(8.1, -1, 0.5, 8, 128000, 2000), 1e-7);
        assertEquals(0, PneumaticEndStop.load(100, 10, 0.5, Double.POSITIVE_INFINITY, 128000, 2000));
    }
}
