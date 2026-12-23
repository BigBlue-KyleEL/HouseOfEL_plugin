package com.houseofel.builder.visual;

import com.houseofel.builder.visual.GroundworkerAnimation.Clip;
import com.houseofel.builder.visual.GroundworkerAnimation.Shovel;
import com.houseofel.builder.visual.GroundworkerAnimation.Speeds;
import com.houseofel.builder.visual.GroundworkerWalk.Gait;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static com.houseofel.builder.visual.GroundworkerAnimation.Clip.*;
import static com.houseofel.builder.visual.GroundworkerWalk.Gait.*;
import static org.junit.jupiter.api.Assertions.*;

class GroundworkerAnimationTest {
    /** What the model service does around the animation: he stands still before a celebration starts. */
    private static void step(GroundworkerAnimation a, long now, boolean session, Gait walk, boolean rusted) {
        if (a.wantsCelebration() && walk == NONE) a.celebrate();
        a.tick(now, session, walk, rusted);
    }

    /** Ticks one Groundworker and records every clip he plays. */
    private static final class Stage {
        final List<Clip> played = new ArrayList<>();
        final GroundworkerAnimation a = new GroundworkerAnimation(played::add);
        boolean session, rusted;
        Gait walk = NONE;
        long now;
        Stage run(int ticks) { for (int i = 0; i < ticks; i++) step(a, now++, session, walk, rusted); return this; }
        /** Lets everything queued finish. */
        Stage settle() { return run(600); }
        Stage clear() { played.clear(); return this; }
        static Stage working() {
            var s = new Stage(); s.session = true; s.a.working(); s.settle();
            assertEquals(DIG, s.a.clip()); return s.clear();
        }
        static Stage idle() { var s = new Stage().run(1); assertEquals(IDLE, s.a.clip()); return s.clear(); }
    }

    @Test void approvedClipTable() {
        assertEquals(14, Clip.values().length);
        int[] ticks = {160, 140, 144, 40, 44, 160, 140, 144, 26, 46, 50, 90, 104, 200};
        for (Clip c : Clip.values()) {
            assertEquals(ticks[c.ordinal()], c.ticks, c.name);
            assertEquals(c.ticks, Speeds.AUTHORED.ticks(c), c.name + " plays at its authored pace");
        }
    }

    @Test void travelsWithShovelOnBackAndDrawsOnArrival() {
        var s = Stage.idle();
        s.session = true; s.walk = HUSTLE; s.run(200);
        assertEquals(List.of(WALK), s.played, "the job starting must not draw");
        s.walk = NONE; s.run(3);
        assertFalse(s.a.drawn(), "standing still in a job is not arriving");
        s.a.working(); s.run(1);
        assertEquals(DRAW, s.a.clip());
        s.settle();
        assertEquals(List.of(WALK, IDLE, DRAW, DIG), s.played);
    }

    @Test void placingCountsAsArriving() {
        var s = Stage.idle(); s.session = true; s.a.place(); s.settle();
        assertEquals(List.of(DRAW, PLACE, DIG), s.played);
    }

    @Test void shovelStaysOutUntilTheJobEndsOrPauses() {
        var s = Stage.working();
        for (Gait g : List.of(HUSTLE, NONE, TRUDGE, NONE)) { s.walk = g; s.run(200); s.a.working(); }
        assertEquals(List.of(WALK_CARRY, DIG, WALK_TRUDGE_CARRY, DIG), s.played);
        s.clear().session = false; s.run(1);
        assertEquals(STOW, s.a.clip());
        s.run(43); assertEquals(STOW, s.a.clip());
        s.run(1); assertEquals(IDLE, s.a.clip());
        s.session = true; s.settle();
        assertEquals(List.of(STOW, IDLE), s.played, "a resumed job waits for work before drawing again");
        s.a.working(); s.settle();
        assertEquals(List.of(STOW, IDLE, DRAW, DIG), s.played);
    }

    @Test void endingDuringDrawStillStowsOnce() {
        var s = Stage.idle(); s.session = true; s.a.working(); s.run(20);
        s.session = false; s.settle();
        assertEquals(List.of(DRAW, STOW, IDLE), s.played);
    }

    @Test void levelUpFromTheBackDrawsFirstAndStowsAfter() {
        var s = Stage.idle(); s.a.levelUp(); s.settle();
        assertEquals(List.of(DRAW, LEVELUP, RECOVER, STOW, IDLE), s.played);
    }

    @Test void levelUpInHandGoesBackToWork() {
        var s = Stage.working(); s.a.levelUp(); s.settle();
        assertEquals(List.of(LEVELUP, RECOVER, DIG), s.played);
    }

    @Test void levelUpStowsWhenTheJobEndedMeanwhile() {
        var s = Stage.working(); s.a.levelUp(); s.run(30); s.session = false; s.settle();
        assertEquals(List.of(LEVELUP, RECOVER, STOW, IDLE), s.played);
    }

    @Test void onTheWayToTheSiteHeDrawsCheersAndStowsAgain() {
        var s = Stage.idle(); s.session = true; s.a.levelUp(); s.settle();
        assertEquals(List.of(DRAW, LEVELUP, RECOVER, STOW, IDLE), s.played);
    }

    @Test void celebratingLastsExactlyAsLongAsItsClips() {
        var hands = Stage.working(); hands.a.levelUp(); hands.run(1);
        int ticks = 0; while (hands.a.celebrating()) { hands.run(1); ticks++; }
        assertEquals(194, ticks);
        var back = Stage.idle(); back.a.levelUp(); back.run(1);
        ticks = 0; while (back.a.celebrating()) { back.run(1); ticks++; }
        assertEquals(40 + 194 + 44, ticks);
    }

    @Test void levelsCloseTogetherAreOneCelebration() {
        var s = Stage.working(); s.a.levelUp(); s.a.levelUp(); s.run(100); s.a.levelUp(); s.run(120); s.a.levelUp(); s.run(300);
        assertEquals(List.of(LEVELUP, RECOVER, DIG), s.played);
        s.run(600); s.a.levelUp(); s.run(300);
        assertEquals(List.of(LEVELUP, RECOVER, DIG, LEVELUP, RECOVER, DIG), s.played, "a later level is celebrated again");
    }

    @Test void aGreetingOrPlaceDoesNotDelayACelebration() {
        var s = Stage.working(); s.a.greet(); s.run(5); s.a.levelUp(); s.run(1);
        assertEquals(LEVELUP, s.a.clip());
    }

    @Test void stoppingShortDropsTheRestAndKeepsTheShovelRight() {
        for (int at : new int[]{1, 60, 95, 150}) {
            var s = Stage.working(); s.a.levelUp(); s.run(at); s.session = false; s.a.stopCelebrating(); s.run(1);
            assertFalse(s.a.celebrating()); assertEquals(STOW, s.a.clip()); s.settle();
            assertEquals(IDLE, s.a.clip()); assertFalse(s.a.drawn());
        }
        var s = Stage.idle(); s.a.levelUp(); s.run(10); s.a.stopCelebrating(); s.settle();
        assertEquals(List.of(DRAW, STOW, IDLE), s.played, "a draw is finished, never cut");
    }

    @Test void greetingFollowsTheShovel() {
        var back = Stage.idle(); back.a.greet(); back.settle();
        assertEquals(List.of(GREET, IDLE), back.played);
        var hands = Stage.working(); hands.a.greet(); hands.settle();
        assertEquals(List.of(GREET_WORK, DIG), hands.played);
    }

    @Test void greetingAndLevelUpWaitForTheWalkToEnd() {
        var s = Stage.working(); s.walk = HUSTLE; s.a.greet(); s.a.levelUp(); s.run(50);
        assertEquals(List.of(WALK_CARRY), s.played);
        s.walk = NONE; s.settle();
        assertEquals(List.of(WALK_CARRY, LEVELUP, RECOVER, GREET_WORK, DIG), s.played);
    }

    @Test void rustDrawsOnceAndStowsWhenItClears() {
        var s = Stage.idle(); s.rusted = true; s.settle();
        assertEquals(List.of(DRAW, RUSTED_IDLE), s.played);
        s.walk = HUSTLE; s.run(50); s.walk = TRUDGE; s.run(50); s.walk = NONE; s.run(50);
        assertEquals(List.of(DRAW, RUSTED_IDLE, WALK_CARRY, WALK_TRUDGE_CARRY, RUSTED_IDLE), s.played);
        s.a.greet(); s.run(1); assertEquals(GREET_WORK, s.a.clip()); s.settle();
        s.clear().rusted = false; s.settle();
        assertEquals(List.of(STOW, IDLE), s.played);
    }

    @Test void placementBurstsCollapseIntoOne() {
        var s = Stage.working();
        for (int i = 0; i < 100; i++) s.a.place();
        s.run(1);
        for (int i = 0; i < 100; i++) s.a.place();
        s.settle();
        assertEquals(List.of(PLACE, DIG), s.played);
        s.a.place(); s.session = false; s.settle();
        assertEquals(List.of(PLACE, DIG, STOW, IDLE), s.played, "no backlog after the job");
    }

    @Test void aWalkCutsAPlaceShortButNotAGreetingOrLevelUp() {
        var s = Stage.working(); s.a.place(); s.run(5); s.walk = TRUDGE; s.run(1);
        assertEquals(List.of(PLACE, WALK_TRUDGE_CARRY), s.played);
        s.walk = NONE; s.run(5); s.a.greet(); s.run(5); s.walk = HUSTLE; s.run(10);
        assertEquals(GREET_WORK, s.a.clip());
    }

    @Test void timedClipsWaitForTheRenderedEndPose() {
        boolean[] ready = {false};
        var a = new GroundworkerAnimation(c -> ready[0] = false, Speeds.AUTHORED, () -> ready[0]);
        a.levelUp();
        long t = 0;
        for (Clip c : List.of(DRAW, LEVELUP, RECOVER, STOW)) {
            step(a, t, false, NONE, false); assertEquals(c, a.clip());
            t += c.ticks + 30; a.tick(t, false, NONE, false);
            assertEquals(c, a.clip(), "past the deadline but the last pose has not been drawn");
            ready[0] = true;
        }
        a.tick(t, false, NONE, false); assertEquals(IDLE, a.clip());
    }

    @Test void previewPlaysAnyClipWithTheShovelInTheRightPlaceForItsFullLength() {
        for (Clip clip : Clip.values()) {
            for (boolean fromWork : new boolean[]{false, true}) {
                var s = fromWork ? Stage.working() : Stage.idle();
                if (!clip.loop || clip != s.a.clip()) {
                    s.a.preview(clip); s.settle();
                    assertTrue(s.played.contains(clip), clip + " from work " + fromWork + ": " + s.played);
                }
            }
        }
        var s = Stage.idle(); s.a.preview(RUSTED_IDLE); s.run(41);
        assertEquals(RUSTED_IDLE, s.a.clip()); s.run(199); assertEquals(RUSTED_IDLE, s.a.clip());
        s.run(1); assertEquals(STOW, s.a.clip());
    }

    /** Random job, walk, rust, greeting, level-up, place and preview events for a long time. */
    @Test void aClipNeverPlaysWithTheShovelInTheWrongPlace() {
        for (int seed = 0; seed < 200; seed++) {
            var random = new Random(seed);
            boolean[] inHands = {false};
            Clip[] last = {null};
            boolean[] cut = {false};
            var a = new GroundworkerAnimation(c -> {
                if (last[0] == DRAW) inHands[0] = true;
                if (last[0] == STOW) inHands[0] = false;
                if (c == DRAW || c.shovel == Shovel.BACK) assertFalse(inHands[0], last[0] + " -> " + c);
                if (c == STOW || c.shovel == Shovel.HANDS) assertTrue(inHands[0], last[0] + " -> " + c);
                if (last[0] == LEVELUP && !cut[0]) assertEquals(RECOVER, c);
                cut[0] = false;
                last[0] = c;
            });
            boolean session = false, rusted = false; Gait walk = NONE;
            for (int t = 0; t < 5000; t++) {
                switch (random.nextInt(60)) {
                    case 0 -> session = !session;
                    case 1 -> rusted = random.nextInt(4) == 0;
                    case 2, 3 -> walk = Gait.values()[random.nextInt(3)];
                    case 4 -> a.greet();
                    case 5 -> { if (random.nextInt(5) == 0) a.levelUp(); }
                    case 6 -> a.place();
                    case 7 -> a.working();
                    case 8 -> { if (random.nextInt(5) == 0) a.preview(Clip.values()[random.nextInt(14)]); }
                    default -> { }
                }
                step(a, t, session, a.celebrating() ? NONE : walk, rusted);
                if (random.nextInt(900) == 0) { cut[0] = a.clip() == LEVELUP; a.stopCelebrating(); }
            }
        }
    }

    @Test void speedsScaleOnlyTheirOwnClips() {
        var s = new Speeds(2, 1.18f, 0.9f);
        assertEquals(20, s.ticks(DRAW)); assertEquals(80, s.ticks(DIG));
        assertEquals(119, s.ticks(WALK)); assertEquals(119, s.ticks(WALK_CARRY));
        assertEquals(160, s.ticks(WALK_TRUDGE)); assertEquals(160, s.ticks(WALK_TRUDGE_CARRY));
        for (Clip c : List.of(IDLE, GREET, GREET_WORK, LEVELUP, RECOVER, RUSTED_IDLE)) assertEquals(c.ticks, s.ticks(c));
        for (double bad : new double[]{0, -1, Double.NaN, Double.POSITIVE_INFINITY, Double.MAX_VALUE})
            assertThrows(IllegalArgumentException.class, () -> GroundworkerAnimation.validateSpeed(bad));
    }
}
