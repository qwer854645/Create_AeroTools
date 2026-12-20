package com.createaerotools.block;

import com.createaerotools.CreateAeroTools;
import com.createaerotools.config.CATConfig;
import com.createaerotools.util.WorldSpace;
import com.createaerotools.util.ShaftMotion;
import com.createaerotools.util.ShaftOverload;
import dev.ryanhcode.sable.api.physics.PhysicsPipeline;
import dev.ryanhcode.sable.api.physics.PhysicsPipelineBody;
import dev.ryanhcode.sable.api.physics.constraint.ConstraintJointAxis;
import dev.ryanhcode.sable.api.physics.constraint.GenericConstraintConfiguration;
import dev.ryanhcode.sable.api.physics.constraint.GenericConstraintHandle;
import dev.ryanhcode.sable.api.physics.mass.MassData;
import dev.ryanhcode.sable.api.physics.object.box.BoxPhysicsObject;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import dev.ryanhcode.sable.companion.math.JOMLConversion;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3dc;

import java.util.EnumSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Compatibility backend for saved pneumatic links without the articulated model marker.
 * Owns its box bodies and two-joint lifecycle; never selects or calls another backend.
 */
final class LegacyShaftPhysics {
    private static final Set<ConstraintJointAxis> BALL = EnumSet.of(
            ConstraintJointAxis.LINEAR_X,
            ConstraintJointAxis.LINEAR_Y,
            ConstraintJointAxis.LINEAR_Z
    );
    private static final Set<ConstraintJointAxis> SLIDE = EnumSet.of(
            ConstraintJointAxis.LINEAR_Y,
            ConstraintJointAxis.LINEAR_Z
    );
    private static final Vector3d JOINT_X = new Vector3d(1.0D, 0.0D, 0.0D);
    private static final double FACE_INSET = 0.22D;
    private static final double RESIZE_HALF_TOLERANCE = 0.35D;
    /** 连续多少物理步都超差才重建，避免相对运动下每步 thrash。 */
    private static final int RESIZE_DEBOUNCE = 4;
    /** 指令可比实测长度领先多少，再等结构跟上。 */
    private static final double PNEUMATIC_MAX_LEAD = 0.35D;
    /** 约在这么多秒内达到动作速度 → 力 ≈ μ·(speed / time)。 */
    private static final double PNEUMATIC_ACCEL_TIME = 0.3D;
    private static final double PNEUMATIC_FORCE_GAIN = 2.25D;
    private static final float PNEUMATIC_FORCE_MIN = 560.0F;
    private static final float PNEUMATIC_FORCE_MAX = 64000.0F;
    private static final double PNEUMATIC_ACCELERATION_CAP = 60.0D;
    private static final double FALLBACK_END_MASS = 40.0D;
    private static final double MAX_ANCHOR_ERROR = 0.5D;
    private static final double MAX_JOINT_ACCELERATION = 160.0D;

    private static final Map<UUID, Shaft> SHAFTS = new ConcurrentHashMap<>();

    private LegacyShaftPhysics() {
    }

    public static void sync(DrivePortBlockEntity a, DrivePortBlockEntity b) {
        Level parent = WorldSpace.parentLevel(a);
        if (!(parent instanceof ServerLevel serverLevel)) {
            return;
        }
        SHAFTS.computeIfAbsent(a.portId(), id -> new Shaft(serverLevel));
    }

    public static void destroy(UUID masterId) {
        Shaft shaft = SHAFTS.remove(masterId);
        if (shaft != null) {
            shaft.remove();
        }
    }

    public static void clearLevel(Level level) {
        Iterator<Shaft> iterator = SHAFTS.values().iterator();
        while (iterator.hasNext()) {
            Shaft shaft = iterator.next();
            if (shaft.level == level) {
                shaft.remove();
                iterator.remove();
            }
        }
    }

    public static void physicsTick(SubLevelPhysicsSystem physics, double timeStep) {
        if (!Double.isFinite(timeStep) || timeStep <= 0.0D) {
            return;
        }
        Iterator<Map.Entry<UUID, Shaft>> iterator = SHAFTS.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Shaft> entry = iterator.next();
            if (entry.getValue().level != physics.getLevel()) {
                continue;
            }
            DrivePortBlockEntity master = DriveLinkTracker.loadedMaster(entry.getKey());
            if (master == null || master.isRemoved()) {
                entry.getValue().remove();
                iterator.remove();
                continue;
            }
            DrivePortBlockEntity partner = DriveLinkTracker.partner(master);
            if (partner == null || partner.isRemoved()) {
                // 对端已注销时立刻拆掉，避免幽灵碰撞体卡到 BE tick 才 destroy
                entry.getValue().remove();
                iterator.remove();
                continue;
            }
            try {
                entry.getValue().keep(master, partner, timeStep);
            } catch (RuntimeException exception) {
                CreateAeroTools.LOGGER.warn("Drive shaft {} stopped after physics failure", master.portId(), exception);
                DriveLinkTracker.unlink(master, null, false);
            }
        }
    }

    private static final class Shaft {
        private final ServerLevel level;
        @Nullable
        private BoxPhysicsObject box;
        @Nullable
        private GenericConstraintHandle jointA;
        @Nullable
        private GenericConstraintHandle jointB;

        private int retry;
        /** {@code createLength - commandedLength} — same convention as brass {@code length - rest}. */
        private double springTarget;
        private double createLength;
        private double commandedLength;
        private boolean springs;
        private boolean pneumatic;
        /** Rebuild once when actuation arms so joint zero matches the live length. */
        private boolean rebaseOnEngage;
        private int resizeHold;
        private Quaterniond referenceA;
        private Quaterniond referenceB;
        private PhysicsPipelineBody ownerA;
        private PhysicsPipelineBody ownerB;
        private Vector3d localEndA;
        private Vector3d localEndB;
        private double shaftMass;
        private final ShaftOverload overload = new ShaftOverload();

        private Shaft(ServerLevel level) {
            this.level = level;
        }

        private boolean shouldResize(DrivePortBlockEntity a, DrivePortBlockEntity b) {
            if (!needsResize(a, b)) {
                resizeHold = 0;
                return false;
            }
            resizeHold++;
            if (resizeHold < RESIZE_DEBOUNCE) {
                return false;
            }
            resizeHold = 0;
            return true;
        }

        private void keep(DrivePortBlockEntity a, DrivePortBlockEntity b, double timeStep) {
            if (!ownerReady(a) || !ownerReady(b)) {
                remove();
                referenceA = null;
                referenceB = null;
                return;
            }
            if (isLive()) {
                if (body(a) != ownerA || body(b) != ownerB) {
                    remove();
                    referenceA = null;
                    referenceB = null;
                    return;
                }
                if (unsafe(a, b, timeStep)) {
                    CreateAeroTools.LOGGER.warn("Drive shaft {} disconnected: excessive constraint error or impulse", a.portId());
                    DriveLinkTracker.unlink(a, null, false);
                    return;
                }
                pneumatic = a.controlsLength();
                boolean wantSpring = a.springsToTarget();
                if (pneumatic && wantSpring && !springs) {
                    rebaseOnEngage = true;
                }
                if (springs && !wantSpring) {
                    clearMotor();
                }
                springs = wantSpring;
                // 所有材质均同步碰撞体尺寸，包括持续启用弹簧的普通黄铜轴。
                if (shouldResize(a, b) || (pneumatic && rebaseOnEngage)) {
                    rebuild(a, b);
                    return;
                }
                if (!springs) {
                    // Idle pneumatic must resize like andesite — otherwise the collider stays at
                    // the old length while the visible shaft stretches and "has no collision".
                    return;
                }
                double desired = a.desiredLength();
                if (desired < 0.35D) {
                    desired = createLength;
                }
                if (pneumatic) {
                    tickPneumatic(a, b, desired, timeStep);
                } else {
                    commandedLength = desired;
                    springTarget = createLength - commandedLength;
                    applySpring(a, b);
                }
                return;
            }
            if (retry > 0) {
                retry--;
                return;
            }
            remove();
            try {
                create(a, b);
            } catch (RuntimeException exception) {
                remove();
                if (retry == 0) {
                    CreateAeroTools.LOGGER.warn(
                            "Drive shaft constraint was rejected: {}", exception.toString());
                }
                retry = 20;
            }
        }

        private void tickPneumatic(DrivePortBlockEntity a, DrivePortBlockEntity b, double desired, double timeStep) {
            double current = WorldSpace.worldLinkAnchor(a, a.facing())
                    .distanceTo(WorldSpace.worldLinkAnchor(b, b.facing()));
            if (current < 0.35D) {
                return;
            }
            double speed = CATConfig.SERVER.pneumaticActuationSpeed.get();
            commandedLength = moveToward(commandedLength, desired, speed * timeStep);
            // Do not let the spring target race more than a short lead ahead of reality.
            if (commandedLength > current + PNEUMATIC_MAX_LEAD) {
                commandedLength = current + PNEUMATIC_MAX_LEAD;
            } else if (commandedLength < current - PNEUMATIC_MAX_LEAD) {
                commandedLength = current - PNEUMATIC_MAX_LEAD;
            }
            springTarget = createLength - commandedLength;
            applySpring(a, b);
            if (box != null) {
                box.wakeUp();
            }
        }

        private static double moveToward(double current, double target, double maxDelta) {
            double delta = target - current;
            if (Math.abs(delta) <= maxDelta) {
                return target;
            }
            return current + Math.copySign(maxDelta, delta);
        }

        /** Match the new rod's endpoint motion instead of copying an incompatible old COM velocity. */
        private void rebuild(DrivePortBlockEntity a, DrivePortBlockEntity b) {
            remove();
            try {
                create(a, b);
            } catch (RuntimeException exception) {
                remove();
                retry = 20;
                CreateAeroTools.LOGGER.warn("Could not rebuild drive shaft {}", a.portId(), exception);
            }
        }

        private boolean needsResize(DrivePortBlockEntity a, DrivePortBlockEntity b) {
            if (box == null) {
                return true;
            }
            double length = WorldSpace.worldLinkAnchor(a, a.facing())
                    .distanceTo(WorldSpace.worldLinkAnchor(b, b.facing()));
            if (length < 0.35D) {
                return false;
            }
            double expectedHalf = Math.max(0.15D, length * 0.5D - FACE_INSET);
            Vector3dc extents = box.getHalfExtents();
            return Math.abs(extents.x() - expectedHalf) > RESIZE_HALF_TOLERANCE;
        }

        private boolean isLive() {
            return box != null && !box.isRemoved()
                    && jointA != null && jointA.isValid()
                    && jointB != null && jointB.isValid();
        }

        private boolean unsafe(DrivePortBlockEntity a, DrivePortBlockEntity b, double timeStep) {
            box.updatePose();
            Vector3d actualA = box.getPose().transformPosition(new Vector3d(localEndA));
            Vector3d actualB = box.getPose().transformPosition(new Vector3d(localEndB));
            Vec3 targetA = WorldSpace.worldLinkAnchor(a, a.facing());
            Vec3 targetB = WorldSpace.worldLinkAnchor(b, b.facing());
            Vector3d errorA = actualA.sub(targetA.x, targetA.y, targetA.z);
            Vector3d errorB = actualB.sub(targetB.x, targetB.y, targetB.z);
            Quaterniond slideFrame = ownerB instanceof ServerSubLevel sub
                    ? new Quaterniond(sub.logicalPose().orientation()).mul(referenceB)
                    : new Quaterniond(referenceB);
            slideFrame.transformInverse(errorB);
            if (!errorA.isFinite() || !errorB.isFinite()
                    || errorA.length() > MAX_ANCHOR_ERROR
                    || Math.hypot(errorB.y, errorB.z) > MAX_ANCHOR_ERROR) return true;
            double mass = Math.min(endMass(a), endMass(b));
            if (!Double.isFinite(mass)) mass = FALLBACK_END_MASS;
            double motorForce = a.controlsLength() ? PNEUMATIC_FORCE_MAX
                    : Math.max(400.0D, CATConfig.SERVER.driveMaxForce.get());
            double impulseLimit = (Math.max(1.0D, mass) * MAX_JOINT_ACCELERATION + motorForce * 2.0D) * timeStep;
            double lever = Math.max(1.0D, createLength * 0.5D);
            lever = Math.max(lever, leverArm(ownerA, targetA));
            lever = Math.max(lever, leverArm(ownerB, targetB));
            double angularImpulseLimit = impulseLimit * lever;
            Vector3d linear = new Vector3d();
            Vector3d angular = new Vector3d();
            jointA.getJointImpulses(linear, angular);
            if (!linear.isFinite() || !angular.isFinite()) return true;
            boolean excessive = linear.length() > impulseLimit || angular.length() > angularImpulseLimit;
            jointB.getJointImpulses(linear, angular);
            if (!linear.isFinite() || !angular.isFinite()) return true;
            excessive |= linear.length() > impulseLimit || angular.length() > angularImpulseLimit;
            return overload.update(excessive, timeStep, CATConfig.SERVER.pneumaticGuideOverloadSeconds.get());
        }

        /** Query static block shapes explicitly; Sable's collision iterator can include owning structures. */
        private boolean blockedByWorld(DrivePortBlockEntity portA, DrivePortBlockEntity portB,
                                       Vec3 a, Vec3 b, double radius) {
            double length = a.distanceTo(b);
            int samples = Math.max(1, (int) Math.ceil(length / Math.min(0.2D, radius)));
            for (int i = 0; i <= samples; i++) {
                double distance = FACE_INSET + (length - 2.0D * FACE_INSET) * i / samples;
                Vec3 point = a.lerp(b, Mth.clamp(distance / length, 0.0D, 1.0D));
                AABB bounds = new AABB(point, point).inflate(radius);
                for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(bounds.minX, bounds.minY, bounds.minZ),
                        BlockPos.containing(bounds.maxX, bounds.maxY, bounds.maxZ))) {
                    // The anchor is intentionally inset into the port. Its own block is not an obstacle.
                    if ((body(portA) == null && pos.equals(portA.getBlockPos()))
                            || (body(portB) == null && pos.equals(portB.getBlockPos()))) continue;
                    if (SableCompanion.INSTANCE.getContaining(level, pos) != null) continue;
                    var shape = level.getBlockState(pos).getCollisionShape(level, pos);
                    if (!shape.isEmpty() && Shapes.joinIsNotEmpty(shape.move(pos.getX(), pos.getY(), pos.getZ()),
                            Shapes.create(bounds), BooleanOp.AND)) return true;
                }
            }
            return false;
        }

        private static Vector3d anchorVelocity(PhysicsPipeline pipeline, PhysicsPipelineBody owner, Vec3 anchor) {
            if (owner == null) return new Vector3d();
            if (!(owner instanceof ServerSubLevel sub)) throw new IllegalStateException("Unsupported shaft owner");
            MassData mass = sub.getMassTracker();
            if (mass == null || mass.isInvalid()) throw new IllegalStateException("Shaft owner mass not ready");
            Vector3d center = sub.logicalPose().transformPosition(new Vector3d(mass.getCenterOfMass()));
            Vector3d offset = new Vector3d(anchor.x, anchor.y, anchor.z).sub(center);
            return ShaftMotion.pointVelocity(pipeline.getLinearVelocity(owner, new Vector3d()),
                    pipeline.getAngularVelocity(owner, new Vector3d()), offset);
        }

        private void create(DrivePortBlockEntity a, DrivePortBlockEntity b) {
            PhysicsPipelineBody bodyA = body(a);
            PhysicsPipelineBody bodyB = body(b);
            if (bodyA != null && bodyA == bodyB) {
                retry = 40;
                return;
            }
            Vec3 faceA = WorldSpace.worldLinkAnchor(a, a.facing());
            Vec3 faceB = WorldSpace.worldLinkAnchor(b, b.facing());
            Vec3 delta = faceB.subtract(faceA);
            double length = delta.length();
            if (!Double.isFinite(length) || !Double.isFinite(faceA.x) || !Double.isFinite(faceA.y)
                    || !Double.isFinite(faceA.z) || length < 0.35D) {
                retry = 40;
                return;
            }
            SubLevelPhysicsSystem physics = SubLevelPhysicsSystem.get(level);
            if (physics == null) {
                return;
            }
            PhysicsPipeline pipeline = physics.getPipeline();
            Vector3d axis = new Vector3d(delta.x, delta.y, delta.z).div(length);
            Quaterniond worldOri = new Quaterniond().rotationTo(JOINT_X, axis);
            if (referenceA == null) {
                referenceA = frame(a, bodyA, worldOri);
                referenceB = frame(b, bodyB, worldOri);
                ownerA = bodyA;
                ownerB = bodyB;
                shaftMass = Math.max(3.0D, length * 1.5D);
            }
            springs = a.springsToTarget();
            pneumatic = a.controlsLength();
            createLength = length;
            commandedLength = length;
            rebaseOnEngage = false;
            double maxAngle = Math.toRadians(CATConfig.SERVER.driveMaxAngle.get());

            double radius = CATConfig.SERVER.driveShaftRadius.get();
            double half = Math.max(0.15D, length * 0.5D - FACE_INSET);
            // Telescoping changes dimensions, not the amount of material in the shaft.
            double mass = shaftMass;
            Vector3d mid = new Vector3d(
                    (faceA.x + faceB.x) * 0.5D,
                    (faceA.y + faceB.y) * 0.5D,
                    (faceA.z + faceB.z) * 0.5D);
            if (length > 4096.0D) {
                CreateAeroTools.LOGGER.warn("Drive shaft {} disconnected: invalid collider length", a.portId());
                DriveLinkTracker.unlink(a, null, false);
                return;
            }
            if (blockedByWorld(a, b, faceA, faceB, radius)) {
                // A conservative overlap test must never destroy/refund a valid link.
                // Wait for clearance instead of repeatedly snapping pneumatic shafts on connection.
                retry = 20;
                return;
            }
            box = new BoxPhysicsObject(pose(mid, worldOri), new Vector3d(half, radius, radius), mass);
            physics.addObject(box);
            Vector3d endA = new Vector3d(-length * 0.5D, 0.0D, 0.0D);
            Vector3d endB = new Vector3d(length * 0.5D, 0.0D, 0.0D);
            localEndA = new Vector3d(endA);
            localEndB = new Vector3d(endB);
            Vector3d velocityA = anchorVelocity(pipeline, bodyA, faceA);
            Vector3d velocityB = anchorVelocity(pipeline, bodyB, faceB);
            Vector3d angular = ShaftMotion.angular(axis, velocityA, velocityB, length);
            Vector3d linear = ShaftMotion.linear(velocityA, angular, new Vector3d(axis).mul(length * 0.5D));
            if (!linear.isFinite() || !angular.isFinite()) throw new IllegalStateException("Non-finite shaft velocity");
            pipeline.resetVelocity(box);
            pipeline.addLinearAndAngularVelocity(box, linear, angular);

            jointA = pipeline.addConstraint(bodyA, box,
                    new GenericConstraintConfiguration(
                            anchor(a, bodyA),
                            endA,
                            referenceA,
                            JOMLConversion.QUAT_IDENTITY,
                            BALL));
            jointB = pipeline.addConstraint(bodyB, box,
                    new GenericConstraintConfiguration(
                            anchor(b, bodyB),
                            endB,
                            referenceB,
                            JOMLConversion.QUAT_IDENTITY,
                            SLIDE));
            if (jointA == null || jointB == null) {
                remove();
                retry = 20;
                return;
            }
            jointA.setContactsEnabled(bodyA == null);
            jointB.setContactsEnabled(bodyB == null);
            double desired = a.desiredLength();
            if (desired < 0.35D) {
                desired = length;
            }
            if (!pneumatic) {
                commandedLength = desired;
            }
            springTarget = length - commandedLength;
            jointA.setLimit(ConstraintJointAxis.ANGULAR_Y, -maxAngle, maxAngle);
            jointA.setLimit(ConstraintJointAxis.ANGULAR_Z, -maxAngle, maxAngle);
            jointB.setLimit(ConstraintJointAxis.ANGULAR_Y, -maxAngle, maxAngle);
            jointB.setLimit(ConstraintJointAxis.ANGULAR_Z, -maxAngle, maxAngle);
            applySpring(a, b);
            box.wakeUp();
        }

        private void applySpring(DrivePortBlockEntity a, DrivePortBlockEntity b) {
            if (jointB == null || !jointB.isValid() || !springs) {
                return;
            }
            float stiffness;
            float damping;
            float maxForce;
            if (pneumatic) {
                double mu = reducedMass(endMass(a), endMass(b));
                if (box != null) {
                    mu = Math.max(mu, Math.max(box.getMass(), 1.0D) * 0.5D);
                }
                double speed = Math.max(0.1D, CATConfig.SERVER.pneumaticActuationSpeed.get());
                double acceleration = Math.min(PNEUMATIC_ACCELERATION_CAP,
                        (speed / PNEUMATIC_ACCEL_TIME) * PNEUMATIC_FORCE_GAIN
                                * CATConfig.SERVER.pneumaticForceMultiplier.get());
                double force = mu * acceleration;
                // The minimum must not overwhelm lightweight structures or the impulse guard.
                double minimum = Math.min(PNEUMATIC_FORCE_MIN, mu * PNEUMATIC_ACCELERATION_CAP);
                maxForce = (float) Mth.clamp(force, minimum, PNEUMATIC_FORCE_MAX);
                // Hit the force cap at full lead so light crafts stay soft and heavy ones push hard.
                stiffness = (float) (maxForce / Math.max(PNEUMATIC_MAX_LEAD, 0.05D));
                damping = (float) Mth.clamp(2.0D * Math.sqrt(stiffness * mu), 24.0D, maxForce * 1.5D);
            } else {
                stiffness = CATConfig.SERVER.driveStiffness.get().floatValue();
                damping = CATConfig.SERVER.driveDamping.get().floatValue();
                maxForce = CATConfig.SERVER.driveMaxForce.get().floatValue();
                if (maxForce <= 0.0F) {
                    maxForce = 400.0F;
                }
            }
            // Sable's boolean is hasForceLimit — false ignores maxForce and can launch crafts.
            jointB.setMotor(ConstraintJointAxis.LINEAR_X, springTarget, stiffness, damping, true, maxForce);
        }

        private static double endMass(DrivePortBlockEntity be) {
            PhysicsPipelineBody owner = body(be);
            if (!(owner instanceof ServerSubLevel subLevel) || subLevel.isRemoved()) {
                // World / unloaded end: treat as immovable so the free end takes the acceleration.
                return Double.POSITIVE_INFINITY;
            }
            MassData mass = subLevel.getMassTracker();
            if (mass == null || mass.isInvalid() || !(mass.getMass() > 0.0D)) {
                return FALLBACK_END_MASS;
            }
            return Math.max(mass.getMass(), 1.0D);
        }

        private static double reducedMass(double massA, double massB) {
            boolean aWorld = Double.isInfinite(massA);
            boolean bWorld = Double.isInfinite(massB);
            if (aWorld && bWorld) {
                return FALLBACK_END_MASS;
            }
            if (aWorld) {
                return massB;
            }
            if (bWorld) {
                return massA;
            }
            double sum = massA + massB;
            if (sum < 1.0E-6D) {
                return FALLBACK_END_MASS;
            }
            return massA * massB / sum;
        }

        private void clearMotor() {
            if (jointB == null || !jointB.isValid()) {
                return;
            }
            jointB.setMotor(ConstraintJointAxis.LINEAR_X, 0.0D, 0.0D, 0.0D, true, 0.0D);
            springTarget = 0.0D;
        }

        private void remove() {
            if (jointA != null) {
                jointA.remove();
                jointA = null;
            }
            if (jointB != null) {
                jointB.remove();
                jointB = null;
            }
            SubLevelPhysicsSystem physics = SubLevelPhysicsSystem.get(level);
            if (physics != null && box != null) {
                physics.removeObject(box);
            }
            box = null;
            rebaseOnEngage = false;
        }
    }

    @Nullable
    private static PhysicsPipelineBody body(DrivePortBlockEntity be) {
        SubLevelAccess access = SableCompanion.INSTANCE.getContaining(be);
        return access instanceof ServerSubLevel subLevel && !subLevel.isRemoved() ? subLevel : null;
    }

    private static boolean ownerReady(DrivePortBlockEntity be) {
        SubLevelAccess access = SableCompanion.INSTANCE.getContaining(be);
        return access == null || access instanceof ServerSubLevel sub && !sub.isRemoved();
    }

    private static double leverArm(PhysicsPipelineBody body, Vec3 anchor) {
        if (!(body instanceof ServerSubLevel sub)) return 0;
        MassData mass = sub.getMassTracker();
        if (mass == null || mass.isInvalid()) return 0;
        return sub.logicalPose().transformPosition(new Vector3d(mass.getCenterOfMass()))
                .distance(anchor.x, anchor.y, anchor.z);
    }

    private static Vector3d anchor(DrivePortBlockEntity be, @Nullable PhysicsPipelineBody owner) {
        if (owner == null) {
            Vec3 world = WorldSpace.worldLinkAnchor(be, be.facing());
            return new Vector3d(world.x, world.y, world.z);
        }
        Vec3 local = WorldSpace.localLinkAnchor(be.getBlockPos(), be.facing());
        return new Vector3d(local.x, local.y, local.z);
    }

    private static Quaterniond frame(DrivePortBlockEntity be, @Nullable PhysicsPipelineBody owner, Quaterniond worldOri) {
        if (!(owner instanceof ServerSubLevel subLevel)) {
            return new Quaterniond(worldOri);
        }
        return new Quaterniond(subLevel.logicalPose().orientation()).conjugate().mul(worldOri, new Quaterniond());
    }

    private static Pose3d pose(Vector3d position, Quaterniond orientation) {
        Pose3d pose = new Pose3d();
        pose.position().set(position);
        pose.orientation().set(orientation);
        pose.scale().set(1.0D, 1.0D, 1.0D);
        return pose;
    }
}
