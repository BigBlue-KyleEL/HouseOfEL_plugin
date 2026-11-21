package com.houseofel.blueprint;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Block-state normalisation for comparing the live world with a design: a port of norm() in share-diff's
 * tile-diff.py (Live Backups/analysis/holoprint), so the live outlines and the Bedrock diff hologram agree on what
 * counts as "different". NormParityTest checks both against tools/holoprint/test/fixture/norm-parity.json.
 *
 * <ul>
 *   <li>air, cave_air, void_air -> minecraft:air</li>
 *   <li>water and lava -> their id alone (level ignored)</li>
 *   <li>properties that change by themselves in a live world are dropped: VOLATILE</li>
 * </ul>
 * Keys are "id[prop=value,...]"; properties come out sorted by name (share-diff's keys already are; Bukkit's
 * BlockData#getAsString is too, this just doesn't rely on it).
 *
 * <p>{@link #compareKey} goes one step further for "is this block right?": neighbour-computed properties (stair
 * shape, fence / wall / pane sides, dripstone thickness, chest type, ...) are dropped, from shape-props.json, the
 * one list share-diff's shape_norm uses too (made by tools/holoprint/make_shape_props.py from vanilla 26.3).
 */
final class StateNorm {

    /** tile-diff.py VOLATILE: properties that change on their own in a live world. */
    static final Set<String> VOLATILE = Set.of("distance", "persistent", "snowy", "stage", "age", "power", "powered",
            "moisture", "note", "triggered");
    static final Set<String> FLUIDS = Set.of("minecraft:water", "minecraft:lava");
    static final Set<String> AIRS = Set.of("minecraft:air", "minecraft:cave_air", "minecraft:void_air");
    static final String AIR = "minecraft:air";

    private StateNorm() {
    }

    /** shape-props.json: block -> dropped properties, block -> property -> merged values, body block -> head block. */
    record ShapeRules(Map<String, Set<String>> drop, Map<String, Map<String, Map<String, String>>> merge,
                      Map<String, String> sameBlock) {

        static ShapeRules load() {
            try (InputStream in = StateNorm.class.getResourceAsStream("/shape-props.json")) {
                if (in == null) {
                    throw new IllegalStateException("shape-props.json missing from the plugin jar");
                }
                try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                    return parse(JsonParser.parseReader(r).getAsJsonObject());
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        static ShapeRules parse(JsonObject o) {
            Map<String, Set<String>> drop = new HashMap<>();
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("drop").entrySet()) {
                Set<String> props = new HashSet<>();
                e.getValue().getAsJsonArray().forEach(p -> props.add(p.getAsString()));
                drop.put(e.getKey(), Set.copyOf(props));
            }
            Map<String, Map<String, Map<String, String>>> merge = new HashMap<>();
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("merge").entrySet()) {
                Map<String, Map<String, String>> byProp = new HashMap<>();
                for (Map.Entry<String, JsonElement> p : e.getValue().getAsJsonObject().entrySet()) {
                    Map<String, String> values = new HashMap<>();
                    p.getValue().getAsJsonObject().entrySet().forEach(v -> values.put(v.getKey(), v.getValue().getAsString()));
                    byProp.put(p.getKey(), Map.copyOf(values));
                }
                merge.put(e.getKey(), Map.copyOf(byProp));
            }
            Map<String, String> same = new HashMap<>();
            o.getAsJsonObject("same_block").entrySet().forEach(e -> same.put(e.getKey(), e.getValue().getAsString()));
            return new ShapeRules(Map.copyOf(drop), Map.copyOf(merge), Map.copyOf(same));
        }
    }

    private static volatile ShapeRules rules;
    private static final Map<String, String> COMPARE_CACHE = new ConcurrentHashMap<>();

    static ShapeRules rules() {
        ShapeRules r = rules;
        if (r == null) {
            r = ShapeRules.load();
            rules = r;
        }
        return r;
    }

    /**
     * A {@link #norm}'d key as it is compared with the live world: neighbour-computed properties dropped or merged,
     * growing-plant body blocks as their head block. Same as share-diff's shape_norm (NormParityTest).
     */
    static String compareKey(String normKey) {
        if (normKey == null) {
            return null;
        }
        if (COMPARE_CACHE.size() > 8192) {
            COMPARE_CACHE.clear();
        }
        return COMPARE_CACHE.computeIfAbsent(normKey, k -> compareKey(k, rules()));
    }

    static String compareKey(String normKey, ShapeRules r) {
        int b = normKey.indexOf('[');
        String name = r.sameBlock().getOrDefault(b < 0 ? normKey : normKey.substring(0, b), b < 0 ? normKey : normKey.substring(0, b));
        if (b < 0) {
            return name;
        }
        Set<String> drop = r.drop().getOrDefault(name, Set.of());
        Map<String, Map<String, String>> merge = r.merge().getOrDefault(name, Map.of());
        String rest = normKey.substring(b + 1, normKey.endsWith("]") ? normKey.length() - 1 : normKey.length());
        List<String> props = new ArrayList<>();
        for (String p : rest.split(",")) {
            if (p.isEmpty()) {
                continue;
            }
            int eq = p.indexOf('=');
            String k = eq < 0 ? p : p.substring(0, eq);
            if (drop.contains(k)) {
                continue;
            }
            String v = eq < 0 ? "" : p.substring(eq + 1);
            props.add(k + "=" + merge.getOrDefault(k, Map.of()).getOrDefault(v, v));
        }
        return props.isEmpty() ? name : name + "[" + String.join(",", props) + "]";
    }

    static String norm(String key) {
        int b = key.indexOf('[');
        String name = b < 0 ? key : key.substring(0, b);
        if (AIRS.contains(name)) {
            return AIR;
        }
        if (FLUIDS.contains(name) || b < 0) {
            return name;
        }
        String rest = key.substring(b + 1, key.endsWith("]") ? key.length() - 1 : key.length());
        List<String> props = new ArrayList<>();
        for (String p : rest.split(",")) {
            if (p.isEmpty()) {
                continue;
            }
            int eq = p.indexOf('=');
            if (!VOLATILE.contains(eq < 0 ? p : p.substring(0, eq))) {
                props.add(p);
            }
        }
        if (props.isEmpty()) {
            return name;
        }
        props.sort(java.util.Comparator.comparing(StateNorm::propName));   // by name, like make-litematic's state_key
        return name + "[" + String.join(",", props) + "]";
    }

    private static String propName(String p) {
        int eq = p.indexOf('=');
        return eq < 0 ? p : p.substring(0, eq);
    }

    /** The block id of a key ("minecraft:oak_stairs[...]" -> "minecraft:oak_stairs"). */
    static String name(String key) {
        int b = key.indexOf('[');
        return b < 0 ? key : key.substring(0, b);
    }
}
