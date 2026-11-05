package com.houseofel.travel.logic;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SwoopPlanTest {
    private static final TravelSettings S = TravelSettings.defaults();
    private static final double EPS = 1e-6;

    private static SwoopPlan.Input input(Vec3 o, Vec3 d, boolean same, double oTop, double dTop) {
        return new SwoopPlan.Input(o, 10, 5, d, -40, 0, same, oTop, dTop, Double.NaN, false, false, 318, 318);
    }

    private static void assertNear(Vec3 a, Vec3 b) {
        assertEquals(a.x(), b.x(), 1e-6);
        assertEquals(a.y(), b.y(), 1e-6);
        assertEquals(a.z(), b.z(), 1e-6);
    }

    // ---------------------------------------------------------------- durations

    @Test void travelTimeScalesWithDistanceInsideTheWindow() {
        assertEquals(2.5, SwoopPlan.travelSeconds(0, S), EPS);          // floor
        assertEquals(2.5, SwoopPlan.travelSeconds(150, S), EPS);        // 150/80 = 1.9 -> min
        assertEquals(4.0, SwoopPlan.travelSeconds(320, S), EPS);        // 320/80
        assertEquals(6.0, SwoopPlan.travelSeconds(5000, S), EPS);       // ceiling
    }

    @Test void travelTimeSurvivesSwappedMinMaxAndZeroSpeed() {
        TravelSettings odd = TravelSettings.from(p -> switch (p) {
            case "durations.travel-min-seconds" -> 6.0;
            case "durations.travel-max-seconds" -> 2.0;
            case "durations.travel-blocks-per-second" -> 0;
            default -> null;
        });
        double t = SwoopPlan.travelSeconds(100, odd);
        assertTrue(t >= 2.0 && t <= 6.0, "clamped into the window: " + t);
    }

    @Test void ticksRoundAndNeverReachZero() {
        assertEquals(35, TravelSettings.ticks(1.75));
        assertEquals(1, TravelSettings.ticks(0));
        assertEquals(1, TravelSettings.ticks(-3));
    }

    // ---------------------------------------------------------------- mode + heights

    @Test void modeIsDirectUnlessOtherWorldOrTooFar() {
        assertEquals(SwoopPlan.Mode.DIRECT, SwoopPlan.modeFor(true, 600, S));
        assertEquals(SwoopPlan.Mode.FADE, SwoopPlan.modeFor(true, 600.5, S));
        assertEquals(SwoopPlan.Mode.FADE, SwoopPlan.modeFor(false, 10, S));
    }

    @Test void cruiseIsFortyOverTerrainButNeverBelowMinRiseOrAboveCap() {
        assertEquals(110, SwoopPlan.cruiseY(66, 70, false, 318, S), EPS);   // 70 + 40
        assertEquals(78, SwoopPlan.cruiseY(66, 20, false, 318, S), EPS);    // eyes + 12 wins
        assertEquals(300, SwoopPlan.cruiseY(66, 290, false, 300, S), EPS);  // capped
        assertEquals(106, SwoopPlan.cruiseY(66, Double.NaN, false, 318, S), EPS); // unknown top: eyes + lift
    }

    @Test void ceilingWorldsHoverLowUnderTheRoof() {
        // Nether: top would be the bedrock roof (127); the camera must stay under it
        assertEquals(80, SwoopPlan.cruiseY(70, 127, true, 122, S), EPS);
        assertEquals(122, SwoopPlan.cruiseY(118, 127, true, 122, S), EPS);
    }

    @Test void capBelowEyesNeverPushesTheCameraUnderground() {
        assertEquals(200, SwoopPlan.cruiseY(200, 210, false, 150, S), EPS);
    }

    // ---------------------------------------------------------------- DIRECT plan

    @Test void directPlanHasSettleLiftTravelDiveAndJoinsUp() {
        Vec3 o = new Vec3(0.5, 65.6, 0.5), d = new Vec3(300.5, 80.6, 0.5);
        SwoopPlan plan = SwoopPlan.plan(input(o, d, true, 70, 90), S);
        assertEquals(SwoopPlan.Mode.DIRECT, plan.mode());
        assertEquals(List.of(SwoopPlan.Kind.SETTLE, SwoopPlan.Kind.LIFT, SwoopPlan.Kind.TRAVEL, SwoopPlan.Kind.DIVE),
                plan.legs().stream().map(SwoopPlan.Leg::kind).toList());
        // one cruise height for the whole flight: max(70, 90) + 40
        assertEquals(130, plan.originCruiseY(), EPS);
        assertEquals(130, plan.destCruiseY(), EPS);
        // starts on the eyes, ends on the destination eyes with the destination rotation
        assertNear(o, plan.legs().get(0).sample(0).pos());
        SwoopPlan.Pose end = plan.legs().get(3).end();
        assertNear(d, end.pos());
        assertEquals(-40, end.yaw(), EPS);
        assertEquals(0, end.pitch(), EPS);
        // every leg starts where the previous ended (no jumps)
        for (int i = 1; i < plan.legs().size(); i++) {
            assertNear(plan.legs().get(i - 1).end().pos(), plan.legs().get(i).sample(0).pos());
        }
        // lift ends above the origin (pulled back west, travelling east) at cruise height
        Vec3 p1 = plan.leg(SwoopPlan.Kind.LIFT).to();
        assertEquals(130, p1.y(), EPS);
        assertEquals(0.5 - S.liftBackBlocks(), p1.x(), 1e-6);
        // travel time from the cruise-to-cruise distance
        int expected = TravelSettings.ticks(SwoopPlan.travelSeconds(
                p1.horizontalDistance(plan.leg(SwoopPlan.Kind.TRAVEL).to()), S));
        assertEquals(expected, plan.leg(SwoopPlan.Kind.TRAVEL).ticks());
        assertEquals(SwoopPlan.SETTLE_TICKS + 35 + expected + 35, plan.totalTicks());
    }

    @Test void directPathStaysAboveBothEndsWhileCruising() {
        Vec3 o = new Vec3(0, 65, 0), d = new Vec3(0, 65, 400);
        SwoopPlan plan = SwoopPlan.plan(input(o, d, true, 64, 64), S);
        SwoopPlan.Leg travel = plan.leg(SwoopPlan.Kind.TRAVEL);
        for (int t = 0; t <= travel.ticks(); t++) {
            Vec3 p = travel.sample(t).pos();
            assertTrue(p.isFinite());
            assertTrue(p.y() > 100, "cruising low at tick " + t + ": " + p);
        }
    }

    @Test void pathTopRaisesTheCruiseOverAMountainInBetween() {
        Vec3 o = new Vec3(0, 65, 0), d = new Vec3(400, 65, 0);
        SwoopPlan.Input in = new SwoopPlan.Input(o, 0, 0, d, 0, 0, true, 64, 64, 180, false, false, 318, 318);
        assertEquals(220, SwoopPlan.plan(in, S).originCruiseY(), EPS);
    }

    @Test void zeroDistanceTripStillPlansWithoutNaN() {
        Vec3 o = new Vec3(5, 70, 5);
        SwoopPlan plan = SwoopPlan.plan(input(o, o, true, 70, 70), S);
        for (SwoopPlan.Leg leg : plan.legs()) {
            for (int t = 0; t <= leg.ticks(); t++) {
                SwoopPlan.Pose p = leg.sample(t);
                assertTrue(p.pos().isFinite() && Double.isFinite(p.yaw()) && Double.isFinite(p.pitch()),
                        leg.kind() + " tick " + t);
            }
        }
        assertNear(o, plan.legs().get(plan.legs().size() - 1).end().pos());
    }

    @Test void diveLooksDownAtTheDestinationThenLevelsOut() {
        Vec3 o = new Vec3(0, 65, 0), d = new Vec3(0, 65, 300);
        SwoopPlan plan = SwoopPlan.plan(input(o, d, true, 64, 64), S);
        SwoopPlan.Leg dive = plan.leg(SwoopPlan.Kind.DIVE);
        assertTrue(dive.pitch0() > 60, "dive starts looking steeply down: " + dive.pitch0());
        assertEquals(0, dive.end().pitch(), EPS);
        assertEquals(0, plan.travelYaw(), EPS); // due south
    }

    // ---------------------------------------------------------------- FADE plan

    @Test void crossDimensionFadesAndRelocatesWhileBlack() {
        Vec3 o = new Vec3(0, 65, 0), d = new Vec3(100, 40, 100);
        SwoopPlan.Input in = new SwoopPlan.Input(o, 0, 0, d, 90, 10, false, 64, 127, Double.NaN, false, true,
                318, 122);
        SwoopPlan plan = SwoopPlan.plan(in, S);
        assertEquals(SwoopPlan.Mode.FADE, plan.mode());
        assertEquals(List.of(SwoopPlan.Kind.SETTLE, SwoopPlan.Kind.LIFT, SwoopPlan.Kind.GLIDE_OUT,
                        SwoopPlan.Kind.BLACKOUT, SwoopPlan.Kind.APPROACH, SwoopPlan.Kind.DIVE),
                plan.legs().stream().map(SwoopPlan.Leg::kind).toList());
        SwoopPlan.Leg black = plan.leg(SwoopPlan.Kind.BLACKOUT);
        int fadeIn = TravelSettings.ticks(S.fadeInSeconds());
        assertEquals(fadeIn, black.relocateTick());
        assertEquals(fadeIn + TravelSettings.ticks(S.crossDimensionHoldSeconds()), black.ticks());
        // origin side until the relocation tick, destination side from then on
        assertEquals(SwoopPlan.Side.ORIGIN, black.sample(fadeIn - 1).side());
        assertEquals(SwoopPlan.Side.DEST, black.sample(fadeIn).side());
        assertEquals(SwoopPlan.Side.DEST, plan.leg(SwoopPlan.Kind.APPROACH).side());
        // the Nether end hovers under its roof
        assertEquals(50, plan.destCruiseY(), EPS);
        assertNear(d, plan.leg(SwoopPlan.Kind.DIVE).end().pos());
        // joins: glide-out end = blackout start, blackout end = approach start
        assertNear(plan.leg(SwoopPlan.Kind.GLIDE_OUT).end().pos(), black.sample(0).pos());
        assertNear(black.end().pos(), plan.leg(SwoopPlan.Kind.APPROACH).sample(0).pos());
    }

    @Test void longSameWorldTripUsesTheShortHold() {
        Vec3 o = new Vec3(0, 65, 0), d = new Vec3(5000, 65, 0);
        SwoopPlan plan = SwoopPlan.plan(input(o, d, true, 64, 64), S);
        assertEquals(SwoopPlan.Mode.FADE, plan.mode());
        assertEquals(TravelSettings.ticks(S.fadeInSeconds()) + TravelSettings.ticks(S.holdSeconds()),
                plan.leg(SwoopPlan.Kind.BLACKOUT).ticks());
        assertNull(plan.leg(SwoopPlan.Kind.TRAVEL));
        // approach starts approach-blocks + dive-back before the destination, at cruise height
        Vec3 a = plan.leg(SwoopPlan.Kind.APPROACH).from();
        assertEquals(5000 - S.diveBackBlocks() - S.approachBlocks(), a.x(), 1e-6);
        assertEquals(104, a.y(), EPS);
    }

    // ---------------------------------------------------------------- spline + angles

    @Test void catmullRomHitsItsEndpointsAndStaysFinite() {
        Vec3 a = new Vec3(0, 0, 0), b = new Vec3(0, 40, 0), c = new Vec3(500, 40, 0), d = new Vec3(510, 0, 0);
        assertNear(b, PathMath.catmullRom(a, b, c, d, 0));
        assertNear(c, PathMath.catmullRom(a, b, c, d, 1));
        // centripetal: no wild overshoot on the short lift next to the long glide
        for (int i = 0; i <= 20; i++) {
            Vec3 p = PathMath.catmullRom(new Vec3(0, -40, 0), a, b, c, i / 20.0);
            assertTrue(p.isFinite());
            assertTrue(Math.abs(p.x()) < 40, "lift overshoots: " + p);
        }
        assertNotNull(PathMath.catmullRom(a, a, a, a, 0.5));
        assertNear(a, PathMath.catmullRom(a, a, a, a, 0.5));
    }

    @Test void easingAndAnglesBehave() {
        assertEquals(0, PathMath.easeInOutSine(0), EPS);
        assertEquals(0.5, PathMath.easeInOutSine(0.5), EPS);
        assertEquals(1, PathMath.easeInOutSine(1), EPS);
        assertEquals(1, PathMath.easeInOutSine(7), EPS);
        assertEquals(180 - 360, PathMath.lerpAngle(170, -170, 0.5), EPS); // through 180, not through 0
        assertEquals(-170, PathMath.lerpAngle(170, -170, 1), EPS);
        assertEquals(-90, PathMath.wrapDegrees(270), EPS);
        assertEquals(0, PathMath.yawTowards(new Vec3(0, 0, 0), new Vec3(0, 0, 10), 99), EPS);    // south
        assertEquals(90, PathMath.yawTowards(new Vec3(0, 0, 0), new Vec3(-10, 0, 0), 99), EPS);  // west
        assertEquals(99, PathMath.yawTowards(new Vec3(1, 0, 1), new Vec3(1, 5, 1), 99), EPS);    // fallback
        assertEquals(45, PathMath.pitchTowards(new Vec3(0, 10, 0), new Vec3(10, 0, 0)), EPS);
    }
}
