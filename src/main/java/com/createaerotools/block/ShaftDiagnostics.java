package com.createaerotools.block;

import com.createaerotools.CreateAeroTools;
import com.createaerotools.config.CATConfig;
import dev.ryanhcode.sable.api.physics.PhysicsPipelineBody;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import org.joml.Vector3d;

/** Optional per-link logging. Never changes a body's velocity or a control target. */
final class ShaftDiagnostics {
    private double seconds;

    static boolean axialDisabled(DrivePortBlockEntity a, DrivePortBlockEntity b) {
        String id = System.getProperty("createaerotools.diagnostic.disableAxialPort", "");
        return matches(id, a, b);
    }

    private static boolean matches(String id, DrivePortBlockEntity a, DrivePortBlockEntity b) {
        return !id.isEmpty() && (a.portId().toString().equals(id) || b.portId().toString().equals(id));
    }

    void sample(SubLevelPhysicsSystem physics, DrivePortBlockEntity a, DrivePortBlockEntity b,
                PhysicsPipelineBody ownerA, PhysicsPipelineBody ownerB, double dt,
                double distance, double command, double radialSpeed, Vector3d relativeVelocity,
                Vector3d direction, double force, double load, double axialImpulse) {
        if (!matches(CATConfig.SERVER.pneumaticDiagnosticPort.get(), a, b)) { seconds = 0; return; }
        seconds += dt;
        if (seconds < 0.5D) return;
        seconds %= 0.5D;
        double transverseSpeed = new Vector3d(relativeVelocity).sub(new Vector3d(direction).mul(radialSpeed)).length();
        // Preserve the existing log format for saved comparison runs.
        CreateAeroTools.LOGGER.info(
                "PneumaticMotion port={} length={} desired={} command={} radialSpeed={} transverseSpeed={} omegaA={} omegaB={} kineticA={} kineticB={} motorForceCap={} endStopLoad={} estimatedMotorPower={} endStopPower={}",
                a.portId(), distance, a.desiredLength(), command, radialSpeed, transverseSpeed,
                ShaftBodyAccess.angularSpeed(physics, ownerA), ShaftBodyAccess.angularSpeed(physics, ownerB),
                ShaftBodyAccess.kineticEnergy(physics, ownerA), ShaftBodyAccess.kineticEnergy(physics, ownerB),
                force, load, -axialImpulse / dt * radialSpeed, -load * radialSpeed);
    }
}
