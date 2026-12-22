package com.houseofel.weapons.engine;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * How the tentacles of Kraken's Maw move, six in the inner ring and six long ones further out (Kyle 2026-12-19 / 22): each rises at its own time, hangs over in an arch and
 * sways, all rear back together and lash into the middle at {@link #SECONDS}, then sink. The same formula and numbers as
 * tools/weapons/make_maw3d.py (kraken_bones), which bakes it into the Bedrock entities: change both together.
 */
public final class KrakenPose {
    public static final int TENTACLES = 12, SHORT = 6;
    /** The lash lands; everything is gone at {@link #END}. */
    public static final double SECONDS = 8, END = 9.5;
    private static final double RISE = 1.3, BACK = 6.75, WHIP = 7.72;
    /** Start (s), blocks a piece, two phases (degrees). */
    private static final double[][] T = {{1.2, 1.60, 0, 40}, {2.6, 1.30, 130, 200}, {1.8, 1.75, 250, 310}, {3.4, 1.40, 60, 100},
            {2.2, 1.60, 190, 10}, {4.0, 1.25, 310, 260},
            {1.6, 1.85, 90, 20}, {3.0, 1.75, 220, 150}, {2.3, 1.90, 10, 280}, {3.7, 1.70, 160, 60}, {2.7, 1.80, 280, 330}, {4.3, 1.75, 40, 190}};
    private static final double[][] REST = {{-8, 6, 22, 34, 42, 40}, {-8, 2, 8, 14, 18, 20, 22, 22, 20, 16}},
            SWAY = {{3, 4, 6, 8, 10, 12}, {2, 3, 3, 4, 5, 6, 7, 8, 9, 10}},
            REAR = {{-20, -15, -11, -8, -4, 0}, {-14, -10, -8, -6, -6, -5, -4, -3, -2, 0}},
            HIT = {{60, 16, 12, 8, 4, 2}, {58, 12, 9, 7, 5, 4, 3, 2, 1, 1}};

    /** One piece: its centre from the tentacle's foot (blocks, world axes) and its turn. */
    public record Piece(Vector3f at, Quaternionf turn) {
    }

    private KrakenPose() {
    }

    /** 0 = inner ring, 1 = the long ones. */
    private static int kind(int n) {
        return n < SHORT ? 0 : 1;
    }

    public static int segments(int n) {
        return REST[kind(n)].length;
    }

    public static double start(int n) {
        return T[n][0];
    }

    /** Blocks a piece (the model's scale). */
    public static double size(int n) {
        return T[n][1];
    }

    /** How far from the middle it stands, so its tip lands there. */
    public static double reach(int n) {
        return segments(n) * size(n) * 0.965;
    }

    public static double angle(int n) {
        return Math.toRadians(n * 60 + (n % 2 == 0 ? -7 : 9) + 30 * kind(n));
    }

    /** Tentacle {@code n} at {@code t} seconds, the middle lying along ({@code dx}, {@code dz}) from its foot. */
    public static Piece[] at(int n, double t, double dx, double dz) {
        double s = size(n), w = c((t - BACK) / 0.8);
        double up = Math.sin(Math.PI / 2 * c((t - T[n][0]) / RISE)) * (1 - c((t - SECONDS - 0.6) / 0.8));
        Quaternionf q = new Quaternionf().rotateY((float) Math.atan2(-dx, -dz));   // its front (-z) to the middle
        int k = kind(n), count = segments(n);
        Vector3f joint = new Vector3f(0, (float) (-(count + 0.5) * s * (1 - up)), 0);
        Piece[] out = new Piece[count];
        for (int i = 0; i < count; i++) {
            double h = Math.pow(c((t - WHIP - 0.015 * i) / 0.2), 3);
            double idle = REST[k][i] + SWAY[k][i] * Math.sin(Math.toRadians(110 * t + T[n][2] - 50 * i));
            double lean = (idle * (1 - w) + REAR[k][i] * w) * (1 - h) + HIT[k][i] * h;
            double side = SWAY[k][i] * 0.8 * Math.sin(Math.toRadians(80 * t + T[n][3] - 40 * i)) * (1 - w);
            q.rotateZ((float) Math.toRadians(side)).rotateX((float) -Math.toRadians(lean));
            Vector3f half = q.transform(new Vector3f(0, (float) s / 2, 0));
            joint.add(half);
            out[i] = new Piece(new Vector3f(joint), new Quaternionf(q));
            joint.add(half);
        }
        return out;
    }

    private static double c(double v) {
        return Math.max(0, Math.min(1, v));
    }
}
