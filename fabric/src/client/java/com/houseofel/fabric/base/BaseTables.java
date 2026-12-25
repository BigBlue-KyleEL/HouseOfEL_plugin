package com.houseofel.fabric.base;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * Kyle's approved movement numbers (assets/houseofel/base_movement.bin, made by tools/base_movement/build.py from the
 * json files in MC 3D Assets/Player Base Movement). No Minecraft classes in here or in Body and Mover, so that
 * tools/base_movement/check.sh can hold them against the test ticks outside the game.
 */
public final class BaseTables {

    /** Rows of {@code width} numbers, or a grid whose last side is the width. */
    record Table(int[] dims, float[] v) {
        int rows() {
            return dims[0];
        }

        int width() {
            return dims.length == 1 ? 1 : dims[dims.length - 1];
        }
    }

    private static final Map<String, Table> ALL = new HashMap<>();

    static Table idle, walk, sprint, land, air0, air1, fall, heavy, sneakIdle, sneakWalk, tread, swim, sit, bite, eatArm;
    static Table idleHold, walkHold, sprintHold, landHold, air0Hold, air1Hold, fallHold;
    static Table finLean, finHead, finUp, finLeft, finFist, gulpHead, gulpUp, gulpLean;
    static double burpChance;

    /** One of the 14 walking and running clips: which stride (0 walk, 1 sprint, 2 heavy walk), how many a loop, how far ahead. */
    public record Gait(int stride, int strides, double step, int ticks, double sink) {
        /** The clip's tick when our legs are at {@code phase} (in strides). */
        public double tick(double phase) {
            double t = (phase + step) * ticks / strides;
            return t - Math.floor(t / ticks) * ticks;
        }
    }

    private BaseTables() {
    }

    public static void load(InputStream raw) throws IOException {
        try (DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(raw, 1 << 16))) {
            if (in.readInt() != 0x48424D31) throw new IOException("not a movement table file");
            int n = in.readUnsignedShort();
            for (int i = 0; i < n; i++) {
                String name = in.readUTF();
                int[] dims = new int[in.readUnsignedByte()];
                int size = 1;
                for (int d = 0; d < dims.length; d++) size *= dims[d] = in.readUnsignedShort();
                float[] v = new float[size];
                for (int k = 0; k < size; k++) v[k] = in.readFloat();
                ALL.put(name, new Table(dims, v));
            }
        }
        idle = get("idle"); walk = get("walk"); sprint = get("sprint"); land = get("land"); air0 = get("air0"); air1 = get("air1"); fall = get("fall");
        idleHold = get("idle/hold"); walkHold = get("walk/hold"); sprintHold = get("sprint/hold"); landHold = get("land/hold");
        air0Hold = get("air0/hold"); air1Hold = get("air1/hold"); fallHold = get("fall/hold");
        heavy = get("heavy_walk"); sneakIdle = get("sneak_idle"); sneakWalk = get("sneak_walk"); tread = get("tread"); swim = get("swim");
        sit = get("sit"); bite = get("bite"); eatArm = get("eat_arm");
        finLean = get("finish/lean"); finHead = get("finish/head"); finUp = get("finish/up"); finLeft = get("finish/left"); finFist = get("finish/fist");
        gulpHead = get("gulp/head"); gulpUp = get("gulp/up"); gulpLean = get("gulp/lean");
        burpChance = get("burp_chance").v[0];
    }

    private static Table get(String name) throws IOException {
        Table t = ALL.get(name);
        if (t == null) throw new IOException("movement table " + name + " is missing");
        return t;
    }

    /** Legs for a weapon clip: per tick right leg then left leg, 7 numbers each. Null when the file has none under that name. */
    public static float[] legs(String weapon, String clip) {
        Table t = ALL.get("legs/" + weapon + "/" + clip);
        return t == null ? null : t.v;
    }

    /** The clip's length in ticks in the leg file, or -1. */
    public static int legTicks(String weapon, String clip) {
        Table t = ALL.get("legs/" + weapon + "/" + clip);
        return t == null ? -1 : t.dims[0] - 1;
    }

    public static Gait gait(String weapon, String clip) {
        Table t = ALL.get("gait/" + weapon + "/" + clip);
        return t == null ? null : new Gait((int) t.v[0], (int) t.v[1], t.v[2], (int) t.v[3], t.v[4]);
    }

    /** Row x of a table, in between rows blended. loop: the last row runs into the first. */
    static double[] at(Table t, double x, boolean loop) {
        int w = t.width();
        double[] o = new double[w];
        add(o, 0, t, x, loop, 1, 0, w);
        return o;
    }

    /** A table that holds one whole cycle, at share x of it. */
    static double[] cycle(Table t, double x) {
        return at(t, (x - Math.floor(x)) * t.rows(), true);
    }

    /** o[at...] += weight * (columns from..from+count of row x). */
    static void add(double[] o, int at, Table t, double x, boolean loop, double weight, int from, int count) {
        int n = t.rows(), w = t.width(), i = (int) Math.floor(x), a, b;
        double f = x - i;
        if (loop) {
            a = Math.floorMod(i, n);
            b = Math.floorMod(i + 1, n);
        } else if (x < 0) {
            a = b = 0;
        } else {
            a = Math.min(i, n - 1);
            b = Math.min(a + 1, n - 1);
        }
        for (int k = 0; k < count; k++) o[at + k] += weight * (t.v[a * w + from + k] * (1 - f) + t.v[b * w + from + k] * f);
    }

    static double one(Table t, double x) {
        double[] o = new double[1];
        add(o, 0, t, x, false, 1, 0, 1);
        return o[0];
    }
}
