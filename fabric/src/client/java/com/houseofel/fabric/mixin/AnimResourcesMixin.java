package com.houseofel.fabric.mixin;

import com.houseofel.fabric.base.BaseMovement;
import com.zigythebird.playeranim.animation.PlayerAnimResources;
import com.zigythebird.playeranimcore.animation.Animation;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

/** Player Animation Library has loaded its clips: ours get their knees (ClipLegs). */
@Mixin(value = PlayerAnimResources.class, remap = false)
public abstract class AnimResourcesMixin {
    @Shadow @Final private static Map<Identifier, Animation> ANIMATIONS;

    @Inject(method = "onResourceManagerReload", at = @At("RETURN"))
    private void houseofel$knees(ResourceManager manager, CallbackInfo ci) {
        BaseMovement.loaded(ANIMATIONS);
    }
}
