package com.houseofel.fabric.weapons;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;

/**
 * Kyle's Hadal Knell in third person (Kyle 2026-12-14: as big as the character, "dragged along the sides. Because it's
 * heavy"): his arm trails behind holding the ring and doesn't swing as he walks, so the anchor stays put on the ground;
 * a left click heaves it back over his head with both hands and crashes it down in front. Angles in degrees, about his
 * left-right axis: arm 0 = hanging, 90 = straight ahead, 180 = overhead; ring = where the ring points from the crown,
 * 0 = ahead, so the crown trails behind. The resource pack's item model expects the plain vanilla arm (18 ahead) and
 * turns the anchor by MODEL_TILT; without this mod that alone is the dragged pose.
 * Since 0.4.2 the server plays the bash as a clip ({@link WeaponClient#hadalPosing}); the heave below is for older servers.
 */
public final class HadalHold {
    private static final Identifier ANCHOR = Identifier.fromNamespaceAndPath("hel_weapons", "hadal_knell");
    private static final Identifier CHAIN = Identifier.fromNamespaceAndPath("hel_weapons", "hadal_chain");
    private static final float MODEL_TILT = -22f;         // make_anchor3d.DISPLAY["anchor"] third person rotation x
    private static final float DRAG_ARM = -14f, DRAG_RING = -8f;

    private HadalHold() {
    }

    public static boolean holds(AvatarRenderState s) {
        return has(s, ANCHOR);
    }

    /** Only the end of the chain: the anchor is out. */
    static boolean holdsChain(AvatarRenderState s) {
        return has(s, CHAIN);
    }

    private static boolean has(AvatarRenderState s, Identifier model) {
        return s.mainArm == HumanoidArm.RIGHT && s.rightHandItemStack != null && !s.rightHandItemStack.isEmpty()
                && model.equals(s.rightHandItemStack.get(DataComponents.ITEM_MODEL));
    }

    private static boolean heaving(AvatarRenderState s) {
        return s.rightArmPose == HumanoidModel.ArmPose.THROW_TRIDENT;
    }

    /**
     * Before vanilla poses him. On a server that plays the bash as a clip, the click itself moves nothing: the clip
     * arrives one ping later, starts from the carry pose, and an interrupted one falls back into it, not into the middle
     * of the old heave.
     */
    public static void calm(AvatarRenderState s) {
        if (s.swingAnimation > 0 && !s.isVisuallySwimming && !s.isFallFlying && WeaponClient.hadalServer() && holds(s)) s.swingAnimation = 0;
    }

    /** {arm, ring} now. */
    private static float[] pose(AvatarRenderState s) {
        float f = s.swingAnimation;                        // 0..1 over the slow swing (26 ticks)
        if (f <= 0) return new float[]{DRAG_ARM, DRAG_RING + 1.5f * (float) Math.sin(s.walkAnimationPos * 0.9f) * Math.min(1, s.walkAnimationSpeed)};
        if (f < 0.22f) {                                   // heave it up behind him
            float k = ease(f / 0.22f);
            return new float[]{lerp(k, DRAG_ARM, 165), lerp(k, DRAG_RING, -62)};
        }
        if (f < 0.35f) {                                   // and down: the server's hit lands at 0.35
            float k = (f - 0.22f) / 0.13f;
            k *= k;
            return new float[]{lerp(k, 165, 55), lerp(k, -62, -212)};
        }
        if (f < 0.58f) return new float[]{55, -212};       // it stays down a moment
        float k = ease((f - 0.58f) / 0.42f);               // dragged back past his side
        return new float[]{lerp(k, 55, DRAG_ARM) + 35 * (float) Math.sin(Math.PI * k), lerp(k, -212, DRAG_RING - 360)};
    }

    /** After vanilla posed the arms. */
    public static void poseArms(AvatarRenderState s, HumanoidModel<?> m) {
        if (!holds(s) || WeaponClient.hadalPosing(s.id)) return;
        if (heaving(s)) {                                  // both hands under it
            m.leftArm.xRot = m.rightArm.xRot + 0.25f;
            m.leftArm.yRot = 0.35f;
            m.leftArm.zRot = 0;
            return;
        }
        if (s.rightArmPose != HumanoidModel.ArmPose.ITEM || s.isVisuallySwimming || s.isFallFlying) return;
        float arm = (float) Math.toRadians(-pose(s)[0]);
        m.rightArm.xRot = arm;
        m.rightArm.zRot = 0.06f;
        m.rightArm.yRot = 0;
        if (s.swingAnimation > 0 && s.swingAnimation < 0.6f) {
            m.leftArm.xRot = arm;
            m.leftArm.yRot = 0.45f;
            m.leftArm.zRot = 0;
            m.rightArm.yRot = -0.25f;
        }
    }

    /** Extra turn (degrees, about his left-right axis) that puts the anchor where {@link #pose} wants it; 0 = none. */
    public static float extraTilt(AvatarRenderState s) {
        if (!holds(s) || heaving(s) || s.rightArmPose != HumanoidModel.ArmPose.ITEM || s.isVisuallySwimming || s.isFallFlying
                || WeaponClient.hadalPosing(s.id)) return 0;
        float[] p = pose(s);
        return p[1] - p[0] - MODEL_TILT;
    }

    private static float ease(float k) {
        return 1 - (1 - k) * (1 - k);
    }

    private static float lerp(float k, float a, float b) {
        return a + (b - a) * k;
    }
}
