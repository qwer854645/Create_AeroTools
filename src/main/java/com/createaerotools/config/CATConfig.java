package com.createaerotools.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * 服务端配置：收纳底座、万向轴、气动与物理工具枪参数。
 * 改动后一般需重启或重载配置才完全生效。
 */
public final class CATConfig {
    public static final ModConfigSpec SERVER_SPEC;
    public static final Server SERVER;

    static {
        var pair = new ModConfigSpec.Builder().configure(Server::new);
        SERVER = pair.getLeft();
        SERVER_SPEC = pair.getRight();
    }

    private CATConfig() {
    }

    public static final class Server {
        public final ModConfigSpec.DoubleValue capsuleStationStress;
        public final ModConfigSpec.DoubleValue capsuleRpmPerSize;
        public final ModConfigSpec.DoubleValue capsuleMaxRpm;
        public final ModConfigSpec.DoubleValue capsuleStressPerSize;
        public final ModConfigSpec.DoubleValue capsuleMaxStress;
        public final ModConfigSpec.DoubleValue capsuleMaxSize;
        public final ModConfigSpec.DoubleValue capsuleStationRange;
        public final ModConfigSpec.DoubleValue driveMaxDistance;
        public final ModConfigSpec.BooleanValue experimentalPhysicalShafts;
        public final ModConfigSpec.DoubleValue driveMaxAngle;
        public final ModConfigSpec.DoubleValue driveBrassBreakPercent;
        public final ModConfigSpec.DoubleValue driveBrassMinStretch;
        public final ModConfigSpec.DoubleValue driveAndesiteMaxLength;
        public final ModConfigSpec.DoubleValue driveStiffness;
        public final ModConfigSpec.DoubleValue driveDamping;
        public final ModConfigSpec.DoubleValue driveAndesiteDamping;
        public final ModConfigSpec.DoubleValue driveJointFriction;
        public final ModConfigSpec.DoubleValue driveMaxForce;
        public final ModConfigSpec.DoubleValue driveShaftRadius;
        public final ModConfigSpec.DoubleValue pneumaticBrassMaxLength;
        public final ModConfigSpec.DoubleValue pneumaticAndesiteMaxLength;
        public final ModConfigSpec.DoubleValue pneumaticActuationSpeed;
        public final ModConfigSpec.DoubleValue pneumaticForceMultiplier;
        public final ModConfigSpec.DoubleValue pneumaticArticulatedStrength;
        public final ModConfigSpec.DoubleValue pneumaticArticulatedDamping;
        public final ModConfigSpec.DoubleValue pneumaticJointFriction;
        public final ModConfigSpec.DoubleValue pneumaticForceRampSeconds;
        public final ModConfigSpec.DoubleValue pneumaticEndStopStiffness;
        public final ModConfigSpec.DoubleValue pneumaticEndStopDamping;
        public final ModConfigSpec.DoubleValue pneumaticBreakingForce;
        public final ModConfigSpec.ConfigValue<String> pneumaticDiagnosticPort;
        public final ModConfigSpec.DoubleValue pneumaticGuideMaxForce;
        public final ModConfigSpec.DoubleValue pneumaticGuideOverloadSeconds;
        public final ModConfigSpec.DoubleValue pneumaticBreakPercent;
        public final ModConfigSpec.EnumValue<PneumaticRedstoneCombine> pneumaticRedstoneCombine;
        public final ModConfigSpec.DoubleValue toolGunRange;
        public final ModConfigSpec.DoubleValue stabilizerMaxRange, stabilizerRangePerRpm;
        public final ModConfigSpec.DoubleValue stabilizerGroupMaxRange;
        public final ModConfigSpec.DoubleValue stabilizerStressPerRange;
        public final ModConfigSpec.IntValue toolGunAirUses;
        public final ModConfigSpec.IntValue toolGunConsumeTicks;
        public final ModConfigSpec.DoubleValue toolGunLinearStiffness;
        public final ModConfigSpec.DoubleValue toolGunLinearDamping;
        public final ModConfigSpec.DoubleValue toolGunAngularStiffness;
        public final ModConfigSpec.DoubleValue toolGunAngularDamping;
        public final ModConfigSpec.DoubleValue toolGunMaxLinearForce;
        public final ModConfigSpec.DoubleValue toolGunMaxAngularForce;

        private Server(ModConfigSpec.Builder builder) {
            builder.comment("Powered tool-gun support; stress depends on effective radius, not target count.").push("stabilizer");
            stabilizerStressPerRange = builder.comment("Stress coefficient per block of effective radius, in SU per RPM. Group cost is split among members.")
                    .defineInRange("stressPerRange", 0.25, 0.0, 1000.0);
            stabilizerMaxRange = builder.defineInRange("maxRange", 128.0, 1.0, 2048.0);
            stabilizerGroupMaxRange = builder.defineInRange("groupMaxRange", 1024.0, 1.0, 8192.0);
            stabilizerRangePerRpm = builder.defineInRange("rangePerRpm", 0.5, 0.001, 16.0);
            builder.pop();
            builder.comment("Advanced structure capsule station.").push("capsule");
            capsuleStationStress = builder
                    .comment("Stress Units consumed per RPM by the advanced capsule station while it is spinning.")
                    .defineInRange("capsuleStationStress", 8.0D, 0.0D, 10_000.0D);
            capsuleRpmPerSize = builder
                    .comment("Required RPM per cubic block of stored structure bounds. 0 disables the RPM requirement.")
                    .defineInRange("capsuleRpmPerSize", 1.0D, 0.0D, 256.0D);
            capsuleMaxRpm = builder
                    .comment("Maximum required RPM. 0 means uncapped.")
                    .defineInRange("capsuleMaxRpm", 256.0D, 0.0D, 1024.0D);
            capsuleStressPerSize = builder
                    .comment("Required stress (SU at the station) per cubic block of stored structure bounds. Default 0.5 is 1 SU per 2 blocks. 0 disables the stress requirement.")
                    .defineInRange("capsuleStressPerSize", 0.5D, 0.0D, 10_000.0D);
            capsuleMaxStress = builder
                    .comment("Maximum required stress in SU. 0 means uncapped.")
                    .defineInRange("capsuleMaxStress", 16384.0D, 0.0D, 1_000_000.0D);
            capsuleMaxSize = builder
                    .comment("Maximum cubic blocks the basic structure capsule can store. 0 means unlimited.")
                    .defineInRange("capsuleMaxSize", 512.0D, 0.0D, 1_000_000.0D);
            capsuleStationRange = builder
                    .comment("World-space range of the advanced capsule station, in blocks. Bound capsules unbind when the player leaves this range. 0 means unlimited.")
                    .defineInRange("capsuleStationRange", 32.0D, 0.0D, 1024.0D);
            builder.pop();

            builder.comment("Universal drive ports (non-pneumatic).").push("drive");
            experimentalPhysicalShafts = builder
                    .comment("Reserved legacy setting. The physical collision sleeve experiment is currently disabled in code; all articulated links use the lightweight non-colliding spring model, regardless of this value.")
                    .define("experimentalPhysicalShafts", false);
            driveMaxDistance = builder
                    .comment("Drive port + brass shaft: maximum initial linking length only. 0 means unlimited. Stretch after linking uses brassBreakPercent and brassMinStretch. Pneumatic brass uses pneumaticBrassMaxLength.")
                    .defineInRange("maxDistance", 8.0D, 0.0D, 1024.0D);
            driveMaxAngle = builder
                    .comment("Advanced/legacy: initial link facing tolerance beyond 90 degrees; also the swing limit of legacy physical pneumatic rods. Current ordinary and articulated pneumatic rods do not have a runtime swing limit.")
                    .defineInRange("maxAngle", 45.0D, 5.0D, 80.0D);
            driveBrassBreakPercent = builder
                    .comment("Ordinary brass stretch percentage. Snap length is the greater of restLength * percent / 100 and restLength + brassMinStretch. Initial maxDistance does not cap this.")
                    .defineInRange("brassBreakPercent", 150.0D, 100.0D, 1000.0D);
            driveBrassMinStretch = builder
                    .comment("Minimum extra stretch before an ordinary brass shaft snaps, in blocks. Snap length is rest length plus the greater of this allowance and the percentage allowance. Does not change spring strength, and does not affect pneumatic or andesite shafts.")
                    .defineInRange("brassMinStretch", 2.0D, 0.0D, 1024.0D);
            driveAndesiteMaxLength = builder
                    .comment("Drive port + andesite shaft: maximum length when linking and while linked (only snap limit). 0 means unlimited. Pneumatic andesite uses pneumaticAndesiteMaxLength.")
                    .defineInRange("andesiteMaxLength", 8.0D, 0.0D, 1024.0D);
            driveStiffness = builder
                    .comment("Spring stiffness of brass shafts pulling back to the linked rest length.")
                    .defineInRange("stiffness", 80.0D, 0.0D, 1_000_000.0D);
            driveDamping = builder
                    .comment("Damping of the rest-length spring.")
                    .defineInRange("damping", 12.0D, 0.0D, 1_000_000.0D);
            driveAndesiteDamping = builder
                    .comment("Axial damping of freely telescoping ordinary andesite shafts. 0 gives unresisted axial sliding. No return spring.")
                    .defineInRange("driveAndesiteDamping", 2.0D, 0.0D, 1_000_000.0D);
            driveJointFriction = builder
                    .comment("Relative rotational friction of ordinary shafts. 0 disables friction; angular axes remain free.")
                    .defineInRange("driveJointFriction", 1.0D, 0.0D, 8.0D);
            driveMaxForce = builder
                    .comment("Maximum spring force. 0 uses a built-in cap of 400 so linking cannot launch the crafts.")
                    .defineInRange("maxForce", 400.0D, 0.0D, 1_000_000.0D);
            driveShaftRadius = builder
                    .comment("Legacy only: collision radius of pre-model-1 pneumatic rods. Current ordinary and articulated pneumatic shafts have no rod collider.")
                    .defineInRange("shaftRadius", 0.125D, 0.05D, 0.5D);
            pneumaticBrassMaxLength = builder
                    .comment("Pneumatic port + brass shaft: max redstone travel length and link length. 0 means unlimited.")
                    .defineInRange("pneumaticBrassMaxLength", 8.0D, 0.0D, 1024.0D);
            pneumaticAndesiteMaxLength = builder
                    .comment("Pneumatic port + andesite shaft: max scroll travel length and link length. 0 means unlimited.")
                    .defineInRange("pneumaticAndesiteMaxLength", 8.0D, 0.0D, 1024.0D);
            pneumaticActuationSpeed = builder
                    .comment("How fast a pneumatic port ramps its spring target toward the set length, in blocks per second. Lower is more stable.")
                    .defineInRange("pneumaticActuationSpeed", 2.0D, 0.1D, 32.0D);
            pneumaticForceMultiplier = builder
                    .comment("Advanced/legacy: base acceleration gain before the built-in acceleration and base force caps. Keep at 4 for normal use; use pneumaticArticulatedStrength to tune current pneumatic push/pull strength. Also affects legacy pneumatic rods.")
                    .defineInRange("pneumaticForceMultiplier", 4.0D, 0.25D, 16.0D);
            pneumaticGuideMaxForce = builder
                    .comment("Advanced: base axial spring force cap for articulated pneumatic rods, before pneumaticArticulatedStrength. Effective cap is this value times strength. Does not control end-stop breaking strength. Key retained for compatibility.")
                    .defineInRange("pneumaticGuideMaxForce", 64000.0D, 1.0D, 1_000_000.0D);
            pneumaticArticulatedStrength = builder
                    .comment("Final push/pull strength scale for the freely articulated pneumatic model. 1 keeps the current strength; 2 doubles it; 0.5 halves it. Applied after the base force and acceleration caps, scaling motor stiffness. Damping is configured independently. Does not change target travel speed or legacy shafts.",
                            "Effective motor force cap is pneumaticGuideMaxForce multiplied by this value.")
                    .defineInRange("pneumaticArticulatedStrength", 1.0D, 0.05D, 16.0D);
            pneumaticArticulatedDamping = builder
                    .comment("Independent damping ratio scale for freely articulated rods. 1 retains baseline damping; 0 disables damping. Independent of push/pull strength.")
                    .defineInRange("pneumaticArticulatedDamping", 1.0D, 0.0D, 8.0D);
            pneumaticJointFriction = builder
                    .comment("Relative rotational damping for articulated pneumatic joints. 0 disables it; 1 is light friction. Uses zero angular stiffness and finite torque, never restores an orientation. Does not directly brake pure orbital translation.")
                    .defineInRange("pneumaticJointFriction", 1.0D, 0.0D, 8.0D);
            pneumaticForceRampSeconds = builder
                    .comment("Advanced: force/damping ramp duration for current ordinary and articulated pneumatic shafts, in seconds. 0 applies changes immediately; normally keep 0.5.")
                    .defineInRange("pneumaticForceRampSeconds", 0.5D, 0.0D, 10.0D);
            pneumaticEndStopStiffness = builder
                    .comment("Articulated rod end-stop stiffness, force per block beyond mechanical travel. Independent of motor strength.")
                    .defineInRange("pneumaticEndStopStiffness", 128000.0D, 1.0D, 10_000_000.0D);
            pneumaticEndStopDamping = builder
                    .comment("Articulated end-stop damping against further axial penetration, force per block/second. No effect inside travel or during tangential swing.")
                    .defineInRange("pneumaticEndStopDamping", 2000.0D, 0.0D, 1_000_000.0D);
            pneumaticBreakingForce = builder
                    .comment("Articulated rod end-stop material breaking load, calibrated at a fixed 0.01 second reference interval so the same instantaneous state has the same threshold across solver substeps. Actual applied load uses the solver time step. Immediate fracture, independent of motor strength.")
                    .defineInRange("pneumaticBreakingForce", 64000.0D, 1.0D, 10_000_000.0D);
            pneumaticDiagnosticPort = builder
                    .comment("Read-only motion diagnostics for one linked endpoint UUID, or empty to disable. Logs every 0.5 simulated seconds; does not change forces.")
                    .define("pneumaticDiagnosticPort", "");
            pneumaticGuideOverloadSeconds = builder
                    .comment("Legacy only: physical pneumatic rod overload duration before disconnecting. Minimum effective duration is 0.5 seconds. Current ordinary and articulated pneumatic rods do not use this timer.")
                    .defineInRange("pneumaticGuideOverloadSeconds", 0.5D, 0.01D, 5.0D);
            pneumaticBreakPercent = builder
                    .comment("Pneumatic shafts snap when longer than this percent of their pneumatic max travel (pneumaticBrassMaxLength / pneumaticAndesiteMaxLength). 200 means 2× max travel, so redstone/scroll actuation cannot self-break.")
                    .defineInRange("pneumaticBreakPercent", 200.0D, 100.0D, 1000.0D);
            pneumaticRedstoneCombine = builder
                    .comment("When both ends of a brass pneumatic shaft have redstone: HIGHEST uses the stronger signal, LOWEST uses the weaker.")
                    .defineEnum("pneumaticRedstoneCombine", PneumaticRedstoneCombine.HIGHEST);
            builder.pop();

            builder.comment("Survival physics tool gun.").push("tool_gun");
            toolGunRange = builder
                    .comment("Maximum grab range of the physics tool gun, in blocks.")
                    .defineInRange("toolGunRange", 24.0D, 4.0D, 128.0D);
            toolGunAirUses = builder
                    .comment("How many uses a full copper backtank is worth. Higher values consume less air per action.")
                    .defineInRange("toolGunAirUses", 80, 1, 10_000);
            toolGunConsumeTicks = builder
                    .comment("How often grabbing consumes durability or backtank air, in ticks.")
                    .defineInRange("toolGunConsumeTicks", 8, 1, 200);
            toolGunLinearStiffness = builder
                    .comment("Linear stiffness of the grab joint. Adapted from Simulated's physics staff defaults.")
                    .defineInRange("toolGunLinearStiffness", 2650.0D, 0.0D, 1_000_000.0D);
            toolGunLinearDamping = builder
                    .comment("Linear damping of the grab joint.")
                    .defineInRange("toolGunLinearDamping", 125.0D, 0.0D, 1_000_000.0D);
            toolGunAngularStiffness = builder
                    .comment("Angular stiffness of the grab joint.")
                    .defineInRange("toolGunAngularStiffness", 10000.0D, 0.0D, 1_000_000.0D);
            toolGunAngularDamping = builder
                    .comment("Angular damping of the grab joint.")
                    .defineInRange("toolGunAngularDamping", 850.0D, 0.0D, 1_000_000.0D);
            toolGunMaxLinearForce = builder
                    .comment("Maximum linear motor force while grabbing. Cap prevents launching crafts. 0 uncapped (unsafe).")
                    .defineInRange("toolGunMaxLinearForce", 4000.0D, 0.0D, 1_000_000.0D);
            toolGunMaxAngularForce = builder
                    .comment("Maximum angular motor force while grabbing. Cap prevents launching crafts. 0 uncapped (unsafe).")
                    .defineInRange("toolGunMaxAngularForce", 8000.0D, 0.0D, 1_000_000.0D);
            builder.pop();
        }
    }

    /** 黄铜气动轴两端都有红石时如何合并信号。 */
    public enum PneumaticRedstoneCombine {
        HIGHEST,
        LOWEST
    }
}
