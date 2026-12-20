package com.createaerotools.util;

/** 控制行程与网络输入的有限数值边界；不依赖游戏注册表。 */
public final class ControlInput {
    public static final double MIN_LENGTH = 0.5D;
    public static final double MAX_CONTROL_LENGTH = 1024.0D;

    private ControlInput() {
    }

    public static double maxControlLength(double configuredMax) {
        return !Double.isFinite(configuredMax) || configuredMax <= 0.0D
                ? MAX_CONTROL_LENGTH : Math.clamp(configuredMax, MIN_LENGTH, MAX_CONTROL_LENGTH);
    }

    public static double signalLength(int power, int scalePercent, double configuredMax) {
        double max = maxControlLength(configuredMax);
        double fraction = (Math.clamp(power, 0, 15) / 15.0D) * (Math.clamp(scalePercent, 0, 200) / 100.0D);
        return Math.clamp(MIN_LENGTH + (max - MIN_LENGTH) * fraction, MIN_LENGTH, max);
    }

    public static boolean finiteVector(double x, double y, double z) {
        return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z);
    }

    public static boolean validOrientation(double normSquared) {
        return Double.isFinite(normSquared) && normSquared >= 1.0E-8D && normSquared <= 1.0E8D;
    }
}
