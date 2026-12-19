package com.houseofel.blueprint;

import java.util.Collection;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Bedrock players who get no blueprints at all, as if they were on Java: no hologram carriers, markers, wrong-block
 * outlines, item controls or blueprint messages. config.yml skip-devices (default Switch) and skip-players (for testing).
 * HEL-BlueprintExt has the same two keys and leaves the packs out; the two lists should match.
 */
record SkipRule(Set<String> devices, Set<String> players) {

    static final SkipRule NONE = new SkipRule(Set.of(), Set.of());

    static SkipRule of(Collection<String> devices, Collection<String> players) {
        Set<String> d = new HashSet<>();
        devices.stream().filter(s -> !s.isBlank()).forEach(s -> d.add(s.trim().toLowerCase(Locale.ROOT)));
        Set<String> p = new HashSet<>();
        players.stream().filter(s -> !s.isBlank()).forEach(s -> p.add(normal(s)));
        return new SkipRule(d, p);
    }

    /** deviceNames: every name the player's device goes by (Floodgate's enum and display name, e.g. NX and Switch). */
    boolean skips(Collection<String> deviceNames, String bedrockName) {
        return deviceNames.stream().anyMatch(n -> devices.contains(n.toLowerCase(Locale.ROOT)))
                || (bedrockName != null && players.contains(normal(bedrockName)));
    }

    /** Configured devices that aren't any known device name (typos). */
    Set<String> unknown(Collection<String> knownNames) {
        Set<String> out = new HashSet<>(devices);
        knownNames.forEach(n -> out.remove(n.toLowerCase(Locale.ROOT)));
        return out;
    }

    /** ".Some Name" and "some_name" are the same player (Floodgate's Java-side name vs the Bedrock one). */
    private static String normal(String name) {
        String n = name.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
        return n.startsWith(".") ? n.substring(1) : n;
    }
}
