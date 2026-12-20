package com.createaerotools.block;

import dev.ryanhcode.sable.api.physics.PhysicsPipelineBody;
import dev.ryanhcode.sable.api.physics.constraint.ConstraintJointAxis;
import dev.ryanhcode.sable.api.physics.constraint.GenericConstraintConfiguration;
import dev.ryanhcode.sable.api.physics.constraint.GenericConstraintHandle;
import dev.ryanhcode.sable.api.physics.object.box.BoxPhysicsObject;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import com.createaerotools.util.WorldSpace;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import java.util.EnumSet;
import net.minecraft.world.phys.AABB;

/** Experimental fixed-size sleeve/rod assembly. Never resizes or teleports a live body. */
final class TelescopicShaft {
    private final SubLevelPhysicsSystem physics;
    private BoxPhysicsObject sleeve;
    private BoxPhysicsObject rod;
    private GenericConstraintHandle endA, endB, slide, filterA, filterB;

    TelescopicShaft(SubLevelPhysicsSystem physics) { this.physics = physics; }
    static double minimum(double rest) { return rest * 0.65D; }
    static double maximum(double rest) { return rest * 1.2D; }

    void create(DrivePortBlockEntity a, DrivePortBlockEntity b, PhysicsPipelineBody ownerA, PhysicsPipelineBody ownerB) {
        var wa = WorldSpace.worldLinkAnchor(a, a.facing());
        var wb = WorldSpace.worldLinkAnchor(b, b.facing());
        double distance = wa.distanceTo(wb);
        double length = minimum(a.restLength());
        if (distance < length || distance > maximum(a.restLength()) || length < 0.3D) {
            throw new IllegalStateException("Physical shaft outside its assembly travel");
        }
        Vector3d axis = new Vector3d(wb.x-wa.x, wb.y-wa.y, wb.z-wa.z).div(distance);
        // Reject obvious static penetration before adding either body. This conservative
        // check may reject close-clearance angled connections, but must not spawn in terrain.
        for (int i=0, count=(int)Math.ceil(distance/0.1D); i<=count; i++) {
            double d=0.25D+(distance-0.5D)*i/Math.max(1,count);
            var point=wa.add(axis.x*d,axis.y*d,axis.z*d);
            if(physics.getLevel().getBlockCollisions(null,new AABB(point,point).inflate(0.12D))
                    .iterator().hasNext()) throw new IllegalStateException("Physical sleeve intersects terrain or structures");
        }
        Quaterniond orientation = new Quaterniond().rotationTo(new Vector3d(1,0,0), axis);
        Vector3d centerA = new Vector3d(axis).mul(length/2).add(wa.x,wa.y,wa.z);
        Vector3d centerB = new Vector3d(axis).mul(-length/2).add(wb.x,wb.y,wb.z);
        sleeve = box(centerA, orientation, length, 0.12D);
        rod = box(centerB, orientation, length, 0.085D);
        var pipeline = physics.getPipeline();
        for (var body : new BoxPhysicsObject[]{sleeve,rod}) {
            var owner=body == sleeve ? ownerA : ownerB;
            var endpoint=body == sleeve ? wa : wb;
            Vector3d angular=owner == null ? new Vector3d() : pipeline.getAngularVelocity(owner,new Vector3d());
            Vector3d velocity = ShaftBodyAccess.pointVelocity(physics,
                    owner, endpoint);
            Vector3d arm=new Vector3d(body == sleeve ? centerA : centerB).sub(endpoint.x,endpoint.y,endpoint.z);
            velocity.add(new Vector3d(angular).cross(arm));
            if (!velocity.isFinite() || !angular.isFinite()) throw new IllegalStateException("Invalid shaft initial velocity");
            pipeline.resetVelocity(body);
            pipeline.addLinearAndAngularVelocity(body, velocity, angular);
        }
        var ball = EnumSet.of(ConstraintJointAxis.LINEAR_X,ConstraintJointAxis.LINEAR_Y,ConstraintJointAxis.LINEAR_Z);
        Quaterniond identity = new Quaterniond();
        Quaterniond frameA = new Quaterniond(WorldSpace.poseOf(a).orientation()).conjugate().mul(orientation);
        Quaterniond frameB = new Quaterniond(WorldSpace.poseOf(b).orientation()).conjugate().mul(orientation);
        endA = pipeline.addConstraint(ownerA,sleeve,new GenericConstraintConfiguration(
                ShaftBodyAccess.anchor(a,ownerA),new Vector3d(-length/2,0,0),frameA,identity,ball));
        endB = pipeline.addConstraint(ownerB,rod,new GenericConstraintConfiguration(
                ShaftBodyAccess.anchor(b,ownerB),new Vector3d(length/2,0,0),frameB,identity,ball));
        slide = pipeline.addConstraint(sleeve,rod,new GenericConstraintConfiguration(new Vector3d(),new Vector3d(),
                identity,identity,EnumSet.of(ConstraintJointAxis.LINEAR_Y,ConstraintJointAxis.LINEAR_Z,
                ConstraintJointAxis.ANGULAR_X,ConstraintJointAxis.ANGULAR_Y,ConstraintJointAxis.ANGULAR_Z)));
        if (endA == null || endB == null || slide == null) throw new IllegalStateException("Physical shaft joint rejected");
        endA.setContactsEnabled(ownerA == null);
        endB.setContactsEnabled(ownerB == null);
        slide.setContactsEnabled(false);
        slide.setLimit(ConstraintJointAxis.LINEAR_X,0,maximum(a.restLength())-length);
        // Cross-owner filtering needs two extra free joints; do not disable terrain contacts.
        if(ownerA != null) filterA = filter(ownerA,rod,ShaftBodyAccess.anchor(a,ownerA));
        if(ownerB != null) filterB = filter(ownerB,sleeve,ShaftBodyAccess.anchor(b,ownerB));
    }

    private GenericConstraintHandle filter(PhysicsPipelineBody owner, BoxPhysicsObject body, Vector3d anchor) {
        var joint = physics.getPipeline().addConstraint(owner,body,new GenericConstraintConfiguration(
                anchor,new Vector3d(),new Quaterniond(),new Quaterniond(),EnumSet.noneOf(ConstraintJointAxis.class)));
        if(joint == null) throw new IllegalStateException("Physical shaft collision filter rejected");
        joint.setContactsEnabled(false);
        return joint;
    }

    private BoxPhysicsObject box(Vector3d center, Quaterniond orientation, double length, double radius) {
        Pose3d pose = new Pose3d();
        pose.position().set(center); pose.orientation().set(orientation);
        var body = new BoxPhysicsObject(pose,new Vector3d(Math.max(0.05D,length/2-0.10D),radius,radius),
                Math.max(1.0D,length));
        physics.addObject(body);
        return body;
    }

    boolean live() {
        return sleeve != null && !sleeve.isRemoved() && rod != null && !rod.isRemoved()
                && endA != null && endA.isValid() && endB != null && endB.isValid()
                && slide != null && slide.isValid();
    }

    void remove() {
        for(var joint:new GenericConstraintHandle[]{filterA,filterB,endA,endB,slide})
            if(joint != null && joint.isValid()) joint.remove();
        filterA=filterB=endA=endB=slide=null;
        if(sleeve != null && !sleeve.isRemoved()) physics.removeObject(sleeve);
        if(rod != null && !rod.isRemoved()) physics.removeObject(rod);
        sleeve=rod=null;
    }
}
