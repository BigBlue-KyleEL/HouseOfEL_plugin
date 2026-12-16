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
 *   <li>"Fast left clicks still attack early": vanilla lets a click on a block, or one made half way through a swing,
 *       start the arm swing again although the server's next hit isn't due. A click before that does nothing here.</li>
 *   <li>Holding left click keeps the thrown anchor spinning. Minecraft never tells the server that a button is held, so
 *       this does: houseofel:weapon_input, one byte, 1 = down (repeated twice a second), 0 = let go.</li>
 * </ul>
 */
public final class HadalInput {
    private static final Identifier ANCHOR = Identifier.fromNamespaceAndPath("hel_weapons", "hadal_knell"),
            CHAIN = Identifier.fromNamespaceAndPath("hel_weapons", "hadal_chain");
    /** A little over HEL-Weapons' cooldowns (heavy-bash 1500 ms, wrecking-swing 3300 ms), so an allowed click always hits. */
    private static final long BASH_MS = 1560, SWING_MS = 3360;

    public record Held(boolean down) implements CustomPacketPayload {
        public static final Type<Held> TYPE = new Type<>(Identifier.fromNamespaceAndPath("houseofel", "weapon_input"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Held> CODEC = StreamCodec.of(
                (buf, p) -> buf.writeByte(p.down ? 1 : 0), buf -> new Held(buf.readByte() == 1));

        @Override
        public Type<Held> type() {
            return TYPE;
        }
    }

    private static long bashed, swung;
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
        return ANCHOR.equals(model) || CHAIN.equals(model) ? model : null;
    }

    private static void tick(Minecraft mc) {
        if (mc.player == null) {
            sent = false;
            return;
        }
        // isDown is false while a screen is open
        boolean down = CHAIN.equals(held(mc)) && mc.options.keyAttack.isDown();
        if (down == sent && !(down && ++ticks >= 8)) return;
        ticks = 0;
        sent = down;
        if (ClientPlayNetworking.canSend(Held.TYPE)) ClientPlayNetworking.send(new Held(down));
    }

    /** A left click just came in. @return true = not yet: no swing, no attack. */
    public static boolean tooEarly(Minecraft mc) {
        Identifier model = held(mc);
        if (model == null) return false;
        long now = System.currentTimeMillis();
        if (ANCHOR.equals(model)) {
            if (now - bashed < BASH_MS) return true;
            bashed = now;
        } else {
            if (now - swung < SWING_MS) return true;
            swung = now;
        }
        return false;
    }

    /** With it in hand, holding left click on a block doesn't dig (that swung the arm over and over). */
    public static boolean noDigging(Minecraft mc) {
        return held(mc) != null;
    }
}
