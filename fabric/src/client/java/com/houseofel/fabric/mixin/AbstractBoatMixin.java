package com.houseofel.fabric.mixin;

import com.houseofel.fabric.base.BoatOars;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The oars glide to rest with his hands on them ({@link BoatOars}). */
@Mixin(AbstractBoat.class)
public abstract class AbstractBoatMixin {
    @Inject(method = "getRowingTime", at = @At("RETURN"), cancellable = true)
    private void houseofel$glide(int side, float partial, CallbackInfoReturnable<Float> cir) {
        float t = BoatOars.time((AbstractBoat) (Object) this, side, partial);
        if (!Float.isNaN(t)) cir.setReturnValue(t);
    }
}
