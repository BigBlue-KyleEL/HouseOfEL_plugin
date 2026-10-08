package com.houseofel.builder.pathfinder;

import org.bukkit.Material;

import java.util.List;
import java.util.Set;

/**
 * Decides which blocks a road must route around rather than through. There is no
 * build-ownership tracking on the server, so this is a heuristic (Pathfinder spec,
 * "Player builds in the way"): clearly crafted or placed blocks are obstacles; natural
 * terrain and vegetation are not. Anything listed here is never cleared — the planner
 * just goes round it.
 *
 * <p>Matching is by {@link Material#name()} on purpose. Bukkit {@code Tag}s need a live
 * server, which would keep this out of unit tests, and name families ({@code _PLANKS},
 * {@code _STAIRS}, ...) pick up new wood and copper variants automatically. The real
 * 26.1.2 names were checked against the jar — e.g. {@code CHAIN} is now
 * {@code IRON_CHAIN}, which the {@code _CHAIN} family covers.
 *
 * <p>Logs are deliberately NOT judged here: a vertical oak log is a tree trunk or a cabin
 * wall depending on what's around it. {@link SurfaceScan} decides that with a leaves check;
 * only stripped logs/wood (never natural) are obstacles outright.
 *
 * <p>Rule 30: every container and block-entity block is an obstacle, always — including
 * naturally generated loot chests and spawners, which must never be opened or broken.
 */
public final class ManMadeBlocks {

    /** Containers and other block entities — always obstacles, wherever they are. */
    private static final Set<String> CONTAINERS = Set.of(
            "CHEST", "TRAPPED_CHEST", "ENDER_CHEST", "BARREL", "SHULKER_BOX", "HOPPER", "DROPPER",
            "DISPENSER", "FURNACE", "BLAST_FURNACE", "SMOKER", "BREWING_STAND", "DECORATED_POT",
            "CHISELED_BOOKSHELF", "LECTERN", "JUKEBOX", "CRAFTER", "VAULT", "SPAWNER",
            "TRIAL_SPAWNER", "BEACON", "CONDUIT", "BEEHIVE", "BEE_NEST", "BELL", "CAMPFIRE",
            "SOUL_CAMPFIRE", "ENCHANTING_TABLE", "SCULK_SENSOR", "CALIBRATED_SCULK_SENSOR",
            "SCULK_SHRIEKER", "SCULK_CATALYST", "CREAKING_HEART", "DAYLIGHT_DETECTOR",
            "COMPARATOR", "COMMAND_BLOCK", "CHAIN_COMMAND_BLOCK", "REPEATING_COMMAND_BLOCK",
            "STRUCTURE_BLOCK", "JIGSAW", "TEST_BLOCK", "TEST_INSTANCE_BLOCK", "END_GATEWAY",
            "END_PORTAL", "MOVING_PISTON");

    /** Name endings that only ever belong to block-entity blocks. */
    private static final List<String> CONTAINER_SUFFIXES = List.of(
            "_SHULKER_BOX", "_CHEST", "_BED", "_BANNER", "_SIGN", "_HEAD", "_SKULL", "_SHELF",
            "_GOLEM_STATUE");

    /** Crafted name families. Order doesn't matter; any match is an obstacle. */
    private static final List<String> MAN_MADE_SUFFIXES = List.of(
            "_PLANKS", "_SLAB", "_STAIRS", "_FENCE", "_FENCE_GATE", "_WALL", "_DOOR", "_TRAPDOOR",
            "_BRICKS", "_TILES", "_GLASS", "_GLASS_PANE", "_WOOL", "_CARPET", "_CONCRETE",
            "_CONCRETE_POWDER", "_GLAZED_TERRACOTTA", "_BUTTON", "_PRESSURE_PLATE", "_CANDLE",
            "_CANDLE_CAKE", "_TORCH", "_LANTERN", "_CHAIN", "_BARS", "_BULB", "_GRATE", "_RAIL",
            "_PILLAR", "_MOSAIC", "_FROGLIGHT", "_COMMAND_BLOCK", "_ANVIL", "_LIGHTNING_ROD");

    private static final List<String> MAN_MADE_PREFIXES = List.of(
            "STRIPPED_", "POTTED_", "POLISHED_", "CHISELED_", "CRACKED_", "SMOOTH_", "CUT_",
            "WAXED_");

    private static final Set<String> MAN_MADE_EXACT = Set.of(
            "BRICKS", "GLASS", "GLASS_PANE", "TORCH", "WALL_TORCH", "LANTERN", "RAIL", "LADDER",
            "SCAFFOLDING", "FLOWER_POT", "REDSTONE_WIRE", "REPEATER", "LEVER", "TRIPWIRE",
            "TRIPWIRE_HOOK", "CRAFTING_TABLE", "ANVIL", "BOOKSHELF", "LOOM", "CARTOGRAPHY_TABLE",
            "FLETCHING_TABLE", "SMITHING_TABLE", "GRINDSTONE", "STONECUTTER", "COMPOSTER",
            "CAULDRON", "WATER_CAULDRON", "LAVA_CAULDRON", "POWDER_SNOW_CAULDRON", "NOTE_BLOCK",
            "OBSERVER", "PISTON", "STICKY_PISTON", "PISTON_HEAD", "TNT", "TARGET", "LODESTONE",
            "RESPAWN_ANCHOR", "HAY_BLOCK", "FARMLAND", "CANDLE", "CAKE", "END_ROD",
            "LIGHTNING_ROD", "IRON_BLOCK", "GOLD_BLOCK", "DIAMOND_BLOCK", "EMERALD_BLOCK",
            "LAPIS_BLOCK", "REDSTONE_BLOCK", "COAL_BLOCK", "NETHERITE_BLOCK", "QUARTZ_BLOCK",
            "PURPUR_BLOCK", "SEA_LANTERN", "GLOWSTONE", "SHROOMLIGHT", "REDSTONE_LAMP",
            "JACK_O_LANTERN", "CARVED_PUMPKIN", "PUMPKIN", "MELON", "DRIED_KELP_BLOCK",
            "SLIME_BLOCK", "HONEY_BLOCK", "HONEYCOMB_BLOCK", "PACKED_MUD", "PRISMARINE",
            "DARK_PRISMARINE", "BAMBOO_BLOCK", "RESIN_BLOCK", "COBBLESTONE", "TINTED_GLASS",
            "LIGHT", "BARRIER", "STRUCTURE_VOID", "CANDLE_CAKE", "END_PORTAL_FRAME", "NETHER_PORTAL",
            "REINFORCED_DEEPSLATE", "HEAVY_CORE",
            // Not built, but alive or precious: never pave over them, route round.
            "TURTLE_EGG", "SNIFFER_EGG", "DRIED_GHAST");

    /**
     * Natural blocks a family above would otherwise catch: moss carpets grow in lush caves,
     * pale gardens and on fallen trees; smooth basalt lines amethyst geodes.
     */
    private static final Set<String> NATURAL_EXCEPTIONS = Set.of(
            "MOSS_CARPET", "PALE_MOSS_CARPET", "SMOOTH_BASALT");

    /** Terracotta colours that generate naturally in badlands. */
    private static final Set<String> BADLANDS_TERRACOTTA = Set.of(
            "TERRACOTTA", "WHITE_TERRACOTTA", "ORANGE_TERRACOTTA", "YELLOW_TERRACOTTA",
            "BROWN_TERRACOTTA", "RED_TERRACOTTA", "LIGHT_GRAY_TERRACOTTA");

    private ManMadeBlocks() {}

    /** Containers and block entities — the Rule 30 set. Always obstacles. */
    public static boolean isContainer(Material material) {
        String name = material.name();
        if (CONTAINERS.contains(name)) return true;
        for (String suffix : CONTAINER_SUFFIXES) {
            if (name.endsWith(suffix)) return true;
        }
        return false;
    }

    /**
     * True when a road must not go through this block. {@code inBadlands} only matters for
     * plain/natural-colour terracotta, which is terrain in badlands and a build anywhere else.
     */
    public static boolean isObstacle(Material material, boolean inBadlands) {
        if (isContainer(material)) return true;
        String name = material.name();
        if (name.endsWith("TERRACOTTA") && !name.endsWith("_GLAZED_TERRACOTTA")) {
            return !(inBadlands && BADLANDS_TERRACOTTA.contains(name));
        }
        if (isNaturalException(name)) return false;
        if (MAN_MADE_EXACT.contains(name)) return true;
        for (String prefix : MAN_MADE_PREFIXES) {
            if (name.startsWith(prefix)) return true;
        }
        for (String suffix : MAN_MADE_SUFFIXES) {
            if (name.endsWith(suffix)) return true;
        }
        // Worked copper of every age; copper ore and raw copper blocks are natural.
        return name.contains("COPPER") && !name.endsWith("_ORE") && !name.startsWith("RAW_");
    }

    /** Overworld-natural blocks that a name family above would otherwise catch. */
    private static boolean isNaturalException(String name) {
        return NATURAL_EXCEPTIONS.contains(name);
    }
}
