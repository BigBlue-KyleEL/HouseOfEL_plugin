package com.houseofel.blueprint;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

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
