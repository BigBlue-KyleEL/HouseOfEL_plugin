package com.houseofel.weaponsext;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * One drawing order from HEL-Weapons, read from its WeaponFxEvent (a map of plain JDK values; the two jars share no
 * classes). Unknown or malformed orders parse to null and are ignored.
 */
sealed interface FxMessage {
    /** scale: the drawn entity's size (1 = as modelled), e.g. Cleaving Crescent's flying ribbon at half size. */
    record Carrier(UUID uuid, String entity, float scale, int variant) implements FxMessage {
        Carrier(UUID uuid, String entity) {
            this(uuid, entity, 1f, 0);
        }
    }

    /** A drawn entity's number (q.variant), which its formulas read: phase, pitch and length of a chain (scythe V2). */
    record Variant(UUID uuid, int value) implements FxMessage {}

    /** A harmless number on a player (q.mark_variant): the skill that runs, for the scythe in their hand. */
    record Mark(UUID target, int value) implements FxMessage {}

    /** Hold a player where they stand (camera free); lets go by itself after {@code seconds} whatever happens. */
    record Hold(UUID target, boolean on, float seconds) implements FxMessage {}

    /** One of our fogs on a player's screen, instead of the one before; "" = none. */
    record Fog(UUID target, String id) implements FxMessage {}

    /** A colour over the whole screen: seconds to come, stay and go. */
    record Fade(UUID target, int rgb, float in, float hold, float out) implements FxMessage {}

    /** Whether the OTHER Bedrock players see this player sneak (Twin Rifts is cut standing up). */
    record ShowSneak(UUID target, boolean on) implements FxMessage {}

    record CarrierEnd(UUID uuid) implements FxMessage {}

    record Animate(UUID target, String animation, String controller, String stop, float blend) implements FxMessage {}

    /**
     * viewer null = every Bedrock player in range; else only that player (e.g. first-person dash streaks). vars: Molang
     * variables for the emitter ({@code variable.<name>}), e.g. a segment's direction and length (Reaper's Hook chain,
     * 2026-11-22); empty = none. except: a player who must NOT get it (Narashi's shield bubble around a player is
     * drawn for everyone but that player, whose camera sits inside it; 2026-12-11); null = nobody excluded.
     */
    record Particle(UUID world, double x, double y, double z, String id, double range, UUID viewer,
                    Map<String, Double> vars, UUID except) implements FxMessage {
        Particle(UUID world, double x, double y, double z, String id, double range, UUID viewer) {
            this(world, x, y, z, id, range, viewer, Map.of(), null);
        }

        Particle(UUID world, double x, double y, double z, String id, double range, UUID viewer, Map<String, Double> vars) {
            this(world, x, y, z, id, range, viewer, vars, null);
        }
    }

    /**
     * The SpawnParticleEffect packet's Molang variables JSON for {@code vars}, or null when there are none:
     * {@code [{"name":"variable.dx","value":{"type":"float","value":0.5}}, ...]}. Names are plain identifiers only.
     */
    static String molangJson(Map<String, Double> vars) {
        if (vars == null || vars.isEmpty()) return null;
        StringBuilder b = new StringBuilder("[");
        for (var e : new java.util.TreeMap<>(vars).entrySet()) {
            if (!e.getKey().matches("[a-z_][a-z0-9_]*") || e.getValue() == null || !Double.isFinite(e.getValue())) continue;
            if (b.length() > 1) b.append(',');
            b.append("{\"name\":\"variable.").append(e.getKey()).append("\",\"value\":{\"type\":\"float\",\"value\":")
                    .append((float) e.getValue().doubleValue()).append("}}");
        }
        return b.length() > 1 ? b.append(']').toString() : null;
    }

    /** A camera shake on one Bedrock player's screen (Veil Step's first-person kick). */
    record Shake(UUID target, float intensity, float seconds, boolean rotational) implements FxMessage {}

    /** A hidden "tip" text to one player, read by the pack's HUD (the Umbra bar). */
    /** A skill's cooldown on the player's own screen, as a potion effect's icon (a Geyser EffectType name); 0 ticks = take it away. */
    record Effect(UUID target, String effect, int ticks) implements FxMessage {
    }

    /**
     * Take a Bedrock player out of crouching (the ride bubble). {@code lock}: also lock crouching and leaving the seat until
     * the message comes again without it, because a crouched client keeps asking to leave.
     */
    record Unsneak(UUID target, boolean lock) implements FxMessage {}

    record Hud(UUID target, String text) implements FxMessage {}

    /** The hurt flash on a player, for every Bedrock client that sees them. */
    record Hurt(UUID target) implements FxMessage {}

    /** Custom entities the pack defines (Bedrock pack HEL-Weapons.mcpack, tools/weapons/port_spike_packs.py, which checks this list). */
    List<String> ENTITIES = Stream.concat(Stream.concat(ScytheEntities.ALL.stream(), NaraEntities.ALL.stream()), Stream.of(
            // Pact link marker (pack 1.0.9): 1..6 orbiting void cubes, Normal and Eclipse
            "hel_weapons:pact_link_1", "hel_weapons:pact_link_1e", "hel_weapons:pact_link_2", "hel_weapons:pact_link_2e",
            "hel_weapons:pact_link_3", "hel_weapons:pact_link_3e", "hel_weapons:pact_link_4", "hel_weapons:pact_link_4e",
            "hel_weapons:pact_link_5", "hel_weapons:pact_link_5e", "hel_weapons:pact_link_6", "hel_weapons:pact_link_6e",
            // Narashi's purple Big Bubble: 3D gold cubes orbiting it (pack 1.0.25)
            "hel_weapons:gold_dust",
            // Narashi round 2 (pack 1.0.29): 3D pixel bubbles, small and big, normal / Sunset Shimmer / gold
            "hel_weapons:bubble3d_n", "hel_weapons:bubble3d_s", "hel_weapons:bubble3d_g", "hel_weapons:bubble3d_w",
            "hel_weapons:orb3d_n", "hel_weapons:orb3d_s", "hel_weapons:orb3d_g",
            // miriyoku round 2/3 (pack 1.0.31): Veil Step zigzag void bolts (6 shapes)
            "hel_weapons:void_bolt_0", "hel_weapons:void_bolt_1", "hel_weapons:void_bolt_2", "hel_weapons:void_bolt_3",
            "hel_weapons:void_bolt_4", "hel_weapons:void_bolt_5", "hel_weapons:void_bolt_0_e", "hel_weapons:void_bolt_1_e",
            "hel_weapons:void_bolt_2_e", "hel_weapons:void_bolt_3_e", "hel_weapons:void_bolt_4_e", "hel_weapons:void_bolt_5_e",
            // ducky round 2 (pack 1.0.33): Aura Mode aura + electric teal bolts
            "hel_weapons:ducky_aura", "hel_weapons:ducky_bolt_0", "hel_weapons:ducky_bolt_1", "hel_weapons:ducky_bolt_2",
            "hel_weapons:ducky_bolt_3", "hel_weapons:ducky_bolt_4", "hel_weapons:ducky_bolt_5",
            // Hadal Knell thrown (flying / stuck / lying), ducky's giant Chop leek (pack 1.0.35)
            "hel_weapons:anchor3d_lie",
            "hel_weapons:leek_rise", "hel_weapons:leek_slam",
            // Hadal Knell round 2 (pack 1.0.37): thrown anchor by pitch, 3D chain by pitch + loop, Breakwater dome
            "hel_weapons:anchor3d_p0", "hel_weapons:anchor3d_p1", "hel_weapons:anchor3d_p2", "hel_weapons:anchor3d_p3",
            "hel_weapons:anchor3d_p4", "hel_weapons:anchor3d_p5", "hel_weapons:anchor3d_p6",
            "hel_weapons:chain3d_0", "hel_weapons:chain3d_1", "hel_weapons:chain3d_2", "hel_weapons:chain3d_3",
            "hel_weapons:chain3d_4", "hel_weapons:chain3d_5", "hel_weapons:chain3d_6", "hel_weapons:chain3d_ring",
            "hel_weapons:breakwater3d", "hel_weapons:leviathan3d",
            // KyutiCorgi's wind staff (pack 1.0.34): 3D wind cubes (Whirl, Eye of the Storm's tornado), Pinwheel Post
            "hel_weapons:wind_cubes", "hel_weapons:pinwheel",
            // Kraken's Maw tentacles + swirl, Eclipse Form's souls + void ring (pack 1.0.46)
            "hel_weapons:kraken_0", "hel_weapons:kraken_1", "hel_weapons:kraken_2", "hel_weapons:kraken_3",
            "hel_weapons:kraken_4", "hel_weapons:kraken_5", "hel_weapons:maw_swirl", "hel_weapons:soul", "hel_weapons:eclipse_ring",
            // ghost Ship's Bell, Bubble Lift light lines, Big Bubble ground waves (pack 1.0.47)
            "hel_weapons:ship_bell", "hel_weapons:lift_line", "hel_weapons:ground_wave",
            // ring of breaking waves (pack 1.0.49)
            "hel_weapons:wave_ring", "hel_weapons:wave_ring_big",
            // Kraken's Maw goo: the heap, and an arm for each distance (blocks) a mob is caught at (pack 1.0.52)
            "hel_weapons:goo_heart", "hel_weapons:goo_arm_2", "hel_weapons:goo_arm_3", "hel_weapons:goo_arm_4", "hel_weapons:goo_arm_5",
            "hel_weapons:goo_arm_6", "hel_weapons:goo_arm_7", "hel_weapons:goo_arm_8", "hel_weapons:goo_arm_9", "hel_weapons:goo_arm_10",
            // the Maw twice as wide: longer arms, outer tentacles, inner whirl (pack 1.0.53)
            "hel_weapons:goo_arm_11", "hel_weapons:goo_arm_12", "hel_weapons:goo_arm_13", "hel_weapons:goo_arm_14", "hel_weapons:goo_arm_15",
            "hel_weapons:goo_arm_16", "hel_weapons:goo_arm_17", "hel_weapons:goo_arm_18", "hel_weapons:goo_arm_19", "hel_weapons:goo_arm_20",
            "hel_weapons:kraken_6", "hel_weapons:kraken_7",
            "hel_weapons:maw_core",
            // Narashi's ride bubble: the seat itself (pack 1.0.55)
            "hel_weapons:ride_bubble")).toList();

    static FxMessage parse(Map<String, Object> m) {
        if (m == null || !(m.get("type") instanceof String type)) return null;
        try {
            return switch (type) {
                case "carrier" -> ENTITIES.contains(str(m, "entity"))
                        ? new Carrier((UUID) m.get("uuid"), str(m, "entity"), scale(m.get("scale")), m.get("variant") instanceof Number n ? n.intValue() : 0) : null;
                case "variant" -> new Variant((UUID) m.get("uuid"), (int) num(m, "value"));
                case "mark" -> new Mark((UUID) m.get("target"), (int) num(m, "value"));
                case "hold" -> new Hold((UUID) m.get("target"), Boolean.TRUE.equals(m.get("on")), (float) Math.clamp(num(m, "seconds"), 0, 10));
                case "show_sneak" -> new ShowSneak((UUID) m.get("target"), Boolean.TRUE.equals(m.get("on")));
                case "fog" -> new Fog((UUID) m.get("target"), str(m, "id"));
                case "fade" -> new Fade((UUID) m.get("target"), (int) num(m, "rgb"), (float) num(m, "in"), (float) num(m, "hold"), (float) num(m, "out"));
                case "carrier_end" -> new CarrierEnd((UUID) m.get("uuid"));
                case "animate" -> new Animate((UUID) m.get("target"), str(m, "animation"), str(m, "controller"),
                        str(m, "stop"), ((Number) m.getOrDefault("blend", 0.15f)).floatValue());
                case "unsneak" -> m.get("target") instanceof UUID t ? new Unsneak(t, Boolean.TRUE.equals(m.get("lock"))) : null;
                case "hurt" -> m.get("target") instanceof UUID t ? new Hurt(t) : null;
                case "effect" -> new Effect((UUID) m.get("target"), str(m, "effect"), (int) num(m, "ticks"));
                case "hud" -> new Hud((UUID) m.get("target"), str(m, "text"));
                case "particle" -> new Particle((UUID) m.get("world"), num(m, "x"), num(m, "y"), num(m, "z"),
                        str(m, "id"), num(m, "range"), m.get("viewer") instanceof UUID v ? v : null, vars(m.get("vars")),
                        m.get("except") instanceof UUID x ? x : null);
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

    private static Map<String, Double> vars(Object o) {
        if (!(o instanceof Map<?, ?> in)) return Map.of();
        Map<String, Double> out = new java.util.HashMap<>();
        in.forEach((k, v) -> {
            if (k instanceof String s && v instanceof Number n) out.put(s, n.doubleValue());
        });
        return Map.copyOf(out);
    }

    /** A sane drawing scale: 1 when missing or out of 0.05..8. */
    static float scale(Object o) {
        if (!(o instanceof Number n)) return 1f;
        double v = n.doubleValue();
        return Double.isFinite(v) && v >= 0.05 && v <= 8 ? (float) v : 1f;
    }

    private static double num(Map<String, Object> m, String k) {
        return ((Number) m.get(k)).doubleValue();
    }
}
