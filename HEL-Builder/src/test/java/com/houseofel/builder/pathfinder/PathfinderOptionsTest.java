package com.houseofel.builder.pathfinder;

import com.houseofel.builder.npc.Specialization;
import com.houseofel.builder.stakeout.StakeOutPreview;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The wizard's choices, the unlock gate, and the Stake-Out config/look plumbing. */
class PathfinderOptionsTest {

    @Test
    void sixStylesEachWithTheirMaterials() {
        assertEquals(6, PathStyle.values().length);
        for (PathStyle style : PathStyle.values()) {
            assertNotNull(style.road().surface(), style + " surface");
            assertNotNull(style.road().slab(), style + " step slab");
            assertTrue(Set.of(Material.DIRT, Material.COBBLESTONE, Material.STONE, Material.SANDSTONE)
                    .contains(style.road().subgrade()), style + " subgrade");
            assertNotNull(style.bridge().deck(), style + " deck");
            assertNotNull(style.bridge().railing(), style + " railing");
            assertNotNull(style.bridge().pillar(), style + " pillar");
            assertNotNull(style.lampPost(), style + " lamp post");
            assertEquals(Material.LANTERN, style.lamp());
            assertEquals(style, PathStyle.fromAction(style.name().toLowerCase()));
            if (style.road().stairs() != null) {
                for (Palette.Entry e : style.road().stairs().entries()) {
                    assertTrue(e.material().name().endsWith("_STAIRS"), style + " stairs are stairs");
                }
            }
            for (Palette.Entry e : style.road().slab().entries()) {
                assertTrue(e.material().name().endsWith("_SLAB"), style + " slabs are slabs");
            }
        }
        assertEquals(Material.DIRT_PATH, PathStyle.DIRT_TRAIL.road().surface().main());
        assertEquals(Material.POLISHED_ANDESITE, PathStyle.STONE_BRICK_AVENUE.road().kerb().main());
        assertTrue(PathStyle.TIMBER_BOARDWALK.road().kerbIsBeam());
        assertTrue(PathStyle.TIMBER_BOARDWALK.raised());
        assertFalse(PathStyle.COBBLE_ROAD.raised());
        assertNull(PathStyle.fromAction("motorway"));
    }

    @Test
    void widthsAreOneThreeFiveSeven() {
        assertEquals(List.of(1, 3, 5, 7), PathWidths.OPTIONS);
        assertEquals(0, PathWidths.halfWidth(1));
        assertEquals(3, PathWidths.halfWidth(7));
        assertEquals(5, PathWidths.fromAction("width_5"));
        assertNull(PathWidths.fromAction("width_4"));
        assertNull(PathWidths.fromAction("width_x"));
        assertNull(PathWidths.fromAction("dirt_trail"));
    }

    @Test
    void lightingOptions() {
        assertEquals(3, PathLighting.values().length);
        assertEquals(PathLighting.SPAWN_PROOF, PathLighting.fromAction("spawn_proof"));
        assertEquals("Spawn-proof", PathLighting.SPAWN_PROOF.label());
    }

    @Test
    void onlyLandscaperPathfindersGetTheJob() {
        assertTrue(PathfinderAccess.isUnlocked(Specialization.GROUNDWORKER, 16, "LANDSCAPER", "PATHFINDER"));
        assertTrue(PathfinderAccess.isUnlocked(Specialization.GROUNDWORKER, 20, "LANDSCAPER", "PATHFINDER"));
        assertFalse(PathfinderAccess.isUnlocked(Specialization.GROUNDWORKER, 15, "LANDSCAPER", "PATHFINDER"));
        assertFalse(PathfinderAccess.isUnlocked(Specialization.GROUNDWORKER, 16, "LANDSCAPER", "TERRAFORMER"));
        assertFalse(PathfinderAccess.isUnlocked(Specialization.GROUNDWORKER, 16, "QUARRYMAN", "PATHFINDER"));
        assertFalse(PathfinderAccess.isUnlocked(Specialization.GROUNDWORKER, 16, null, null));
        for (Specialization other : Specialization.values()) {
            if (other == Specialization.GROUNDWORKER) continue;
            assertFalse(PathfinderAccess.isUnlocked(other, 20, "LANDSCAPER", "PATHFINDER"), other.name());
        }
    }

    @Test
    void previewLookConfigIsLenientWithASafeDefault() {
        assertEquals(StakeOutPreview.Look.MARKER_BLOCKS, StakeOutPreview.Look.parse(null, StakeOutPreview.Look.MARKER_BLOCKS));
        assertEquals(StakeOutPreview.Look.OUTLINE, StakeOutPreview.Look.parse(" outline ", StakeOutPreview.Look.MARKER_BLOCKS));
        assertEquals(StakeOutPreview.Look.CENTRE_LINE, StakeOutPreview.Look.parse("centre-line", StakeOutPreview.Look.MARKER_BLOCKS));
        assertEquals(StakeOutPreview.Look.CENTRE_LINE, StakeOutPreview.Look.parse("CENTER_LINE", StakeOutPreview.Look.MARKER_BLOCKS));
        assertEquals(StakeOutPreview.Look.MARKER_BLOCKS, StakeOutPreview.Look.parse("sparkles", StakeOutPreview.Look.MARKER_BLOCKS));
    }

    @Test
    void refusalNamesTheBlockReadably() {
        assertEquals("a chest", PathfinderService.describeBlock(Material.CHEST));
        assertEquals("a lantern", PathfinderService.describeBlock(Material.LANTERN));
        assertEquals("an oak fence", PathfinderService.describeBlock(Material.OAK_FENCE));
    }

    @Test
    void everyLabelHasItsOwnMarkerBlock() {
        Set<Material> markers = EnumSet.noneOf(Material.class);
        for (StakeOutPreview.Label label : StakeOutPreview.Label.values()) {
            assertTrue(markers.add(StakeOutPreview.markerFor(label)), "distinct marker for " + label);
            assertNotNull(StakeOutPreview.colourFor(label));
        }
    }
}
