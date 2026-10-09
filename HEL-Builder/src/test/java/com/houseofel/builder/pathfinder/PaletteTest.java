package com.houseofel.builder.pathfinder;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaletteTest {

    private static final Palette COBBLE = Palette.of(
            Material.COBBLESTONE, 7, Material.MOSSY_COBBLESTONE, 2, Material.GRAVEL, 1);

    @Test
    void samePositionAlwaysGetsTheSameBlock() {
        for (int x = -50; x < 50; x += 7) {
            for (int z = -50; z < 50; z += 11) {
                Material first = COBBLE.pick(x, 64, z, 1);
                for (int again = 0; again < 5; again++) assertEquals(first, COBBLE.pick(x, 64, z, 1));
            }
        }
    }

    @Test
    void rebuildOfAFreshPaletteMatches() {
        // A resumed job builds new Palette objects; the picks must not depend on the instance.
        Palette again = Palette.of(Material.COBBLESTONE, 7, Material.MOSSY_COBBLESTONE, 2, Material.GRAVEL, 1);
        for (int i = 0; i < 500; i++) assertEquals(COBBLE.pick(i, 70, -i, 3), again.pick(i, 70, -i, 3));
    }

    @Test
    void weightsRoughlyHoldAndTheMainBlockDominates() {
        Map<Material, Integer> counts = new EnumMap<>(Material.class);
        int samples = 0;
        for (int x = 0; x < 100; x++) {
            for (int z = 0; z < 100; z++) {
                counts.merge(COBBLE.pick(x, 64, z, 1), 1, Integer::sum);
                samples++;
            }
        }
        double main = counts.get(Material.COBBLESTONE) / (double) samples;
        double mossy = counts.get(Material.MOSSY_COBBLESTONE) / (double) samples;
        double gravel = counts.get(Material.GRAVEL) / (double) samples;
        assertEquals(0.7, main, 0.03, "main block about 70%");
        assertEquals(0.2, mossy, 0.03, "mossy about 20%");
        assertEquals(0.1, gravel, 0.03, "gravel about 10%");
        assertTrue(main > mossy + gravel, "main dominates");
    }

    @Test
    void differentPartsAtOneSpotDontMoveInLockstep() {
        int differ = 0;
        for (int i = 0; i < 400; i++) {
            if (COBBLE.pick(i, 64, i * 3, RoadSurface.SALT_SURFACE) != COBBLE.pick(i, 64, i * 3, RoadSurface.SALT_KERB)) differ++;
        }
        assertTrue(differ > 50, "salts change the pick");
    }

    @Test
    void neighboursAreMixedNotStriped() {
        // A run of 40 blocks down a road should not be one block type.
        int changes = 0;
        Material previous = null;
        for (int x = 0; x < 40; x++) {
            Material m = COBBLE.pick(x, 64, 0, 1);
            if (previous != null && m != previous) changes++;
            previous = m;
        }
        assertTrue(changes >= 5, "mixed along a line: " + changes);
    }

    @Test
    void singleBlockPaletteAlwaysReturnsIt() {
        Palette only = Palette.only(Material.STONE_BRICKS);
        assertEquals(Material.STONE_BRICKS, only.main());
        assertEquals(Material.STONE_BRICKS, only.pick(12, 3, 4, 9));
        assertNotEquals(0, only.totalWeight());
    }
}
