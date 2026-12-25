package com.houseofel.fabric.weapons;

import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/**
 * The see-through hologram around ducky's leek: blended, at full light, writing depth. Its faces are handed over nearest
 * first ({@link LeekDraw}) and never sorted again, so each pixel shows the nearest one only.
 */
final class LeekGlow {
    private static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.ENTITY_EMISSIVE_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath("houseofel", "pipeline/leek_hologram"))
            .withShaderDefine("NO_OVERLAY").withShaderDefine("NO_CARDINAL_LIGHTING")
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT)).withCull(false).build();
    static final RenderType HOLOGRAM = RenderType.create("houseofel_leek_hologram", RenderSetup.builder(PIPELINE)
            .setOitPipelines(RenderPipelines.OIT_ENTITY_EMISSIVE)
            .withTexture("Sampler0", Identifier.fromNamespaceAndPath("houseofel", "textures/leek_v2/holo.png")).createRenderSetup());

    static {
        if (FabricLoader.getInstance().isModLoaded("iris")) {
            try {                                             // by reflection, as in FxGlow
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi"), program = Class.forName("net.irisshaders.iris.api.v0.IrisProgram");
                Object entities;
                try {
                    entities = program.getField("ENTITIES_TRANSLUCENT").get(null);
                } catch (NoSuchFieldException e) {
                    entities = program.getField("ENTITIES").get(null);
                }
                api.getMethod("assignPipeline", RenderPipeline.class, program).invoke(api.getMethod("getInstance").invoke(null), PIPELINE, entities);
            } catch (ReflectiveOperationException | LinkageError e) {
                org.slf4j.LoggerFactory.getLogger("houseofel").warn("Iris: the leek's hologram may look wrong with a shader pack on", e);
            }
        }
    }

    private LeekGlow() {
    }
}
