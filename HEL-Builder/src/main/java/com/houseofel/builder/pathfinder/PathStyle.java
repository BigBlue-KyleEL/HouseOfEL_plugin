package com.houseofel.builder.pathfinder;

import static org.bukkit.Material.*;

import org.bukkit.Material;

/**
 * The six road styles a Pathfinder offers, and the one place their materials live. Every
 * part is a weighted {@link Palette} picked by position, not a single block (Kyle,
 * 2026-10-09: "random mix fixed by position plus placed accents"). Phase 2 reads the road
 * half; the bridge half is stored now for Phase 3, exactly as the spec's bridge table
 * lists it. Blocks the road places are conjured — nothing here is drawn from a chest.
 *
 * @param label  what the wizard and the Helper's summary call it
 * @param road   surface, kerb, steps, subgrade and accents (Phase 2)
 * @param bridge deck, railing, pillar and their accents (Phase 3)
 * @param raised true for the boardwalk, which Phase 3 lifts one block onto posts; Phase 2
 *               lays it at ground level
 */
public enum PathStyle {
    DIRT_TRAIL("Dirt Trail",
            new Road(Palette.of(DIRT_PATH, 1),
                    Palette.of(DIRT_PATH, 6, COARSE_DIRT, 4), false,
                    Palette.of(OAK_STAIRS, 1), Palette.of(OAK_SLAB, 1),
                    DIRT,
                    new Accent(MOSSY_COBBLESTONE, 7, Accent.Sides.ALTERNATE)),
            new Bridge(Palette.of(OAK_PLANKS, 6, SPRUCE_PLANKS, 2, OAK_SLAB, 2),
                    Palette.of(OAK_FENCE, 1),
                    Palette.of(OAK_LOG, 7, STRIPPED_OAK_LOG, 3),
                    Palette.of(STRIPPED_OAK_LOG, 1), OAK_LOG, 4, null,
                    Palette.of(MOSSY_COBBLESTONE, 1), null, false),
            OAK_FENCE, false),
    GRAVEL_PATH("Gravel Path",
            new Road(Palette.of(GRAVEL, 7, COARSE_DIRT, 3),
                    null, false,
                    Palette.of(COBBLESTONE_STAIRS, 8, MOSSY_COBBLESTONE_STAIRS, 2), Palette.of(COBBLESTONE_SLAB, 1),
                    DIRT,
                    new Accent(COBBLESTONE, 4, Accent.Sides.BOTH)),
            new Bridge(Palette.of(SPRUCE_PLANKS, 6, DARK_OAK_PLANKS, 2, SPRUCE_SLAB, 2),
                    Palette.of(SPRUCE_FENCE, 1),
                    Palette.of(SPRUCE_LOG, 7, STRIPPED_SPRUCE_LOG, 3),
                    Palette.of(STRIPPED_SPRUCE_LOG, 1), SPRUCE_LOG, 4, null,
                    Palette.of(COBBLESTONE, 5, MOSSY_COBBLESTONE, 5), null, false),
            SPRUCE_FENCE, false),
    COBBLE_ROAD("Cobble Road",
            new Road(Palette.of(COBBLESTONE, 7, MOSSY_COBBLESTONE, 2, GRAVEL, 1),
                    Palette.of(STONE_BRICKS, 8, MOSSY_STONE_BRICKS, 1, CRACKED_STONE_BRICKS, 1), false,
                    Palette.of(COBBLESTONE_STAIRS, 8, MOSSY_COBBLESTONE_STAIRS, 2),
                    Palette.of(COBBLESTONE_SLAB, 8, MOSSY_COBBLESTONE_SLAB, 2),
                    COBBLESTONE,
                    null),
            new Bridge(Palette.of(COBBLESTONE, 6, MOSSY_COBBLESTONE, 2, ANDESITE, 1, STONE, 1),
                    Palette.of(COBBLESTONE_WALL, 7, MOSSY_COBBLESTONE_WALL, 3),
                    Palette.of(COBBLESTONE, 6, MOSSY_COBBLESTONE, 2, STONE, 2),
                    Palette.of(STONE_BRICKS, 1), null, 0, null,
                    null, Palette.of(MOSSY_COBBLESTONE, 6, COBBLESTONE, 4), false),
            COBBLESTONE_WALL, false),
    STONE_BRICK_AVENUE("Stone Brick Avenue",
            new Road(Palette.of(STONE_BRICKS, 7, CRACKED_STONE_BRICKS, 2, MOSSY_STONE_BRICKS, 1),
                    Palette.of(POLISHED_ANDESITE, 1), false,
                    Palette.of(STONE_BRICK_STAIRS, 8, MOSSY_STONE_BRICK_STAIRS, 2),
                    Palette.of(STONE_BRICK_SLAB, 8, MOSSY_STONE_BRICK_SLAB, 2),
                    STONE,
                    new Accent(CHISELED_STONE_BRICKS, 8, Accent.Sides.BOTH)),
            new Bridge(Palette.of(STONE_BRICKS, 6, CRACKED_STONE_BRICKS, 2, MOSSY_STONE_BRICKS, 1, POLISHED_ANDESITE, 1),
                    Palette.of(STONE_BRICK_WALL, 7, MOSSY_STONE_BRICK_WALL, 3),
                    Palette.of(STONE_BRICKS, 6, MOSSY_STONE_BRICKS, 2, CRACKED_STONE_BRICKS, 2),
                    Palette.of(POLISHED_ANDESITE, 1), CHISELED_STONE_BRICKS, 4, CHISELED_STONE_BRICKS,
                    null, Palette.of(MOSSY_STONE_BRICKS, 6, STONE_BRICKS, 2, CRACKED_STONE_BRICKS, 2), false),
            STONE_BRICK_WALL, false),
    SANDSTONE_ROAD("Sandstone Road",
            new Road(Palette.of(SANDSTONE, 6, SMOOTH_SANDSTONE, 4, CUT_SANDSTONE, 3,
                    MUD_BRICKS, 2, WHITE_TERRACOTTA, 2, DRIPSTONE_BLOCK, 1, PACKED_MUD, 1,
                    SMOOTH_RED_SANDSTONE, 1),
                    Palette.of(CUT_SANDSTONE, 1), false,
                    Palette.of(SANDSTONE_STAIRS, 6, SMOOTH_SANDSTONE_STAIRS, 3, MUD_BRICK_STAIRS, 2),
                    Palette.of(SANDSTONE_SLAB, 6, SMOOTH_SANDSTONE_SLAB, 3, MUD_BRICK_SLAB, 2),
                    SANDSTONE,
                    new Accent(CHISELED_SANDSTONE, 8, Accent.Sides.BOTH)),
            new Bridge(Palette.of(CUT_SANDSTONE, 6, SMOOTH_SANDSTONE, 2, SANDSTONE, 2),
                    Palette.of(SANDSTONE_WALL, 1),
                    Palette.of(CUT_SANDSTONE, 5, SANDSTONE, 3, SMOOTH_SANDSTONE, 2),
                    Palette.of(SMOOTH_SANDSTONE_SLAB, 1), CHISELED_SANDSTONE, 4, CHISELED_SANDSTONE,
                    null, null, false),
            SANDSTONE_WALL, false),
    TIMBER_BOARDWALK("Timber Boardwalk",
            new Road(Palette.of(SPRUCE_PLANKS, 8, DARK_OAK_PLANKS, 2),
                    Palette.of(STRIPPED_SPRUCE_LOG, 1), true,
                    Palette.of(SPRUCE_STAIRS, 8, DARK_OAK_STAIRS, 2),
                    Palette.of(SPRUCE_SLAB, 8, DARK_OAK_SLAB, 2),
                    DIRT,
                    null),
            new Bridge(Palette.of(SPRUCE_PLANKS, 6, DARK_OAK_PLANKS, 2, SPRUCE_SLAB, 2),
                    Palette.of(SPRUCE_FENCE, 1),
                    Palette.of(SPRUCE_LOG, 7, STRIPPED_SPRUCE_LOG, 3),
                    Palette.of(STRIPPED_SPRUCE_LOG, 1), SPRUCE_LOG, 4, null,
                    null, null, true),
            SPRUCE_FENCE, true);

    /**
     * The road itself (Phase 2).
     *
     * @param surface   walkway blocks
     * @param kerb      outer columns on roads 3+ wide, or null to use the surface there
     * @param kerbIsBeam the kerb is a log laid along the road (Boardwalk edge beams)
     * @param stairs    stairs for every staircase stretch. Every style has them: slabs alone
     *                  can only smooth a single rise — on a climb of one block per block a slab
     *                  on each step still leaves a full jump between steps (Kyle, 2026-10-09).
     * @param slab      half-step for a single rise
     * @param subgrade  what grading fills with under the walkway: dirt for the earthy
     *                  styles, cobblestone or stone for the stone ones, sandstone for sand
     * @param accent    a placed accent on the edges every so many blocks, or null
     */
    public record Road(Palette surface, Palette kerb, boolean kerbIsBeam, Palette stairs, Palette slab,
                       Material subgrade, Accent accent) {}

    /**
     * An edge accent: {@code material} on the outer columns every {@code every} blocks
     * measured along the route (not by world coordinates), on both edges or alternating.
     */
    public record Accent(Material material, int every, Sides sides) {
        public enum Sides { BOTH, ALTERNATE }
    }

    /**
     * Bridges (Phase 3), from the spec's 2026-10-09 table.
     *
     * @param deckEdge         the edge row under the railing, at deck level: a log beam laid
     *                         along the bridge, or the stone styles' kerb / edge slab
     * @param railPost         post in the railing every {@code railPostEvery} blocks, or null
     * @param caps             cap block at the top of each pillar, just under the deck, or null
     * @param footing          bottom block of each pillar, sunk into the bed, or null
     * @param nearWater        pillar mix for the part at or just above the water ("mossier
     *                         near water"), or null for styles that don't change
     * @param postsSinkIntoBed boardwalk posts go one block into the bed
     */
    public record Bridge(Palette deck, Palette railing, Palette pillar, Palette deckEdge,
                         Material railPost, int railPostEvery, Material caps, Palette footing,
                         Palette nearWater, boolean postsSinkIntoBed) {}

    private final String label;
    private final Road road;
    private final Bridge bridge;
    private final Material lampPost;
    private final boolean raised;

    PathStyle(String label, Road road, Bridge bridge, Material lampPost, boolean raised) {
        this.label = label;
        this.road = road;
        this.bridge = bridge;
        this.lampPost = lampPost;
        this.raised = raised;
    }

    public String label() { return label; }
    public Road road() { return road; }
    public Bridge bridge() { return bridge; }
    /** Lamp post block for Phase 4, topped with {@link #lamp()}. */
    public Material lampPost() { return lampPost; }
    public Material lamp() { return LANTERN; }
    public boolean raised() { return raised; }

    /** Wizard action / stored value lookup; null for anything unrecognised. */
    public static PathStyle fromAction(String action) {
        for (PathStyle style : values()) {
            if (style.name().equalsIgnoreCase(action)) return style;
        }
        return null;
    }
}
