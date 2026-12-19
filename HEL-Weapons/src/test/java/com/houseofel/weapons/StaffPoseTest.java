package com.houseofel.weapons;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StaffPoseTest {
    @Test
    void pointsWhileShooting() {
        assertEquals("staff_idle", StaffPose.clip(true, false, 5000));
        assertEquals("staff_point", StaffPose.clip(true, false, 100));
        assertEquals("off", StaffPose.clip(true, true, 100));
        assertEquals("off", StaffPose.clip(false, false, 100));
    }
}
