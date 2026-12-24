package com.houseofel.fabric.weapons;

import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Weapon effects drawn as item models shine by themselves. The game shades every item face by the way it points, whatever
 * the model says, which leaves half a slash grey: faces of ours that ask for full brightness are drawn without shading.
 * Works with Sodium too (it draws with the same render type).
 */
public final class FxGlow {
    private static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.ENTITY_EMISSIVE_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath("houseofel", "pipeline/fx_glow"))
            .withShaderDefine("ALPHA_CUTOUT", 0.1F).withShaderDefine("NO_OVERLAY").withShaderDefine("NO_CARDINAL_LIGHTING")
            .withColorTargetState(ColorTargetState.DEFAULT).withCull(false).build();
    private static final Map<Identifier, RenderType> TYPES = new ConcurrentHashMap<>();

    static {
        if (FabricLoader.getInstance().isModLoaded("iris")) {
            try {                                             // by reflection: Iris is not needed to build or run this mod
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi"), program = Class.forName("net.irisshaders.iris.api.v0.IrisProgram");
                api.getMethod("assignPipeline", RenderPipeline.class, program)
                        .invoke(api.getMethod("getInstance").invoke(null), PIPELINE, program.getField("ENTITIES").get(null));   // not EMISSIVE_ENTITIES: that one adds its colour to what is behind, black turns see-through
            } catch (ReflectiveOperationException | LinkageError e) {
                org.slf4j.LoggerFactory.getLogger("houseofel").warn("Iris: weapon effects may look wrong with a shader pack on", e);
            }
        }
    }

    private FxGlow() {
    }

    public static RenderType type(Identifier atlas) {
        return TYPES.computeIfAbsent(atlas, a -> RenderType.create("houseofel_fx_glow",
                RenderSetup.builder(PIPELINE).withTexture("Sampler0", a).createRenderSetup()));
    }
}
