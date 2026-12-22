package com.houseofel.blueprintext;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class SlimPackTest {

    @TempDir
    Path dir;

    private static final List<String> STEPS = List.of("0.4", "0.5", "0.6", "0.7", "0.8", "0.9", "1");
    private static final String RC = "render_controllers/holoprint.hologram.render_controllers.json";
    private static final String INFO = "ui/holoprint_info_screen.json";
    /** The parts of HoloPrint's info screen that show the layer diagrams, as in the real packs. */
    private static final String INFO_SCREEN = """
            {"namespace": "holoprint:info_screen",
             "structure_section_content_base@section": {"$heading|default": "x", "$diagram_property_bag|default": "Error",
               "controls": [{"heading@section_heading": {"text": "$heading"}},
                 {"diagram_and_material_list_wrapper": {"type": "stack_panel", "controls": [
                   {"diagram_background": {"type": "image", "texture": "textures/holoprint/ui/white_circle", "controls": [
                     {"diagram": {"type": "image", "texture": "#texture", "property_bag": "$diagram_property_bag"}}]}},
                   {"material_lists_wrapper": {"type": "panel", "controls": "$material_lists"}}]}}]},
             "structure_0_section_content@structure_section_content_base": {"$heading": "h", "$structure_height_plus_1": 3,
               "$diagram_property_bag": {"#layer_0": "textures/holoprint/ui/layer_diagram_0",
                 "#layer_1": "textures/holoprint/ui/layer_diagram_1", "#layer_2": "textures/holoprint/ui/layer_diagram_2"}}}
            """;
    private static final String ENTITY = "entity/houseofel_blueprint.entity.json";

    /** PackRewriterTest's pack with HoloPrint's real 7-step opacity wiring. */
    private static Map<String, byte[]> fixture() {
        Map<String, byte[]> f = PackRewriterTest.fixture();
        JsonObject rc = PackRewriter.parse(f.get(RC)).getAsJsonObject();
        JsonObject hologram = rc.getAsJsonObject("render_controllers").getAsJsonObject("controller.render.holoprint.hologram");
        JsonArray all = new JsonArray();
        STEPS.forEach(s -> all.add("Texture.hologram_opacity_" + s));
        JsonObject textures = new JsonObject();
        textures.add("Array.textures", all);
        JsonObject arrays = new JsonObject();
        arrays.add("textures", textures);
        hologram.add("arrays", arrays);
        JsonArray draw = new JsonArray();
        draw.add("Array.textures[v.hologram.texture_index]");
        hologram.add("textures", draw);
        f.put(RC, PackRewriter.toBytes(rc));

        JsonObject entity = PackRewriter.parse(f.get(ENTITY)).getAsJsonObject();
        JsonObject names = description(entity).getAsJsonObject("textures");
        for (int i = 0; i < STEPS.size(); i++) {
            String path = "textures/holoprint/entity/hologram_opacity_" + STEPS.get(i);
            names.addProperty("hologram_opacity_" + STEPS.get(i), path);
            f.put(path + ".png", new byte[]{(byte) i});
        }
        f.put(ENTITY, PackRewriter.toBytes(entity));
        f.put(INFO, INFO_SCREEN.getBytes(StandardCharsets.UTF_8));
        for (int i = 0; i < 3; i++) {
            f.put("textures/holoprint/ui/layer_diagram_" + i + ".png", new byte[]{9, (byte) i});
        }
        return f;
    }

    private static JsonObject description(JsonObject entity) {
        return entity.getAsJsonObject("minecraft:client_entity").getAsJsonObject("description");
    }

    private static Map<String, byte[]> slotCopy() {
        return PackRewriter.rewrite(fixture(), 2).files();
    }

    private static String text(Map<String, byte[]> files, String name) {
        return new String(files.get(name), StandardCharsets.UTF_8);
    }

    private static String pathOf(Map<String, byte[]> files, String prefix) {
        return files.keySet().stream().filter(n -> n.startsWith(prefix)).findFirst().orElseThrow();
    }

    /** The PNG path the pack draws for each opacity value 0..6, followed the way Bedrock does. */
    private static List<String> drawn(Map<String, byte[]> files) {
        JsonObject controllers = PackRewriter.parse(files.get(pathOf(files, "render_controllers/holoprint")))
                .getAsJsonObject().getAsJsonObject("render_controllers");
        String id = controllers.keySet().stream().filter(k -> controllers.getAsJsonObject(k).has("arrays")).findFirst().orElseThrow();
        JsonArray array = controllers.getAsJsonObject(id).getAsJsonObject("arrays").getAsJsonObject("textures").getAsJsonArray("Array.textures");
        assertEquals("Array.textures[v.hologram.texture_index]", controllers.getAsJsonObject(id).getAsJsonArray("textures").get(0).getAsString());
        JsonObject names = description(PackRewriter.parse(files.get(pathOf(files, "entity/"))).getAsJsonObject()).getAsJsonObject("textures");
        List<String> out = new ArrayList<>();
        array.forEach(e -> {
            String path = names.get(e.getAsString().substring("Texture.".length())).getAsString() + ".png";
            assertTrue(files.containsKey(path), path);
            out.add(path.substring(path.lastIndexOf('_') + 1));
        });
        return out;
    }

    private static final List<String> SLIM_STEPS = List.of("0.5.png", "0.5.png", "0.5.png", "0.8.png", "0.8.png", "0.8.png", "1.png");

    /** 4 opacity textures and every layer diagram gone, nothing referring to them, and the rest untouched. */
    private static void assertOnlyTexturesDropped(Map<String, byte[]> full, Map<String, byte[]> slim) {
        Set<String> gone = new TreeSet<>(full.keySet());
        gone.removeAll(slim.keySet());
        assertEquals(4, gone.stream().filter(n -> n.contains("hologram_opacity_")).count(), gone.toString());
        Set<String> diagrams = new TreeSet<>(full.keySet());
        diagrams.removeIf(n -> !n.startsWith("textures/holoprint/ui/layer_diagram_"));
        assertFalse(diagrams.isEmpty());
        assertTrue(gone.containsAll(diagrams));
        assertEquals(4 + diagrams.size(), gone.size(), gone.toString());
        assertTrue(full.keySet().containsAll(slim.keySet()));
        Set<String> changed = new TreeSet<>();
        slim.forEach((n, b) -> {
            if (!java.util.Arrays.equals(b, full.get(n))) {
                changed.add(n);
            }
        });
        assertEquals(Set.of("manifest.json", INFO, pathOf(full, "entity/"), pathOf(full, "render_controllers/holoprint")), changed);
        // The entity differs only in its texture list: scripts (layer, layer_mode, visible, opacity) are the same.
        JsonObject a = description(PackRewriter.parse(full.get(pathOf(full, "entity/"))).getAsJsonObject());
        JsonObject b = description(PackRewriter.parse(slim.get(pathOf(slim, "entity/"))).getAsJsonObject());
        a.remove("textures");
        b.remove("textures");
        assertEquals(a, b);
        assertEquals(PackRewriter.definitions(full).all(), PackRewriter.definitions(slim).all());
        slim.forEach((n, bytes) -> gone.forEach(g -> {
            if (n.endsWith(".json")) {
                assertFalse(PackRewriter.strings(bytes).contains(g.substring(0, g.length() - 4)), n + " still uses " + g);
            }
        }));
    }

    @Test
    void sevenStepsMapOntoLightMediumSolid() {
        assertEquals(List.of(1, 1, 1, 4, 4, 4, 6), Stream.of(0, 1, 2, 3, 4, 5, 6).map(SlimPack::keptStep).toList());
        assertEquals(ViewsFile.View.DEFAULT.opacity(), SlimPack.keptStep(ViewsFile.View.DEFAULT.opacity()));
        assertEquals(ViewsFile.MAX_OPACITY, SlimPack.keptStep(ViewsFile.MAX_OPACITY));
    }

    @Test
    void slimPackDrawsThreeTexturesAndChangesNothingElse() {
        Map<String, byte[]> full = slotCopy();
        assertEquals(STEPS.stream().map(s -> s + ".png").toList(), drawn(full));
        Map<String, byte[]> slim = SlimPack.slim(full);
        assertEquals(SLIM_STEPS, drawn(slim));
        assertOnlyTexturesDropped(full, slim);
    }

    @Test
    void theInfoScreenLosesOnlyThePicture() {
        String s = text(SlimPack.slim(slotCopy()), INFO);
        assertFalse(s.contains("diagram_background") || s.contains("layer_diagram") || s.contains("$diagram_property_bag"), s);
        assertTrue(s.contains("material_lists_wrapper") && s.contains("$structure_height_plus_1") && s.contains("$heading|default"), s);
    }

    @Test
    void diagramsUsedSomewhereElseStayWithTheirTextures() {
        Map<String, byte[]> full = slotCopy();
        full.put("ui/other.json", "{\"a\": {\"texture\": \"textures/holoprint/ui/layer_diagram_1\"}}".getBytes(StandardCharsets.UTF_8));
        Map<String, byte[]> slim = SlimPack.slim(full);
        assertEquals(SLIM_STEPS, drawn(slim));
        assertArrayEquals(full.get(INFO), slim.get(INFO));
        assertTrue(slim.containsKey("textures/holoprint/ui/layer_diagram_1.png"));
    }

    @Test
    void uuidsAreStableAndNeverTheFullOnes() {
        Map<String, byte[]> full = slotCopy();
        String a = text(SlimPack.slim(full), "manifest.json");
        assertEquals(a, text(SlimPack.slim(full), "manifest.json"));
        UUID fullUuid = PackRewriter.slotUuid(UUID.fromString(PackRewriterTest.PACK_UUID), 2);
        UUID slimUuid = SlimPack.uuid(fullUuid);
        assertNotEquals(fullUuid, slimUuid);
        assertNotEquals(slimUuid, SlimPack.uuid(PackRewriter.slotUuid(UUID.fromString(PackRewriterTest.PACK_UUID), 3)));
        JsonObject m = PackRewriter.parse(a.getBytes(StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals(slimUuid.toString(), m.getAsJsonObject("header").get("uuid").getAsString());
        assertTrue(m.getAsJsonObject("header").get("name").getAsString().endsWith("[slot 2] [slim]"));
        String fullModule = PackRewriter.parse(full.get("manifest.json")).getAsJsonObject().getAsJsonArray("modules").get(0)
                .getAsJsonObject().get("uuid").getAsString();
        assertFalse(a.contains(fullModule));
    }

    @Test
    void aPackWiredDifferentlyIsRefusedNotGuessed() {
        // PackRewriterTest's plain fixture has a single opacity texture and no array.
        assertThrows(IllegalArgumentException.class, () -> SlimPack.slim(PackRewriter.rewrite(PackRewriterTest.fixture(), 1).files()));
        Map<String, byte[]> missing = slotCopy();
        missing.remove("textures/holoprint/entity/s2/hologram_opacity_0.4.png");
        assertThrows(IllegalArgumentException.class, () -> SlimPack.slim(missing));
    }

    @Test
    void slimCopiesAreCachedBesideTheFullOnesAndRebuiltOnChange() throws Exception {
        Path source = dir.resolve("T.blueprint.mcpack");
        Files.write(source, PackRewriter.zipBytes(fixture()));
        Path cache = dir.resolve("cache");
        List<String> log = new ArrayList<>();
        SlotPacks packs = new SlotPacks(cache, log::add);
        Path slim = packs.getSlim(source, 1);
        Path full = packs.get(source, 1);
        assertNotEquals(full, slim);
        assertEquals(2, log.size());
        assertEquals(slim, packs.getSlim(source, 1));
        assertEquals(2, log.size(), "second time comes from the cache");

        Files.setLastModifiedTime(source, FileTime.fromMillis(Files.getLastModifiedTime(source).toMillis() + 5000));
        Path full2 = packs.get(source, 1);
        assertTrue(Files.exists(slim), "tidying full copies leaves slim ones alone");
        Path slim2 = packs.getSlim(source, 1);
        assertNotEquals(slim, slim2);
        try (Stream<Path> files = Files.list(cache)) {
            assertEquals(Set.of(full2, slim2), Set.copyOf(files.toList()));
        }
    }

    @Test
    void anUnslimmablePackIsReportedOnce() throws Exception {
        Path source = dir.resolve("Old.blueprint.mcpack");
        Files.write(source, PackRewriter.zipBytes(PackRewriterTest.fixture()));
        List<String> log = new ArrayList<>();
        SlotPacks packs = new SlotPacks(dir.resolve("cache"), log::add);
        assertNull(packs.getSlim(source, 0));
        assertNull(packs.getSlim(source, 0));
        assertEquals(1, log.stream().filter(l -> l.contains("No slim copy")).count());
        assertTrue(Files.exists(packs.get(source, 0)));
    }

    /** -PrealPack=path/to/X.blueprint.mcpack: the same checks on a real pack, and its full and slim sizes. */
    @Test
    @EnabledIfSystemProperty(named = "hel.realPack", matches = ".+")
    void realPackSlimsCleanly() throws Exception {
        Path source = Path.of(System.getProperty("hel.realPack"));
        SlotPacks packs = new SlotPacks(dir, l -> { });
        Path slimFile = packs.getSlim(source, 0);
        assertNotNull(slimFile);
        Path fullFile = packs.get(source, 0);
        Map<String, byte[]> full;
        Map<String, byte[]> slim;
        try (InputStream a = Files.newInputStream(fullFile); InputStream b = Files.newInputStream(slimFile)) {
            full = PackRewriter.readZip(a);
            slim = PackRewriter.readZip(b);
        }
        assertEquals(SLIM_STEPS, drawn(slim));
        assertOnlyTexturesDropped(full, slim);
        System.out.println("SIZES " + source.getFileName() + " full=" + Files.size(fullFile) + " slim=" + Files.size(slimFile));
    }
}
