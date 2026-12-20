package com.createaerotools.block;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class ShaftSelectionTest {
    @Test void roundTripPreservesUnrelatedItemData() {
        CompoundTag tag = new CompoundTag();
        tag.putString("UserData", "keep");
        UUID id = UUID.randomUUID();
        assertNull(ShaftSelection.get(tag));
        ShaftSelection.store(tag, id);
        assertEquals(id, ShaftSelection.get(tag));
        ShaftSelection.clear(tag);
        assertNull(ShaftSelection.get(tag));
        assertEquals("keep", tag.getString("UserData"));
    }
}
