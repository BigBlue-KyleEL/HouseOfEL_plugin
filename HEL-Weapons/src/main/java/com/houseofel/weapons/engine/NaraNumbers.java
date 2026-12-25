package com.houseofel.weapons.engine;

/**
 * The one whole number an effect of the Sunset Bubbler V2 gets from the server (q.variant on Bedrock), put together. What each digit
 * means is written at the rigs in tools/weapons/narashi_v2/fx.py.
 */
public final class NaraNumbers {
    private NaraNumbers() {
    }

    /** Effects that point somewhere: Minecraft's pitch, + = down. */
    public static int aim(double pitch) {
        return (int) Math.round((Math.clamp(pitch, -90, 90) + 90) * 5) * 1000;
    }

    public static int big(double across, int inside, int feeds, boolean launched) {
        return Math.clamp((int) Math.round(across * 100), 1, 999) + Math.clamp(inside, 0, 8) * 1000 + Math.floorMod(feeds, 10) * 10000 + (launched ? 100000 : 0);
    }

    public static int shield(int pieces, int events, int what, int from) {
        return Math.clamp(pieces, 1, 14) + Math.floorMod(events, 100) * 100 + what * 10000 + Math.floorMod(from, 36) * 100000;
    }

    /** {@code tall}: how tall for its width, 1 = like a zombie. */
    public static int soap(int level, boolean swells, double tall) {
        return Math.clamp(level, 1, 3) + (swells ? 10 : 0) + 100 * Math.clamp((int) Math.round(tall * 100), 10, 900);
    }
}
