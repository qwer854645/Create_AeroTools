package com.createaerotools.item;

import com.createaerotools.CreateAeroTools;
import com.createaerotools.block.DriveLinkTracker;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.Collection;

/** 先持久化快照和待移除清单；确认原结构移除后，快照才允许释放。 */
public final class CapsuleStorage {
    private static final String PENDING = "PendingCapsuleRemoval";
    private static final String ROLLBACK = "PendingCapsuleRollback";

    private CapsuleStorage() {
    }

    public static void prepare(CompoundTag itemTag, ServerLevel level, List<ServerSubLevel> group) {
        CompoundTag pending = new CompoundTag();
        ListTag remaining = new ListTag();
        for (ServerSubLevel sub : group) {
            remaining.add(NbtUtils.createUUID(sub.getUniqueId()));
        }
        ListTag ports = new ListTag();
        for (UUID id : DriveLinkTracker.capsuleLinkIds(group)) {
            ports.add(NbtUtils.createUUID(id));
        }
        pending.put("Remaining", remaining);
        pending.put("Ports", ports);
        pending.putString("Dimension", level.dimension().location().toString());
        itemTag.put(PENDING, pending);
    }

    public static boolean isPending(ItemStack stack) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return tag.contains(PENDING) || tag.contains(ROLLBACK);
    }

    public static void prepareRollback(ItemStack stack, ServerLevel level, Collection<UUID> ids, Collection<UUID> ports) {
        CompoundTag itemTag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (ids.isEmpty()) {
            itemTag.remove(ROLLBACK);
        } else {
            CompoundTag pending = new CompoundTag();
            ListTag remaining = new ListTag();
            for (UUID id : ids) remaining.add(NbtUtils.createUUID(id));
            ListTag portTags = new ListTag();
            for (UUID id : ports) portTags.add(NbtUtils.createUUID(id));
            pending.put("Remaining", remaining);
            pending.put("Ports", portTags);
            pending.putString("Dimension", level.dimension().location().toString());
            itemTag.put(ROLLBACK, pending);
        }
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(itemTag));
    }

    public static void clearRollback(ItemStack stack) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        tag.remove(ROLLBACK);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    public static boolean complete(ServerLevel level, Player player, ItemStack stack) {
        CompoundTag itemTag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        String pendingKey = itemTag.contains(ROLLBACK) ? ROLLBACK : PENDING;
        if (!itemTag.contains(pendingKey)) {
            return true;
        }
        CompoundTag pending = itemTag.getCompound(pendingKey);
        if (!level.dimension().location().toString().equals(pending.getString("Dimension"))) {
            failed(player);
            return false;
        }
        ListTag remaining = pending.getList("Remaining", Tag.TAG_INT_ARRAY);
        List<UUID> ports = new ArrayList<>();
        for (Tag entry : pending.getList("Ports", Tag.TAG_INT_ARRAY)) {
            ports.add(NbtUtils.loadUUID(entry));
        }
        DriveLinkTracker.beginCapsuleRemovalIds(ports);
        try {
            while (!remaining.isEmpty()) {
                UUID id = NbtUtils.loadUUID(remaining.getFirst());
                var original = SubLevelContainer.getContainer(level).getSubLevel(id);
                // 查不到不等于已删除，也可能只是未加载。保留清单并拒绝释放副本。
                if (!(original instanceof ServerSubLevel sub)) {
                    failed(player);
                    return false;
                }
                try {
                    StructureGroups.removeAll(level, List.of(sub));
                } finally {
                    if (sub.isRemoved() && SubLevelContainer.getContainer(level).getSubLevel(id) == null) {
                        remaining.remove(0);
                        pending.put("Remaining", remaining);
                        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(itemTag));
                    }
                }
                if (!sub.isRemoved() || SubLevelContainer.getContainer(level).getSubLevel(id) != null) {
                    throw new IllegalStateException("Structure removal did not complete: " + id);
                }
            }
        } catch (RuntimeException exception) {
            CreateAeroTools.LOGGER.warn("Capsule storage interrupted; snapshot and remaining removals retained", exception);
            failed(player);
            return false;
        } finally {
            DriveLinkTracker.endCapsuleRemoval();
        }
        itemTag.remove(pendingKey);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(itemTag));
        return true;
    }

    /** 重试只完成收纳，不在同一次点击中立即释放。 */
    public static void retry(ServerLevel level, Player player, ItemStack stack) {
        if (complete(level, player, stack)) {
            player.displayClientMessage(Component.translatable("createaerotools.message.capsule_storage_resumed"), true);
        }
    }

    private static void failed(Player player) {
        player.displayClientMessage(Component.translatable("createaerotools.message.capsule_storage_pending")
                .withStyle(ChatFormatting.RED), true);
    }
}
