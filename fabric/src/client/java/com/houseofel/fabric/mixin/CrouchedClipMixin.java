package com.houseofel.fabric.mixin;

import com.houseofel.fabric.weapons.WeaponClient;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Sneaking with one of our body clips (Kyle 2026-12-19: legs bent, upper body bolt upright). The clips place the body and
 * arms as if she stood, over vanilla's crouch, while legs and head do crouch: so what the clip placed is bent over the
 * same way vanilla does it. After Player Animation Library (priority 2001).
 */
@Mixin(value = PlayerModel.class, priority = 3000)
public abstract class CrouchedClipMixin {
    /** Vanilla's crouch: the neck 3.2 px lower, the body 0.5 rad forward. */
    @Unique private static final float DOWN = 3.2f, BEND = 0.5f;

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("RETURN"))
    private void houseofel$crouch(AvatarRenderState state, CallbackInfo ci) {
        com.houseofel.fabric.weapons.ScytheV2.look(state, ((PlayerModel) (Object) this).head);
        boolean leek = com.houseofel.fabric.weapons.LeekV2.poses(state.id);
        com.houseofel.fabric.weapons.LeekV2.look(state, ((PlayerModel) (Object) this).head);
        if (!state.isCrouching || !leek && !WeaponClient.posesArms(state.id)) return;
        PlayerModel m = (PlayerModel) (Object) this;
        houseofel$bend(m.rightArm);
        houseofel$bend(m.leftArm);
        if (leek || WeaponClient.posesBody(state.id)) houseofel$bend(m.body);
        if (leek || com.houseofel.fabric.weapons.ScytheV2.places(state.id)) {   // the head goes down with the neck but keeps looking where it looks
            float x = m.head.xRot, y = m.head.yRot, z = m.head.zRot;
            houseofel$bend(m.head);
            m.head.y++;                                                  // vanilla: 4.2 px
            m.head.xRot = x;
            m.head.yRot = y;
            m.head.zRot = z;
        }
        if (WeaponClient.hadalPosing(state.id)) {            // these place the head too, and some of them the legs
            Vector3f neck = new Vector3f(m.head.x, m.head.y, m.head.z).rotateX(BEND);
            m.head.x = neck.x;
            m.head.y = neck.y + DOWN + 1;
            m.head.z = neck.z;
            if (WeaponClient.hadalPosesLegs(state.id)) {
                m.rightLeg.z += 4;
                m.leftLeg.z += 4;
            }
        }
    }

    @Unique
    private static void houseofel$bend(ModelPart p) {
        Vector3f at = new Vector3f(p.x, p.y, p.z).rotateX(BEND);
        p.x = at.x;
        p.y = at.y + DOWN;
        p.z = at.z;
        Vector3f a = new Quaternionf().rotationX(BEND).mul(new Quaternionf().rotationZYX(p.zRot, p.yRot, p.xRot)).getEulerAnglesZYX(new Vector3f());
        p.xRot = a.x;
        p.yRot = a.y;
        p.zRot = a.z;
    }
}
