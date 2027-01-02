package com.houseofel.weapons.engine;

/**
 * ducky's Shift stance (Kyle + ducky 2027-01-02): down, staying down, up again. Only which clip he is in: crouching itself is the
 * game's and works as it always does. Our client mod has the same rules for its own side (weapons/LeekV2.java).
 */
public final class LeekLow {
    public enum At {UP, IN, LOW, OUT}

    /** A short tap on Shift: no way back up from here, he has hardly gone down. */
    private static final int TAP = 5;
    /** Already walking: his feet take over after so long. */
    private static final int STEP = 4;

    private At at = At.UP;
    private int t;

    /** One tick. {@code low}: he crouches and the stance fits. @return its clip, null = he carries the leek as ever */
    public LeekClip tick(boolean aura, boolean low, boolean moving) {
        t++;
        switch (at) {
            case UP -> {
                if (low) go(At.IN);
            }
            case IN -> {
                if (!low) go(t >= TAP && !moving ? At.OUT : At.UP);
                else if (t >= (moving ? STEP : LeekClip.LEEK_ST_IN.ticks)) go(At.LOW);
            }
            case LOW -> {
                if (!low) go(moving ? At.UP : At.OUT);
            }
            case OUT -> {
                if (low) go(At.IN);
                else if (moving || t >= LeekClip.LEEK_ST_OUT.ticks) go(At.UP);
            }
        }
        return switch (at) {
            case UP -> null;
            case IN -> aura ? LeekClip.AURA_ST_IN : LeekClip.LEEK_ST_IN;
            case LOW -> moving ? aura ? LeekClip.AURA_ST_WALK : LeekClip.LEEK_ST_WALK : aura ? LeekClip.AURA_ST : LeekClip.LEEK_ST;
            case OUT -> aura ? LeekClip.AURA_ST_OUT : LeekClip.LEEK_ST_OUT;
        };
    }

    /** A skill has his body: when it is over he is already down, or stands. */
    public void skip(boolean low) {
        at = low ? At.LOW : At.UP;
        t = 0;
    }

    public At at() {
        return at;
    }

    private void go(At to) {
        at = to;
        t = 0;
    }
}
