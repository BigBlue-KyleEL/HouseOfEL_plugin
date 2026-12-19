package com.houseofel.weapons.engine;

/**
 * Finds a double tap of one movement key (Kyle 2026-12-19: Veil Step without a button): the same key pressed, let go and
 * pressed again within the window. Pressing the opposite key in between starts over, so quick side-to-side strafing is
 * no double tap. Pure, so it can be unit tested. Bit order: forward, back, left, right.
 */
public final class DoubleTap {
    public static final int FORWARD = 1, BACK = 2, LEFT = 4, RIGHT = 8;

    private final long[] pressed = new long[4];
    private int held;

    /** Packs the four movement keys. */
    public static int keys(boolean forward, boolean back, boolean left, boolean right) {
        return (forward ? FORWARD : 0) | (back ? BACK : 0) | (left ? LEFT : 0) | (right ? RIGHT : 0);
    }

    /** The keys held now. @return the double-tapped key, or 0. */
    public int update(int keys, long now, long windowMs) {
        int down = keys & ~held, hit = 0;
        held = keys;
        for (int i = 0; i < 4; i++) {
            if ((down & 1 << i) == 0) continue;
            if (hit == 0 && pressed[i] > 0 && now - pressed[i] <= windowMs) {
                hit = 1 << i;
                pressed[i] = 0;   // a third tap doesn't pair with the second
            } else pressed[i] = now;
            pressed[i ^ 1] = 0;   // the opposite key
        }
        return hit;
    }

    public int held() {
        return held;
    }
}
