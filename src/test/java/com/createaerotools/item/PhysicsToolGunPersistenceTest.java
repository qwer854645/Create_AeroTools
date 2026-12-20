package com.createaerotools.item;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class PhysicsToolGunPersistenceTest {
    @Test void poweredRecordsRemainSeparateFromLegacyLocksAndKeepTheirGrace() {
        UUID legacyId = UUID.randomUUID();
        UUID poweredId = UUID.randomUUID();
        CompoundTag input = new CompoundTag();
        ListTag legacy = new ListTag();
        legacy.add(NbtUtils.createUUID(legacyId));
        input.put("Locks", legacy);
        ListTag powered = new ListTag();
        CompoundTag record = new CompoundTag();
        record.putUUID("Structure", poweredId);
        record.putLong("Station", new BlockPos(10, 64, -8).asLong());
        record.putLong("Blocks", 123);
        record.putInt("GraceTicks", 7);
        powered.add(record);
        input.put("PoweredLocks", powered);
        input.putString("CreativeGunData", "not ours");
        CompoundTag output = PhysicsToolGun.load(input, null).save(new CompoundTag(), null);
        assertEquals(legacyId, NbtUtils.loadUUID(output.getList("Locks", Tag.TAG_INT_ARRAY).get(0)));
        CompoundTag restored = output.getList("PoweredLocks", Tag.TAG_COMPOUND).getCompound(0);
        assertEquals(poweredId, restored.getUUID("Structure"));
        assertEquals(record.getLong("Station"), restored.getLong("Station"));
        assertFalse(restored.contains("Blocks")); // Obsolete load metadata is discarded.
        assertEquals(7, restored.getInt("GraceTicks"));
        assertEquals("not ours", input.getString("CreativeGunData"));
        assertFalse(output.contains("CreativeGunData"));
    }

    @Test void expiredLeaseDoesNotRefillOnReloadAndMalformedRecordIsSkipped() {
        CompoundTag input = new CompoundTag();
        ListTag records = new ListTag();
        records.add(new CompoundTag());
        CompoundTag record = new CompoundTag();
        record.putUUID("Structure", UUID.randomUUID());
        record.putInt("GraceTicks", 0);
        records.add(record);
        input.put("PoweredLocks", records);
        CompoundTag output = PhysicsToolGun.load(input, null).save(new CompoundTag(), null);
        ListTag restored = output.getList("PoweredLocks", Tag.TAG_COMPOUND);
        assertEquals(1, restored.size());
        assertEquals(0, restored.getCompound(0).getInt("GraceTicks"));
    }
}
