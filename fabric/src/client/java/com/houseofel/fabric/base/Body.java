package com.houseofel.fabric.base;

/**
 * The player's body as the movement tables see it: x + = his right, y up, he faces -z, model pixels, degrees turned
 * Z*Y*X. A pose is 42 numbers: torso, head, right arm, left arm, right leg, left leg with position 3, rotation 3 and
 * bend (knee back, elbow forward) each. Port of kin.py and the closed forms of poses2.py. Matrices are 9 numbers, row by row.
 */
public final class Body {

    public static final int TORSO = 0, HEAD = 1, ARM_R = 2, ARM_L = 3, LEG_R = 4, LEG_L = 5;
    static final double D = Math.PI / 180, TAU = 2 * Math.PI;
    /** Where every part turns. */
    static final double[][] PIV = {{0, 24, 0}, {0, 24, 0}, {5, 22, 0}, {-5, 22, 0}, {1.9, 12, 0}, {-1.9, 12, 0}};
    static final double[] HIP = {0, 12, 0};
    static final double[] ONE = {1, 0, 0, 0, 1, 0, 0, 0, 1};

    private Body() {
    }

    static double[] v(double x, double y, double z) {
        return new double[]{x, y, z};
    }

    static double[] rx(double a) {
        double c = Math.cos(a * D), s = Math.sin(a * D);
        return new double[]{1, 0, 0, 0, c, -s, 0, s, c};
    }

    static double[] ry(double a) {
        double c = Math.cos(a * D), s = Math.sin(a * D);
        return new double[]{c, 0, s, 0, 1, 0, -s, 0, c};
    }

    static double[] rz(double a) {
        double c = Math.cos(a * D), s = Math.sin(a * D);
        return new double[]{c, -s, 0, s, c, 0, 0, 0, 1};
    }

    static double[] mul(double[] a, double[] b) {
        double[] o = new double[9];
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) o[r * 3 + c] = a[r * 3] * b[c] + a[r * 3 + 1] * b[3 + c] + a[r * 3 + 2] * b[6 + c];
        }
        return o;
    }

    static double[] mul(double[] a, double[] b, double[] c) {
        return mul(mul(a, b), c);
    }

    static double[] flip(double[] m) {
        return new double[]{m[0], m[3], m[6], m[1], m[4], m[7], m[2], m[5], m[8]};
    }

    static double[] on(double[] m, double[] p) {
        return on(m, p[0], p[1], p[2]);
    }

    static double[] on(double[] m, double x, double y, double z) {
        return new double[]{m[0] * x + m[1] * y + m[2] * z, m[3] * x + m[4] * y + m[5] * z, m[6] * x + m[7] * y + m[8] * z};
    }

    /** Three columns. */
    static double[] cols(double[] a, double[] b, double[] c) {
        return new double[]{a[0], b[0], c[0], a[1], b[1], c[1], a[2], b[2], c[2]};
    }

    public static double[] rot(double x, double y, double z) {
        double cx = Math.cos(x * D), sx = Math.sin(x * D), cy = Math.cos(y * D), sy = Math.sin(y * D), cz = Math.cos(z * D), sz = Math.sin(z * D);
        return new double[]{cz * cy, cz * sy * sx - sz * cx, cz * sy * cx + sz * sx, sz * cy, sz * sy * sx + cz * cx, sz * sy * cx - cz * sx, -sy, cy * sx, cy * cx};
    }

    public static double[] euler(double[] m) {
        return new double[]{Math.atan2(m[7], m[8]) / D, Math.asin(clamp(-m[6], -1, 1)) / D, Math.atan2(m[3], m[0]) / D};
    }

    static double[] add(double[] a, double[] b) {
        return new double[]{a[0] + b[0], a[1] + b[1], a[2] + b[2]};
    }

    static double[] sub(double[] a, double[] b) {
        return new double[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]};
    }

    static double[] mad(double[] a, double[] b, double k) {
        return new double[]{a[0] + b[0] * k, a[1] + b[1] * k, a[2] + b[2] * k};
    }

    static double[] neg(double[] a) {
        return new double[]{-a[0], -a[1], -a[2]};
    }

    static double dot(double[] a, double[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    static double[] cross(double[] a, double[] b) {
        return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    static double[] unit(double[] a) {
        double n = 1 / Math.sqrt(dot(a, a));
        return new double[]{a[0] * n, a[1] * n, a[2] * n};
    }

    static double clamp(double x, double a, double b) {
        return Math.min(b, Math.max(a, x));
    }

    static double sm(double x) {
        x = clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    static double cosT(double x) {
        return Math.cos(TAU * x);
    }

    static double sinT(double x) {
        return Math.sin(TAU * x);
    }

    /** The same angle, written as close to {@code to} as it goes, so that a number by number blend takes the short way. */
    public static double near(double a, double to) {
        return to + mod(a - to + 180, 360) - 180;
    }

    static double mod(double a, double n) {
        double r = a % n;
        return r < 0 ? r + n : r;
    }

    /** From a to b by share w along the shortest turn. */
    static double[] turn(double[] a, double[] b, double w) {
        if (w <= 0) return a;
        if (w >= 1) return b;
        double[] r = mul(flip(a), b);
        double ang = Math.acos(clamp((r[0] + r[4] + r[8] - 1) / 2, -1, 1));
        if (ang < 1e-6) return a;
        double[] n;
        if (ang > 3.1) {        // nearly half a turn: the axis is in the even part
            int k = r[0] > r[4] && r[0] > r[8] ? 0 : r[4] > r[8] ? 1 : 2;
            double[] c = {(r[k] + r[k * 3]) / 2, (r[3 + k] + r[k * 3 + 1]) / 2, (r[6 + k] + r[k * 3 + 2]) / 2};
            c[k] = r[k * 4] - Math.cos(ang);
            n = unit(c);
            if (dot(n, v(r[7] - r[5], r[2] - r[6], r[3] - r[1])) < 0) n = neg(n);
        } else {
            double s = 1 / (2 * Math.sin(ang));
            n = v((r[7] - r[5]) * s, (r[2] - r[6]) * s, (r[3] - r[1]) * s);
        }
        double t = ang * w, c = Math.cos(t), s = Math.sin(t), q = 1 - c, x = n[0], y = n[1], z = n[2];
        return mul(a, new double[]{c + q * x * x, q * x * y - s * z, q * x * z + s * y, q * x * y + s * z, c + q * y * y, q * y * z - s * x,
                q * x * z - s * y, q * y * z + s * x, c + q * z * z});
    }

    // ---- reading and writing a part of a pose
    static double[] pos(double[] p, int part) {
        int i = part * 7;
        return new double[]{p[i], p[i + 1], p[i + 2]};
    }

    static double[] turned(double[] p, int part) {
        int i = part * 7 + 3;
        return rot(p[i], p[i + 1], p[i + 2]);
    }

    static void set(double[] p, int part, double[] pos, double[] m, double bend) {
        int i = part * 7;
        double[] e = euler(m);
        p[i] = pos[0];
        p[i + 1] = pos[1];
        p[i + 2] = pos[2];
        p[i + 3] = e[0];
        p[i + 4] = e[1];
        p[i + 5] = e[2];
        p[i + 6] = bend;
    }

    /** p moves towards q by w, the parts from..to (exclusive). Rotations the shortest way. Writes into p. */
    static void blend(double[] p, double[] q, double w, int from, int to) {
        if (w <= 0) return;
        for (int n = from; n < to; n++) {
            int i = n * 7;
            double[] r = turn(turned(p, n), turned(q, n), w);
            double[] at = {p[i] * (1 - w) + q[i] * w, p[i + 1] * (1 - w) + q[i + 1] * w, p[i + 2] * (1 - w) + q[i + 2] * w};
            set(p, n, at, r, p[i + 6] * (1 - w) + q[i + 6] * w);
        }
    }

    /** The point between the two hip joints. */
    /** Where the body of this pose has its lower end: what a walking or running clip is put on (HANDOVER.md, part 4). */
    static double[] waist(double[] p) {
        return add(add(PIV[TORSO], pos(p, TORSO)), on(turned(p, TORSO), sub(HIP, PIV[TORSO])));
    }

    static double[] hips(double[] p) {
        return v(HIP[0] + (p[28] + p[35]) / 2, HIP[1] + (p[29] + p[36]) / 2, HIP[2] + (p[30] + p[37]) / 2);
    }

    /** Turns the upper body about the hips by a little. */
    static void leanBy(double[] p, double l, double t, double r) {
        if (l == 0 && t == 0 && r == 0) return;
        double[] m = mul(rx(-l), ry(t), rz(r)), h = hips(p);
        for (int n = 0; n < 4; n++) {
            double[] at = sub(add(on(m, sub(add(PIV[n], pos(p, n)), h)), h), PIV[n]);
            if (n == HEAD) System.arraycopy(at, 0, p, 7, 3);
            else set(p, n, at, mul(m, turned(p, n)), p[n * 7 + 6]);
        }
    }

    /** An arm given in the torso's own space: shoulder shift, turn, elbow. */
    static void onTorso(double[] p, int arm, double[] off, double[] m, double bend) {
        double[] t = turned(p, TORSO);
        double[] at = add(add(PIV[TORSO], pos(p, TORSO)), on(t, sub(add(PIV[arm], off), PIV[TORSO])));
        set(p, arm, sub(at, PIV[arm]), mul(t, m), bend);
    }

    // ---- limbs that reach for a point: {matrix 9, bend}
    /** Thigh and knee so that the middle of the sole is at c. */
    static double[] leg(double[] hip, double[] c, double yaw) {
        double[] w = sub(c, hip);
        double d = Math.sqrt(dot(w, w)), dd = Math.min(d, 11.995);
        double[] u = {w[0] / d, w[1] / d, w[2] / d};
        double k = Math.acos(clamp((dd * dd - 72) / 72, -1, 1));
        double[] x = on(ry(yaw), 1, 0, 0), n = unit(mad(x, u, -dot(u, x)));
        return limb(u, n, cross(n, u), k / 2, -k / D);
    }

    /** Fist, g below the elbow, on the point t with the elbow towards pole. */
    static double[] reach(double[] s, double[] t, double[] pole, double g) {
        double[] w = sub(t, s);
        double d = Math.sqrt(dot(w, w)), dd = Math.min(Math.max(d, 1.8), 4 + g - .02);
        double[] u = {w[0] / d, w[1] / d, w[2] / d}, p = unit(mad(pole, u, -dot(pole, u))), n = cross(u, neg(p));
        double a = Math.acos(clamp((dd * dd + 16 - g * g) / (8 * dd), -1, 1)), e = Math.acos(clamp((dd * dd - 16 - g * g) / (8 * g), -1, 1));
        return limb(u, n, p, a, e / D);
    }

    private static double[] limb(double[] u, double[] n, double[] side, double a, double bend) {
        double c = Math.cos(a), s = Math.sin(a);
        double[] w = {-(u[0] * c + side[0] * s), -(u[1] * c + side[1] * s), -(u[2] * c + side[2] * s)}, z = cross(n, w);
        return new double[]{n[0], w[0], z[0], n[1], w[1], z[1], n[2], w[2], z[2], bend};
    }

    private static void part(double[] p, int n, double[] joint, double[] m) {
        set(p, n, sub(joint, PIV[n]), m, m[9]);
    }

    private static double[] upper(double[] rt, double[] p, double[] hips) {
        return add(add(on(rt, sub(p, HIP)), HIP), hips);
    }

    /** Horse, donkey, camel, pig, strider. ph: the animal's stride, go 0..1 how fast, k: ticks for the breath. */
    static double[] astride(double ph, double go, double k) {
        double up = go != 0 ? sinT(2 * ph) : 0, br = sinT(k / 52) * (1 - go);
        double[] hips = v(0, .1 + go * (.55 + .75 * up), .4 - go * .5 * cosT(2 * ph)), rt = rx(-(3 + go * (13 + 3.5 * cosT(2 * (ph - .1))) - br));
        double[] p = seated(hips, rt, go * (2 - 2.5 * cosT(2 * (ph - .2))) + .6 * br);
        for (int q = 1; q >= -1; q -= 2) {
            double[] h = add(PIV[q > 0 ? LEG_R : LEG_L], hips);
            part(p, q > 0 ? LEG_R : LEG_L, h, leg(h, v(q * 7.3, 3.3 + go * .5, -2.6 + go * (1.2 + .5 * cosT(2 * ph))), -q * 34));
            double[] s = upper(rt, PIV[q > 0 ? ARM_R : ARM_L], hips);
            part(p, q > 0 ? ARM_R : ARM_L, s, reach(s, v(q * 1.9, 15.6 + go * (1.2 + .7 * sinT(2 * (ph - .12))) + .1 * br,
                    -7.0 - go * (1.2 + .8 * cosT(2 * (ph - .12)))), v(q * .45, -1, .5), 5.2));
        }
        return p;
    }

    private static double[] seated(double[] hips, double[] rt, double headPitch) {
        double[] p = new double[42], top = sub(upper(rt, PIV[TORSO], hips), PIV[TORSO]);
        set(p, TORSO, top, rt, 0);
        set(p, HEAD, top, rx(headPitch), 0);
        return p;
    }

    /** A grip that stays on its rung for a share of the block, then goes up to the next: {height, how far off the ladder}. */
    private static double[] grip(double p, double top, double duty, double out) {
        p = mod(p, 1);
        double block = 17.0667, y0 = (top + .125) * block;
        if (p <= duty) return new double[]{y0 - p * block, 0};
        double u = (p - duty) / (1 - duty), a = y0 - duty * block, m = -(1 - duty) * block, u2 = u * u, u3 = u2 * u, arc = Math.sin(Math.PI * u);
        return new double[]{a * (2 * u3 - 3 * u2 + 1) + m * .35 * (u3 - 2 * u2 + u) + y0 * (3 * u2 - 2 * u3) + m * .6 * (u3 - u2) + .6 * arc, out * Math.pow(Math.max(0, arc), 1.2)};
    }

    /** Ladder and vines. y: height of his feet, so that the hands always meet the same real rungs. k: ticks for the breath. */
    static double[] climb(double y, double k) {
        double z = -6.2, s = sinT(y), tw = 8 * s, roll = 3 * s;
        double[] hips = v(.55 * s, .25, -.7), rt = mul(rx(-3 - .5 * sinT(k / 50)), ry(tw), rz(roll)), rp = ry(-tw * .6), p = new double[42];
        double[] top = sub(upper(rt, PIV[TORSO], hips), PIV[TORSO]);
        set(p, TORSO, top, rt, 0);
        set(p, HEAD, top, rot(2, 0, -roll * .5), 0);
        for (int q = 1; q >= -1; q -= 2) {
            double[] g = grip(q > 0 ? y : y + .5, 1.5, .5, 1.5), f = grip(q > 0 ? y + .5 : y, .25, .36, 2.0);
            double[] a = upper(rt, add(PIV[q > 0 ? ARM_R : ARM_L], v(0, .7 + q * .7 * s, 0)), hips);
            part(p, q > 0 ? ARM_R : ARM_L, a, reach(a, v(q * 3.7, g[0], z + g[1]), v(q * .6, -1, .35), 5.2));
            double[] h = add(add(HIP, hips), on(rp, sub(PIV[q > 0 ? LEG_R : LEG_L], HIP)));
            part(p, q > 0 ? LEG_R : LEG_L, h, leg(h, v(q * 2.7, Math.max(f[0], 1.7), z + 1.6 + f[1]), -q * 24));
        }
        return p;
    }

    /** The grip of the game's own oar at rowing time t (AbstractBoatModel.animatePaddle) in the sitting player's space. */
    private static double[] handle(double t, boolean right) {
        double x = -60 + 45 * (Math.sin(-t) + 1) / 2, y = -45 + 90 * (Math.sin(-t + 1) + 1) / 2, s = 1 / .9375;
        if (right) y = 180 - y;
        double[] b = mul(new double[]{-1, 0, 0, 0, -1, 0, 0, 0, 1}, ry(90)), m = mul(b, mul(rz(.19634955 / D), ry(y), rx(x)));
        double[] a = on(m, 0, 1, -3.4), o = on(b, 3, -5, right ? -9 : 9);
        return v((a[0] + o[0]) * s, (a[1] + o[1]) * s + (6 + .4125 * 16) * s, (a[2] + o[2]) * s);
    }

    /** An oar in each fist. */
    static double[] row(double tl, double tr) {
        double[] l = handle(tl, false), r = handle(tr, true);
        double c = (l[2] + r[2]) / 2 + 3.6, lean = 5 - 2.8 * c, tw = (l[2] - r[2]) * -.8;
        double[] hips = v(0, -.1, 4.4 + .12 * c), rt = mul(rx(-lean), ry(tw)), p = seated(hips, rt, .45 * lean - 2);
        for (int q = 1; q >= -1; q -= 2) {
            double[] h = add(PIV[q > 0 ? LEG_R : LEG_L], hips);
            part(p, q > 0 ? LEG_R : LEG_L, h, leg(h, v(q * 2.9, 10.5, -4.9), -q * 12));
            double[] s = upper(rt, PIV[q > 0 ? ARM_R : ARM_L], hips);
            part(p, q > 0 ? ARM_R : ARM_L, s, reach(s, -q * l[0] <= -q * r[0] ? l : r, v(q * .9, -.8, .7), 5.2));
        }
        return p;
    }

    /** Left fist on the breastbone, d px away from it, in the torso's space: {matrix 9, elbow}. */
    static double[] thump(double d) {
        return reach(PIV[ARM_L], v(-.3, 19.6, -3.9 - d), v(-1, -.75, .1), 5.0);
    }

    // ---- the bow
    /** Where the game draws an item, in the space of the hanging right forearm: item pixel m (0..16) = matrix * m + offset. */
    public record Held(double[] m, double[] o) {
    }

    /** ItemInHandLayer plus the bow model's own display numbers. */
    public static final Held BOW = held(-80, 260, -40, -1, -2, 2.5, .9);
    private static final double[] GRIP = {4.4, 11.6, 8};
    private static final Curve NOCK_X = new Curve(new double[]{0, 3, 13, 20}, new double[]{8.7, 9.6, 11.4, 12.5});
    private static final Curve NOCK_Y = new Curve(new double[]{0, 3, 13, 20}, new double[]{7.3, 6.4, 5.1, 4.5});

    static Held held(double x, double y, double z, double tx, double ty, double tz, double scale) {
        double[] f = {-1, 0, 0, 0, -1, 0, 0, 0, 1}, ra = mul(rx(-90), ry(180)), a = mul(mul(f, ra), mul(rx(x), ry(y), rz(z)));
        for (int i = 0; i < 9; i++) a[i] *= scale;
        return new Held(a, sub(add(on(f, on(ra, 1 + tx, 2 + ty, -10 + tz)), PIV[ARM_R]), on(a, 8, 8, 8)));
    }

    /** torso; arms in the torso's space (shoulder shift, matrix, elbow); the bow in the hand. */
    record Bow(double[] torsoAt, double[] torso, double[] rightAt, double[] right, double[] leftAt, double[] left, Held item) {
    }

    /** pitch: look up +. d: ticks drawn. loose 0..1: the string hand flung open after the shot. */
    static Bow bow(double pitch, double d, double loose) {
        double w = sm(d / 13);
        double[] rl = rx(pitch), rt = mul(rx(pitch * .42 - 1.5 + 2.5 * w), ry(14 + 30 * w)), none = {0, 0, 0}, aim = on(rl, 0, 0, -1), a = BOW.m;
        double[] ar = unit(on(a, -1, 1, 0)), up = unit(on(a, 1, 1, 0)), b = cols(ar, up, cross(ar, up));
        double[] u = on(mul(rl, rz(-16)), 0, 1, 0);
        u = unit(mad(u, aim, -dot(u, aim)));
        double[] wm = mul(mul(cols(aim, u, cross(aim, u)), flip(b)), a);
        double[] f = add(upper(rt, v(0, 23.2, 0), none), on(rl, 1.0 + .8 * (1 - w), -.7, -10.0 - 2.1 * w - .7 * loose + 1.9 * Math.max(0, pitch) / 80));
        double[] sr = upper(rt, PIV[ARM_R], none), r = reach(sr, f, v(.8, -1, .2), 5.2), l = mul(r, rx(r[9]));
        double[] t = add(f, on(wm, NOCK_X.at(d) - GRIP[0], NOCK_Y.at(d) - GRIP[1], 0));
        t = mad(t, add(mad(none, aim, -3.6), on(rt, -2.4, -.3, .6)), loose);
        double[] sl = upper(rt, add(PIV[ARM_L], v(0, .5 * w, 0)), none), q = reach(sl, t, on(rt, -.8, -.55 + .75 * w, .9), 5.0);
        double[] aw = mul(flip(l), wm), back = flip(rt);
        double[] right = mul(back, r), left = mul(back, q);
        return new Bow(sub(upper(rt, PIV[TORSO], none), PIV[TORSO]), rt, none, withBend(right, r[9]), on(back, sub(sl, upper(rt, PIV[ARM_L], none))),
                withBend(left, q[9]), new Held(aw, sub(v(5, 12.8, 0), on(aw, GRIP))));
    }

    private static double[] withBend(double[] m, double bend) {
        double[] o = java.util.Arrays.copyOf(m, 10);
        o[9] = bend;
        return o;
    }

    /** A smooth curve through points that never swings past them (PCHIP). */
    private static final class Curve {
        private final double[] x, y, m;

        Curve(double[] x, double[] y) {
            this.x = x;
            this.y = y;
            int n = x.length;
            double[] h = new double[n - 1], s = new double[n - 1];
            for (int i = 0; i < n - 1; i++) s[i] = (y[i + 1] - y[i]) / (h[i] = x[i + 1] - x[i]);
            m = new double[n];
            for (int i = 1; i < n - 1; i++) {
                double w1 = 2 * h[i] + h[i - 1], w2 = h[i] + 2 * h[i - 1];
                m[i] = s[i - 1] * s[i] <= 0 ? 0 : (w1 + w2) / (w1 / s[i - 1] + w2 / s[i]);
            }
            m[0] = end(h[0], h[1], s[0], s[1]);
            m[n - 1] = end(h[n - 2], h[n - 3], s[n - 2], s[n - 3]);
        }

        private static double end(double h0, double h1, double s0, double s1) {
            double d = ((2 * h0 + h1) * s0 - h0 * s1) / (h0 + h1);
            return d * s0 <= 0 ? 0 : s0 * s1 <= 0 && Math.abs(d) > 3 * Math.abs(s0) ? 3 * s0 : d;
        }

        double at(double t) {
            t = clamp(t, x[0], x[x.length - 1]);
            int i = 0;
            while (i < x.length - 2 && t > x[i + 1]) i++;
            double h = x[i + 1] - x[i], u = (t - x[i]) / h, u2 = u * u, u3 = u2 * u;
            return y[i] * (2 * u3 - 3 * u2 + 1) + m[i] * h * (u3 - 2 * u2 + u) + y[i + 1] * (3 * u2 - 2 * u3) + m[i + 1] * h * (u3 - u2);
        }
    }
}
