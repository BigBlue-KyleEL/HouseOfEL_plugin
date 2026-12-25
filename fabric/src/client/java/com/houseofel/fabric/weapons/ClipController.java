package com.houseofel.fabric.weapons;

import com.houseofel.fabric.base.BaseLayer;
import com.houseofel.fabric.base.BaseMovement;
import com.houseofel.fabric.base.BaseTables;
import com.houseofel.fabric.base.BaseTables.Gait;
import com.houseofel.fabric.base.ClipLegs;
import com.zigythebird.playeranim.animation.PlayerAnimationController;
import com.zigythebird.playeranimcore.animation.Animation;
import com.zigythebird.playeranimcore.animation.AnimationData;
import com.zigythebird.playeranimcore.animation.RawAnimation;
import com.zigythebird.playeranimcore.animation.layered.modifier.AbstractFadeModifier;
import com.zigythebird.playeranimcore.bones.PlayerAnimBone;
import com.zigythebird.playeranimcore.easing.EasingType;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Avatar;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Plays weapon clips on top of the base movement (0.5.0). The clips stay as they are; what changes is where they sit:
 * <ul>
 *   <li>a clip without legs rides on our moving hips and bends over with our sneak, one that only has arms rides on our torso;</li>
 *   <li>a walking or running clip ({@link Gait}) runs in step with our legs, by the smoothed clock of the stride;</li>
 *   <li>{@link #fadeOut} lets go over a few ticks instead of at once.</li>
 * </ul>
 * With the base movement switched off it is the library's own controller and nothing more.
 */
public class ClipController extends PlayerAnimationController {
    private static final double HIP = 12, NECK = 24;

    /** What a clip poses, and so what it sits on. */
    private record Clip(boolean torso, boolean head, boolean legs, Gait gait, boolean looks) {
    }

    /** Where the upper body goes: turn it about {@code from}, then put that point at {@code to}. His space, pixels. */
    private record Seat(Quaternionf turn, Vector3f from, Vector3f to) {
        Vector3f move(Vector3f p) {
            return turn.transform(p.sub(from)).add(to);
        }
    }

    private Clip clip, before;
    private float age, fade, out = -1, outLength, left, partial;
    private boolean changing;
    private Vector3f waistBefore = new Vector3f(0, (float) HIP, 0);

    public ClipController(Avatar avatar, AnimationStateHandler handler) {
        super(avatar, handler);
    }

    private BaseLayer base() {
        return BaseLayer.on(avatar);
    }

    // ---- starting and stopping

    /** Into this clip over {@code ticks}. */
    boolean fadeTo(Identifier id, int ticks) {
        Animation a = BaseMovement.clip(id);
        if (!isActive()) clip = null;                        // a played out clip holds him no more: he comes from our own pose
        if (a != null) waistBefore = waist();
        if (a == null || !replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(ticks, EasingType.EASE_IN_OUT_SINE), id, true)) return false;
        started(id, a, ticks);
        return true;
    }

    /** ... from the tick it has reached already. */
    boolean fadeTo(Identifier id, int ticks, float at) {
        if (!fadeTo(id, ticks)) return false;
        if (at >= 1) triggerAnimation(id, at);               // the fade starts it at 0
        return true;
    }

    @Override
    public boolean triggerAnimation(Identifier id) {
        if (!super.triggerAnimation(id)) return false;
        started(id, BaseMovement.clip(id), 0);
        return true;
    }

    private void started(Identifier id, Animation a, int ticks) {
        before = ticks > 0 ? clip : null;
        String[] key = ClipLegs.key(id.getPath());
        Gait g = key == null || !BaseMovement.on() ? null : BaseTables.gait(key[0], key[1]);
        var bones = a.boneAnimations();
        clip = new Clip(bones.containsKey("torso"), bones.containsKey("head"), bones.containsKey("right_leg"), g, ScytheV2.clip(id.getPath()) || id.getPath().startsWith("ducky_"));
        left = out < 0 ? 0 : outWeight();                    // still letting go of the one before: go on from there
        out = -1;
        age = 0;
        fade = ticks;
    }

    /** Better Combat's pose and slashes come in through the library itself: they sit on our hips the same way. */
    void others(Identifier like, int ticks) {
        Animation a = BaseMovement.clip(like);
        if (a != null) started(like, a, ticks);
    }

    /** Lets go of him over {@code ticks}; the weapon itself is out of his hand at once. */
    void fadeOut(int ticks) {
        if (base() == null || !isActive()) {
            stop();
            return;
        }
        out = 0;
        outLength = ticks;
    }

    /** The library stops the old clip before it starts the next: what that one sat on has to be remembered for the fade. */
    @Override
    public void triggerAnimation(RawAnimation next, float at) {
        changing = true;
        super.triggerAnimation(next, at);
        changing = false;
    }

    @Override
    public void stop() {
        super.stop();
        if (changing) return;
        clip = before = null;
        out = -1;
        left = 0;
    }

    @Override
    public void tick(AnimationData data) {
        super.tick(data);
        age++;
        if (out >= 0 && ++out >= outLength) stop();
    }

    @Override
    public void setupAnim(AnimationData data) {
        partial = data.getPartialTick();
        BaseLayer b = clip != null && clip.gait != null ? base() : null;
        if (b != null) {                                     // the clip's own time is where our legs are
            tick = 0;
            startAnimFrom = clipTick(clip.gait, b) - partial;
        }
        super.setupAnim(data);
    }

    static float clipTick(Gait g, BaseLayer b) {
        return (float) Math.min(g.tick(b.mover().clock(b.partial())), g.ticks() - .001);
    }

    private static float ease(float x) {
        return .5f - .5f * Mth.cos((float) Math.PI * Math.clamp(x, 0, 1));
    }

    private float inWeight() {
        return fade <= 0 ? 1 : ease((age + partial) / fade);
    }

    private float outWeight() {
        return out < 0 ? 0 : ease((out + partial) / outLength);
    }

    // ---- where the clip sits

    private static Vector3f at(double[] v) {
        return new Vector3f((float) v[0], (float) v[1], (float) v[2]);
    }

    private static Quaternionf turn(double[] m) {
        return new Quaternionf().setFromNormalized(new org.joml.Matrix3f((float) m[0], (float) m[3], (float) m[6], (float) m[1], (float) m[4], (float) m[7], (float) m[2], (float) m[5], (float) m[8]));
    }

    /** Where the clip has the bottom of the body now. */
    private Vector3f waist() {
        Vector3f w = new Vector3f(0, (float) HIP, 0);
        if (clip == null || clip.gait == null || !isActive()) return w;
        PlayerAnimBone t = get3DTransformRaw(new PlayerAnimBone("torso"));
        turnOf(t).transform(w.set(0, (float) (HIP - NECK), 0));
        return w.add(-t.position.x, (float) NECK + t.position.y, t.position.z);
    }

    private Seat seat(Clip c, BaseLayer b, Vector3f waist) {
        Vector3f lift = new Vector3f(0, (float) b.lift(), (float) b.away());
        if (c == null) return new Seat(new Quaternionf(), new Vector3f(), new Vector3f());
        if (c.legs) return new Seat(new Quaternionf(), new Vector3f(), lift);
        if (!c.torso) return new Seat(turn(b.torso()), new Vector3f(0, (float) NECK, 0), at(b.torsoAt()).add(0, (float) NECK, 0));
        Vector3f hips = at(c.gait != null ? b.waist() : b.hips());
        if (c.gait != null) hips.y -= (float) c.gait.sink();
        return new Seat(new Quaternionf().rotationX((float) Math.toRadians(-b.lean())), waist, hips);
    }

    /** Between two seats, at this point of the body. */
    private void sit(Seat a, Seat b, float w, Vector3f p, Quaternionf turn) {
        Vector3f q = a.move(new Vector3f(p)).lerp(b.move(new Vector3f(p)), w);
        p.set(q);
        turn.premul(new Quaternionf(a.turn).slerp(b.turn, w));
    }

    /** The library's space <-> his: x mirrored. */
    private static Quaternionf turnOf(PlayerAnimBone b) {
        return new Quaternionf().rotationZYX(b.rotation.z, -b.rotation.y, -b.rotation.x);
    }

    private static void put(PlayerAnimBone b, Quaternionf q) {
        q.normalize().getEulerAnglesZYX(b.rotation);
        b.rotation.x = -b.rotation.x;
        b.rotation.y = -b.rotation.y;
    }

    private static float near(float a, float to) {
        return (float) (to + Math.IEEEremainder(a - to, 2 * Math.PI));
    }

    @Override
    @SuppressWarnings("removal")
    public void get3DTransform(PlayerAnimBone bone) {
        BaseLayer b = clip == null ? null : base();
        if (b == null) {
            super.get3DTransform(bone);
            return;
        }
        float w = inWeight(), gone = Math.max(outWeight(), left * (1 - w));
        PlayerAnimBone under = new PlayerAnimBone(bone);
        boolean upper = switch (bone.name) {
            case "torso", "head", "right_arm", "left_arm" -> true;
            default -> false;
        };
        boolean leg = bone.name.endsWith("_leg");
        if (!upper && !leg) {
            super.get3DTransform(bone);
            if (out >= 0) bone.copyOtherBone(under);         // the item: there is no weapon in his hand any more
            return;
        }
        boolean head = bone.name.equals("head"), looks = head && clip.looks;
        Quaternionf look = looks ? turn(b.look()) : null;
        if (looks) put(bone, turnOf(bone).mul(new Quaternionf(look).conjugate()));
        // the library blends number by number: write the angles underneath so that this is the short way
        PlayerAnimBone goal = get3DTransformRaw(new PlayerAnimBone(bone));
        bone.rotation.set(near(bone.rotation.x, goal.rotation.x), near(bone.rotation.y, goal.rotation.y), near(bone.rotation.z, goal.rotation.z));
        super.get3DTransform(bone);
        if (looks) put(bone, turnOf(bone).mul(look));
        if (upper) {
            Seat now = seat(clip, b, waist()), was = seat(before, b, waistBefore);
            boolean posed = head ? clip.head : bone.name.equals("torso") ? clip.torso : getBoneKeyed(bone.name);
            if (posed) {
                float neck = bone.name.endsWith("arm") ? 22 : (float) NECK, x = bone.name.equals("right_arm") ? 5 : bone.name.equals("left_arm") ? -5 : 0;
                Vector3f p = new Vector3f(x - bone.position.x, neck + bone.position.y, bone.position.z);
                Quaternionf q = turnOf(bone), keep = new Quaternionf(q);
                sit(was, now, w, p, q);
                bone.position.set(x - p.x, p.y - neck, p.z);
                put(bone, head ? keep : q);                  // he keeps looking where he looks
            } else if (head && clip.torso) {                 // our own head on the clip's neck
                PlayerAnimBone torso = new PlayerAnimBone("torso");
                double[] t = b.torsoAt();
                torso.position.set((float) -t[0], (float) t[1], (float) t[2]);
                put(torso, turn(b.torso()));
                get3DTransform(torso);
                bone.position.set(torso.position);
                return;                                      // (the letting go is in there)
            }
        } else if (clip.legs) {
            bone.position.y += (float) b.lift() * w;
            bone.position.z += (float) b.away() * w;
        }
        if (gone > 0) {
            bone.position.lerp(under.position, gone);
            put(bone, turnOf(bone).slerp(turnOf(under), gone));
            bone.bend += (under.bend - bone.bend) * gone;
        }
    }

    private boolean getBoneKeyed(String name) {
        Animation a = getCurrentAnimationInstance();
        return a != null && a.boneAnimations().containsKey(name);
    }
}
