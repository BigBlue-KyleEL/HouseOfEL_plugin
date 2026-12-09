package com.houseofel.weapons.engine;

/**
 * Bedrock skill buttons through a reserved hotbar slot (Kyle 2026-11-06, PREVIEW): the pack draws a button that selects
 * hotbar slot N; the plugin cancels that switch so the scythe stays in her hand, and treats it as a skill press. Tapping
 * the real slot N does exactly the same, so the skill still works if the drawn button ever breaks.
 * <p>
 * Slots here are as the player sees them (1-9); Bukkit's held-item slots are 0-8.
 */
public final class SkillSlot {
    private SkillSlot() {
    }

    /** Bukkit's 0-based hotbar index for a player-facing slot (1-9); -1 when out of range. */
    public static int toIndex(int playerSlot) {
        return playerSlot >= 1 && playerSlot <= 9 ? playerSlot - 1 : -1;
    }

    /**
     * Is this hotbar switch a skill press?
     *
     * @param enabled            skill-bar.preview
     * @param bedrock            the player is on Bedrock (Java players are never affected)
     * @param scytheInHand       the item in the slot she is switching FROM is the scythe
     * @param fromIndex          Bukkit's previous slot (0-8)
     * @param toIndex            Bukkit's new slot (0-8)
     * @param reservedPlayerSlot the reserved slot as the player sees it (1-9)
     */
    public static boolean isPress(boolean enabled, boolean bedrock, boolean scytheInHand, int fromIndex, int toIndex,
                                  int reservedPlayerSlot) {
        int reserved = toIndex(reservedPlayerSlot);
        if (!enabled || !bedrock || !scytheInHand || reserved < 0) return false;
        if (fromIndex == reserved) return false;   // the scythe itself sits in the reserved slot: leave it alone
        return toIndex == reserved;
    }

    /**
     * Where to move the scythe when it sits in a reserved slot (Kyle 2026-11-21 / 12-09: slots 7, 8 and 9 belong to the
     * skill buttons): the first EMPTY hotbar slot that isn't reserved; if there is none (slots 1-6 all full), the last
     * slot that isn't reserved, whose item is then swapped into the reserved slot, so nothing is ever dropped or lost.
     *
     * @param empty    for each Bukkit hotbar index 0-8, whether it is empty
     * @param reserved reserved Bukkit indices (0-8)
     * @return the Bukkit index to move the scythe to, or -1 when every slot is reserved
     */
    public static int relocateTarget(boolean[] empty, java.util.Set<Integer> reserved) {
        for (int i = 0; i < 9; i++) {
            if (!reserved.contains(i) && i < empty.length && empty[i]) return i;
        }
        for (int i = 8; i >= 0; i--) {
            if (!reserved.contains(i)) return i;
        }
        return -1;
    }

    /**
     * One tap counts once: presses closer than {@code debounceMs} to the last COUNTED press are the same tap (the
     * switch is still cancelled). Remembers when the last counted press was, for the log.
     */
    public static final class Debounce {
        private static final long NEVER = Long.MIN_VALUE / 4;
        private long last = NEVER;

        /** @return ms since the previous counted press (or -1 for the first), or {@code null} when it is the same tap */
        public Long accept(long now, long debounceMs) {
            if (now - last < debounceMs) return null;
            long since = last == NEVER ? -1 : now - last;
            last = now;
            return since;
        }
    }
}
