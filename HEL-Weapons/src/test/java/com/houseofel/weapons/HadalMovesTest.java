package com.houseofel.weapons;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HadalMovesTest {
    @Test
    void everyClipIsThere() {
        assertEquals(55, HadalMoves.all().size());
        HadalMoves.THEN.forEach((a, b) -> assertTrue(HadalMoves.get(a).ticks() > 0 && HadalMoves.get(b).ticks() > 0));
        for (HadalMoves.Clip c : HadalMoves.all().values()) {
            assertEquals(c.ticks() + 1, c.fist().length, c.name());
            assertEquals(c.kind() != HadalMoves.STAND, c.turn() != null, c.name());
        }
        assertEquals(30, HadalMoves.get("heavy_bash").ticks());
        assertEquals(26, HadalMoves.get("swing").ticks());
    }

    @Test
    void bedrockReadsTheMarkBack() {
        for (double way = -180; way < 180; way += 7) {
            for (double tilt = -60; tilt <= 60; tilt += 5) {
                int m = HadalClip.mark(way, tilt);
                assertTrue(m > 0);
                assertTrue(Math.abs(HadalMoves.wrap((m - 1) % 72 * 5 - way)) <= 2.5);
                assertEquals(tilt, ((m - 1) / 72 - 12) * 5);
            }
        }
        assertEquals(0, HadalClip.mark(Double.NaN, 0));
    }

    @Test
    void comesOutOfTheSpinWhereHeIsAndEndsFacingFront() {
        HadalMoves.Clip c = HadalMoves.get("swing_coast");
        for (double body = -170; body < 180; body += 35) {
            for (double way = -170; way < 180; way += 35) {
                assertEquals(0, HadalMoves.wrap(body + HadalMoves.turn(c, 0, way, body) - way), 0.01);
                assertEquals(0, HadalMoves.turn(c, c.ticks(), way, body), 0.01);
            }
        }
    }

    @Test
    void theRideOfAHighThrow() {
        HadalRide r = new HadalRide();
        List<String> seen = new ArrayList<>();
        double y = 0, vy = 0;
        for (int t = 0; t < 200; t++) {
            vy = t < 40 ? 0.8 : vy - 0.03;                    // up, over the top, down
            y = Math.max(0, y + vy);
            String c = r.next(24, y == 0 ? 0 : vy, y);
            if (seen.isEmpty() || !seen.get(seen.size() - 1).equals(c)) seen.add(c);
            if (y == 0) break;
        }
        assertEquals(List.of("tow_liftoff", "tow_fly", "tow_crest", "tow_dive", "tow_brace", "tow_ski"), seen);
    }

    @Test
    void theRideAlongTheGround() {
        HadalRide r = new HadalRide();
        for (int t = 0; t < 60; t++) assertEquals("tow_tumble", r.next(0, 0, t % 20 < 2 ? 1.5 : 0));   // small bumps change nothing
    }

    @Test
    void theBoatRideFollowsItsRealSpeed() {
        AnchorBoat.Sitting s = new AnchorBoat.Sitting();
        for (int i = 0; i < 20; i++) assertEquals("boat_land", s.next(0));
        assertEquals("boat_rest", s.next(0));
        assertEquals("boat_rest", HadalMoves.THEN.get("boat_land"));
        for (int i = 0; i < 2; i++) assertEquals("boat_rest", s.next(0.06));   // not for a moment
        assertEquals("boat_sail", s.next(0.06));
        for (int i = 0; i < 50; i++) assertEquals("boat_sail", s.next(0.03));  // running out
        for (int i = 0; i < 9; i++) s.next(0.01);
        assertEquals("boat_rest", s.next(0.03));
        assertEquals("boat_rest", s.next(0.045));
        String last = "boat_sail";
        s = new AnchorBoat.Sitting();
        double way = 0.32;
        for (int i = 0; i < 30; i++) s.next(way);
        int changes = 0;
        for (int i = 0; i < 60; i++) {                       // from full ahead to full astern: straight over, no rest between
            way += (-0.19 - way) * 0.18;
            String now = s.next(way);
            if (!now.equals(last)) changes++;
            last = now;
        }
        assertEquals("boat_back", last);
        assertEquals(1, changes);
        for (int i = 0; i < 40; i++) assertEquals("boat_back", s.next(i % 2 == 0 ? 0 : -0.06));   // bumping along the shore
    }
}
