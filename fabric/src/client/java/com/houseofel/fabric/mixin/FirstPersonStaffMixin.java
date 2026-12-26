package com.houseofel.fabric.mixin;

import com.houseofel.fabric.weapons.NaraAnim;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Narashi's staff and KyutiCorgi's in her own view move with her clips ({@link NaraAnim#first}) instead of the game's swing. */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class FirstPersonStaffMixin {
    @Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
    private void houseofel$staff(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands, float partialTick, float xRot, InteractionHand hand,
                                 float swing, ItemStack stack, float low, PoseStack poseStack, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        if (hand == InteractionHand.MAIN_HAND && !hands.isScoping && (NaraAnim.first(stack, partialTick, poseStack, collector, light)
                || com.houseofel.fabric.weapons.WindAnim.first(stack, partialTick, poseStack, collector, light))) ci.cancel();
    }
}
