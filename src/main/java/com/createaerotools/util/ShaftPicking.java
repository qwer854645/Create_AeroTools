package com.createaerotools.util;

import net.minecraft.world.phys.Vec3;

/** Existing ray/segment picking rule, independent of players and link registries. */
public final class ShaftPicking {
    private ShaftPicking() {}

    public static double rayHitsSegment(Vec3 origin, Vec3 look, double reach, Vec3 a, Vec3 b, double radiusSq) {
        Vec3 ab = b.subtract(a);
        double bb = ab.lengthSqr();
        if (bb < 1.0E-6D) return -1;
        double aa = look.dot(look);
        double abDot = look.dot(ab);
        Vec3 w0 = origin.subtract(a);
        double aw = look.dot(w0);
        double bw = ab.dot(w0);
        double denom = aa * bb - abDot * abDot;
        double t;
        double s;
        if (denom < 1.0E-8D) {
            t = Math.clamp(-aw / Math.max(aa, 1.0E-8D), 0, reach);
            s = Math.clamp(ab.dot(origin.add(look.scale(t)).subtract(a)) / bb, 0, 1);
        } else {
            t = Math.clamp((abDot * bw - bb * aw) / denom, 0, reach);
            s = Math.clamp((aa * bw - abDot * aw) / denom, 0, 1);
        }
        return origin.add(look.scale(t)).distanceToSqr(a.add(ab.scale(s))) > radiusSq ? -1 : t;
    }
}
