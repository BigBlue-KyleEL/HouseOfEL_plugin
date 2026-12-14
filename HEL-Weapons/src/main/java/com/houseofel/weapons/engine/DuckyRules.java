package com.houseofel.weapons.engine;

/** ducky's Electric Angel's Blessing: pure rules (kit 2026-10-11/12; numbers 39-flavoured on purpose). */
public final class DuckyRules {
    private DuckyRules() {
    }

    // ------------------------------------------------------------------ Return to 39 s Ago ("3.9 per day")

    /**
     * Health he comes back with on today's {@code used}-th return (0-based), or -1 when none is left: returns 1-3 are
     * full (his saved health), the 4th (the ".9") gives 90% of it, then nothing until the next real-life day.
     */
    public static double returnHealth(int used, double saved, int fullReturns, double lastShare) {
        if (used < fullReturns) return saved;
        if (used == fullReturns) return saved * lastShare;
        return -1;
    }

    /** "2.9 left today" style text: full returns left + the 0.9 one. */
    public static String left(int used, int fullReturns) {
        double left = Math.max(0, fullReturns - used) + (used <= fullReturns ? 0.9 : 0);
        return String.format(java.util.Locale.ROOT, "%.1f", left);
    }

    // ------------------------------------------------------------------ 0.39 m/s^2 speed ramp

    /** Speed bonus after {@code landings} chained sprint-jump landings: +step from the 3rd, capped. */
    public static double speedBonus(int landings, double step, double cap) {
        if (landings < 3) return 0;
        return Math.min(cap, (landings - 2) * step);
    }

    /** Sparkly Molotov size for a bonus: {radius, damage}, from a small fizz to the big boom at the cap. */
    public static double[] molotov(double bonus, double cap, double minR, double maxR, double minDmg, double maxDmg) {
        double t = cap <= 0 ? 0 : Math.max(0, Math.min(1, bonus / cap));
        return new double[]{minR + (maxR - minR) * t, minDmg + (maxDmg - minDmg) * t};
    }

    // ------------------------------------------------------------------ All Might Chop + Three Nines

    /** The Chop's damage: every point taken in the stance (no base damage), capped. */
    public static double chopDamage(double taken, double cap) {
        return Math.max(0, Math.min(taken, cap));
    }

    /**
     * Note Bullet pitches (Kyle 2026-12-14: "a random spread of pitches in her range"): semitones from F#4 (note-block
     * pitch 1.0) on the A major pentatonic, A3 .. F#5 - about Miku's singing range, within the note block's 0.5..2.0,
     * and any two of them sound fine together.
     */
    public static final int[] MIKU_SEMITONES = {-9, -7, -5, -2, 0, 3, 5, 7, 10, 12};

    /** The pitch for random number {@code r} (any non-negative int). */
    public static float mikuPitch(int r) {
        int s = MIKU_SEMITONES[Math.floorMod(r, MIKU_SEMITONES.length)];
        return (float) Math.pow(2, s / 12.0);
    }
}
