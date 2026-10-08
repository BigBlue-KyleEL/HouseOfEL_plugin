package com.houseofel.builder.pathfinder;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ManMadeBlocksTest {

    @Test
    void naturalTerrainIsNeverAnObstacle() {
        for (Material m : List.of(Material.GRASS_BLOCK, Material.DIRT, Material.COARSE_DIRT, Material.PODZOL,
                Material.STONE, Material.DEEPSLATE, Material.ANDESITE, Material.GRANITE, Material.DIORITE,
                Material.TUFF, Material.CALCITE, Material.SAND, Material.RED_SAND, Material.SANDSTONE,
                Material.RED_SANDSTONE, Material.GRAVEL, Material.CLAY, Material.MUD, Material.SNOW_BLOCK,
                Material.ICE, Material.PACKED_ICE, Material.MOSS_BLOCK, Material.MOSSY_COBBLESTONE,
                Material.DIRT_PATH, Material.ROOTED_DIRT, Material.MYCELIUM, Material.COAL_ORE,
                Material.IRON_ORE, Material.COPPER_ORE, Material.RAW_COPPER_BLOCK, Material.RAW_IRON_BLOCK,
                Material.BONE_BLOCK, Material.MAGMA_BLOCK, Material.AMETHYST_BLOCK, Material.SMOOTH_BASALT,
                Material.MOSS_CARPET, Material.PALE_MOSS_CARPET, Material.OBSIDIAN)) {
            assertFalse(ManMadeBlocks.isObstacle(m, false), m + " is natural ground");
        }
    }

    @Test
    void everyOreIsNatural() {
        for (Material m : Material.values()) {
            if (m.name().startsWith("LEGACY_") || !m.name().endsWith("_ORE")) continue;
            assertFalse(ManMadeBlocks.isObstacle(m, false), m + " is natural");
        }
    }

    @Test
    void obviousBuildsAreObstacles() {
        for (Material m : List.of(Material.OAK_PLANKS, Material.SPRUCE_PLANKS, Material.STRIPPED_OAK_LOG,
                Material.STRIPPED_SPRUCE_WOOD, Material.BRICKS, Material.STONE_BRICKS, Material.MUD_BRICKS,
                Material.GLASS, Material.WHITE_STAINED_GLASS_PANE, Material.TINTED_GLASS, Material.RED_WOOL,
                Material.BLUE_CARPET, Material.GRAY_CONCRETE, Material.LIME_CONCRETE_POWDER,
                Material.ORANGE_GLAZED_TERRACOTTA, Material.OAK_SLAB, Material.COBBLESTONE_STAIRS,
                Material.OAK_FENCE, Material.OAK_FENCE_GATE, Material.COBBLESTONE_WALL, Material.OAK_DOOR,
                Material.IRON_TRAPDOOR, Material.RAIL, Material.POWERED_RAIL, Material.DETECTOR_RAIL,
                Material.ACTIVATOR_RAIL, Material.TORCH, Material.WALL_TORCH, Material.SOUL_TORCH,
                Material.COPPER_TORCH, Material.LANTERN, Material.COPPER_LANTERN, Material.IRON_CHAIN,
                Material.IRON_BARS, Material.LADDER, Material.FARMLAND, Material.HAY_BLOCK,
                Material.COBBLESTONE, Material.SMOOTH_STONE, Material.POLISHED_ANDESITE,
                Material.CUT_SANDSTONE, Material.QUARTZ_PILLAR, Material.WAXED_COPPER_BLOCK,
                Material.OXIDIZED_CUT_COPPER, Material.CANDLE_CAKE, Material.WEATHERED_LIGHTNING_ROD,
                Material.FLOWER_POT, Material.POTTED_POPPY, Material.REDSTONE_WIRE, Material.CRAFTING_TABLE,
                Material.GLOWSTONE, Material.PUMPKIN, Material.TURTLE_EGG)) {
            assertTrue(ManMadeBlocks.isObstacle(m, false), m + " is built");
        }
    }

    @Test
    void naturalLogsAreLeftToTheTreeCheck() {
        // Placed or tree? Only SurfaceScan can tell (it looks for leaves), so the helper says no.
        assertFalse(ManMadeBlocks.isObstacle(Material.OAK_LOG, false));
        assertFalse(ManMadeBlocks.isObstacle(Material.DARK_OAK_WOOD, false));
        assertTrue(ManMadeBlocks.isObstacle(Material.STRIPPED_OAK_LOG, false));
    }

    @Test
    void terracottaIsTerrainOnlyInBadlandsAndOnlyInItsNaturalColours() {
        for (Material m : List.of(Material.TERRACOTTA, Material.WHITE_TERRACOTTA, Material.ORANGE_TERRACOTTA,
                Material.YELLOW_TERRACOTTA, Material.BROWN_TERRACOTTA, Material.RED_TERRACOTTA,
                Material.LIGHT_GRAY_TERRACOTTA)) {
            assertFalse(ManMadeBlocks.isObstacle(m, true), m + " generates in badlands");
            assertTrue(ManMadeBlocks.isObstacle(m, false), m + " outside badlands is a build");
        }
        assertTrue(ManMadeBlocks.isObstacle(Material.BLUE_TERRACOTTA, true), "blue never generates");
        assertTrue(ManMadeBlocks.isObstacle(Material.RED_GLAZED_TERRACOTTA, true), "glazed never generates");
    }

    @Test
    void containersAreAlwaysObstaclesEvenInBadlands() {
        for (Material m : List.of(Material.CHEST, Material.TRAPPED_CHEST, Material.BARREL, Material.ENDER_CHEST,
                Material.SHULKER_BOX, Material.RED_SHULKER_BOX, Material.HOPPER, Material.DROPPER,
                Material.DISPENSER, Material.FURNACE, Material.BLAST_FURNACE, Material.SMOKER,
                Material.BREWING_STAND, Material.DECORATED_POT, Material.CHISELED_BOOKSHELF, Material.LECTERN,
                Material.COPPER_CHEST, Material.OXIDIZED_COPPER_CHEST, Material.SPAWNER, Material.TRIAL_SPAWNER,
                Material.VAULT, Material.CRAFTER, Material.BEEHIVE, Material.BEE_NEST, Material.OAK_SHELF,
                Material.RED_BED, Material.WHITE_BANNER, Material.OAK_SIGN, Material.SKELETON_SKULL)) {
            assertTrue(ManMadeBlocks.isContainer(m), m + " is a container/block entity");
            assertTrue(ManMadeBlocks.isObstacle(m, true), m + " is always an obstacle (Rule 30)");
        }
    }

    @Test
    void everyChestAndShulkerVariantIsAContainer() {
        for (Material m : Material.values()) {
            String name = m.name();
            if (name.startsWith("LEGACY_") || name.endsWith("_MINECART") || name.endsWith("_BOAT")) continue;
            if (name.endsWith("CHEST") || name.endsWith("SHULKER_BOX")) {
                assertTrue(ManMadeBlocks.isContainer(m), m + " must count as a container");
            }
        }
    }
}
