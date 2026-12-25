package com.houseofel.weapons;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StaffPoseTest {
    @Test
    void theStaffReadsTheMarkBack() {
        for (int id = 1; id <= 42; id++) {
            for (boolean toggle : new boolean[]{false, true}) {
                int m = StaffPose.mark(id, toggle);
                assertEquals(id, m % 64);
                assertEquals(0, m / 64 % 128);                 // starts now
            }
            assertTrue(StaffPose.mark(id, true) != StaffPose.mark(id, false));
        }
    }

    @Test
    void onlyQuietPosesGiveWay() {
        for (String c : new String[]{"nara_ready", "nara_walk_up", "nara_run", "nara_idle_blow", "nara_carry_idle_up"}) assertTrue(StaffPose.quiet(c), c);
        for (String c : new String[]{"nara_shot_a", "nara_gun_up", "nara_big_grow", "nara_rain", "nara_ride_idle"}) assertFalse(StaffPose.quiet(c), c);
    }
}
