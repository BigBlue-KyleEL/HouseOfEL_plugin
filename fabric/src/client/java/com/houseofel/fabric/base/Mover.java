package com.houseofel.fabric.base;

import com.houseofel.fabric.base.BaseTables.Table;

import java.util.Arrays;

import static com.houseofel.fabric.base.Body.*;

/**
 * How one player moves without a weapon clip: which movement is on, how far into it, how they blend. Port of
 * runtime.py and runtime2.py (Kyle's reference). {@link #tick} once a game tick, {@link #pose} once a frame.
 */
public final class Mover {

    static final int SNEAK = 0, TREAD = 1, SWIM = 2, CLIMB = 3, RIDE = 4, USE = 5, FIN = 6, BOW = 7;
    static final int NO_RIDE = 0, SIT = 1, HORSE = 2, BOAT = 3;
    static final int NOTHING = 0, EAT = 1, DRINK = 2, DRAW = 3;
    /** Model pixels in a block at player scale. */
    static final double PXB = 16 / .9375;
    /** Ticks: the landing, the big ending of a meal, the quiet one. */
    private static final int LAND = 12, END = 30, GULP = 12;

    /** What the player is doing this tick, apart from moving. */
    public static final class Env {
        public boolean sneak, water, swim, climb, ate, burp, shot;
        public int ride, use;
        /** Ticks the item has been in use (0: count here) and the tick of the first crunch; in the other hand than the main one. */
        public int used, firstBite = 8;
        public boolean other;
        public double y, gait, go, oarL, oarR, lookYaw, lookPitch;
    }

    static final class State implements Cloneable {
        double phase = .30, wm, ws, wa, t, vy, run, lt = 99, la, lean, side, fk, h;
        int lead = 1;
        double sp, sw, tk, u, fk2 = 99, lk = 99, sm, yaw, pitch, go, gait, oarL, oarR, y, gu = 99, ud, heavy, clock;
        int kind, ride, firstBite = 8;
        /** other: with the other hand; again: the next one straight after the last, without letting go. */
        boolean other, again;
        double[] w = new double[8];

        State copy() {
            try {
                State o = (State) clone();
                o.w = w.clone();
                return o;
            } catch (CloneNotSupportedException e) {
                throw new AssertionError(e);
            }
        }
    }

    State p, c = new State();
    private int airTicks;
    private double lastYaw = Double.NaN, vx, vz, leanV, sideV;
    /** Something is in the right hand; the Hadal Knell is carried (its own walk). Set before tick. */
    public boolean hold, heavy;

    /** The bow's place in the hand during the last pose: how much of it counts, and how far it is drawn. */
    public Held bow;
    public double bowWeight, bowDraw;

    public Mover() {
        this(false, 0);
    }

    Mover(boolean hold, double idle) {
        this.hold = hold;
        c.h = hold ? 1 : 0;
        c.t = idle;
        p = c.copy();
    }

    /** dx, dz: blocks moved this tick; vy: vertical speed; yaw: body yaw in degrees (0 = -z, + = turns left). */
    public void tick(double dx, double dz, double vy, boolean ground, boolean sprint, double yaw, Env e) {
        p = c;
        State s = c = p.copy();
        boolean ride = e.ride != NO_RIDE, busy = e.water || e.swim || e.climb || ride;
        s.heavy += Math.clamp((heavy ? 1. : 0.) - s.heavy, -.2, .2);        // 5 ticks between the two walks
        base(s, ride ? 0 : dx, ride ? 0 : dz, busy ? 0 : vy, busy || ground, sprint, yaw);
        s.tk++;
        double sp = Math.hypot(dx, dz);
        if (s.w[SWIM] < .02 && e.swim) s.sw = .60;         // a swim starts with hands gathered at the chest, then the kick
        go(s, SNEAK, e.sneak, .34, .30);
        go(s, SWIM, e.swim, .22, .26);
        go(s, TREAD, e.water && !e.swim && !ground, .22, .3);
        go(s, CLIMB, e.climb, .45, .4);
        go(s, RIDE, ride, .5, .4);
        if (ride) {
            s.ride = e.ride;
            s.gait = e.gait;
            s.go += (e.go - s.go) * .2;
            s.oarL = e.oarL;
            s.oarR = e.oarR;
        }
        boolean back = -dx * Math.sin(yaw * D) - dz * Math.cos(yaw * D) < -.02;
        s.sm += (Math.min(1, sp / .045) - s.sm) * .4;
        s.sp += (back ? -1 : 1) * sp * PXB / 21 / Math.max(.4, s.sm);
        s.sw += clamp(.55 + sp * 2.2 + Math.abs(vy) * 2.2, .6, 1.25) / 26;
        s.y = e.y;
        if (e.use != NOTHING) {
            if (s.u == 0 || e.use != s.kind) {
                s.kind = e.use;
                s.u = 0;
                s.again = false;
            } else if (e.used > 0 && e.used < s.u) {
                s.again = true;
            }
            s.other = e.other;
            s.firstBite = e.firstBite;
            s.u = e.used > 0 ? e.used : s.u + 1;
            if (s.w[FIN] > 0) s.fk2 = 99;
        }
        go(s, USE, e.use == EAT || e.use == DRINK, .36, .30);
        go(s, BOW, e.use == DRAW, .36, .16);
        s.gu = Math.min(99, s.gu + 1);
        if (e.ate && !e.burp) {
            s.gu = 0;
            s.fk2 = 99;
        } else if (e.ate) {
            s.fk2 = s.kind == EAT ? 0 : 99;
        } else {
            s.fk2 = Math.min(99, s.fk2 + 1);
        }
        s.w[FIN] = s.fk2 < END ? 1 : 0;
        s.lk = e.shot ? 0 : Math.min(99, s.lk + 1);
        if (e.use == NOTHING) {
            if (s.u != 0) s.ud = s.u;
            s.u = 0;
        }
        s.yaw = e.lookYaw;
        s.pitch = e.lookPitch;
        clock(s);
    }

    private static void go(State s, int k, boolean on, double up, double down) {
        s.w[k] += ((on ? 1 : 0) - s.w[k]) * (on ? up : down);
        if (s.w[k] < .004 && !on) s.w[k] = 0;
    }

    /** Standing, walking, sprinting, jumping: part 1. */
    private void base(State s, double dx, double dz, double vy, boolean ground, boolean sprint, double yaw) {
        double sp = Math.hypot(dx, dz), fx = -Math.sin(yaw * D), fz = -Math.cos(yaw * D);
        boolean back = dx * fx + dz * fz < -.02, up = !ground;
        double dy = Double.isNaN(lastYaw) ? 0 : mod(yaw - lastYaw + 180, 360) - 180;
        lastYaw = yaw;
        airTicks = up ? airTicks + 1 : 0;
        boolean flying = up && (airTicks >= 3 || vy > .25 || s.wa > .3);
        if (flying && s.wa < .05) {                        // take-off: the foot on the ground pushes, the other knee leads
            s.lead = mod(s.phase, 1) < .5 ? 1 : -1;
            s.run = back ? 0 : clamp((sp - .12) / .14, 0, 1);
            s.fk = 0;
        }
        if (ground && s.wa > .4 && s.lt > 3) {             // touch-down: the leading foot lands first
            s.la = clamp((-s.vy - .10) / .75, .22, 1);
            s.lt = -1;
            if (s.run > .3) s.phase = s.lead > 0 ? .5 : 0;
        }
        s.lt = Math.min(99, s.lt + 1);
        s.wa += ((flying ? 1 : 0) - s.wa) * (flying ? .62 : .72);
        if (s.wa < .02 && !flying) s.wa = 0;
        if (up) {
            s.vy = vy;
            s.fk++;
            s.run += (clamp((sp - .12) / .14, 0, 1) * (back ? 0 : 1) - s.run) * .12;
        }
        double tm = sm(sp / .10);
        s.wm += (tm - s.wm) * (tm > s.wm ? .5 : .38);
        s.ws += ((sprint && !back ? 1 : 0) - s.ws) * .28;
        if (s.wm < .03 && tm < .01) {                      // the next walk starts with a push off the left foot
            s.wm = 0;
            s.phase = .30;
        }
        if (s.wa < .5) s.phase += (back ? -1 : 1) * sp * PXB / ((40 * (1 - s.ws) + 50 * s.ws) * Math.max(.4, s.wm));
        s.t = s.wm < .5 && s.wa < .5 ? s.t + 1 : 0;
        s.h += ((hold ? 1 : 0) - s.h) * .35;
        double a = (dx - vx) * fx + (dz - vz) * fz, tl = clamp(a * 75, -9, 9) * (s.wa < .5 ? 1 : .3);
        vx = dx;
        vz = dz;
        leanV = (leanV + (tl - s.lean) * .30) * .60;
        s.lean += leanV;
        double ts = clamp(dy * sp * 3.2, -8, 8) * (1 - s.wa);
        sideV = (sideV + (ts - s.side) * .28) * .58;
        s.side += sideV;
    }

    // ---- the smoothed clock of part 3: runs with the stride, never jumps
    private boolean started;

    private void clock(State s) {
        boolean air = s.wa > .5;
        double d = started ? s.phase - p.phase : 0;
        started = true;
        s.clock += Math.abs(d) < .25 && !air ? d : air ? .02 : .08;
        if (!air) s.clock += (mod(s.phase - s.clock + .5, 1) - .5) * .22;
    }

    /** Strides since the start, for the walking and running clips. */
    public double clock(double pt) {
        return p.clock + (c.clock - p.clock) * pt;
    }

    public boolean flying() {
        return c.wa > .5;
    }

    /** How much of each movement is in the pose now, 0..1. */
    public double weight(int k, double pt) {
        return p.w[k] + (c.w[k] - p.w[k]) * pt;
    }

    /** How much of the big or quiet ending of a meal is still running. */
    public boolean ending() {
        return c.fk2 < END || c.gu < GULP;
    }

    // ---- once a frame
    private static double mix(double a, double b, double t) {
        return a + (b - a) * t;
    }

    /** One of the tables of part 1 with its right arm for an empty hand (h 0) or a full one (h 1). */
    private static void put(double[] o, Table free, Table held, double x, boolean loop, double w, double h) {
        if (w == 0) return;
        if (h <= .01) {
            BaseTables.add(o, 0, free, x, loop, w, 0, 42);
            return;
        }
        BaseTables.add(o, 0, free, x, loop, w, 0, 14);
        BaseTables.add(o, 14, free, x, loop, w * (1 - h), 14, 7);
        BaseTables.add(o, 14, held, x, loop, w * h, 0, 7);
        BaseTables.add(o, 21, free, x, loop, w, 21, 21);
    }

    private static final int[] OTHER = {TORSO, HEAD, ARM_L, ARM_R, LEG_L, LEG_R};

    static double[] mirror(double[] v) {
        double[] o = new double[42];
        for (int i = 0; i < 6; i++) {
            int a = i * 7, b = OTHER[i] * 7;
            o[a] = -v[b];
            o[a + 1] = v[b + 1];
            o[a + 2] = v[b + 2];
            o[a + 3] = v[b + 3];
            o[a + 4] = -v[b + 4];
            o[a + 5] = -v[b + 5];
            o[a + 6] = v[b + 6];
        }
        return o;
    }

    private static void scale(double[] o, double w) {
        for (int i = 0; i < 42; i++) o[i] *= w;
    }

    private double[] walking(double pt) {
        State a = p, b = c;
        double phase = Math.abs(b.phase - a.phase) > .3 ? b.phase : mix(a.phase, b.phase, pt), t = b.t < a.t ? b.t : mix(a.t, b.t, pt), fk = b.fk < a.fk ? b.fk : mix(a.fk, b.fk, pt);
        double lt = b.lt < a.lt ? b.lt > 0 ? b.lt + pt - 1 : 0 : mix(a.lt, b.lt, pt), wm = mix(a.wm, b.wm, pt), ws = mix(a.ws, b.ws, pt), wa = mix(a.wa, b.wa, pt);
        double vy = mix(a.vy, b.vy, pt), run = mix(a.run, b.run, pt), h = mix(a.h, b.h, pt), hv = mix(a.heavy, b.heavy, pt);
        double[] o = new double[42];
        put(o, BaseTables.idle, BaseTables.idleHold, t, true, 1 - wm, h);
        put(o, BaseTables.walk, BaseTables.walkHold, phase * 48, true, wm * (1 - ws) * (1 - hv), h);
        if (hv > 0) BaseTables.add(o, 0, BaseTables.heavy, phase * 48, true, wm * (1 - ws) * hv, 0, 42);
        put(o, BaseTables.sprint, BaseTables.sprintHold, phase * 48, true, wm * ws, h);
        if (lt < LAND) {
            double w = b.la * (1 - .72 * wm * (1 - .62 * b.la)) * (1 - sm((lt - 6) / 6));
            scale(o, 1 - w);
            put(o, BaseTables.land, BaseTables.landHold, lt * 2, false, w, h);
        }
        if (wa > 0) {
            double i = (.42 - clamp(vy, -1.6, .42)) / 2.02 * 40, fl = sm((-vy - .75) / .7);
            double[] l = new double[42];
            // jumping off the other foot, the table's left arm becomes his right one: nothing in the tables holds an item there
            double hh = b.lead < 0 ? 0 : h;
            put(l, BaseTables.air0, BaseTables.air0Hold, i, false, (1 - run) * (1 - fl), hh);
            put(l, BaseTables.air1, BaseTables.air1Hold, i, false, run * (1 - fl), hh);
            put(l, BaseTables.fall, BaseTables.fallHold, fk, true, fl, hh);
            if (b.lead < 0) l = mirror(l);
            for (int k = 0; k < 42; k++) o[k] = o[k] * (1 - wa) + l[k] * wa;
        }
        return tilt(o, -mix(a.lean, b.lean, pt), mix(a.side, b.side, pt));
    }

    /** The upper body leans into speeding up, braking and turning, about the hips. */
    private static double[] tilt(double[] o, double lean, double side) {
        if (Math.abs(lean) + Math.abs(side) < .05) return o;
        double[] m = mul(rx(lean), rz(side)), h = hips(o);
        for (int n = 0; n < 4; n++) {
            int i = n * 7;
            double[] at = sub(add(on(m, sub(add(PIV[n], pos(o, n)), h)), h), PIV[n]);
            System.arraycopy(at, 0, o, i, 3);
            if (n == HEAD) continue;
            double[] e = euler(mul(m, turned(o, n)));
            for (int k = 0; k < 3; k++) o[i + 3 + k] = near(e[k], o[i + 3 + k]);
        }
        return o;
    }

    public double[] pose(double pt) {
        return pose(pt, mix(p.yaw, c.yaw, pt), mix(p.pitch, c.pitch, pt));
    }

    /** 42 numbers. look: yaw left +, pitch up +, against the body. */
    public double[] pose(double pt, double lookYaw, double lookPitch) {
        State a = p, b = c;
        double[] o = walking(pt);
        double tk = mix(a.tk, b.tk, pt), h = mix(a.h, b.h, pt), w = weight(SNEAK, pt);
        if (w > 0) {
            double[] q = BaseTables.at(BaseTables.sneakIdle, tk, true);
            sneakHold(q, h, 34 + (26 + 2 * sinT(tk / 56) - 30) * .4);
            double m = mix(a.sm, b.sm, pt);
            if (m > .01) {
                double x = mix(a.sp, b.sp, pt);
                double[] r = BaseTables.cycle(BaseTables.sneakWalk, x);
                sneakHold(r, h, 34 + 15 * cosT(x - .08) * .4);
                blend(q, r, m, 0, 6);
            }
            blend(o, q, w, 0, 6);
        }
        w = weight(TREAD, pt);
        if (w > 0) blend(o, BaseTables.cycle(BaseTables.tread, tk / 30), w, 0, 6);
        w = weight(SWIM, pt);
        if (w > 0) {        // arms go by way of the chest: from hanging to overhead there is no shortest way
            double[] q = BaseTables.cycle(BaseTables.swim, mix(a.sw, b.sw, pt)), g = BaseTables.cycle(BaseTables.swim, .66), m = o.clone();
            blend(o, q, w, 0, 6);
            blend(m, g, Math.min(1, 2 * w), ARM_R, LEG_R);
            blend(m, q, Math.max(0, 2 * w - 1), ARM_R, LEG_R);
            System.arraycopy(m, 17, o, 17, 4);
            System.arraycopy(m, 24, o, 24, 4);
        }
        w = weight(CLIMB, pt);
        if (w > 0) blend(o, climb(mix(a.y, b.y, pt), tk), w, 0, 6);
        w = weight(RIDE, pt);
        if (w > 0) {
            double[] q = b.ride == SIT ? BaseTables.at(BaseTables.sit, tk, true) : b.ride == HORSE ? astride(mix(a.gait, b.gait, pt), mix(a.go, b.go, pt), tk)
                    : row(Math.abs(b.oarL - a.oarL) < 2 ? mix(a.oarL, b.oarL, pt) : b.oarL, Math.abs(b.oarR - a.oarR) < 2 ? mix(a.oarR, b.oarR, pt) : b.oarR);
            blend(o, q, w, 0, 6);
        }
        if (b.other) {          // the same with the other hand
            o = mirror(o);
            hands(o, pt, -lookYaw, lookPitch);
            return mirror(o);
        }
        hands(o, pt, lookYaw, lookPitch);
        return o;
    }

    /** The bow is in the left hand of {@link #pose}'s pose. */
    boolean other() {
        return c.other;
    }

    /** How much he walks (0 standing) and how much of that is sprinting. */
    public double walk(double pt) {
        return mix(p.wm, c.wm, pt);
    }

    public double sprint(double pt) {
        return mix(p.ws, c.ws, pt);
    }

    /** 1 = on his feet and still. */
    public double stand(double pt) {
        double o = 0;
        for (int k = SNEAK; k <= RIDE; k++) o = Math.max(o, weight(k, pt));
        return (1 - walk(pt)) * (1 - mix(p.wa, c.wa, pt)) * (1 - o);
    }

    /** Sneaking with something in the hand: the arm is held a little further up, in the torso's space. */
    private static void sneakHold(double[] q, double h, double pitch) {
        if (h <= .01) return;
        double[] r = mul(turned(q, TORSO), mul(rz(11), ry(8), rx(pitch))), free = turned(q, ARM_R);
        set(q, ARM_R, pos(q, ARM_R), turn(free, r, h), q[20] * (1 - h) + 56 * h);
    }

    /** Looking, eating, drinking, the end of a meal, the bow. */
    private void hands(double[] o, double pt, double lookYaw, double lookPitch) {
        State a = p, b = c;
        int k = b.kind;
        double u = b.u != 0 || a.u != 0 ? (b.u != 0 ? b.u : a.u + 1) - 1 + pt : b.ud, nod = 0, tilt = 0, r = 0, w = weight(USE, pt);
        boolean meal = w > 0 && (k == EAT || k == DRINK);
        if (meal && k == EAT) {
            double first = b.firstBite, bites = u - first;
            if (bites >= -2) {
                double[] q = BaseTables.at(BaseTables.bite, mod(bites, 4) * 8, false);
                r = q[0];
                nod = q[1];
                tilt = q[2];
            } else {
                r = sm(1 - u / (first + 1)) * .8 + .2;
                if (b.again) r = Math.min(r, .2 + .8 * sm(u / 4));       // the hand is still at his mouth
                nod = 3 * sm(u / 6);
            }
            leanBy(o, w * (3.5 - .25 * nod), 0, w * tilt * .4);
        } else if (meal) {
            double back = Math.max(sm((u - 4) / 12), b.again ? 1 - sm(u / 4) : 0);
            nod = 20 * back + 1.5 * Math.sin(u * 1.9) * sm((u - 8) / 3);
            leanBy(o, -w * 5 * back, 0, 0);
        }
        double fk = b.fk2 < END + 1 && b.fk2 > 0 ? b.fk2 - 1 + pt : b.fk2 == 0 ? 0 : 99, gu = b.gu > 0 && b.gu < GULP + 1 ? b.gu - 1 + pt : b.gu == 0 ? 0 : 99;
        double hx = o[10] + nod * w, hy = o[11], hz = o[12] + tilt * w;
        if (fk < END) {
            leanBy(o, BaseTables.one(BaseTables.finLean, fk * 2), 0, 0);
            hx += BaseTables.one(BaseTables.finHead, fk * 2);
        }
        if (gu < GULP) {
            leanBy(o, BaseTables.one(BaseTables.gulpLean, gu * 2), 0, 0);
            hx += BaseTables.one(BaseTables.gulpHead, gu * 2);
        }
        double[] head = mul(ry(lookYaw), rx(lookPitch), rot(hx, hy, hz));
        set(o, HEAD, pos(o, HEAD), head, 0);
        double up = (fk < END ? BaseTables.one(BaseTables.finUp, fk * 2) : 0) + (gu < GULP ? BaseTables.one(BaseTables.gulpUp, gu * 2) : 0);
        o[15] += up;
        o[22] += up;
        if (meal) {
            double[] f = on(mul(flip(turned(o, TORSO)), head), 0, 0, -1), q = o.clone();
            eatArm(q, Math.atan2(-f[0], -f[2]) / D, Math.asin(clamp(f[1], -1, 1)) / D, r);
            blend(o, q, w, ARM_R, ARM_L);
        }
        double left = fk < END ? BaseTables.one(BaseTables.finLeft, fk * 2) : 0;
        if (left > 0) {
            double[] t = thump(BaseTables.one(BaseTables.finFist, fk * 2)), q = o.clone();
            onTorso(q, ARM_L, v(0, 0, 0), t, t[9]);
            blend(o, q, left, ARM_L, LEG_R);
        }
        bow = null;
        w = weight(Mover.BOW, pt);
        if (w > 0 && k == DRAW) aim(o, pt, u, w, lookYaw, lookPitch, head);
    }

    /** The right arm with the food at the mouth (out 0) or pulled away from it (1), for a head turned y, p against the chest. */
    private static void eatArm(double[] q, double y, double p, double out) {
        double a = (clamp(y, -60, 60) + 60) / 20, b = (clamp(p, -60, 60) + 60) / 20;
        int i = Math.min(5, (int) a), j = Math.min(5, (int) b);
        double[] lo = corner(i, j, out), hi = corner(i, j + 1, out), lo1 = corner(i + 1, j, out), hi1 = corner(i + 1, j + 1, out);
        double x = a - i, z = b - j;
        double[] m = turn(turn(rot(lo[3], lo[4], lo[5]), rot(lo1[3], lo1[4], lo1[5]), x), turn(rot(hi[3], hi[4], hi[5]), rot(hi1[3], hi1[4], hi1[5]), x), z), n = new double[7];
        for (int k = 0; k < 7; k++) n[k] = (lo[k] * (1 - x) + lo1[k] * x) * (1 - z) + (hi[k] * (1 - x) + hi1[k] * x) * z;
        onTorso(q, ARM_R, n, m, n[6]);
    }

    private static double[] corner(int i, int j, double out) {
        float[] g = BaseTables.eatArm.v();
        double[] o = new double[7];
        int at = (i * 7 + j) * 7;
        for (int k = 0; k < 7; k++) o[k] = g[at + k] * (1 - out) + g[at + 343 + k] * out;
        return o;
    }

    private void aim(double[] o, double pt, double u, double w, double lookYaw, double lookPitch, double[] head) {
        double lk = c.lk > 0 ? c.lk - 1 + pt : 0, d = c.u != 0 ? clamp(u - 3, 0, 20) : 0, loose = 0, pitch = clamp(lookPitch, -80, 80);
        boolean shot = lk < 14 && c.u == 0;
        if (shot) loose = sm(lk / 2.5) * (1 - sm((lk - 6) / 6));
        double drawn = lk >= 14 || c.u != 0 ? d : 20 - 3 * sm(lk / 6), tremble = !shot && d >= 20 ? .25 * Math.sin(u * 2.3) : 0;
        if (shot && 20 * (1 - sm(lk / 1.5)) >= 20) tremble = .25 * Math.sin(u * 2.3);
        Body.Bow b = Body.bow(pitch + tremble, drawn, loose);
        double[] q = o.clone(), h = hips(o), t = mul(ry(lookYaw), b.torso());
        set(q, TORSO, sub(add(on(t, 0, 12, 0), h), PIV[TORSO]), t, 0);
        onTorso(q, ARM_R, b.rightAt(), b.right(), b.right()[9]);
        onTorso(q, ARM_L, b.leftAt(), b.left(), b.left()[9]);
        set(q, HEAD, pos(q, TORSO), head, 0);
        blend(o, q, w, TORSO, LEG_R);
        bow = shot ? Body.bow(pitch, 20 - 3 * sm(lk / 6), 0).item() : b.item();
        bowWeight = w;
        bowDraw = shot ? 0 : d;
    }
}
