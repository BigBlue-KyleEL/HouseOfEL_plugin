package com.houseofel.fabric.weapons;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * Kyle's Hadal Knell, left click (Kyle 2026-12-16):
 * <ul>
 *   <li>"Fast left clicks still attack early": the item's minimum attack charge (HEL-Weapons) makes one click one hit;
 *       a click on a block didn't restart that cooldown, so it swung again at once. It does now (blockClick). 0.3.7 had
 *       its own click timer on top, which ate clicks the game then refused too: dead clicks for seconds (0.3.8).</li>
 *   <li>Holding left click keeps the thrown anchor spinning. Minecraft never tells the server that a button is held, so
 *       this does: houseofel:weapon_input, one byte, 1 = down (repeated twice a second), 0 = let go.</li>
 *   <li>ducky's leek in Aura Mode is held the same way for its guard (0.5.9), and digs nothing either.</li>
 * </ul>
 */
public final class HadalInput {
    private static final Identifier ANCHOR = Identifier.fromNamespaceAndPath("hel_weapons", "hadal_knell"),
            CHAIN = Identifier.fromNamespaceAndPath("hel_weapons", "hadal_chain"),
            AURA = Identifier.fromNamespaceAndPath("hel_weapons", "ducky_aura_v2");

    public record Held(boolean down) implements CustomPacketPayload {
        public static final Type<Held> TYPE = new Type<>(Identifier.fromNamespaceAndPath("houseofel", "weapon_input"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Held> CODEC = StreamCodec.of(
                (buf, p) -> buf.writeByte(p.down ? 1 : 0), buf -> new Held(buf.readByte() == 1));

        @Override
        public Type<Held> type() {
            return TYPE;
        }
    }

    private static boolean sent;
    private static int ticks;

    private HadalInput() {
    }

    public static void init() {
        PayloadTypeRegistry.serverboundPlay().register(Held.TYPE, Held.CODEC);
        ClientTickEvents.END_CLIENT_TICK.register(HadalInput::tick);
    }

    private static Identifier held(Minecraft mc) {
        if (mc.player == null) return null;
        ItemStack stack = mc.player.getMainHandItem();
        Identifier model = stack.isEmpty() ? null : stack.get(DataComponents.ITEM_MODEL);
        return ANCHOR.equals(model) || CHAIN.equals(model) || AURA.equals(model) ? model : null;
    }

    private static void tick(Minecraft mc) {
        if (mc.player == null) {
            sent = false;
            return;
        }
        // isDown is false while a screen is open
        Identifier held = held(mc);
        boolean down = (CHAIN.equals(held) || AURA.equals(held)) && mc.options.keyAttack.isDown();
        if (down == sent && !(down && ++ticks >= 8)) return;
        ticks = 0;
        sent = down;
        if (ClientPlayNetworking.canSend(Held.TYPE)) ClientPlayNetworking.send(new Held(down));
    }

    /** A left click on a block with it in hand: the game doesn't restart the attack cooldown for a block hit, so the
     *  next click could swing again at once. It does now, like a hit. */
    public static void blockClick(Minecraft mc) {
        if (held(mc) != null && mc.hitResult != null && mc.hitResult.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
            mc.player.resetAttackStrengthTicker();
            if (mc.gameMode != null) mc.gameMode.stopDestroyBlock();   // and no digging starts: while "digging", right click does nothing
        }
    }

    /** With it in hand, holding left click on a block doesn't dig (that swung the arm over and over); letting go still
     *  runs the game's own end of digging. */
    public static boolean noDigging(Minecraft mc, boolean down) {
        if (held(mc) == null) return false;
        if (!down) return false;                            // let go: the game ends any digging (0.3.7/0.3.8 skipped that: right click went dead)
        if (mc.gameMode != null) mc.gameMode.stopDestroyBlock();
        return true;
    }
}
