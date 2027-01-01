package com.houseofel.fabric.mixin;

import com.houseofel.fabric.weapons.HadalFirst;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The last links of the Hadal Knell's chain, which he sees going into his own fist instead ({@link HadalFirst#hides}). */
@Mixin(EntityRenderDispatcher.class)
public abstract class OwnChainMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void houseofel$inHand(Entity entity, Frustum frustum, double x, double y, double z, float partial, CallbackInfoReturnable<Boolean> cir) {
        if (HadalFirst.hides(entity)) cir.setReturnValue(false);
    }
}
