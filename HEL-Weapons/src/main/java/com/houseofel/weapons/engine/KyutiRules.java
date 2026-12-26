package com.houseofel.weapons.engine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Pure rules for KyutiCorgi's wind healing staff, Kit 1 "Steady Breeze" (Kyle 2026-12-14; built by Claude Code
 * 2026-12-14). No Bukkit types, so every rule is unit-tested.
 */
public final class KyutiRules {
    private KyutiRules() {
    }

    // ------------------------------------------------------------------ controls

    /** What her input is right now. TAP = a gust; HOLD = the Breeze cone. */
    public enum Press { NONE, TAP, HOLD }

    /**
     * A press that has gone on {@code heldMs}: past {@code holdAfterMs} it is a hold (Breeze). When it ends
     * ({@code ended}) before that, it was a tap (one gust).
     */
    public static Press press(long heldMs, long holdAfterMs, boolean ended) {
        if (heldMs >= holdAfterMs) return ended ? Press.NONE : Press.HOLD;
        return ended ? Press.TAP : Press.NONE;
    }

    /** The fire-rate cap: may a gust fire {@code now} when the last one fired at {@code last} (null = never)? */
    public static boolean gustReady(Long last, long now, long minGapMs) {
        return last == null || now - last >= minGapMs;
    }

    // ------------------------------------------------------------------ geometry

    /**
     * Is the point (dx, dy, dz) from her eye inside the Breeze cone: within {@code range} along the look (fx, fy, fz,
     * unit) and within {@code angleDegrees} total opening (half to each side)?
     */
    public static boolean inCone(double dx, double dy, double dz, double fx, double fy, double fz, double range,
                                 double angleDegrees) {
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (d > range) return false;
        if (d < 0.75) return true;   // right against her: inside
        double cos = (dx * fx + dy * fy + dz * fz) / d;
        return cos >= Math.cos(Math.toRadians(angleDegrees / 2));
    }

    /** Distance from point p to the segment a-b (for "the gust passes within 1 block of an ally"). */
    public static double distToSegment(double[] p, double[] a, double[] b) {
        double vx = b[0] - a[0], vy = b[1] - a[1], vz = b[2] - a[2];
        double wx = p[0] - a[0], wy = p[1] - a[1], wz = p[2] - a[2];
        double len2 = vx * vx + vy * vy + vz * vz;
        double t = len2 < 1e-12 ? 0 : Math.max(0, Math.min(1, (wx * vx + wy * vy + wz * vz) / len2));
        double cx = a[0] + vx * t - p[0], cy = a[1] + vy * t - p[1], cz = a[2] + vz * t - p[2];
        return Math.sqrt(cx * cx + cy * cy + cz * cz);
    }

    /** Indexes of the {@code n} smallest distances that are within {@code range} (nearest first). */
    public static List<Integer> nearest(double[] dist, double range, int n) {
        List<Integer> idx = new ArrayList<>();
        for (int i = 0; i < dist.length; i++) if (dist[i] <= range) idx.add(i);
        idx.sort(Comparator.comparingDouble(i -> dist[i]));
        return idx.subList(0, Math.min(n, idx.size()));
    }

    /**
     * Velocity that tosses a mob from its spot to a point (dx, dy, dz) away in about {@code ticks} ticks, with the
     * game's gravity ({@code g} blocks/tick^2) and horizontal drag ({@code drag} per tick, 0.91 on ground, 0.98 air).
     * Capped at {@code max} per axis so nothing is flung absurdly.
     */
    public static double[] tossVelocity(double dx, double dy, double dz, int ticks, double g, double drag, double max) {
        // sum of drag^i for i < ticks: how far a unit start speed travels with that drag
        double travel = drag >= 0.999 ? ticks : (1 - Math.pow(drag, ticks)) / (1 - drag);
        double vx = dx / travel, vz = dz / travel;
        double vy = (dy + 0.5 * g * ticks * ticks) / ticks;
        return new double[]{clamp(vx, max), clamp(vy, max), clamp(vz, max)};
    }

    private static double clamp(double v, double max) {
        return Math.max(-max, Math.min(max, v));
    }

    // ------------------------------------------------------------------ enemies the wind carries (Kyle 2026-12-24)

    /** Where the wind has a mob: degrees clockwise from north round the middle, blocks from it, blocks up. */
    public record Ride(double angle, double radius, double height) {
        /** Blocks from the middle: east, up, south. */
        public double[] offset() {
            double a = Math.toRadians(angle);
            return new double[]{Math.sin(a) * radius, height, -Math.cos(a) * radius};
        }

        /** It looks where it is going: clockwise round the middle. */
        public float yaw() {
            return (float) wrap(angle - 90);
        }
    }

    public static double wrap(double degrees) {
        return Math.floorMod(Math.round(degrees * 1000), 360_000) / 1000.0 - (Math.floorMod(Math.round(degrees * 1000), 360_000) >= 180_000 ? 360 : 0);
    }

    /** Angle (clockwise from north) of a point (dx, dz) from the middle. */
    public static double angle(double dx, double dz) {
        return Math.toDegrees(Math.atan2(dx, -dz));
    }

    private static double smooth(double x) {
        x = Math.max(0, Math.min(1, x));
        return x * x * (3 - 2 * x);
    }

    /** Whirl catches whoever is this near to ITS middle, measured flat; her own place does not count. */
    public static boolean whirled(double dx, double dy, double dz, double area) {
        return Math.hypot(dx, dz) <= area && dy <= 4 && dy >= -4;
    }

    /** Is number {@code slot} of {@code n} on the outer circle? Eight ride inside, the rest evenly between them further out. */
    public static boolean outer(int slot, int n) {
        int far = Math.max(0, n - 8);
        return (slot + 1) * far / n > slot * far / n;
    }

    /**
     * Whirl: enemy {@code slot} of {@code n} (they keep the order they stood in, so nobody crosses), {@code u} ticks after the
     * wind took it from angle {@code a0} and distance {@code r0}. In 12 ticks it is in its place; then a lap in two seconds, up
     * and down like a carousel horse; in the last ten ticks of {@code ticks} it sinks and is set down where it is.
     */
    public static Ride whirl(int slot, int n, double u, double a0, double r0, int ticks) {
        double k = smooth(u / 12), d = wrap(slot * 360.0 / n - a0);
        double a = a0 + d * k + 9 * (Math.max(0, u - 12) + Math.pow(Math.max(0, Math.min(12, u)), 2) / 24);
        double to = (slot % 2 == 0 ? 38 : 43) / 16.0 + (outer(slot, n) ? 1.6 : 0), down = 1 - smooth((u - ticks + 10) / 8);
        double h = (13 + 9 * Math.sin(u * .21 + slot * 4 * Math.PI / Math.max(n, 2))) / 16 * smooth((u - 1) / 11) * down;
        return new Ride(a, r0 + (to - r0) * k, Math.max(0, h));
    }

    private static final double[] WALL = {88, 95, 84, 92, 86, 97}, HIGH = {6, 24, 13, 33, 9, 19};

    /** The Eye: enemy {@code i}, {@code u} ticks after the storm took it, round HER. A lap in 2.7 seconds, each at its own height. */
    public static Ride eye(int i, double u, double a0, double r0) {
        double k = smooth(u / 14), a = a0 + 6.6 * (Math.max(0, u - 14) + Math.pow(Math.max(0, Math.min(14, u)), 2) / 28);
        double r = r0 + (WALL[i % 6] / 16 - r0) * k + 3 / 16.0 * Math.sin(u * .13 + i * 2) * k;
        double h = (HIGH[i % 6] + 6 * Math.sin(u * .17 + i * 1.7)) / 16 * smooth((u - 1) / 16);
        return new Ride(a, r, Math.max(0, h));
    }

    /** Clearing Wind: ticks until its ring reaches somebody {@code blocks} away (looks only; the healing is not delayed by it). */
    public static int ringReaches(double blocks) {
        return (int) Math.round(9 * (1 - Math.pow(Math.max(0, 1 - blocks / 6), 1 / 2.2)));
    }

    /**
     * Sunset Kite, {@code u} ticks after it left: blocks to her right, up, and in front of her (seen from where she looked when it
     * left). It climbs in 26 ticks and comes home in the last 18.
     */
    public static double[] kite(double u) {
        double k = smooth(u / 26) * (1 - smooth((u - 184) / 18));
        double[] home = {6, 54, 10}, up = {-34 + 9 * Math.sin(u * .07), 118 + 4 * Math.sin(u * .18), 62 - 5 * Math.sin(u * .05)};
        double[] p = new double[3];
        for (int i = 0; i < 3; i++) p[i] = (home[i] + (up[i] - home[i]) * k) / 16;
        return p;
    }

    // ------------------------------------------------------------------ the effects' one number

    /** {@code pitch} = Minecraft's (+ = down) and {@code yaw}: every effect that is aimed or has curls and hearts gets this. */
    public static int aim(double pitch, double yaw) {
        return (int) Math.round((Math.clamp(pitch, -90, 90) + 90) * 5) * 1000 + Math.floorMod(Math.round(yaw), 360);
    }

    /** The kite's line: which way it goes up, and how long it is in blocks. */
    public static int line(double pitch, double blocks) {
        return (int) Math.round((Math.clamp(pitch, -90, 90) + 90) * 5) * 1000 + Math.clamp(Math.round(blocks * 16), 1, 999);
    }

    /** Eye of the Storm: is a mob at horizontal distance {@code d} from her caught by the tornado's wall? */
    public static boolean onEdge(double d, double radius, double band) {
        return d <= radius + band;
    }

    // ------------------------------------------------------------------ healing + the Wind Gauge

    /** HP actually restored by healing {@code amount} at {@code health} of {@code max} (overheal is not counted). */
    public static double healed(double health, double max, double amount) {
        if (amount <= 0 || health <= 0) return 0;
        return Math.max(0, Math.min(max, health + amount) - health);
    }

    /** The Wind Gauge (0..max). Fills from HP she heals on others and from moving; full = Eye of the Storm. */
    public static final class Gauge {
        private final double max;
        private double value;
        private double moved;

        public Gauge(double max) {
            this.max = max;
        }

        public double value() {
            return value;
        }

        public double max() {
            return max;
        }

        public boolean full() {
            return value >= max - 1e-9;
        }

        /** Adds points (clamped to max). @return points actually added */
        public double add(double points) {
            double before = value;
            value = Math.max(0, Math.min(max, value + points));
            return value - before;
        }

        /** Walked {@code blocks}: +1 point per {@code blocksPerPoint}. Steps longer than {@code maxStep} (teleports,
         *  riding fast) don't count. @return points added */
        public double move(double blocks, double blocksPerPoint, double maxStep) {
            if (blocks <= 0 || blocks > maxStep || blocksPerPoint <= 0) return 0;
            moved += blocks;
            int points = (int) Math.floor(moved / blocksPerPoint);
            if (points <= 0) return 0;
            moved -= points * blocksPerPoint;
            return add(points);
        }

        public void set(double v) {
            value = Math.max(0, Math.min(max, v));
        }

        public void reset() {
            value = 0;
            moved = 0;
        }

        /** Whole points, as shown. */
        public int shown() {
            return (int) Math.floor(value + 1e-9);
        }
    }

    /**
     * Eye of the Storm fires on its own only when the gauge is full AND a fight is on (Kyle's spec: an enemy within
     * ~16 targeting a player); otherwise it waits at 100. Never while one is already running.
     */
    public static boolean eyeFires(boolean full, boolean fightOn, boolean eyeRunning) {
        return full && fightOn && !eyeRunning;
    }

    // ------------------------------------------------------------------ Bedrock HUD codes

    public static final String GAUGE_PREFIX = "helwind:";
    public static final String[] SKILL_PREFIX = {"helkw7:", "helkw8:", "helkw9:"};
    public static final char[] SKILL_LETTER = {'a', 'b', 'c'};

    /** The Wind Gauge bar code: the Umbra bar's format (same pack drawing), form 'e' while the Eye is running. */
    public static String gaugeCode(double value, double max, boolean eye) {
        return UmbraCode.encode(value, max, eye);
    }

    /** A skill button's cooldown code: its letter + the seconds left (0 = ready, at most 9). */
    public static String skillCode(int button, long remainingMs) {
        return SKILL_LETTER[button] + "" + VeilStepRules.shownSeconds(remainingMs);
    }

    // ------------------------------------------------------------------ hidden features

    /** Herding modes for Shepherd's Breeze. */
    public enum Herding { ALWAYS, OUT_OF_COMBAT, CROUCH;

        public static Herding parse(String s) {
            try {
                return valueOf(s.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
            } catch (RuntimeException e) {
                return ALWAYS;
            }
        }
    }

    /** Does herding run right now? */
    public static boolean herding(Herding mode, boolean inCombat, boolean crouching) {
        return switch (mode) {
            case ALWAYS -> true;
            case OUT_OF_COMBAT -> !inCombat;
            case CROUCH -> crouching;
        };
    }

    /** A herded sheep at distance {@code d}: walk to her until {@code stop} blocks away, then stand. */
    public static boolean sheepWalks(double d, double radius, double stop) {
        return d <= radius && d > stop;
    }

    /** The wool block for a dye colour name (WHITE -> WHITE_WOOL). */
    public static String woolFor(String dyeColor) {
        return dyeColor.toUpperCase(Locale.ROOT) + "_WOOL";
    }

    /**
     * What Garden Breath helps to grow (Kyle 2026-12-24): saplings and planted crops, nothing else. CutieCorgi makes crops grow,
     * miriyoku harvests the ripe ones (Gale Harvest). Not torchflower and pitcher crops: they become flowers, and flowers are
     * Narashi's. Not potted plants either.
     */
    public static final Set<String> GROWERS = Set.of("MANGROVE_PROPAGULE", "BAMBOO_SAPLING", "WHEAT", "CARROTS", "POTATOES", "BEETROOTS",
            "MELON_STEM", "PUMPKIN_STEM", "NETHER_WART", "COCOA");

    public static boolean garden(String material) {
        String m = material.toUpperCase(Locale.ROOT);
        return !m.startsWith("POTTED_") && (m.endsWith("_SAPLING") || GROWERS.contains(m));
    }

    /** In-game sunset window, and which day it is (so the kite flies once per sunset). */
    public static boolean sunset(long dayTime, long from, long to) {
        long t = Math.floorMod(dayTime, 24000L);
        return t >= from && t <= to;
    }

    public static long day(long fullTime) {
        return Math.floorDiv(fullTime, 24000L);
    }
}
