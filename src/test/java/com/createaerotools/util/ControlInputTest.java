package com.createaerotools.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ControlInputTest {
    @Test
    void unlimitedTravelNeverProducesInfinityOrNaN() {
        for (double max : new double[]{0.0D, Double.POSITIVE_INFINITY}) {
            for (int power = 0; power <= 15; power++) {
                double length = ControlInput.signalLength(power, 100, max);
                assertTrue(Double.isFinite(length));
                assertTrue(length >= 0.5D && length <= 1024.0D);
            }
            assertEquals(0.5D, ControlInput.signalLength(0, 100, max));
            assertEquals(1024.0D, ControlInput.signalLength(15, 100, max));
        }
    }

    @Test
    void scaleAndSignalRespectFiniteTravelLimit() {
        assertEquals(8.0D, ControlInput.signalLength(15, 100, 8.0D));
        assertEquals(4.25D, ControlInput.signalLength(15, 50, 8.0D));
        assertEquals(8.0D, ControlInput.signalLength(15, 200, 8.0D));
        assertEquals(0.5D, ControlInput.signalLength(0, 200, 8.0D));
        assertEquals(0.5D, ControlInput.signalLength(15, 100, 0.1D));
    }

    @Test
    void signalLengthIsMonotonicAndBoundedAcrossSupportedScales() {
        for (int scale = 5; scale <= 200; scale += 5) {
            double previous = 0.5D;
            for (int power = 0; power <= 15; power++) {
                double next = ControlInput.signalLength(power, scale, 8.0D);
                assertTrue(next >= previous && next <= 8.0D);
                previous = next;
            }
        }
    }

    @Test
    void invalidNetworkCoordinatesAndRotationsAreRejected() {
        assertTrue(ControlInput.finiteVector(20_481_032.5D, 128.5D, 20_495_367.875D));
        assertFalse(ControlInput.finiteVector(Double.NaN, 0, 0));
        assertFalse(ControlInput.finiteVector(0, Double.POSITIVE_INFINITY, 0));
        assertFalse(ControlInput.finiteVector(0, 0, Double.NEGATIVE_INFINITY));
        assertTrue(ControlInput.validOrientation(1.0D));
        assertFalse(ControlInput.validOrientation(0.0D));
        assertFalse(ControlInput.validOrientation(Double.NaN));
        assertFalse(ControlInput.validOrientation(Double.POSITIVE_INFINITY));
        assertFalse(ControlInput.validOrientation(1.0E20D));
    }
}
