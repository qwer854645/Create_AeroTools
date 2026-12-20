package com.createaerotools.util;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StabilizerGroupMathTest {
    @Test void rangeStressIsIndependentOfTargetCountAndSharedOnce() {
        assertEquals(32, StabilizerGroupMath.stress(128, 1, 0.25));
        assertEquals(48, StabilizerGroupMath.stress(384, 2, 0.25));
        assertEquals(96, StabilizerGroupMath.stress(384, 2, 0.25) * 2);
        assertEquals(0, StabilizerGroupMath.stress(0, 2, 0.25));
    }
    @Test void singleUnitHasNoBonus() {
        assertEquals(16, StabilizerGroupMath.radius(16, 1, 256));
    }
    @Test void sumThenMultiplyAndCapWithoutRecursiveBonus() {
        assertEquals(48, StabilizerGroupMath.radius(32, 2, 256));
        assertEquals(72, StabilizerGroupMath.radius(48, 3, 256));
        assertEquals(256, StabilizerGroupMath.radius(320, 10, 256));
    }
    @Test void enlargedDefaultsStillApplyOneBonusAndAnUpperBound() {
        assertEquals(128, StabilizerGroupMath.radius(128, 1, 1024));
        assertEquals(384, StabilizerGroupMath.radius(256, 2, 1024));
        assertEquals(1024, StabilizerGroupMath.radius(1024, 8, 1024));
    }
}
