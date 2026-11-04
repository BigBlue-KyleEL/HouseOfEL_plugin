package com.houseofel.weapons.engine;

/**
 * One player's swing queue and combo step (ported from the spike's Reaping Arc).
 * <ul>
 *   <li>A click when no swing is running starts one now.</li>
 *   <li>A click during a swing queues ONE more swing that starts when the running one ends; further clicks are dropped.</li>
 *   <li>The combo advances 1 -> 2 -> 1 ... while each swing starts within {@code comboResetMs} of the previous swing's
 *       END (so "back to hit 1 after 1.5 s idle"); a queued swing always continues the combo.</li>
 * </ul>
 */
public final class SwingClock {
    private static final long NEVER = Long.MIN_VALUE / 4;

    public record Swing(long startMs, int step, long endMs) {
        /** Ticks from {@code now} until this swing starts (0 when it starts now). */
        public long ticksUntilStart(long now) {
            return Math.max(0, Math.round((startMs - now) / 50.0));
        }
    }

    private long busyUntil = NEVER;
    private long lastStart = NEVER;
    private int lastStep;

    /** @return the swing this click starts or queues, or null when it is dropped (a swing is already queued). */
    public Swing click(long now, long swingLengthMs, long comboResetMs, int comboLength) {
        long start;
        if (now >= busyUntil) {
            start = now;
        } else if (now >= lastStart) {
            start = busyUntil;
        } else {
            return null;
        }
        long idle = start - busyUntil;
        int step = lastStep > 0 && idle <= comboResetMs ? lastStep % Math.max(1, comboLength) + 1 : 1;
        lastStep = step;
        lastStart = start;
        busyUntil = start + swingLengthMs;
        return new Swing(start, step, busyUntil);
    }

    /** True while a swing is running or queued at {@code now}. */
    public boolean busy(long now) {
        return now < busyUntil;
    }

    /** Time the last started/queued swing began. */
    public long lastStart() {
        return lastStart;
    }

    public void reset() {
        busyUntil = NEVER;
        lastStart = NEVER;
        lastStep = 0;
    }
}
