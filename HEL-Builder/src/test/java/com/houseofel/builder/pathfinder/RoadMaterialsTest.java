package com.houseofel.builder.pathfinder;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Kyle, 2026-10-11: the player supplies the road's blocks; mixes adapt, dug-up ground counts. */
class RoadMaterialsTest {

    @Test
    void everyStyleHasEveryPartWithSomethingToSupply() {
        for (PathStyle style : PathStyle.values()) {
            Map<RoadMaterials.Part, Set<Material>> accepted = RoadMaterials.accepted(style);
            for (RoadMaterials.Part part : RoadMaterials.Part.values()) {
                assertFalse(accepted.get(part).isEmpty(), style + " " + part);
                assertFalse(accepted.get(part).contains(Material.DIRT_PATH), style + " " + part + ": a dirt path can't be held");
            }
        }
    }

    @Test
    void aMixAcceptsAnyOfItsBlocks() {
        Set<Material> surface = RoadMaterials.accepted(PathStyle.SANDSTONE_ROAD).get(RoadMaterials.Part.SURFACE);
        assertTrue(surface.containsAll(Set.of(Material.SANDSTONE, Material.SAND, Material.BIRCH_PLANKS,
                Material.STRIPPED_BIRCH_LOG, Material.END_STONE, Material.BROWN_MUSHROOM_BLOCK)));
        assertTrue(surface.contains(Material.CUT_SANDSTONE), "the kerb counts as road surface");
        assertTrue(surface.contains(Material.CHISELED_SANDSTONE), "and the accent");
    }

    @Test
    void aDirtPathIsPaidForWithDirtAndDugGroundIsFill() {
        assertEquals(Material.DIRT, RoadMaterials.itemFor(Material.DIRT_PATH));
        assertTrue(RoadMaterials.accepted(PathStyle.DIRT_TRAIL).get(RoadMaterials.Part.SURFACE).contains(Material.DIRT));
        Set<Material> fill = RoadMaterials.accepted(PathStyle.STONE_BRICK_AVENUE).get(RoadMaterials.Part.FILL);
        assertTrue(fill.containsAll(Set.of(Material.DIRT, Material.COBBLESTONE, Material.STONE)), "what he digs up fills");
    }

    @Test
    void wallsAreWholeBlocksAndLaddersAreLadders() {
        for (PathStyle style : PathStyle.values()) {
            assertTrue(RoadMaterials.accepted(style).get(RoadMaterials.Part.WALLS).stream().noneMatch(m -> m.name().endsWith("_SLAB")));
            assertEquals(Set.of(Material.LADDER), RoadMaterials.accepted(style).get(RoadMaterials.Part.LADDERS));
        }
    }

    @Test
    void theHelperNamesWhatToBring() {
        assertEquals("ladder", RoadMaterials.describe(Set.of(Material.LADDER)));
        String many = RoadMaterials.describe(RoadMaterials.accepted(PathStyle.SANDSTONE_ROAD).get(RoadMaterials.Part.SURFACE));
        assertTrue(many.contains(" or "), many);
    }
}
