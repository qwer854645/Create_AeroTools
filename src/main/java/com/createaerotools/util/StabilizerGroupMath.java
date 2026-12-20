package com.createaerotools.util;

public final class StabilizerGroupMath {
    private StabilizerGroupMath() {}
    public static double radius(double sum, int members, double cap) {
        return members > 1 ? Math.min(cap, sum * 1.5) : sum;
    }
    public static double stress(double radius, int members, double perRange) {
        return Math.max(0, radius) * Math.max(0, perRange) / Math.max(1, members);
    }
}
