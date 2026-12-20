package com.createaerotools.block;

import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import net.minecraft.world.level.Level;

import java.util.UUID;

/** Stable physics entry point. Link bookkeeping never needs to know backend ownership. */
public final class DriveShaftPhysics {
    private DriveShaftPhysics() {}

    public static void sync(DrivePortBlockEntity master, DrivePortBlockEntity partner) {
        if (ArticulatedShaftPhysics.supports(master)) ArticulatedShaftPhysics.sync(master);
        else LegacyShaftPhysics.sync(master, partner);
    }

    public static void destroy(UUID masterId) {
        ArticulatedShaftPhysics.destroy(masterId);
        LegacyShaftPhysics.destroy(masterId);
    }

    public static void clearLevel(Level level) {
        ArticulatedShaftPhysics.clearLevel(level);
        LegacyShaftPhysics.clearLevel(level);
    }

    public static void physicsTick(SubLevelPhysicsSystem physics, double dt) {
        if (!Double.isFinite(dt) || dt <= 0) return;
        ArticulatedShaftPhysics.cleanup(physics);
        LegacyShaftPhysics.physicsTick(physics, dt);
    }

    static void actorTick(DrivePortBlockEntity endpoint, ServerSubLevel actor, double dt) {
        ArticulatedShaftPhysics.actorTick(endpoint, actor, dt);
    }

    static String status(PneumaticPortBlockEntity endpoint) {
        return ArticulatedShaftPhysics.status(endpoint);
    }
}
