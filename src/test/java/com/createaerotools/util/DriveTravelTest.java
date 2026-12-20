package com.createaerotools.util;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DriveTravelTest {
    @Test void shortShaftsHaveUsefulStretchAllowance() {
        assertEquals(3, DriveTravel.brassSnapLength(1, 150, 2));
        assertEquals(4, DriveTravel.brassSnapLength(2, 150, 2));
    }

    @Test void linkingAtReachLimitStillAllowsStretch() {
        assertEquals(12, DriveTravel.brassSnapLength(8, 150, 2));
        assertEquals(10, DriveTravel.brassSnapLength(8, 100, 2));
    }

    @Test void zeroMinimumPreservesPercentageBehaviorWithoutLinkingCap() {
        assertEquals(1.5, DriveTravel.brassSnapLength(1, 150, 0));
    }
}
