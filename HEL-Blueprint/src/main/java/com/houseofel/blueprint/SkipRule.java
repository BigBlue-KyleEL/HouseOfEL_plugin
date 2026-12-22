package com.houseofel.blueprint;

import java.util.Collection;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Bedrock players who get no blueprints, as if they were on Java: no hologram carriers, markers, wrong-block outlines,
 * item controls or blueprint messages. config.yml skip-devices (default Switch) and skip-players (for testing).
 * skip-allow-tiles: tile ids they do get everything for. HEL-BlueprintExt has the same three keys for the packs; they
 * should match.
 */
record SkipRule(Set<String> devices, Set<String> players, Set<String> allowTiles) {

    static final SkipRule NONE = new SkipRule(Set.of(), Set.of(), Set.of());

    static SkipRule of(Collection<String> devices, Collection<String> players, Collection<String> allowTiles) {
        Set<String> d = new HashSet<>();
        devices.stream().filter(s -> !s.isBlank()).forEach(s -> d.add(s.trim().toLowerCase(Locale.ROOT)));
        Set<String> p = new HashSet<>();
        players.stream().filter(s -> !s.isBlank()).forEach(s -> p.add(normal(s)));
        Set<String> t = new HashSet<>();
        allowTiles.stream().filter(s -> !s.isBlank()).forEach(s -> t.add(s.trim().toLowerCase(Locale.ROOT)));
        return new SkipRule(d, p, t);
    }

    /** Whether skipped players still get this tile. */
    boolean allows(String tileId) {
        return tileId != null && allowTiles.contains(tileId.trim().toLowerCase(Locale.ROOT));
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
