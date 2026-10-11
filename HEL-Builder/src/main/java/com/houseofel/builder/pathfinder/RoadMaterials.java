package com.houseofel.builder.pathfinder;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;

import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What a road is built from, now that the player supplies it (Kyle, 2026-10-11: "the
 * materials used here is so ridiculous" — no more conjured blocks). Blocks are grouped into
 * {@link Part}s, one checklist line each; a part accepts any block of its style's mix
 * ("mixes adapt"), so the player can supply just one kind.
 *
 * <p>Where the designed block is in the chest it is used; otherwise another block of the
 * same part, keeping the designed block's shape (a stair stays a stair facing the same
 * way, a fence keeps its joins). A dirt path is paid for with dirt.
 */
public final class RoadMaterials {

    public enum Part {
        SURFACE("Road surface"),
        STAIRS("Stairs"),
        SLABS("Half-steps"),
        DECK("Bridge deck"),
        EDGES("Deck edges"),
        RAILINGS("Railings"),
        PILLARS("Pillars"),
        LADDERS("Ladders"),
        WALLS("Walls"),
        FILL("Fill");

        private final String label;

        Part(String label) {
            this.label = label;
        }

        public String label() { return label; }
    }

    /** Natural ground the Helper digs up that is also fine as fill under a road. */
    static final Set<Material> FILL_ANY = Set.of(Material.DIRT, Material.COARSE_DIRT, Material.ROOTED_DIRT,
            Material.COBBLESTONE, Material.STONE, Material.COBBLED_DEEPSLATE, Material.DEEPSLATE,
            Material.ANDESITE, Material.DIORITE, Material.GRANITE, Material.TUFF, Material.GRAVEL,
            Material.SANDSTONE, Material.RED_SANDSTONE, Material.TERRACOTTA, Material.MUD, Material.PACKED_MUD,
            Material.CLAY);

    private RoadMaterials() {}

    /** The item that pays for placing {@code block}: a dirt path is made from dirt. */
    public static Material itemFor(Material block) {
        return block == Material.DIRT_PATH ? Material.DIRT : block;
    }

    /** Every item a part accepts for this style, the style's main choice first. */
    public static Map<Part, Set<Material>> accepted(PathStyle style) {
        PathStyle.Road r = style.road();
        PathStyle.Bridge b = style.bridge();
        Map<Part, Set<Material>> out = new EnumMap<>(Part.class);
        Set<Material> surface = new LinkedHashSet<>();
        add(surface, r.surface());
        if (r.kerb() != null) add(surface, r.kerb());
        if (r.accent() != null) surface.add(itemFor(r.accent().material()));
        out.put(Part.SURFACE, surface);
        Set<Material> stairs = new LinkedHashSet<>();
        add(stairs, r.stairs());
        out.put(Part.STAIRS, stairs);
        Set<Material> slabs = new LinkedHashSet<>();
        add(slabs, r.slab());
        out.put(Part.SLABS, slabs);
        Set<Material> deck = new LinkedHashSet<>();
        add(deck, b.deck());
        out.put(Part.DECK, deck);
        Set<Material> edges = new LinkedHashSet<>();
        add(edges, b.deckEdge());
        out.put(Part.EDGES, edges);
        Set<Material> railings = new LinkedHashSet<>();
        add(railings, b.railing());
        if (b.railPost() != null) railings.add(b.railPost());
        out.put(Part.RAILINGS, railings);
        Set<Material> pillars = new LinkedHashSet<>();
        add(pillars, b.pillar());
        if (b.footing() != null) add(pillars, b.footing());
        if (b.nearWater() != null) add(pillars, b.nearWater());
        if (b.caps() != null) pillars.add(b.caps());
        out.put(Part.PILLARS, pillars);
        out.put(Part.LADDERS, Set.of(Material.LADDER));
        Set<Material> walls = new LinkedHashSet<>();
        add(walls, b.deck());
        walls.removeIf(m -> m.name().endsWith("_SLAB"));
        out.put(Part.WALLS, walls);
        Set<Material> fill = new LinkedHashSet<>();
        fill.add(itemFor(r.subgrade()));
        fill.addAll(FILL_ANY);
        out.put(Part.FILL, fill);
        return out;
    }

    private static void add(Set<Material> into, Palette palette) {
        for (Palette.Entry e : palette.entries()) into.add(itemFor(e.material()));
    }

    /**
     * The block to place when {@code use} stands in for the designed {@code wanted}: the
     * same shape and joins where the two block types share them, otherwise {@code use} as is.
     * A dirt path stays a dirt path whichever dirt paid for it.
     */
    public static BlockData substitute(BlockData wanted, Material use) {
        if (wanted.getMaterial() == use || itemFor(wanted.getMaterial()) == use) return wanted;
        String full = wanted.getAsString();
        int bracket = full.indexOf('[');
        if (bracket >= 0) {
            try {
                return Bukkit.createBlockData(use, full.substring(bracket));
            } catch (IllegalArgumentException ignored) {
                // Different properties (a fence for a wall): fall back to the plain block.
            }
        }
        return use.createBlockData();
    }

    /** Readable list of a part's blocks for the Helper to ask for: "sandstone, sand or birch planks". */
    public static String describe(Set<Material> materials) {
        List<String> names = materials.stream().limit(4)
                .map(m -> m.name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ')).toList();
        String more = materials.size() > 4 ? " or similar" : "";
        if (names.size() == 1) return names.getFirst() + more;
        return String.join(", ", names.subList(0, names.size() - 1)) + " or " + names.getLast() + more;
    }
}
