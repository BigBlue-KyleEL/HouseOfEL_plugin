package com.houseofel.fabric.base;

import com.google.gson.*;
import java.io.*;
import java.nio.file.*;

/** Holds Mover against every test tick in Kyle's table files: 0.05 px and 0.5 degrees. Run by check.sh, not part of the mod. */
public class Check {
    static double[] worst;
    static String[] where;

    static double num(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsDouble() : 0;
    }

    static boolean is(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() && (!o.get(k).getAsJsonPrimitive().isBoolean() || o.get(k).getAsBoolean());
    }

    static void compare(double[] got, JsonArray want, String at) {
        for (int n = 0; n < 6; n++) {
            double[] w = new double[7];
            for (int k = 0; k < 7; k++) w[k] = want.get(n * 7 + k).getAsDouble();
            int i = n * 7;
            double px = 0;
            for (int k = 0; k < 3; k++) px = Math.max(px, Math.abs(got[i + k] - w[k]));
            double[] r = Body.mul(Body.flip(Body.rot(got[i + 3], got[i + 4], got[i + 5])), Body.rot(w[3], w[4], w[5]));
            double s = Math.sqrt(Math.pow(r[7] - r[5], 2) + Math.pow(r[2] - r[6], 2) + Math.pow(r[3] - r[1], 2)) / 2, deg = Math.toDegrees(Math.atan2(s, (r[0] + r[4] + r[8] - 1) / 2)), bend = Math.abs(got[i + 6] - w[6]);
            double[] e = {px, deg, bend};
            for (int k = 0; k < 3; k++) if (e[k] > worst[k]) {
                worst[k] = e[k];
                where[k] = at + "/part" + n;
            }
        }
    }

    static boolean done(String name, int ticks) {
        boolean ok = worst[0] <= .05 && worst[1] <= .5 && worst[2] <= .5;
        System.out.printf("%-24s %4d ticks  %.4f px (%s)  turn %.4f (%s)  bend %.4f (%s)  %s%n", name, ticks, worst[0], where[0], worst[1], where[1], worst[2], where[2], ok ? "ok" : "MISS");
        return ok;
    }

    static void fresh() {
        worst = new double[3];
        where = new String[]{"", "", ""};
    }

    public static void main(String[] a) throws Exception {
        BaseTables.load(new FileInputStream(a[0]));
        boolean ok = true;
        JsonObject one = JsonParser.parseReader(Files.newBufferedReader(Path.of(a[1], "base-movement-tables.json"))).getAsJsonObject();
        Mover m = new Mover();
        fresh();
        int t = 0;
        for (JsonElement q : one.getAsJsonArray("test")) {
            JsonObject w = q.getAsJsonObject();
            m.hold = is(w, "hold");
            m.tick(num(w, "dx"), num(w, "dz"), num(w, "vy"), is(w, "ground"), is(w, "sprint"), num(w, "yaw"), new Mover.Env());
            compare(m.pose(.5), w.getAsJsonArray("pose_at_half"), "" + t++);
        }
        ok &= done("part 1", t);
        JsonObject two = JsonParser.parseReader(Files.newBufferedReader(Path.of(a[1], "base-movement-tables-2.json"))).getAsJsonObject().getAsJsonObject("test");
        for (String name : two.keySet()) {
            if (name.equals("scythe")) continue;
            fresh();
            t = 0;
            for (JsonElement q : two.getAsJsonArray(name)) {
                JsonObject w = q.getAsJsonObject(), e = w.getAsJsonObject("env");
                JsonArray d = w.getAsJsonArray("d");
                if (t == 0) m = new Mover(is(w, "hold"), name.equals("eat") || name.equals("quiet_meal") ? 150 : 0);
                m.hold = is(w, "hold");
                Mover.Env v = new Mover.Env();
                v.sneak = is(e, "sneak");
                v.water = is(e, "water");
                v.swim = is(e, "swim");
                v.climb = is(e, "climb");
                v.y = num(e, "y");
                v.ate = is(e, "ate");
                v.burp = !name.equals("quiet_meal");
                v.shot = is(e, "shot");
                v.gait = num(e, "gait");
                v.go = num(e, "go");
                if (e.has("ride")) v.ride = switch (e.get("ride").getAsString()) { case "sit" -> Mover.SIT; case "horse" -> Mover.HORSE; default -> Mover.BOAT; };
                if (e.has("use")) v.use = switch (e.get("use").getAsString()) { case "eat" -> Mover.EAT; case "drink" -> Mover.DRINK; default -> Mover.DRAW; };
                if (e.has("oars")) {
                    v.oarL = e.getAsJsonArray("oars").get(0).getAsDouble();
                    v.oarR = e.getAsJsonArray("oars").get(1).getAsDouble();
                }
                if (e.has("look")) {
                    v.lookYaw = e.getAsJsonArray("look").get(0).getAsDouble();
                    v.lookPitch = e.getAsJsonArray("look").get(1).getAsDouble();
                }
                m.tick(d.get(0).getAsDouble(), d.get(2).getAsDouble(), num(w, "vy"), is(w, "ground"), is(w, "sprint"), num(w, "yaw"), v);
                if (t == 0) m.p.h = 0;        // the reference starts its films like this
                compare(m.pose(.5), w.getAsJsonArray("pose_at_half"), "" + t++);
            }
            ok &= done(name, t);
        }
        // the run clock of the scythe test
        m = new Mover();
        double worstClock = 0;
        t = 0;
        for (JsonElement q : two.getAsJsonArray("scythe")) {
            JsonObject w = q.getAsJsonObject();
            JsonArray d = w.getAsJsonArray("d");
            m.tick(d.get(0).getAsDouble(), d.get(2).getAsDouble(), num(w, "vy"), is(w, "ground"), is(w, "sprint"), num(w, "yaw"), new Mover.Env());
            worstClock = Math.max(worstClock, Math.abs(m.clock(1) - num(w, "run_clock")));
            t++;
        }
        System.out.printf("%-24s %4d ticks  %.5f strides%n", "scythe run clock", t, worstClock);
        ok &= worstClock < .001;
        long n = System.nanoTime();
        double sink = 0;
        for (int i = 0; i < 200000; i++) sink += m.pose(i % 60 / 60.)[3];
        System.out.printf("one pose: %.2f microseconds%n", (System.nanoTime() - n) / 200000. / 1000 + sink * 0);
        System.out.println(ok ? "ALL WITHIN TOLERANCE" : "SOMETHING MISSES");
        System.exit(ok ? 0 : 1);
    }
}
