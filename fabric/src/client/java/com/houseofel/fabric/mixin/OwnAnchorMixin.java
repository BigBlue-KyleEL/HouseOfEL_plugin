package com.houseofel.fabric.mixin;

import com.houseofel.fabric.weapons.HadalFirst;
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

/** Kyle's Hadal Knell in front of his own eye, with both his arms ({@link HadalFirst}). */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class OwnAnchorMixin {
    @Inject(method = "submitHandsWithItems", at = @At("HEAD"))
    private void houseofel$begin(float partialTick, PoseStack poseStack, SubmitNodeCollector collector, PlayerRenderState player,
                                 FirstPersonHandsAndItemsRenderState hands, CallbackInfo ci) {
        HadalFirst.begin(poseStack);
    }

    @Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
    private void houseofel$anchor(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands, float partialTick, float xRot, InteractionHand hand,
                                  float attack, ItemStack item, float lowered, PoseStack poseStack, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        if (HadalFirst.hand(player, hands, hand, item, partialTick, poseStack, collector, light)) ci.cancel();
    }
}
