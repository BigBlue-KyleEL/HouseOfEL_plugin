package com.houseofel.fabric.mixin.knees;

import com.houseofel.fabric.base.BentShape;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.zigythebird.bendable_cuboids.api.BendableCube;
import com.zigythebird.bendable_cuboids.impl.BendUtil;
import com.zigythebird.bendable_cuboids.impl.BendableCuboid;
import com.zigythebird.bendable_cuboids.impl.FixedHalf;
import com.zigythebird.bendable_cuboids.impl.Quad;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/** Bendable Cuboids works every bent limb out anew for each player and frame; here each bend only once ({@link BentShape}). */
@Mixin(value = BendableCuboid.class, remap = false)
public abstract class KneesMixin {
    @Shadow @Final private Quad[] sides;
    @Shadow protected float bend;
    @Shadow private FixedHalf fixedHalf;
    @Shadow private boolean useSodiumRendering;

    @Shadow public abstract void iteratePositions(Function<Vector3f, Vector3f> function);

    @Unique private final Map<Integer, float[]> houseofel$shapes = new HashMap<>();
    /** What the corners in the cuboid itself are bent to. */
    @Unique private float houseofel$placed;

    @Inject(method = "applyBend", at = @At("HEAD"), cancellable = true)
    private void houseofel$later(float value, CallbackInfo ci) {
        bend = BentShape.step(value);
        ci.cancel();
    }

    @Inject(method = "compile", at = @At("HEAD"), cancellable = true)
    private void houseofel$draw(PoseStack.Pose pose, VertexConsumer to, int light, int overlay, int color, CallbackInfo ci) {
        if (sides == null || useSodiumRendering && bend == 0) return;
        int step = BentShape.index(bend);
        float[] shape = houseofel$shapes.get(step);
        if (shape == null) {
            if (houseofel$placed != bend) {
                BendableCube self = (BendableCube) this;
                iteratePositions(BendUtil.getBend(self, bend, true));
                fixedHalf = BendUtil.getFixedHalf(self, bend);
                houseofel$placed = bend;
            }
            BentShape b = new BentShape();
            PoseStack.Pose still = new PoseStack().last();
            for (Quad q : sides) q.render(still, b, 0, 0, -1, fixedHalf);
            houseofel$shapes.put(step, shape = b.done());
            BentShape.kept(() -> houseofel$shapes.remove(step));
        }
        BentShape.draw(shape, pose, to, light, overlay, color);
        ci.cancel();
    }
}
