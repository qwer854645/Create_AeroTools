package com.createaerotools.block;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TelescopicShaftTest {
    @Test void fixedSectionsFitRetractedEnvelopeAndRetainOverlapAtFullExtension() {
        for(double rest:new double[]{1,2,8,16}) {
            double section=TelescopicShaft.minimum(rest);
            assertTrue(section<=rest && rest<=TelescopicShaft.maximum(rest));
            assertTrue(2*section-TelescopicShaft.maximum(rest)>0);
        }
    }
}
