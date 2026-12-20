package com.createaerotools.block;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import java.util.UUID;

/** Item-owned first click, preserving the public FirstPort NBT contract. */
final class ShaftSelection {
    private static final String KEY = "FirstPort";
    private ShaftSelection() {}

    static UUID get(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;
        return get(data.copyTag());
    }

    static UUID get(CompoundTag tag) {
        return tag.hasUUID(KEY) ? tag.getUUID(KEY) : null;
    }

    static void store(ItemStack stack, UUID id) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        store(tag, id);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    static void clear(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return;
        CompoundTag tag = data.copyTag();
        if (!tag.hasUUID(KEY)) return;
        clear(tag);
        if (tag.isEmpty()) stack.remove(DataComponents.CUSTOM_DATA);
        else stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    static void store(CompoundTag tag, UUID id) { tag.putUUID(KEY, id); }
    static void clear(CompoundTag tag) { tag.remove(KEY); }
}
