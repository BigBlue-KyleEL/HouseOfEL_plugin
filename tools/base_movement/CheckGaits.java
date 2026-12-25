package com.houseofel.fabric.base;

import com.google.gson.*;
import com.zigythebird.playeranimcore.animation.*;
import com.zigythebird.playeranimcore.loading.UniversalAnimLoader;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** The test phases of the walking and running clips in weapon-legs.json: clip tick and shift. Run by check.sh. */
public class CheckGaits {
    /** name -> waist per tick, from the anchor's clip file */
    static Map<String, double[][]> hadal(String file) throws IOException {
        Map<String, double[][]> all = new HashMap<>();
        try (DataInputStream d = new DataInputStream(new BufferedInputStream(new FileInputStream(file)))) {
            d.readInt();
            for (int i = 0; i < 18; i++) d.readFloat();
            int n = d.readUnsignedShort();
            for (int k = 0; k < n; k++) {
                byte[] name = new byte[d.readUnsignedByte()];
                d.readFully(name);
                int ticks = d.readUnsignedShort();
                d.readUnsignedByte(); d.readUnsignedByte(); d.readUnsignedByte(); d.readByte();
                boolean held = d.readByte() != 0;
                double[][] w = new double[ticks + 1][];
                for (int t = 0; t <= ticks; t++) w[t] = waist(d, held);
                all.put(new String(name, "UTF-8"), w);
            }
            if (d.read() >= 0) throw new IOException("clip file read wrongly");
        }
        return all;
    }

    /** One row as HadalClips reads it: turns 8 bytes, places 6. */
    static double[] waist(DataInputStream d, boolean held) throws IOException {
        d.skipNBytes(8);
        double[] hip = {d.readShort() / 256., d.readShort() / 256., d.readShort() / 256.};
        d.skipNBytes(8 * 5 + 6 * 2 + (held ? 14 : 0) + 8);
        return hip;
    }

    static double mix(double a, double b, double k) {
        return a + (b - a) * k;
    }

    public static void main(String[] a) throws Exception {
        BaseTables.load(new FileInputStream(a[0]));
        JsonObject gaits = JsonParser.parseReader(Files.newBufferedReader(Path.of(a[1], "weapon-legs.json"))).getAsJsonObject().getAsJsonObject("gaits");
        Map<String, double[][]> anchor = hadal(a[2]);
        Map<String, Animation> clips = new HashMap<>();
        for (int f = 3; f < a.length; f++) clips.putAll(UniversalAnimLoader.loadAnimations(new FileInputStream(a[f])));
        double tick = 0, px = 0;
        int n = 0;
        List<String> without = new ArrayList<>();
        for (String weapon : gaits.keySet()) for (String clip : gaits.getAsJsonObject(weapon).keySet()) {
            BaseTables.Gait g = BaseTables.gait(weapon, clip);
            Animation pal = null;
            for (String k : clips.keySet()) if (Arrays.equals(ClipLegs.key(k), new String[]{weapon, clip})) pal = clips.get(k);
            double[][] own = weapon.equals("hadal") ? anchor.get(clip) : null;
            if (pal == null && own == null) without.add(weapon + "/" + clip);
            for (JsonElement e : gaits.getAsJsonObject(weapon).getAsJsonObject(clip).getAsJsonArray("test")) {
                JsonObject o = e.getAsJsonObject();
                double phase = o.get("phase").getAsDouble(), t = g.tick(phase), off = Math.abs(t - o.get("clip_tick").getAsDouble());
                tick = Math.max(tick, Math.min(off, g.ticks() - off));
                n++;
                double[] w;
                if (own != null) {
                    int i = (int) t;
                    w = new double[3];
                    for (int k = 0; k < 3; k++) w[k] = mix(own[i][k], own[Math.min(i + 1, own.length - 1)][k], t - i);
                } else if (pal != null) {
                    HumanoidAnimationController c = CheckClips.play(pal);
                    for (int i = 0; i < (int) t; i++) { c.setupAnim(new AnimationData(0, 0, false)); c.tick(new AnimationData(0, 0, false)); }
                    c.setupAnim(new AnimationData(0, (float) (t - (int) t), false));
                    double[] b = CheckClips.ours(CheckClips.bone(c, "torso")), all = new double[42];
                    System.arraycopy(b, 0, all, 0, 6);
                    w = Body.waist(all);
                } else continue;
                double[] ours = Body.waist(BaseTables.cycle(g.stride() == 0 ? BaseTables.walk : g.stride() == 1 ? BaseTables.sprint : BaseTables.heavy, phase));
                for (int i = 0; i < 3; i++) {
                    double d = Math.abs(ours[i] - w[i] - (i == 1 ? g.sink() : 0) - o.getAsJsonArray("shift").get(i).getAsDouble());
                    if (d > .05) System.out.printf("%s/%s phase %.2f axis %d off %.3f%n", weapon, clip, phase, i, d);
                    px = Math.max(px, d);
                }
            }
        }
        double apart = 0;
        for (BaseTables.Table t : new BaseTables.Table[]{BaseTables.walk, BaseTables.sprint, BaseTables.heavy, BaseTables.idle}) for (double x = 0; x < 1; x += .01) {
            double[] b = BaseTables.cycle(t, x), h = Body.hips(b), w = Body.waist(b);
            for (int i = 0; i < 3; i++) apart = Math.max(apart, Math.abs(h[i] - w[i]));
        }
        System.out.printf("our own hips and waist are %.3f px apart at most%n", apart);
        System.out.printf("%d gait phases: clip tick off by %.4f, shift by %.4f px; clips not in this branch: %s%n", n, tick, px, without);
        boolean ok = tick < .002 && px < .05;
        System.out.println(ok ? "ALL WITHIN TOLERANCE" : "SOMETHING MISSES");
        System.exit(ok ? 0 : 1);
    }
}
