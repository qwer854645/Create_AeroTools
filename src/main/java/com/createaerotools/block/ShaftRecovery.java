package com.createaerotools.block;

import com.createaerotools.util.WorldSpace;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Item refund and world placement only; does not mutate link state. */
final class ShaftRecovery {
    private ShaftRecovery() {}

    static void refund(DrivePortBlockEntity a, @Nullable DrivePortBlockEntity b,
                       @Nullable Player player, boolean giveToPlayer) {
        ItemStack shaft = a.shaftKind().asStack();
        if (giveToPlayer && player != null) {
            player.addItem(shaft);
            if (shaft.isEmpty()) return;
            if (player.level() instanceof ServerLevel level) {
                spawn(level, player.position().add(0, 0.1D, 0), shaft);
                return;
            }
        }
        Level level = WorldSpace.parentLevel(a);
        if (!(level instanceof ServerLevel)) level = b == null ? null : WorldSpace.parentLevel(b);
        if (level instanceof ServerLevel server) spawn(server, breakPoint(a, b), shaft);
    }

    static Vec3 breakPoint(DrivePortBlockEntity a, @Nullable DrivePortBlockEntity b) {
        Vec3 at = WorldSpace.worldLinkAnchor(a, a.facing());
        if (b != null && WorldSpace.parentLevel(b) == WorldSpace.parentLevel(a)) {
            at = at.add(WorldSpace.worldLinkAnchor(b, b.facing())).scale(0.5D);
        }
        return at;
    }

    private static void spawn(ServerLevel level, Vec3 at, ItemStack stack) {
        ItemEntity entity = new ItemEntity(level, at.x, at.y, at.z, stack);
        entity.setDeltaMovement(0, 0.15D, 0);
        entity.setPickUpDelay(10);
        level.addFreshEntity(entity);
    }
}
