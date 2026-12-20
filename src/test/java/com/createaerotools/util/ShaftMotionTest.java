package com.createaerotools.util;

import org.joml.Vector3d;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ShaftMotionTest {
    private static void vector(Vector3d expected, Vector3d actual) {
        assertTrue(expected.distance(actual) < 1.0E-9D, () -> expected + " != " + actual);
    }

    @Test
    void translatingEndpointsGiveRodTheSameVelocity() {
        Vector3d velocity = new Vector3d(12, -3, 7);
        Vector3d angular = ShaftMotion.angular(new Vector3d(1, 0, 0), velocity, velocity, 4);
        vector(new Vector3d(), angular);
        vector(velocity, ShaftMotion.linear(velocity, angular, new Vector3d(2, 0, 0)));
    }

    @Test
    void worldPivotAndMovingEndMatchBothTransverseVelocities() {
        Vector3d a = new Vector3d();
        Vector3d b = new Vector3d(0, 8, 0);
        Vector3d angular = ShaftMotion.angular(new Vector3d(1, 0, 0), a, b, 4);
        Vector3d linear = ShaftMotion.linear(a, angular, new Vector3d(2, 0, 0));
        vector(a, ShaftMotion.pointVelocity(linear, angular, new Vector3d(-2, 0, 0)));
        vector(b, ShaftMotion.pointVelocity(linear, angular, new Vector3d(2, 0, 0)));
    }

    @Test
    void axialExtensionDoesNotInventAngularVelocityOrPullTheBallEnd() {
        Vector3d a = new Vector3d(2, 3, 4);
        Vector3d b = new Vector3d(7, 3, 4);
        Vector3d angular = ShaftMotion.angular(new Vector3d(1, 0, 0), a, b, 6);
        vector(new Vector3d(), angular);
        vector(a, ShaftMotion.linear(a, angular, new Vector3d(3, 0, 0)));
    }
}
