package com.houseofel.builder.npc.summon;

import com.houseofel.builder.npc.summon.HelperSummonService.Outcome;
import com.houseofel.builder.npc.summon.SafeSpotFinder.Kind;
import com.houseofel.builder.npc.summon.SafeSpotFinder.Spot;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class HelperSummonTest {

    private static final String PHRASE = "prithee come hither";
    private static final UUID KYLE = UUID.randomUUID();
    private static final UUID OTHER = UUID.randomUUID();

    // ---- Phrase matching ----

    @Test void matchesIgnoringCasePunctuationAndSpaces() {
        for (String msg : List.of(
                "Walter, prithee come hither.",
                "walter prithee come hither",
                "Walter, prithee, come hither!",
                "  WALTER   prithee   come   HITHER  ",
                "Walter... prithee come hither?!")) {
            assertTrue(SummonPhrase.matches(msg, "Walter", PHRASE), msg);
            assertTrue(SummonPhrase.endsWithPhrase(msg, PHRASE), msg);
        }
    }

    @Test void strictToNameAndPhrase() {
        for (String msg : List.of(
                "Good Walter, prithee come hither",
                "Walter, prithee come hither now",
                "Walter come hither",
                "Walter, prithee come",
                "Walt, prithee come hither",
                "Walterr prithee come hither",
                "prithee come hither",
                "Walter")) {
            assertFalse(SummonPhrase.matches(msg, "Walter", PHRASE), msg);
        }
    }

    @Test void namesWithSpacesDigitsApostrophesAndAccents() {
        assertTrue(SummonPhrase.matches("thaddeus 2, prithee come hither", "Thaddeus 2", PHRASE));
        assertTrue(SummonPhrase.matches("O'Brien, prithee come hither.", "O'Brien", PHRASE));
        assertTrue(SummonPhrase.matches("Jean-Luc prithee come hither", "Jean-Luc", PHRASE));
        assertTrue(SummonPhrase.matches("JOSÉ, prithee come hither", "José", PHRASE));
        assertFalse(SummonPhrase.matches("Thaddeus, prithee come hither", "Thaddeus 2", PHRASE));
    }

    @Test void configuredPhraseDrivesMatching() {
        assertTrue(SummonPhrase.matches("Walter, attend me!", "Walter", "attend me"));
        assertFalse(SummonPhrase.matches("Walter, prithee come hither", "Walter", "attend me"));
        assertFalse(SummonPhrase.matches("Walter", "Walter", ""));
        assertFalse(SummonPhrase.endsWithPhrase("anything", "  "));
    }

    @Test void onlyTheSpeakersOwnHelperAnswers() {
        List<SummonPhrase.Candidate<String>> helpers = List.of(
                new SummonPhrase.Candidate<>("walter#1", "Walter", KYLE),
                new SummonPhrase.Candidate<>("horace#2", "Horace", OTHER),
                new SummonPhrase.Candidate<>("aldric#3", "Aldric", null));
        assertEquals("walter#1", SummonPhrase.findTarget("Walter, prithee come hither.", PHRASE, KYLE, helpers));
        // Someone else's Helper: silence.
        assertNull(SummonPhrase.findTarget("Horace, prithee come hither.", PHRASE, KYLE, helpers));
        assertEquals("horace#2", SummonPhrase.findTarget("Horace, prithee come hither.", PHRASE, OTHER, helpers));
        assertNull(SummonPhrase.findTarget("Walter, prithee come hither.", PHRASE, OTHER, helpers));
        // No owner on record (pre-Death-Policy, never dispatched since): anyone may call.
        assertEquals("aldric#3", SummonPhrase.findTarget("Aldric, prithee come hither.", PHRASE, OTHER, helpers));
        // Name matching none of them: silence.
        assertNull(SummonPhrase.findTarget("Montgomery, prithee come hither.", PHRASE, KYLE, helpers));
    }

    // ---- Cooldown ----

    @Test void cooldownIsPerPlayerAndThreeSeconds() {
        AtomicLong now = new AtomicLong(10_000);
        SummonCooldown cooldown = new SummonCooldown(now::get);
        assertTrue(cooldown.tryUse(KYLE, 3000));
        assertFalse(cooldown.tryUse(KYLE, 3000));
        assertTrue(cooldown.tryUse(OTHER, 3000), "another player isn't held up");
        now.addAndGet(2999);
        assertFalse(cooldown.tryUse(KYLE, 3000));
        now.addAndGet(1);
        assertTrue(cooldown.tryUse(KYLE, 3000));
        assertFalse(cooldown.tryUse(KYLE, 3000));
        cooldown.forget(KYLE);
        assertTrue(cooldown.tryUse(KYLE, 3000));
    }

    // ---- Refusals ----

    @Test void refusesMidJobFallenAndOtherWorld() {
        assertNull(HelperSummonService.refusalFor(false, false, true));
        assertEquals(Outcome.BUSY, HelperSummonService.refusalFor(false, true, true));
        assertEquals(Outcome.FALLEN, HelperSummonService.refusalFor(true, false, true));
        assertEquals(Outcome.OTHER_WORLD, HelperSummonService.refusalFor(false, false, false));
        // Death always wins: a fallen Helper is never raised, whatever else is true.
        assertEquals(Outcome.FALLEN, HelperSummonService.refusalFor(true, true, false));
        assertEquals(Outcome.BUSY, HelperSummonService.refusalFor(false, true, false));
    }

    @Test void shippedConfigMatchesTheBuiltInReplies() throws Exception {
        YamlConfiguration config;
        try (var in = getClass().getClassLoader().getResourceAsStream("config.yml")) {
            assertNotNull(in);
            config = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        assertTrue(config.getBoolean("helper-summon.enabled"));
        assertEquals(PHRASE, config.getString("helper-summon.phrase"));
        assertEquals(3.0, config.getDouble("helper-summon.cooldown-seconds"));
        Map<Outcome, String> keys = Map.of(Outcome.SUMMONED, "success", Outcome.BUSY, "busy",
                Outcome.FALLEN, "fallen", Outcome.OTHER_WORLD, "other-world", Outcome.NO_SAFE_SPOT, "no-safe-spot");
        for (Outcome o : Outcome.values()) {
            assertEquals(HelperSummonService.defaultReply(o), config.getString("helper-summon.replies." + keys.get(o)), o.name());
        }
        assertEquals("Walter: Aye, good friend, I come anon!",
                HelperSummonService.defaultReply(Outcome.SUMMONED).replace("{name}", "Walter"));
    }

    // ---- Safe spot ----

    /** Flat world: solid at y <= 63, open above; overrides per block. */
    private static class Terrain implements SafeSpotFinder.Probe {
        final Map<String, Kind> overrides = new HashMap<>();
        Kind base(int y) { return y <= 63 ? Kind.SOLID : Kind.OPEN; }
        Terrain set(int x, int y, int z, Kind k) { overrides.put(x + "," + y + "," + z, k); return this; }
        Terrain column(int x, int z, Kind floor, Kind feet, Kind head) {
            return set(x, 63, z, floor).set(x, 64, z, feet).set(x, 65, z, head);
        }
        @Override public Kind kindAt(int x, int y, int z) {
            return overrides.getOrDefault(x + "," + y + "," + z, base(y));
        }
    }

    @Test void picksASideBlockOnFlatGround() {
        assertEquals(new Spot(1, 64, 0), SafeSpotFinder.find(0, 64, 0, new Terrain()));
    }

    @Test void skipsLiquidHazardsAndLowCeilings() {
        Terrain t = new Terrain()
                .column(1, 0, Kind.SOLID, Kind.LIQUID, Kind.LIQUID)   // water
                .column(-1, 0, Kind.HAZARD, Kind.OPEN, Kind.OPEN)    // magma floor
                .column(0, 1, Kind.SOLID, Kind.OPEN, Kind.SOLID);    // only one block of air
        assertEquals(new Spot(0, 64, -1), SafeSpotFinder.find(0, 64, 0, t));
    }

    @Test void stepsUpOrDownBesideThePlayer() {
        Terrain up = new Terrain();
        // Every neighbour has a block at feet level but open space on top: one step up.
        for (int[] c : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) {
            up.set(c[0], 64, c[1], Kind.SOLID);
        }
        assertEquals(new Spot(1, 65, 0), SafeSpotFinder.find(0, 64, 0, up));

        Terrain down = new Terrain().set(1, 63, 0, Kind.OPEN);
        // East has a one-block dip; the finder still prefers level ground at the next side.
        assertEquals(new Spot(-1, 64, 0), SafeSpotFinder.find(0, 64, 0, down));
        Terrain onlyDip = new Terrain();
        for (int[] c : new int[][]{{-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}, {0, 0}}) {
            onlyDip.column(c[0], c[1], Kind.SOLID, Kind.LIQUID, Kind.LIQUID);
        }
        onlyDip.set(1, 63, 0, Kind.OPEN);
        assertEquals(new Spot(1, 63, 0), SafeSpotFinder.find(0, 64, 0, onlyDip));
    }

    @Test void fallsBackToThePlayersOwnSpotThenGivesUp() {
        Terrain t = new Terrain();
        for (int[] c : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) {
            for (int y = 62; y <= 66; y++) t.set(c[0], y, c[1], Kind.LIQUID);
        }
        assertEquals(new Spot(0, 64, 0), SafeSpotFinder.find(0, 64, 0, t));

        // Player swimming in open water: no firm ground anywhere.
        Terrain sea = new Terrain() {
            @Override public Kind kindAt(int x, int y, int z) { return y <= 50 ? Kind.SOLID : Kind.LIQUID; }
        };
        assertNull(SafeSpotFinder.find(0, 64, 0, sea));
    }
}
