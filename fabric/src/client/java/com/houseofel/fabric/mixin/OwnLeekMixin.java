package com.houseofel.fabric.mixin;

import com.houseofel.fabric.weapons.LeekV2;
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

/** ducky's leek V2 and Quaver in front of his own eye ({@link LeekV2#own}). */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class OwnLeekMixin {
    @Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
    private void houseofel$leek(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands, float partialTick, float xRot, InteractionHand hand,
                                float attack, ItemStack item, float lowered, PoseStack poseStack, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        if (!hands.isScoping && player.avatarRenderState != null && LeekV2.own(player.avatarRenderState.id, item, hand, lowered, poseStack, collector, light)) ci.cancel();
    }
}
