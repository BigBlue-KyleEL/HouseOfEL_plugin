package com.houseofel.fabric.weapons;

import com.mojang.blaze3d.vertex.PoseStack;
import com.houseofel.fabric.base.BaseLayer;
import com.houseofel.fabric.base.BaseTables;
import com.houseofel.fabric.base.BaseTables.Gait;
import com.zigythebird.playeranim.animation.PlayerAnimationController;
import com.zigythebird.playeranim.api.PlayerAnimationAccess;
import com.zigythebird.playeranim.api.PlayerAnimationFactory;
import com.zigythebird.playeranimcore.animation.layered.modifier.AbstractFadeModifier;
import com.zigythebird.playeranimcore.animation.layered.modifier.AbstractModifier;
import com.zigythebird.playeranimcore.animation.layered.modifier.SpeedModifier;
import com.zigythebird.playeranimcore.bones.PlayerAnimBone;
import com.zigythebird.playeranimcore.easing.EasingType;
import com.zigythebird.playeranimcore.enums.PlayState;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * ducky's leek V2 (0.4.8): the leek with leaves that move, its see-through hologram in Aura Mode, and Quaver, drawn part
 * by part from the clips of the approved films. An item model cannot do that, so whoever holds one of the two item models
 * below gets ours instead of it; everything else about the item stays the game's.
 * <p>
 * Standing, walking and running are chosen here from what the player does, for everyone in view: nothing to send, nothing
 * that can be left behind. Only skills come from the server (houseofel:leek_v2), and each ends by itself.
 */
public final class LeekV2 {
    /** op 1: this player's skill clip ("" = back to normal, "+name" = on top of the one that plays, "+" = none on top) and how many ticks it has been running. */
    public record Payload(byte op, int entityId, String clip, int late) implements CustomPacketPayload {
        public static final Type<Payload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("houseofel", "leek_v2"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Payload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeByte(p.op);
                    buf.writeVarInt(p.entityId);
                    buf.writeUtf(p.clip);
                    buf.writeVarInt(p.late);
                },
                buf -> {
                    byte op = buf.readByte();
                    if (op == 1) return new Payload(op, buf.readVarInt(), buf.readUtf(), buf.readVarInt());
                    buf.skipBytes(buf.readableBytes());       // a newer server's op: ignore it
                    return new Payload(op, 0, "", 0);
                });

        @Override
        public Type<Payload> type() {
            return TYPE;
        }
    }

    /** houseofel:leek_guard carries nothing: registering it tells the server that this mod has his stance, slash, shot behind him and guard (0.5.9). */
    public record Guard() implements CustomPacketPayload {
        public static final Type<Guard> TYPE = new Type<>(Identifier.fromNamespaceAndPath("houseofel", "leek_guard"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Guard> CODEC = StreamCodec.of((buf, p) -> { }, buf -> {
            buf.skipBytes(buf.readableBytes());
            return new Guard();
        });

        @Override
        public Type<Guard> type() {
            return TYPE;
        }
    }

    private static final Identifier LAYER = Identifier.fromNamespaceAndPath("houseofel", "leek");
    private static final Identifier HIT = Identifier.fromNamespaceAndPath("houseofel", "leek_hit");
    private static final Identifier LEEK = Identifier.fromNamespaceAndPath("hel_weapons", "ducky_leek_v2");
    private static final Identifier AURA = Identifier.fromNamespaceAndPath("hel_weapons", "ducky_aura_v2");
    /** Ticks: blending one clip into the next, standing still before he starts to play about, holding a finished skill. */
    private static final int FADE = 4, BORED = 200, HOLD = 20, AIRBORNE = 240;
    /** On the base movement he keeps running through a sprint jump, this many ticks in the air at most (as the scythe does). */
    private static final int LEAP = 16;
    /** Speeds (blocks a second) the walk and the run were made for. */
    private static final float WALK = 4.317f, RUN = 5.612f, CREEP = 1.295f;
    /** The tick of the slash at which the leek leaves his hand (stance.py, REL). */
    private static final float GONE = 1.7f;
    private static final Vector3f NECK = new Vector3f(0, 24, 0);

    /** What one player is doing with it. */
    private static final class Holder {
        boolean aura;
        /** The clip now, and the one before it where it was left (blended out over FADE). */
        LeekArt.Clip clip, was;
        float time, speed = 1, wasTime, fade;
        /** A skill from the server, else null. */
        String skill;
        /** Down in the Shift stance, or on the way. */
        final LeekLow low = new LeekLow();
        int still, air, held;
        double pace;
        String body = "";
        float bodySpeed = 1;
        /** The hologram follows a moment late: where the leek was last drawn, seen from his body. */
        LeekDraw.Spot[] late;
        float lateAt;
        int seen;
    }

    private static final Map<Integer, Holder> HOLDERS = new HashMap<>();
    private static int ticks;

    private LeekV2() {
    }

    static void init() {
        LeekArt.load();
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER, 1501, avatar -> {
            PlayerAnimationController c = new ClipController(avatar, (controller, state, setter) -> PlayState.STOP);
            c.addModifierLast(new SpeedModifier(1));
            return c;
        });
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(HIT, 1502, avatar -> {
            PlayerAnimationController c = new PlayerAnimationController(avatar, (controller, state, setter) -> PlayState.STOP);
            c.addModifierLast(new Added());
            return c;
        });
        PayloadTypeRegistry.clientboundPlay().register(Payload.TYPE, Payload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(Payload.TYPE, (p, ctx) -> {
            if (p.op() == 1) skill(p.entityId(), p.clip(), p.late());
        });
        PayloadTypeRegistry.clientboundPlay().register(Guard.TYPE, Guard.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(Guard.TYPE, (p, ctx) -> { });
        ClientTickEvents.END_CLIENT_TICK.register(LeekV2::tick);
    }

    /** A clip made of differences: it moves the bones from where the clip below it has put them (a hit in the Chop's stance). */
    private static final class Added extends AbstractModifier {
        @Override
        public void get3DTransform(PlayerAnimBone bone) {
            PlayerAnimBone more = new PlayerAnimBone(bone.getName());
            super.get3DTransform(more);
            bone.position.add(more.position);
            bone.rotation.add(more.rotation);
        }
    }

    private static void hit(int entityId, String clip) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !(level.getEntity(entityId) instanceof Avatar avatar)) return;
        if (!(PlayerAnimationAccess.getPlayerAnimationLayer(avatar, HIT) instanceof PlayerAnimationController c)) return;
        if (clip.isEmpty()) c.stop();
        else c.triggerAnimation(Identifier.fromNamespaceAndPath("houseofel", "ducky_" + clip), 0);
    }

    static void clear() {
        HOLDERS.clear();
    }

    /** 0 = not his leek, 1 = Leek Mode, 2 = Aura Mode. */
    private static int form(ItemStack stack) {
        Identifier model = stack.get(DataComponents.ITEM_MODEL);
        return LEEK.equals(model) ? 1 : AURA.equals(model) ? 2 : 0;
    }

    // ------------------------------------------------------------------------------------------------ what he is doing

    private static void skill(int entityId, String clip, int late) {
        if (clip.startsWith("+")) {
            hit(entityId, clip.substring(1));
            return;
        }
        Holder h = HOLDERS.get(entityId);
        if (h == null) {                                      // the packet can be a tick ahead of the item in his hand
            if (clip.isEmpty()) return;
            HOLDERS.put(entityId, h = new Holder());
            h.seen = ticks;
        }
        if (clip.isEmpty()) {
            h.skill = null;
            return;
        }
        LeekArt.Clip c = LeekArt.outside(clip);
        if (c == null) return;                                // a newer server's clip
        if (c.loop() && guards(clip) && clip.equals(h.skill)) return;   // said again for whoever came by since: it just goes on
        h.skill = clip;
        h.held = 0;
        h.body = "";                                          // the same clip again starts again
        start(h, c, late);
    }

    private static void start(Holder h, LeekArt.Clip c, float at) {
        if (h.clip != null && h.fade <= 0) {
            h.was = h.clip;
            h.wasTime = h.time;
        }
        if (h.clip != null && thrown(h.clip.name())) h.was = null;     // it was not in his hand: it does not come from there
        h.fade = h.was == null ? 0 : fade(c.name());
        h.clip = c;
        h.time = at;
        h.speed = 1;
    }

    /** The stride a walking or running clip goes by while the base movement has his legs, else null. */
    private static Gait gait(LeekArt.Clip c) {
        return c == null ? null : BaseTables.gait("leek", "ducky_" + c.name());
    }

    /** The clip's tick now: on the base movement walking and running are where his own legs are. */
    private static float time(int entityId, Holder h, float partial) {
        Gait g = gait(h.clip);
        BaseLayer b = g == null ? null : BaseLayer.on(entityId);
        return b == null ? h.time + partial * h.speed : (float) Math.min(g.tick(b.mover().clock(partial)), g.ticks() - .001);
    }

    private static void tick(Minecraft mc) {
        if (mc.level == null || mc.isPaused()) return;
        ticks++;
        if (!LeekArt.loaded()) return;
        for (Player p : mc.level.players()) holding(p);
        for (Iterator<Map.Entry<Integer, Holder>> it = HOLDERS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Holder> e = it.next();
            if (ticks - e.getValue().seen < 3) continue;      // three ticks: an item changing model is never away that long
            it.remove();
            body(mc.level, e.getKey(), null, e.getValue(), 0);
        }
    }

    private static void holding(Player p) {
        int form = p.getMainArm() == HumanoidArm.RIGHT && !p.isSpectator() && p.isAlive() ? form(p.getMainHandItem()) : 0;
        if (form == 0) return;
        Holder h = HOLDERS.computeIfAbsent(p.getId(), i -> new Holder());
        h.seen = ticks;
        h.aura = form == 2;
        h.time += h.speed;
        BaseLayer base = BaseLayer.on(p);
        if (h.fade > 0 && --h.fade <= 0) h.was = null;
        double dx = p.getX() - p.xo, dz = p.getZ() - p.zo, yaw = Math.toRadians(p.yBodyRot);
        h.pace += (Math.min(1.2, Math.sqrt(dx * dx + dz * dz)) - h.pace) * .4;
        boolean ahead = -Math.sin(yaw) * dx + Math.cos(yaw) * dz > .5 * Math.sqrt(dx * dx + dz * dz), moving = h.pace > .03;
        h.still = moving || !p.onGround() ? 0 : h.still + 1;
        h.air = p.onGround() ? 0 : h.air + 1;
        boolean loose = p.isPassenger() || p.isCrouching() || h.air > (base != null && p.isSprinting() && h.skill == null && h.clip != null && h.clip.name().endsWith("_run") ? LEAP : 3) || p.onClimbable() || p.isInWater();   // his legs are the game's
        boolean away = p.isVisuallySwimming() || p.isFallFlying() || p.isAutoSpinAttack() || p.isSleeping()
                || p.isUsingItem() && p.getUsedItemHand() == InteractionHand.OFF_HAND;                           // all of him is
        if (h.skill != null && !h.clip.loop() && h.time >= h.clip.length() && (++h.held > (thrown(h.skill) ? AIRBORNE : HOLD) || !holds(h.skill))) h.skill = null;
        boolean low = low(p, h, away);
        if (h.skill != null) h.low.skip(low);
        if (h.skill == null) {
            String st = h.low.tick(low, moving);
            String name = (h.aura ? "aura_" : "leek_") + (st != null ? st : loose || away || moving && !ahead ? "ready" : moving ? p.isSprinting() ? "run" : "walk" : h.still > BORED ? "idle" : "ready");
            LeekArt.Clip c = LeekArt.outside(name);
            if (h.clip != c) start(h, c, 0);
            if (base != null && gait(c) != null) {
                h.speed = 1;
                h.time = time(p.getId(), h, 0);
            } else h.speed = name.endsWith("_st_walk") ? pace(h, CREEP) : name.endsWith("_walk") ? pace(h, WALK) : name.endsWith("_run") ? pace(h, RUN) : 1;
        }
        // in a skill his body faces where he looks, as the game does it when somebody hits: that is where the effects are, too
        else if (h.skill.equals("guard_low_walk")) h.speed = pace(h, CREEP);
        if (h.skill != null && !away) p.yBodyRot += net.minecraft.util.Mth.wrapDegrees(p.getYHeadRot() - p.yBodyRot) * .45f;
        String body = away ? null : h.clip.name();
        if (body != null && (body.equals("slash_throw") ? !low : loose && !(low && guards(body)) || moving && (!ahead || h.skill != null)) && free(body)) body += "_up";
        body(p.level() instanceof ClientLevel l ? l : null, p.getId(), body, h, h.time);
    }

    /** He crouches and nothing is in the way of the Shift stance (holding on to Hadal's chain is crouching, too). */
    private static boolean low(Player p, Holder h, boolean away) {
        return !away && p.isCrouching() && !p.isPassenger() && h.air <= 3 && !p.onClimbable() && !p.isInWater() && !p.getAbilities().flying && !HadalAnim.posing(p.getId());
    }

    /** Over how many ticks a clip takes over from the one before. Quick ones start where he stands: they may not lose their first moment. */
    private static int fade(String clip) {
        return clip.startsWith("slash_throw") ? 1 : clip.startsWith("back_") || guards(clip) && clip.contains("_hit") ? 2 : FADE;
    }

    private static boolean thrown(String clip) {
        return clip.equals("pearl_throw") || clip.equals("slash_throw");
    }

    private static boolean guards(String clip) {
        return clip.startsWith("guard");
    }

    private static float pace(Holder h, float made) {
        return (float) Math.clamp(h.pace * 20 / made, .5, 1.8);
    }

    /** Skill clips that wait on their last frame for the server's next one. */
    private static boolean holds(String clip) {
        return clip.equals("chop_stance") || thrown(clip) || guards(clip) && !clip.endsWith("_down") || clip.equals("note_solo_in") || clip.equals("note_jet_in") || clip.startsWith("sonic_") && !clip.equals("sonic_stop");
    }

    /** Clips that also come without legs (client_data.py, UP). */
    private static boolean free(String clip) {
        return switch (clip) {
            case "leek_ready", "aura_ready", "to_aura", "to_leek", "note_tap_a", "note_tap_b", "note_solo_in", "note_solo", "note_solo_out", "chop_swing",
                 "return_39", "pearl_throw", "pearl_land", "encore", "slash_throw", "guard_in", "guard", "guard_hit", "guard_down" -> true;
            default -> false;
        };
    }

    /** Puts a body clip on him (null = none), from the tick it has reached. */
    private static void body(ClientLevel level, int entityId, String clip, Holder h, float at) {
        boolean same = clip == null ? h.body.isEmpty() : clip.equals(h.body);
        if (same && h.speed == h.bodySpeed) return;
        if (level == null || !(level.getEntity(entityId) instanceof Avatar avatar)) return;
        if (!(PlayerAnimationAccess.getPlayerAnimationLayer(avatar, LAYER) instanceof PlayerAnimationController c)) return;
        if (h.speed == 1) {                                  // a new one: the old may be in the middle of a tick
            c.removeModifierIf(m -> m instanceof SpeedModifier);
            c.addModifierLast(new SpeedModifier(1));
        }
        for (var m : c.getModifiers()) if (m instanceof SpeedModifier pacer) pacer.speed = h.speed;
        h.bodySpeed = h.speed;
        if (same) return;
        h.body = clip == null ? "" : clip;
        ClipController own = c instanceof ClipController k && BaseLayer.on(avatar) != null ? k : null;
        if (clip == null) {
            if (own != null) own.fadeOut(FADE);
            else c.stop();
            return;
        }
        Identifier id = Identifier.fromNamespaceAndPath("houseofel", "ducky_" + clip);
        if (own != null) {
            own.fadeTo(id, fade(clip), at);
            return;
        }
        c.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(fade(clip), EasingType.EASE_IN_OUT_SINE), id, true);
        if (at >= 1) c.triggerAnimation(id, at);              // the fade starts it at 0: go on from where he is
    }

    /** One of these clips holds his arms and body now. */
    public static boolean poses(int entityId) {
        Holder h = HOLDERS.get(entityId);
        return h != null && !h.body.isEmpty() && !HadalAnim.posing(entityId);   // on a friend's chain the Hadal Knell has his body
    }

    /** ... and stands him on legs of its own. */
    public static boolean upright(int entityId) {
        return poses(entityId) && !HOLDERS.get(entityId).body.endsWith("_up");
    }

    /** The clips turn his head with his body; where he looks comes on top. */
    public static void look(AvatarRenderState state, ModelPart head) {
        if (poses(state.id)) ScytheV2.turn(state, head, 1);
    }

    // ------------------------------------------------------------------------------------------------ drawing

    private static float now() {
        return ticks + Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }

    private static LeekDraw.Spot[] leek(LeekArt.Clip c, float time) {
        float t = c.tick(time);
        LeekDraw.Spot[] s = new LeekDraw.Spot[c.leek().length];
        for (int i = 0; i < s.length; i++) {
            s[i] = new LeekDraw.Spot();
            c.leek()[i].turn(t, s[i].turn);
            c.leek()[i].place(t, s[i].place);
            if (c.own()) s[i].size = LeekArt.OWN_SCALE;
        }
        return s;
    }

    /** Quaver's parts seen from his body (or his eye), or null while he is away. */
    private static LeekDraw.Spot[] quaver(LeekArt.Clip c, float time, Quaternionf headTurn, Vector3f head) {
        float t = c.tick(time);
        int i = Math.round(t), on = c.on()[Math.min(i, c.length())];
        if (on == LeekArt.AWAY) return null;
        int j = Math.min((int) t + 1, c.length());
        float at = c.on()[(int) t] == c.on()[j] ? t : i;      // changing over to his head or off it: no in-between
        LeekDraw.Spot[] s = new LeekDraw.Spot[c.quaver().length];
        float size = c.size()[(int) at] + (c.size()[Math.min((int) at + 1, c.length())] - c.size()[(int) at]) * (at - (int) at);
        for (int b = 0; b < s.length; b++) {
            s[b] = new LeekDraw.Spot();
            c.quaver()[b].turn(at, s[b].turn);
            c.quaver()[b].place(at, s[b].place);
            s[b].size = size * (c.own() ? LeekArt.QUAVER_OWN : LeekArt.QUAVER);
            if (on == LeekArt.HEAD) s[b].in(headTurn, head);
        }
        return s;
    }

    private static LeekDraw.Spot[] blend(LeekDraw.Spot[] from, LeekDraw.Spot[] to, float w) {
        if (from == null || to == null || from.length != to.length || w >= 1) return to;
        for (int i = 0; i < to.length; i++) to[i] = from[i].lerp(to[i], w);
        return to;
    }

    /** The halo turns about the leek, 9 degrees a tick. */
    private static void spin(LeekArt.Model m, LeekDraw.Spot[] s) {
        int i = m.find("halo");
        if (i < 0) return;
        Vector3f p = m.pivots()[i], at = s[i].at(p.x, p.y, p.z);
        s[i].turn.rotateY((float) Math.toRadians(now() * 9 % 360));
        s[i].place.set(at).sub(new Vector3f(p).mul(s[i].size).rotate(s[i].turn));
    }

    /**
     * Seen from outside: called for every arm that would show its item. true = drawn here, the item model must not be.
     */
    public static boolean outside(AvatarRenderState state, ItemStack stack, HumanoidArm arm, PlayerModel model, PoseStack pose, SubmitNodeCollector collector, int light) {
        Holder h = HOLDERS.get(state.id);
        int form = form(stack);
        if (form == 0 || arm != HumanoidArm.RIGHT || state.mainArm != HumanoidArm.RIGHT || h == null || h.clip == null || state.isBaby) return false;
        float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false), time = time(state.id, h, partial);
        float w = h.was == null ? 1 : Math.clamp(1 - (h.fade - partial) / fade(h.clip.name()), 0, 1);
        boolean aura = aura(h, time, form);
        LeekArt.Model shape = LeekArt.MODELS.get("aura");
        LeekDraw.Spot[] leek = leek(h.clip, time);
        if (h.was != null) leek = blend(leek(h.was, h.wasTime), leek, w);

        // his right arm as the game has it now -> the resting body the clips were measured on
        pose.pushPose();
        Matrix4f start = new Matrix4f(pose.last().pose());
        PoseStack hand = new PoseStack();
        model.translateToHand(state, HumanoidArm.RIGHT, hand);
        var rest = model.rightArm.getInitialPose();
        Matrix4f armAt = new Matrix4f(hand.last().pose());
        Quaternionf armTurn = armAt.getUnnormalizedRotation(new Quaternionf());
        // model space has x and y the other way round, and its zero at the neck: S (p - NECK) - shoulder, then the arm, then back
        Quaternionf flip = new Quaternionf().rotationZ((float) Math.PI);
        Vector3f arm0 = armAt.getTranslation(new Vector3f()).mul(16);
        for (LeekDraw.Spot s : leek) {
            s.place.sub(NECK).rotate(flip).sub(rest.x(), rest.y(), rest.z());
            s.turn.premul(flip);
            s.in(armTurn, arm0);                              // now in model space, 16 a block
        }
        pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
        if (!giant(h, time)) parts(h.clip, time, aura, leek, pose, collector, light, -1, 2);

        if (!state.isInvisible && !state.isSpectator) {
            boolean world = inWorld(state, start);
            if (world) hologram(h, time, aura, shape, leek, pose, collector);
            if (fits(state)) {
                Quaternionf headTurn = new Quaternionf().rotationZYX(model.head.zRot, model.head.yRot, model.head.xRot).mul(flip);
                Vector3f head = new Vector3f(model.head.x, model.head.y, model.head.z);
                float up = state.headEquipment.isEmpty() ? -1 : -.2f;     // the films' head was higher than a skin; on a helmet he stands on that
                Vector3f headAt = new Vector3f(NECK).negate().add(0, up, 0).rotate(headTurn).add(head);
                LeekDraw.Spot[] q = quaver(h.clip, time, headTurn, headAt, flip);
                if (h.was != null) q = blend(quaver(h.was, h.wasTime, headTurn, headAt, flip), q, w);
                LeekArt.Model bird = LeekArt.MODELS.get(aura ? "angel" : "quaver");
                if (q != null) LeekDraw.model(bird, all(q, bird), pose, collector, LeekDraw.glow(light, aura ? 5 : 2), -1, aura ? .45f : .3f, -1);
            }
        }
        pose.popPose();
        return true;
    }

    /** Quaver seen from the game's model: next to him he is measured from the ground between his feet. */
    private static LeekDraw.Spot[] quaver(LeekArt.Clip c, float time, Quaternionf headTurn, Vector3f head, Quaternionf flip) {
        float t = c.tick(time);
        int on = c.on()[Math.min(Math.round(t), c.length())];
        LeekDraw.Spot[] s = quaver(c, time, headTurn, head);
        if (s != null && on == LeekArt.FREE) {
            Vector3f ground = new Vector3f(NECK).negate().rotate(flip);
            for (LeekDraw.Spot x : s) x.in(flip, ground);
        }
        return s;
    }

    /** Where there is no room for him: lying flat, flying, asleep. */
    private static boolean fits(AvatarRenderState s) {
        return !s.isVisuallySwimming && !s.isFallFlying && !s.isAutoSpinAttack && s.swimAmount <= 0 && s.deathTime <= 0
                && !s.hasPose(Pose.SLEEPING) && s.parrotOnLeftShoulder == null && s.parrotOnRightShoulder == null;
    }

    /** Not the little figure in the inventory: there the eye is somewhere else. */
    private static boolean inWorld(AvatarRenderState s, Matrix4f start) {
        Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
        Vector3f at = start.getTranslation(new Vector3f());
        return at.distance((float) (s.x - cam.x), (float) (s.y - cam.y) + 1.2f, (float) (s.z - cam.z)) < 2.5f;
    }

    private static final float LATE = .8f, WIDER = 1.12f, SIZE = 1.5f;

    private static void hologram(Holder h, float time, boolean aura, LeekArt.Model shape, LeekDraw.Spot[] leek, PoseStack pose, SubmitNodeCollector collector) {
        Look look = look(h, time, aura);
        if (look.strength <= .02f) {
            h.late = null;
            return;
        }
        float now = now(), step = now - h.lateAt;
        if (h.late == null || h.late.length != leek.length || step > 10 || step < 0) {
            h.late = new LeekDraw.Spot[leek.length];
            for (int i = 0; i < leek.length; i++) h.late[i] = new LeekDraw.Spot().set(leek[i]);
        } else {
            float w = 1 - (float) Math.exp(-step / LATE);
            for (int i = 0; i < leek.length; i++) h.late[i].lerp(leek[i], w);
        }
        h.lateAt = now;
        LeekDraw.Spot stalk = h.late[0];
        Vector3f middle = stalk.at(0, LeekDraw.MIDDLE, 0);
        LeekDraw.Spot[] at = new LeekDraw.Spot[leek.length];
        for (int i = 0; i < at.length; i++) {
            LeekDraw.Spot s = at[i] = new LeekDraw.Spot().set(h.late[i]);
            if (shape.bones()[i].startsWith("leaf")) {        // its leaves swing a little wider, each about its own foot
                Vector3f foot = shape.pivots()[i], held = s.at(foot.x, foot.y, foot.z);
                Quaternionf bend = new Quaternionf(stalk.turn).conjugate().mul(s.turn);
                if (bend.w < 0) bend.mul(-1);
                org.joml.AxisAngle4f a = new org.joml.AxisAngle4f(bend);
                s.turn.set(stalk.turn).rotateAxis(a.angle * WIDER, a.x, a.y, a.z);
                s.place.set(held).sub(new Vector3f(foot).mul(s.size).rotate(s.turn));
            }
            s.place.sub(middle).mul(look.size).add(middle);
            s.size *= look.size;
        }
        LeekDraw.hologram(shape, leek, at, look.strength, now, pose, collector);
    }

    private record Look(float strength, float size) {
    }

    /** How strong and how big the hologram is at this moment of a clip. */
    private static Look look(Holder h, float t, boolean aura) {
        switch (h.clip.name()) {
            case "to_aura" -> {                               // it snaps in from outside, flickering
                float u = t - SWAP;
                return u < 0 ? NONE : new Look(line(u, 0, 1.5f, 4, 1.3f, 10, 1) * (u < 9 ? flicker(t, true) : 1), u < 2 ? line(u, 0, 3.2f, 2, 2.2f) : line(u, 2, 2.2f, 5, SIZE));
            }
            case "chop_stance" -> {                           // the leek has grown out of it
                return t > 3.6f ? NONE : new Look(line(t, 1, 1, 3.6f, 0), line(t, 0, SIZE, 3.6f, SIZE * 1.6f));
            }
            case "chop_swing" -> {
                return t < OWN_AGAIN ? NONE : new Look(line(t, OWN_AGAIN, 0, OWN_AGAIN + 7, 1), SIZE);
            }
            case "to_leek" -> {                               // and sinks back into the leek
                return t >= 37 ? NONE : new Look(line(t, 20, 1, 37, .35f) * (t > 20 ? flicker(t, false) : 1), line(t, 26, SIZE, 37, 1.02f));
            }
        }
        return aura ? new Look(1, SIZE) : NONE;
    }

    private static final Look NONE = new Look(0, SIZE);

    /** The films' flicker: a pattern, not chance, so everyone sees the same. */
    private static float flicker(float t, boolean on) {
        int k = ((int) (t * 1.5f) * 7 + 3) % 5;
        return (on ? k == 0 || k == 2 : k == 1) ? .25f : 1;
    }

    /** Straight lines through x, y, x, y ...; level outside them. */
    private static float line(float x, float... p) {
        for (int i = 0; i < p.length; i += 2) {
            if (x > p[i]) continue;
            return i == 0 ? p[1] : p[i - 1] + (p[i + 1] - p[i - 1]) * (x - p[i - 2]) / (p[i] - p[i - 2]);
        }
        return p[p.length - 1];
    }

    // ------------------------------------------------------------------------------------------------ one form into the other

    /** The tick of the flash, in both directions. */
    private static final int SWAP = 40;
    private static final int STALK = 0, LEAVES = 0x7F;        // bones: leek, roots, leaf0-4, and last the tag or the halo
    /** Ticks at which roots and leaf0 to leaf4 change, one by one. */
    private static final int[] TO_AURA = {4, 9, 21, 33, 27, 15}, TO_LEEK = {35, 32, 26, 20, 23, 29};
    private static final int HALO_OFF = 8;

    /** The tick of the Chop's swing on which the giant leek has shrunk back to the one in his hand. */
    private static final int OWN_AGAIN = 36;

    /** He holds the giant leek (the server's), or his own is in the air: not this one. */
    private static boolean giant(Holder h, float time) {
        return h.clip.name().equals("chop_stance") || h.clip.name().equals("pearl_throw") || h.clip.name().equals("slash_throw") && time >= GONE || h.clip.name().equals("chop_swing") && time < OWN_AGAIN;
    }

    /** Which form he holds: during the switch the clip decides, not the item, which comes when the server says so. */
    private static boolean aura(Holder h, float time, int form) {
        return switch (h.clip.name()) {
            case "to_aura" -> time >= SWAP;
            case "to_leek" -> time < SWAP;
            default -> form == 2;
        };
    }

    /** Draws the leek: all of one form, or during the switch some parts of each; the flash; the crackle on the plasma. */
    private static void parts(LeekArt.Clip c, float t, boolean aura, LeekDraw.Spot[] at, PoseStack pose, SubmitNodeCollector collector, int light, int up, int lines) {
        LeekArt.Model green = LeekArt.MODELS.get("leek"), plasma = LeekArt.MODELS.get("aura");
        LeekDraw.Spot[] halo = at.clone();
        int last = at.length - 1;
        if (!c.aura()) halo[last] = new LeekDraw.Spot().set(at[STALK]);          // the clip was made with the tag there
        spin(plasma, halo);
        LeekDraw.Spot[] tag = at.clone();
        if (c.aura()) tag[last] = at[STALK];
        int lit = aura ? LeekDraw.ALL : 0;
        boolean toAura = c.name().equals("to_aura"), toLeek = c.name().equals("to_leek");
        if (toAura && t < SWAP) {
            for (int i = 0; i < TO_AURA.length; i++) if (t >= TO_AURA[i]) lit |= 2 << i;
        } else if (toLeek && t < SWAP) {
            lit = LEAVES | (t < HALO_OFF ? 1 << last : 0);
            for (int i = 0; i < TO_LEEK.length; i++) if (t >= TO_LEEK[i]) lit &= ~(2 << i);
        }
        float flash = t - SWAP;
        if (toAura && flash >= 0 && flash < 1.4f || toLeek && flash >= 0 && flash < .7f) {
            LeekDraw.model(aura ? plasma : green, "white", LeekDraw.ALL, aura ? halo : tag, pose, collector, 0xF000F0, flash < .7f ? 0xFFFAFFFE : 0xFF86EEE2, 1, up);
            return;
        }
        int leaves = aura && !toLeek ? 0 : toLeek && t < SWAP ? LEAVES & ~lit : (1 << at.length) - 1 & ~lit;
        LeekDraw.model(green, green.texture(), leaves, tag, pose, collector, light, -1, 0, up);
        LeekDraw.model(plasma, plasma.texture(), lit, halo, pose, collector, LeekDraw.glow(light, 9), -1, .5f, up);
        if (aura) LeekDraw.crackle(toAura && flash < 20 ? lines + 1 : lines, at[STALK], now(), pose, collector, up);
    }

    /** One place per part of this model: what the clip was made without (the angel's halo) goes with his body. */
    private static LeekDraw.Spot[] all(LeekDraw.Spot[] at, LeekArt.Model m) {
        if (at.length >= m.bones().length) return at;
        LeekDraw.Spot[] s = java.util.Arrays.copyOf(at, m.bones().length);
        java.util.Arrays.fill(s, at.length, s.length, at[m.find("q_body")]);
        return s;
    }

    /**
     * In front of his own eye: true = drawn here. The hand comes up as the game does it when he takes the leek out; a
     * change of form while a skill runs does not send it down again.
     */
    public static boolean own(int entityId, ItemStack stack, InteractionHand hand, float lowered, PoseStack pose, SubmitNodeCollector collector, int light) {
        Holder h = HOLDERS.get(entityId);
        int form = form(stack);
        if (form == 0 || hand != InteractionHand.MAIN_HAND || h == null || h.clip == null || Minecraft.getInstance().player.getMainArm() != HumanoidArm.RIGHT) return false;
        LeekArt.Clip c = LeekArt.own(own(h.clip.name()));
        if (c == null) return false;
        float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false), time = time(entityId, h, partial);
        if (giant(h, time)) return true;                      // up there, and Quaver with it
        float w = h.was == null ? 1 : Math.clamp(1 - (h.fade - partial) / fade(h.clip.name()), 0, 1);
        boolean aura = aura(h, time, form);
        LeekDraw.Spot[] leek = leek(c, time), bird = quaver(c, time, null, null);
        LeekArt.Clip was = h.was == null ? null : LeekArt.own(own(h.was.name()));
        if (was != null) {
            leek = blend(leek(was, h.wasTime), leek, w);
            bird = blend(quaver(was, h.wasTime, null, null), bird, w);
        }
        LeekArt.Model small = LeekArt.MODELS.get(aura ? "angel" : "quaver");
        pose.pushPose();
        if (h.skill == null) pose.translate(0, -.6f * lowered, 0);
        pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
        parts(c, time, aura, leek, pose, collector, light, 1, 1);
        if (bird != null) LeekDraw.model(small, all(bird, small), pose, collector, LeekDraw.glow(light, aura ? 5 : 2), -1, aura ? .45f : .3f, 1);
        pose.popPose();
        return true;
    }

    /** The clip he sees himself for one the others see. */
    private static String own(String clip) {
        return switch (clip) {
            case "aura_ready" -> "aura_idle";
            case "note_tap_a", "note_tap_b" -> "note_tap";
            case "note_solo_in", "note_push" -> "note_solo";
            case "note_jet_in" -> "note_jet";
            case "note_solo_out", "note_jet_out", "note_jet_fall", "note_jet_land", "pearl_throw" -> "leek_ready";
            case "sonic_hop1_r", "sonic_hop1_l" -> "sonic_hop1";
            case "sonic_hop2_r", "sonic_hop2_l" -> "sonic_hop2";
            case "sonic_hop3_r", "sonic_hop3_l" -> "sonic_hop3";
            case "sonic_flip" -> "sonic_hop3";
            case "sonic_stop", "chop_stance", "chop_swing" -> "aura_idle";
            default -> clip;
        };
    }
}
