package com.houseofel.fabric.mixin;

import com.houseofel.fabric.weapons.Grip;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Scythe worn on the back (relaxed, Better Combat mode): the right hand counts as empty, so the arm hangs and swings. */
@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererMixin {

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
            at = @At("TAIL"), remap = false)
    private void houseofel$freeHand(Avatar avatar, AvatarRenderState state, float partialTick, CallbackInfo ci) {
        if (Grip.onBack(state.id)) state.rightArmPose = HumanoidModel.ArmPose.EMPTY;
        if (com.houseofel.fabric.weapons.ScytheV2.upright(state.id) || com.houseofel.fabric.weapons.HadalAnim.upright(state.id)
                || com.houseofel.fabric.weapons.NaraAnim.upright(state.id) || com.houseofel.fabric.weapons.LeekV2.upright(state.id)) state.isCrouching = false;
    }
}
