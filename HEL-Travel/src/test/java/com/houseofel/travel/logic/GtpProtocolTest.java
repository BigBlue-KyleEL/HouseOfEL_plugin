package com.houseofel.travel.logic;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Byte layout must match GTP's StartServerTeleportPayload / ServerTeleportAckPayload codecs exactly. */
class GtpProtocolTest {

    @Test void channelIdsAndConstantsMatchTheMod() {
        assertEquals("gtalike_teleport:start_server_teleport", GtpProtocol.START);
        assertEquals("gtalike_teleport:server_teleport_ack", GtpProtocol.ACK);
        assertEquals("gtalike_teleport:bypass_next_server_teleport", GtpProtocol.BYPASS);
        assertEquals(1, GtpProtocol.SOURCE_EXTERNAL);
        assertEquals(200, GtpProtocol.ACK_TIMEOUT_TICKS);
        assertEquals(20, GtpProtocol.BYPASS_TICKS);
    }

    @Test void startPayloadReadsBackTheWayFriendlyByteBufDoes() throws IOException {
        byte[] b = GtpProtocol.encodeStart(7L, 1, 100.5, 64.0, -2000.25, "minecraft:the_nether");
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(b));
        assertEquals(7L, in.readLong());
        assertEquals(1, in.readInt());
        assertEquals(100.5, in.readDouble());
        assertEquals(64.0, in.readDouble());
        assertEquals(-2000.25, in.readDouble());
        int len = in.readUnsignedByte(); // < 128 so the VarInt is one byte
        assertEquals("minecraft:the_nether".length(), len);
        byte[] s = in.readNBytes(len);
        assertEquals("minecraft:the_nether", new String(s, StandardCharsets.UTF_8));
        assertEquals(-1, in.read(), "nothing after the string");
        assertEquals(8 + 4 + 8 * 3 + 1 + len, b.length);
    }

    @Test void exactBytesForAKnownPayload() {
        byte[] b = GtpProtocol.encodeStart(1L, 1, 0.0, 0.0, 0.0, "a");
        byte[] want = new byte[8 + 4 + 24 + 2];
        want[7] = 1;      // long 1, big-endian
        want[11] = 1;     // int 1
        want[36] = 1;     // VarInt length 1
        want[37] = 'a';
        assertArrayEquals(want, b);
    }

    @Test void longStringsUseAMultiByteVarIntAndUtf8Length() throws IOException {
        String dim = "hel:" + "é".repeat(100); // 4 + 200 UTF-8 bytes = 204 -> VarInt 0xCC 0x01
        byte[] b = GtpProtocol.encodeStart(2L, 1, 1, 2, 3, dim);
        assertEquals((byte) 0xCC, b[36]);
        assertEquals((byte) 0x01, b[37]);
        assertEquals(dim, new String(b, 38, 204, StandardCharsets.UTF_8));
        assertEquals(38 + 204, b.length);
    }

    @Test void nullDimensionIsAnEmptyString() {
        byte[] b = GtpProtocol.encodeStart(3L, 1, 0, 0, 0, null);
        assertEquals(37, b.length);
        assertEquals(0, b[36]);
    }

    @Test void ackIsOneLong() {
        assertEquals(42L, GtpProtocol.decodeAck(ByteBuffer.allocate(8).putLong(42L).array()));
        assertEquals(Long.MAX_VALUE, GtpProtocol.decodeAck(ByteBuffer.allocate(8).putLong(Long.MAX_VALUE).array()));
        assertNull(GtpProtocol.decodeAck(new byte[7]));
        assertNull(GtpProtocol.decodeAck(new byte[9]));
        assertNull(GtpProtocol.decodeAck(null));
    }
}
