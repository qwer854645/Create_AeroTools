package com.createaerotools.util;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StabilizerLeaseTest {
    @Test void releasesAfterFortyUnpoweredTicks() {
        var lease = new StabilizerLease(40);
        for (int i = 0; i < 39; i++) assertTrue(lease.tick(false));
        assertFalse(lease.tick(false));
        assertFalse(lease.tick(true));
    }
    @Test void powerPulsesCannotRenewGrace() {
        var lease = new StabilizerLease(40);
        for (int i = 0; i < 39; i++) {
            assertTrue(lease.tick(false));
            assertTrue(lease.tick(true));
        }
        assertFalse(lease.tick(false));
    }
    @Test void sustainedRecoveryRenewsGraceAndReloadPreservesRemainingTime() {
        var lease = new StabilizerLease(12);
        for (int i = 0; i < 39; i++) assertTrue(lease.tick(true));
        assertEquals(12, lease.remaining());
        assertTrue(lease.tick(true));
        assertEquals(40, lease.remaining());
        lease.tick(false);
        assertEquals(39, new StabilizerLease(lease.remaining()).remaining());
    }
}
