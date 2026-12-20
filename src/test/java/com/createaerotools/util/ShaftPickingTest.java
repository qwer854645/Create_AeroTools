package com.createaerotools.util;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ShaftPickingTest {
    @Test void hitsCrossingSegmentAndMissesOutsideRadius() {
        assertEquals(3, ShaftPicking.rayHitsSegment(Vec3.ZERO, new Vec3(1, 0, 0), 5,
                new Vec3(3, -1, 0), new Vec3(3, 1, 0), 0.16), 1e-9);
        assertEquals(-1, ShaftPicking.rayHitsSegment(Vec3.ZERO, new Vec3(1, 0, 0), 5,
                new Vec3(3, -1, 1), new Vec3(3, 1, 1), 0.16));
    }

    @Test void degenerateSegmentIsNotPickable() {
        assertEquals(-1, ShaftPicking.rayHitsSegment(Vec3.ZERO, new Vec3(1, 0, 0), 5,
                new Vec3(3, 0, 0), new Vec3(3, 0, 0), 0.16));
    }
}
