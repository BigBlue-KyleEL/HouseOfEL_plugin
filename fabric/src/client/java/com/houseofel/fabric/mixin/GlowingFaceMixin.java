package com.houseofel.fabric.mixin;

import com.houseofel.fabric.weapons.FxGlow;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Faces of our weapon effects (full light, shaded as if pointing up) are not shaded at all: {@link FxGlow}. */
@Mixin(BakedQuad.MaterialInfo.class)
public abstract class GlowingFaceMixin {
    @ModifyReturnValue(method = "of", at = @At("RETURN"))
    private static BakedQuad.MaterialInfo houseofel$glow(BakedQuad.MaterialInfo m) {
        if (m.lightEmission() != 15 || m.shadeDirectionOverride() != Direction.UP
                || !m.sprite().contents().name().getNamespace().equals("hel_weapons")) return m;
        return new BakedQuad.MaterialInfo(m.sprite(), m.layer(), FxGlow.type(m.sprite().atlasLocation()), m.itemGlintRenderType(),
                m.itemGlintSpecialRenderType(), m.tintIndex(), m.shadeDirectionOverride(), m.lightEmission());
    }
}
