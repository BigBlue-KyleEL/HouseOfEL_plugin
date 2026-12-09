package com.houseofel.weapons.fx;

import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CrescentFxTest {
    private static final double EPS = 1e-9;

    @Test
    void ribbonStandsItsRadiusBehindTheCentreAlongTheAim() {
        // yaw 0 = facing +Z: the entity stands r blocks towards -Z, its band centre height below the crescent
        Vector o = CrescentFx.origin(new Vector(10, 70, 10), 0f, 1.3, 0.625);
        assertEquals(10, o.getX(), EPS);
        assertEquals(69.375, o.getY(), EPS);
        assertEquals(8.7, o.getZ(), EPS);
        // yaw 90 = facing -X: it stands towards +X
        Vector w = CrescentFx.origin(new Vector(0, 0, 0), 90f, 2, 0);
        assertEquals(2, w.getX(), EPS);
        assertEquals(0, w.getZ(), EPS);
    }

    @Test
    void bedrockAndJavaRibbonsAreTheSameSize() {
        // the normal slash is 2.6 blocks out (Eclipse 4.4) on both platforms; scaled together
        for (double size : new double[]{0.3, 0.5, 1.0}) {
            assertEquals(CrescentFx.bedrockRadius(false, size), CrescentFx.javaRadius(false, size), 1e-6);
            assertEquals(CrescentFx.bedrockRadius(true, size), CrescentFx.javaRadius(true, size), 1e-6);
        }
        assertEquals(1.3, CrescentFx.bedrockRadius(false, 0.5), EPS);
        assertEquals(0.625, CrescentFx.bedrockHeight(false, 0.5), EPS);
    }
}
