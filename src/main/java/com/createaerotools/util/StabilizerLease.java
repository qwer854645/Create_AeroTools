package com.createaerotools.util;

/** Power grace is replenished only after sustained recovery, not brief power pulses. */
public final class StabilizerLease {
    public static final int GRACE_TICKS = 40;
    private int remaining;
    private int recovery;
    public StabilizerLease(int remaining) { this.remaining = Math.clamp(remaining, 0, GRACE_TICKS); }
    public boolean tick(boolean powered) {
        if (remaining == 0) return false;
        if (powered) {
            recovery = Math.min(GRACE_TICKS, recovery + 1);
            if (recovery >= GRACE_TICKS) remaining = GRACE_TICKS;
        } else {
            recovery = 0;
            remaining--;
        }
        return remaining > 0;
    }
    public int remaining() { return remaining; }
}
