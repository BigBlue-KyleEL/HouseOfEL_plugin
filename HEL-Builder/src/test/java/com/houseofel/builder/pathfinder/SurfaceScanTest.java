package com.houseofel.builder.pathfinder;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SurfaceScanTest {

    /** A hand-built column: stone below {@code ground}, then whatever's set above. */
    private static final class Column implements SurfaceScan.ColumnAccess {
        final Map<Integer, Material> blocks = new HashMap<>();
        final Set<Integer> persistent = new HashSet<>();
        boolean leavesNearTop;
        boolean badlands;
        final int ground;

        Column(int ground, Material top) {
            this.ground = ground;
            blocks.put(ground, top);
        }

        Column set(int y, Material m) {
            blocks.put(y, m);
            return this;
        }

        @Override public Material type(int y) {
            return blocks.getOrDefault(y, y < ground ? Material.STONE : Material.AIR);
        }
        @Override public boolean persistentLeaves(int y) { return persistent.contains(y); }
        @Override public boolean naturalLeavesNear(int y) { return leavesNearTop; }
        @Override public boolean inBadlands(int y) { return badlands; }

        TerrainColumn scan(int top) {
            return SurfaceScan.scan(this, top, -64, y -> false);
        }
    }

    @Test
    void openGrassIsGround() {
        TerrainColumn c = new Column(64, Material.GRASS_BLOCK).set(65, Material.SHORT_GRASS).scan(64);
        assertEquals(64, c.groundY());
        assertFalse(c.isWater());
        assertFalse(c.obstacle());
    }

    @Test
    void treeTrunkIsNotGround() {
        Column column = new Column(64, Material.GRASS_BLOCK);
        for (int y = 65; y <= 70; y++) column.set(y, Material.OAK_LOG);
        column.set(71, Material.OAK_LEAVES);
        column.leavesNearTop = true;
        TerrainColumn c = column.scan(70); // NO_LEAVES heightmap tops out on the trunk
        assertEquals(64, c.groundY(), "the ground is under the tree");
        assertFalse(c.obstacle(), "a real tree is cleared, not routed round");
    }

    @Test
    void logPillarWithoutLeavesIsABuild() {
        Column column = new Column(64, Material.GRASS_BLOCK);
        for (int y = 65; y <= 67; y++) column.set(y, Material.SPRUCE_LOG);
        TerrainColumn c = column.scan(67);
        assertEquals(64, c.groundY());
        assertTrue(c.obstacle(), "no leaves near the top: a cabin wall, not a tree");
    }

    @Test
    void hedgeOfPlacedLeavesIsABuild() {
        Column column = new Column(64, Material.GRASS_BLOCK).set(65, Material.OAK_LEAVES);
        column.persistent.add(65);
        assertTrue(column.scan(65).obstacle());
    }

    @Test
    void houseRoofIsAnObstacle() {
        Column column = new Column(64, Material.GRASS_BLOCK);
        column.set(65, Material.OAK_PLANKS).set(66, Material.AIR).set(69, Material.OAK_STAIRS);
        assertTrue(column.scan(69).obstacle());
    }

    @Test
    void railOnGrassIsCaughtByTheHeadroomCheck() {
        // Rails have no collision, so the heightmap stops on the grass under them.
        TerrainColumn c = new Column(64, Material.GRASS_BLOCK).set(65, Material.RAIL).scan(64);
        assertEquals(64, c.groundY());
        assertTrue(c.obstacle());
    }

    @Test
    void riverRecordsWaterAndRiverbed() {
        Column column = new Column(58, Material.SAND);
        for (int y = 59; y <= 62; y++) column.set(y, Material.WATER);
        column.set(60, Material.SEAGRASS);
        TerrainColumn c = column.scan(62);
        assertEquals(62, c.waterTop());
        assertEquals(58, c.groundY());
        assertTrue(c.isWater());
        assertFalse(c.obstacle());
    }

    @Test
    void frozenRiverStillCountsAsWater() {
        Column column = new Column(60, Material.GRAVEL).set(61, Material.WATER).set(62, Material.ICE);
        TerrainColumn c = column.scan(62);
        assertEquals(62, c.waterTop());
        assertEquals(60, c.groundY());
    }

    @Test
    void buriedChestMakesTheColumnAnObstacle() {
        Column column = new Column(64, Material.SAND);
        TerrainColumn c = SurfaceScan.scan(column, 64, -64, y -> y == 61);
        assertTrue(c.obstacle(), "Rule 30: a buried treasure chest is never dug up");
        TerrainColumn deep = SurfaceScan.scan(column, 64, -64, y -> y == 40);
        assertFalse(deep.obstacle(), "far below the deepest cut it doesn't matter");
    }

    @Test
    void badlandsTerracottaIsGroundOnlyInBadlands() {
        Column column = new Column(80, Material.ORANGE_TERRACOTTA);
        assertTrue(column.scan(80).obstacle());
        column.badlands = true;
        assertFalse(column.scan(80).obstacle());
    }

    @Test
    void inspectionNamesWhatIsInTheWay() {
        Column lantern = new Column(64, Material.GRASS_BLOCK).set(65, Material.LANTERN);
        SurfaceScan.Inspection seen = SurfaceScan.inspect(lantern, 65, -64, y -> false);
        assertEquals(Material.LANTERN, seen.blocker());
        assertEquals(65, seen.blockerY());

        Column chest = new Column(64, Material.GRASS_BLOCK).set(65, Material.CHEST);
        SurfaceScan.Inspection chestSeen = SurfaceScan.inspect(chest, 65, -64, y -> y == 65);
        assertEquals(Material.CHEST, chestSeen.blocker());

        Column buried = new Column(64, Material.SAND).set(62, Material.CHEST);
        SurfaceScan.Inspection buriedSeen = SurfaceScan.inspect(buried, 64, -64, y -> y == 62);
        assertEquals(Material.CHEST, buriedSeen.blocker(), "a buried chest is named too");
        assertEquals(62, buriedSeen.blockerY());

        SurfaceScan.Inspection clear = SurfaceScan.inspect(new Column(64, Material.GRASS_BLOCK), 64, -64, y -> false);
        assertEquals(null, clear.blocker());
        assertFalse(clear.column().obstacle());
    }

    @Test
    void lavaIsNeverAWayThrough() {
        assertTrue(new Column(30, Material.LAVA).scan(30).obstacle());
    }
}
