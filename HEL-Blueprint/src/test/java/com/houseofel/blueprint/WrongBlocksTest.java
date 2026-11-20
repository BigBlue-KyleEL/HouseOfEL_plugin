package com.houseofel.blueprint;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.zip.GZIPOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class WrongBlocksTest {

    @TempDir
    Path dir;

    static Path resource(String name) {
        try {
            return Path.of(WrongBlocksTest.class.getResource("/" + name).toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The live world: normalised states by position; anything else is air. */
    static final class FakeLive implements WrongBlocks.Live {
        final Map<List<Integer>, String> blocks = new HashMap<>();

        FakeLive set(int x, int y, int z, String state) {
            blocks.put(List.of(x, y, z), StateNorm.norm(state));
            return this;
        }

        @Override
        public String name(int x, int y, int z) {
            String s = blocks.get(List.of(x, y, z));
            return s == null || s.equals(StateNorm.AIR) ? null : StateNorm.name(s);
        }

        @Override
        public String state(int x, int y, int z) {
            return blocks.get(List.of(x, y, z));
        }

        /** The live world exactly as the design (every non-air design block placed). */
        static FakeLive asDesigned(Design d) {
            FakeLive l = new FakeLive();
            for (int y = d.oy; y < d.oy + d.sy; y++) {
                for (int z = d.oz; z < d.oz + d.sz; z++) {
                    for (int x = d.ox; x < d.ox + d.sx; x++) {
                        String s = d.at(x, y, z);
                        if (s != null && !d.isAir(s)) {
                            l.blocks.put(List.of(x, y, z), s);
                        }
                    }
                }
            }
            return l;
        }
    }

    static final WrongBlocks.Settings S = WrongBlocks.Settings.DEFAULT;
    static final java.util.function.Predicate<String> IGNORE =
            WrongBlocks.ignoreMatcher(S.removeIgnore(), tag -> tag.equals("minecraft:flowers") ? Set.of("minecraft:poppy") : Set.of());

    static Design witch() throws Exception {
        return Design.read(resource("Witch_s_Reach.design.json.gz"));
    }

    // ------------------------------------------------------------------ normalisation parity with share-diff

    @Test
    void normMatchesShareDiffOnTheSharedFixture() throws Exception {
        // tools/holoprint/test/fixture/norm-parity.json: inputs and tile-diff norm()'s outputs (test_wrongblock_data.py
        // checks the Python side against the same file).
        Path file = Path.of("..", "tools", "holoprint", "test", "fixture", "norm-parity.json");
        JsonArray cases = JsonParser.parseString(Files.readString(file)).getAsJsonArray();
        assertTrue(cases.size() >= 20);
        for (JsonElement c : cases) {
            String in = c.getAsJsonObject().get("in").getAsString();
            assertEquals(c.getAsJsonObject().get("out").getAsString(), StateNorm.norm(in), in);
        }
    }

    @Test
    void normSortsPropertiesByName() {
        assertEquals("minecraft:oak_door[facing=north,half=upper,hinge=left,open=false]",
                StateNorm.norm("minecraft:oak_door[open=false,powered=true,hinge=left,half=upper,facing=north]"));
        assertEquals("minecraft:x[a=1,a0=2]", StateNorm.norm("minecraft:x[a0=2,a=1]"), "by name, not by the whole string");
    }

    // ------------------------------------------------------------------ design file

    @Test
    void designFileRoundTrip() throws Exception {
        String[] pal = {null, "minecraft:air", "minecraft:stone", "minecraft:oak_log[axis=x]"};
        int[] cells = {1, 2, 3, 0, 2, 2, 1, 3};      // 2x2x2, order y, z, x
        Design d = new Design(5, 60, -7, 2, 2, 2, pal, cells);
        Path f = dir.resolve("T.design.json.gz");
        try (Writer w = new OutputStreamWriter(new GZIPOutputStream(Files.newOutputStream(f)), StandardCharsets.UTF_8)) {
            w.write(d.toJson().toString());
        }
        Design back = Design.read(f);
        for (int y = 60; y < 62; y++) {
            for (int z = -7; z < -5; z++) {
                for (int x = 5; x < 7; x++) {
                    assertEquals(d.at(x, y, z), back.at(x, y, z));
                }
            }
        }
        assertEquals("minecraft:stone", back.at(6, 60, -7));
        assertEquals("minecraft:oak_log[axis=x]", back.at(5, 60, -6));
        assertNull(back.at(6, 60, -6), "palette 0 = outside every region");
        assertNull(back.at(4, 60, -7), "outside the box");
        assertThrows(IllegalArgumentException.class, () -> new Design(0, 0, 0, 2, 2, 2, pal, new int[]{1}));
        assertThrows(IllegalArgumentException.class, () -> new Design(0, 0, 0, 1, 1, 1, pal, new int[]{9}));
    }

    // ------------------------------------------------------------------ rotated tile

    @Test
    void rotatedFixtureDesignIsWorldAligned() throws Exception {
        // test_share_diff's fixture placed CLOCKWISE_180 at (10, 64, 20), hand-checked positions.
        Design d = Design.read(resource("rotation-fixture-cw180.design.json.gz"));
        assertEquals("minecraft:oak_stairs[facing=west,half=bottom,shape=outer_left,waterlogged=false]", d.at(10, 64, 20));
        assertEquals("minecraft:oak_log[axis=x]", d.at(9, 64, 20));
        assertEquals("minecraft:stone", d.at(10, 65, 19));
        assertEquals("minecraft:oak_sign[rotation=9,waterlogged=false]", d.at(10, 65, 18));

        // The log was built facing the wrong way: red. The stone isn't there yet: nothing (the hologram shows it).
        FakeLive live = FakeLive.asDesigned(d).set(9, 64, 20, "minecraft:oak_log[axis=z]");
        live.blocks.remove(List.of(10, 65, 19));
        List<WrongBlocks.Hit> hits = WrongBlocks.check(d, BlueprintView.DEFAULT, 10, 64, 20, 12, live, IGNORE, 48);
        assertEquals(List.of(new WrongBlocks.Hit(9, 64, 20, WrongBlocks.Kind.WRONG, hits.getFirst().distSq())), hits);
    }

    @Test
    void witchsReachIsCheckedInItsRotatedBox() throws Exception {
        Design d = witch();
        assertEquals(List.of(1672, 69, -5886, 33, 34, 37), List.of(d.ox, d.oy, d.oz, d.sx, d.sy, d.sz),
                "CLOCKWISE_180 at 1704 69 -5850: the box runs to -x and -z of the share origin");
        FakeLive live = FakeLive.asDesigned(d);
        assertTrue(WrongBlocks.check(d, BlueprintView.DEFAULT, 1690, 80, -5870, 32, live, IGNORE, 10_000).isEmpty(),
                "built exactly as designed: nothing to show");
    }

    // ------------------------------------------------------------------ categories

    /** A design cell of this kind near (1690, 80, -5870). */
    static int[] cell(Design d, boolean air) {
        for (int y = 75; y < 90; y++) {
            for (int z = -5875; z < -5865; z++) {
                for (int x = 1685; x < 1695; x++) {
                    String s = d.at(x, y, z);
                    if (s != null && d.isAir(s) == air) {
                        return new int[]{x, y, z};
                    }
                }
            }
        }
        throw new AssertionError("no " + (air ? "air" : "block") + " cell");
    }

    @Test
    void categoriesAndTheIgnoreList() throws Exception {
        Design d = witch();
        int[] block = cell(d, false);
        int[] air = cell(d, true);
        FakeLive live = FakeLive.asDesigned(d);

        live.set(block[0], block[1], block[2], "minecraft:podzol[snowy=false]");     // wrong block: red
        live.set(air[0], air[1], air[2], "minecraft:stone");                          // should be air: orange
        List<WrongBlocks.Hit> hits = WrongBlocks.check(d, BlueprintView.DEFAULT, 1690, 80, -5870, 12, live, IGNORE, 48);
        assertEquals(Map.of(List.of(block[0], block[1], block[2]), WrongBlocks.Kind.WRONG,
                        List.of(air[0], air[1], air[2]), WrongBlocks.Kind.REMOVE),
                Map.of(List.of(hits.get(0).x(), hits.get(0).y(), hits.get(0).z()), hits.get(0).kind(),
                        List.of(hits.get(1).x(), hits.get(1).y(), hits.get(1).z()), hits.get(1).kind()));
        assertEquals(2, hits.size());

        // Loose plants where the design wants air don't count, by id or by tag.
        live.set(air[0], air[1], air[2], "minecraft:short_grass");
        assertEquals(1, WrongBlocks.check(d, BlueprintView.DEFAULT, 1690, 80, -5870, 12, live, IGNORE, 48).size());
        live.set(air[0], air[1], air[2], "minecraft:poppy");
        assertEquals(1, WrongBlocks.check(d, BlueprintView.DEFAULT, 1690, 80, -5870, 12, live, IGNORE, 48).size());

        // Only volatile properties differ (grass under snow, leaves' distance): not wrong.
        String want = d.at(block[0], block[1], block[2]);
        live.set(block[0], block[1], block[2], want.contains("[") ? want.replace("]", ",distance=3]") : want + "[snowy=true]");
        live.set(air[0], air[1], air[2], "minecraft:air");
        assertTrue(WrongBlocks.check(d, BlueprintView.DEFAULT, 1690, 80, -5870, 12, live, IGNORE, 48).isEmpty());

        // Live air where the design has a block: nothing (the ghost is visible there).
        live.blocks.remove(List.of(block[0], block[1], block[2]));
        assertTrue(WrongBlocks.check(d, BlueprintView.DEFAULT, 1690, 80, -5870, 12, live, IGNORE, 48).isEmpty());
    }

    @Test
    void ignoreMatcherTakesIdsWithOrWithoutNamespaceAndTags() {
        var m = WrongBlocks.ignoreMatcher(List.of("fern", "minecraft:snow", "#flowers", " "), tag ->
                tag.equals("minecraft:flowers") ? Set.of("minecraft:dandelion") : Set.of());
        assertTrue(m.test("minecraft:fern"));
        assertTrue(m.test("minecraft:snow"));
        assertTrue(m.test("minecraft:dandelion"));
        assertFalse(m.test("minecraft:snow_block"));
        assertFalse(m.test("minecraft:stone"));
    }

    // ------------------------------------------------------------------ layers

    @Test
    void onlyTheLayersTheHologramShowsAreChecked() throws Exception {
        Design d = witch();
        FakeLive live = new FakeLive();
        // Stone in every design-air cell of three layers: 10, 11 and 12 (Y 79, 80, 81).
        for (int y = 79; y <= 81; y++) {
            for (int z = -5876; z <= -5864; z++) {
                for (int x = 1684; x <= 1696; x++) {
                    if (d.isAir(String.valueOf(d.at(x, y, z)))) {
                        live.set(x, y, z, "minecraft:stone");
                    }
                }
            }
        }
        int h = d.sy;
        BlueprintView all = BlueprintView.DEFAULT;
        BlueprintView single11 = all.setLayer(11, h);
        BlueprintView upTo11 = single11.mode(BlueprintView.Mode.UP_TO);
        Set<Integer> ys = ys(WrongBlocks.check(d, all, 1690, 80, -5870, 12, live, IGNORE, 10_000));
        assertEquals(Set.of(79, 80, 81), ys);
        assertEquals(Set.of(80), ys(WrongBlocks.check(d, single11, 1690, 80, -5870, 12, live, IGNORE, 10_000)));
        assertEquals(Set.of(79, 80), ys(WrongBlocks.check(d, upTo11, 1690, 80, -5870, 12, live, IGNORE, 10_000)));
        // A layer past the top is clamped like the hologram does.
        assertTrue(all.setLayer(500, h).showsLayer(h - 1, h));
    }

    private static Set<Integer> ys(List<WrongBlocks.Hit> hits) {
        return Set.copyOf(hits.stream().map(WrongBlocks.Hit::y).toList());
    }

    // ------------------------------------------------------------------ cap, order, box

    @Test
    void capKeepsTheNearestFirstAndTheCubeIsClampedToTheBox() throws Exception {
        Design d = witch();
        FakeLive live = new FakeLive();
        for (int y = d.oy; y < d.oy + d.sy; y++) {
            for (int z = d.oz; z < d.oz + d.sz; z++) {
                for (int x = d.ox; x < d.ox + d.sx; x++) {
                    if (d.isAir(String.valueOf(d.at(x, y, z)))) {
                        live.set(x, y, z, "minecraft:dirt");
                    }
                }
            }
        }
        double px = 1690.3;
        double py = 80;
        double pz = -5870.6;
        List<WrongBlocks.Hit> all = WrongBlocks.check(d, BlueprintView.DEFAULT, px, py, pz, 12, live, IGNORE, Integer.MAX_VALUE);
        List<WrongBlocks.Hit> capped = WrongBlocks.check(d, BlueprintView.DEFAULT, px, py, pz, 12, live, IGNORE, 48);
        assertEquals(48, capped.size());
        assertEquals(all.subList(0, 48), capped, "the 48 nearest");
        for (int i = 1; i < capped.size(); i++) {
            assertTrue(capped.get(i - 1).distSq() <= capped.get(i).distSq());
        }
        for (WrongBlocks.Hit h : all) {
            assertTrue(Math.abs(h.x() - 1690) <= 12 && Math.abs(h.y() - 80) <= 12 && Math.abs(h.z() + 5871) <= 12, h.toString());
            assertTrue(d.contains(h.x(), h.y(), h.z()));
        }
        // Standing outside the box near its edge: only the box part of the cube.
        assertTrue(WrongBlocks.check(d, BlueprintView.DEFAULT, 1650, 80, -5870, 12, live, IGNORE, 10_000).isEmpty());
        assertFalse(WrongBlocks.check(d, BlueprintView.DEFAULT, 1662, 80, -5870, 12, live, IGNORE, 10_000).isEmpty());
    }

    // ------------------------------------------------------------------ outline points

    @Test
    void outlineIsCornersAndEdgeMidpointsSharedOnce() {
        List<WrongBlocks.Hit> one = List.of(new WrongBlocks.Hit(0, 0, 0, WrongBlocks.Kind.WRONG, 0));
        Map<WrongBlocks.Point, WrongBlocks.Kind> p = WrongBlocks.outline(one);
        assertEquals(20, p.size(), "8 corners + 12 edge midpoints");
        assertTrue(p.containsKey(new WrongBlocks.Point(0, 0, 0)));
        assertTrue(p.containsKey(new WrongBlocks.Point(2, 2, 2)));
        assertTrue(p.containsKey(new WrongBlocks.Point(1, 0, 0)), "edge midpoint");
        assertFalse(p.containsKey(new WrongBlocks.Point(1, 1, 0)), "no face centres");
        // Two neighbours share a face: its 4 corners and 4 edge midpoints only once; the nearer one's kind wins.
        List<WrongBlocks.Hit> two = List.of(new WrongBlocks.Hit(0, 0, 0, WrongBlocks.Kind.WRONG, 0),
                new WrongBlocks.Hit(1, 0, 0, WrongBlocks.Kind.REMOVE, 1));
        Map<WrongBlocks.Point, WrongBlocks.Kind> q = WrongBlocks.outline(two);
        assertEquals(32, q.size());
        assertEquals(WrongBlocks.Kind.WRONG, q.get(new WrongBlocks.Point(2, 0, 0)));
        assertEquals(WrongBlocks.Kind.REMOVE, q.get(new WrongBlocks.Point(4, 0, 0)));
    }

    @Test
    void countsPerKind() {
        assertEquals(Map.of(WrongBlocks.Kind.WRONG, 2, WrongBlocks.Kind.REMOVE, 1), WrongBlocks.count(List.of(
                new WrongBlocks.Hit(0, 0, 0, WrongBlocks.Kind.WRONG, 0), new WrongBlocks.Hit(1, 0, 0, WrongBlocks.Kind.WRONG, 0),
                new WrongBlocks.Hit(2, 0, 0, WrongBlocks.Kind.REMOVE, 0))));
    }

    // ------------------------------------------------------------------ menu toggle, views.json, tiles.json

    @Test
    void toggleIsPerTileAndRoundTripsThroughViewsJson() throws Exception {
        UUID p = UUID.randomUUID();
        ViewStore s = new ViewStore();
        assertTrue(BlueprintView.DEFAULT.wrongBlocks(), "on by default");
        s.put(p, "Witch's Reach", BlueprintView.DEFAULT.toggleWrongBlocks());
        Path f = dir.resolve("views.json");
        s.write(f);
        ViewStore back = ViewStore.read(f);
        assertFalse(back.get(p, "Witch's Reach").wrongBlocks());
        assertTrue(back.get(p, "NightShade Spore").wrongBlocks(), "other builds keep theirs");
        assertTrue(Files.readString(f).contains("\"wrongBlocks\": false"));
        // A views.json from before this has no wrongBlocks: on.
        assertTrue(ViewStore.fromJson("{\"players\": {\"" + p + "\": {\"layer\": 2, \"mode\": \"single\"}}}").get(p).wrongBlocks());
        assertEquals("Show wrong blocks", BlueprintForm.wrongBlocksLabel(back.get(p, "Witch's Reach")));
        assertEquals("Hide wrong blocks", BlueprintForm.wrongBlocksLabel(BlueprintView.DEFAULT));
        // Other controls keep the switch.
        BlueprintView off = BlueprintView.DEFAULT.toggleWrongBlocks();
        assertFalse(off.layerUp(10).opacityDown().toggle().mode(BlueprintView.Mode.UP_TO).showAll().wrongBlocks());
    }

    @Test
    void tilesJsonDesignField() {
        TileCatalog c = TileCatalog.parse("""
                {"tiles": {
                  "Witch's Reach": {"origin": [1672, 69, -5886], "size": [33, 34, 37], "pack": "w.mcpack",
                                    "design": "Witch_s_Reach.design.json.gz"},
                  "Old": {"origin": [0, 0, 0], "size": [1, 1, 1]},
                  "Bad": {"origin": [0, 0, 0], "size": [1, 1, 1], "design": "../x.gz"}}}""");
        assertEquals("Witch_s_Reach.design.json.gz", c.design("Witch's Reach"));
        assertNull(c.design("Old"), "old tiles: no outlines");
        assertNull(c.get("Bad"));
        assertTrue(c.problems().getFirst().contains("design must be a plain file name"));
    }
}
