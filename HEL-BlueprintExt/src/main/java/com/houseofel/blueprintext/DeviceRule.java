package com.houseofel.blueprintext;

import org.geysermc.api.util.BedrockPlatform;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Picks Bedrock sessions by device or name, from two config.properties keys with the same prefix:
 * <ul>
 *   <li>&lt;prefix&gt;-devices: comma separated Geyser BedrockPlatform names or display names, e.g. NX or Switch
 *       (default: the Switch; empty = none);</li>
 *   <li>&lt;prefix&gt;-players: Bedrock names that always match, for testing (with or without Floodgate's "." prefix).</li>
 * </ul>
 * "skip" sessions get no blueprint holograms, except {@link AllowedTiles}; "slim" ones get the small packs ({@link SlimPack}). Skip wins.
 */
record DeviceRule(Set<BedrockPlatform> devices, Set<String> players) {

    static DeviceRule from(Properties config, String prefix, Consumer<String> warn) {
        Set<BedrockPlatform> devices = EnumSet.noneOf(BedrockPlatform.class);
        for (String name : config.getProperty(prefix + "-devices", BedrockPlatform.NX.toString()).split(",")) {
            if (name.isBlank()) {
                continue;
            }
            BedrockPlatform device = device(name.trim());
            if (device == null) {
                warn.accept(prefix + "-devices: unknown device '" + name.trim() + "'; known: "
                        + Arrays.toString(BedrockPlatform.values()));
            } else {
                devices.add(device);
            }
        }
        Set<String> players = new HashSet<>();
        for (String name : config.getProperty(prefix + "-players", "").split(",")) {
            if (!name.isBlank()) {
                players.add(normal(name));
            }
        }
        return new DeviceRule(devices, players);
    }

    private static BedrockPlatform device(String name) {
        for (BedrockPlatform p : BedrockPlatform.values()) {
            if (p.name().equalsIgnoreCase(name) || p.toString().equalsIgnoreCase(name)) {
                return p;
            }
        }
        return null;
    }

    boolean applies(BedrockPlatform device, String bedrockName) {
        return devices.contains(device) || (bedrockName != null && players.contains(normal(bedrockName)));
    }

    /** Whether anyone this rule picks isn't already picked by the other one. */
    boolean addsTo(DeviceRule other) {
        return !other.devices.containsAll(devices) || !other.players.containsAll(players);
    }

    /** ".Some Name" and "some_name" are the same player (Floodgate's Java-side name vs the Bedrock one). */
    private static String normal(String name) {
        String n = name.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
        return n.startsWith(".") ? n.substring(1) : n;
    }

    @Override
    public String toString() {
        return "devices " + devices + (players.isEmpty() ? "" : " and players " + players);
    }
}
