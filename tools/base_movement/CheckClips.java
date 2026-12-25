package com.houseofel.fabric.base;

import com.google.gson.*;
import com.zigythebird.playeranimcore.animation.*;
import com.zigythebird.playeranimcore.bones.PlayerAnimBone;
import com.zigythebird.playeranimcore.enums.PlayState;
import com.zigythebird.playeranimcore.loading.UniversalAnimLoader;
import java.io.*;
import java.nio.file.*;
import java.util.*;

@SuppressWarnings("removal")
/** Plays every weapon clip of the mod on the library's own player, as it is in the file and with Kyle's legs. Run by check.sh. */
public class CheckClips {
    static final String[] SAME = {"torso", "head", "right_arm", "left_arm", "right_item", "body"};

    static HumanoidAnimationController play(Animation a) {
        HumanoidAnimationController c = new HumanoidAnimationController((x, y, z) -> PlayState.STOP, x -> org.redlance.mocha.runtime.MolangInterpreter.create(x));
        c.triggerAnimation(a, 0);
        return c;
    }

    static float[] bone(HumanoidAnimationController c, String name) {
        PlayerAnimBone b = new PlayerAnimBone(name);
        b.bend = 9;                                  // what an elbow of the walk would have left there
        c.get3DTransform(b);
        return new float[]{b.position.x, b.position.y, b.position.z, b.rotation.x, b.rotation.y, b.rotation.z, b.bend};
    }

    /** The library's numbers as Kyle's: pixels and degrees. */
    static double[] ours(float[] b) {
        return new double[]{-b[0], b[1], b[2], -Math.toDegrees(b[3]), -Math.toDegrees(b[4]), Math.toDegrees(b[5]), -Math.toDegrees(b[6])};
    }

    static double angle(double[] a, double[] b) {
        double[] r = Body.mul(Body.flip(a), b);
        return Math.toDegrees(Math.atan2(Math.sqrt(Math.pow(r[7] - r[5], 2) + Math.pow(r[2] - r[6], 2) + Math.pow(r[3] - r[1], 2)) / 2, (r[0] + r[4] + r[8] - 1) / 2));
    }

    public static void main(String[] a) throws Exception {
        BaseTables.load(new FileInputStream(a[0]));
        JsonObject legs = JsonParser.parseReader(Files.newBufferedReader(Path.of(a[1], "weapon-legs.json"))).getAsJsonObject();
        JsonObject more = JsonParser.parseReader(Files.newBufferedReader(Path.of(System.getProperty("more")))).getAsJsonObject().getAsJsonObject("clips");
        for (String w : more.keySet()) for (var c : more.getAsJsonObject(w).entrySet()) legs.getAsJsonObject("clips").getAsJsonObject(w).add(c.getKey(), c.getValue());
        boolean ok = true;
        int clips = 0, ticks = 0, withLegs = 0;
        double upper = 0, bend = 0, px = 0, deg = 0, hip = 0;
        String far = "";
        List<String> missing = new ArrayList<>();
        Set<String> over = new TreeSet<>();
        for (int f = 2; f < a.length; f++) {
            for (var e : new TreeMap<>(UniversalAnimLoader.loadAnimations(new FileInputStream(a[f]))).entrySet()) {
                String[] key = ClipLegs.key(e.getKey());
                Animation was = e.getValue(), now = ClipLegs.knees(was, e.getKey(), missing::add);
                HumanoidAnimationController x = play(was), y = play(now);
                JsonObject l = key != null && legs.getAsJsonObject("clips").getAsJsonObject(key[0]).has(key[1]) ? legs.getAsJsonObject("clips").getAsJsonObject(key[0]).getAsJsonObject(key[1]) : null;
                boolean gait = key != null && BaseTables.gait(key[0], key[1]) != null;
                clips++;
                if (l != null) withLegs++;
                for (int t = 0; t <= Math.floor(was.length()); t++) {
                    if (t == Math.round(was.length()) && was.loopType().shouldPlayAgain(null, was)) break;
                    for (float part : new float[]{0, .5f}) {
                        x.setupAnim(new AnimationData(0, part, false));
                        y.setupAnim(new AnimationData(0, part, false));
                        if (!x.isActive() || x.hasAnimationFinished()) {       // a clip that plays once is over on its last tick
                            over.add(e.getKey());
                            continue;
                        }
                        for (String n : SAME) {
                            float[] p = bone(x, n), q = bone(y, n);
                            for (int k = 0; k < 6; k++) upper = Math.max(upper, Math.abs(p[k] - q[k]));
                            if (was.boneAnimations().containsKey(n) && !n.equals("right_item") && !n.equals("body")) bend = Math.max(bend, Math.abs(q[6]));
                        }
                        if (part == 0) for (int s = 0; s < 2; s++) {
                            double[] q = ours(bone(y, s == 0 ? "right_leg" : "left_leg"));
                            if (l != null) {
                                JsonArray w = l.getAsJsonArray(s == 0 ? "right_leg" : "left_leg").get(t).getAsJsonArray();
                                for (int k = 0; k < 3; k++) px = Math.max(px, Math.abs(q[k] - w.get(k).getAsDouble()));
                                deg = Math.max(deg, angle(Body.rot(q[3], q[4], q[5]), Body.rot(w.get(3).getAsDouble(), w.get(4).getAsDouble(), w.get(5).getAsDouble())));
                                deg = Math.max(deg, Math.abs(q[6] - w.get(6).getAsDouble()));
                                double[] old = ours(bone(x, s == 0 ? "right_leg" : "left_leg"));
                                for (int k = 0; k < 3; k++) if (Math.abs(q[k] - old[k]) > hip) {
                                    hip = Math.abs(q[k] - old[k]);
                                    far = e.getKey() + " tick " + t;
                                }
                            } else if (gait && Math.abs(q[6] + Math.toDegrees(9)) > .1) {
                                System.out.println(e.getKey() + " still has legs");
                                ok = false;
                            }
                        }
                    }
                    ticks++;
                    x.tick(new AnimationData(0, 0, false));
                    y.tick(new AnimationData(0, 0, false));
                }
            }
        }
        System.out.printf("%d clips, %d ticks: upper body and weapon differ by %.6f, bend left on posed arms, torso, head %.6f%n", clips, ticks, upper, bend);
        System.out.printf("%d with Kyle's legs: off by %.4f px, %.4f degrees; hip joints %.2f px from the old clip's at most (%s)%n", withLegs, px, deg, hip, far);
        System.out.println("own legs kept: " + missing + ", over on their last tick: " + over);
        ok &= upper == 0 && bend == 0 && px < .001 && deg < .01;
        System.out.println(ok ? "ALL WITHIN TOLERANCE" : "SOMETHING MISSES");
        System.exit(ok ? 0 : 1);
    }
}
