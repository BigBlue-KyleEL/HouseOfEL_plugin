package com.houseofel.fabric.weapons;

import com.houseofel.fabric.base.BaseLayer;
import com.houseofel.fabric.base.BaseTables;
import com.houseofel.fabric.base.BaseTables.Gait;
import com.houseofel.fabric.mixin.ItemLayersAccessor;
import com.houseofel.fabric.weapons.NaraClips.Clip;
import com.houseofel.fabric.weapons.NaraClips.Pose;
import com.mojang.blaze3d.vertex.PoseStack;
import com.zigythebird.playeranim.api.PlayerAnimationAccess;
import com.zigythebird.playeranim.api.PlayerAnimationFactory;
import com.zigythebird.playeranimcore.animation.AnimationData;
import com.zigythebird.playeranimcore.animation.layered.IAnimation;
import com.zigythebird.playeranimcore.bones.PlayerAnimBone;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Narashi with the Sunset Bubbler V2 (0.4.7): her whole body, the staff in her hand and its moving parts in every clip, and the
 * staff in her own view.
 * <ul>
 *   <li>The clips come from the server (StaffPose) by name: {@code nara_shot_a}, {@code nara_walk_up}; "_up" = the game moves her
 *       legs. Registering houseofel:nara_v2 tells it that this mod has them; its first clip tells us that it plays them.</li>
 *   <li>The staff is shown in seven pieces (hel_weapons:narashi_staff_parts), each put where the clip has it. Without this mod the
 *       same staff is one still piece.</li>
 *   <li>On the base movement (0.5.1) walking and running stand on her own legs, in step with them, her upper body bends over with
 *       her sneak, and all other clips have knees. With /hoel movement off everything is as in 0.4.7.</li>
 *   <li>Walking and running follow her real steps; her first step frees her legs at once, the server's word comes a ping later.</li>
 * </ul>
 */
public final class NaraAnim implements IAnimation {
    /** Carries nothing: registering it tells the server that this mod has all of Narashi's clips. */
    public record Hello() implements CustomPacketPayload {
        public static final Type<Hello> TYPE = new Type<>(Identifier.fromNamespaceAndPath("houseofel", "nara_v2"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Hello> CODEC = StreamCodec.of((buf, p) -> { }, buf -> {
            buf.skipBytes(buf.readableBytes());
            return new Hello();
        });

        @Override
        public Type<Hello> type() {
            return TYPE;
        }
    }

    static final String PREFIX = "nara_";
    private static final Identifier LAYER = Identifier.fromNamespaceAndPath("houseofel", "nara"),
            STAFF = Identifier.fromNamespaceAndPath("hel_weapons", "narashi_staff"),
            PARTS = Identifier.fromNamespaceAndPath("hel_weapons", "narashi_staff_parts"),
            OWN_RUN = Identifier.fromNamespaceAndPath("hel_weapons", "fx/nara_own_run"),
            OWN_BLOW = Identifier.fromNamespaceAndPath("hel_weapons", "fx/nara_own_blow");
    /** A loop is sent again every two to four seconds: silent for this long, it has been forgotten. */
    private static final float SILENCE = 100;
    /** The last pose waits this long for the next clip. */
    private static final float LINGER = 12;
    /** Ticks in which her legs change hands, and in which the staff comes up in her own view. */
    private static final float LEGS = 3, RAISE = 5;
    /** The server ends her run the moment she leaves the ground: through a sprint jump it goes on this long, as the scythe's does. */
    private static final float LEAP = 16, LANDED = 6;

    private static boolean server;

    private final Avatar avatar;
    private Clip clip;
    private boolean up;
    private float since, heard, last = -1, fade, fadeSince, legs = 1, aimed, runs, raised = -1;
    private boolean shown;
    /** The base movement under her clips, null while that is switched off. */
    private BaseLayer base;
    /** 1 = a walking or running clip on her own legs; what it takes off the height of her hips. */
    private float stride, sink;
    /** She ran and has jumped: since when, and when she was back on the ground (-1 = not yet). */
    private float leapt = -1, landed = -1;
    private final Pose now = new Pose(), from = new Pose(), aim = new Pose();

    NaraAnim(Avatar avatar) {
        this.avatar = avatar;
    }

    static void init() {
        NaraClips.load();
        if (NaraClips.get("ready") == null) return;           // no clips: never say that we have them
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER, 1550, NaraAnim::new);
        PayloadTypeRegistry.clientboundPlay().register(Hello.TYPE, Hello.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(Hello.TYPE, (p, ctx) -> { });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (!server || mc.level == null || mc.isPaused()) return;
            for (var player : mc.level.players()) {
                NaraAnim n = of(player);
                if (n != null && n.clip != null && n.clip.aimed && n.isActive()) n.face();
            }
        });
    }

    /** The game lets a body trail up to 50 degrees behind the eyes; while she aims, her staff has to point where her bubbles go. */
    private void face() {
        if (!avatar.isPassenger()) avatar.yBodyRot += Mth.wrapDegrees(avatar.getYRot() - avatar.yBodyRot) * 0.5f;
    }

    static void clear() {
        server = false;
    }

    private static NaraAnim of(int entityId) {
        var level = Minecraft.getInstance().level;
        return level != null && level.getEntity(entityId) instanceof Avatar a ? of(a) : null;
    }

    private static NaraAnim of(Avatar a) {
        return PlayerAnimationAccess.getPlayerAnimationLayer(a, LAYER) instanceof NaraAnim n ? n : null;
    }

    // ------------------------------------------------------------------ what others ask

    /** This layer has her now. */
    public static boolean posing(int entityId) {
        if (!server) return false;
        NaraAnim n = of(entityId);
        return n != null && n.isActive();
    }

    static boolean posesLegs(int entityId) {
        NaraAnim n = server ? of(entityId) : null;
        return n != null && n.isActive() && n.legs > 0.5f;
    }

    /** On her ride bubble she is shown standing, also while the sneak key takes her down. */
    public static boolean upright(int entityId) {
        NaraAnim n = server ? of(entityId) : null;
        return n != null && n.isActive() && n.clip != null && !n.clip.walks;
    }

    // ------------------------------------------------------------------ from the server

    /** @return whether this is one of ours. */
    static boolean play(Avatar avatar, String name) {
        if (!name.startsWith(PREFIX)) return false;
        String c = name.substring(PREFIX.length());
        boolean up = c.endsWith("_up") && NaraClips.get(c) == null;   // ride_up is a clip of its own
        Clip clip = NaraClips.get(up ? c.substring(0, c.length() - 3) : c);
        NaraAnim n = of(avatar);
        if (clip == null || n == null) return false;
        server = true;
        float t = n.time(0);
        n.heard = t;
        if (up && clip.name.equals("ready") && n.clip != null && n.clip.name.equals("run") && avatar.isSprinting() && BaseLayer.on(avatar) != null) {
            if (n.leapt < 0) {
                n.leapt = t;
                n.landed = -1;
            }
            return true;                                     // (advance ends it)
        }
        n.leapt = -1;
        n.up = up;
        if (n.clip == clip && clip.loop) return true;        // sent again, or only her legs changed
        n.change(clip.soft);
        n.clip = clip;
        n.since = t;
        return true;
    }

    static void off(Avatar avatar) {
        NaraAnim n = server ? of(avatar) : null;
        if (n != null) {
            n.clip = null;
            n.leapt = -1;
        }
    }

    private static Gait gait(Clip c) {
        return BaseTables.gait("bubbler", c.name);
    }

    /** Through a sprint jump she keeps running; when she stays up, stops or stands without a new word it is over. */
    private void leap(float t) {
        if (leapt < 0) return;
        if (base != null && avatar.isSprinting() && clip != null && clip.name.equals("run")) {
            if (base.mover().flying()) landed = -1;
            else if (landed < 0) landed = t;
            if (t - leapt < LEAP && (landed < 0 || t - landed < LANDED)) return;
        }
        leapt = -1;
        if (clip == null || !clip.name.equals("run")) return;
        clip = NaraClips.get("ready");
        since = heard = t;
        up = true;
        change(clip.soft);
    }

    // ------------------------------------------------------------------ the pose

    private float time(float partial) {
        return avatar.tickCount + partial;
    }

    private void change(float ticks) {
        from.set(now);
        fade = shown ? ticks : 0;
        fadeSince = Math.max(last, 0);
    }

    private boolean holds() {
        return avatar.getMainArm() == HumanoidArm.RIGHT && STAFF.equals(avatar.getMainHandItem().get(DataComponents.ITEM_MODEL));
    }

    @Override
    public boolean isActive() {
        return server && holds() && !avatar.isVisuallySwimming() && !avatar.isFallFlying() && !avatar.isSleeping() && !avatar.isAutoSpinAttack()
                && avatar.deathTime <= 0;
    }

    @Override
    public void setupAnim(AnimationData data) {
        advance(data.getPartialTick());
    }

    /** To this moment; asking twice for the same one changes nothing. */
    private void advance(float partial) {
        float t = time(partial), dt = last < 0 ? 1 : Math.clamp(t - last, 0, 5);
        if (last < 0 || t - last > 10 || t < last - 1) {      // not drawn for a while: no blending from back then
            shown = false;
            raised = -1;
            dt = 1;
        }
        last = t;
        base = BaseLayer.on(avatar);
        leap(t);
        if (clip != null && (clip.loop ? t - heard > SILENCE : t - since > clip.ticks + LINGER)) clip = null;
        if (clip == null) {                                  // nothing heard yet, or nothing more: she stands ready
            clip = NaraClips.get("ready");
            since = heard = t;
            up = false;
            change(clip.soft);
        }
        float speed = avatar.walkAnimation.speed(partial);
        boolean moving = speed > 0.12f && !avatar.isPassenger();
        float x = t - since;
        Gait g = base == null ? null : gait(clip);
        if (g != null) x = (float) Math.min(g.tick(base.mover().clock(partial)), g.ticks() - .001);     // where her own legs are
        else if (clip.name.equals("walk") || clip.name.equals("run")) {
            // vanilla swings the legs with cos(position * 0.6662); the clips are two strides long and begin with the right foot ahead
            double stride = avatar.walkAnimation.position(partial) * 0.6662 / (2 * Math.PI) + (clip.name.equals("run") ? 0.43 : 0.5);
            x = (float) (Mth.positiveModulo(stride, 2) / 2 * clip.ticks);
        }
        clip.at(x, aim);
        float want = g != null || clip.walks && (up || moving || avatar.isCrouching()) ? 0 : 1;
        legs = shown ? legs + Math.clamp(want - legs, -dt / LEGS, dt / LEGS) : want;
        stride = shown ? stride + Math.clamp((g != null ? 1 : 0) - stride, -dt / LEGS, dt / LEGS) : g != null ? 1 : 0;
        float down = g == null ? 0 : (float) g.sink();
        sink = shown ? sink + Math.clamp(down - sink, -dt, dt) : down;
        aimed = shown ? aimed + Math.clamp((clip.aimed ? 1 : 0) - aimed, -dt / 3, dt / 3) : clip.aimed ? 1 : 0;
        runs = Math.clamp(runs + (clip.name.equals("run") ? dt : -dt) / 5, 0, 1);
        float k = fade <= 0 ? 1 : Math.clamp((t - fadeSince) / fade, 0, 1);
        if (k < 1) now.set(from).toward(aim, k * k * (3 - 2 * k));
        else now.set(aim);
        shown = true;
    }

    // ------------------------------------------------------------------ onto the game's model

    private final Quaternionf q = new Quaternionf(), body = new Quaternionf(), was = new Quaternionf();
    private final Quaternionf straight = new Quaternionf(), lean = new Quaternionf();
    private final Vector3f v = new Vector3f(), e = new Vector3f(), hip = new Vector3f();

    /** Where her upper body is: {@link #body}, {@link #hip}; on the base movement it sits on her own hips as far as they carry her. */
    private void seat() {
        float whole = base == null ? legs : Math.min(1, legs + stride);
        body.set(now.turn[NaraClips.UP_BODY]).slerp(now.turn[NaraClips.BODY], whole);
        hip.set(now.at[NaraClips.UP_HIP]).lerp(now.at[NaraClips.HIP], whole);
        straight.set(body);
        if (base == null) return;
        double[] h = base.hips(), w = base.waist();
        // a clip without legs sits on her hips where it has its own; a walking one leaves all of its up and down to her steps
        v.set(hip).sub(HadalPose.HIP).mul(1 - stride)
                .add((float) (h[0] + (w[0] - h[0]) * stride), (float) (h[1] + (w[1] - h[1]) * stride) - sink, (float) (h[2] + (w[2] - h[2]) * stride));
        hip.add(0, (float) base.lift(), (float) base.away());
        hip.lerp(v, 1 - legs);
        lean.rotationX((float) Math.toRadians(-base.lean() * (1 - legs)));
        body.premul(lean);
    }

    private static Matrix3f matrix(double[] m) {
        return new Matrix3f((float) m[0], (float) m[3], (float) m[6], (float) m[1], (float) m[4], (float) m[7], (float) m[2], (float) m[5], (float) m[8]);
    }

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
        seat();
        if (!bone.name.endsWith("_leg")) bone.bend = 0;
        switch (bone.name) {
            case "torso" -> put(bone, q.set(body), onBody(HadalPose.NECK), HadalPose.NECK);
            case "head" -> {                                 // the clip turns the head with the body, where she looks comes on top
                was.rotationZYX(bone.rotation.z, bone.rotation.y, bone.rotation.x);
                if (base != null) flip(was.setFromNormalized(matrix(base.look())));      // only that, not her own head's sway
                flip(q.set(straight).mul(now.turn[NaraClips.HEAD])).mul(was);
                put(bone, flip(q), onBody(HadalPose.NECK), HadalPose.NECK);
            }
            case "right_arm" -> {
                q.set(body).mul(now.turn[NaraClips.RIGHT_ARM]);
                if (base != null && aimed > 0) {             // a sneaking back does not tip the staff she aims with
                    was.set(straight).mul(now.turn[NaraClips.RIGHT_ARM]);
                    q.slerp(was, aimed);
                }
                if (aimed > 0) q.rotateX((float) Math.toRadians(-0.9f * aimed * avatar.getViewXRot(last - avatar.tickCount)));
                put(bone, q, onBody(HadalPose.RIGHT_ARM), HadalPose.RIGHT_ARM);
            }
            case "left_arm" -> put(bone, q.set(body).mul(now.turn[NaraClips.LEFT_ARM]), onBody(HadalPose.LEFT_ARM), HadalPose.LEFT_ARM);
            default -> {
                if (legs <= 0) return;
                boolean right = bone.name.equals("right_leg");
                Vector3f rest = right ? HadalPose.RIGHT_LEG : HadalPose.LEFT_LEG;
                q.set(now.turn[right ? NaraClips.RIGHT_LEG : NaraClips.LEFT_LEG]);
                v.set(now.at[right ? NaraClips.RIGHT_HIP : NaraClips.LEFT_HIP]);
                if (base != null) {
                    v.add(0, (float) base.lift(), (float) base.away());
                    bone.bend += ((float) Math.toRadians(-(right ? now.rightBend : now.leftBend)) - bone.bend) * legs;
                }
                if (legs < 1) {
                    was.rotationZYX(bone.rotation.z, bone.rotation.y, bone.rotation.x);
                    q.set(flip(was).slerp(q, legs));
                    // the game's own place for this leg (crouching moves it)
                    e.set(rest.x - bone.position.x, rest.y + bone.position.y, rest.z + bone.position.z);
                    v.sub(e).mul(legs).add(e);
                }
                put(bone, q, v, rest);
            }
        }
    }

    /** Where a joint of the upper body is now. */
    private Vector3f onBody(Vector3f joint) {
        return body.transform(v.set(joint).sub(HadalPose.HIP)).add(hip);
    }

    /** Her space <-> the game's model space: half a turn about z. */
    private static Quaternionf flip(Quaternionf r) {
        return r.set(-r.x, -r.y, r.z, r.w);
    }

    private void put(PlayerAnimBone bone, Quaternionf turn, Vector3f at, Vector3f rest) {
        e.set(at).sub(rest);
        bone.position.set(-e.x, e.y, e.z);
        flip(was.set(turn)).normalize().getEulerAnglesZYX(e);
        bone.rotation.set(e);
    }

    // ------------------------------------------------------------------ the staff in her hand

    /** While a player is prepared for drawing: the staff in pieces instead of the still one. */
    public static void hand(LivingEntity entity, ArmedEntityRenderState state, ItemModelResolver models) {
        if (!server || !(entity instanceof Avatar a)) return;
        NaraAnim n = of(a);
        if (n == null || !n.isActive() || HadalAnim.posing(a.getId())) return;   // on a friend's chain: his clip has her arms
        ItemStack stack = pieces(a.getMainHandItem());
        models.updateForLiving(state.rightHandItemState, stack, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, entity);
        state.rightHandItemStack = stack;
    }

    private static ItemStack pieces(ItemStack held) {
        ItemStack stack = held.copy();
        stack.set(DataComponents.ITEM_MODEL, PARTS);
        return stack;
    }

    /** The staff was prepared in pieces: they still have to be put in place. */
    public static boolean places(ArmedEntityRenderState s) {
        return server && PARTS.equals(s.rightHandItemStack.get(DataComponents.ITEM_MODEL));
    }

    /** Just before the staff is drawn. {@code model} = where the whole player model is. */
    public static void placeStaff(AvatarRenderState s, ItemStackRenderState item, PoseStack.Pose pose, Matrix4f model, ModelPart rightArm) {
        NaraAnim n = of(s.id);
        if (n == null) return;
        PoseStack arm = new PoseStack();
        arm.last().pose().set(model);
        rightArm.translateAndRotate(arm);
        // half a turn about z: from her space to the arm's
        Vector3f at = n.now.at[NaraClips.STAFF_AT];
        set(pose, arm.last().pose().rotateZ((float) Math.PI).translate(at.x / 16, at.y / 16, at.z / 16).rotate(n.now.turn[NaraClips.STAFF]));
        parts(item, n.now, NaraClips.PARTS, NaraClips.SHIFTS, NaraClips.SIZES);
    }

    private static void set(PoseStack.Pose pose, Matrix4f m) {
        pose.pose().set(m);
        Matrix3f normal = m.get3x3(new Matrix3f());
        normal.scale(1 / (float) Math.cbrt(Math.abs(normal.determinant())));
        pose.normal().set(normal);
    }

    /** Puts the pieces of the staff where the pose has them. The models have her fist at 8, 0, 8; the game draws round 8, 8, 8. */
    private static void parts(ItemStackRenderState item, Pose p, int turns, int shifts, int sizes) {
        ItemLayersAccessor layers = (ItemLayersAccessor) item;
        if (layers.houseofel$count() != NaraClips.PART_COUNT + 1) return;   // another pack
        ItemStackRenderState.LayerRenderState[] l = layers.houseofel$layers();
        l[0].setLocalTransform(new Matrix4f().translate(0, 0.5f, 0));
        Matrix4f[] at = new Matrix4f[NaraClips.PART_COUNT];
        for (int i = 0; i < at.length; i++) {
            int on = NaraClips.HANGS[i];
            Vector3f o = NaraClips.PIVOT[i], move = p.at[shifts + i], size = p.at[sizes + i];
            at[i] = (on < 0 ? new Matrix4f() : new Matrix4f(at[on])).translate((o.x + move.x) / 16, (o.y + move.y) / 16, (o.z + move.z) / 16)
                    .rotate(p.turn[turns + i]).scale(Math.max(size.x, 1e-4f), Math.max(size.y, 1e-4f), Math.max(size.z, 1e-4f))
                    .translate(-o.x / 16, -o.y / 16, -o.z / 16);
            l[i + 1].setLocalTransform(new Matrix4f().translate(0.5f, 0.5f, 0.5f).mul(at[i]).translate(-0.5f, 0, -0.5f));
        }
    }

    // ------------------------------------------------------------------ her own view

    private static final ItemStackRenderState OWN = new ItemStackRenderState();

    /** Draws the staff in her own view as the clip has it. @return false = not ours, the game draws it */
    public static boolean first(ItemStack held, float partial, PoseStack stack, SubmitNodeCollector collector, int light) {
        var player = Minecraft.getInstance().player;
        if (!server || player == null || !STAFF.equals(held.get(DataComponents.ITEM_MODEL))) return false;
        NaraAnim n = of(player);
        if (n == null || !n.isActive()) return false;
        n.advance(partial);
        if (n.raised < 0) n.raised = n.last;
        ItemModelResolver models = Minecraft.getInstance().getItemModelResolver();
        Pose p = n.now;
        stack.pushPose();
        float low = 1 - Math.clamp((n.last - n.raised) / RAISE, 0, 1);
        stack.translate(0, -1.7f * low * low, 0);
        stack.pushPose();
        Vector3f at = p.at[NaraClips.OWN_AT];
        float k = NaraClips.ownSize;
        set(stack.last(), new Matrix4f(stack.last().pose()).translate(at.x / 16, at.y / 16, at.z / 16).rotate(p.turn[NaraClips.OWN]).scale(k));
        models.updateForLiving(OWN, pieces(held), ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, player);
        parts(OWN, p, NaraClips.OWN_PARTS, NaraClips.OWN_SHIFTS, NaraClips.OWN_SIZES);
        OWN.submit(stack, collector, light, OverlayTexture.NO_OVERLAY, 0);
        stack.popPose();
        n.bubbles(models, player, stack, collector, light);
        stack.popPose();
        return true;
    }

    /** Small ones that slip out of the lantern while she runs, right of the ring, and the one she blows for herself (own.py). */
    private void bubbles(ItemModelResolver models, LivingEntity player, PoseStack stack, SubmitNodeCollector collector, int light) {
        if (runs > 0) {
            for (int i = 0; i < NaraClips.RUNNING.length; i++) {
                float[] r = NaraClips.RUNNING[i];
                float u = Mth.positiveModulo(last - 5 * i, 20), life = r[5];
                if (u >= life) continue;
                float size = r[6] * runs * Math.min(1, u / 3 + 0.3f) * Math.min(1, (life - u) / 2);
                bubble(OWN_RUN, r[0] + r[3] * u + 0.3f * Mth.sin((float) Math.toRadians(u * 25.8f) + i), r[1] + r[4] * u, r[2] + 0.1f * u,
                        size, size, size, models, player, stack, collector, light);
            }
        }
        float t = last - since;
        if (!clip.name.equals("idle_blow") || t < 51 || t >= 119) return;
        float size = t < 82 ? Mth.lerp((t - 51) / 31, 1.8f, 10.8f) : t < 117 ? Mth.lerp((t - 82) / 35, 10.8f, 11.4f)
                : t < 118.5f ? Mth.lerp((t - 117) / 1.5f, 11.4f, 14) : Mth.lerp((t - 118.5f) / 0.5f, 14, 0);
        float[][] way = NaraClips.blown;
        int i = 0;
        while (i < way.length - 2 && t >= way[i + 1][0]) i++;
        float k = Math.clamp((t - way[i][0]) / (way[i + 1][0] - way[i][0]), 0, 1);
        float a = 0.035f * Mth.sin(0.55f * t);
        bubble(OWN_BLOW, Mth.lerp(k, way[i][1], way[i + 1][1]), Mth.lerp(k, way[i][2], way[i + 1][2]), Mth.lerp(k, way[i][3], way[i + 1][3]),
                size * (1 + a + 0.018f * Mth.sin(1.27f * t)), size * (1 - a - 0.012f * Mth.sin(1.1f * t)), size * (1 + 0.03f * Mth.sin(0.55f * t + 0.8f)),
                models, player, stack, collector, light);
    }

    private static void bubble(Identifier model, float x, float y, float z, float sx, float sy, float sz, ItemModelResolver models, LivingEntity player,
                               PoseStack stack, SubmitNodeCollector collector, int light) {
        if (sx <= 0) return;
        ItemStack item = player.getMainHandItem().copy();
        item.set(DataComponents.ITEM_MODEL, model);
        models.updateForLiving(OWN, item, ItemDisplayContext.NONE, player);
        stack.pushPose();
        stack.translate(x / 16, y / 16, z / 16);
        stack.scale(sx / 16, sy / 16, sz / 16);
        OWN.submit(stack, collector, light, OverlayTexture.NO_OVERLAY, 0);
        stack.popPose();
    }
}
