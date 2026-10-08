package com.houseofel.builder.pathfinder;

import org.bukkit.Material;

import java.util.List;

/**
 * The six road styles a Pathfinder offers, and the one place their materials live
 * (Pathfinder spec, style table accepted 2026-10-08). Phase 1 only shows the label;
 * Phases 2–4 read the surface, step, bridge and lamp materials from here, so a style
 * tweak is a one-line change in this file rather than a hunt through the build code.
 *
 * <p>Blocks are conjured, same as Landscaping — nothing here is drawn from a chest.
 *
 * @param label        what the wizard and the Helper's summary call it
 * @param surface      walkway blocks; the first is the main block, the rest are mixed in
 *                     for variation (e.g. mossy cobble in a cobble road)
 * @param kerb         edge block for the outermost columns, or null for none
 * @param stepStairs   stair block for STEPS stretches, or null where the style only uses
 *                     slabs and surface "rises" (Dirt Trail, Gravel Path)
 * @param stepSlab     half-step slab used on single rises and steep bits
 * @param bridgeDeck   bridge walkway block
 * @param railing      bridge railing block
 * @param pillar       bridge support pillar block (down to the riverbed / solid ground);
 *                     the spec only says "in the style's material", so these are a guess
 * @param lampPost     lamp post block, topped with {@link #lamp}
 * @param lamp         light on top of the post
 * @param raised       true for the boardwalk, which sits one block up on posts
 */
public enum PathStyle {
    DIRT_TRAIL("Dirt Trail",
            List.of(Material.DIRT_PATH), Material.COARSE_DIRT,
            null, Material.OAK_SLAB,
            Material.OAK_PLANKS, Material.OAK_FENCE, Material.OAK_LOG,
            Material.OAK_FENCE, Material.LANTERN, false),
    GRAVEL_PATH("Gravel Path",
            List.of(Material.GRAVEL, Material.COARSE_DIRT), null,
            null, Material.COBBLESTONE_SLAB,
            Material.SPRUCE_PLANKS, Material.SPRUCE_FENCE, Material.SPRUCE_LOG,
            Material.SPRUCE_FENCE, Material.LANTERN, false),
    COBBLE_ROAD("Cobble Road",
            List.of(Material.COBBLESTONE, Material.MOSSY_COBBLESTONE, Material.GRAVEL), null,
            Material.COBBLESTONE_STAIRS, Material.COBBLESTONE_SLAB,
            Material.COBBLESTONE, Material.COBBLESTONE_WALL, Material.COBBLESTONE,
            Material.COBBLESTONE_WALL, Material.LANTERN, false),
    STONE_BRICK_AVENUE("Stone Brick Avenue",
            List.of(Material.STONE_BRICKS, Material.CRACKED_STONE_BRICKS, Material.MOSSY_STONE_BRICKS),
            Material.POLISHED_ANDESITE,
            Material.STONE_BRICK_STAIRS, Material.STONE_BRICK_SLAB,
            Material.STONE_BRICKS, Material.STONE_BRICK_WALL, Material.STONE_BRICKS,
            Material.STONE_BRICK_WALL, Material.LANTERN, false),
    SANDSTONE_ROAD("Sandstone Road",
            List.of(Material.SMOOTH_SANDSTONE, Material.CUT_SANDSTONE), null,
            Material.SANDSTONE_STAIRS, Material.SANDSTONE_SLAB,
            Material.CUT_SANDSTONE, Material.SANDSTONE_WALL, Material.CUT_SANDSTONE,
            Material.SANDSTONE_WALL, Material.LANTERN, false),
    TIMBER_BOARDWALK("Timber Boardwalk",
            List.of(Material.SPRUCE_PLANKS), null,
            Material.SPRUCE_STAIRS, Material.SPRUCE_SLAB,
            Material.SPRUCE_PLANKS, Material.SPRUCE_FENCE, Material.SPRUCE_LOG,
            Material.SPRUCE_FENCE, Material.LANTERN, true);

    private final String label;
    private final List<Material> surface;
    private final Material kerb;
    private final Material stepStairs;
    private final Material stepSlab;
    private final Material bridgeDeck;
    private final Material railing;
    private final Material pillar;
    private final Material lampPost;
    private final Material lamp;
    private final boolean raised;

    PathStyle(String label, List<Material> surface, Material kerb, Material stepStairs, Material stepSlab,
              Material bridgeDeck, Material railing, Material pillar, Material lampPost, Material lamp,
              boolean raised) {
        this.label = label;
        this.surface = surface;
        this.kerb = kerb;
        this.stepStairs = stepStairs;
        this.stepSlab = stepSlab;
        this.bridgeDeck = bridgeDeck;
        this.railing = railing;
        this.pillar = pillar;
        this.lampPost = lampPost;
        this.lamp = lamp;
        this.raised = raised;
    }

    public String label() { return label; }
    public List<Material> surface() { return surface; }
    public Material mainSurface() { return surface.getFirst(); }
    public Material kerb() { return kerb; }
    public Material stepStairs() { return stepStairs; }
    public Material stepSlab() { return stepSlab; }
    public Material bridgeDeck() { return bridgeDeck; }
    public Material railing() { return railing; }
    public Material pillar() { return pillar; }
    public Material lampPost() { return lampPost; }
    public Material lamp() { return lamp; }
    public boolean raised() { return raised; }

    /** Wizard action / stored value lookup; null for anything unrecognised. */
    public static PathStyle fromAction(String action) {
        for (PathStyle style : values()) {
            if (style.name().equalsIgnoreCase(action)) return style;
        }
        return null;
    }
}
