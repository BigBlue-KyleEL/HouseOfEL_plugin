package com.houseofel.blueprintext;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import com.google.gson.stream.JsonReader;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Makes a per-slot copy of a blueprint pack, so several blueprint packs can be loaded by one Bedrock client at once.
 *
 * <p>Every blueprint pack (flatten-pack.py output) defines the same client entity (houseofel:blueprint) and the same
 * HoloPrint ids; with two packs loaded Bedrock keeps one pack's definitions, so every carrier drew that one tile's
 * hologram (found live 2026-11-20). The copy for slot N renames everything the pack defines that can collide:
 * <ul>
 *   <li>the client entity id -> houseofel:blueprint_N (the id the extension sends that tile's carrier as);</li>
 *   <li>every defined geometry.holoprint.*, animation.holoprint.*, controller.animation.holoprint.*,
 *       controller.render.holoprint.* and holoprint:* particle id -> id + "_sN";</li>
 *   <li>the per-structure textures under textures/holoprint/entity/ (the hologram's block atlas, different in every
 *       pack) -> textures/holoprint/entity/sN/...;</li>
 *   <li>the path of every file that defines a renamed id (same-path files in a higher pack replace lower ones),</li>
 * </ul>
 * plus every reference to them: any JSON key or string value that is exactly an old id/texture path, in every JSON
 * file. Ids that are the same in every pack are left alone: vanilla ones (animation.armor_stand.*,
 * controller.render.player.*, geometry.armor_stand), materials, and geometry.houseofel.blueprint_empty. The manifest
 * gets header/module UUIDs derived from (original UUID, slot) and the slot in its name.
 */
final class PackRewriter {

    /** Bump when the rewrite changes, so cached copies are rebuilt. */
    static final int VERSION = 1;

    static final String ENTITY_PREFIX = "houseofel:blueprint";

    /** Defined ids with these prefixes get the slot suffix. */
    static final List<String> RENAMED_PREFIXES = List.of(
            "geometry.holoprint.", "animation.holoprint.", "controller.animation.holoprint.",
            "controller.render.holoprint.", "holoprint:");

    /** Per-structure textures (different in every pack): moved into a per-slot folder. */
    static final String SLOT_TEXTURE_DIR = "textures/holoprint/entity/";

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    static final List<String> TEXTURE_EXTS = List.of(".png", ".tga", ".jpg", ".jpeg");

    private PackRewriter() {
    }

    static String entityId(int slot) {
        return ENTITY_PREFIX + "_" + slot;
    }

    static String suffix(int slot) {
        return "_s" + slot;
    }

    /** What a pack defines, by kind (kinds: entity, geometry, animation, animation_controller, render_controller, particle). */
    record Definitions(Map<String, Set<String>> byKind, Map<String, Set<String>> byFile) {
        Set<String> all() {
            Set<String> out = new TreeSet<>();
            byKind.values().forEach(out::addAll);
            return out;
        }
    }

    /** The rewritten pack, the old -> new id/texture map, and defined ids left alone on purpose. */
    record Result(Map<String, byte[]> files, Map<String, String> renames, Set<String> keptIds) {
    }

    // ------------------------------------------------------------------ definitions

    static Definitions definitions(Map<String, byte[]> files) {
        Map<String, Set<String>> byKind = new LinkedHashMap<>();
        Map<String, Set<String>> byFile = new LinkedHashMap<>();
        for (Map.Entry<String, byte[]> f : files.entrySet()) {
            String name = f.getKey();
            if (!name.endsWith(".json") || name.startsWith("ui/") || name.startsWith("texts/") || name.equals("manifest.json")) {
                continue;
            }
            JsonElement root = parse(f.getValue());
            if (root == null || !root.isJsonObject()) {
                continue;
            }
            Set<String> mine = new LinkedHashSet<>();
            collect(root.getAsJsonObject(), name, (kind, id) -> {
                byKind.computeIfAbsent(kind, k -> new TreeSet<>()).add(id);
                mine.add(id);
            });
            if (!mine.isEmpty()) {
                byFile.put(name, mine);
            }
        }
        return new Definitions(byKind, byFile);
    }

    private interface Sink {
        void add(String kind, String id);
    }

    private static void collect(JsonObject o, String file, Sink sink) {
        JsonObject ce = obj(o, "minecraft:client_entity");
        if (ce != null) {
            String id = str(obj(ce, "description"), "identifier");
            if (id != null) {
                sink.add("entity", id);
            }
        }
        JsonObject pe = obj(o, "particle_effect");
        if (pe != null) {
            String id = str(obj(pe, "description"), "identifier");
            if (id != null) {
                sink.add("particle", id);
            }
        }
        JsonElement geos = o.get("minecraft:geometry");
        if (geos != null && geos.isJsonArray()) {
            for (JsonElement g : geos.getAsJsonArray()) {
                if (g.isJsonObject()) {
                    String id = str(obj(g.getAsJsonObject(), "description"), "identifier");
                    if (id != null) {
                        sink.add("geometry", id);
                    }
                }
            }
        }
        for (String key : o.keySet()) {   // old geometry format: "geometry.name" or "geometry.name:parent" at the top
            if (key.startsWith("geometry.")) {
                sink.add("geometry", key.split(":", 2)[0]);
            }
        }
        if (!file.startsWith("entity/") && !file.startsWith("attachables/")) {
            keys(obj(o, "animations"), "animation", sink);
            keys(obj(o, "animation_controllers"), "animation_controller", sink);
            keys(obj(o, "render_controllers"), "render_controller", sink);
        }
    }

    private static void keys(JsonObject o, String kind, Sink sink) {
        if (o != null) {
            o.keySet().forEach(k -> sink.add(kind, k));
        }
    }

    /** Whether a defined id is one this rewrite renames. */
    static boolean renamed(String kind, String id) {
        if (kind.equals("entity")) {
            return true;   // the carrier entity is always the slot's entity, whatever the pack called it
        }
        return RENAMED_PREFIXES.stream().anyMatch(id::startsWith);
    }

    // ------------------------------------------------------------------ rewrite

    static Result rewrite(Map<String, byte[]> files, int slot) {
        String sfx = suffix(slot);
        Definitions defs = definitions(files);
        Map<String, String> renames = new LinkedHashMap<>();
        Set<String> kept = new TreeSet<>();
        for (Map.Entry<String, Set<String>> k : defs.byKind().entrySet()) {
            for (String id : k.getValue()) {
                if (!renamed(k.getKey(), id)) {
                    kept.add(id);
                } else {
                    renames.put(id, k.getKey().equals("entity") ? entityId(slot) : id + sfx);
                }
            }
        }
        // Per-structure textures: path without extension is how JSON refers to them.
        Map<String, String> movedFiles = new LinkedHashMap<>();
        for (String name : files.keySet()) {
            if (name.startsWith(SLOT_TEXTURE_DIR) && name.indexOf('/', SLOT_TEXTURE_DIR.length()) < 0) {
                String ext = TEXTURE_EXTS.stream().filter(name::endsWith).findFirst().orElse(null);
                if (ext != null) {
                    String base = name.substring(SLOT_TEXTURE_DIR.length());
                    String moved = SLOT_TEXTURE_DIR + "s" + slot + "/" + base;
                    movedFiles.put(name, moved);
                    renames.put(name.substring(0, name.length() - ext.length()), moved.substring(0, moved.length() - ext.length()));
                }
            }
        }

        Map<String, byte[]> out = new LinkedHashMap<>();
        for (Map.Entry<String, byte[]> f : files.entrySet()) {
            String name = f.getKey();
            byte[] bytes = f.getValue();
            if (name.equals("manifest.json")) {
                bytes = manifest(bytes, uuid -> slotUuid(uuid, slot), " [slot " + slot + "]");
            } else if (name.endsWith(".json") && mayReference(bytes)) {
                bytes = renameRefs(bytes, renames);
            }
            String path = movedFiles.getOrDefault(name, name);
            Set<String> defined = defs.byFile().get(name);
            if (defined != null && defined.stream().anyMatch(renames::containsKey)) {
                path = slotPath(name, sfx);
            }
            out.put(path, bytes);
        }
        return new Result(out, renames, kept);
    }

    /** "particles/validate_dirt.json" -> "particles/validate_dirt_s3.json" (before the first dot of the file name). */
    static String slotPath(String name, String sfx) {
        int slash = name.lastIndexOf('/');
        int dot = name.indexOf('.', slash + 1);
        return dot < 0 ? name + sfx : name.substring(0, dot) + sfx + name.substring(dot);
    }

    /** Cheap pre-check: only files that mention something we rename are parsed and rewritten. */
    private static boolean mayReference(byte[] bytes) {
        String s = new String(bytes, StandardCharsets.UTF_8);
        return s.contains("holoprint") || s.contains(ENTITY_PREFIX);
    }

    private static byte[] renameRefs(byte[] bytes, Map<String, String> renames) {
        JsonElement root = parse(bytes);
        if (root == null) {
            // Not JSON we can read (comments in UI files, say): swap exact quoted strings only.
            String s = new String(bytes, StandardCharsets.UTF_8);
            String t = s;
            for (Map.Entry<String, String> r : renames.entrySet()) {
                t = t.replace("\"" + r.getKey() + "\"", "\"" + r.getValue() + "\"");
            }
            return t.equals(s) ? bytes : t.getBytes(StandardCharsets.UTF_8);
        }
        boolean[] changed = {false};
        JsonElement next = walk(root, renames, changed);
        return changed[0] ? GSON.toJson(next).getBytes(StandardCharsets.UTF_8) : bytes;
    }

    /** Renames in place (one tree in memory, not two); returns the element to use in the parent. */
    private static JsonElement walk(JsonElement e, Map<String, String> renames, boolean[] changed) {
        if (e.isJsonObject()) {
            JsonObject in = e.getAsJsonObject();
            boolean keyRenamed = in.keySet().stream().anyMatch(renames::containsKey);
            if (!keyRenamed) {
                for (Map.Entry<String, JsonElement> m : in.entrySet()) {
                    JsonElement v = walk(m.getValue(), renames, changed);
                    if (v != m.getValue()) {
                        m.setValue(v);
                    }
                }
                return in;
            }
            JsonObject out = new JsonObject();   // rebuilt only when a key changes, to keep the key order
            for (Map.Entry<String, JsonElement> m : in.entrySet()) {
                String key = renames.getOrDefault(m.getKey(), m.getKey());
                out.add(key, walk(m.getValue(), renames, changed));
            }
            changed[0] = true;
            return out;
        }
        if (e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            for (int i = 0; i < a.size(); i++) {
                JsonElement v = walk(a.get(i), renames, changed);
                if (v != a.get(i)) {
                    a.set(i, v);
                }
            }
            return a;
        }
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) {
            String to = renames.get(e.getAsString());
            if (to != null) {
                changed[0] = true;
                return new JsonPrimitive(to);
            }
        }
        return e;
    }

    /** The manifest with every UUID derived from its old one, and a label after the pack name. */
    static byte[] manifest(byte[] bytes, UnaryOperator<UUID> derive, String label) {
        JsonElement root = parse(bytes);
        if (root == null || !root.isJsonObject()) {
            throw new IllegalArgumentException("manifest.json is not readable JSON");
        }
        JsonObject m = root.getAsJsonObject();
        JsonObject header = obj(m, "header");
        if (header == null || str(header, "uuid") == null) {
            throw new IllegalArgumentException("manifest.json has no header uuid");
        }
        header.addProperty("uuid", derive.apply(UUID.fromString(str(header, "uuid"))).toString());
        String name = str(header, "name");
        header.addProperty("name", (name == null ? "blueprint" : name) + label);
        JsonElement modules = m.get("modules");
        if (modules != null && modules.isJsonArray()) {
            for (JsonElement mod : modules.getAsJsonArray()) {
                if (mod.isJsonObject() && str(mod.getAsJsonObject(), "uuid") != null) {
                    JsonObject mo = mod.getAsJsonObject();
                    mo.addProperty("uuid", derive.apply(UUID.fromString(str(mo, "uuid"))).toString());
                }
            }
        }
        return toBytes(m);
    }

    static byte[] toBytes(JsonElement json) {
        return GSON.toJson(json).getBytes(StandardCharsets.UTF_8);
    }

    /** Stable per (pack uuid, slot): the same copy always has the same uuid, different slots never share one. */
    static UUID slotUuid(UUID original, int slot) {
        return UUID.nameUUIDFromBytes(("houseofel-blueprint-slot|" + original + "|" + slot).getBytes(StandardCharsets.UTF_8));
    }

    // ------------------------------------------------------------------ zip + json helpers

    static Map<String, byte[]> readZip(InputStream in) throws IOException {
        Map<String, byte[]> files = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(in)) {
            for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
                if (!e.isDirectory()) {
                    files.put(e.getName(), zip.readAllBytes());
                }
            }
        }
        return files;
    }

    static void writeZip(Map<String, byte[]> files, OutputStream out) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (Map.Entry<String, byte[]> f : files.entrySet()) {
                zip.putNextEntry(new ZipEntry(f.getKey()));
                zip.write(f.getValue());
                zip.closeEntry();
            }
        }
    }

    static byte[] zipBytes(Map<String, byte[]> files) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeZip(files, out);
        return out.toByteArray();
    }

    /** Lenient (Bedrock JSON may have comments); null when it can't be read at all. */
    @SuppressWarnings("deprecation")   // setLenient: the server's Gson may predate setStrictness (2.11)
    static JsonElement parse(byte[] bytes) {
        String s = new String(bytes, StandardCharsets.UTF_8);
        if (!s.isEmpty() && s.charAt(0) == '﻿') {
            s = s.substring(1);
        }
        try (JsonReader r = new JsonReader(new StringReader(s))) {
            r.setLenient(true);
            return com.google.gson.JsonParser.parseReader(r);
        } catch (IOException | JsonParseException | IllegalStateException e) {
            return null;
        }
    }

    static JsonObject obj(JsonObject o, String key) {
        if (o == null) {
            return null;
        }
        JsonElement e = o.get(key);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
    }

    private static String str(JsonObject o, String key) {
        if (o == null) {
            return null;
        }
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : null;
    }

    /** Every JSON string and key in a file, for tests and checks. */
    static List<String> strings(byte[] bytes) {
        List<String> out = new ArrayList<>();
        JsonElement root = parse(bytes);
        if (root != null) {
            strings(root, out);
        }
        return out;
    }

    private static void strings(JsonElement e, List<String> out) {
        if (e.isJsonObject()) {
            for (Map.Entry<String, JsonElement> m : e.getAsJsonObject().entrySet()) {
                out.add(m.getKey());
                strings(m.getValue(), out);
            }
        } else if (e.isJsonArray()) {
            e.getAsJsonArray().forEach(x -> strings(x, out));
        } else if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) {
            out.add(e.getAsString());
        }
    }
}
