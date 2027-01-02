package com.houseofel.fabric.weapons;

/**
 * ducky's Shift stance, for whoever is in view (0.5.9): down, staying down, up again. The same rules as the server has for Bedrock
 * (HEL-Weapons, engine/LeekLow). Only a pose: crouching is the game's.
 */
final class LeekLow {
    /** A short tap on Shift: no way back up from here. Already walking: his feet take over after STEP. IN, OUT: the two clips. */
    private static final int TAP = 5, STEP = 4, IN = 10, OUT = 11;

    private enum At {UP, IN, LOW, OUT}

    private At at = At.UP;
    private int t;

    /** One tick. @return the end of the clip's name ("st", "st_walk" ...), null = he carries it as ever */
    String tick(boolean low, boolean moving) {
        t++;
        switch (at) {
            case UP -> {
                if (low) go(At.IN);
            }
            case IN -> {
                if (!low) go(t >= TAP && !moving ? At.OUT : At.UP);
                else if (t >= (moving ? STEP : IN)) go(At.LOW);
            }
            case LOW -> {
                if (!low) go(moving ? At.UP : At.OUT);
            }
            case OUT -> {
                if (low) go(At.IN);
                else if (moving || t >= OUT) go(At.UP);
            }
        }
        return switch (at) {
            case UP -> null;
            case IN -> "st_in";
            case LOW -> moving ? "st_walk" : "st";
            case OUT -> "st_out";
        };
    }

    /** A skill has his body: when it is over he is already down, or stands. */
    void skip(boolean low) {
        at = low ? At.LOW : At.UP;
        t = 0;
    }

    private void go(At to) {
        at = to;
        t = 0;
    }
}
