package com.houseofel.blueprint;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.houseofel.blueprint.PlacementsParserTest.placement;
import static org.junit.jupiter.api.Assertions.*;

class BlueprintMarkersTest {

    static final UUID JAVA = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    static final UUID BEDROCK = UUID.fromString("00000000-0000-0000-0009-01cdc0ffee01");
    static final List<BlueprintMarkers.Viewer> BOTH = List.of(
            new BlueprintMarkers.Viewer(JAVA, t -> false), new BlueprintMarkers.Viewer(BEDROCK, t -> true));

    /** Stands in for the world: spawned entities, which are alive, and who each is hidden from. */
    static final class FakeWorld implements BlueprintMarkers.Backend {
        final Map<UUID, BlueprintMarkers.Spec> entities = new LinkedHashMap<>();
        final Set<UUID> dead = new HashSet<>();
        final Map<UUID, Set<UUID>> hiddenFrom = new LinkedHashMap<>();
        final List<UUID> removed = new ArrayList<>();
        int spawns;
        boolean loaded = true;

        @Override
        public UUID spawn(BlueprintMarkers.Spec spec) {
            if (!loaded) {
                return null;
            }
            UUID id = UUID.randomUUID();
            entities.put(id, spec);
            spawns++;
            return id;
        }

        @Override
        public boolean alive(UUID marker) {
            return entities.containsKey(marker) && !dead.contains(marker);
        }

        @Override
        public void remove(UUID marker) {
            entities.remove(marker);
            removed.add(marker);
        }

        @Override
        public void hide(UUID viewer, UUID marker) {
            hiddenFrom.computeIfAbsent(marker, k -> new HashSet<>()).add(viewer);
        }

        @Override
        public Collection<UUID> tagged() {
            return entities.keySet();
        }
    }

    static BlueprintMarkers.Spec spec(String tile, double x, double z) {
        return new BlueprintMarkers.Spec(tile, tile, "minecraft:overworld", x, 64, z);
    }

    // ------------------------------------------------------------------ lifecycle

    @Test
    void spawnsOnActivateAndDespawnsOnEnd() {
        FakeWorld w = new FakeWorld();
        BlueprintMarkers m = new BlueprintMarkers(w);
        m.reconcile(Map.of("A", spec("A", 10, 10)), BOTH);
        UUID a = m.markerOf("A");
        assertNotNull(a);
        assertEquals("A", w.entities.get(a).tile());

        m.reconcile(Map.of("A", spec("A", 10, 10)), BOTH);
        assertEquals(1, w.spawns, "steady state: no respawn every poll");

        m.reconcile(Map.of(), BOTH);
        assertNull(m.markerOf("A"));
        assertTrue(w.entities.isEmpty());
        assertEquals(List.of(a), w.removed);
        assertNull(m.tileOf(a), "a removed marker no longer routes taps");
    }

    @Test
    void movedOrDeadMarkerIsReplaced() {
        FakeWorld w = new FakeWorld();
        BlueprintMarkers m = new BlueprintMarkers(w);
        m.reconcile(Map.of("A", spec("A", 10, 10)), BOTH);
        UUID first = m.markerOf("A");

        // The share moved: one marker at the new spot.
        m.reconcile(Map.of("A", spec("A", 30, 10)), BOTH);
        UUID moved = m.markerOf("A");
        assertNotEquals(first, moved);
        assertEquals(1, w.entities.size());
        assertEquals(30, w.entities.get(moved).x());

        // Only its fallback y differs (ground is picked at spawn): no respawn.
        m.reconcile(Map.of("A", new BlueprintMarkers.Spec("A", "A", "minecraft:overworld", 30, 99, 10)), BOTH);
        assertEquals(moved, m.markerOf("A"));

        // Its chunk unloaded (non-persistent entity gone): a fresh one when it's back.
        w.dead.add(moved);
        w.loaded = false;
        m.reconcile(Map.of("A", spec("A", 30, 10)), BOTH);
        assertNull(m.markerOf("A"), "nothing spawned while the chunk is unloaded");
        w.loaded = true;
        m.reconcile(Map.of("A", spec("A", 30, 10)), BOTH);
        assertNotNull(m.markerOf("A"));
        assertEquals(1, w.entities.size());
    }

    @Test
    void restartRemovesLeftoversAndSpawnsWithoutDuplicates() {
        FakeWorld w = new FakeWorld();
        BlueprintMarkers before = new BlueprintMarkers(w);
        before.reconcile(Map.of("A", spec("A", 10, 10), "B", spec("B", 12, 10)), BOTH);
        assertEquals(2, w.entities.size());
        // A crash/reload: the old instance never cleaned up.
        BlueprintMarkers after = new BlueprintMarkers(w);
        assertEquals(2, after.removeLeftovers());
        assertTrue(w.entities.isEmpty());
        after.reconcile(Map.of("A", spec("A", 10, 10), "B", spec("B", 12, 10)), BOTH);
        assertEquals(2, w.entities.size(), "one marker per build");
        assertEquals(Set.of("A", "B"), Set.copyOf(w.entities.values().stream().map(BlueprintMarkers.Spec::tile).toList()));
        assertEquals(0, after.removeLeftovers(), "our own markers aren't leftovers");
        assertEquals(2, w.entities.size());
    }

    @Test
    void disableRemovesEverything() {
        FakeWorld w = new FakeWorld();
        BlueprintMarkers m = new BlueprintMarkers(w);
        m.reconcile(Map.of("A", spec("A", 10, 10), "B", spec("B", 12, 10)), BOTH);
        m.removeAll();
        assertTrue(w.entities.isEmpty());
        assertEquals(0, m.size());
    }

    // ------------------------------------------------------------------ visibility

    @Test
    void javaPlayersAreHiddenOnSpawnAndOnJoinBedrockAreNot() {
        FakeWorld w = new FakeWorld();
        BlueprintMarkers m = new BlueprintMarkers(w);
        m.reconcile(Map.of("A", spec("A", 10, 10)), BOTH);
        UUID a = m.markerOf("A");
        assertEquals(Set.of(JAVA), w.hiddenFrom.get(a));

        UUID lateJava = UUID.randomUUID();
        m.joined(new BlueprintMarkers.Viewer(lateJava, t -> false));
        m.joined(new BlueprintMarkers.Viewer(UUID.randomUUID(), t -> true));
        assertEquals(Set.of(JAVA, lateJava), w.hiddenFrom.get(a));
    }

    // ------------------------------------------------------------------ tap routing

    @Test
    void tapsRouteToTheirOwnBuildWhenTwoAreClose() {
        FakeWorld w = new FakeWorld();
        BlueprintMarkers m = new BlueprintMarkers(w);
        m.reconcile(Map.of("Witch's Reach", spec("Witch's Reach", 1704, -5850),
                "NightShade Spore", spec("NightShade Spore", 1706, -5850)), BOTH);
        UUID witch = m.markerOf("Witch's Reach");
        UUID spore = m.markerOf("NightShade Spore");
        assertEquals("Witch's Reach", m.tileOf(witch));
        assertEquals("NightShade Spore", m.tileOf(spore));
        assertNull(m.tileOf(UUID.randomUUID()), "any other entity isn't a marker");
        assertNull(m.tileOf(null));
    }

    @Test
    void markerSpecsUseThePlacementOriginAndSkipUnslottedTiles() {
        // Two builds two blocks apart; Witch's Reach is rotated, so its tile box starts elsewhere.
        Tile witch = new Tile("Witch's Reach", 1672, 69, -5886, 33, 34, 37, "minecraft:overworld", "w.mcpack", null);
        Tile spore = new Tile("NightShade Spore", 1706, 69, -5850, 35, 43, 36, "minecraft:overworld", "n.mcpack", null);
        Tile full = new Tile("No Slot", 1800, 69, -5850, 5, 5, 5, "minecraft:overworld", "x.mcpack", null);
        List<BlueprintSelector.Active> active = List.of(
                new BlueprintSelector.Active(witch, place(placement("Witch's Reach", 1704, 69, -5850, "CLOCKWISE_180", "minecraft:overworld"))),
                new BlueprintSelector.Active(spore, place(placement("NightShade Spore", 1706, 69, -5850))),
                new BlueprintSelector.Active(full, place(placement("No Slot", 1800, 69, -5850))));
        ActiveState state = ActiveState.NONE
                .with(ActiveState.Entry.of(witch, null, Instant.EPOCH, 0))
                .with(ActiveState.Entry.of(spore, null, Instant.EPOCH, 1));
        Map<String, BlueprintMarkers.Spec> specs = HELBlueprint.markerSpecs(active, state);
        assertEquals(List.of("Witch's Reach", "NightShade Spore"), List.copyOf(specs.keySet()), "pool-full tile gets none");
        BlueprintMarkers.Spec w = specs.get("Witch's Reach");
        assertEquals(List.of(1704.0, 69.0, -5850.0), List.of(w.x(), w.y(), w.z()), "the Syncmatica origin, not the box min");
        assertEquals("Witch's Reach", w.name());
        assertEquals("minecraft:overworld", w.world());

        FakeWorld world = new FakeWorld();
        BlueprintMarkers m = new BlueprintMarkers(world);
        m.reconcile(specs, BOTH);
        assertEquals("NightShade Spore", m.tileOf(m.markerOf("NightShade Spore")));
        assertEquals("Witch's Reach", m.tileOf(m.markerOf("Witch's Reach")));
    }

    private static Placement place(String json) {
        return PlacementsParser.parse(PlacementsParserTest.file(json)).placements().getFirst();
    }

    // ------------------------------------------------------------------ ground

    @Test
    void groundYStandsOnTheHighestSolidBlock() {
        // Ground at 63, a roof (part of the build) at 80: stand on the roof, never inside the build.
        assertEquals(81, BlueprintMarkers.groundY(y -> y == 63 || y == 80, -64, 319, 69));
        // Plain ground below the origin y: stand on it, not float at the origin.
        assertEquals(64, BlueprintMarkers.groundY(y -> y <= 63, -64, 319, 69));
        // Nothing solid (void): the origin y.
        assertEquals(69, BlueprintMarkers.groundY(y -> false, -64, 319, 69));
        // The world's top block counts.
        assertEquals(320, BlueprintMarkers.groundY(y -> y == 319, -64, 319, 69));
    }

    @Test
    void debounceTreatsTheDoubleEventsOfOneTapAsOne() {
        ItemControls.Debounce d = new ItemControls.Debounce(300);
        assertTrue(d.tryAcquire(BEDROCK, 1000));
        assertFalse(d.tryAcquire(BEDROCK, 1050), "interact + interact-at of the same tap");
        assertFalse(d.tryAcquire(BEDROCK, 1299));
        assertTrue(d.tryAcquire(BEDROCK, 1300), "a real second tap");
        assertTrue(d.tryAcquire(JAVA, 1050), "per player");
    }
}
