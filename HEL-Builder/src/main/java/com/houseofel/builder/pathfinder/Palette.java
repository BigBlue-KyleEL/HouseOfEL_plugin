package com.houseofel.builder.pathfinder;

import org.bukkit.Material;

import java.util.ArrayList;
import java.util.List;

/**
 * A weighted mix of blocks for one part of a road or bridge — "mostly cobblestone, some
 * mossy, a little gravel" (Kyle, 2026-10-09: several blocks per part, not one).
 *
 * <p>The pick is <b>fixed by position</b>: a hash of (x, y, z) plus a per-part salt, never
 * a random roll. The same spot always gets the same block, so a resumed job or a rebuilt
 * stretch matches what was there before, and two parts at the same spot (surface and kerb)
 * don't move in lockstep because their salts differ. Pure, unit-tested.
 */
public record Palette(List<Entry> entries, int totalWeight) {

    public record Entry(Material material, int weight) {}

    /** {@code totalWeight} is always recomputed from the entries, whatever is passed. */
    public Palette {
        if (entries.isEmpty()) throw new IllegalArgumentException("empty palette");
        entries = List.copyOf(entries);
        totalWeight = entries.stream().mapToInt(Entry::weight).sum();
    }

    /** {@code of(STONE_BRICKS, 7, CRACKED_STONE_BRICKS, 2, ...)} — the first entry is the main block. */
    public static Palette of(Object... materialWeightPairs) {
        if (materialWeightPairs.length % 2 != 0) throw new IllegalArgumentException("material/weight pairs");
        List<Entry> entries = new ArrayList<>();
        int total = 0;
        for (int i = 0; i < materialWeightPairs.length; i += 2) {
            Material material = (Material) materialWeightPairs[i];
            int weight = (Integer) materialWeightPairs[i + 1];
            if (weight <= 0) throw new IllegalArgumentException("weight must be positive");
            entries.add(new Entry(material, weight));
            total += weight;
        }
        return new Palette(entries, total);
    }

    /** A palette of just one block. */
    public static Palette only(Material material) {
        return of(material, 1);
    }

    /** The main block — the first, and the one a single-block caller should use. */
    public Material main() {
        return entries.getFirst().material();
    }

    public boolean contains(Material material) {
        for (Entry entry : entries) {
            if (entry.material() == material) return true;
        }
        return false;
    }

    /** The block for this world position. Deterministic: same inputs, same block, always. */
    public Material pick(int x, int y, int z, int salt) {
        if (entries.size() == 1) return main();
        long roll = Math.floorMod(hash(x, y, z, salt), (long) totalWeight);
        for (Entry entry : entries) {
            roll -= entry.weight();
            if (roll < 0) return entry.material();
        }
        return main();
    }

    /** SplitMix64-style mixing of the position and salt; spreads neighbouring blocks well. */
    static long hash(int x, int y, int z, int salt) {
        long h = x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL ^ z * 0x165667B19E3779F9L ^ salt * 0xD6E8FEB86659FD93L;
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return h ^ (h >>> 31);
    }
}
