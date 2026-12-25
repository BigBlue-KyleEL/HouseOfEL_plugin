package com.houseofel.weapons.engine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The hops of film 4, one after another, and bursts as big as what they hit. */
class SonicHopTest {
    @Test
    void theRunOfTheFilm() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 16; i++) b.append(SonicHop.clip(i, i % 2 == 1) == LeekClip.SONIC_FLIP ? "f" : SonicHop.clip(i, false).clip().charAt("sonic_hop".length()));
        assertEquals("1112222222" + "33f33f", b.toString());
        assertEquals(LeekClip.SONIC_HOP2_L, SonicHop.clip(4, true));
    }

    @Test
    void theBurstIsAsBigAsWhatItHits() {
        for (int n = 3; n <= 14; n++) {
            double bonus = DuckyRules.speedBonus(n, .13, 1.17), r = DuckyRules.molotov(bonus, 1.17, 2, 7.8, 1, 9)[0];
            SonicHop.Burst b = SonicHop.burst(bonus / 1.17, r);
            double drawn = 2 + 5.8 * (b.size() == 1 ? .26 : b.size() == 2 ? .65 : 1.17) / 1.17;
            assertEquals(r, drawn * b.scale(), 1e-9);
            assertEquals(1, b.scale(), .25);
        }
    }
}
