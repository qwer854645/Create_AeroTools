package com.createaerotools.block;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Unloaded endpoints must learn that their shaft has already been refunded. */
public final class BrokenDriveLinks extends SavedData {
    private record Link(UUID port, UUID partner) {}
    private final Set<Link> links = new HashSet<>();

    public static BrokenDriveLinks get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(BrokenDriveLinks::new,
                BrokenDriveLinks::load, null), "createaerotools_broken_links");
    }

    static BrokenDriveLinks load(CompoundTag tag, HolderLookup.Provider registries) {
        BrokenDriveLinks data = new BrokenDriveLinks();
        for (Tag entry : tag.getList("Links", Tag.TAG_COMPOUND)) {
            CompoundTag link = (CompoundTag) entry;
            data.links.add(new Link(link.getUUID("Port"), link.getUUID("Partner")));
        }
        return data;
    }

    public void record(UUID port, UUID partner) {
        if (links.add(new Link(port, partner))) setDirty();
    }

    public boolean contains(UUID port, UUID partner) {
        return links.contains(new Link(port, partner));
    }

    /** Called after a loaded endpoint has been cleared; retain only unacknowledged endpoints. */
    public void acknowledge(UUID port) {
        if (links.removeIf(link -> link.port.equals(port))) setDirty();
    }

    public void reconnect(UUID a, UUID b) {
        boolean changed = links.remove(new Link(a, b));
        changed |= links.remove(new Link(b, a));
        if (changed) setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Link link : links) {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Port", link.port);
            entry.putUUID("Partner", link.partner);
            list.add(entry);
        }
        tag.put("Links", list);
        return tag;
    }
}
