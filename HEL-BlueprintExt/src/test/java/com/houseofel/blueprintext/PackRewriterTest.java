package com.houseofel.blueprintext;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class PackRewriterTest {

    @TempDir
    Path dir;

    static final String PACK_UUID = "5265ea60-2a8a-4e9c-b560-192b5177b36e";

    /** A small pack shaped like flatten-pack.py's output (NightShade_Spore, 2026-11-20), one of each kind. */
    static Map<String, byte[]> fixture() {
        Map<String, byte[]> f = new LinkedHashMap<>();
        put(f, "manifest.json", """
                {"format_version": 2, "header": {"name": "HEL Fixture (blueprint)", "uuid": "%s", "version": [1, 0, 0],
                 "min_engine_version": [1, 16, 0]},
                 "modules": [{"type": "resources", "uuid": "b53a4eca-ff27-4ef6-a556-6c35078252d3", "version": [1, 0, 0]}]}
                """.formatted(PACK_UUID));
        put(f, "entity/houseofel_blueprint.entity.json", """
                {"format_version": "1.10.0", "minecraft:client_entity": {"description": {
                  "identifier": "houseofel:blueprint",
                  "materials": {"default": "armor_stand", "hologram": "holoprint_hologram"},
                  "textures": {"default": "textures/entity/armor_stand",
                               "hologram.overlay": "textures/holoprint/entity/overlay",
                               "hologram.save_icon": "textures/holoprint/particle/save_icon",
                               "hologram_opacity_1": "textures/holoprint/entity/hologram_opacity_1"},
                  "animations": {"default_pose": "animation.armor_stand.default_pose",
                                 "controller.pose": "controller.animation.armor_stand.pose",
                                 "hologram.l_0": "animation.holoprint.hologram.l_0",
                                 "hologram.l_0-": "animation.holoprint.hologram.l_0-",
                                 "hologram.align": "animation.holoprint.hologram.align",
                                 "controller.hologram.layers": "controller.animation.holoprint.hologram.layers"},
                  "scripts": {"animate": ["controller.pose", "hologram.align", "controller.hologram.layers"],
                              "pre_animation": ["v.hologram.layer = q.property('houseofel:layer');"]},
                  "geometry": {"default": "geometry.houseofel.blueprint_empty", "hologram_0": "geometry.holoprint.hologram_0",
                               "hologram.wrong_block_overlay": "geometry.holoprint.hologram.wrong_block_overlay"},
                  "render_controllers": ["controller.render.armor_stand",
                                         {"controller.render.holoprint.hologram": "v.hologram.rendering"},
                                         "controller.render.holoprint.hologram.wrong_block_overlay"],
                  "particle_effects": {"bounding_box_outline": "holoprint:bounding_box_outline",
                                       "validate_dirt": "holoprint:validate_dirt"}}}}
                """);
        put(f, "models/entity/holoprint.hologram.geo.json", """
                {"format_version": "1.16.0", "minecraft:geometry": [
                  {"description": {"identifier": "geometry.holoprint.hologram_0", "visible_bounds_width": 256}, "bones": [{"name": "l_0"}]},
                  {"description": {"identifier": "geometry.holoprint.hologram.wrong_block_overlay"}, "bones": []}]}
                """);
        put(f, "models/entity/houseofel_blueprint_empty.geo.json", """
                {"format_version": "1.12.0", "minecraft:geometry": [{"description": {"identifier": "geometry.houseofel.blueprint_empty"}, "bones": []}]}
                """);
        put(f, "animations/holoprint.hologram.animation.json", """
                {"format_version": "1.8.0", "animations": {
                  "animation.holoprint.hologram.l_0": {"loop": true, "bones": {"l_0": {"scale": 1}}},
                  "animation.holoprint.hologram.l_0-": {"loop": true, "bones": {"l_0": {"scale": 0}}},
                  "animation.holoprint.hologram.align": {"loop": true, "bones": {"hologram_offset_wrapper": {"position": [0, 0, 0]}}}}}
                """);
        put(f, "animation_controllers/holoprint.hologram.animation_controllers.json", """
                {"format_version": "1.10.0", "animation_controllers": {
                  "controller.animation.holoprint.hologram.layers": {"initial_state": "default", "states": {
                    "default": {"animations": ["hologram.l_0"], "particle_effects": [{"effect": "validate_dirt"}],
                                "transitions": [{"l_0": "v.hologram.layer == 0"}]}}}}}
                """);
        put(f, "render_controllers/holoprint.hologram.render_controllers.json", """
                {"format_version": "1.8.0", "render_controllers": {
                  "controller.render.holoprint.hologram": {"geometry": "Geometry.hologram_0", "textures": ["Texture.hologram_opacity_1"],
                    "materials": [{"*": "Material.hologram"}]},
                  "controller.render.holoprint.hologram.wrong_block_overlay": {"geometry": "Geometry.hologram.wrong_block_overlay",
                    "textures": ["Texture.hologram.overlay"], "materials": [{"*": "Material.hologram"}]}}}
                """);
        put(f, "render_controllers/player.render_controllers.json", """
                {"format_version": "1.8.0", "render_controllers": {"controller.render.player.first_person": {"geometry": "Geometry.default"},
                  "controller.render.player.third_person": {"geometry": "Geometry.default"}}}
                """);
        put(f, "particles/bounding_box_outline.json", """
                {"format_version": "1.10.0", "particle_effect": {"description": {"identifier": "holoprint:bounding_box_outline",
                  "basic_render_parameters": {"material": "particles_opaque", "texture": "textures/holoprint/particle/single_white_pixel"}}}}
                """);
        put(f, "particles/validate_dirt.json", """
                {"format_version": "1.10.0", "particle_effect": {"description": {"identifier": "holoprint:validate_dirt",
                  "basic_render_parameters": {"material": "particles_alpha", "texture": "textures/holoprint/particle/exclamation_mark"}}}}
                """);
        put(f, "materials/entity.material", """
                {"materials": {"version": "1.0.0", "holoprint_hologram:entity_alphablend": {"+states": ["DisableCulling"]}}}
                """);
        put(f, "ui/holoprint_common.json", """
                {"namespace": "holoprint", "common": {"type": "panel"}, // comment, as UI files may have
                 "invis": {"type": "custom", "renderer": "holoprint:common.invis_armor_stand_holding_item"}}
                """);
        put(f, "texts/en_US.lang", "holoprint.controls.toggle_rendering=Toggle\n");
        f.put("textures/holoprint/entity/hologram_opacity_1.png", new byte[]{1, 2, 3});
        f.put("textures/holoprint/entity/overlay.png", new byte[]{4});
        f.put("textures/holoprint/particle/save_icon.png", new byte[]{5});
        f.put("pack_icon.png", new byte[]{6});
        return f;
    }

    private static void put(Map<String, byte[]> f, String name, String text) {
        f.put(name, text.getBytes(StandardCharsets.UTF_8));
    }

    /** Every id/texture path the original defines that the copy must not carry under its old name. */
    private static Set<String> renamedOriginals(Map<String, byte[]> original, PackRewriter.Result r) {
        Set<String> ids = new HashSet<>(PackRewriter.definitions(original).all());
        ids.removeAll(r.keptIds());
        return ids;
    }

    private static Set<String> allStrings(Map<String, byte[]> files) {
        Set<String> out = new HashSet<>();
        files.forEach((n, b) -> {
            if (n.endsWith(".json")) {
                out.addAll(PackRewriter.strings(b));
            }
        });
        return out;
    }

    // ------------------------------------------------------------------ fixture

    @Test
    void findsEveryKindOfDefinition() {
        PackRewriter.Definitions d = PackRewriter.definitions(fixture());
        assertEquals(Set.of("houseofel:blueprint"), d.byKind().get("entity"));
        assertEquals(Set.of("geometry.holoprint.hologram_0", "geometry.holoprint.hologram.wrong_block_overlay",
                "geometry.houseofel.blueprint_empty"), d.byKind().get("geometry"));
        assertEquals(3, d.byKind().get("animation").size());
        assertEquals(Set.of("controller.animation.holoprint.hologram.layers"), d.byKind().get("animation_controller"));
        assertEquals(4, d.byKind().get("render_controller").size());
        assertEquals(Set.of("holoprint:bounding_box_outline", "holoprint:validate_dirt"), d.byKind().get("particle"));
        assertFalse(d.all().contains("animation.armor_stand.default_pose"), "references are not definitions");
    }

    @Test
    void noRenamedIdIsLeftAndOnlySharedIdsAreKept() {
        Map<String, byte[]> in = fixture();
        PackRewriter.Result r = PackRewriter.rewrite(in, 3);
        assertEquals(Set.of("geometry.houseofel.blueprint_empty", "controller.render.player.first_person",
                "controller.render.player.third_person"), r.keptIds());
        Set<String> strings = allStrings(r.files());
        for (String old : renamedOriginals(in, r)) {
            assertFalse(strings.contains(old), old + " is still referenced or defined under its old name");
        }
        assertFalse(strings.contains("textures/holoprint/entity/hologram_opacity_1"));
        // Vanilla references stay as they are.
        assertTrue(strings.contains("animation.armor_stand.default_pose"));
        assertTrue(strings.contains("controller.render.armor_stand"));
        assertTrue(strings.contains("textures/holoprint/particle/save_icon"), "generic HoloPrint textures stay shared");
        assertTrue(strings.contains("houseofel:layer") || new String(r.files().get("entity/houseofel_blueprint_s3.entity.json"),
                StandardCharsets.UTF_8).contains("q.property('houseofel:layer')"), "property names are untouched");
    }

    @Test
    void everyReferenceResolvesInTheCopy() {
        PackRewriter.Result r = PackRewriter.rewrite(fixture(), 3);
        Map<String, byte[]> out = r.files();
        Set<String> defined = PackRewriter.definitions(out).all();
        Set<String> vanilla = Set.of("animation.armor_stand.default_pose", "controller.animation.armor_stand.pose",
                "controller.render.armor_stand");
        for (String s : allStrings(out)) {
            boolean idLike = s.startsWith("houseofel:blueprint") || s.startsWith("geometry.") || s.startsWith("animation.")
                    || s.startsWith("controller.animation.") || s.startsWith("controller.render.")
                    || (s.startsWith("holoprint:") && !s.startsWith("holoprint:common"));
            if (idLike && !vanilla.contains(s)) {
                assertTrue(defined.contains(s), s + " is referenced but not defined in the copy");
            }
            if (s.startsWith(PackRewriter.SLOT_TEXTURE_DIR)) {
                assertTrue(out.containsKey(s + ".png"), s + " has no texture file in the copy");
            }
        }
        JsonObject desc = PackRewriter.parse(out.get("entity/houseofel_blueprint_s3.entity.json")).getAsJsonObject()
                .getAsJsonObject("minecraft:client_entity").getAsJsonObject("description");
        assertEquals("houseofel:blueprint_3", desc.get("identifier").getAsString());
        assertEquals("geometry.houseofel.blueprint_empty", desc.getAsJsonObject("geometry").get("default").getAsString());
        assertEquals("controller.animation.holoprint.hologram.layers_s3",
                desc.getAsJsonObject("animations").get("controller.hologram.layers").getAsString());
        assertTrue(desc.getAsJsonArray("render_controllers").get(1).getAsJsonObject().has("controller.render.holoprint.hologram_s3"),
                "render controller keys inside the list are renamed too");
        assertEquals("v.hologram.rendering", desc.getAsJsonArray("render_controllers").get(1).getAsJsonObject()
                .get("controller.render.holoprint.hologram_s3").getAsString(), "conditions are kept");
        assertEquals("textures/holoprint/entity/s3/hologram_opacity_1",
                desc.getAsJsonObject("textures").get("hologram_opacity_1").getAsString());
        assertArrayEquals(new byte[]{1, 2, 3}, out.get("textures/holoprint/entity/s3/hologram_opacity_1.png"));
        assertFalse(out.containsKey("textures/holoprint/entity/hologram_opacity_1.png"));
    }

    @Test
    void definingFilesMoveAndOthersStay() {
        Map<String, byte[]> out = PackRewriter.rewrite(fixture(), 3).files();
        for (String moved : List.of("entity/houseofel_blueprint_s3.entity.json", "models/entity/holoprint_s3.hologram.geo.json",
                "animations/holoprint_s3.hologram.animation.json", "particles/validate_dirt_s3.json",
                "render_controllers/holoprint_s3.hologram.render_controllers.json")) {
            assertTrue(out.containsKey(moved), moved);
        }
        for (String same : List.of("models/entity/houseofel_blueprint_empty.geo.json", "render_controllers/player.render_controllers.json",
                "materials/entity.material", "ui/holoprint_common.json", "texts/en_US.lang", "pack_icon.png")) {
            assertArrayEquals(fixture().get(same), out.get(same), same + " is shared and left byte-for-byte");
        }
        assertEquals(fixture().size(), out.size(), "nothing dropped or duplicated");
    }

    @Test
    void manifestGetsStableSlotUuids() {
        Map<String, byte[]> in = fixture();
        JsonObject m3 = PackRewriter.parse(PackRewriter.rewrite(in, 3).files().get("manifest.json")).getAsJsonObject();
        JsonObject again = PackRewriter.parse(PackRewriter.rewrite(in, 3).files().get("manifest.json")).getAsJsonObject();
        JsonObject m4 = PackRewriter.parse(PackRewriter.rewrite(in, 4).files().get("manifest.json")).getAsJsonObject();
        String u3 = m3.getAsJsonObject("header").get("uuid").getAsString();
        assertEquals(PackRewriter.slotUuid(UUID.fromString(PACK_UUID), 3).toString(), u3);
        assertEquals(u3, again.getAsJsonObject("header").get("uuid").getAsString());
        assertNotEquals(u3, m4.getAsJsonObject("header").get("uuid").getAsString());
        assertNotEquals(PACK_UUID, u3);
        assertNotEquals("b53a4eca-ff27-4ef6-a556-6c35078252d3",
                m3.getAsJsonArray("modules").get(0).getAsJsonObject().get("uuid").getAsString());
        assertEquals("HEL Fixture (blueprint) [slot 3]", m3.getAsJsonObject("header").get("name").getAsString());
    }

    @Test
    void twoSlotsShareNoDefinedIdOrDefiningFile() {
        Map<String, byte[]> a = PackRewriter.rewrite(fixture(), 0).files();
        Map<String, byte[]> b = PackRewriter.rewrite(fixture(), 1).files();
        Set<String> shared = new HashSet<>(PackRewriter.definitions(a).all());
        shared.retainAll(PackRewriter.definitions(b).all());
        assertEquals(Set.of("geometry.houseofel.blueprint_empty", "controller.render.player.first_person",
                "controller.render.player.third_person"), shared, "only the ids that are the same in every pack");
        Set<String> sameFiles = new HashSet<>(a.keySet());
        sameFiles.retainAll(b.keySet());
        for (String f : sameFiles) {
            if (!f.equals("manifest.json")) {   // a different uuid per slot, on purpose
                assertArrayEquals(a.get(f), b.get(f), f + " has the same path in both copies but different content");
            }
        }
    }

    @Test
    void zipRoundTrips() throws Exception {
        Map<String, byte[]> files = PackRewriter.rewrite(fixture(), 2).files();
        Map<String, byte[]> back = PackRewriter.readZip(new ByteArrayInputStream(PackRewriter.zipBytes(files)));
        assertEquals(files.keySet(), back.keySet());
        files.forEach((n, b) -> assertArrayEquals(b, back.get(n), n));
    }

    @Test
    void slotPathInsertsBeforeTheFirstDot() {
        assertEquals("particles/validate_dirt_s7.json", PackRewriter.slotPath("particles/validate_dirt.json", "_s7"));
        assertEquals("entity/houseofel_blueprint_s7.entity.json", PackRewriter.slotPath("entity/houseofel_blueprint.entity.json", "_s7"));
    }

    // ------------------------------------------------------------------ disk cache

    @Test
    void slotPacksCachesAndRebuildsWhenThePackChanges() throws Exception {
        Path source = dir.resolve("packs").resolve("Fixture.blueprint.mcpack");
        Files.createDirectories(source.getParent());
        Files.write(source, PackRewriter.zipBytes(fixture()));
        List<String> log = new java.util.ArrayList<>();
        SlotPacks cache = new SlotPacks(dir.resolve("slot-packs"), log::add);

        Path first = cache.get(source, 5);
        assertTrue(first.getFileName().toString().startsWith("Fixture.blueprint.s5."));
        assertEquals(1, log.size());
        assertEquals(first, cache.get(source, 5), "same file, same copy");
        assertEquals(1, log.size(), "not rebuilt");
        Path other = cache.get(source, 6);
        assertNotEquals(first, other);

        Files.setLastModifiedTime(source, FileTime.fromMillis(Files.getLastModifiedTime(source).toMillis() + 5000));
        Path rebuilt = cache.get(source, 5);
        assertNotEquals(first, rebuilt);
        assertFalse(Files.exists(first), "the old copy of that slot is removed");
        assertTrue(Files.exists(other), "other slots are left alone");
        try (InputStream in = Files.newInputStream(rebuilt)) {
            assertTrue(PackRewriter.readZip(in).containsKey("entity/houseofel_blueprint_s5.entity.json"));
        }
        try (Stream<Path> s = Files.list(dir.resolve("slot-packs"))) {
            assertEquals(2, s.count(), "no temp files left");
        }
    }

    // ------------------------------------------------------------------ a real pack (opt-in)

    /** -Dhel.realPack=path/to/X.blueprint.mcpack, e.g. NightShade_Spore pulled from live. */
    @Test
    @EnabledIfSystemProperty(named = "hel.realPack", matches = ".+")
    void realPackRewritesCleanly() throws Exception {
        Map<String, byte[]> in;
        try (InputStream s = Files.newInputStream(Path.of(System.getProperty("hel.realPack")))) {
            in = PackRewriter.readZip(s);
        }
        PackRewriter.Definitions defs = PackRewriter.definitions(in);
        defs.byKind().forEach((k, v) -> System.out.println("defined " + k + ": " + v.size()));
        PackRewriter.Result r0 = PackRewriter.rewrite(in, 0);
        PackRewriter.Result r1 = PackRewriter.rewrite(in, 1);
        System.out.println("kept: " + r0.keptIds() + "; renamed: " + r0.renames().size());
        // Older packs (before the empty carrier geometry) have fewer shared ids, never others.
        assertTrue(Set.of("geometry.houseofel.blueprint_empty", "controller.render.player.first_person",
                "controller.render.player.third_person").containsAll(r0.keptIds()), "kept: " + r0.keptIds());
        Set<String> strings = allStrings(r0.files());
        for (String old : renamedOriginals(in, r0)) {
            assertFalse(strings.contains(old), old);
        }
        // Old ids must not survive inside longer strings either (Molang), apart from as a prefix of the new name.
        for (Map.Entry<String, byte[]> f : r0.files().entrySet()) {
            if (f.getKey().endsWith(".json") && !f.getKey().startsWith("ui/")) {
                String text = new String(f.getValue(), StandardCharsets.UTF_8);
                for (Map.Entry<String, String> m : r0.renames().entrySet()) {
                    assertFalse(text.contains("\"" + m.getKey() + "\""), m.getKey() + " in " + f.getKey());
                }
            }
        }
        Set<String> shared = new HashSet<>(PackRewriter.definitions(r0.files()).all());
        shared.retainAll(PackRewriter.definitions(r1.files()).all());
        assertEquals(r0.keptIds(), shared);
        assertTrue(r0.files().containsKey("entity/houseofel_blueprint_s0.entity.json"));
        Path out = dir.resolve("real_s0.mcpack");
        Files.write(out, PackRewriter.zipBytes(r0.files()));
        System.out.println("copy: " + Files.size(out) + " bytes from " + in.size() + " files");
    }
}
