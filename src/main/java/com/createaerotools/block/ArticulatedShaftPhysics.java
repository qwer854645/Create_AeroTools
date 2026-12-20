package com.createaerotools.block;

import com.createaerotools.CreateAeroTools;
import com.createaerotools.config.CATConfig;
import com.createaerotools.util.WorldSpace;
import com.createaerotools.util.ControlInput;
import com.createaerotools.util.PneumaticControl;
import com.createaerotools.util.PneumaticMotor;
import com.createaerotools.util.PneumaticEndStop;
import com.createaerotools.util.PneumaticSpring;
import com.createaerotools.util.PhysicsStepGate;
import dev.ryanhcode.sable.api.physics.PhysicsPipelineBody;
import dev.ryanhcode.sable.api.physics.constraint.ConstraintJointAxis;
import dev.ryanhcode.sable.api.physics.constraint.GenericConstraintConfiguration;
import dev.ryanhcode.sable.api.physics.constraint.GenericConstraintHandle;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import java.util.EnumSet;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import static com.createaerotools.block.ShaftBodyAccess.*;

/** Shared central spring/damper for ordinary shafts and new pneumatic links. No rod body. */
final class ArticulatedShaftPhysics {
    private static final Map<UUID, Guide> GUIDES = new ConcurrentHashMap<>();
    private static final EnumSet<ConstraintJointAxis> LOCKED = EnumSet.noneOf(ConstraintJointAxis.class);

    static String status(PneumaticPortBlockEntity port) {
        UUID id = port.isMaster() ? port.portId() : port.partnerId();
        Guide guide = id == null ? null : GUIDES.get(id);
        if (guide == null || guide.joint == null) return "waiting";
        return guide.blocked ? "limited" : "ready";
    }

    static boolean supports(DrivePortBlockEntity port) {
        return !port.controlsLength() || port instanceof PneumaticPortBlockEntity pneumatic && pneumatic.usesDirectGuide();
    }

    static void sync(DrivePortBlockEntity port) {
        if (WorldSpace.parentLevel(port) instanceof ServerLevel level) {
            GUIDES.computeIfAbsent(port.portId(), id -> new Guide(level));
        }
    }

    static void destroy(UUID id) {
        Guide guide = GUIDES.remove(id);
        if (guide != null) guide.remove();
    }

    static void clearLevel(Level level) {
        GUIDES.entrySet().removeIf(entry -> {
            if (entry.getValue().level != level) return false;
            entry.getValue().remove();
            return true;
        });
    }

    static void cleanup(SubLevelPhysicsSystem physics) {
        for (var entry : GUIDES.entrySet()) {
            Guide guide = entry.getValue();
            if (guide.level != physics.getLevel()) continue;
            var master = DriveLinkTracker.loadedMaster(entry.getKey());
            var partner = master == null ? null : DriveLinkTracker.partner(master);
            if (master == null || partner == null || !supports(master) || !supports(partner)
                    || !master.portId().equals(partner.partnerId()) || WorldSpace.parentLevel(partner) != guide.level) {
                destroy(entry.getKey());
                continue;
            }
            // Per-structure actor callbacks perform actuation; this sweep only cleans up.
        }
    }

    static void actorTick(DrivePortBlockEntity endpoint, ServerSubLevel actor, double dt) {
        if (!Double.isFinite(dt) || dt <= 0 || !supports(endpoint)) return;
        var partner = DriveLinkTracker.partner(endpoint);
        if (partner == null || !supports(partner) || !endpoint.portId().equals(partner.partnerId())) return;
        DrivePortBlockEntity master = endpoint.isMaster() ? endpoint : partner;
        DrivePortBlockEntity slave = master == endpoint ? partner : endpoint;
        if (!master.isMaster() || slave.isMaster() || master.isRemoved() || slave.isRemoved()
                || WorldSpace.parentLevel(master) != WorldSpace.parentLevel(slave)) return;
        var masterOwner = SableCompanion.INSTANCE.getContaining(master);
        var electedOwner = masterOwner != null ? masterOwner : SableCompanion.INSTANCE.getContaining(slave);
        if (electedOwner != actor || (masterOwner != null && endpoint != master)
                || (masterOwner == null && endpoint != slave)) return;
        sync(master);
        Guide guide = GUIDES.get(master.portId());
        if (guide == null || guide.level != actor.getLevel()) return;
        try {
            SubLevelPhysicsSystem system = SubLevelPhysicsSystem.require(guide.level);
            if (guide.stepGate.enter(guide.level.getGameTime(), system.getPartialPhysicsTick())) {
                guide.tick(system, master, slave, dt);
            }
        } catch (RuntimeException exception) {
            CreateAeroTools.LOGGER.warn("Articulated shaft link {} failed", master.portId(), exception);
            DriveLinkTracker.unlink(master, null, false);
        }
    }

    private static final class Guide {
        final ServerLevel level;
        final PhysicsStepGate stepGate = new PhysicsStepGate();
        GenericConstraintHandle joint;
        PhysicsPipelineBody ownerA;
        PhysicsPipelineBody ownerB;
        double command;
        double lastCommand = Double.NaN;
        double lastStiffness;
        double lastDamping;
        double lastForce;
        final Vector3d impulse = new Vector3d();
        final Vector3d angularImpulse = new Vector3d();
        boolean blocked;
        double rampedForce;
        double rampedDamping;
        final ShaftDiagnostics diagnostics = new ShaftDiagnostics();
        double lastFrictionDamping = Double.NaN;
        double lastFrictionTorque = Double.NaN;
        double previousDistance = Double.NaN;
        TelescopicShaft physical;
        CenteredShaftCollider collider;

        Guide(ServerLevel level) { this.level = level; }

        void remove() {
            if (collider != null) {
                collider.remove();
                collider = null;
            }
            if (physical != null) {
                physical.remove();
                physical = null;
            }
            GenericConstraintHandle previous = joint;
            joint = null;
            lastCommand = Double.NaN;
            previousDistance = Double.NaN;
            ownerA = null;
            ownerB = null;
            rampedForce = 0;
            rampedDamping = 0;
            blocked = false;
            lastFrictionDamping = Double.NaN;
            lastFrictionTorque = Double.NaN;
            if (previous != null && previous.isValid()) previous.remove();
        }

        void tick(SubLevelPhysicsSystem physics, DrivePortBlockEntity a, DrivePortBlockEntity b, double dt) {
            boolean pneumatic = a.controlsLength();
            if (!ownerReady(a) || !ownerReady(b)) { remove(); return; }
            PhysicsPipelineBody nextA = owner(a);
            PhysicsPipelineBody nextB = owner(b);
            if (joint != null && (ownerA != nextA || ownerB != nextB || !joint.isValid())) remove();
            // Both ports in the world need no joint; a body cannot constrain itself.
            if (nextA == nextB) { remove(); return; }
            Vec3 anchorA = WorldSpace.worldLinkAnchor(a, a.facing());
            Vec3 anchorB = WorldSpace.worldLinkAnchor(b, b.facing());
            Vector3d delta = new Vector3d(anchorB.x - anchorA.x, anchorB.y - anchorA.y, anchorB.z - anchorA.z);
            double distance = delta.length();
            if (!delta.isFinite() || !Double.isFinite(distance)
                    || !ControlInput.finiteVector(anchorA.x, anchorA.y, anchorA.z)
                    || !ControlInput.finiteVector(anchorB.x, anchorB.y, anchorB.z)
                    || !Double.isFinite(a.desiredLength()) || !Double.isFinite(a.restLength())) {
                throw new IllegalStateException("Non-finite pneumatic endpoints");
            }
            // Coincident anchors have no well-defined push direction. Wait without imposing a pose.
            if (distance < 0.05D) { remove(); return; }
            Quaterniond worldFrame = new Quaterniond().rotationTo(new Vector3d(1, 0, 0),
                    new Vector3d(delta).div(distance));
            Quaterniond frameA = new Quaterniond(WorldSpace.poseOf(a).orientation()).conjugate().mul(worldFrame);
            Quaterniond frameB = new Quaterniond(WorldSpace.poseOf(b).orientation()).conjugate().mul(worldFrame);
            if (!frameA.isFinite() || !frameB.isFinite()
                    || !ControlInput.validOrientation(frameA.lengthSquared())
                    || !ControlInput.validOrientation(frameB.lengthSquared())) {
                throw new IllegalStateException("Invalid shaft orientation");
            }
            delta.set(distance, 0, 0);
            // Wait for valid mass data before creating or updating the motor.
            double massA = mass(nextA);
            double massB = mass(nextB);
            if (Double.isNaN(massA) || Double.isNaN(massB)) { remove(); return; }
            double maximum = ControlInput.maxControlLength(a.shaftKind().pneumaticMaxLength());
            // A plot migration/teleport must not reuse old force ramps or command history.
            // Normal fast swing is not a discontinuity: require a very large radial jump.
            if (Double.isFinite(previousDistance) && Math.abs(distance - previousDistance) > Math.max(4.0D, 128.0D * dt)) {
                remove();
                return;
            }
            previousDistance = distance;
            if (a.shaftKind().fixedLength() || a.shaftKind() == DriveShaftKind.BRASS) {
                if (collider == null) collider = new CenteredShaftCollider(physics);
                collider.update(a, b, nextA, nextB);
            }
            if (joint == null) {
                ownerA = nextA;
                ownerB = nextB;
                joint = physics.getPipeline().addConstraint(ownerA, ownerB,
                        new GenericConstraintConfiguration(anchor(a, ownerA), anchor(b, ownerB),
                                 frameA, frameB, LOCKED));
                if (joint == null) return;
                // These bodies are the actual structures: keep their mutual collisions enabled.
                joint.setContactsEnabled(true);
                // X is the signed anchor separation in frame A, not a displacement from rest length.
                command = delta.x;
            }
            if (a.hasPhysicalShaft() && b.hasPhysicalShaft()) {
                if (physical == null) {
                    physical = new TelescopicShaft(physics);
                    physical.create(a, b, nextA, nextB);
                } else if (!physical.live()) {
                    remove();
                    return;
                }
            }
            if (a.shaftKind().fixedLength()) {
                // Re-align only the radial constraint with the current anchor line.
                // Y/Z and all angular axes remain free: this is not a fixed-pose joint.
                joint.setFrame1(anchor(a, nextA), frameA);
                joint.setFrame2(anchor(b, nextB), frameB);
                joint.setLimit(ConstraintJointAxis.LINEAR_X, a.restLength(), a.restLength());
            }
            // The free joint now supplies angular friction only. Its frames stay fixed
            // in each body; axial control below is a central force at the actual anchors.
            double speed = CATConfig.SERVER.pneumaticActuationSpeed.get();
            double desired = a.desiredLength();
            if (physical != null) desired = Math.clamp(desired, TelescopicShaft.minimum(a.restLength()),
                    TelescopicShaft.maximum(a.restLength()));
            command = pneumatic ? PneumaticControl.advance(command, desired, delta.x, speed, dt,
                    Math.max(maximum, delta.x)) : a.restLength();
            if (physical != null) command = Math.clamp(command, TelescopicShaft.minimum(a.restLength()),
                    TelescopicShaft.maximum(a.restLength()));
            double effective = PneumaticControl.effectiveMass(massA, massB);
            if (!Double.isFinite(effective) || effective <= 0) throw new IllegalStateException("Invalid shaft mass");
            // Velocity-only angular motors model bearing friction, not an orientation servo.
            // All angular axes remain unlocked; torque is bounded even after fast tool-gun motion.
            double friction = pneumatic ? CATConfig.SERVER.pneumaticJointFriction.get()
                    : CATConfig.SERVER.driveJointFriction.get();
            double frictionDamping = effective * 0.5D * friction;
            double frictionTorque = effective * 4.0D * friction;
            if (frictionDamping != lastFrictionDamping || frictionTorque != lastFrictionTorque) {
                for (ConstraintJointAxis axis : ConstraintJointAxis.ANGULAR) {
                    joint.setMotor(axis, 0.0D, 0.0D, frictionDamping, true, frictionTorque);
                }
                lastFrictionDamping = frictionDamping;
                lastFrictionTorque = frictionTorque;
            }
            // Native hard radial limit, with no spring force cap or material break test.
            if (a.shaftKind().fixedLength()) return;
            ShaftForceSettings settings = ShaftForceSettings.resolve(a, effective, speed);
            rampedForce = PneumaticMotor.ramp(rampedForce, settings.requestedForce(), settings.baselineForce(),
                    settings.rampSeconds(), dt);
            rampedDamping = PneumaticMotor.ramp(rampedDamping, settings.requestedDamping(),
                    settings.dampingReference(), settings.rampSeconds(), dt);
            boolean axialDisabled = ShaftDiagnostics.axialDisabled(a, b);
            double force = axialDisabled ? 0.0D : rampedForce;
            joint.getJointImpulses(impulse, angularImpulse);
            if (!impulse.isFinite() || !angularImpulse.isFinite()) {
                throw new IllegalStateException("Non-finite guide impulse");
            }
            Vector3d direction = new Vector3d(anchorB.x - anchorA.x, anchorB.y - anchorA.y,
                    anchorB.z - anchorA.z).div(distance);
            Vector3d velocityA = pointVelocity(physics, nextA, anchorA);
            Vector3d velocityB = pointVelocity(physics, nextB, anchorB);
            Vector3d relativeVelocity = velocityB.sub(velocityA);
            double radialSpeed = relativeVelocity.dot(direction);
            if (!relativeVelocity.isFinite() || !Double.isFinite(radialSpeed)) {
                throw new IllegalStateException("Non-finite shaft velocity");
            }
            double inverseAnchorMass = inverseAnchorMass(nextA, a, direction)
                    + inverseAnchorMass(nextB, b, direction);
            double configuredMaximum = a.shaftKind().pneumaticMaxLength();
            double mechanicalMaximum = configuredMaximum > 0 ? configuredMaximum : Double.POSITIVE_INFINITY;
            double mechanicalMinimum = 0.5D;
            if (physical != null) {
                mechanicalMinimum = TelescopicShaft.minimum(a.restLength());
                mechanicalMaximum = Math.min(mechanicalMaximum, TelescopicShaft.maximum(a.restLength()));
            }
            // End stop and axial spring use the same off-center anchor response.
            double load = pneumatic ? PneumaticEndStop.stabilizedLoad(distance, radialSpeed, mechanicalMinimum, mechanicalMaximum,
                    CATConfig.SERVER.pneumaticEndStopStiffness.get(), CATConfig.SERVER.pneumaticEndStopDamping.get(),
                    inverseAnchorMass, dt) : 0;
            if (!Double.isFinite(load) || !Double.isFinite(radialSpeed)) {
                throw new IllegalStateException("Non-finite end-stop load");
            }
            double materialLoad = pneumatic ? PneumaticEndStop.breakingLoad(distance, radialSpeed, mechanicalMinimum,
                    mechanicalMaximum, CATConfig.SERVER.pneumaticEndStopStiffness.get(),
                    CATConfig.SERVER.pneumaticEndStopDamping.get(), inverseAnchorMass) : 0;
            double breakingForce = CATConfig.SERVER.pneumaticBreakingForce.get();
            if (!Double.isFinite(materialLoad) || Math.abs(materialLoad) >= breakingForce) {
                throw new IllegalStateException("Pneumatic end-stop broke: materialLoad=" + materialLoad + ", appliedLoad=" + load
                        + ", strength=" + breakingForce + ", length=" + distance + ", radialSpeed=" + radialSpeed);
            }
            blocked = load != 0 || Math.abs(command - delta.x) > 0.3D;
            double stiffness = settings.stiffness(a, pneumatic ? force : rampedForce);
            double damping = axialDisabled ? 0.0D : rampedDamping;
            double endStopImpulse = load * dt;
            double afterEndStopSpeed = PneumaticSpring.speedAfterImpulse(radialSpeed, endStopImpulse, inverseAnchorMass);
            double axialImpulse = PneumaticSpring.impulse(distance - command, afterEndStopSpeed,
                    stiffness, damping, inverseAnchorMass, force, dt);
            double totalImpulse = endStopImpulse + axialImpulse;
            if (!Double.isFinite(totalImpulse)) throw new IllegalStateException("Non-finite shaft impulse");
            if (Math.abs(totalImpulse) > 1.0E-9D) {
                // Prepare and validate both endpoints before either native impulse is applied.
                applyPair(physics, nextA, a, nextB, b, new Vector3d(direction).mul(totalImpulse));
            }
            diagnostics.sample(physics, a, b, nextA, nextB, dt, distance, command,
                    radialSpeed, relativeVelocity, direction, force, load, axialImpulse);
            if (Math.abs(command - lastCommand) > 0.0001D || stiffness != lastStiffness
                    || damping != lastDamping || force != lastForce) {
                // No linear motor: explicit spring impulses are applied every physics step.
                lastCommand = command;
                lastStiffness = stiffness;
                lastDamping = damping;
                lastForce = force;
                // Target changes must wake sleeping bodies; unchanged holding must not.
                if (ownerA != null) physics.getPipeline().wakeUp(ownerA);
                if (ownerB != null) physics.getPipeline().wakeUp(ownerB);
            }
            // Holding is supplied by central spring impulses, not a linear constraint motor.
        }
    }

}
