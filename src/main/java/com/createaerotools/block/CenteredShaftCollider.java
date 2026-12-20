package com.createaerotools.block;

import com.createaerotools.util.WorldSpace;
import dev.ryanhcode.sable.api.physics.PhysicsPipelineBody;
import dev.ryanhcode.sable.api.physics.constraint.ConstraintJointAxis;
import dev.ryanhcode.sable.api.physics.constraint.GenericConstraintConfiguration;
import dev.ryanhcode.sable.api.physics.constraint.GenericConstraintHandle;
import dev.ryanhcode.sable.api.physics.object.box.BoxPhysicsObject;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import java.util.EnumSet;

/** Fixed geometry, transverse endpoint guides and soft axial centering; no endpoint angular locks. */
final class CenteredShaftCollider {
    private final SubLevelPhysicsSystem physics;
    private BoxPhysicsObject body;
    private GenericConstraintHandle guideA, guideB;

    CenteredShaftCollider(SubLevelPhysicsSystem physics) { this.physics = physics; }

    void update(DrivePortBlockEntity a, DrivePortBlockEntity b, PhysicsPipelineBody ownerA,
                PhysicsPipelineBody ownerB) {
        var wa = WorldSpace.worldLinkAnchor(a, a.facing());
        var wb = WorldSpace.worldLinkAnchor(b, b.facing());
        double distance = wa.distanceTo(wb);
        Quaterniond orientation = new Quaterniond().rotationTo(new Vector3d(1, 0, 0),
                new Vector3d(wb.x - wa.x, wb.y - wa.y, wb.z - wa.z).div(distance));
        if (body == null) {
            Pose3d pose = new Pose3d();
            pose.position().set((wa.x + wb.x) / 2, (wa.y + wb.y) / 2, (wa.z + wb.z) / 2);
            pose.orientation().set(orientation);
            body = new BoxPhysicsObject(pose, new Vector3d(a.restLength() / 2, 0.09, 0.09),
                    Math.max(1, a.restLength()));
            physics.addObject(body);
            var velocity = ShaftBodyAccess.pointVelocity(physics, ownerA, wa)
                    .add(ShaftBodyAccess.pointVelocity(physics, ownerB, wb)).mul(0.5);
            physics.getPipeline().resetVelocity(body);
            physics.getPipeline().addLinearAndAngularVelocity(body, velocity, new Vector3d());
            guideA = guide(a, ownerA, orientation, -distance / 2);
            guideB = guide(b, ownerB, orientation, distance / 2);
        }
        if (body.isRemoved() || !guideA.isValid() || !guideB.isValid())
            throw new IllegalStateException("Centered shaft collider lost its guide");
        updateGuide(guideA, a, ownerA, orientation, -distance / 2);
        updateGuide(guideB, b, ownerB, orientation, distance / 2);
    }

    private GenericConstraintHandle guide(DrivePortBlockEntity port, PhysicsPipelineBody owner,
                                          Quaterniond orientation, double offset) {
        Quaterniond frame = new Quaterniond(WorldSpace.poseOf(port).orientation()).conjugate().mul(orientation);
        var joint = physics.getPipeline().addConstraint(owner, body, new GenericConstraintConfiguration(
                ShaftBodyAccess.anchor(port, owner), new Vector3d(offset, 0, 0), frame, new Quaterniond(),
                EnumSet.of(ConstraintJointAxis.LINEAR_Y, ConstraintJointAxis.LINEAR_Z)));
        if (joint == null) throw new IllegalStateException("Centered shaft guide rejected");
        // Null is the world: never disable all terrain contacts for a world endpoint.
        joint.setContactsEnabled(owner == null);
        return joint;
    }

    private void updateGuide(GenericConstraintHandle joint, DrivePortBlockEntity port, PhysicsPipelineBody owner,
                             Quaterniond orientation, double offset) {
        Quaterniond frame = new Quaterniond(WorldSpace.poseOf(port).orientation()).conjugate().mul(orientation);
        joint.setFrame1(ShaftBodyAccess.anchor(port, owner), frame);
        // Virtual attachment points follow endpoint separation, not collision geometry.
        // X remains soft, so this body does not turn the brass spring into a fixed-length rod.
        joint.setFrame2(new Vector3d(offset, 0, 0), new Quaterniond());
        joint.setMotor(ConstraintJointAxis.LINEAR_X, 0, 30, 8, true, 100);
    }

    void remove() {
        if (guideA != null && guideA.isValid()) guideA.remove();
        if (guideB != null && guideB.isValid()) guideB.remove();
        guideA = guideB = null;
        if (body != null && !body.isRemoved()) physics.removeObject(body);
        body = null;
    }
}
