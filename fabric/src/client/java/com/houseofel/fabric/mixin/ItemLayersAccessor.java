package com.houseofel.fabric.mixin;

import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The pieces of an item that is made of several models: Narashi's staff moves each of them. */
@Mixin(ItemStackRenderState.class)
public interface ItemLayersAccessor {
    @Accessor("layers")
    ItemStackRenderState.LayerRenderState[] houseofel$layers();

    @Accessor("activeLayerCount")
    int houseofel$count();
}
