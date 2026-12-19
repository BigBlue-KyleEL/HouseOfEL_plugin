package com.houseofel.blueprintext;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Makes the slim variant of a slot copy ({@link PackRewriter}) for devices that choke on the full packs (Switch):
 * 3 hologram opacity textures instead of 7.
 *
 * <p>How HoloPrint wires opacity: the entity script sets {@code v.hologram.texture_index} from houseofel:opacity (0..6),
 * and the hologram's render controller draws {@code Array.textures[v.hologram.texture_index]}, an array of 7 texture
 * short names (hologram_opacity_0.4 .. _1) which the client entity maps to PNG paths. The slim variant keeps that
 * array 7 long and only repeats the kept textures in it ({@link #KEPT_STEP}), then drops the other short names and
 * PNGs. No script changes, so layer, layer_mode, visible and the property range all work exactly as in the full pack.
 */
final class SlimPack {

    /** Bump when the slimming changes, so cached slim copies are rebuilt. */
    static final int VERSION = 1;

    /**
     * Opacity step 0..6 (40%..100%) -> the step whose texture is drawn: light 50%, medium 80%, solid 100%.
     * The default, 4, is exactly the medium texture, and no step is drawn more than 10% off.
     */
    private static final int[] KEPT_STEP = {1, 1, 1, 4, 4, 4, 6};

    private static final String TEXTURE_REF = "Texture.";
    private static final String OPACITY_NAME = "hologram_opacity_";

    private SlimPack() {
    }

    static int keptStep(int opacity) {
        return KEPT_STEP[Math.max(0, Math.min(KEPT_STEP.length - 1, opacity))];
    }

    /** Throws IllegalArgumentException when the pack isn't wired the way described above (nothing is guessed). */
    static Map<String, byte[]> slim(Map<String, byte[]> slotCopy) {
        Map<String, byte[]> out = new LinkedHashMap<>(slotCopy);
        Set<String> dropped = new TreeSet<>();
        Set<String> kept = new TreeSet<>();
        for (Map.Entry<String, byte[]> f : slotCopy.entrySet()) {
            if (f.getKey().startsWith("render_controllers/") && mentionsOpacity(f.getValue())) {
                JsonObject root = object(f);
                remapArrays(root, kept, dropped);
                out.put(f.getKey(), PackRewriter.toBytes(root));
            }
        }
        dropped.removeAll(kept);
        if (dropped.isEmpty()) {
            throw new IllegalArgumentException("no " + KEPT_STEP.length + "-step opacity texture array in its render controllers");
        }
        Set<String> droppedPaths = new TreeSet<>();
        Set<String> keptPaths = new TreeSet<>();
        for (Map.Entry<String, byte[]> f : slotCopy.entrySet()) {
            if (f.getKey().startsWith("entity/") && mentionsOpacity(f.getValue())) {
                JsonObject root = object(f);
                JsonObject entity = PackRewriter.obj(PackRewriter.obj(root, "minecraft:client_entity"), "description");
                JsonObject textures = PackRewriter.obj(entity, "textures");
                if (textures == null) {
                    continue;
                }
                for (String name : new ArrayList<>(textures.keySet())) {
                    String path = textures.get(name).getAsString();
                    if (dropped.contains(name)) {
                        textures.remove(name);
                        droppedPaths.add(path);
                    } else {
                        keptPaths.add(path);
                    }
                }
                out.put(f.getKey(), PackRewriter.toBytes(root));
            }
        }
        droppedPaths.removeAll(keptPaths);
        for (String path : droppedPaths) {
            PackRewriter.TEXTURE_EXTS.forEach(ext -> out.remove(path + ext));
        }
        if (out.size() != slotCopy.size() - dropped.size()) {
            throw new IllegalArgumentException("expected to drop " + dropped.size() + " opacity textures, found "
                    + (slotCopy.size() - out.size()));
        }
        out.put("manifest.json", PackRewriter.manifest(slotCopy.get("manifest.json"), SlimPack::uuid, " [slim]"));
        return out;
    }

    private static void remapArrays(JsonObject root, Set<String> kept, Set<String> dropped) {
        JsonObject controllers = PackRewriter.obj(root, "render_controllers");
        if (controllers == null) {
            return;
        }
        for (String id : controllers.keySet()) {
            JsonObject arrays = PackRewriter.obj(PackRewriter.obj(PackRewriter.obj(controllers, id), "arrays"), "textures");
            if (arrays == null) {
                continue;
            }
            for (Map.Entry<String, JsonElement> array : arrays.entrySet()) {
                List<String> steps = opacitySteps(array.getValue());
                if (steps == null) {
                    continue;
                }
                JsonArray next = new JsonArray();
                for (int i = 0; i < steps.size(); i++) {
                    String name = steps.get(keptStep(i));
                    next.add(TEXTURE_REF + name);
                    kept.add(name);
                }
                dropped.addAll(steps);
                array.setValue(next);
            }
        }
    }

    /** The short names in a full opacity array, in step order; null for any other array. */
    private static List<String> opacitySteps(JsonElement array) {
        if (!array.isJsonArray() || array.getAsJsonArray().size() != KEPT_STEP.length) {
            return null;
        }
        List<String> names = new ArrayList<>();
        for (JsonElement e : array.getAsJsonArray()) {
            String ref = e.isJsonPrimitive() ? e.getAsString() : "";
            if (!ref.startsWith(TEXTURE_REF + OPACITY_NAME)) {
                return null;
            }
            names.add(ref.substring(TEXTURE_REF.length()));
        }
        return names;
    }

    private static boolean mentionsOpacity(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8).contains(OPACITY_NAME);
    }

    private static JsonObject object(Map.Entry<String, byte[]> file) {
        JsonElement root = PackRewriter.parse(file.getValue());
        if (root == null || !root.isJsonObject()) {
            throw new IllegalArgumentException(file.getKey() + " is not readable JSON");
        }
        return root.getAsJsonObject();
    }

    /** Stable per full copy, and never equal to it, so Bedrock's pack cache can't mix the two variants. */
    static UUID uuid(UUID full) {
        return UUID.nameUUIDFromBytes(("houseofel-blueprint-slim|" + full).getBytes(StandardCharsets.UTF_8));
    }
}
