package com.houseofel.builder.pathfinder;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.houseofel.builder.pathfinder.RoadClearing.Action.NEVER;
import static com.houseofel.builder.pathfinder.RoadClearing.Action.REMOVE;
import static com.houseofel.builder.pathfinder.RoadClearing.Action.SKIP;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pass 1's clearing decision: what the road takes, leaves, or stops for. */
class RoadClearingTest {

    private static RoadClearing.Action plain(Material m) {
        return RoadClearing.decide(m, false, false, false);
    }

    @Test
    void naturalGrowthAndLooseBlocksAreCleared() {
        for (Material m : List.of(Material.SHORT_GRASS, Material.TALL_GRASS, Material.POPPY, Material.FERN,
                Material.SNOW, Material.SWEET_BERRY_BUSH, Material.OAK_LOG, Material.SPRUCE_LOG, Material.BIRCH_LEAVES,
                Material.VINE, Material.MOSS_CARPET, Material.GRAVEL, Material.SAND, Material.DIRT, Material.STONE,
                Material.GRASS_BLOCK, Material.COBWEB, Material.BROWN_MUSHROOM_BLOCK)) {
            assertEquals(REMOVE, plain(m), m + " is natural and goes in the chest");
        }
    }

    @Test
    void openSpaceAndWaterAreLeftAlone() {
        for (Material m : List.of(Material.AIR, Material.CAVE_AIR, Material.WATER, Material.BUBBLE_COLUMN)) {
            assertEquals(SKIP, plain(m), m + " has nothing to take");
        }
    }

    @Test
    void buildsAreNeverBroken() {
        for (Material m : List.of(Material.OAK_PLANKS, Material.COBBLESTONE, Material.STONE_BRICKS, Material.TORCH,
                Material.LANTERN, Material.RAIL, Material.OAK_FENCE, Material.GLASS, Material.WHITE_WOOL,
                Material.STRIPPED_OAK_LOG, Material.FARMLAND, Material.ANVIL)) {
            assertEquals(NEVER, plain(m), m + " is built");
        }
    }

    @Test
    void containersAndBlockEntitiesAreNeverBrokenEvenIfTheyLookNatural() {
        assertEquals(NEVER, plain(Material.CHEST));
        assertEquals(NEVER, plain(Material.BARREL));
        assertEquals(NEVER, plain(Material.SPAWNER));
        // A block entity in any block — the scan's state check, not the name, decides.
        assertEquals(NEVER, RoadClearing.decide(Material.STONE, false, true, false));
    }

    @Test
    void placedLeavesAreAHedgeNaturalOnesAreCleared() {
        assertEquals(REMOVE, RoadClearing.decide(Material.OAK_LEAVES, false, false, false));
        assertEquals(NEVER, RoadClearing.decide(Material.OAK_LEAVES, true, false, false));
    }

    @Test
    void lavaStopsTheJob() {
        assertEquals(NEVER, plain(Material.LAVA));
    }

    @Test
    void badlandsTerracottaIsTerrain() {
        assertEquals(REMOVE, RoadClearing.decide(Material.ORANGE_TERRACOTTA, false, false, true));
        assertEquals(NEVER, RoadClearing.decide(Material.ORANGE_TERRACOTTA, false, false, false));
    }

    @Test
    void trunksAreRecognisedForFelling() {
        assertTrue(RoadClearing.isTrunk(Material.OAK_LOG));
        assertTrue(RoadClearing.isTrunk(Material.DARK_OAK_WOOD));
        assertFalse(RoadClearing.isTrunk(Material.STRIPPED_OAK_LOG));
        assertFalse(RoadClearing.isTrunk(Material.OAK_LEAVES));
    }
}
