package com.createaerotools.item;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;

/** Rewrite only UUID values present in the explicit restore mapping. */
public final class CapsuleReferences {
    private CapsuleReferences() {}

    public static void collectPortIds(Tag tag, Map<UUID, UUID> mapping) {
        if (tag instanceof CompoundTag compound) {
            if (compound.hasUUID("PortId")) {
                mapping.computeIfAbsent(compound.getUUID("PortId"), id -> UUID.randomUUID());
            }
            for (String key : compound.getAllKeys()) collectPortIds(compound.get(key), mapping);
        } else if (tag instanceof ListTag list) {
            for (Tag child : list) collectPortIds(child, mapping);
        }
    }

    public static void remap(Tag tag, Map<UUID, UUID> mapping) {
        if (tag instanceof CompoundTag compound) {
            for (String key : new ArrayList<>(compound.getAllKeys())) {
                Tag child = compound.get(key);
                if (compound.hasUUID(key)) {
                    UUID replacement = mapping.get(compound.getUUID(key));
                    if (replacement != null) compound.putUUID(key, replacement);
                } else {
                    remap(child, mapping);
                }
            }
        } else if (tag instanceof ListTag list) {
            for (int i = 0; i < list.size(); i++) {
                Tag child = list.get(i);
                if (child.getId() == Tag.TAG_INT_ARRAY && ((net.minecraft.nbt.IntArrayTag) child).getAsIntArray().length == 4) {
                    UUID replacement = mapping.get(NbtUtils.loadUUID(child));
                    if (replacement != null) list.set(i, NbtUtils.createUUID(replacement));
                } else {
                    remap(child, mapping);
                }
            }
        }
    }
}
