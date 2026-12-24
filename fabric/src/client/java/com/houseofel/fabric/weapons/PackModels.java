package com.houseofel.fabric.weapons;

import com.zigythebird.playeranim.accessors.IAnimatedAvatar;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;

import java.util.function.Function;

/**
 * Entity Model Features stops a resource pack's player animation while one of our clips plays. Fresh Animations' player
 * pack has its own cape and elytra, which only stand right while that animation runs: the cape jumped to the front and the
 * elytra became one wing (2026-12-24). So the game's own models are used as long as a clip plays.
 * By reflection: that mod is optional.
 */
final class PackModels {
    private PackModels() {
    }

    static void init() {
        if (!FabricLoader.getInstance().isModLoaded("entity_model_features")) return;
        try {
            Function<Object, Boolean> clipPlays = e -> e instanceof IAnimatedAvatar a
                    && a.playerAnimLib$getAnimManager() != null && a.playerAnimLib$getAnimManager().isActive();
            Class.forName("traben.entity_model_features.EMFAnimationApi").getMethod("registerVanillaModelCondition", Function.class)
                    .invoke(null, clipPlays);
        } catch (ReflectiveOperationException | LinkageError e) {
            LoggerFactory.getLogger("HouseOfEL").warn("Entity Model Features changed: player packs may misplace cape and elytra during weapon clips", e);
        }
    }
}
