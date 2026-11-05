package com.houseofel.travel.logic;

import java.util.ArrayList;
import java.util.List;

/**
 * The whole camera timeline of one swoop, worked out once at the start (pure math, no Bukkit).
 *
 * <p>DIRECT (same world, short enough): SETTLE at the eyes, LIFT above the origin, TRAVEL at cruise height to above
 * the destination, DIVE onto the destination eyes.
 *
 * <p>FADE (other dimension, or further than {@code fade.max-direct-distance}): SETTLE, LIFT, GLIDE_OUT a short way
 * toward the destination, BLACKOUT (fade to black; the camera is moved to the destination side while black),
 * APPROACH at cruise height over the destination, DIVE.
 */
public record SwoopPlan(Mode mode, double horizontalDistance, double travelYaw, double originCruiseY,
                        double destCruiseY, List<Leg> legs) {

    public enum Mode { DIRECT, FADE }

    public enum Kind { SETTLE, LIFT, TRAVEL, GLIDE_OUT, BLACKOUT, APPROACH, DIVE }

    /** Which world the camera is in during a pose: the origin's or the destination's. */
    public enum Side { ORIGIN, DEST }

    public record Pose(Vec3 pos, double yaw, double pitch, Side side) {}

    /**
     * One leg of the timeline. {@code before}/{@code after} are the spline neighbours of {@code from}/{@code to}.
     * BLACKOUT holds still at {@code from} (origin side) until {@code relocateTick}, then holds at {@code to} (dest side).
     */
    public record Leg(Kind kind, Vec3 from, Vec3 to, Vec3 before, Vec3 after, double yaw0, double pitch0,
                      double yaw1, double pitch1, int ticks, Side side, int relocateTick) {

        /** Camera pose {@code tick} ticks into this leg (0..ticks). */
        public Pose sample(int tick) {
            if (kind == Kind.BLACKOUT) {
                return tick < relocateTick ? new Pose(from, yaw0, pitch0, Side.ORIGIN)
                        : new Pose(to, yaw1, pitch1, Side.DEST);
            }
            if (kind == Kind.SETTLE) return new Pose(from, yaw0, pitch0, side);
            double u = PathMath.easeInOutSine(ticks <= 0 ? 1 : (double) tick / ticks);
            Vec3 p = PathMath.catmullRom(before, from, to, after, u);
            return new Pose(p, PathMath.lerpAngle(yaw0, yaw1, u), pitch0 + (pitch1 - pitch0) * u, side);
        }

        public Pose end() {
            return kind == Kind.BLACKOUT ? new Pose(to, yaw1, pitch1, Side.DEST) : new Pose(to, yaw1, pitch1, side);
        }

        public double seconds() {
            return ticks / 20.0;
        }
    }

    /** What the planner needs to know about both ends. Heights are absolute Y values. */
    public record Input(Vec3 originEye, double originYaw, double originPitch, Vec3 destEye, double destYaw,
                        double destPitch, boolean sameWorld, double originTop, double destTop, double pathTop,
                        boolean originCeiling, boolean destCeiling, double originCapY, double destCapY) {}

    public static final int SETTLE_TICKS = 3;

    public int totalTicks() {
        int t = 0;
        for (Leg l : legs) t += l.ticks;
        return t;
    }

    public Leg leg(Kind kind) {
        for (Leg l : legs) if (l.kind == kind) return l;
        return null;
    }

    /** Travel (glide) seconds for a horizontal distance: distance / speed, clamped to the min/max window. */
    public static double travelSeconds(double distance, TravelSettings s) {
        double speed = Math.max(1e-3, s.travelBlocksPerSecond());
        double lo = Math.min(s.travelMinSeconds(), s.travelMaxSeconds());
        double hi = Math.max(s.travelMinSeconds(), s.travelMaxSeconds());
        return PathMath.clamp(distance / speed, lo, hi);
    }

    /** Whether this trip flies the whole way (DIRECT) or fades to black mid-flight (FADE). */
    public static Mode modeFor(boolean sameWorld, double horizontalDistance, TravelSettings s) {
        return !sameWorld || horizontalDistance > s.maxDirectDistance() ? Mode.FADE : Mode.DIRECT;
    }

    /** Cruise height for one end: terrain + lift (or a low ceiling-world hover), never below eyes + min rise. */
    public static double cruiseY(double eyeY, double top, boolean ceiling, double capY, TravelSettings s) {
        double want = ceiling ? eyeY + s.ceilingWorldLift()
                : Math.max((Double.isFinite(top) ? top : eyeY) + s.liftAboveTerrain(), eyeY + s.minRiseAboveEyes());
        double cap = Math.max(capY, eyeY);
        return Math.min(want, cap);
    }

    public static SwoopPlan plan(Input in, TravelSettings s) {
        double dist = in.sameWorld ? in.originEye.horizontalDistance(in.destEye) : Double.POSITIVE_INFINITY;
        Mode mode = modeFor(in.sameWorld, dist, s);
        double travelYaw = PathMath.yawTowards(in.originEye, in.destEye, in.originYaw);
        Vec3 dir = Vec3.horizontalDirection(travelYaw);

        double oCruise = cruiseY(in.originEye.y(), in.originTop, in.originCeiling, in.originCapY, s);
        double dCruise = cruiseY(in.destEye.y(), in.destTop, in.destCeiling, in.destCapY, s);
        if (mode == Mode.DIRECT) {
            double c = Math.max(oCruise, dCruise);
            if (Double.isFinite(in.pathTop) && !in.originCeiling) c = Math.max(c, in.pathTop + s.liftAboveTerrain());
            c = Math.min(c, Math.max(Math.min(in.originCapY, in.destCapY), Math.max(in.originEye.y(), in.destEye.y())));
            oCruise = c;
            dCruise = c;
        }

        Vec3 e0 = in.originEye, e1 = in.destEye;
        Vec3 p1 = e0.withY(oCruise).sub(dir.mul(s.liftBackBlocks()));
        Vec3 p2 = e1.withY(dCruise).sub(dir.mul(s.diveBackBlocks()));
        double p2Yaw = PathMath.yawTowards(p2, e1, travelYaw);
        double p2Pitch = PathMath.pitchTowards(p2, e1);
        double cruisePitch = s.cruisePitch();

        int lift = TravelSettings.ticks(s.liftSeconds());
        int dive = TravelSettings.ticks(s.diveSeconds());
        List<Leg> legs = new ArrayList<>();
        legs.add(new Leg(Kind.SETTLE, e0, e0, e0, e0, in.originYaw, in.originPitch, in.originYaw, in.originPitch,
                SETTLE_TICKS, Side.ORIGIN, 0));

        if (mode == Mode.DIRECT) {
            int travel = TravelSettings.ticks(travelSeconds(p1.horizontalDistance(p2), s));
            legs.add(new Leg(Kind.LIFT, e0, p1, reflect(e0, p1), p2, in.originYaw, in.originPitch, travelYaw,
                    cruisePitch, lift, Side.ORIGIN, 0));
            legs.add(new Leg(Kind.TRAVEL, p1, p2, e0, e1, travelYaw, cruisePitch, p2Yaw, p2Pitch, travel,
                    Side.ORIGIN, 0));
            legs.add(new Leg(Kind.DIVE, p2, e1, p1, reflect(e1, p2), p2Yaw, p2Pitch, in.destYaw, in.destPitch, dive,
                    Side.ORIGIN, 0));
        } else {
            Vec3 g = p1.add(dir.mul(s.glideOutBlocks()));
            Vec3 a = p2.sub(dir.mul(s.approachBlocks()));
            int fadeIn = TravelSettings.ticks(s.fadeInSeconds());
            int hold = TravelSettings.ticks(in.sameWorld ? s.holdSeconds() : s.crossDimensionHoldSeconds());
            legs.add(new Leg(Kind.LIFT, e0, p1, reflect(e0, p1), g, in.originYaw, in.originPitch, travelYaw,
                    cruisePitch, lift, Side.ORIGIN, 0));
            legs.add(new Leg(Kind.GLIDE_OUT, p1, g, e0, reflect(g, p1), travelYaw, cruisePitch, travelYaw,
                    cruisePitch, TravelSettings.ticks(s.glideOutSeconds()), Side.ORIGIN, 0));
            legs.add(new Leg(Kind.BLACKOUT, g, a, g, a, travelYaw, cruisePitch, travelYaw, cruisePitch,
                    fadeIn + hold, Side.DEST, fadeIn));
            legs.add(new Leg(Kind.APPROACH, a, p2, reflect(a, p2), e1, travelYaw, cruisePitch, p2Yaw, p2Pitch,
                    TravelSettings.ticks(s.approachSeconds()), Side.DEST, 0));
            legs.add(new Leg(Kind.DIVE, p2, e1, a, reflect(e1, p2), p2Yaw, p2Pitch, in.destYaw, in.destPitch, dive,
                    Side.DEST, 0));
        }
        return new SwoopPlan(mode, dist, travelYaw, oCruise, dCruise, List.copyOf(legs));
    }

    /** Mirror of {@code other} through {@code p}: a phantom neighbour for the spline's open ends. */
    private static Vec3 reflect(Vec3 p, Vec3 other) {
        return p.mul(2).sub(other);
    }
}
