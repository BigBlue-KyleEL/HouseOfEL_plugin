package com.houseofel.fabric.weapons;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;

/** Entry point for mixins (EclipseAura is package-private). */
public final class Aura {
    private Aura() { }

    public static void render(int entityId, PoseStack.Pose itemPose, SubmitNodeCollector collector, int light) {
        EclipseAura.render(entityId, itemPose, collector, light);
    }
}
