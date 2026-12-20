package com.createaerotools.block;

import com.createaerotools.config.CATConfig;
import com.createaerotools.util.PneumaticControl;
import com.createaerotools.util.PneumaticMotor;

/** Converts compatible server configuration keys into one backend-neutral force profile. */
record ShaftForceSettings(double baselineForce, double requestedForce, double requestedDamping,
                          double dampingReference, double rampSeconds) {
    static ShaftForceSettings resolve(DrivePortBlockEntity port, double effectiveMass, double speed) {
        var config = CATConfig.SERVER;
        if (!port.controlsLength()) {
            double force = Math.max(0, config.driveMaxForce.get());
            if (force == 0) force = 400;
            double damping = port.shaftKind() == DriveShaftKind.BRASS
                    ? config.driveDamping.get() : config.driveAndesiteDamping.get();
            return new ShaftForceSettings(force, force, damping, damping, config.pneumaticForceRampSeconds.get());
        }
        double baseline = PneumaticControl.force(effectiveMass, speed,
                config.pneumaticForceMultiplier.get(), config.pneumaticGuideMaxForce.get());
        return new ShaftForceSettings(baseline, baseline * config.pneumaticArticulatedStrength.get(),
                PneumaticMotor.damping(baseline, effectiveMass, config.pneumaticArticulatedDamping.get()),
                PneumaticMotor.damping(baseline, effectiveMass, 1), config.pneumaticForceRampSeconds.get());
    }

    double stiffness(DrivePortBlockEntity port, double rampedForce) {
        if (port.controlsLength()) return rampedForce / PneumaticControl.MAX_LEAD;
        return port.shaftKind() == DriveShaftKind.BRASS
                ? CATConfig.SERVER.driveStiffness.get() * (requestedForce > 0 ? rampedForce / requestedForce : 0) : 0;
    }
}
