package com.houseofel.weapons.engine;

import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The giant leek of the All Might Chop on its way through ducky's hands (film 5, Kyle 2026-12-24): where its bulb end is, how
 * it is turned and how big it is, tick by tick; how a hit knocks it about; and Quaver, who rides its tip. Pure: ticks in,
 * places out, in blocks from his feet with x to the left, y up and z ahead (yaw 0). chop_path.txt is written by the pack
 * builder (tools/weapons/leek_v2/fx_chop.py) from the film; the Bedrock pack plays the same numbers by itself.
 */
public final class ChopPath {
    /** Ticks of the whole stance; how big the leek is then (times the one he holds). */
    public static final int STANCE = 78;
    public static final double FULL = 6.012;
    /** Its art is this much smaller than drawn; blocks from the bulb's end to the model's origin and to the tip, at size 1. */
    private static final double LS = .45, BULB = 6.6 * LS / 16, TIP = 45 * LS / 16;
    /** Ticks after the impact until Quaver is on ducky's head. */
    public static final int LANDED = ChopSwing.IMPACT + 20;

    /** The model's origin, its turn, its size. */
    public record Pose(Vector3d at, Quaternionf turn, double size) {
        /** The end of its longest leaf. */
        public Vector3d tip() {
            Vector3f up = turn.transform(new Vector3f(0, 1, 0));
            return new Vector3d(up).mul((TIP - (big(size) * BULB)) * size).add(at);
        }
    }

    private static final Map<String, List<double[]>> ROWS = new HashMap<>();

    static {
        try (InputStream in = ChopPath.class.getResourceAsStream("/chop_path.txt");
             BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            for (String l; (l = r.readLine()) != null; ) {
                String[] p = l.split(" ");
                double[] v = new double[p.length - 1];
                for (int i = 0; i < v.length; i++) v[i] = Double.parseDouble(p[i + 1]);
                ROWS.computeIfAbsent(p[0], k -> new ArrayList<>()).add(v);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private ChopPath() {
    }

    /** One of a table's columns {@code from}.. at tick {@code t}, straight between two ticks. */
    private static double[] row(String table, double t) {
        List<double[]> rows = ROWS.get(table);
        t = Math.clamp(t, 0, rows.size() - 1);
        double[] a = rows.get((int) t), b = rows.get(Math.min((int) t + 1, rows.size() - 1)), o = new double[a.length];
        for (int i = 1; i < o.length; i++) o[i] = a[i] + (b[i] - a[i]) * (t - (int) t);
        return o;
    }

    private static Quaternionf turn(double[] row) {
        return new Quaternionf((float) row[4], (float) row[5], (float) row[6], (float) row[7]).normalize();
    }

    /** Its size {@code tick} ticks into the stance (of {@link #STANCE}): out of his fist in nine ticks, then on and on. */
    public static double grown(double tick) {
        List<double[]> k = ROWS.get("scale");
        if (tick >= k.getLast()[0]) return (2 + 4 * Math.min(tick, STANCE) / STANCE) * FULL / 6;
        for (int i = 1; i < k.size(); i++) {
            double[] a = k.get(i - 1), b = k.get(i);
            if (tick <= b[0]) return a[1] + (b[1] - a[1]) * Math.max(0, tick - a[0]) / (b[0] - a[0]);
        }
        return k.getLast()[1];
    }

    /** Once it is big it hangs in his hands by the bulb's end instead of by the stalk. */
    private static double big(double size) {
        return Math.clamp((LS * size - 1.05) / .5, 0, 1);
    }

    /** Today's point: .45 blocks ahead of him, 2 up, in the swing coming down from 1.6 to .35. */
    private static Vector3d fixedPoint(double swing) {
        double fall = Math.clamp((swing - ChopSwing.BACK - ChopSwing.HANG) / ChopSwing.DOWN, 0, 1);
        return new Vector3d(0, swing < 0 ? 2 : 1.6 - 1.25 * fall, .45);
    }

    /** As it lies on the ground it is thicker than his hands are high. */
    private static double lift(double swing) {
        return swing < 34 ? 4.5 / 16 * Math.clamp((swing - ChopSwing.IMPACT + 1.5) / 1.5, 0, 1) : 0;
    }

    /** Half way from the pose he let go in to the swing's own: two ticks. */
    private static double let(double swing) {
        return swing < 0 ? 0 : Math.min(1, swing / 2);
    }

    /**
     * @param tick  how far the stance is, of {@link #STANCE}; in the swing: where he let go
     * @param swing ticks since he let go, negative = he has not
     * @param fixed true = {@link #fixedPoint}, false = his hands
     * @param hit   which hit last knocked it about (1, 2, 3 = every one after), 0 = none; {@code since} = ticks since then
     */
    public static Pose at(double tick, double swing, boolean fixed, int hit, double since) {
        double[] st = row("stance", tick);
        Vector3d at = fixed ? fixedPoint(-1) : new Vector3d(st[1], st[2], st[3]);
        Quaternionf q = turn(st);
        double size = grown(tick);
        if (swing >= 0) {
            double[] sw = row("swing", swing);
            Vector3d to = fixed ? fixedPoint(swing).add(0, lift(swing), 0) : new Vector3d(sw[1], sw[2], sw[3]);
            at.lerp(to, let(swing));
            q.slerp(turn(sw), (float) let(swing));
            double gone = Math.clamp((swing - ChopSwing.IMPACT - ChopSwing.REST) / ChopSwing.FADE, 0, 1);
            size = size * (1 - gone) + gone;
        } else if (hit > 0) {
            double[] w = row("hit" + Math.min(3, hit), since);
            at.add(0, w[1], w[2]);
            q.premul(new Quaternionf().rotationX((float) Math.toRadians(w[3])));
        }
        Vector3f up = q.transform(new Vector3f(0, 1, 0));
        return new Pose(at.add(new Vector3d(up).mul(BULB * big(size) * size)), q, size);
    }

    /** Where Quaver is: he flies up to the tip, rides it, is thrown off by the impact and comes down on ducky's head. */
    public static Vector3d rider(double tick, double swing, boolean fixed, int hit, double since) {
        double t = swing < 0 ? tick : STANCE + swing;
        double[] a = row("rider", swing < 0 ? tick : Math.min(tick, STANCE)), b = row("rider", t);
        double w = swing < 0 ? 1 : let(swing), part = a[4] + (b[4] - a[4]) * w, held = Math.min(swing, ChopSwing.IMPACT);
        double[] st = row("stance", tick);
        Quaternionf q = turn(st);
        if (swing >= 0) q.slerp(turn(row("swing", held)), (float) let(swing));
        Vector3d at = new Vector3d(a[1], a[2], a[3]).lerp(new Vector3d(b[1], b[2], b[3]), w);
        if (fixed) {
            Vector3d off = fixedPoint(-1).sub(st[1], st[2], st[3]);
            if (swing >= 0) {
                double[] sw = row("swing", held);
                off.lerp(fixedPoint(held).add(0, lift(held), 0).sub(sw[1], sw[2], sw[3]), let(swing));
            }
            at.add(off.mul(part));
        }
        if (swing < 0 && hit > 0) {
            double[] k = row("hit" + Math.min(3, hit), since);
            at.add(0, k[1], k[2]);
            q.premul(new Quaternionf().rotationX((float) Math.toRadians(k[3])));
        }
        return at.add(new Vector3d(q.transform(new Vector3f(0, 1, 0))).mul(TIP * grown(tick) * part));
    }
}
