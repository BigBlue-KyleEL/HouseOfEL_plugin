package com.houseofel.weapons.engine;

/**
 * Turns raw arm-swing reports into attack clicks.
 * <ul>
 *   <li>A Bedrock tap or hold can report the same press twice (a hold fires both click types - the same quirk the
 *       Helper NPC region selection debounces), so swings closer than {@code dedupeMs} to the last accepted one are the
 *       same click.</li>
 *   <li>A swing right after a use/right-click (long-press on Bedrock) is that use's arm swing, not an attack.</li>
 * </ul>
 */
public final class ClickDebouncer {
    private static final long NEVER = Long.MIN_VALUE / 4;
    private long lastSwing = NEVER;
    private long lastUse = NEVER;

    public boolean acceptSwing(long now, long dedupeMs, long ignoreAfterUseMs) {
        if (now - lastUse < ignoreAfterUseMs) return false;
        if (now - lastSwing < dedupeMs) return false;
        lastSwing = now;
        return true;
    }

    public void noteUse(long now) {
        lastUse = now;
    }
}
