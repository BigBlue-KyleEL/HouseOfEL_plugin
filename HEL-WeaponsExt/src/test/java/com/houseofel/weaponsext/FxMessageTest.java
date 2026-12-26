package com.houseofel.weaponsext;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** The map shapes HEL-Weapons' WeaponFxEvent sends (see its javadoc) parse into drawing orders. */
class FxMessageTest {
    private final UUID id = UUID.randomUUID();

    @Test
    void carrier() {
        assertEquals(new FxMessage.Carrier(id, "hel_weapons:v2_slash_hit1_e"),
                FxMessage.parse(Map.of("type", "carrier", "uuid", id, "entity", "hel_weapons:v2_slash_hit1_e")));
        assertNull(FxMessage.parse(Map.of("type", "carrier", "uuid", id, "entity", "hel:slash_one_1")),
                "only entities this extension registered");
        assertEquals(new FxMessage.CarrierEnd(id), FxMessage.parse(Map.of("type", "carrier_end", "uuid", id)));
    }

    @Test
    void crescentCarriersAndScale() {
        assertEquals(new FxMessage.Carrier(id, "hel_weapons:v2_crescent_e", 0.5f, 0),
                FxMessage.parse(Map.of("type", "carrier", "uuid", id, "entity", "hel_weapons:v2_crescent_e", "scale", 0.5)));
        assertEquals(new FxMessage.Carrier(id, "hel_weapons:v2_cres_dust_n", 1f, 0),
                FxMessage.parse(Map.of("type", "carrier", "uuid", id, "entity", "hel_weapons:v2_cres_dust_n")));
        assertEquals(1f, FxMessage.scale(Double.NaN));
        assertEquals(1f, FxMessage.scale(0.0));
        assertEquals(1f, FxMessage.scale(50));
        assertEquals(0.3f, FxMessage.scale(0.3f));
    }

    @Test
    void pactLinkCarriers() {
        for (int n = 1; n <= 6; n++) {
            for (String form : new String[]{"", "e"}) {
                String e = "hel_weapons:pact_link_" + n + form;
                assertEquals(new FxMessage.Carrier(id, e), FxMessage.parse(Map.of("type", "carrier", "uuid", id, "entity", e)), e);
            }
        }
        assertNull(FxMessage.parse(Map.of("type", "carrier", "uuid", id, "entity", "hel_weapons:pact_link_7")));
        assertEquals(88 + ScytheEntities.ALL.size() + NaraEntities.ALL.size() + LeekEntities.ALL.size() + KyutiEntities.ALL.size(), FxMessage.ENTITIES.size(), "the shared ones + the scythe's + Narashi's + the leek's + KyutiCorgi's");
        assertEquals(69, ScytheEntities.ALL.size());
        assertEquals(FxMessage.ENTITIES.size(), new java.util.HashSet<>(FxMessage.ENTITIES).size());
    }

    /** What the pack has (written with it) and what may be drawn is the same list. */
    @Test
    void narashisEffects() throws Exception {
        try (var in = getClass().getResourceAsStream("/nara_fx.txt")) {
            var pack = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).lines().map(l -> "hel_weapons:nara_" + l.split(" ")[0]).collect(java.util.stream.Collectors.toSet());
            assertEquals(pack, new java.util.HashSet<>(NaraEntities.ALL));
        }
    }

    @Test
    void kyutisEffects() throws Exception {
        try (var in = getClass().getResourceAsStream("/kyuti_fx.txt")) {
            var pack = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).lines().map(l -> "hel_weapons:kyuti_" + l.split(" ")[0]).collect(java.util.stream.Collectors.toSet());
            assertEquals(pack, new java.util.HashSet<>(KyutiEntities.ALL));
        }
    }

    @Test
    void particleVars() {
        UUID w = UUID.randomUUID();
        var p = (FxMessage.Particle) FxMessage.parse(Map.of("type", "particle", "world", w, "x", 1.0, "y", 2.0, "z", 3.0,
                "id", "hel_weapons:hook_chain", "range", 48.0, "vars", Map.of("dx", 1.0, "len", 2.5)));
        assertEquals(Map.of("dx", 1.0, "len", 2.5), p.vars());
        assertEquals("[{\"name\":\"variable.dx\",\"value\":{\"type\":\"float\",\"value\":1.0}},"
                + "{\"name\":\"variable.len\",\"value\":{\"type\":\"float\",\"value\":2.5}}]", FxMessage.molangJson(p.vars()));
        assertEquals(null, FxMessage.molangJson(Map.of()));
        assertEquals(null, FxMessage.molangJson(Map.of("bad name", 1.0)));
    }

    @org.junit.jupiter.api.Test
    void animateAndParticle() {
        var a = (FxMessage.Animate) FxMessage.parse(Map.of("type", "animate", "target", id,
                "animation", "animation.hel_weapons.tp.swing", "controller", "__runtime_controller", "stop", "0", "blend", 0.15f));
        assertEquals("animation.hel_weapons.tp.swing", a.animation());
        assertEquals(0.15f, a.blend());
        var p = (FxMessage.Particle) FxMessage.parse(Map.of("type", "particle", "world", id, "x", 1.0, "y", 2.0, "z", 3.0,
                "id", "hel_weapons:hit_spark", "range", 48.0));
        assertEquals(2.0, p.y());
        assertEquals("hel_weapons:hit_spark", p.id());
        assertNull(p.viewer(), "no viewer: everyone in range");
        var mine = (FxMessage.Particle) FxMessage.parse(Map.of("type", "particle", "world", id, "x", 1.0, "y", 2.0,
                "z", 3.0, "id", "hel_weapons:veil_streak", "range", 48.0, "viewer", id));
        assertEquals(id, mine.viewer());
        assertNull(mine.except());
        var notMe = (FxMessage.Particle) FxMessage.parse(Map.of("type", "particle", "world", id, "x", 1.0, "y", 2.0,
                "z", 3.0, "id", "hel_weapons:big_n", "range", 48.0, "except", id));
        assertEquals(id, notMe.except(), "shield bubble: everyone but the shielded player");
        assertNull(notMe.viewer());
    }

    @Test
    void goldDustCarrier() {
        var c = (FxMessage.Carrier) FxMessage.parse(Map.of("type", "carrier", "uuid", id, "entity", "hel_weapons:gold_dust",
                "scale", 1.6));
        assertEquals("hel_weapons:gold_dust", c.entity());
        assertEquals(1.6f, c.scale(), 1e-6);
    }

    @Test
    void unsneak() {
        assertEquals(new FxMessage.Unsneak(id, true), FxMessage.parse(Map.of("type", "unsneak", "target", id, "lock", true)));
        assertEquals(new FxMessage.Unsneak(id, false), FxMessage.parse(Map.of("type", "unsneak", "target", id)));
        assertNull(FxMessage.parse(Map.of("type", "unsneak")), "nobody: ignored");
    }

    @Test
    void shake() {
        assertEquals(new FxMessage.Shake(id, 0.1f, 0.2f, false),
                FxMessage.parse(Map.of("type", "shake", "target", id, "intensity", 0.1, "seconds", 0.2)));
        assertEquals(true, ((FxMessage.Shake) FxMessage.parse(Map.of("type", "shake", "target", id, "intensity", 0.1,
                "seconds", 0.2, "rotational", true))).rotational());
        assertNull(FxMessage.parse(Map.of("type", "shake", "target", id)), "no numbers: ignored");
    }

    @Test
    void hud() {
        assertEquals(new FxMessage.Hud(id, "helumbra:vffffheeeeen"),
                FxMessage.parse(Map.of("type", "hud", "target", id, "text", "helumbra:vffffheeeeen")));
        assertNull(FxMessage.parse(Map.of("type", "hud", "target", id)), "no text: ignored");
        assertEquals(new FxMessage.Hurt(id), FxMessage.parse(Map.of("type", "hurt", "target", id)));
        assertNull(FxMessage.parse(Map.of("type", "hurt", "target", "nobody")), "not a UUID: ignored");
    }

    @Test
    void junkIsIgnored() {
        assertNull(FxMessage.parse(null));
        assertNull(FxMessage.parse(Map.of()));
        assertNull(FxMessage.parse(Map.of("type", "explode")));
        assertNull(FxMessage.parse(Map.of("type", "particle", "world", id)));
        assertNull(FxMessage.parse(Map.of("type", "animate", "target", "not-a-uuid")));
    }

    @Test
    void scytheOrders() {   // 1.0.57: chain and crescent numbers, the skill mark, hold, fog, flash
        assertEquals(new FxMessage.Carrier(id, "hel_weapons:v2_hook_out_n", 1f, 450400),
                FxMessage.parse(Map.of("type", "carrier", "uuid", id, "entity", "hel_weapons:v2_hook_out_n", "variant", 450400)));
        assertEquals(new FxMessage.Variant(id, 3450400), FxMessage.parse(Map.of("type", "variant", "uuid", id, "value", 3450400)));
        assertEquals(new FxMessage.Mark(id, 18), FxMessage.parse(Map.of("type", "mark", "target", id, "value", 18)));
        assertEquals(new FxMessage.Hold(id, true, 10f), FxMessage.parse(Map.of("type", "hold", "target", id, "on", true, "seconds", 999)), "never longer than 10 s");
        assertEquals(new FxMessage.ShowSneak(id, false), FxMessage.parse(Map.of("type", "show_sneak", "target", id, "on", false)));
        assertEquals(new FxMessage.Fog(id, ""), FxMessage.parse(Map.of("type", "fog", "target", id, "id", "")));
        assertEquals(new FxMessage.Fade(id, 0xFFF0FF, 0f, .05f, .1f), FxMessage.parse(Map.of("type", "fade", "target", id, "rgb", 0xFFF0FF, "in", 0f, "hold", .05f, "out", .1f)));
        assertNull(FxMessage.parse(Map.of("type", "hold", "target", id)));
    }
}
