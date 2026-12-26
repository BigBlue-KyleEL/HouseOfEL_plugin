package com.houseofel.fabric.weapons;

import com.houseofel.fabric.base.BaseLayer;
import com.houseofel.fabric.base.BaseMovement;
import com.zigythebird.playeranim.animation.PlayerAnimResources;
import com.zigythebird.playeranim.animation.PlayerAnimationController;
import com.zigythebird.playeranim.animation.PlayerRawAnimationBuilder;
import com.zigythebird.playeranim.api.PlayerAnimationAccess;
import com.zigythebird.playeranim.api.PlayerAnimationFactory;
import com.zigythebird.playeranimcore.animation.layered.modifier.AbstractFadeModifier;
import com.zigythebird.playeranimcore.animation.layered.modifier.AdjustmentModifier;
import com.zigythebird.playeranimcore.easing.EasingType;
import com.zigythebird.playeranimcore.enums.PlayState;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.Entity;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * House of EL weapons on Java (ported from the weapon-visuals spike's hel_tp 0.3.2, approved 2026-11-04).
 * <ul>
 *   <li>Body animations through Player Animation Library. Better Combat installed (the modpack has it): its two-handed
 *       scythe pose and its horizontal slashes, played from Better Combat's own jar (All Rights Reserved - never
 *       copied). Otherwise Kyle's Blockbench clips (assets/houseofel/player_animations/scythe.json).</li>
 *   <li>Per-frame two-handed grip, back carry when relaxed ({@link Grip}, the mixins), Eclipse aura
 *       ({@link EclipseAura}), Normal/Eclipse transform and hit sparks ({@link EclipseTransform}).</li>
 * </ul>
 * Server -> client: houseofel:weapon (HEL-Weapons ClientChannel: op 1 = entity id + clip, op 2 = spark). The old spike
 * channel hel:tp (entity id + clip) is still understood so the dev server's /spike scythes keep animating.
 * Registering houseofel:weapon is also how the server knows this mod is installed.
 */
public final class WeaponClient {

    /**
     * houseofel:weapon. op 1: anim (VarInt entity id, String clip); op 2: spark (float x, y, z, byte form);
     * op 3: own Umbra bar (float value = x, float max = y, byte form; max 0 hides it);
     * op 4: Pact link (VarInt entity id, byte cubes = a (0 removes it), byte form);
     * op 5: Pact pulse (VarInt from entity id, VarInt to entity id = a, byte form, byte travel ticks = b);
     * op 6: camera (byte mode = a: 1 third person for ducky's Chop stance, 0 back to his own; ChopCamera);
     * op 7: a heavy thud near him (byte strength 0..100 = a; Thump);
     * op 8: KyutiCorgi's Wind Gauge (float value = x, float max = y, byte 1 while Eye of the Storm runs; max 0 hides it).
     * Unknown ops (a newer server) are skipped whole.
     */
    public record WeaponPayload(byte op, int entityId, String clip, float x, float y, float z, boolean eclipse, int a, int b)
            implements CustomPacketPayload {
        WeaponPayload(byte op, int entityId, String clip, float x, float y, float z, boolean eclipse) {
            this(op, entityId, clip, x, y, z, eclipse, 0, 0);
        }

        public static final Type<WeaponPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("houseofel", "weapon"));
        public static final StreamCodec<RegistryFriendlyByteBuf, WeaponPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeByte(p.op);
                    if (p.op == 1) {
                        buf.writeVarInt(p.entityId);
                        buf.writeUtf(p.clip);
                    } else if (p.op == 3 || p.op == 8) {
                        buf.writeFloat(p.x);
                        buf.writeFloat(p.y);
                        buf.writeByte(p.eclipse ? 1 : 0);
                    } else if (p.op == 4) {
                        buf.writeVarInt(p.entityId);
                        buf.writeByte(p.a);
                        buf.writeByte(p.eclipse ? 1 : 0);
                    } else if (p.op == 6 || p.op == 7) {
                        buf.writeByte(p.a);
                    } else if (p.op == 5) {
                        buf.writeVarInt(p.entityId);
                        buf.writeVarInt(p.a);
                        buf.writeByte(p.eclipse ? 1 : 0);
                        buf.writeByte(p.b);
                    } else {
                        buf.writeFloat(p.x);
                        buf.writeFloat(p.y);
                        buf.writeFloat(p.z);
                        buf.writeByte(p.eclipse ? 1 : 0);
                    }
                },
                buf -> {
                    byte op = buf.readByte();
                    if (op == 1) return new WeaponPayload(op, buf.readVarInt(), buf.readUtf(), 0, 0, 0, false);
                    if (op == 2) return new WeaponPayload(op, 0, "", buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readByte() != 0);
                    if (op == 3 || op == 8) return new WeaponPayload(op, 0, "", buf.readFloat(), buf.readFloat(), 0, buf.readByte() != 0);
                    if (op == 4) {
                        int id = buf.readVarInt(), cubes = buf.readByte();
                        return new WeaponPayload(op, id, "", 0, 0, 0, buf.readByte() != 0, cubes, 0);
                    }
                    if (op == 5) {
                        int from = buf.readVarInt(), to = buf.readVarInt();
                        boolean eclipse = buf.readByte() != 0;
                        return new WeaponPayload(op, from, "", 0, 0, 0, eclipse, to, buf.readByte());
                    }
                    if (op == 6 || op == 7) return new WeaponPayload(op, 0, "", 0, 0, 0, false, buf.readByte(), 0);
                    buf.skipBytes(buf.readableBytes());   // a newer server's op: ignore it
                    return new WeaponPayload(op, 0, "", 0, 0, 0, false);
                });

        @Override
        public Type<WeaponPayload> type() {
            return TYPE;
        }
    }

    /** The spike's hel:tp (entity id + clip), dev server only. */
    public record SpikeTpPayload(int entityId, String clip) implements CustomPacketPayload {
        public static final Type<SpikeTpPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("hel", "tp"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SpikeTpPayload> CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeVarInt(p.entityId); buf.writeUtf(p.clip); },
                buf -> new SpikeTpPayload(buf.readVarInt(), buf.readUtf()));

        @Override
        public Type<SpikeTpPayload> type() {
            return TYPE;
        }
    }

    /** houseofel:hadal_v2 carries nothing: registering it tells the server that this mod has all the Hadal Knell's moves. */
    public record HadalMoves() implements CustomPacketPayload {
        public static final Type<HadalMoves> TYPE = new Type<>(Identifier.fromNamespaceAndPath("houseofel", "hadal_v2"));
        public static final StreamCodec<RegistryFriendlyByteBuf, HadalMoves> CODEC = StreamCodec.of((buf, p) -> { }, buf -> {
            buf.skipBytes(buf.readableBytes());
            return new HadalMoves();
        });

        @Override
        public Type<HadalMoves> type() {
            return TYPE;
        }
    }

    /** our layer on every player; 1500+ = important gameplay animation (PAL docs) */
    private static final Identifier LAYER = Identifier.fromNamespaceAndPath("houseofel", "weapon");
    private static final Set<String> LOOPS = Set.of("idle_ready", "idle_relaxed", "staff_idle", "staff_point", "v2_ready", "v2_ready_up", "v2_run");
    private static final int FADE_TICKS = 3;     // Bedrock's runtime blend is 0.15 s
    /** On the base movement (Kyle's part 3): between standing, walking, running and drawing; from a hit back; the weapon put away. */
    private static final int SOFT_TICKS = 5, BACK_TICKS = 4, OFF_TICKS = 4;
    /** The server ends her run the moment she leaves the ground: through a sprint jump it goes on this long. Player -> ticks so far. */
    private static final int LEAP_TICKS = 16, LANDED_TICKS = 6;
    private static final Map<Integer, int[]> LEAPS = new HashMap<>();
    private static final Map<Integer, String> CURRENT = new HashMap<>();

    /**
     * Kyle's Hadal Knell (0.4.2): body clips with the held anchor in them (hadal_knell.json). They begin and end in
     * {@link HadalHold}'s carry pose, so they start without a fade, and HadalHold keeps its hands off while one is on.
     * "hadal_ready" is no clip: the server says once per connection that it plays them.
     */
    private static final String HADAL = "hadal_";
    private static boolean hadalServer;
    /** Ticks until a clip lets go by itself, should the server's "off" never arrive (it comes after 30). */
    private static final int HADAL_LET_GO = 45;
    private static final Map<Integer, Integer> HADAL_LEFT = new HashMap<>();

    private static final boolean BC_LOADED = FabricLoader.getInstance().isModLoaded("bettercombat");
    /** Our own clips by default since 0.4.0 (Kyle 2026-12-19: his own cleave instead); /hoel style bettercombat switches. */
    private static boolean betterCombat = false;
    private static final Identifier BC_POSE = Identifier.fromNamespaceAndPath("bettercombat", "pose_two_handed_scythe");
    /** 0 = two_handed_slash_horizontal_right (right -> left), 1 = _left (left -> right) */
    private static final Identifier[] BC_SLASH = {
            Identifier.fromNamespaceAndPath("bettercombat", "two_handed_slash_horizontal_right"),
            Identifier.fromNamespaceAndPath("bettercombat", "two_handed_slash_horizontal_left")};
    /** spike channel only: it sends a plain "swing", so the side alternates here */
    private static final Map<Integer, Integer> SPIKE_SIDE = new HashMap<>();

    private WeaponClient() {
    }

    public static void init() {
        BaseMovement.init();
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER, 1500, avatar -> {
            ClipController c = new ClipController(avatar, (controller, state, setter) -> PlayState.STOP);
            AdjustmentModifier grip = new AdjustmentModifier(name -> betterCombat && !hadalOn(avatar.getId()) && !ScytheV2.clip(CURRENT.get(avatar.getId())) && name.equals("right_item")
                    ? Grip.modifier() : Optional.empty());
            grip.fadeIn = false;                             // BC slashes have a 9-tick beginTick: keep the grip fixed
            grip.fadeOut = false;
            c.addModifierBefore(grip);
            return c;
        });
        Grip.load();
        PayloadTypeRegistry.clientboundPlay().register(WeaponPayload.TYPE, WeaponPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(SpikeTpPayload.TYPE, SpikeTpPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(WeaponPayload.TYPE, (p, ctx) -> {
            if (p.op() == 1) play(p.entityId(), p.clip());
            else if (p.op() == 2) EclipseTransform.spark(p.x(), p.y(), p.z(), p.eclipse());
            else if (p.op() == 3) UmbraHud.update(p.x(), p.y(), p.eclipse());
            else if (p.op() == 8) WindHud.update(p.x(), p.y(), p.eclipse());   // KyutiCorgi's Wind Gauge
            else if (p.op() == 4) PactLinks.link(p.entityId(), p.a(), p.eclipse());
            else if (p.op() == 5) PactLinks.pulse(p.entityId(), p.a(), p.eclipse(), p.b());
            else if (p.op() == 6) ChopCamera.apply(p.a());
            else if (p.op() == 7) Thump.kick(p.a());
        });
        ScytheV2.init();
        LeekV2.init();
        HadalAnim.init();
        NaraAnim.init();
        WindAnim.init();
        PayloadTypeRegistry.clientboundPlay().register(HadalMoves.TYPE, HadalMoves.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(HadalMoves.TYPE, (p, ctx) -> { });
        PackModels.init();
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            for (Integer id : HADAL_LEFT.isEmpty() ? java.util.List.<Integer>of() : java.util.List.copyOf(HADAL_LEFT.keySet())) {
                if (HADAL_LEFT.merge(id, -1, Integer::sum) <= 0) play(id, "off");
            }
            leaps(mc);
        });
        ChopCamera.init();
        HadalInput.init();
        ClientPlayNetworking.registerGlobalReceiver(SpikeTpPayload.TYPE, (p, ctx) -> {
            String clip = p.clip();
            if (clip.equals("swing")) clip = SPIKE_SIDE.merge(p.entityId(), 1, (a, b) -> 1 - a) == 0 ? "swing_right" : "swing_left";
            play(p.entityId(), clip);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            CURRENT.clear();
            HADAL_LEFT.clear();
            LEAPS.clear();
            hadalServer = false;
            SPIKE_SIDE.clear();
            ScytheV2.clear();
            LeekV2.clear();
            HadalAnim.clear();
            NaraAnim.clear();
            WindAnim.clear();
            UmbraHud.clear();
            WindHud.clear();
            PactLinks.clear();
        });
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, ctx) -> dispatcher.register(
                ClientCommands.literal("hoel").then(ClientCommands.literal("style")
                                .then(ClientCommands.literal("house").executes(s -> style(s.getSource(), false)))
                                .then(ClientCommands.literal("bettercombat").executes(s -> style(s.getSource(), true))))
                        .then(BaseMovement.command())
                        .then(Grip.command())));
        EclipseTransform.init();
        UmbraHud.init();
        WindHud.init();
        PactLinks.init();
    }

    private static int style(FabricClientCommandSource source, boolean bc) {
        if (bc && !BC_LOADED) {
            source.sendError(Component.literal("Better Combat is not installed in this game."));
            return 0;
        }
        betterCombat = bc;
        CURRENT.clear();
        source.sendFeedback(Component.literal("Weapon animations: " + (bc ? "Better Combat" : "House of EL (Kyle's clips)")
                + " - takes effect on the next draw/swing."));
        return 1;
    }

    /** One of our own clips holds this player's arms (all but the put-away hold). */
    public static boolean posesArms(int entityId) {
        if (HadalAnim.posing(entityId) || (NaraAnim.posing(entityId) || WindAnim.posing(entityId))) return true;
        String clip = CURRENT.get(entityId);
        return clip != null && (!betterCombat || clip.startsWith("staff_") || ScytheV2.clip(clip) || clip.startsWith(HADAL)) && !clip.equals("idle_relaxed") && !clip.equals("none") && !clip.equals("pose");
    }

    /** ... and the body too. */
    public static boolean posesBody(int entityId) {
        return HadalAnim.posing(entityId) || (NaraAnim.posing(entityId) || WindAnim.posing(entityId)) || posesArms(entityId) && (CURRENT.get(entityId).startsWith("swing_") || CURRENT.get(entityId).startsWith("staff_") || CURRENT.get(entityId).startsWith(HADAL) || ScytheV2.clip(CURRENT.get(entityId)));
    }

    /** The clip on this player now, null = none. */
    static String current(int entityId) {
        return CURRENT.get(entityId);
    }

    private static boolean hadalOn(int entityId) {
        String clip = CURRENT.get(entityId);
        return clip != null && clip.startsWith(HADAL);
    }

    /** A Hadal Knell clip is really running on this player: it places his arms and the anchor, HadalHold must not. */
    public static boolean hadalPosing(int entityId) {
        if (HadalAnim.posing(entityId)) return true;
        if (!hadalOn(entityId)) return false;
        var level = Minecraft.getInstance().level;           // asked per frame, but only for who holds the anchor
        return level != null && level.getEntity(entityId) instanceof Avatar avatar
                && PlayerAnimationAccess.getPlayerAnimationLayer(avatar, LAYER) instanceof PlayerAnimationController c && c.isActive();
    }

    /** ... and it stands him on legs of its own (the clips named _walk leave them to the game). */
    public static boolean hadalPosesLegs(int entityId) {
        if (HadalAnim.posing(entityId)) return HadalAnim.posesLegs(entityId);
        return hadalPosing(entityId) && !CURRENT.get(entityId).endsWith("_walk");
    }

    /** A clip of the Hadal Knell, of Narashi or of KyutiCorgi has all of this player: head and arms too, some also the legs. */
    public static boolean wholeBody(int entityId) {
        return hadalPosing(entityId) || (NaraAnim.posing(entityId) || WindAnim.posing(entityId));
    }

    public static boolean wholeBodyLegs(int entityId) {
        return hadalPosing(entityId) ? hadalPosesLegs(entityId) : NaraAnim.posesLegs(entityId) || WindAnim.posesLegs(entityId);
    }

    /** This server plays the bash as a clip: the mod's own heave on the click would only show for the length of the ping. */
    static boolean hadalServer() {
        return hadalServer;
    }

    /** Better Combat mode and one of its animations is on this player (the weapon is out) */
    static boolean betterCombatPosing(int entityId) {
        return betterCombat && "pose".equals(CURRENT.get(entityId));
    }

    /** Better Combat mode, weapon held but calm (sheathed/relaxed: BC has no animation): worn on the back, hand free */
    public static boolean onBack(int entityId) {
        return betterCombat && "none".equals(CURRENT.get(entityId));
    }

    /** which Better Combat animation is on this player: 0 = first slash, 1 = second (mirrored) slash, 2 = held pose */
    static int bcPhase(int entityId) {
        var level = Minecraft.getInstance().level;
        if (level == null || !(level.getEntity(entityId) instanceof Avatar avatar)) return 2;
        if (!(PlayerAnimationAccess.getPlayerAnimationLayer(avatar, LAYER) instanceof PlayerAnimationController c)) return 2;
        var current = c.getCurrentAnimationInstance();
        if (current == null) return 2;
        if (current == PlayerAnimResources.getAnimationOptional(BC_SLASH[1]).orElse(null)) return 1;
        if (current == PlayerAnimResources.getAnimationOptional(BC_SLASH[0]).orElse(null)) return 0;
        return 2;
    }

    /** A sprint jump keeps the run going: only when she stays up, stops sprinting or stands on the ground without a new word is it over. */
    private static void leaps(Minecraft mc) {
        if (LEAPS.isEmpty()) return;
        for (Integer id : java.util.List.copyOf(LEAPS.keySet())) {
            int[] n = LEAPS.get(id);                         // {in the air, back on the ground}
            Entity e = mc.level == null ? null : mc.level.getEntity(id);
            BaseLayer base = e instanceof Avatar a ? BaseLayer.on(a) : null;
            boolean air = base != null && base.mover().flying();
            n[air ? 0 : 1]++;
            if (base != null && e.isSprinting() && n[0] < LEAP_TICKS && n[1] < LANDED_TICKS) continue;
            LEAPS.remove(id);
            play(id, "v2_ready_up", true);
        }
    }

    private static void play(int entityId, String clip) {
        play(entityId, clip, false);
    }

    private static void play(int entityId, String clip, boolean leapt) {
        if (clip.startsWith(HADAL)) {
            hadalServer = true;
            if (clip.equals("hadal_ready")) return;
            if (clip.equals("hadal_carry")) {                // sent right after it by a server that plays all the moves (0.4.5)
                HadalAnim.hello();
                return;
            }
            if (!clip.startsWith("hadal_heavy_bash")) HadalAnim.hello();   // only such a server sends any other: the greeting got lost
        }
        var level = Minecraft.getInstance().level;
        Entity e = level == null ? null : level.getEntity(entityId);
        if (e instanceof Avatar a && HadalAnim.play(a, clip) && clip.startsWith(HADAL)) {
            if (CURRENT.containsKey(entityId)) play(entityId, "off_other");   // another weapon's clip underneath
            return;
        }
        if (clip.startsWith(NaraAnim.PREFIX)) {
            if (e instanceof Avatar a && NaraAnim.play(a, clip) && CURRENT.containsKey(entityId)) play(entityId, "off_other");
            return;
        }
        if (clip.startsWith(WindAnim.PREFIX)) {
            if (e instanceof Avatar a && WindAnim.play(a, clip) && CURRENT.containsKey(entityId)) play(entityId, "off_other");
            return;
        }
        if (clip.equals("off") && e instanceof Avatar a) {
            NaraAnim.off(a);
            WindAnim.off(a);
        }
        if (clip.equals("off_other") || clip.equals("hadal_off")) clip = "off";
        if (clip.indexOf('@') >= 0) clip = clip.substring(0, clip.indexOf('@'));   // a direction is no part of a clip's id (it threw him out)
        HADAL_LEFT.remove(entityId);                         // whatever comes now replaces it
        if (clip.equals("off") && !(e instanceof Avatar)) CURRENT.remove(entityId);
        if (!(e instanceof Avatar avatar)) return;          // not loaded here; held idles are re-sent every 2 s
        if (!(PlayerAnimationAccess.getPlayerAnimationLayer(avatar, LAYER) instanceof PlayerAnimationController c)) return;
        String was = CURRENT.get(entityId);
        boolean running = was != null && c.isActive();
        ClipController own = c instanceof ClipController k && BaseLayer.on(avatar) != null ? k : null;
        if (own != null && !leapt && running && clip.equals("v2_ready_up") && "v2_run".equals(was) && avatar.isSprinting()) {
            LEAPS.putIfAbsent(entityId, new int[2]);
            return;
        }
        LEAPS.remove(entityId);
        if (clip.equals("off")) {
            CURRENT.remove(entityId);
            ScytheV2.started(entityId, false);
            if (running && own != null) own.fadeOut(OFF_TICKS);
            else if (running) c.stop();                      // the weapon has left the hand: no blend needed
            return;
        }
        if (clip.startsWith(HADAL)) {
            if (!c.triggerAnimation(Identifier.fromNamespaceAndPath("houseofel", clip))) return;   // a clip this mod doesn't have
            CURRENT.put(entityId, clip);
            ScytheV2.started(entityId, false);
            HADAL_LEFT.put(entityId, HADAL_LET_GO);
            return;
        }
        if (betterCombat) clip = ScytheV2.inBetterCombat(clip);
        if (betterCombat && !clip.startsWith("staff_") && !ScytheV2.clip(clip)) {
            playBetterCombat(entityId, clip, c, was, running);
            return;
        }
        String house = clip.equals("swing") ? "swing_right" : clip;
        if (running && house.equals(was) && LOOPS.contains(house)) return;   // re-sent held idle: keep it steady
        Identifier id = Identifier.fromNamespaceAndPath("houseofel", house);
        // The scythe's clips chain (each starts where the previous ends), so switch directly; blend out of vanilla, into
        // a forehand (the swing before it may still be on its way back) and between the staff's two holds.
        boolean chained = running && !ScytheV2.clip(house) && !ScytheV2.clip(was) && !house.startsWith("staff_") && !house.startsWith("swing_right") && !house.equals("idle_ready")
                && !(was != null && (was.startsWith("staff_") || was.startsWith(HADAL)));
        int soft = !ScytheV2.clip(house) || !LOOPS.contains(house) ? FADE_TICKS : was == null || LOOPS.contains(was) ? SOFT_TICKS : BACK_TICKS;
        boolean ok = chained ? c.triggerAnimation(id) : own != null ? own.fadeTo(id, soft)
                : c.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(FADE_TICKS, EasingType.EASE_IN_OUT_SINE), id, true);
        if (ok) {
            CURRENT.put(entityId, house);
            ScytheV2.started(entityId, ScytheV2.clip(house));
        }
    }

    /** BC has a held pose and slashes only: draw -> pose, swing -> that slash then pose, sheathe -> back to vanilla. */
    private static void playBetterCombat(int entityId, String clip, PlayerAnimationController c, String was, boolean running) {
        AbstractFadeModifier fade = AbstractFadeModifier.standardFadeIn(FADE_TICKS, EasingType.EASE_IN_OUT_SINE);
        if (c instanceof ClipController own) own.others(BC_POSE, FADE_TICKS);
        switch (clip) {
            case "unsheathe", "idle_ready" -> {
                if (running && "pose".equals(was)) return;   // already posed, or a slash that ends in the pose
                c.replaceAnimationWithFade(fade, PlayerRawAnimationBuilder.begin().thenLoop(BC_POSE).build(), true);
                CURRENT.put(entityId, "pose");
            }
            case "swing_right", "swing_left", "swing_right_slow", "swing_left_slow" -> {
                // the server picks the side from the combo step (hit 1 right -> left, hit 2 left -> right)
                Identifier slash = BC_SLASH[clip.startsWith("swing_left") ? 1 : 0];
                c.replaceAnimationWithFade(fade, PlayerRawAnimationBuilder.begin().thenPlay(slash).thenLoop(BC_POSE).build(), true);
                CURRENT.put(entityId, "pose");               // the server's idle_ready after the swing is a no-op
            }
            default -> {                                     // sheathe / idle_relaxed: BC has none, back to vanilla
                if (running) c.stop();                       // PAL ignores a fade to null
                CURRENT.put(entityId, "none");
            }
        }
    }
}
