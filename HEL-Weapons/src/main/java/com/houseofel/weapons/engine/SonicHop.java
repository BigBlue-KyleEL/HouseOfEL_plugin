package com.houseofel.weapons.engine;

/** Which hop, which burst and which tail belong to how fast he is (film 4). Pure. */
public final class SonicHop {
    /** Landings behind him from which the leaps begin, and the flat-out ones; the cap is reached at the 11th landing. */
    public static final int LEAPS = 3, ARROW = 10;
    /** How long a piece of the tail stays: slow, fast, flat out (fx_sonic.py LEVEL). */
    public static final int[] TAIL_TICKS = {5, 8, 12};
    /** Radius in blocks at which the three landings were drawn (fx_sonic.py: landings 4, 7 and 11). */
    private static final double[] DRAWN = {2 + 5.8 * .26 / 1.17, 2 + 5.8 * .65 / 1.17, 7.8};

    /** One of the three drawings, and how much bigger or smaller it is shown. */
    public record Burst(int size, double scale) {
    }

    private SonicHop() {
    }

    /** The hop that starts after this many landings. */
    public static LeekClip clip(int landings, boolean left) {
        if (landings > ARROW + 1 && (landings - ARROW - 2) % 3 == 0) return LeekClip.SONIC_FLIP;
        if (landings >= ARROW) return left ? LeekClip.SONIC_HOP3_L : LeekClip.SONIC_HOP3_R;
        if (landings >= LEAPS) return left ? LeekClip.SONIC_HOP2_L : LeekClip.SONIC_HOP2_R;
        return left ? LeekClip.SONIC_HOP1_L : LeekClip.SONIC_HOP1_R;
    }

    public static Burst burst(double k, double radius) {
        int i = k < .4 ? 0 : k < .72 ? 1 : 2;
        return new Burst(i + 1, radius / DRAWN[i]);
    }

    public static int tail(double k) {
        return k < .34 ? 0 : k < .78 ? 1 : 2;
    }
}
