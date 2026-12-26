package com.houseofel.weapons.engine;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StaffMindTest {
    private static final StaffMind.Now STAND = new StaffMind.Now(false, false, false), WALK = new StaffMind.Now(true, true, false),
            RUN = new StaffMind.Now(true, true, true), CROUCH = new StaffMind.Now(true, false, false);
    private StaffMind m;
    private final List<String> sent = new ArrayList<>();

    @BeforeEach
    void fresh() {
        m = new StaffMind(new Random(1));
        run(5, STAND);
        sent.clear();
    }

    /** Ticks on; every new clip lands in {@link #sent} (loops that are only sent again do not). */
    private void run(int ticks, StaffMind.Now now) {
        for (int i = 0; i < ticks; i++) {
            StaffMind.Send s = m.tick(now);
            if (s != null && m.time() == 0) sent.add(s.name());
        }
    }

    @Test
    void theTableIsWhole() {
        assertEquals(42, StaffMind.CLIPS.size());
        assertEquals(42, StaffMind.CLIPS.values().stream().map(StaffMind.Clip::id).distinct().count());
        StaffMind.ORDER.forEach(n -> assertTrue(StaffMind.get(n).loop() || n.equals("big_grow"), n));
        StaffMind.FIRM.forEach((n, t) -> assertTrue(StaffMind.get(n).ticks() >= t, n));
        StaffMind.QUIET.forEach(StaffMind::get);
        StaffMind.THEN.forEach((a, b) -> assertTrue(!StaffMind.get(a).loop() && StaffMind.get(b).loop()));
        assertFalse(StaffMind.get("ride_up").up());
    }

    @Test
    void aShotShowsInTheVeryNextTick() {
        for (char c : StaffMind.SHOTS.toCharArray()) {
            m.shot(false);
            StaffMind.Send s = m.tick(STAND);
            assertNotNull(s);
            assertEquals("shot_" + c, s.name());
            assertEquals(0, m.time());
            run(13, STAND);
        }
    }

    @Test
    void slowTapsAreShotsFastTapsAStream() {
        for (int i = 0; i < 4; i++) {
            m.shot(false);
            run(12, STAND);
        }
        assertEquals(List.of("shot_a", "shot_b", "shot_c", "shot_a"), sent);
        sent.clear();
        for (int i = 0; i < 20; i++) {                         // 4.5 a second
            m.shot(false);
            run(i % 2 == 0 ? 4 : 5, STAND);
        }
        run(60, STAND);
        assertEquals(List.of("shot_d", "gun", "gun_end", "ready"), sent);
    }

    /** A phone's tap sends two bursts: the clip must not go shot, stream, end of stream within half a second. */
    @Test
    void aPhonesTapIsOneShot() {
        for (int i = 0; i < 4; i++) {
            m.shot(false);
            run(i == 2 ? 4 : 5, STAND);
            m.shot(false);
            run(9, STAND);
        }
        run(30, STAND);
        assertEquals(List.of("shot_a", "shot_b", "shot_c", "shot_a", "ready"), sent);
    }

    @Test
    void shootingOnTheMove() {
        run(10, RUN);
        m.shot(false);
        run(30, RUN);
        assertEquals(List.of("run_up", "shot_a_up", "run_up"), sent);
        sent.clear();
        run(10, CROUCH);
        assertEquals(List.of("ready_up"), sent);
        run(10, STAND);
        assertEquals("ready", sent.get(sent.size() - 1));
    }

    @Test
    void aStepEndsTheRestOfAClipMadeForStanding() {
        m.shot(false);
        run(4, STAND);
        run(20, WALK);
        assertEquals(List.of("shot_a", "walk_up"), sent);
    }

    @Test
    void aLittleHopKeepsTheLoop() {
        run(2, CROUCH);
        run(10, STAND);
        assertEquals(List.of(), sent);
    }

    @Test
    void bigBubbleFromTheFirstHoldToThePop() {
        for (int i = 0; i < 6; i++) {                          // the hold streams first
            m.shot(false);
            run(5, STAND);
        }
        for (int i = 0; i < 30; i++) {
            m.keep("big_grow", 2);
            run(1, STAND);
        }
        for (int i = 0; i < 30; i++) {
            m.keep("big_hold", 2);
            run(1, STAND);
        }
        m.play("big_send");
        run(50, STAND);
        m.play("big_brace");
        run(60, STAND);
        assertEquals(List.of("shot_a", "gun", "big_grow", "big_hold", "big_send", "ready", "big_brace", "ready"), sent);
    }

    @Test
    void bigMomentsAreSeenThenShotsGoOn() {
        m.play("gold_yes");
        for (int i = 0; i < 8; i++) {
            m.shot(false);
            run(5, STAND);
        }
        assertEquals(List.of("gold_yes", "gun"), sent);
    }

    @Test
    void theRain() {
        m.play("rain_call");
        for (int i = 0; i < 100; i++) {
            m.keep("rain", i == 0 ? 20 : 2);
            run(1, STAND);
        }
        m.drop("rain");
        m.play("rain_end");
        run(60, STAND);
        assertEquals(List.of("rain_call", "rain", "rain_end", "ready"), sent);
    }

    @Test
    void theRide() {
        m.play("ride_call");
        String[] way = {"ride_up", "ride_idle", "ride_fly", "ride_left", "ride_dive"};
        for (String w : way) {
            for (int i = 0; i < 40; i++) {
                m.keep(w, 2);
                run(1, CROUCH);
            }
        }
        m.play("ride_hop");
        for (int i = 0; i < 60; i++) {
            m.keep("ride_float", 2);
            run(1, CROUCH);
        }
        m.drop("ride_float");
        m.play("ride_land");
        run(40, STAND);
        assertEquals(List.of("ride_call", "ride_up", "ride_idle", "ride_fly", "ride_left", "ride_dive", "ride_hop", "ride_float", "ride_land", "ready"), sent);
    }

    @Test
    void cheersWaitUntilSheStopsShooting() {
        m.shot(false);
        run(2, STAND);
        m.later("trap_laugh", 100);
        for (int i = 0; i < 6; i++) {
            m.shot(false);
            run(5, STAND);
        }
        assertFalse(sent.contains("trap_laugh"));
        run(80, STAND);
        assertTrue(sent.contains("trap_laugh"));
        assertEquals("ready", m.current());
    }

    @Test
    void idlesComeByThemselvesAndAStepEndsThem() {
        run(3000, STAND);
        assertTrue(sent.contains("idle_blow") && (sent.contains("idle_twirl") || sent.contains("idle_shake")), sent.toString());
        m.play("idle_blow");
        run(20, STAND);
        run(3, WALK);
        assertEquals("walk", m.current());
    }

    @Test
    void whateverHappensSheComesToRest() {
        Random r = new Random(7);
        List<String> all = new ArrayList<>(StaffMind.CLIPS.keySet().stream().sorted().toList());
        StaffMind.Now[] nows = {STAND, WALK, RUN, CROUCH};
        StaffMind.Now now = STAND;
        for (int i = 0; i < 20000; i++) {
            int what = r.nextInt(40);
            String c = all.get(r.nextInt(all.size()));
            if (what == 0) m.shot(r.nextBoolean());
            if (what == 1 && !StaffMind.get(c).loop()) m.play(c);
            if (what == 2 && StaffMind.ORDER.contains(c)) m.keep(c, 1 + r.nextInt(30));
            if (what == 3) m.later(StaffMind.get(c).loop() ? "shield_ok" : c, 60);
            if (what == 4) now = nows[r.nextInt(4)];
            StaffMind.Send s = m.tick(now);
            if (s != null) assertTrue(s.clip().up() || !s.up());
            assertTrue(StaffMind.get(m.current()).loop() || m.time() <= StaffMind.get(m.current()).ticks(), m.current());
        }
        run(200, STAND);
        assertTrue(m.current().equals("ready") || StaffMind.QUIET.contains(m.current()), m.current());
    }
}
