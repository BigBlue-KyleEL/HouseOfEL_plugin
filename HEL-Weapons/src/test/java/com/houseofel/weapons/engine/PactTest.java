package com.houseofel.weapons.engine;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** miriyoku's Pact: share split, floor, Umbra, excluded causes, range and bind persistence (Kyle 2026-11-06). */
class PactTest {
    private static final double EPS = 1e-9;
    private static final UUID HER = UUID.randomUUID();

    private static WeaponSettings shipped() {
        return EngineTest.shipped();
    }

    private static PactRules.Candidate near(UUID id) {
        return new PactRules.Candidate(id, true, true, true, 10 * 10);
    }

    // ------------------------------------------------------------------ shipped config

    @Test
    void shippedConfigHasKylesNumbers() {
        WeaponSettings s = shipped();
        assertEquals(0.25, s.pactSingleShare, EPS);
        assertEquals(0.50, s.pactEclipsePool, EPS);
        assertEquals(32, s.pactRange, EPS);
        assertEquals(0.5, s.pactDamageTakenShare, EPS);
        assertEquals(4.0, s.pactMinHealth, EPS);
        assertEquals(4, s.pactUmbraPerHp, EPS);
        assertEquals(1.0 / 3, s.pactEclipseRefillFraction, EPS, "config writes it as 1/3");
        assertFalse(s.pactRequireHeld);
        assertEquals(Set.of("VOID", "KILL", "SUICIDE", "STARVATION", "WORLD_BORDER"), s.pactExcludedCauses);
        assertEquals(1000, s.pactMenuCooldownMs);
        assertEquals(250, s.pactPulseMinMs);
        assertEquals(6, s.pactMarkerCubes);
        assertEquals(6, s.pactMarkerMaxPlayers);
    }

    @Test
    void fractionReadsTextAndNumbers() {
        assertEquals(1.0 / 3, WeaponSettings.fraction("1/3", 0), EPS);
        assertEquals(0.25, WeaponSettings.fraction("0.25", 0), EPS);
        assertEquals(0.5, WeaponSettings.fraction(0.5, 0), EPS);
        assertEquals(0.7, WeaponSettings.fraction("one third", 0.7), EPS, "junk keeps the default");
    }

    // ------------------------------------------------------------------ share split

    @Test
    void normalFormIsTheSingleShare() {
        assertEquals(0.25, shipped().pactShare(false, 1), EPS);
        assertEquals(0.25, shipped().pactShare(false, 7), EPS, "Normal never splits");
    }

    @Test
    void eclipsePoolSplitsEvenly() {
        WeaponSettings s = shipped();
        assertEquals(0.50, s.pactShare(true, 1), EPS);
        assertEquals(0.25, s.pactShare(true, 2), EPS);
        assertEquals(0.10, s.pactShare(true, 5), EPS);
        assertEquals(0.05, s.pactShare(true, 10), EPS);
        assertEquals(0, s.pactShare(true, 0), EPS);
    }

    @Test
    void eclipseCoversEveryoneInRangeButNotHerOrNpcs() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), npc = UUID.randomUUID(), far = UUID.randomUUID(),
                nether = UUID.randomUUID(), dead = UUID.randomUUID();
        List<PactRules.Candidate> all = List.of(
                new PactRules.Candidate(HER, true, true, true, 0),
                near(a), near(b),
                new PactRules.Candidate(npc, false, true, true, 4),          // Citizens NPC
                new PactRules.Candidate(far, true, true, true, 33 * 33),     // past 32 blocks
                new PactRules.Candidate(nether, true, true, false, 1),       // another dimension
                new PactRules.Candidate(dead, true, false, true, 1));        // dead
        Map<UUID, Double> cov = PactRules.coverage(HER, true, null, all, 32, 0.25, 0.5);
        assertEquals(Set.of(a, b), cov.keySet());
        assertEquals(0.25, cov.get(a), EPS, "2 covered = 25% each");
    }

    @Test
    void eclipsePoolNeedsNoSpecialCaseForTheBoundAlly() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        Map<UUID, Double> cov = PactRules.coverage(HER, true, a, List.of(near(a), near(b)), 32, 0.25, 0.5);
        assertEquals(0.25, cov.get(a), EPS);
        assertEquals(0.25, cov.get(b), EPS);
    }

    @Test
    void normalCoversOnlyTheBoundAlly() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        Map<UUID, Double> cov = PactRules.coverage(HER, false, a, List.of(near(a), near(b)), 32, 0.25, 0.5);
        assertEquals(Map.of(a, 0.25), cov);
        assertTrue(PactRules.coverage(HER, false, null, List.of(near(a)), 32, 0.25, 0.5).isEmpty(), "no bind");
        assertTrue(PactRules.coverage(HER, false, HER, List.of(near(HER)), 32, 0.25, 0.5).isEmpty(), "never herself");
        assertTrue(PactRules.coverage(HER, false, a, List.of(near(b)), 32, 0.25, 0.5).isEmpty(), "ally offline");
        assertTrue(PactRules.coverage(HER, false, a,
                List.of(new PactRules.Candidate(a, false, true, true, 1)), 32, 0.25, 0.5).isEmpty(), "an NPC with that UUID");
    }

    // ------------------------------------------------------------------ range

    @Test
    void rangeIsSameDimensionAndWithinBlocks() {
        assertTrue(PactRules.inRange(true, 32 * 32, 32), "exactly 32 blocks counts");
        assertFalse(PactRules.inRange(true, 32.01 * 32.01, 32));
        assertFalse(PactRules.inRange(false, 1, 32), "another dimension never counts");
        assertTrue(PactRules.inRange(true, 5000 * 5000, 0), "0 = no limit");
        assertFalse(PactRules.inRange(false, 1, 0), "no limit still needs the same dimension");
        UUID a = UUID.randomUUID();
        var outside = new PactRules.Candidate(a, true, true, true, 40 * 40);
        assertTrue(PactRules.coverage(HER, false, a, List.of(outside), 32, 0.25, 0.5).isEmpty());
        assertEquals(1, PactRules.coverage(HER, false, a, List.of(outside), 0, 0.25, 0.5).size());
    }

    // ------------------------------------------------------------------ damage split + floor

    @Test
    void sheTakesHalfAndTheAllyKeepsTheWholeReduction() {
        // Kyle's example: 10 spared = 5 to her, the ally still has the full 10 removed
        PactRules.Split s = PactRules.split(40, 0.25, 20, 0, 4, 0.5);
        assertEquals(10, s.spared(), EPS);
        assertEquals(5, s.holderTakes(), EPS);
    }

    @Test
    void nearTheFloorSheTakesOnlyTheRoomAndTheAllyTakesTheRest() {
        // she has 5 HP, floor 4: room 1. Wanted 2.5 to her (5 spared); she takes 1, so only 2 is spared
        PactRules.Split s = PactRules.split(20, 0.25, 5, 0, 4, 0.5);
        assertEquals(1, s.holderTakes(), EPS);
        assertEquals(2, s.spared(), EPS);
        assertTrue(5 - s.holderTakes() >= 4 - EPS, "never below 2 hearts");
    }

    @Test
    void absorptionCountsAsRoom() {
        // 4 HP + 3 absorption, floor 4: room 3
        PactRules.Split s = PactRules.split(40, 0.25, 4, 3, 4, 0.5);
        assertEquals(3, s.holderTakes(), EPS);
        assertEquals(6, s.spared(), EPS);
        PactRules.HolderHit h = PactRules.hitHolder(s.holderTakes(), 4, 3);
        assertEquals(0, h.newAbsorption(), EPS, "absorption hearts go first");
        assertEquals(4, h.newHealth(), EPS);
    }

    @Test
    void atTheFloorNothingIsRedirected() {
        assertFalse(PactRules.split(20, 0.25, 4, 0, 4, 0.5).any());
        assertFalse(PactRules.split(20, 0.25, 3, 0, 4, 0.5).any(), "below the floor (her own damage) too");
        assertFalse(PactRules.split(0, 0.25, 20, 0, 4, 0.5).any(), "a 0-damage hit");
    }

    @Test
    void hitHolderUsesAbsorptionThenHealth() {
        PactRules.HolderHit h = PactRules.hitHolder(5, 20, 2);
        assertEquals(0, h.newAbsorption(), EPS);
        assertEquals(17, h.newHealth(), EPS);
        h = PactRules.hitHolder(1, 20, 2);
        assertEquals(1, h.newAbsorption(), EPS);
        assertEquals(20, h.newHealth(), EPS);
    }

    // ------------------------------------------------------------------ Umbra

    @Test
    void umbraNormalThreeHpHitGivesThree() {
        WeaponSettings s = shipped();
        PactRules.Split split = s.pactSplit(3, s.pactShare(false, 1), 20, 0);
        assertEquals(0.75, split.spared(), EPS);
        assertEquals(3, s.pactUmbra(split.spared(), false), EPS);
    }

    @Test
    void umbraEclipseOneAllyThreeHpHitGivesTwo() {
        WeaponSettings s = shipped();
        PactRules.Split split = s.pactSplit(3, s.pactShare(true, 1), 20, 0);
        assertEquals(1.5, split.spared(), EPS);
        assertEquals(2, s.pactUmbra(split.spared(), true), 1e-6);
    }

    @Test
    void umbraUsesTheFullSparedAmountNotHerHalf() {
        WeaponSettings s = shipped();
        PactRules.Split split = s.pactSplit(40, 0.25, 20, 0);
        assertEquals(5, split.holderTakes(), EPS);
        assertEquals(40, s.pactUmbra(split.spared(), false), EPS, "10 spared x 4");
    }

    // ------------------------------------------------------------------ excluded causes

    @Test
    void excludedCausesAreNeverRedirected() {
        Set<String> ex = shipped().pactExcludedCauses;
        for (String c : List.of("VOID", "KILL", "SUICIDE", "STARVATION", "WORLD_BORDER", "void")) {
            assertTrue(PactRules.excluded(c, ex), c);
        }
        for (String c : List.of("ENTITY_ATTACK", "PROJECTILE", "FALL", "FIRE_TICK", "LAVA", "ENTITY_EXPLOSION")) {
            assertFalse(PactRules.excluded(c, ex), c);
        }
        assertFalse(PactRules.excluded(null, ex));
    }

    // ------------------------------------------------------------------ base solving (armour is not linear)

    @Test
    void solveBaseHitsTheTargetThroughANonLinearReduction() {
        // vanilla armour: 20 armour, 8 toughness (full netherite)
        java.util.function.DoubleUnaryOperator armour = d -> {
            double f = 2 + 8 / 4.0, r = Math.max(20 * 0.2, Math.min(20, 20 - d / f));
            return d * (1 - r / 25);
        };
        double base = 12, before = armour.applyAsDouble(base), target = before - before * 0.25;
        double[] last = new double[1];
        double b = PactRules.solveBase(x -> last[0] = armour.applyAsDouble(x), base, target);
        assertEquals(target, armour.applyAsDouble(b), 1e-6);
        assertEquals(target, last[0], 1e-6, "the solved base is applied last");
        assertTrue(last[0] <= target + 1e-9, "never more damage than the target");
    }

    // ------------------------------------------------------------------ bind persistence

    private static final class MapStore implements PactBinding.Store {
        final Map<String, String> data;

        MapStore(Map<String, String> data) {
            this.data = data;
        }

        public String get() {
            return data.get("hel_weapons:pact_ally");
        }

        public void set(String v) {
            data.put("hel_weapons:pact_ally", v);
        }

        public void remove() {
            data.remove("hel_weapons:pact_ally");
        }
    }

    @Test
    void bindSurvivesAReload() {
        Map<String, String> saved = new HashMap<>();   // stands in for the holder's saved player data
        UUID ally = UUID.randomUUID();
        assertEquals(ally, PactBinding.write(new MapStore(saved), HER, ally).orElseThrow());
        assertEquals(ally, PactBinding.read(new MapStore(new HashMap<>(saved))).orElseThrow(), "a fresh read (relog)");
    }

    @Test
    void bindCanBeRemovedAndNeverPointsAtHerself() {
        Map<String, String> saved = new HashMap<>();
        PactBinding.write(new MapStore(saved), HER, UUID.randomUUID());
        assertTrue(PactBinding.write(new MapStore(saved), HER, null).isEmpty());
        assertTrue(PactBinding.read(new MapStore(saved)).isEmpty());
        assertTrue(PactBinding.write(new MapStore(saved), HER, HER).isEmpty());
        assertTrue(saved.isEmpty());
    }

    @Test
    void damagedBindReadsAsNone() {
        Map<String, String> saved = new HashMap<>(Map.of("hel_weapons:pact_ally", "not-a-uuid"));
        assertTrue(PactBinding.read(new MapStore(saved)).isEmpty());
    }
}
