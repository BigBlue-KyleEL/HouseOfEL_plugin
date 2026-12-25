package com.houseofel.weapons.engine;

/**
 * Where he has just been, tick by tick, and how his echo runs back along it after a killing hit (film 6): it hangs in the
 * blow for a breath, then goes faster and faster. The rewind is fx_return.py's {@code back}.
 */
public final class EchoPath {
    /** Ticks the echo lasts, how many copies follow each other, ticks it hangs still. */
    public static final int TICKS = 39, COPIES = 5, BREATH = 4;
    private static final int KEEP = 80, HIT = 34, BLOW = 9;
    private static final double GAP = 1.6, LEAP = 3;

    /** A place he was at; yaw in degrees. */
    public record Spot(double x, double y, double z, float yaw) {
    }

    private final Spot[] ring = new Spot[KEEP];
    private int next, size;

    public void add(double x, double y, double z, float yaw) {
        ring[next] = new Spot(x, y, z, yaw);
        next = (next + 1) % KEEP;
        size = Math.min(KEEP, size + 1);
    }

    public void clear() {
        size = 0;
    }

    /** A copy that later changes do not touch. */
    public EchoPath copy() {
        EchoPath e = new EchoPath();
        System.arraycopy(ring, 0, e.ring, 0, KEEP);
        e.next = next;
        e.size = size;
        return e;
    }

    private Spot back(int ago) {
        return ring[Math.floorMod(next - 1 - ago, KEEP)];
    }

    /** How many ticks before the hit copy {@code i} shows, {@code k} ticks after it; 0 while it is still in the blow. */
    public static double ago(double k, int i) {
        double u = Math.max(0, k - BREATH);
        double film = HIT + BLOW - BLOW * Math.min(1, u / 7) - Math.pow(Math.max(0, u - 7), 1.42) * .62 - i * GAP;
        return Math.max(0, HIT - film);
    }

    /** Where he was {@code ago} ticks before the last one; never further back than his last teleport. Null = nothing known. */
    public Spot at(double ago) {
        if (size == 0) return null;
        int n = (int) ago;
        Spot s = back(0);
        for (int i = 1; i <= Math.min(n + 1, size - 1); i++) {
            Spot b = back(i);
            if (Math.abs(b.x - s.x) > LEAP || Math.abs(b.y - s.y) > LEAP * 1.4 || Math.abs(b.z - s.z) > LEAP) return s;
            if (i == n + 1) {
                double f = ago - n, turn = ((b.yaw - s.yaw) % 360 + 540) % 360 - 180;
                return new Spot(s.x + (b.x - s.x) * f, s.y + (b.y - s.y) * f, s.z + (b.z - s.z) * f, (float) (s.yaw + turn * f));
            }
            s = b;
        }
        return s;
    }

    /** He hardly moved in the last two seconds: his echo is a man who stands there. */
    public boolean stood() {
        Spot a = at(0), b = at(40);
        return a == null || Math.hypot(a.x - b.x, a.z - b.z) < 2.5;
    }
}
