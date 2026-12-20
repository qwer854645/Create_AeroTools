package com.createaerotools.util;

import org.joml.Vector3d;
import org.joml.Vector3dc;

/** Rigid rod motion compatible with a ball end and an axial sliding end. */
public final class ShaftMotion {
    private ShaftMotion() {}

    public static Vector3d angular(Vector3dc axis, Vector3dc velocityA, Vector3dc velocityB, double length) {
        return new Vector3d(axis).cross(new Vector3d(velocityB).sub(velocityA)).div(length);
    }

    public static Vector3d linear(Vector3dc velocityA, Vector3dc angular, Vector3dc centerFromA) {
        return new Vector3d(angular).cross(centerFromA).add(velocityA);
    }

    public static Vector3d pointVelocity(Vector3dc linear, Vector3dc angular, Vector3dc fromCenter) {
        return new Vector3d(angular).cross(fromCenter).add(linear);
    }
}
