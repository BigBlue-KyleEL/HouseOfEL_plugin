package com.houseofel.travel.logic;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.Locale;
import java.util.Properties;
import java.util.UUID;

/**
 * The on-disk "in flight" marker: written when a swoop starts, deleted when it ends cleanly. If the server crashes
 * or restarts mid-swoop, the next join (or plugin enable) reads it and puts the player back: original game mode,
 * flight and invulnerability, at the destination (or the origin if the destination is gone or refused).
 */
public record InFlightRecord(UUID player, String gameMode, boolean allowFlight, boolean flying,
                             boolean invulnerable, Spot origin, Spot destination, boolean destinationRefused,
                             long startedAtMillis) {

    /** A world name + position + rotation. */
    public record Spot(String world, double x, double y, double z, float yaw, float pitch) {}

    public InFlightRecord withDestinationRefused() {
        return new InFlightRecord(player, gameMode, allowFlight, flying, invulnerable, origin, destination, true,
                startedAtMillis);
    }

    public String serialize() {
        Properties p = new Properties();
        p.setProperty("version", "1");
        p.setProperty("player", player.toString());
        p.setProperty("gamemode", gameMode);
        p.setProperty("allowFlight", Boolean.toString(allowFlight));
        p.setProperty("flying", Boolean.toString(flying));
        p.setProperty("invulnerable", Boolean.toString(invulnerable));
        p.setProperty("destinationRefused", Boolean.toString(destinationRefused));
        p.setProperty("startedAt", Long.toString(startedAtMillis));
        put(p, "origin", origin);
        put(p, "destination", destination);
        StringWriter w = new StringWriter();
        try {
            p.store(w, "HEL-Travel in-flight marker (deleted when the swoop ends cleanly)");
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return w.toString();
    }

    /** Parses a marker; returns null when it is unreadable (a broken marker must never block a join). */
    public static InFlightRecord parse(String text) {
        try {
            Properties p = new Properties();
            p.load(new StringReader(text));
            UUID id = UUID.fromString(p.getProperty("player"));
            String gm = p.getProperty("gamemode", "").strip().toUpperCase(Locale.ROOT);
            if (gm.isEmpty()) gm = "SURVIVAL";
            Spot o = spot(p, "origin");
            Spot d = spot(p, "destination");
            if (o == null && d == null) return null;
            return new InFlightRecord(id, gm, Boolean.parseBoolean(p.getProperty("allowFlight")),
                    Boolean.parseBoolean(p.getProperty("flying")),
                    Boolean.parseBoolean(p.getProperty("invulnerable")), o, d,
                    Boolean.parseBoolean(p.getProperty("destinationRefused")),
                    Long.parseLong(p.getProperty("startedAt", "0")));
        } catch (RuntimeException | IOException e) {
            return null;
        }
    }

    private static void put(Properties p, String key, Spot s) {
        if (s == null) return;
        p.setProperty(key + ".world", s.world());
        p.setProperty(key + ".x", Double.toString(s.x()));
        p.setProperty(key + ".y", Double.toString(s.y()));
        p.setProperty(key + ".z", Double.toString(s.z()));
        p.setProperty(key + ".yaw", Float.toString(s.yaw()));
        p.setProperty(key + ".pitch", Float.toString(s.pitch()));
    }

    private static Spot spot(Properties p, String key) {
        String world = p.getProperty(key + ".world");
        if (world == null) return null;
        try {
            Spot s = new Spot(world, Double.parseDouble(p.getProperty(key + ".x")),
                    Double.parseDouble(p.getProperty(key + ".y")), Double.parseDouble(p.getProperty(key + ".z")),
                    Float.parseFloat(p.getProperty(key + ".yaw", "0")),
                    Float.parseFloat(p.getProperty(key + ".pitch", "0")));
            return Double.isFinite(s.x()) && Double.isFinite(s.y()) && Double.isFinite(s.z()) ? s : null;
        } catch (RuntimeException e) {
            return null;
        }
    }
}
