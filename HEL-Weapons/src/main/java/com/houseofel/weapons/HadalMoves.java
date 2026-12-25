package com.houseofel.weapons;

import org.bukkit.util.Vector;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * What the server knows of Kyle's Hadal Knell clips: how long they are, what follows them, where his fist and the anchor are.
 * hadal_clips.txt is made by tools/weapons/hadal_clips/build.py together with the clips themselves.
 */
final class HadalMoves {
    static final int ONCE = 0, LOOP = 1, HOLD = 2;
    static final int STAND = 0, ROUND = 1, FACE = 2, OWN = 3, COAST = 4;
    static final int ALWAYS = 0, STILL = 1, GAME = 2, GAIT = 3;
    /** Runs on into the next one by itself (the client mod knows the same list, so a ping never shows between them). */
    static final Map<String, String> THEN = Map.of("heave", "heave_hold", "haul_start", "haul_fly", "perch_land", "perch_idle",
            "tow_tumble", "tow_ski", "bell_plant", "bell_vigil", "maw_open", "maw_haul", "maw_slam", "maw_rise", "boat_land", "boat_rest");
    /** The whole man tilts about his chest. */
    private static final double CHEST = 20 * 0.9375 / 16;

    /** {@code fist}: right, up, ahead (blocks). {@code turn}: share of the given direction, own turn. {@code anchor}: place, crown. */
    record Clip(String name, int ticks, int plays, int kind, int legs, int free, float fade, boolean held,
                double[][] fist, double[][] turn, double[][] anchor) {
        int frame(int t) {
            return plays == LOOP ? Math.floorMod(t, ticks) : Math.clamp(t, 0, ticks);
        }

        boolean faces() {
            return kind == ROUND || kind == FACE || kind == COAST;
        }
    }

    private static final Map<String, Clip> CLIPS = read();

    private HadalMoves() {
    }

    static Clip get(String name) {
        Clip c = CLIPS.get(name);
        if (c == null) throw new IllegalArgumentException("no Hadal Knell clip " + name);
        return c;
    }

    static Map<String, Clip> all() {
        return CLIPS;
    }

    private static Map<String, Clip> read() {
        Map<String, Clip> out = new HashMap<>();
        try (var in = new BufferedReader(new InputStreamReader(HadalMoves.class.getResourceAsStream("/hadal_clips.txt"), StandardCharsets.UTF_8))) {
            String[] head = null;
            double[][] fist = null, turn = null, anchor = null;
            for (String line; ; ) {
                line = in.readLine();
                if (line == null || line.startsWith("clip ")) {
                    if (head != null) {
                        String name = head[1].substring("hadal_".length());
                        out.put(name, new Clip(name, Integer.parseInt(head[2]), Integer.parseInt(head[3]), Integer.parseInt(head[4]),
                                Integer.parseInt(head[5]), Integer.parseInt(head[6]), Float.parseFloat(head[7]), head[8].equals("1"), fist, turn, anchor));
                    }
                    if (line == null) return Map.copyOf(out);
                    head = line.split(" ");
                    fist = turn = anchor = null;
                } else if (line.startsWith("f ")) fist = rows(line);
                else if (line.startsWith("t ")) turn = rows(line);
                else if (line.startsWith("a ")) anchor = rows(line);
            }
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static double[][] rows(String line) {
        String[] cells = line.substring(2).split(" ");
        double[][] out = new double[cells.length][];
        for (int i = 0; i < cells.length; i++) out[i] = java.util.Arrays.stream(cells[i].split(",")).mapToDouble(Double::parseDouble).toArray();
        return out;
    }

    /** -180..180 */
    static double wrap(double deg) {
        return Math.IEEEremainder(deg, 360);
    }

    /** The way {@code d} points, as a player's yaw. */
    static double yaw(Vector d) {
        return Math.toDegrees(Math.atan2(-d.getX(), d.getZ()));
    }

    /** How far his body is turned out of {@code body} (his yaw) at tick {@code t}. */
    static double turn(Clip c, int t, double way, double body) {
        if (c.turn == null) return 0;
        double[] k = c.turn[c.frame(t)];
        if (Double.isNaN(way)) return k[1];
        double to = c.kind == COAST ? -(mod(-(way - c.turn[0][1] - body) + 80, 360) - 80) : wrap(way - body);
        return k[0] * to + k[1];
    }

    private static double mod(double a, double b) {
        return ((a % b) + b) % b;
    }

    /** Right, up, ahead of someone who faces {@code yaw} -> world. */
    static Vector out(double right, double up, double ahead, double yaw) {
        double y = Math.toRadians(yaw);
        return new Vector(-Math.cos(y) * right - Math.sin(y) * ahead, up, -Math.sin(y) * right + Math.cos(y) * ahead);
    }

    /** His right fist from his feet; {@code tilt} = the whole man leans forward (degrees). */
    static Vector fist(Clip c, int t, double way, double tilt, double body) {
        double[] f = c.fist[c.frame(t)];
        double up = f[1], ahead = f[2];
        if (tilt != 0) {
            double a = Math.toRadians(tilt), u = up - CHEST;
            up = CHEST + u * Math.cos(a) - ahead * Math.sin(a);
            ahead = u * Math.sin(a) + ahead * Math.cos(a);
        }
        return out(f[0], up, ahead, body + turn(c, t, way, body));
    }
}
