package com.houseofel.fabric.mixin;

import com.houseofel.fabric.weapons.ChopCamera;
import net.minecraft.client.Camera;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * ducky's Chop camera (Kyle 2026-12-14: "twice as farther ... then while channeling it should be moving farther out so
 * that we can see the growth"): while ChopCamera is on, the third-person distance vanilla asks for is multiplied.
 * getMaxZoom still pulls the camera in for walls (it ray-casts from the player out to the distance it is given).
 */
@Mixin(Camera.class)
public abstract class CameraDistanceMixin {
    @Shadow
    protected abstract void move(float forwards, float up, float right);

    @Shadow
    @Final
    private Quaternionf rotation;
    @Shadow
    @Final
    private Vector3f forwards, up, left;

    /** Heavy impacts (Thump): the view itself jolts, in first and third person. */
    @Inject(method = "alignWithEntity", at = @At("TAIL"))
    private void houseofel$thump(float partialTick, CallbackInfo ci) {
        float[] k = com.houseofel.fabric.weapons.HadalFirst.kick();      // the Hadal Knell in his own hands knocks his view about, not his aim
        if (k != null) {
            rotation.rotateX((float) Math.toRadians(k[0])).rotateZ((float) Math.toRadians(k[1]));
            rotation.transform(forwards.set(0, 0, -1));
            rotation.transform(up.set(0, 1, 0));
            rotation.transform(left.set(-1, 0, 0));
        }
        float[] o = com.houseofel.fabric.weapons.Thump.offset();
        if (o != null) move(0, o[0], o[1]);
    }

    @ModifyVariable(method = "getMaxZoom", at = @At("HEAD"), argsOnly = true)
    private float houseofel$chopDistance(float distance) {
        return distance * ChopCamera.distanceFactor();
    }
}
