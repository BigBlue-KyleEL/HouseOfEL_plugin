package com.houseofel.weaponsext;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * One drawing order from HEL-Weapons, read from its WeaponFxEvent (a map of plain JDK values; the two jars share no
 * classes). Unknown or malformed orders parse to null and are ignored.
 */
sealed interface FxMessage {
    record Carrier(UUID uuid, String entity) implements FxMessage {}

    record CarrierEnd(UUID uuid) implements FxMessage {}

    record Animate(UUID target, String animation, String controller, String stop, float blend) implements FxMessage {}

    /** viewer null = every Bedrock player in range; else only that player (e.g. first-person dash streaks). */
    record Particle(UUID world, double x, double y, double z, String id, double range, UUID viewer) implements FxMessage {}

    /** A camera shake on one Bedrock player's screen (Veil Step's first-person kick). */
    record Shake(UUID target, float intensity, float seconds, boolean rotational) implements FxMessage {}

    /** A hidden "tip" text to one player, read by the pack's HUD (the Umbra bar). */
    record Hud(UUID target, String text) implements FxMessage {}

    /** The hurt flash on a player, for every Bedrock client that sees them. */
    record Hurt(UUID target) implements FxMessage {}

    /** Custom entities the pack defines (Bedrock pack HEL-Weapons.mcpack, tools/weapons/port_spike_packs.py). */
    List<String> ENTITIES = List.of(
            "hel_weapons:slash_1", "hel_weapons:slash_1e", "hel_weapons:slash_2", "hel_weapons:slash_2e",
            "hel_weapons:slash_3", "hel_weapons:slash_3e", "hel_weapons:smear_1", "hel_weapons:smear_1e",
            "hel_weapons:smear_2", "hel_weapons:smear_2e", "hel_weapons:smear_3", "hel_weapons:smear_3e",
            // Pact link marker (pack 1.0.9): 1..6 orbiting void cubes, Normal and Eclipse
            "hel_weapons:pact_link_1", "hel_weapons:pact_link_1e", "hel_weapons:pact_link_2", "hel_weapons:pact_link_2e",
            "hel_weapons:pact_link_3", "hel_weapons:pact_link_3e", "hel_weapons:pact_link_4", "hel_weapons:pact_link_4e",
            "hel_weapons:pact_link_5", "hel_weapons:pact_link_5e", "hel_weapons:pact_link_6", "hel_weapons:pact_link_6e");

    static FxMessage parse(Map<String, Object> m) {
        if (m == null || !(m.get("type") instanceof String type)) return null;
        try {
            return switch (type) {
                case "carrier" -> ENTITIES.contains(str(m, "entity"))
                        ? new Carrier((UUID) m.get("uuid"), str(m, "entity")) : null;
                case "carrier_end" -> new CarrierEnd((UUID) m.get("uuid"));
                case "animate" -> new Animate((UUID) m.get("target"), str(m, "animation"), str(m, "controller"),
                        str(m, "stop"), ((Number) m.getOrDefault("blend", 0.15f)).floatValue());
                case "hurt" -> m.get("target") instanceof UUID t ? new Hurt(t) : null;
                case "hud" -> new Hud((UUID) m.get("target"), str(m, "text"));
                case "particle" -> new Particle((UUID) m.get("world"), num(m, "x"), num(m, "y"), num(m, "z"),
                        str(m, "id"), num(m, "range"), m.get("viewer") instanceof UUID v ? v : null);
                case "shake" -> new Shake((UUID) m.get("target"), (float) num(m, "intensity"), (float) num(m, "seconds"),
                        Boolean.TRUE.equals(m.get("rotational")));
                default -> null;
            };
        } catch (ClassCastException | NullPointerException e) {
            return null;
        }
    }

    private static String str(Map<String, Object> m, String k) {
        Object v = m.get(k);
        if (!(v instanceof String s)) throw new NullPointerException(k);
        return s;
    }

    private static double num(Map<String, Object> m, String k) {
        return ((Number) m.get(k)).doubleValue();
    }
}
