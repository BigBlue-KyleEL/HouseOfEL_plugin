package com.houseofel.weapons.engine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class KrakenPoseTest {
    @Test
    void underGroundThenUpThenAllLandInTheMiddle() {
        for (int n = 0; n < KrakenPose.TENTACLES; n++) {
            double a = KrakenPose.angle(n), r = KrakenPose.reach(n), dx = -Math.cos(a), dz = -Math.sin(a);
            for (var p : KrakenPose.at(n, KrakenPose.start(n) - 0.1, dx, dz)) assertTrue(p.at().y < 0, "hidden before its time");
            double top = 0;
            for (var p : KrakenPose.at(n, 6, dx, dz)) top = Math.max(top, p.at().y);
            assertTrue(top > 2.8, "stands " + top);
            var tip = KrakenPose.at(n, KrakenPose.SECONDS, dx, dz)[KrakenPose.segments(n) - 1].at();
            double off = Math.hypot(tip.x + Math.cos(a) * r, tip.z + Math.sin(a) * r);
            assertTrue(off < 1.5 && tip.y > -0.2 && tip.y < 1.2, "tip lands in the middle: " + off + " off, " + tip.y + " up");
            for (var p : KrakenPose.at(n, KrakenPose.END, dx, dz)) assertTrue(p.at().y < 0, "sunk at the end");
        }
    }
}
