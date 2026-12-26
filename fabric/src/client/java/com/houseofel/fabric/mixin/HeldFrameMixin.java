package com.houseofel.fabric.mixin;

import com.houseofel.fabric.weapons.ScytheV2;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Your own scythe while one of miriyoku's skills runs ({@link ScytheV2#hand}); Narashi's staff in pieces (NaraAnim), KyutiCorgi's too (WindAnim). */
@Mixin(ArmedEntityRenderState.class)
public abstract class HeldFrameMixin {
    @Inject(method = "extractArmedEntityRenderState", at = @At("TAIL"))
    private static void houseofel$hand(LivingEntity entity, ArmedEntityRenderState state, ItemModelResolver models, float partialTick, CallbackInfo ci) {
        ScytheV2.hand(entity, state, models);
        com.houseofel.fabric.weapons.NaraAnim.hand(entity, state, models);
        com.houseofel.fabric.weapons.WindAnim.hand(entity, state, models);
    }
}
