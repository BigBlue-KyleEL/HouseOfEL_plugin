package com.houseofel.fabric.mixin;

import com.houseofel.fabric.weapons.FxGlow;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Faces of our weapon effects (full light, shaded as if pointing up) are not shaded at all: {@link FxGlow}. */
@Mixin(BakedQuad.MaterialInfo.class)
public abstract class GlowingFaceMixin {
    /** Narashi's: all of hers are made to be seen through. */
    @Unique
    private static boolean houseofel$bubble(String sprite) {
        return sprite.startsWith("item/fx/nara") || sprite.startsWith("item/fx/kyuti_soft") || sprite.startsWith("item/maw/ride_");
    }

    @ModifyReturnValue(method = "of", at = @At("RETURN"))
    private static BakedQuad.MaterialInfo houseofel$glow(BakedQuad.MaterialInfo m) {
        if (m.lightEmission() != 15 || m.shadeDirectionOverride() != Direction.UP
                || !m.sprite().contents().name().getNamespace().equals("hel_weapons")) return m;
        boolean soft = m.layer() == ChunkSectionLayer.TRANSLUCENT && houseofel$bubble(m.sprite().contents().name().getPath());
        return new BakedQuad.MaterialInfo(m.sprite(), m.layer(), soft ? FxGlow.soft(m.sprite().atlasLocation()) : FxGlow.type(m.sprite().atlasLocation()), m.itemGlintRenderType(),
                m.itemGlintSpecialRenderType(), m.tintIndex(), m.shadeDirectionOverride(), m.lightEmission());
    }
}
