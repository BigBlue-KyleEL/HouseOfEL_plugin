package com.houseofel.blueprintext;

import org.geysermc.api.util.BedrockPlatform;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Who gets the slim packs ({@link SlimPack}). config.properties:
 * <ul>
 *   <li>slim-devices: Geyser BedrockPlatform names, comma separated (default NX, the Switch; empty = none);</li>
 *   <li>slim-players: Bedrock names that always get slim packs, for testing (with or without Floodgate's "." prefix).</li>
 * </ul>
 */
record SlimRule(Set<BedrockPlatform> devices, Set<String> players) {

    static SlimRule from(Properties config, Consumer<String> warn) {
        Set<BedrockPlatform> devices = EnumSet.noneOf(BedrockPlatform.class);
        for (String name : config.getProperty("slim-devices", BedrockPlatform.NX.name()).split(",")) {
            if (name.isBlank()) {
                continue;
            }
            try {
                devices.add(BedrockPlatform.valueOf(name.trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                warn.accept("slim-devices: unknown device '" + name.trim() + "'; known: "
                        + EnumSet.allOf(BedrockPlatform.class).stream().map(Enum::name).toList());
            }
        }
        Set<String> players = new HashSet<>();
        for (String name : config.getProperty("slim-players", "").split(",")) {
            if (!name.isBlank()) {
                players.add(normal(name));
            }
        }
        return new SlimRule(devices, players);
    }

    boolean applies(BedrockPlatform device, String bedrockName) {
        return devices.contains(device) || (bedrockName != null && players.contains(normal(bedrockName)));
    }

    /** Whether anyone could get slim packs (else they aren't built). */
    boolean used() {
        return !devices.isEmpty() || !players.isEmpty();
    }

    /** ".Some Name" and "some_name" are the same player (Floodgate's Java-side name vs the Bedrock one). */
    private static String normal(String name) {
        String n = name.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
        return n.startsWith(".") ? n.substring(1) : n;
    }
}
