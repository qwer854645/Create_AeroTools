package com.createaerotools.util;

/** Initial linking reach is independent of the mechanical stretch allowance. */
public final class DriveTravel {
    private DriveTravel() {}

    public static double brassSnapLength(double restLength, double percent, double minimumStretch) {
        return restLength + Math.max(minimumStretch, restLength * (percent / 100.0D - 1.0D));
    }
}
