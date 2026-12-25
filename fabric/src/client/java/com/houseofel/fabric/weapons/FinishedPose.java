package com.houseofel.fabric.weapons;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** The last pose our mod finished for each player, to recognise it when another mod hands it back. */
public final class FinishedPose {
    private static final Map<Integer, float[]> LAST = new HashMap<>();

    private FinishedPose() {
    }

    public static boolean is(int entityId, HumanoidModel<?> m) {
        float[] last = LAST.get(entityId);
        return last != null && Arrays.equals(last, of(m));
    }

    public static void keep(int entityId, HumanoidModel<?> m) {
        LAST.put(entityId, of(m));
    }

    static void clear() {
        LAST.clear();
    }

    private static float[] of(HumanoidModel<?> m) {
        ModelPart[] parts = {m.head, m.body, m.rightArm, m.leftArm};
        float[] v = new float[parts.length * 6];
        int i = 0;
        for (ModelPart p : parts) {
            for (float f : new float[]{p.x, p.y, p.z, p.xRot, p.yRot, p.zRot}) v[i++] = f;
        }
        return v;
    }
}
