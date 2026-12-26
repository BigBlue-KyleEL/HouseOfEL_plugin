package com.houseofel.fabric.weapons;

import com.houseofel.fabric.base.BaseLayer;
import com.houseofel.fabric.base.BaseTables;
import com.houseofel.fabric.base.BaseTables.Gait;
import com.houseofel.fabric.weapons.HadalClips.Clip;
import com.mojang.blaze3d.vertex.PoseStack;
import com.zigythebird.playeranim.api.PlayerAnimationAccess;
import com.zigythebird.playeranim.api.PlayerAnimationFactory;
import com.zigythebird.playeranimcore.animation.AnimationData;
import com.zigythebird.playeranimcore.animation.layered.IAnimation;
import com.zigythebird.playeranimcore.bones.PlayerAnimBone;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Kyle's Hadal Knell from outside (0.4.5): his whole body in every move, and how he carries it.
 * <ul>
 *   <li>The moves come from the server (HadalClip) by name: {@code hadal_swing@<direction>}, {@code hadal_tow_fly@<direction>,<tilt>}.
 *       The same name again only updates its numbers.</li>
 *   <li>Between the moves the mod itself carries the anchor (or the chain) as he stands, walks and runs, so that follows his
 *       steps without waiting for the server. Only on a server that said it plays these ({@link #server}).</li>
 *   <li>While he walks, most moves leave the legs to the game; the walk clips step at his real pace.</li>
 * </ul>
 * Its own layer above the other weapons'. The same moves from his own eyes: {@link HadalFirst}.
 */
public final class HadalAnim implements IAnimation {
    static final Identifier LAYER = Identifier.fromNamespaceAndPath("houseofel", "hadal");
    private static final Identifier ANCHOR = Identifier.fromNamespaceAndPath("hel_weapons", "hadal_knell"),
            CHAIN = Identifier.fromNamespaceAndPath("hel_weapons", "hadal_chain");
    /** Standing still this long, he sets it down and leans on it; that and picking it up again. */
    private static final float SETTLE = 30, LEAN = 10;
    /** Ticks a held or looping move lasts without a word from the server (it repeats itself every 40). */
    private static final float SILENCE = 100;
    /** A tow tilts him about his chest. */
    private static final float CHEST = 20;

    /** Runs on into the next one by itself (the server's HadalMoves.THEN): no ping between them. */
    private static final java.util.Map<String, String> THEN = java.util.Map.of("heave", "heave_hold", "haul_start", "haul_fly",
            "perch_land", "perch_idle", "tow_tumble", "tow_ski", "bell_plant", "bell_vigil", "maw_open", "maw_haul", "maw_slam", "maw_rise",
            "boat_land", "boat_rest");
    /** The last pose waits this long for the next clip. */
    private static final java.util.Map<String, Integer> LINGER = java.util.Map.of("swing", 10, "tear_loose", 12);

    private static boolean server;

    /** The base movement under this clip (0.5.0), null while that is switched off: then everything is as in 0.4.6. */
    private BaseLayer base;
    /** What a walking clip takes off our hips' height. */
    private float sink;

    private final Avatar avatar;
    private Clip clip;
    private float since, heard, way, tilt, shownWay, shownTilt, coastLeft;
    private boolean hasWay, coasting;
    /** What is shown now; what was shown when the last change began, and how long that change takes. */
    final HadalPose now = new HadalPose(), from = new HadalPose(), aim = new HadalPose(), tmp = new HadalPose(), tmp2 = new HadalPose();
    private float fade, fadeSince = -100;
    private boolean shown;
    // the carry
    private Clip carry;
    private float carrySince, movedAt, lean, tipSince = -100, running, legs = 1, last = -1;
    private boolean moving;

    /** The same in his own view; only his own game has one. */
    final HadalFirst first;

    HadalAnim(Avatar avatar) {
        this.avatar = avatar;
        first = avatar instanceof net.minecraft.client.player.LocalPlayer ? new HadalFirst() : null;
    }

    static void init() {
        HadalClips.load();
        HadalFirst.load();
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER, 1600, HadalAnim::new);
    }

    static void clear() {
        server = false;
    }

    /** This server plays all the moves: the mod carries the anchor its new way. */
    static void hello() {
        server = HadalClips.get("ready") != null;
    }

    static HadalAnim of(int entityId) {
        var level = Minecraft.getInstance().level;
        return level != null && level.getEntity(entityId) instanceof Avatar a
                && PlayerAnimationAccess.getPlayerAnimationLayer(a, LAYER) instanceof HadalAnim h ? h : null;
    }

    /** This layer has him now. */
    public static boolean posing(int entityId) {
        if (!server) return false;
        HadalAnim h = of(entityId);
        return h != null && h.isActive();
    }

    static boolean posesLegs(int entityId) {
        HadalAnim h = of(entityId);
        return h != null && h.isActive() && h.now.legs > 0.5f;
    }

    /** A move with its own legs is shown standing up, also while he holds the sneak key. */
    public static boolean upright(int entityId) {
        if (!server) return false;
        HadalAnim h = of(entityId);
        return h != null && h.clip != null && h.clip.legs == HadalClips.ALWAYS && h.isActive();
    }

    /** From the server. @return whether this is one of ours. */
    static boolean play(Avatar avatar, String name) {
        if (!server || !(PlayerAnimationAccess.getPlayerAnimationLayer(avatar, LAYER) instanceof HadalAnim h)) return false;
        if (name.equals("hadal_off")) {
            h.end(4);
            return true;
        }
        if (!name.startsWith("hadal_")) return false;
        int at = name.indexOf('@');
        Clip c = HadalClips.get(name.substring(6, at < 0 ? name.length() : at));
        if (c == null) return false;
        float t = h.time(0);
        boolean same = h.clip == c && (c.plays != HadalClips.ONCE || at > 0 && t - h.since > 1 && t - h.since < c.ticks);
        h.hasWay = at > 0;
        if (at > 0) {
            String[] p = name.substring(at + 1).split(",");
            try {
                h.way = Float.parseFloat(p[0]);
                h.tilt = p.length > 1 ? Float.parseFloat(p[1]) : 0;
            } catch (NumberFormatException e) {
                h.hasWay = false;
            }
        }
        h.heard = t;
        if (h.clip != null && h.clip.name.equals(THEN.get(c.name)) && t - h.since < 6) return true;   // already one further, the word was late
        if (same) return true;
        h.change(blend(h.clip, c));
        h.clip = c;
        h.since = t;
        h.shownWay = h.way;
        h.shownTilt = h.tilt;
        h.coasting = false;
        return true;
    }

    /** Ticks from what he shows into this clip. Hits keep their tick: the clip itself always starts at once. */
    private static float blend(Clip was, Clip to) {
        return switch (to.name) {
            case "throw_light", "throw_medium", "throw_far", "throw_skip", "tow_land", "bell_plant", "tear_loose" -> 1;
            case "heavy_bash", "heavy_bash_walk", "catch", "maw_slam" -> 2;
            case "spin_up", "great_throw" -> 2;
            case "swing_coast" -> was != null && was.name.equals("swing") ? 1 : 3;
            case "boat_rest", "boat_sail", "boat_back", "strain_walk", "mate_hold", "mate_fly", "mate_carry", "mate_rest" -> 5;
            default -> to.name.startsWith("tow_") ? 4 : 3;
        };
    }

    private float time(float partial) {
        return avatar.tickCount + partial;
    }

    private void change(float ticks) {
        from.set(now);
        if (first != null) first.change();
        fade = shown ? ticks : 0;
        fadeSince = Math.max(last, 0);
    }

    private void end(float ticks) {
        if (clip == null) return;
        if (clip.held) {                                     // from a fight he stands ready; the bolt finds him leaning on it
            lean = clip.name.equals("lightning") ? 1 : 0;
            movedAt = clip.name.equals("lightning") ? last - SETTLE - LEAN : last;
            tipSince = -100;
        }
        change(ticks);
        clip = null;
        carry = null;
    }

    /** He has the anchor or its chain in his hand, or drags a mate: his steps are the heavy ones. */
    public static boolean carries(Avatar a) {
        if (!(PlayerAnimationAccess.getPlayerAnimationLayer(a, LAYER) instanceof HadalAnim h)) return false;
        Identifier m = h.held();
        return ANCHOR.equals(m) || CHAIN.equals(m) || server && h.clip != null && gait(h.clip) != null;
    }

    private static Gait gait(Clip c) {
        return BaseTables.gait("hadal", c.name);
    }

    private Identifier held() {
        return avatar.getMainArm() == HumanoidArm.RIGHT ? avatar.getMainHandItem().get(DataComponents.ITEM_MODEL) : null;
    }

    private boolean flat() {
        return avatar.isVisuallySwimming() || avatar.isFallFlying() || avatar.isSleeping() || avatar.isAutoSpinAttack() || avatar.deathTime > 0;
    }

    @Override
    public boolean isActive() {
        if (!server || flat()) return false;
        Identifier m = held();
        boolean his = ANCHOR.equals(m) || CHAIN.equals(m);
        if (clip != null && !his && !clip.name.startsWith("mate_")) clip = null;   // another item in his hand: over at once
        return his || clip != null;
    }

    // ------------------------------------------------------------------------------------------ in his own view (HadalFirst)

    static HadalAnim own(net.minecraft.client.player.LocalPlayer p) {
        return server && PlayerAnimationAccess.getPlayerAnimationLayer(p, LAYER) instanceof HadalAnim h && h.first != null ? h : null;
    }

    /** To this moment. @return whether the anchor, its chain or one of its moves is in front of his eye */
    boolean see(float partial) {
        Identifier m = held();
        boolean his = ANCHOR.equals(m) || CHAIN.equals(m);
        if (clip != null && clip.name.startsWith("mate_") || !his) return false;         // the friend who carries it keeps his own hands
        if (isActive()) advance(partial);
        else {                                               // swimming, gliding: he just holds on to it
            float t = time(partial), dt = last < 0 ? 1 : Math.clamp(t - last, 0, 5);
            boolean fresh = last < 0 || t - last > 10 || t < last;
            last = t;
            first.carry(ANCHOR.equals(m), t, 0, 0, 0, 0, 0, 0, -1);
            first.finish((net.minecraft.client.player.LocalPlayer) avatar, t, dt, 1, !fresh, true);
        }
        return true;
    }

    boolean anchor() {
        return ANCHOR.equals(held());
    }

    boolean chain() {
        return CHAIN.equals(held());
    }

    /** Where the clip has the anchor, blocks from his feet, as he stands (x right, y up, z behind him). */
    Matrix4f standing() {
        HadalPose p = now;
        all.identity().rotateY((float) Math.toRadians(-p.yaw)).rotateX((float) Math.toRadians(-p.tilt));
        hip.set(p.hip);
        base = null;
        bodyNow.set(all).mul(p.body).mul(p.rightArm);
        Vector3f at = new Vector3f(onBody(HadalPose.RIGHT_ARM)).add(bodyNow.transform(new Vector3f(p.anchorAt)));
        return new Matrix4f().scale(0.9375f / 16).translate(at).rotate(bodyNow).rotate(p.anchor).scale(0.8f * 16);
    }

    @Override
    public void setupAnim(AnimationData data) {
        advance(data.getPartialTick());
    }

    /** To this moment; asking twice for the same one changes nothing. */
    private void advance(float partial) {
        float t = time(partial), dt = last < 0 ? 1 : Math.clamp(t - last, 0, 5);
        if (last < 0 || t - last > 10 || t < last) {         // not drawn for a while: no blending from back then
            shown = false;
            carry = null;
            dt = 1;
        }
        last = t;
        base = BaseLayer.on(avatar);
        float sank = sink;
        sink = 0;
        float speed = avatar.walkAnimation.speed(partial);
        moving = speed > 0.12f || avatar.isPassenger() && clip == null;
        if (clip != null && clip.plays != HadalClips.LOOP && t - since >= clip.ticks && THEN.containsKey(clip.name)) {
            Clip next = HadalClips.get(THEN.get(clip.name));
            float began = since + clip.ticks;
            change(clip.name.startsWith("tow_") ? 4 : 3);
            clip = next;
            since = began;
            heard = t;
        }
        if (clip != null) {
            float x = t - since;
            stood = x > 1 && (stood || !moving);              // down from a flight his pace takes a while to die down: that is no step
            boolean over = clip.plays == HadalClips.ONCE ? x >= clip.ticks + LINGER.getOrDefault(clip.name, 0) : t - heard > SILENCE;
            // (in his own game only, others wait for that word: a man who has just been flying still counts as walking there)
            // his own first step ends the quiet rest of a move at once, the server's word for it comes a ping later
            if (over || clip.plays == HadalClips.ONCE && clip.free >= 0 && x >= clip.free && moving && avatar == Minecraft.getInstance().player && (stood || !clip.name.endsWith("_land") && !clip.name.equals("tow_end")) && !avatar.isPassenger()) end(over ? 3 : 5);
        }
        boolean rest = clip != null && clip.plays == HadalClips.LOOP && clip.free == 0;   // bell and Maw: only while he stands there
        boolean own = clip == null || rest && moving;
        if (own) carry(t, dt, speed, partial);
        else move(t, dt, partial);
        if (rest && own != restCarried) change(5);
        restCarried = rest && own;
        dragged = Math.clamp(dragged + (own ? dt : -dt) / 4, 0, 1);
        // the legs
        int policy = own ? HadalClips.GAIT : clip.legs;
        boolean bent = avatar.isCrouching() || avatar.isPassenger() || avatar.isInWater();
        float want = switch (base != null && policy == HadalClips.GAIT ? -1 : policy) {
            case -1 -> bent || !own && gait(clip) != null ? 0 : own ? (float) base.mover().stand(base.partial()) : 1;   // our legs walk, the clip's stand
            case HadalClips.ALWAYS -> 1;
            case HadalClips.STILL -> moving || bent ? 0 : 1;
            case HadalClips.GAIT -> bent ? 0 : 1;
            default -> 0;
        };
        legs = shown ? legs + Math.clamp(want - legs, -dt / 3, dt / 3) : want;
        aim.legs = legs;
        sink = shown ? sank + Math.clamp(sink - sank, -dt, dt) : sink;
        if (policy == HadalClips.STILL) aim.yaw *= legs;
        // out of what was shown before
        float k = fade <= 0 ? 1 : Math.clamp((t - fadeSince) / fade, 0, 1);
        if (k < 1) {
            k = k * k * (3 - 2 * k);
            aim.yaw = from.yaw + Mth.wrapDegrees(aim.yaw - from.yaw);
            boolean held = aim.held;
            float leg = aim.legs;
            now.set(from).toward(aim, k);
            now.held = held;
            now.legs = leg;
        } else now.set(aim);
        if (first != null) first.finish((net.minecraft.client.player.LocalPlayer) avatar, t, dt, k, shown, own);
        if (!shown) change(0);
        shown = true;
    }

    private boolean restCarried, stood;

    /** The clip from the server. */
    private void move(float t, float dt, float partial) {
        float x = t - since;
        Gait g = base == null ? null : gait(clip);
        clip.at(g == null ? x : ClipController.clipTick(g, base), aim);
        if (first != null) first.clip(clip, g == null ? x : ClipController.clipTick(g, base));
        if (g != null) sink = (float) g.sink();
        float body = Mth.rotLerp(partial, avatar.yBodyRotO, avatar.yBodyRot), gain = clip.gain(x), own = clip.own(x), to = 0;
        float k = Math.min(1, dt * 0.35f);
        shownWay += Mth.wrapDegrees(way - shownWay) * k;
        shownTilt += (tilt - shownTilt) * k;
        if (clip.turn == HadalClips.COAST) {
            if (!coasting) {                                 // how far it still is to his front, once he has stopped turning with it
                float with = -clip.own[0];
                coastLeft = hasWay ? Mth.positiveModulo(-(way + with - body) + 80, 360) - 80 : 0;
                coasting = gain < 1;
            }
            to = -coastLeft;
        } else if (hasWay) to = Mth.wrapDegrees(shownWay - body);
        float yaw = gain * to + own;
        aim.yaw = shown ? now.yaw + Mth.wrapDegrees(yaw - now.yaw) : yaw;
        aim.tilt = shownTilt;
        aim.look = clip.turn == HadalClips.STAND ? 1 : 0;
    }

    /** The anchor (or only the chain) in his hand, nothing else going on. */
    private void carry(float t, float dt, float speed, float partial) {
        boolean anchor = !CHAIN.equals(held());
        Clip still = HadalClips.get(anchor ? "ready" : "chain_idle"), step = HadalClips.get(anchor ? "walk" : "chain_walk");
        if (carry != still) {
            if (carry != null) change(4);
            carry = still;
            carrySince = t;
        }
        boolean busy = moving || avatar.isCrouching() || !avatar.onGround() || avatar.isInWater() || avatar.isUsingItem() || avatar.isPassenger();
        if (busy) {
            if (lean > 0.5f && moving) tipSince = t;         // he tips it off its crown into the first steps
            if (moving || lean > 0) movedAt = t;
            if (tipSince == t) lean = 0;
            lean = Math.max(0, lean - dt / 4);
        } else if (t - movedAt > SETTLE) lean = Math.min(1, lean + dt / LEAN);
        else lean = Math.max(0, lean - dt / 4);
        still.at(t - carrySince, aim);
        if (anchor && lean > 0) {
            HadalClips.get("idle").at(t - movedAt - SETTLE, tmp);
            aim.toward(tmp, lean * lean * (3 - 2 * lean));
        }
        float gait = base != null ? (float) base.mover().walk(base.partial()) : Math.clamp(speed / 0.4f, 0, 1);
        if (avatar.isPassenger()) gait = 0;
        // vanilla swings the legs with cos(position * 0.6662); the clips begin with the right foot ahead, half a stride on
        double stride = (avatar.walkAnimation.position(partial) * 0.6662 - Math.PI) / (2 * Math.PI);
        float stepped = base != null ? ClipController.clipTick(gait(step), base) : (float) Mth.positiveModulo(stride * 12, step.ticks), ran = 0;
        if (gait > 0) {
            step.at(stepped, tmp);
            running = base != null ? (float) base.mover().sprint(base.partial()) : Math.clamp(running + (avatar.isSprinting() ? dt : -dt) / 5, 0, 1);
            if (running > 0 && anchor) {
                Clip run = HadalClips.get("run");
                ran = base != null ? ClipController.clipTick(gait(run), base) : (float) Mth.positiveModulo(stride * 10, run.ticks);
                run.at(ran, tmp2);
                tmp.toward(tmp2, running);
            }
            aim.toward(tmp, gait);
        } else running = 0;
        float tip = t - tipSince;
        if (anchor && tip >= 0 && tip < 24) {
            HadalClips.get("tip").at(tip, tmp);
            aim.upper(tmp, Math.min(1, (24 - tip) / 6));
        }
        if (first != null) first.carry(anchor, t - carrySince, lean, t - movedAt - SETTLE, gait, stepped, running, ran, tip);
        aim.yaw = aim.tilt = 0;
        aim.look = 1;
    }

    // ------------------------------------------------------------------------------------------ onto the game's model

    private final Quaternionf q = new Quaternionf(), all = new Quaternionf(), bodyNow = new Quaternionf(), was = new Quaternionf();
    private final Vector3f v = new Vector3f(), hip = new Vector3f(), e = new Vector3f();

    @Override
    @SuppressWarnings("removal")
    public void get3DTransform(PlayerAnimBone bone) {
        switch (bone.name) {
            case "torso", "head", "right_arm", "left_arm", "right_leg", "left_leg" -> {
            }
            default -> {
                return;
            }
        }
        HadalPose p = now;
        all.identity().rotateY((float) Math.toRadians(-p.yaw)).rotateX((float) Math.toRadians(-p.tilt));
        hip.set(p.hip).sub(HadalPose.HIP).mul(p.legs).add(HadalPose.HIP);
        if (base != null) seat(p);
        bodyNow.set(all).mul(p.body);
        switch (bone.name) {
            case "torso" -> put(bone, bodyNow, onBody(HadalPose.NECK), HadalPose.NECK);
            case "head" -> {
                // the clip turns the head with the body, where he looks comes on top
                was.rotationZYX(bone.rotation.z, bone.rotation.y, bone.rotation.x);
                if (base != null) flip(was.setFromNormalized(matrix(base.look())));      // only that, not our own head's sway
                if (p.look < 1) was.slerp(new Quaternionf(), 1 - p.look);
                q.set(base != null ? turned : bodyNow);
                if (base != null) q.mul(p.body);             // a sneaking back does not tip the head
                q.mul(p.head);
                flip(q).mul(was);
                flip(q);
                put(bone, q, onBody(HadalPose.NECK), HadalPose.NECK);
            }
            case "right_arm" -> put(bone, upright(p, q.set(bodyNow).mul(p.rightArm)), onBody(HadalPose.RIGHT_ARM), HadalPose.RIGHT_ARM);
            case "left_arm" -> put(bone, q.set(bodyNow).mul(p.leftArm), onBody(HadalPose.LEFT_ARM), HadalPose.LEFT_ARM);
            default -> {
                if (p.legs <= 0) return;
                if (base != null) all.set(turned);
                boolean right = bone.name.equals("right_leg");
                Vector3f rest = right ? HadalPose.RIGHT_LEG : HadalPose.LEFT_LEG;
                q.set(all).mul(right ? p.rightLeg : p.leftLeg);
                v.set(right ? p.rightHip : p.leftHip);
                whole(v);
                if (base != null) v.add(0, (float) base.lift(), (float) base.away());
                float knee = right ? p.rightBend : p.leftBend;
                bone.bend += ((float) Math.toRadians(-knee) - bone.bend) * p.legs;
                if (p.legs < 1) {
                    was.rotationZYX(bone.rotation.z, bone.rotation.y, bone.rotation.x);
                    flip(was).slerp(q, p.legs);
                    q.set(was);
                    // the game's own place for this leg (crouching moves it)
                    e.set(rest.x - bone.position.x, rest.y + bone.position.y, rest.z + bone.position.z);
                    v.sub(e).mul(p.legs).add(e);
                }
                put(bone, q, v, rest);
            }
        }
    }

    /** Where a joint of the upper body is now. */
    private Vector3f onBody(Vector3f joint) {
        v.set(joint).sub(HadalPose.HIP);
        now.body.transform(v);
        if (base != null) return all.transform(v).add(waist);
        v.add(hip);
        return whole(v);
    }

    private final Vector3f waist = new Vector3f();
    private final Quaternionf turned = new Quaternionf();
    /** How much of the sneak's bend the arm with the anchor takes back (the rest makes up for the lower shoulder). */
    private static final float DOWN = 0.7f;
    /** 1 = he only carries it, 0 = a move. */
    private float dragged;

    /** On the base movement: the clip's body sits on our hips as far as our legs carry it, and bends over with our sneak. */
    private void seat(HadalPose p) {
        double[] h = sink > 0 || p.legs < 1 ? base.waist() : base.hips();
        waist.set(p.hip);
        whole(waist).add(0, (float) base.lift(), (float) base.away());
        waist.lerp(e.set((float) h[0], (float) h[1] - sink, (float) h[2]), 1 - p.legs);
        turned.set(all);
        all.premul(was.rotationX((float) Math.toRadians(-base.lean() * (1 - p.legs))));
    }

    /** A sneaking back would swing the carried anchor up into the air behind him: his arm lets it down to the ground again. */
    private Quaternionf upright(HadalPose p, Quaternionf arm) {
        return base == null || dragged <= 0 ? arm : arm.premul(was.rotationX((float) Math.toRadians(base.lean() * (1 - p.legs) * dragged * DOWN)));
    }

    private static Matrix3f matrix(double[] m) {
        return new Matrix3f((float) m[0], (float) m[3], (float) m[6], (float) m[1], (float) m[4], (float) m[7], (float) m[2], (float) m[5], (float) m[8]);
    }

    private Vector3f whole(Vector3f at) {
        if (now.tilt != 0) at.y -= CHEST;
        all.transform(at);
        if (now.tilt != 0) at.y += CHEST;
        return at;
    }

    /** His space <-> the game's model space: half a turn about z. */
    private static Quaternionf flip(Quaternionf r) {
        return r.set(-r.x, -r.y, r.z, r.w);
    }

    private void put(PlayerAnimBone bone, Quaternionf turn, Vector3f at, Vector3f rest) {
        if (!bone.name.endsWith("_leg")) bone.bend = 0;
        e.set(at).sub(rest);
        bone.position.set(-e.x, e.y, e.z);
        flip(was.set(turn)).normalize().getEulerAnglesZYX(e);
        bone.rotation.set(e);
    }

    // ------------------------------------------------------------------------------------------ the anchor in his hand

    /** The pose places the held anchor itself; the pack's own way of holding it must not count. */
    public static boolean places(AvatarRenderState s) {
        if (!server || !HadalHold.holds(s)) return false;
        HadalAnim h = of(s.id);
        return h != null && h.isActive() && h.shown;
    }

    /** Only the end of the chain is in his hand, and a clip moves the arm: it hangs from his fist. */
    public static boolean hangs(AvatarRenderState s) {
        if (!server || !HadalHold.holdsChain(s)) return false;
        HadalAnim h = of(s.id);
        return h != null && h.isActive() && h.shown;
    }

    /** Just before that end is drawn: {@code pose} as his arm holds it becomes the same thing hanging down (flying, it trails). */
    public static void hangChain(AvatarRenderState s, PoseStack.Pose pose, Matrix4f model, ModelPart rightArm, ModelPart chest) {
        HadalAnim h = of(s.id);
        if (h == null) return;
        PoseStack arm = new PoseStack(), body = new PoseStack();
        rightArm.translateAndRotate(arm);
        chest.translateAndRotate(body);
        Vector3f fist = arm.last().pose().transformPosition(new Vector3f(FIST)), ahead = body.last().pose().transformDirection(new Vector3f(0, 0, 1));
        Quaternionf turn = new Quaternionf().rotationY((float) Math.atan2(ahead.x, ahead.z))
                .slerp(body.last().pose().getUnnormalizedRotation(new Quaternionf()), Math.clamp(h.now.tilt / 60, 0, 1));
        Matrix4f held = new Matrix4f(model).mul(arm.last().pose()).invert().mul(pose.pose());
        Matrix4f m = new Matrix4f(model).translate(fist).rotate(turn).translate(-FIST.x, -FIST.y, -FIST.z).mul(held);
        pose.pose().set(m);
        Matrix3f n = m.get3x3(new Matrix3f());
        n.scale(1 / (float) Math.cbrt(Math.abs(n.determinant())));
        pose.normal().set(n);
    }

    private static final Vector3f FIST = new Vector3f(-1 / 16f, 9 / 16f, 0);   // in the arm part

    /** Just before the anchor is drawn. {@code model} = where the whole player model is. */
    public static void placeAnchor(AvatarRenderState s, PoseStack.Pose pose, Matrix4f model, ModelPart rightArm) {
        HadalAnim h = of(s.id);
        if (h != null) placeAnchor(h.now, s.isUsingItem && s.useItemHand == InteractionHand.MAIN_HAND, pose, model, rightArm);
    }

    static void placeAnchor(HadalPose now, boolean charging, PoseStack.Pose pose, Matrix4f model, ModelPart rightArm) {
        PoseStack arm = new PoseStack();
        arm.last().pose().set(model);
        rightArm.translateAndRotate(arm);
        // flip (half a turn about z) from his space to the arm's, then the model about its middle at 0.8
        Matrix4f m = arm.last().pose().rotateZ((float) Math.PI).translate(now.anchorAt.x / 16, now.anchorAt.y / 16, now.anchorAt.z / 16)
                .rotate(now.anchor).scale(0.8f).translate(-0.5f, -0.5f, -0.5f)
                .mul(HadalClips.unplaced(charging));
        pose.pose().set(m);
        Matrix3f n = m.get3x3(new Matrix3f());
        n.scale(1 / (float) Math.cbrt(Math.abs(n.determinant())));
        pose.normal().set(n);
    }
}
