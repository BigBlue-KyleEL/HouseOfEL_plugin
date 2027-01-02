package com.houseofel.weapons.engine;

import com.houseofel.weapons.engine.Rocket.Medium;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.Deque;

import static org.junit.jupiter.api.Assertions.*;

class TrackTest {
    private static final double CAP = 33.65 / 20 * 1.39;

    /** What his game does besides obeying. */
    private interface Game {
        Vector move(int tick, Vector v);
    }

    /** A Bedrock game {@code real} ticks away (there and back), the server believes {@code ping}. He fires every third tick. @return his speed in every tick */
    private static Vector[] fly(int real, int ping, Vector aim, int ticks, double wobble, Game game) {
        Track track = new Track();
        Vector v = new Vector();
        Deque<Vector> down = new ArrayDeque<>(), up = new ArrayDeque<>();
        for (int i = 0; i < real - 1; i++) down.add(new Vector(Double.NaN, 0, 0));
        Vector step = new Vector();
        Vector[] was = new Vector[ticks];
        java.util.Random random = new java.util.Random(7);
        boolean late = false;
        for (int t = 0; t < ticks; t++) {
            boolean hold = random.nextDouble() < wobble;         // one step comes a tick late, then two at once
            if (!hold || late) while (!up.isEmpty()) step = up.poll();
            late = hold && !late;
            Vector tell = new Vector(Double.NaN, 0, 0);
            track.pass(t, Medium.AIR, .6);
            if (t % 3 == 0) {
                Vector has = track.empty() ? new Vector() : track.has(step, t, ping);
                Vector to = Rocket.push(has, aim.clone().multiply(-Rocket.power(t / 3, .39, .68, 3)), CAP);
                if (track.empty()) track.start(t, to);
                else track.told(to);
                tell = to;
            }
            down.add(tell);
            Vector g = down.poll();
            if (!Double.isNaN(g.getX())) v = g.clone();
            v = game.move(t, v);
            was[t] = v.clone();
            up.add(v.clone());
            v = new Vector(v.getX() * .91, (v.getY() - .08) * .98, v.getZ() * .91);
        }
        return was;
    }

    private static Vector aim(double pitch) {
        double r = Math.toRadians(pitch);
        return new Vector(0, -Math.sin(r), Math.cos(r));
    }

    @Test
    void oneTickLaterThanThePingSaysCostsNothing() {
        for (int real = 1; real <= 7; real++) for (int off = 0; off <= 2; off++) for (double wobble : new double[]{0, .3}) for (double pitch : new double[]{20, 45, 90}) {
            if (real - off < 0) continue;
            Vector[] s = fly(real, real - off, aim(pitch), 150, wobble, (t, v) -> v);
            String what = "real " + real + " ping " + (real - off) + " wobble " + wobble + " pitch " + pitch;
            double most = 0, mean = 0;
            for (Vector v : s) most = Math.max(most, v.length());
            for (int i = 90; i < 150; i++) mean += s[i].length() / 60;
            assertTrue(most < CAP * 1.05, what + ": " + most);
            assertTrue(mean > CAP * .88, what + ": only " + mean);
        }
    }

    @Test
    void aWallIsNoticedAndNotFeltTwice() {
        for (int real = 1; real <= 6; real++) {
            Vector[] s = fly(real, real - 1, aim(20), 160, 0, (t, v) -> t > 60 && t < 120 ? v.clone().setZ(0) : v);
            assertTrue(Math.abs(s[121 + real].getZ()) < 1.3, "real " + real + ": off the wall at " + s[121 + real]);
            for (int t = 60; t < 160; t++) assertTrue(s[t].getZ() < .1, "real " + real + ": thrown back from the wall " + s[t]);
        }
    }

    @Test
    // alone in the air his legs bring him to .28: half of that has to be left at up to 200 ms, a little beyond it
    void hisLegsStillMoveHimWhileHeHangsInTheAir() {
        for (int real = 1; real <= 6; real++) {
            Vector[] s = fly(real, real - 1, aim(90), 120, 0, (t, v) -> v.clone().setX(v.getX() + .0255));
            double mean = 0;
            for (int i = 60; i < 120; i++) mean += s[i].getX() / 60;
            assertTrue(mean > (real <= 4 ? .14 : .08) && mean < .45, "real " + real + ": " + mean);
        }
    }
}
