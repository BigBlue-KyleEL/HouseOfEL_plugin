package com.houseofel.builder.pathfinder;

import org.bukkit.Material;

import java.util.List;
import java.util.Set;
import java.util.function.IntPredicate;

/**
 * Turns one column of blocks into a {@link TerrainColumn}. Pure: it reads the column
 * through {@link ColumnAccess}, so the sampler feeds it live world reads and tests feed it
 * hand-built columns.
 *
 * <p>The scan starts at the {@code MOTION_BLOCKING_NO_LEAVES} heightmap top (leaves are
 * already excluded there) and walks down through what isn't ground: air, natural tree
 * trunks, plants, snow layers and water. The first block left is the ground. Along the way
 * it flags the column as an obstacle when something built is in the road's working band:
 * <ul>
 *   <li>the ground block itself is man-made ({@link ManMadeBlocks});</li>
 *   <li>a man-made block sits in the headroom just above the ground — rails, torches and
 *       signs have no collision, so the heightmap skips them and only this check sees them;</li>
 *   <li>persistent (player-placed) leaves — hedges;</li>
 *   <li>a log or wood block with no natural leaves near its top — a cabin wall, not a tree;</li>
 *   <li>any block entity from a few blocks under the ground up to the headroom — buried
 *       treasure, a cellar chest, a spawner (Rule 30).</li>
 * </ul>
 */
public final class SurfaceScan {

    /** Blocks above the ground the road will need clear (Phase 2 headroom clearing). */
    public static final int HEADROOM = 3;
    /** How far below the ground a block entity still counts: the deepest cut, plus one. */
    public static final int BURIED_DEPTH = 4;
    /** Give up looking for ground this far below the heightmap top (tall jungle trees fit). */
    public static final int MAX_SCAN = 64;

    private static final Set<String> AIR = Set.of("AIR", "CAVE_AIR", "VOID_AIR");

    /** Water and what grows in it. Ice counts as water: a frozen river still needs a bridge. */
    private static final Set<String> WATER = Set.of(
            "WATER", "BUBBLE_COLUMN", "SEAGRASS", "TALL_SEAGRASS", "KELP", "KELP_PLANT",
            "SEA_PICKLE", "ICE", "FROSTED_ICE", "LILY_PAD");

    /** Natural growth the road would clear (Phase 2), never ground and never an obstacle. */
    private static final Set<String> VEGETATION = Set.of(
            "SHORT_GRASS", "TALL_GRASS", "FERN", "LARGE_FERN", "DEAD_BUSH", "BUSH", "FIREFLY_BUSH",
            "SHORT_DRY_GRASS", "TALL_DRY_GRASS", "DANDELION", "POPPY", "BLUE_ORCHID", "ALLIUM",
            "AZURE_BLUET", "OXEYE_DAISY", "CORNFLOWER", "LILY_OF_THE_VALLEY", "WITHER_ROSE",
            "SUNFLOWER", "LILAC", "ROSE_BUSH", "PEONY", "TORCHFLOWER", "PITCHER_PLANT",
            "PINK_PETALS", "WILDFLOWERS", "LEAF_LITTER", "CLOSED_EYEBLOSSOM", "OPEN_EYEBLOSSOM",
            "SWEET_BERRY_BUSH", "SUGAR_CANE", "BAMBOO", "BAMBOO_SAPLING", "CACTUS",
            "CACTUS_FLOWER", "VINE", "GLOW_LICHEN", "BROWN_MUSHROOM", "RED_MUSHROOM",
            "MUSHROOM_STEM", "BROWN_MUSHROOM_BLOCK", "RED_MUSHROOM_BLOCK", "SNOW", "MOSS_CARPET",
            "PALE_MOSS_CARPET", "PALE_HANGING_MOSS", "AZALEA", "FLOWERING_AZALEA", "BIG_DRIPLEAF",
            "BIG_DRIPLEAF_STEM", "SMALL_DRIPLEAF", "SPORE_BLOSSOM", "HANGING_ROOTS",
            "MANGROVE_ROOTS", "MANGROVE_PROPAGULE", "COCOA", "RESIN_CLUMP", "COBWEB",
            // Crops: the farmland beneath them is what marks a farm as an obstacle.
            "WHEAT", "CARROTS", "POTATOES", "BEETROOTS", "MELON_STEM", "PUMPKIN_STEM",
            "ATTACHED_MELON_STEM", "ATTACHED_PUMPKIN_STEM", "TORCHFLOWER_CROP", "PITCHER_CROP");

    private static final List<String> VEGETATION_SUFFIXES = List.of(
            "_SAPLING", "_TULIP", "_CORAL", "_CORAL_FAN", "_CORAL_WALL_FAN");

    /** One column of the world, as the scan needs to see it. */
    public interface ColumnAccess {
        Material type(int y);

        /** Leaves at this y that a player placed (they never decay). */
        boolean persistentLeaves(int y);

        /** Natural (decaying) leaves right around this y — the top of a real tree trunk. */
        boolean naturalLeavesNear(int y);

        boolean inBadlands(int y);
    }

    private SurfaceScan() {}

    /**
     * @param topY          heightmap top ({@code MOTION_BLOCKING_NO_LEAVES})
     * @param minY          world floor
     * @param blockEntityAt true when a block entity sits at that y in this column
     */
    public static TerrainColumn scan(ColumnAccess column, int topY, int minY, IntPredicate blockEntityAt) {
        return inspect(column, topY, minY, blockEntityAt).column();
    }

    /**
     * The scan plus what made the column an obstacle, so a refusal can name it ("there's a
     * chest at …"). {@code blocker} is null when the column is clear, and also for a void
     * column, where there is nothing to name.
     */
    public record Inspection(TerrainColumn column, Material blocker, int blockerY) {}

    public static Inspection inspect(ColumnAccess column, int topY, int minY, IntPredicate blockEntityAt) {
        int floor = Math.max(minY, topY - MAX_SCAN);
        int waterTop = TerrainColumn.NO_WATER;
        Material blocker = null;
        int blockerY = 0;
        boolean trunkChecked = false;
        int groundY = Integer.MIN_VALUE;

        for (int y = topY; y >= floor; y--) {
            Material type = column.type(y);
            String name = type.name();
            if (AIR.contains(name)) continue;
            if (WATER.contains(name)) {
                if (waterTop == TerrainColumn.NO_WATER) waterTop = y;
                continue;
            }
            if (name.endsWith("_LEAVES")) {
                if (blocker == null && column.persistentLeaves(y)) {
                    blocker = type;
                    blockerY = y;
                }
                continue;
            }
            if (isTrunk(name)) {
                // Judge the column once, at its topmost log: a real tree has natural leaves
                // up there; a placed log pillar or wall does not.
                if (!trunkChecked) {
                    trunkChecked = true;
                    if (blocker == null && !column.naturalLeavesNear(y)) {
                        blocker = type;
                        blockerY = y;
                    }
                }
                continue;
            }
            if (isVegetation(name)) continue;
            groundY = y;
            break;
        }

        if (groundY == Integer.MIN_VALUE) {
            // Void, or a column of nothing but water/trunk down past the scan limit.
            return new Inspection(new TerrainColumn(floor, waterTop, true), null, 0);
        }
        for (int y = groundY; y <= groundY + HEADROOM && blocker == null; y++) {
            Material type = column.type(y);
            if ((y == groundY && type == Material.LAVA) || isObstacleAt(column, y)) {
                blocker = type;
                blockerY = y;
            }
        }
        for (int y = groundY - BURIED_DEPTH; y <= groundY + HEADROOM && blocker == null; y++) {
            if (blockEntityAt.test(y)) {
                blocker = column.type(y);
                blockerY = y;
            }
        }
        return new Inspection(new TerrainColumn(groundY, waterTop, blocker != null), blocker, blockerY);
    }

    /** The biome is only looked up for terracotta, the one family where it matters. */
    private static boolean isObstacleAt(ColumnAccess column, int y) {
        Material type = column.type(y);
        boolean badlands = type.name().endsWith("TERRACOTTA") && column.inBadlands(y);
        return ManMadeBlocks.isObstacle(type, badlands);
    }

    /** Non-stripped logs and wood; stripped ones are caught by {@link ManMadeBlocks}. */
    static boolean isTrunk(String name) {
        return !name.startsWith("STRIPPED_") && (name.endsWith("_LOG") || name.endsWith("_WOOD"));
    }

    static boolean isVegetation(String name) {
        if (VEGETATION.contains(name)) return true;
        for (String suffix : VEGETATION_SUFFIXES) {
            if (name.endsWith(suffix)) return true;
        }
        return false;
    }
}
