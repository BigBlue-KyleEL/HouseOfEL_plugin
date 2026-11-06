package com.houseofel.weapons.fx;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Wire format the client mod decodes (fabric/ WeaponPayload). */
class ClientChannelTest {
    @Test
    void animPayload() {
        byte[] b = ClientChannel.animBytes(300, "swing_left");
        // op, VarInt 300 = AC 02, length 10, "swing_left"
        assertEquals(1, b[0]);
        assertEquals((byte) 0xAC, b[1]);
        assertEquals(0x02, b[2]);
        assertEquals(10, b[3]);
        assertEquals("swing_left", new String(b, 4, 10));
    }

    @Test
    void sparkPayload() {
        byte[] b = ClientChannel.sparkBytes(1.5f, 64f, -3f, true);
        ByteBuffer buf = ByteBuffer.wrap(b);
        assertEquals(2, buf.get());
        assertEquals(1.5f, buf.getFloat());
        assertEquals(64f, buf.getFloat());
        assertEquals(-3f, buf.getFloat());
        assertEquals(1, buf.get());
        assertArrayEquals(new byte[]{2}, new byte[]{b[0]});
    }

    @Test
    void umbraPayload() {
        ByteBuffer buf = ByteBuffer.wrap(ClientChannel.umbraBytes(47.5f, 100f, true));
        assertEquals(3, buf.get());
        assertEquals(47.5f, buf.getFloat());
        assertEquals(100f, buf.getFloat());
        assertEquals(1, buf.get());
    }

    @Test
    void pactLinkPayload() {
        byte[] b = ClientChannel.pactLinkBytes(300, 6, true);
        assertArrayEquals(new byte[]{4, (byte) 0xAC, 0x02, 6, 1}, b);
        assertArrayEquals(new byte[]{4, 5, 0, 0}, ClientChannel.pactLinkBytes(5, 0, false), "0 cubes = remove");
    }

    @Test
    void pactPulsePayload() {
        assertArrayEquals(new byte[]{5, 7, (byte) 0xAC, 0x02, 0, 4}, ClientChannel.pactPulseBytes(7, 300, false, 4));
    }

    @Test
    void pactEntityIds() {
        assertEquals("hel_weapons:pact_link_6", PactFx.bedrockEntity(6, false));
        assertEquals("hel_weapons:pact_link_3e", PactFx.bedrockEntity(3, true));
        assertEquals("hel_weapons:pact_link_1", PactFx.bedrockEntity(0, false), "clamped to 1..6");
        assertEquals("hel_weapons:pact_link_6e", PactFx.bedrockEntity(9, true));
    }

    @Test
    void entityIds() {
        assertEquals("hel_weapons:slash_2e", SlashFx.bedrockEntity(2, true, SlashFx.Kind.SLASH));
        assertEquals("hel_weapons:smear_1", SlashFx.bedrockEntity(1, false, SlashFx.Kind.SMEAR));
        assertEquals("hel_weapons:fx/slash_arc_n_r1", SlashFx.javaModel(1, false, SlashFx.Kind.SLASH, 0));
        assertEquals("hel_weapons:fx/smear_wide_e_s3", SlashFx.javaModel(3, true, SlashFx.Kind.SMEAR, 2));
    }
}
