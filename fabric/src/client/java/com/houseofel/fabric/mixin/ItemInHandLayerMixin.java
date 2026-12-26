package com.houseofel.fabric.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.houseofel.fabric.weapons.Grip;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Two-handed scythe hold for Better Combat's animations (Kyle 2026-11-04: the shaft must run between both hands).
 * Measures where the game itself puts the right and left fists (the parent model's translateToHand plus vanilla's hand
 * offset, i.e. wherever PAL/BC/EMF left the arms this frame), then replaces the scythe's pose just before it is drawn:
 * lower grip in the right fist, shaft aimed through the left fist (Grip.aimPose).
 */
@Mixin(value = ItemInHandLayer.class, priority = 2000)
public abstract class ItemInHandLayerMixin {
    @Unique private Matrix4f houseofel$right;
    @Unique private Matrix4f houseofel$left;
    @Unique private Matrix4f houseofel$back;
    @Unique private Matrix4f houseofel$model;

    /** ducky's leek V2 is drawn part by part instead of as an item. */
    @Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
    private void houseofel$leek(ArmedEntityRenderState state, ItemStackRenderState item, ItemStack stack, HumanoidArm arm,
                                PoseStack poseStack, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        if (state instanceof AvatarRenderState a && ((RenderLayer<?, ?>) (Object) this).getParentModel() instanceof PlayerModel model
                && com.houseofel.fabric.weapons.LeekV2.outside(a, stack, arm, model, poseStack, collector, light)) ci.cancel();
    }

    @Inject(method = "submitArmWithItem", at = @At("HEAD"))
    private void houseofel$measure(ArmedEntityRenderState state, ItemStackRenderState item, ItemStack stack, HumanoidArm arm,
                                PoseStack poseStack, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        houseofel$right = houseofel$left = houseofel$back = houseofel$model = null;
        if (arm != HumanoidArm.RIGHT || !(state instanceof AvatarRenderState a)) return;
        if (com.houseofel.fabric.weapons.HadalAnim.places(a) || com.houseofel.fabric.weapons.HadalAnim.hangs(a)
                || com.houseofel.fabric.weapons.NaraAnim.places(a) || com.houseofel.fabric.weapons.WindAnim.places(a)) {
            houseofel$model = new Matrix4f(poseStack.last().pose());
            return;
        }
        if (Grip.onBack(a.id) && ((RenderLayer<?, ?>) (Object) this).getParentModel() instanceof PlayerModel pm) {
            PoseStack tmp = new PoseStack();
            tmp.last().set(poseStack.last());
            pm.body.translateAndRotate(tmp);
            houseofel$back = new Matrix4f(tmp.last().pose());
            return;
        }
        if (!Grip.aiming(a.id)) return;
        houseofel$right = houseofel$fist(state, HumanoidArm.RIGHT, poseStack);
        houseofel$left = houseofel$fist(state, HumanoidArm.LEFT, poseStack);
    }

    @Unique
    @SuppressWarnings({"unchecked", "rawtypes"})
    private Matrix4f houseofel$fist(ArmedEntityRenderState state, HumanoidArm arm, PoseStack base) {
        PoseStack tmp = new PoseStack();
        tmp.last().set(base.last());
        ((ArmedModel) ((RenderLayer) (Object) this).getParentModel()).translateToHand(state, arm, tmp);
        tmp.rotate(Axis.XP.rotationDegrees(-90.0F));         // vanilla submitArmWithItem's hold, adult offsets
        tmp.rotate(Axis.YP.rotationDegrees(180.0F));
        tmp.translate((arm == HumanoidArm.LEFT ? -1 : 1) / 16.0F, 2 / 16.0F, -10 / 16.0F);
        return new Matrix4f(tmp.last().pose());
    }

    @Inject(method = "submitArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"))
    private void houseofel$place(ArmedEntityRenderState state, ItemStackRenderState item, ItemStack stack, HumanoidArm arm,
                              PoseStack poseStack, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        if (state instanceof AvatarRenderState b && com.houseofel.fabric.base.BaseLayer.bow(b, arm) instanceof Matrix4f bow) {
            poseStack.mulPose(bow);
        }
        if (houseofel$model != null && arm == HumanoidArm.RIGHT && state instanceof AvatarRenderState a
                && ((RenderLayer<?, ?>) (Object) this).getParentModel() instanceof PlayerModel pm) {
            if (com.houseofel.fabric.weapons.NaraAnim.places(a)) com.houseofel.fabric.weapons.NaraAnim.placeStaff(a, item, poseStack.last(), houseofel$model, pm.rightArm);
            else if (com.houseofel.fabric.weapons.WindAnim.places(a)) com.houseofel.fabric.weapons.WindAnim.placeStaff(a, item, poseStack.last(), houseofel$model, pm.rightArm);
            else if (com.houseofel.fabric.weapons.HadalAnim.hangs(a)) com.houseofel.fabric.weapons.HadalAnim.hangChain(a, poseStack.last(), houseofel$model, pm.rightArm, pm.body);
            else com.houseofel.fabric.weapons.HadalAnim.placeAnchor(a, poseStack.last(), houseofel$model, pm.rightArm);
            houseofel$model = null;
            return;
        }
        if (houseofel$back != null) Grip.backPose(poseStack.last(), houseofel$back);
        else if (houseofel$right != null && houseofel$left != null && state instanceof AvatarRenderState a)
            Grip.aimPose(poseStack.last(), houseofel$right, houseofel$left, Grip.phase(a.id));
        houseofel$right = houseofel$left = houseofel$back = null;
        if (arm == HumanoidArm.RIGHT && state instanceof AvatarRenderState h) {
            float tilt = com.houseofel.fabric.weapons.HadalHold.extraTilt(h);
            if (tilt != 0) poseStack.rotateDegrees(Axis.XP, tilt);
        }
        if (arm == HumanoidArm.RIGHT && state instanceof AvatarRenderState a
                && com.houseofel.fabric.weapons.WeaponModels.isEclipse(stack.get(net.minecraft.core.component.DataComponents.ITEM_MODEL))) {
            com.houseofel.fabric.weapons.Aura.render(a.id, poseStack.last(), collector, light);
        }
    }
}
