package com.houseofel.weapons.engine;

import org.joml.Vector3d;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The giant leek goes where the approved tables (tools/weapons/leek_v2/source) say. */
class ChopPathTest {
    /** A player is drawn this much smaller than the films' body: so are the places of his hands. */
    private static final double BODY = .9375, LS = .45, BULB = 6.6 * LS / 16;

    private static List<String[]> csv(String name) throws IOException {
        Path root = Path.of("").toAbsolutePath();
        while (!Files.exists(root.resolve("tools/weapons/leek_v2/source"))) root = root.getParent();
        return Files.readAllLines(root.resolve("tools/weapons/leek_v2/source/" + name)).stream().skip(1).map(l -> l.split(",")).toList();
    }

    /** The bulb's end: the model's origin without what was added for a big leek. */
    private static Vector3d base(ChopPath.Pose p) {
        double big = Math.clamp((LS * p.size() - 1.05) / .5, 0, 1);
        return new Vector3d(p.turn().transform(new Vector3f(0, 1, 0))).mul(-BULB * big * p.size()).add(p.at());
    }

    private static double degrees(ChopPath.Pose p) {
        Vector3f up = p.turn().transform(new Vector3f(0, 1, 0));
        return Math.toDegrees(Math.atan2(up.z, up.y));
    }

    @Test
    void followsHisHandsAsInTheTable() throws IOException {
        for (String[] r : csv("chop_path.csv")) {
            boolean swing = r[0].equals("swing");
            int t = Integer.parseInt(r[1]);
            if (swing && t < 2) continue;                          // two ticks from where he let go
            ChopPath.Pose p = swing ? ChopPath.at(78, t, false, 0, 0) : ChopPath.at(t, -1, false, 0, 0);
            double lift = swing && t < 34 ? .28125 * Math.clamp((t - 17.5) / 1.5, 0, 1) : 0;
            assertEquals(Double.parseDouble(r[5]), p.size(), .02, r[0] + t + " size");
            assertEquals(Double.parseDouble(r[2]) * BODY, base(p).y - lift, .02, r[0] + t + " up");
            assertEquals(Double.parseDouble(r[3]) * BODY, base(p).z, .02, r[0] + t + " ahead");
            if (swing ? t < 31 : t > 6) assertEquals(Double.parseDouble(r[4]), degrees(p), 6, r[0] + t + " degrees");
        }
    }

    @Test
    void fixedStaysWhereItIsToday() {
        for (int t = 0; t <= 78; t++) {
            Vector3d b = base(ChopPath.at(t, -1, true, 0, 0));
            assertEquals(2, b.y, 1e-3);
            assertEquals(.45, b.z, 1e-3);
            assertEquals(0, b.x, 1e-3);
        }
        assertEquals(1.6, base(ChopPath.at(78, 12, true, 0, 0)).y, 1e-3);
        assertEquals(.35 + .28125, base(ChopPath.at(78, 19, true, 0, 0)).y, 1e-3, "lies on the ground, not in it");
        for (int t = 2; t < 36; t++) {
            assertEquals(degrees(ChopPath.at(78, t, false, 0, 0)), degrees(ChopPath.at(78, t, true, 0, 0)), .01, "only the place differs");
            assertEquals(ChopPath.at(78, t, false, 0, 0).size(), ChopPath.at(78, t, true, 0, 0).size(), 1e-9);
        }
    }

    @Test
    void letGoEarlyItIsSmallerAndGoesTheSameWay() {
        for (boolean fixed : new boolean[]{false, true}) {
            for (int from : new int[]{5, 10, 20, 39, 60, 78}) {
                double size = ChopPath.grown(from);
                assertEquals((2 + 4 * from / 78.0) * 1.002, from < 9 ? (2 + 4 * from / 78.0) * 1.002 : size, .01);
                ChopPath.Pose last = ChopPath.at(from, -1, fixed, 0, 0), first = ChopPath.at(from, 0, fixed, 0, 0);
                assertEquals(0, last.at().distance(first.at()), 1e-6, "no jump when he lets go");
                assertEquals(size, first.size(), 1e-9);
                for (int t = 2; t <= 31; t++) {
                    ChopPath.Pose early = ChopPath.at(from, t, fixed, 0, 0), full = ChopPath.at(78, t, fixed, 0, 0);
                    assertEquals(size, early.size(), 1e-9, "keeps its size until it has rested");
                    assertEquals(0, base(early).distance(base(full)), 1e-3, "through the same hands");
                    assertEquals(degrees(full), degrees(early), .01);
                }
                assertEquals(1, ChopPath.at(from, 36, fixed, 0, 0).size(), 1e-6, "ends as the one he holds");
            }
        }
    }

    @Test
    void landsFlatInFrontOnTick19() {
        ChopPath.Pose p = ChopPath.at(78, ChopSwing.IMPACT, false, 0, 0);
        assertEquals(88, degrees(p), 3);
        assertTrue(p.tip().z > 7 && p.tip().y < 1.2, "its tip lies far ahead of him: " + p.tip());
        ChopPath.Pose back = ChopPath.at(78, 12, false, 0, 0);
        assertTrue(back.tip().z < -3 && back.tip().y > 5, "reared back over his head: " + back.tip());
    }

    @Test
    void hitsKnockItAboutAndItComesBack() throws IOException {
        for (String[] r : csv("chop_wobble.csv")) {
            int hit = Integer.parseInt(r[0]), t = Integer.parseInt(r[1]);
            ChopPath.Pose still = ChopPath.at(20, -1, false, 0, 0), p = ChopPath.at(20, -1, false, hit, t);
            assertEquals(Double.parseDouble(r[2]), base(p).y - base(still).y, .01, "hit " + hit + " tick " + t);
            assertEquals(Double.parseDouble(r[3]), base(p).z - base(still).z, .01);
            assertEquals(Double.parseDouble(r[4]), degrees(p) - degrees(still), .3);
            assertEquals(0, ChopPath.at(20, 5, false, hit, t).at().distance(ChopPath.at(20, 5, false, 0, 0).at()), 1e-9, "not in the swing");
        }
        for (int hit = 1; hit < 9; hit++) assertEquals(0, ChopPath.at(20, -1, false, hit, 60).at().distance(ChopPath.at(20, -1, false, 0, 0).at()), .05, "it hangs still again");
    }

    @Test
    void quaverRidesTheTipAndComesDownOnHisHead() {
        for (boolean fixed : new boolean[]{false, true}) {
            for (int from : new int[]{12, 40, 78}) {
                for (int t = 0; t <= ChopSwing.IMPACT; t++) {
                    ChopPath.Pose p = ChopPath.at(from, t, fixed, 0, 0);
                    assertTrue(ChopPath.rider(from, t, fixed, 0, 0).distance(p.tip()) < .75, from + "+" + t + ": " + ChopPath.rider(from, t, fixed, 0, 0) + " " + p.tip());
                }
                Vector3d head = ChopPath.rider(from, ChopPath.LANDED, fixed, 0, 0);
                assertTrue(Math.abs(head.x) < .2 && Math.abs(head.z) < .3 && head.y > 1.7 && head.y < 2.1, head.toString());
                Vector3d was = ChopPath.rider(from, ChopSwing.IMPACT, fixed, 0, 0);
                for (int t = ChopSwing.IMPACT + 1; t <= ChopPath.LANDED; t++) {
                    Vector3d at = ChopPath.rider(from, t, fixed, 0, 0);
                    assertTrue(at.distance(was) < 1.8, "flies, does not jump: " + from + "+" + t + " " + at.distance(was));
                    was = at;
                }
            }
        }
    }
}
