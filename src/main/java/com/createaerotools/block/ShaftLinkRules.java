package com.createaerotools.block;

import com.createaerotools.config.CATConfig;
import com.createaerotools.util.WorldSpace;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import java.util.UUID;

/** Side-effect-free link validation shared by server interactions and client previews. */
final class ShaftLinkRules {
    private ShaftLinkRules() {}

    @Nullable
    static String validate(DrivePortBlockEntity a, DrivePortBlockEntity b, double length, DriveShaftKind kind) {
        boolean pneumaticA = kind.advanced();
        if (pneumaticA) {
            UUID structureA = WorldSpace.structureId(a);
            UUID structureB = WorldSpace.structureId(b);
            if (structureA != null && structureA.equals(structureB)) return "createaerotools.message.drive_same";
        }
        if (a.isLinked() || b.isLinked()) return "createaerotools.message.drive_already_linked";
        double max = kind.maxLinkLengthFor(a);
        if (max > 0 && Double.isFinite(max) && length > max) return "createaerotools.message.drive_too_far";
        if (length < (pneumaticA ? 0.5D : 0.35D)) return "createaerotools.message.drive_too_close";
        if (!Double.isFinite(length)) return "createaerotools.message.drive_too_far";
        return facingAllowsLink(a, b) ? null : "createaerotools.message.drive_bad_angle";
    }

    private static boolean facingAllowsLink(DrivePortBlockEntity a, DrivePortBlockEntity b) {
        Vec3 from = WorldSpace.worldLinkAnchor(a, a.facing());
        Vec3 to = WorldSpace.worldLinkAnchor(b, b.facing());
        Vec3 delta = to.subtract(from);
        double len = delta.length();
        if (len < 1.0E-6D) return false;
        Vec3 dir = delta.scale(1.0D / len);
        Vec3 normalA = WorldSpace.worldNormal(a, a.facing());
        Vec3 normalB = WorldSpace.worldNormal(b, b.facing());
        double maxOff = Math.toRadians(90.0D + CATConfig.SERVER.driveMaxAngle.get());
        double offA = Math.acos(Mth.clamp(normalA.dot(dir), -1.0D, 1.0D));
        double offB = Math.acos(Mth.clamp(normalB.dot(new Vec3(-dir.x, -dir.y, -dir.z)), -1.0D, 1.0D));
        return offA <= maxOff && offB <= maxOff;
    }
}
