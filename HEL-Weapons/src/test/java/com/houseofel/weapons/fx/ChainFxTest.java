package com.houseofel.weapons.fx;

import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ChainFxTest {
    @Test
    void theLinkModelIsLaidAlongTheSegment() {
        Vector dir = new Vector(1, 1, 0).normalize();
        Transformation t = ChainFx.along(dir, 1.5);
        Vector3f up = t.getLeftRotation().transform(new Vector3f(0, 1, 0));   // the model's length axis
        assertEquals(dir.getX(), up.x, 1e-5);
        assertEquals(dir.getY(), up.y, 1e-5);
        assertEquals(dir.getZ(), up.z, 1e-5);
        assertEquals(0.75f, t.getScale().y, 1e-6);   // 32 px model = 2 blocks: 1.5 blocks -> 0.75
    }
}
