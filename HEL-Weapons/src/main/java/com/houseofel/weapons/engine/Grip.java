package com.houseofel.weapons.engine;

/**
 * A right button that was already down when Return to 39 s Ago put him back (ducky 2027-01-01): he held it for the Chop, so in
 * Leek Mode it must not fire. It counts for nothing until he has let go of it once. One per return, asked every tick.
 */
public final class Grip {
    /** Without his hand up for this long he has let go, even if nobody told us (another world, another slot). */
    public static final int LOST = 20;
    /** Touch: the game may let go and press again by itself when the item in his hand changes; that is still the same finger. */
    public static final int AGAIN = 5;

    private final boolean touch;
    private int down;
    private boolean let, over;

    public Grip(boolean touch) {
        this.touch = touch;
    }

    /** The game says he has let go. */
    public void released() {
        if (!touch || let) over = true;
        let = true;
        down = 0;
    }

    /** One tick; {@code raised}: he is using what he holds. @return true = the button is his again. */
    public boolean tick(boolean raised) {
        if (over) return true;
        down = raised ? 0 : down + 1;
        return down >= (let ? AGAIN : LOST);
    }
}
