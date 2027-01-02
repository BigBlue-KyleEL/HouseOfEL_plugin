package com.houseofel.weapons.engine;

import com.houseofel.weapons.engine.Rocket.Medium;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RocketTest {
    private static final double CAP = 33.65 / 20 * 1.39;

    /**
     * A player's game and the server with {@code delay} ticks between them (there and back). {@code adds}: Java, the push is added;
     * else Bedrock, his speed is replaced by what the server sends. Fires every third tick along {@code aim}.
     */
    private static List<Double> fly(int delay, boolean adds, Vector aim, int ticks, int guess, double[] top) {
        Vector v = new Vector();
        Deque<Vector> steps = new ArrayDeque<>(), down = new ArrayDeque<>();
        for (int i = 0; i < delay; i++) down.add(new Vector(Double.NaN, 0, 0));
        List<Vector> sent = new ArrayList<>();
        List<Double> speed = new ArrayList<>();
        for (int t = 0; t < ticks; t++) {
            Vector known = steps.isEmpty() ? new Vector() : steps.peekFirst();
            Vector[] late = new Vector[guess + 1];
            for (int i = 0; i <= guess; i++) { int k = sent.size() - guess + i; late[i] = k >= 0 && k < sent.size() ? sent.get(k) : null; }
            Vector has = Rocket.predict(known, late, 0, Medium.AIR, .6);
            Vector give = new Vector(Double.NaN, 0, 0), by = new Vector();
            double power = Rocket.power(t / 3, .39, .68, 3);
            Vector push = aim.clone().multiply(-power * (adds ? 1 / 3.0 : 1));
            if (adds || t % 3 == 0) {
                Vector to = Rocket.push(has, push, CAP);
                by = to.clone().subtract(has);
                give = adds ? by : to;
            }
            sent.add(by);
            down.add(give);
            Vector g = down.pollFirst();
            if (!Double.isNaN(g.getX())) { if (adds) v.add(g); else v = g.clone(); }
            speed.add(v.length());
            top[0] = Math.max(top[0], v.length());
            steps.add(v.clone());
            if (steps.size() > 1) steps.pollFirst();
            v = new Vector(v.getX() * .91, (v.getY() - .08) * .98, v.getZ() * .91);
        }
        return speed;
    }

    private static Vector aim(double pitch) {
        double r = Math.toRadians(pitch);
        return new Vector(0, -Math.sin(r), Math.cos(r));
    }

    @Test
    void reachesTheCapAndNeverMuchMore() {
        for (boolean adds : new boolean[]{true, false}) for (int delay : new int[]{0, 1, 2, 4, 6}) for (double pitch : new double[]{20, 45, 90, -30}) {
            double[] top = {0};
            List<Double> s = fly(delay, adds, aim(pitch), 120, delay, top);
            String what = (adds ? "java" : "bedrock") + " delay " + delay + " pitch " + pitch;
            double late = s.subList(80, 120).stream().mapToDouble(d -> d).max().orElse(0);
            assertTrue(late > CAP * .9, what + ": only " + late);
            assertTrue(top[0] < CAP * 1.08, what + ": " + top[0]);
        }
    }

    @Test
    void aPingThatIsOffByTwoTicksDoesNotRunAway() {
        for (boolean adds : new boolean[]{true, false}) for (int delay : new int[]{2, 4}) for (int off : new int[]{-2, 2}) {
            double[] top = {0};
            List<Double> s = fly(delay, adds, aim(20), 200, delay + off, top);
            assertTrue(top[0] < CAP * 1.35, adds + " delay " + delay + " off " + off + ": " + top[0]);
            assertTrue(s.get(199) > CAP * .6);
        }
    }

    @Test
    void aGameThatHangsGetsNoMoreThanTheCapAtOnce() {
        Vector step = new Vector(0, 0, CAP), v = Rocket.coast(step, Medium.AIR, .6);
        List<Vector> sent = new ArrayList<>();
        for (int silent = 0; silent <= 10; silent++) {
            Vector has = Rocket.predict(step, java.util.stream.Stream.concat(sent.stream(), java.util.stream.Stream.of((Vector) null)).toArray(Vector[]::new), silent, Medium.AIR, .6);
            Vector by = Rocket.push(has, new Vector(0, 0, .227), CAP).subtract(has);
            sent.add(by);
            v.add(by);                                       // all of it lands in the same tick of his game
        }
        assertTrue(v.length() < CAP * 1.01, "" + v.length());
    }

    @Test
    void brakingAndSteeringWorkAtTheCap() {
        Vector fast = new Vector(0, 0, CAP);
        assertTrue(Rocket.push(fast, new Vector(0, 0, -.5), CAP).length() < CAP - .4);
        Vector turned = Rocket.push(fast, new Vector(.5, 0, 0), CAP);
        assertEquals(CAP, turned.length(), 1e-9);
        assertTrue(turned.getX() > .4);
        Vector falling = new Vector(0, -3.5, 0);             // already faster than the cap: a shot does not slow him by itself
        assertEquals(3.5, Rocket.push(falling, new Vector(0, -.5, 0), CAP).length(), 1e-9);
    }

    @Test
    void walkingSpeedIsNotLostInTheAir() {
        Vector v = new Vector(0, 0, .281);
        for (int i = 0; i < 10; i++) v = Rocket.coast(v, Medium.AIR, .6);
        assertEquals(.281, v.getZ(), 1e-6);
    }

    @Test
    void firingAtHisFeetIsAllLift() {
        assertEquals(0, Rocket.recoil(aim(80), .5).getZ(), 1e-9);
        assertTrue(Rocket.recoil(aim(80), .5).getY() > .49);
        Vector level = Rocket.recoil(aim(20), .5);
        assertEquals(.5, level.length(), 1e-9);
        assertEquals(-Math.cos(Math.toRadians(20)) * .5, level.getZ(), 1e-9);
        assertEquals(-.5, Rocket.recoil(aim(-90), .5).getY(), 1e-9);
    }

    @Test
    void theFirstShotsAreLikeTheOldRecoil() {
        assertEquals(.39, Rocket.power(0, .39, .68, 3), 1e-9);
        assertEquals(.68, Rocket.power(3, .39, .68, 3), 1e-9);
        assertEquals(.68, Rocket.power(30, .39, .68, 3), 1e-9);
    }

    @Test
    void whatIsLeftOfAFall() {
        assertEquals(0, Rocket.fallen(.2));
        assertTrue(Rocket.fallen(-.5) < 3);
        assertTrue(Rocket.fallen(-1.5) > 12);
    }
}
