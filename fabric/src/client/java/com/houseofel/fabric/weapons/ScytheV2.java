package com.houseofel.fabric.weapons;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * miriyoku's scythe V2 (0.4.3): the whole body moves in her clips ("v2_..."), head and legs too; "_up" ones leave the
 * legs to the game. Registering houseofel:scythe_v2 tells the server this mod has them. The server draws the effects
 * with item displays; for other players it also sends the glowing / breaking scythe as their held item. For your own
 * character it sends the frame here instead, so your real item is never touched.
 */
public final class ScytheV2 {
    /** op 1: int frame of the item hel_weapons:fx/v2/hand in your own hand (seen from outside), -1 = the real item. */
    public record Payload(byte op, int frame) implements CustomPacketPayload {
        public static final Type<Payload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("houseofel", "scythe_v2"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Payload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeByte(p.op);
                    buf.writeInt(p.frame);
                },
                buf -> {
                    byte op = buf.readByte();
                    if (op == 1) return new Payload(op, buf.readInt());
                    buf.skipBytes(buf.readableBytes());       // a newer server's op: ignore it
                    return new Payload(op, 0);
                });

        @Override
        public Type<Payload> type() {
            return TYPE;
        }
    }

    private static final Identifier HAND = Identifier.fromNamespaceAndPath("hel_weapons", "fx/v2/hand");
    private static final double FADE_MS = 150;
    /** When a player's first V2 clip in a row began (the library blends it in over 3 ticks). */
    private static final Map<Integer, Long> SINCE = new HashMap<>();
    private static int frame = -1;
    private static boolean seen;

    private ScytheV2() {
    }

    static void init() {
        PayloadTypeRegistry.clientboundPlay().register(Payload.TYPE, Payload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(Payload.TYPE, (p, ctx) -> {
            if (p.op() == 1) frame = p.frame();
        });
    }

    static void clear() {
        frame = -1;
        seen = false;
        SINCE.clear();
        FinishedPose.clear();
    }

    static boolean clip(String name) {
        return name != null && name.startsWith("v2_");
    }

    /** This server plays the V2 transformation: the mod's own old one stays away. */
    static boolean active() {
        return seen;
    }

    static void started(int entityId, boolean v2) {
        if (!v2) {
            SINCE.remove(entityId);
            return;
        }
        seen = true;
        SINCE.putIfAbsent(entityId, System.currentTimeMillis());
    }

    /** /hoel style bettercombat: its own pose and slashes; the skills have no Better Combat version. */
    static String inBetterCombat(String clip) {
        return switch (clip) {
            case "v2_ready", "v2_ready_up", "v2_run" -> "idle_ready";
            case "v2_hit1", "v2_hit1_up" -> "swing_right";
            case "v2_hit2", "v2_hit2_up" -> "swing_left";
            default -> clip;
        };
    }

    /** A clip that moves the legs too: shown upright, also while the sneak key is down (Twin Rifts is cut sneaking). */
    public static boolean upright(int entityId) {
        String c = WeaponClient.current(entityId);
        return clip(c) && !c.endsWith("_up");
    }

    /** One of her V2 clips is on this player. */
    public static boolean places(int entityId) {
        return clip(WeaponClient.current(entityId));
    }

    /** The clips turn the head with the body; where the player looks comes on top, as on Bedrock. */
    public static void look(AvatarRenderState state, ModelPart head) {
        Long t = SINCE.get(state.id);
        if (t == null || !clip(WeaponClient.current(state.id))) return;
        turn(state, head, (float) Math.clamp((System.currentTimeMillis() - t) / FADE_MS, 0, 1));
    }

    static void turn(AvatarRenderState state, ModelPart head, float w) {
        Vector3f a = new Quaternionf().rotationZYX(head.zRot, head.yRot, head.xRot)
                .rotateY((float) Math.toRadians(state.yRot) * w).rotateX((float) Math.toRadians(state.xRot) * w).getEulerAnglesZYX(new Vector3f());
        head.xRot = a.x;
        head.yRot = a.y;
        head.zRot = a.z;
    }

    /** Your own scythe, seen from outside, glows and breaks up like everyone else sees it. */
    public static void hand(LivingEntity entity, ArmedEntityRenderState state, ItemModelResolver models) {
        if (frame < 0 || entity != Minecraft.getInstance().player || entity.getMainArm() != HumanoidArm.RIGHT) return;
        ItemStack stack = entity.getMainHandItem();
        if (!WeaponModels.isNormal(stack.get(DataComponents.ITEM_MODEL)) && !WeaponModels.isEclipse(stack.get(DataComponents.ITEM_MODEL))) return;
        stack = stack.copy();
        stack.set(DataComponents.ITEM_MODEL, HAND);
        stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of((float) frame), List.of(), List.of(), List.of()));
        models.updateForLiving(state.rightHandItemState, stack, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, entity);
        state.rightHandItemStack = stack;
    }
}
