package com.houseofel.core.flymining;

import org.bukkit.GameMode;

/**
 * When a Bedrock player flying in survival should get the mining-speed boost, and how big it is. Pure logic, so it is
 * unit-tested without a server.
 *
 * <p>Why (verified 2026-12-06 against the jars, not assumed):
 * <ul>
 *   <li>Paper 26.3 {@code Player#getDestroySpeed}: multiplies by the {@code minecraft:block_break_speed} attribute,
 *       then divides by 5 when {@code !onGround()} — flying included, no exemption.</li>
 *   <li>Geyser b1302 {@code BlockBreakHandler} judges Bedrock breaks with {@code BlockUtils.getPlayerDestroySpeed},
 *       the same formula (block_break_speed, then /5 when not on ground). Geyser maps block_break_speed to no Bedrock
 *       attribute, so the Bedrock client never sees it.</li>
 *   <li>The Bedrock client itself has no airborne penalty in survival flight, so it finishes about 5x early and the
 *       break is rejected (GeyserMC/Geyser#3084).</li>
 * </ul>
 * A x5 modifier on block_break_speed cancels the /5 on both Paper and Geyser, so both agree with the client again.
 */
public final class FlyMiningPolicy {

    public static final double DEFAULT_MULTIPLIER = 5.0;

    private FlyMiningPolicy() {
    }

    /** Only Bedrock players, only in survival/adventure, only while actually flying. */
    public static boolean wants(boolean enabled, boolean bedrock, GameMode mode, boolean flying) {
        return enabled && bedrock && flying && (mode == GameMode.SURVIVAL || mode == GameMode.ADVENTURE);
    }

    /** MULTIPLY_SCALAR_1 amount for a total multiplier: x5 = +4.0. A multiplier below 1 falls back to the default. */
    public static double amountFor(double multiplier) {
        if (Double.isNaN(multiplier) || Double.isInfinite(multiplier) || multiplier < 1.0) {
            multiplier = DEFAULT_MULTIPLIER;
        }
        return multiplier - 1.0;
    }

    /** What the modifier on one player looks like right now; implemented over the real attribute in the service. */
    public interface Target {
        /** The current modifier amount, or null when the player has none. */
        Double currentAmount();

        void add(double amount);

        void remove();
    }

    /** Makes the player's modifier match what's wanted: added, replaced (amount changed), removed or left alone. */
    public static void reconcile(Target target, boolean want, double amount) {
        Double current = target.currentAmount();
        if (!want) {
            if (current != null) target.remove();
            return;
        }
        if (current != null && current == amount) return;
        if (current != null) target.remove();
        target.add(amount);
    }
}
