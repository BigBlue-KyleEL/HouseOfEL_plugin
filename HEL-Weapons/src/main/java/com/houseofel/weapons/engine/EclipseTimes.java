package com.houseofel.weapons.engine;

/** When what happens in the transformation and in Exhale, in ticks from the start (the approved films). */
public final class EclipseTimes {
    public static final int SUN = 13, LOOK_IN = 36, FLASH = 41, CUT = 43, LANDS = 50, FREE = 52, IN_LENGTH = 96;
    public static final int LOOK_OUT = 15, OUT_LENGTH = 66;
    /** How dark the sky is at its darkest, in the films' numbers; the pack has four fogs up to that. */
    private static final double DARKEST = .70;
    private static final double[][] IN = {{8, 0}, {30, .60}, {40.9, .70}, {41, .25}, {42.5, .66}, {46, .62}, {46.6, .12}, {60, 0}};
    private static final double[][] OUT = {{1, 0}, {4, .16}, {13.5, .60}, {14.6, .70}, {15, .10}, {16.2, .30}, {30, 0}};

    private EclipseTimes() {
    }

    /** 0 = her normal sky, 1..4 = darker and darker. */
    public static int dusk(boolean in, double t) {
        double[][] c = in ? IN : OUT;
        double v = 0;
        for (int i = 1; i < c.length; i++) {
            if (t < c[i - 1][0] || t > c[i][0]) continue;
            v = c[i - 1][1] + (c[i][1] - c[i - 1][1]) * (t - c[i - 1][0]) / (c[i][0] - c[i - 1][0]);
        }
        return (int) Math.round(v / DARKEST * 4);
    }
}
