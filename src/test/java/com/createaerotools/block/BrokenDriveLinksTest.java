package com.createaerotools.block;

import org.junit.jupiter.api.Test;
import net.minecraft.nbt.CompoundTag;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class BrokenDriveLinksTest {
    @Test
    void acknowledgementKeepsOnlyTheMissingEndpointNotification() {
        BrokenDriveLinks links = new BrokenDriveLinks();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        links.record(a, b);
        links.record(b, a);
        links.acknowledge(a);
        assertFalse(links.contains(a, b));
        assertTrue(links.contains(b, a));
        links.acknowledge(b);
        assertFalse(links.contains(b, a));
    }
    @Test
    void brokenEndpointsSurviveSavingAndLoading() {
        BrokenDriveLinks links = new BrokenDriveLinks();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        links.record(a, b);
        links.record(b, a);
        BrokenDriveLinks restored = BrokenDriveLinks.load(links.save(new CompoundTag(), null), null);
        assertTrue(restored.contains(a, b));
        assertTrue(restored.contains(b, a));
        restored.reconnect(a, b);
        assertFalse(restored.contains(a, b));
        assertFalse(restored.contains(b, a));
    }

    @Test
    void reconnectClearsBothDirectionsWithoutClearingOtherBrokenLinks() {
        BrokenDriveLinks links = new BrokenDriveLinks();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID c = UUID.randomUUID();
        links.record(a, b);
        links.record(b, a);
        links.record(c, a);
        links.reconnect(a, b);
        assertFalse(links.contains(a, b));
        assertFalse(links.contains(b, a));
        assertTrue(links.contains(c, a));
    }
}
