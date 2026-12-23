package com.houseofel.builder.visual;

import org.bukkit.util.Vector;

/**
 * Picks how a Groundworker walks. The choice is made once, when a move starts, and kept until that
 * move ends: re-choosing on the way would slow him down over the last blocks of every long run.
 */
public final class GroundworkerWalk {
    public enum Gait { NONE, TRUDGE, HUSTLE }

    /** Extra blocks walked before the distance estimate is judged wrong. */
    private static final double MISJUDGED = 0.5;

    private final double stillBelow;
    private final double trudgeUpTo;
    private Gait gait = Gait.NONE;
    private Vector goal;
    private boolean open;
    private double travelled;

    public GroundworkerWalk(double stillBelow, double trudgeUpTo) {
        if (!(stillBelow >= 0) || !(trudgeUpTo >= stillBelow) || !Double.isFinite(trudgeUpTo))
            throw new IllegalArgumentException("Walk distances must be 0 <= still-below <= trudge-up-to");
        this.stillBelow = stillBelow;
        this.trudgeUpTo = trudgeUpTo;
    }

    public Gait choose(double distance, boolean working) {
        if (working && distance < stillBelow) return Gait.NONE;
        return distance <= trudgeUpTo ? Gait.TRUDGE : Gait.HUSTLE;
    }

    /**
     * A navigation started. A retry towards the same goal (the jobs re-ask Citizens when a path is
     * slow to engage) is still the same move, so it keeps the first choice.
     */
    public Gait begin(Vector newGoal, double distance, boolean working) {
        if (continues(newGoal)) return gait;
        goal = newGoal.clone();
        open = true;
        travelled = 0;
        return gait = choose(distance, working);
    }

    /** True when this goal belongs to the move that is already going on. */
    public boolean continues(Vector newGoal) {
        return open && goal != null && goal.distanceSquared(newGoal) < 0.01;
    }

    /** The real route is known now, a moment after the move began and before any walk was shown. */
    public Gait settle(double distance, boolean working) { return gait = choose(distance, working); }

    /**
     * Counts ground really covered. Only a wrong estimate (a route that turned out much longer than
     * measured) can change the choice, and only upwards: a long detour at trudge speed would look
     * like "no progress" to the jobs, and a long one with no walk clip would slide him along.
     * Returns true when the gait changed.
     */
    public boolean travelled(double blocks) {
        travelled += blocks;
        Gait before = gait;
        if (gait == Gait.NONE && travelled > stillBelow + MISJUDGED) gait = Gait.TRUDGE;
        if (gait == Gait.TRUDGE && travelled > trudgeUpTo + MISJUDGED) gait = Gait.HUSTLE;
        return gait != before;
    }

    /** The move is over: he started working, or the job started or stopped. */
    public void end() { open = false; }

    public Gait gait() { return gait; }

    /**
     * How far he will really walk before he is within {@code reach} of {@code point}, measured along
     * the route. Without a route it is the straight line, which is too short for a block high above
     * him: he covers more ground than the distance shrinks by.
     */
    public static double distance(Vector from, Iterable<Vector> route, Vector point, double reach) {
        double straight = Math.max(0, from.distance(point) - reach);
        if (straight == 0 || route == null) return straight;
        double walked = 0;
        Vector at = from;
        for (Vector next : route) {
            if (at == from && next.distanceSquared(from) < 0.5) continue; // the block he stands in
            double part = untilWithin(at, next, point, reach);
            double length = at.distance(next);
            if (part <= 1) return Math.max(straight, walked + length * part);
            walked += length;
            at = next;
        }
        return walked + Math.max(0, at.distance(point) - reach);
    }

    /** Fraction of a-b at which it first comes within reach of the point; above 1 when it never does. */
    private static double untilWithin(Vector a, Vector b, Vector point, double reach) {
        Vector d = b.clone().subtract(a);
        Vector f = a.clone().subtract(point);
        double qa = d.dot(d), qb = 2 * f.dot(d), qc = f.dot(f) - reach * reach;
        if (qc <= 0) return 0;
        double root = qb * qb - 4 * qa * qc;
        if (qa == 0 || root < 0) return 2;
        double t = (-qb - Math.sqrt(root)) / (2 * qa);
        return t >= 0 && t <= 1 ? t : 2;
    }
}
