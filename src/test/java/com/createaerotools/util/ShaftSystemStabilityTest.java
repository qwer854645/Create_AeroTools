package com.createaerotools.util;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ShaftSystemStabilityTest {
    @Test void parallelDampersCannotAmplifyMotionAtSupportedTimesteps() {
        for (double dt : new double[]{0.005, 0.01, 0.025, 0.05}) {
            for (int count : new int[]{1, 4, 16}) {
                double velocity = 30;
                for (int step = 0; step < 1000; step++) {
                    double before = velocity * velocity;
                    // Sequential constraints must see updated velocity, as the runtime does.
                    for (int link = 0; link < count; link++) {
                        double impulse = PneumaticSpring.impulse(0, velocity, 0, 1000, 2, 64000, dt);
                        velocity = PneumaticSpring.speedAfterImpulse(velocity, impulse, 2);
                    }
                    assertTrue(Double.isFinite(velocity));
                    assertTrue(velocity * velocity <= before + 1e-9);
                }
            }
        }
    }

    @Test void stiffFixedTargetSpringSettlesAcrossMassesAndTimesteps() {
        for (double dt : new double[]{0.005, 0.01, 0.025, 0.05}) {
            for (double inverseMass : new double[]{0.001, 1, 100}) {
                double error = 1;
                double velocity = 0;
                double stiffness = 10000;
                double damping = 2 * Math.sqrt(stiffness / inverseMass);
                double previousEnergy = 0.5 * stiffness;
                for (int i = 0; i < 2000; i++) {
                    double impulse = PneumaticSpring.impulse(error, velocity, stiffness, damping, inverseMass, 1e6, dt);
                    velocity = PneumaticSpring.speedAfterImpulse(velocity, impulse, inverseMass);
                    error += velocity * dt;
                    double energy = 0.5 * stiffness * error * error + 0.5 / inverseMass * velocity * velocity;
                    assertTrue(Double.isFinite(energy));
                    assertTrue(energy <= previousEnergy + 1e-7);
                    previousEnergy = energy;
                }
            }
        }
    }
}
