package com.createaerotools.item;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CapsuleReferencesTest {
    @Test
    void remapsEmbeddedJointReferencesAndDependenciesWithoutChangingUnrelatedIds() {
        UUID old = UUID.randomUUID();
        UUID replacement = UUID.randomUUID();
        UUID owner = UUID.randomUUID();
        CompoundTag payload = new CompoundTag();
        payload.putUUID("uuid", old);
        CompoundTag bearing = new CompoundTag();
        bearing.putUUID("SubLevelID", old);
        bearing.putUUID("Owner", owner);
        payload.put("plot", bearing);
        ListTag deps = new ListTag();
        deps.add(NbtUtils.createUUID(old));
        payload.put("loading_dependencies", deps);

        CapsuleReferences.remap(payload, Map.of(old, replacement));

        assertEquals(replacement, payload.getUUID("uuid"));
        assertEquals(replacement, bearing.getUUID("SubLevelID"));
        assertEquals(owner, bearing.getUUID("Owner"));
        assertEquals(replacement, NbtUtils.loadUUID(deps.getFirst()));
    }

    @Test
    void restoredPortsGetFreshIdsAndKeepTheirInternalPartnerLinks() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        CompoundTag first = new CompoundTag();
        first.putUUID("PortId", a);
        first.putUUID("PartnerId", b);
        CompoundTag second = new CompoundTag();
        second.putUUID("PortId", b);
        second.putUUID("PartnerId", a);
        ListTag ports = new ListTag();
        ports.add(first);
        ports.add(second);
        Map<UUID, UUID> mapping = new HashMap<>();
        CapsuleReferences.collectPortIds(ports, mapping);
        CapsuleReferences.remap(ports, mapping);

        assertNotEquals(a, first.getUUID("PortId"));
        assertNotEquals(b, second.getUUID("PortId"));
        assertEquals(first.getUUID("PortId"), second.getUUID("PartnerId"));
        assertEquals(second.getUUID("PortId"), first.getUUID("PartnerId"));
    }
}
