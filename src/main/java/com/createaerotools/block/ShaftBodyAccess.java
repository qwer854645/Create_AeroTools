package com.createaerotools.block;

import com.createaerotools.util.ShaftMotion;
import com.createaerotools.util.WorldSpace;
import dev.ryanhcode.sable.api.physics.PhysicsPipelineBody;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** Coordinate/units boundary between block links and the Sable physics pipeline. */
final class ShaftBodyAccess {
    private ShaftBodyAccess() {}

    static PhysicsPipelineBody owner(DrivePortBlockEntity port) {
        var containing = SableCompanion.INSTANCE.getContaining(port);
        if (containing == null) return null;
        if (containing instanceof ServerSubLevel sub && !sub.isRemoved()) return sub;
        throw new IllegalStateException("Shaft owner is not ready");
    }

    static boolean ownerReady(DrivePortBlockEntity port) {
        var containing = SableCompanion.INSTANCE.getContaining(port);
        return containing == null || containing instanceof ServerSubLevel sub && !sub.isRemoved();
    }

    static Vector3d anchor(DrivePortBlockEntity port, PhysicsPipelineBody owner) {
        Vec3 point = owner == null ? WorldSpace.worldLinkAnchor(port, port.facing())
                : WorldSpace.localLinkAnchor(port.getBlockPos(), port.facing());
        return new Vector3d(point.x, point.y, point.z);
    }

    static double mass(PhysicsPipelineBody body) {
        if (body == null) return Double.POSITIVE_INFINITY;
        var data = body.getMassTracker();
        if (data == null || data.isInvalid() || !Double.isFinite(data.getMass()) || data.getMass() <= 0) return Double.NaN;
        return Math.max(1.0D, data.getMass());
    }

    static Vector3d pointVelocity(SubLevelPhysicsSystem physics, PhysicsPipelineBody body, Vec3 anchor) {
        if (!(body instanceof ServerSubLevel sub)) return new Vector3d();
        Vector3d center = sub.logicalPose().transformPosition(new Vector3d(body.getMassTracker().getCenterOfMass()));
        return ShaftMotion.pointVelocity(physics.getPipeline().getLinearVelocity(body, new Vector3d()),
                physics.getPipeline().getAngularVelocity(body, new Vector3d()),
                new Vector3d(anchor.x, anchor.y, anchor.z).sub(center));
    }

    static void applyAtAnchor(SubLevelPhysicsSystem physics, PhysicsPipelineBody body,
                              DrivePortBlockEntity port, Vector3d worldImpulse) {
        if (body == null) return;
        Vector3d localImpulse = new Quaterniond(WorldSpace.poseOf(port).orientation()).conjugate()
                .transform(worldImpulse, new Vector3d());
        physics.getPipeline().applyImpulse(body, anchor(port, body), localImpulse);
    }

    static void applyPair(SubLevelPhysicsSystem physics, PhysicsPipelineBody bodyA, DrivePortBlockEntity a,
                          PhysicsPipelineBody bodyB, DrivePortBlockEntity b, Vector3d worldImpulse) {
        Vector3d anchorA = anchor(a, bodyA);
        Vector3d anchorB = anchor(b, bodyB);
        Vector3d localA = new Quaterniond(WorldSpace.poseOf(a).orientation()).conjugate()
                .transform(worldImpulse, new Vector3d());
        Vector3d localB = new Quaterniond(WorldSpace.poseOf(b).orientation()).conjugate()
                .transform(worldImpulse, new Vector3d()).negate();
        if (bodyA == bodyB || !ownerReady(a) || !ownerReady(b)
                || owner(a) != bodyA || owner(b) != bodyB
                || !worldImpulse.isFinite() || !anchorA.isFinite() || !anchorB.isFinite()
                || !localA.isFinite() || !localB.isFinite()
                || bodyA instanceof ServerSubLevel subA && subA.isRemoved()
                || bodyB instanceof ServerSubLevel subB && subB.isRemoved()) {
            throw new IllegalStateException("Invalid paired shaft impulse");
        }
        if (bodyA != null) physics.getPipeline().applyImpulse(bodyA, anchorA, localA);
        if (bodyB != null) physics.getPipeline().applyImpulse(bodyB, anchorB, localB);
    }

    static double inverseAnchorMass(PhysicsPipelineBody body, DrivePortBlockEntity port, Vector3d worldDirection) {
        if (body == null) return 0;
        var mass = body.getMassTracker();
        Vector3d localDirection = new Quaterniond(WorldSpace.poseOf(port).orientation()).conjugate()
                .transform(worldDirection, new Vector3d());
        Vector3d arm = anchor(port, body).sub(mass.getCenterOfMass());
        Vector3d torque = arm.cross(localDirection, new Vector3d());
        double result = mass.getInverseMass()
                + torque.dot(mass.getInverseInertiaTensor().transform(new Vector3d(torque)));
        if (!Double.isFinite(result) || result < 0) throw new IllegalStateException("Invalid anchor inverse mass");
        return result;
    }

    static double angularSpeed(SubLevelPhysicsSystem physics, PhysicsPipelineBody body) {
        return body == null ? 0 : physics.getPipeline().getAngularVelocity(body, new Vector3d()).length();
    }

    static double kineticEnergy(SubLevelPhysicsSystem physics, PhysicsPipelineBody body) {
        if (!(body instanceof ServerSubLevel sub)) return 0;
        var mass = body.getMassTracker();
        Vector3d velocity = physics.getPipeline().getLinearVelocity(body, new Vector3d());
        Vector3d omega = physics.getPipeline().getAngularVelocity(body, new Vector3d());
        new Quaterniond(sub.logicalPose().orientation()).conjugate().transform(omega);
        return 0.5D * mass.getMass() * velocity.lengthSquared()
                + 0.5D * omega.dot(mass.getInertiaTensor().transform(new Vector3d(omega)));
    }
}
