package com.createaerotools.block;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DriveShaftKindTest {
    @Test void fourKindsHaveDistinctControlRolesAndStableNames() {
        assertEquals(5, DriveShaftKind.values().length);
        assertTrue(DriveShaftKind.FIXED.fixedLength());
        assertFalse(DriveShaftKind.FIXED.advanced());
        assertEquals(Double.POSITIVE_INFINITY, DriveShaftKind.FIXED.snapLength(4));
        assertFalse(DriveShaftKind.ANDESITE.advanced());
        assertFalse(DriveShaftKind.ANDESITE.springsToRestLength());
        assertFalse(DriveShaftKind.BRASS.advanced());
        assertTrue(DriveShaftKind.BRASS.springsToRestLength());
        assertTrue(DriveShaftKind.VARIABLE.advanced());
        assertFalse(DriveShaftKind.VARIABLE.redstoneControlled());
        assertTrue(DriveShaftKind.SMART.advanced());
        assertTrue(DriveShaftKind.SMART.redstoneControlled());
        for (DriveShaftKind kind : DriveShaftKind.values()) {
            assertSame(kind, DriveShaftKind.valueOf(kind.name()));
            assertTrue(kind.descriptionKey().startsWith("item.createaerotools."));
        }
    }
}
