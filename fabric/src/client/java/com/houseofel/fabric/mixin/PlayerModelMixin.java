package com.houseofel.fabric.mixin;

import com.houseofel.fabric.weapons.HadalHold;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The Hadal Knell's heavy arms (HadalHold). */
@Mixin(PlayerModel.class)
public abstract class PlayerModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("HEAD"))
    private void houseofel$hadalCalm(AvatarRenderState state, CallbackInfo ci) {
        HadalHold.calm(state);
    }

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
    private void houseofel$hadal(AvatarRenderState state, CallbackInfo ci) {
        HadalHold.poseArms(state, (HumanoidModel<?>) (Object) this);
    }
}
