package com.houseofel.fabric.mixin;

import com.houseofel.fabric.weapons.HadalInput;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hadal Knell: one click = one swing = one hit, also on blocks (HadalInput). Other items are untouched. */
@Mixin(Minecraft.class)
public abstract class MinecraftAttackMixin {
    @Inject(method = "startAttack", at = @At("RETURN"))
    private void houseofel$hadalClick(CallbackInfoReturnable<Boolean> cir) {
        HadalInput.blockClick((Minecraft) (Object) this);
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void houseofel$hadalHold(boolean down, CallbackInfo ci) {
        if (HadalInput.noDigging((Minecraft) (Object) this, down)) ci.cancel();
    }
}
