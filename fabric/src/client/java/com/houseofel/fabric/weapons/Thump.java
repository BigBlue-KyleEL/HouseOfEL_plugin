package com.houseofel.fabric.weapons;

/** Something very heavy hit the ground nearby (server: houseofel:weapon op 7): the camera drops and settles, ~0.4 s; over 100% (Kraken's Maw) harder and up to a second long. */
public final class Thump {
    private static final float SECONDS = 0.42f;
    private static long start;
    private static float strength;

    private Thump() {
    }

    public static void kick(int percent) {
        float s = Math.max(0, Math.min(127, percent)) / 100f;
        if (now() < seconds() && s < strength) return;       // a bigger one is still going
        strength = s;
        start = System.nanoTime();
    }

    private static float seconds() {
        return strength <= 1 ? SECONDS : SECONDS + (strength - 1) * 2.2f;
    }

    private static float now() {
        return start == 0 ? 9 : (System.nanoTime() - start) / 1e9f;
    }

    /** {up, sideways} camera offset in blocks, or null when still. */
    public static float[] offset() {
        float t = now();
        if (t >= seconds()) return null;
        float fade = 1 - t / seconds();
        fade *= fade;
        if (strength > 1) return new float[]{-0.42f * fade * (float) Math.cos(t * 38), 0.2f * fade * (float) Math.sin(t * 47)};
        return new float[]{-0.16f * strength * fade * (float) Math.cos(t * 42), 0.05f * strength * fade * (float) Math.sin(t * 55)};
    }
}
