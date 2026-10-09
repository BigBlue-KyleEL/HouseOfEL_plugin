package com.houseofel.builder.pathfinder;

import org.bukkit.Material;

import java.util.Set;

/**
 * What the road job may do with one block it finds in its way. Pure, unit-tested; every
 * pass asks this before it removes anything, so "never break a build" is checked in one
 * place.
 *
 * <ul>
 *   <li>{@link Action#SKIP} — nothing to take: air, water and other fluids-in-place.
 *       Grading and paving may build over these.</li>
 *   <li>{@link Action#REMOVE} — natural and fine to take into the chest: plants, snow
 *       layers, natural leaves, tree trunks, loose and overhanging natural blocks.</li>
 *   <li>{@link Action#NEVER} — the job must stop and ask: anything {@link ManMadeBlocks}
 *       calls built, every container or block entity (Rule 30), placed leaves (hedges),
 *       and lava, which can't be carried and would pour onto the road.</li>
 * </ul>
 */
public final class RoadClearing {

    public enum Action { SKIP, REMOVE, NEVER }

    private static final Set<Material> PASS_THROUGH = Set.of(
            Material.AIR, Material.CAVE_AIR, Material.VOID_AIR, Material.WATER, Material.BUBBLE_COLUMN);

    private RoadClearing() {}

    /**
     * @param persistentLeaves the block is leaves a player placed (they never decay)
     * @param blockEntity      the block holds a block entity (chest, spawner, sign...)
     * @param inBadlands       only matters for terracotta, as in {@link ManMadeBlocks}
     */
    public static Action decide(Material type, boolean persistentLeaves, boolean blockEntity, boolean inBadlands) {
        if (PASS_THROUGH.contains(type)) return Action.SKIP;
        if (type == Material.LAVA || blockEntity) return Action.NEVER;
        if (type.name().endsWith("_LEAVES")) return persistentLeaves ? Action.NEVER : Action.REMOVE;
        if (ManMadeBlocks.isObstacle(type, inBadlands)) return Action.NEVER;
        return Action.REMOVE;
    }

    /** A natural trunk log: once one in the road is felled, the rest of the trunk above it goes too. */
    public static boolean isTrunk(Material type) {
        return SurfaceScan.isTrunk(type.name());
    }
}
