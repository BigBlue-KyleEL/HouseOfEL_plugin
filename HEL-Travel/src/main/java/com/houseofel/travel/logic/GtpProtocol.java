package com.houseofel.travel.logic;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/**
 * The server half of the Grand Teleport ("gtp", mod id gtalike_teleport) wire protocol, as decoded with javap from
 * grand-teleport-26.1.2-build252.jar (MIT). Its own server half is Fabric-only; this is the same bytes from Paper.
 *
 * <ul>
 *   <li>clientbound {@value #START}: long requestId, int source, double x, double y, double z (target FEET),
 *       utf dimension (VarInt byte length + UTF-8). Network byte order, as Netty's FriendlyByteBuf writes it.
 *       The client runs the dimension through DimensionIds.normalize (trim, lower-case, vanilla aliases such as
 *       "the_nether" or "minecraft:nether"; anything else is used as-is), so the world key's full form
 *       ("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end") is what we send.</li>
 *   <li>serverbound {@value #ACK}: long requestId. The client's swoop reached the hand-over point: teleport now.</li>
 *   <li>serverbound {@value #BYPASS}: empty. The client is about to send its own /tp, which it animates itself;
 *       the server must not wrap that player's next teleport (within {@link #BYPASS_TICKS}).</li>
 * </ul>
 *
 * <p>GtaLikeTeleportServer constants mirrored: ACK_TIMEOUT_TICKS = 200 (pending teleports run anyway once their
 * age exceeds it, if the player is still online and alive), BYPASS_TICKS = 20. Request ids start at 1.
 * The client only acts on a start packet if it can send the ack, i.e. the server advertised {@value #ACK}
 * through minecraft:register (Paper does this for every registered incoming plugin channel); otherwise it ignores
 * the packet and the server-side timeout still delivers the player.
 */
public final class GtpProtocol {
    private GtpProtocol() {}

    public static final String START = "gtalike_teleport:start_server_teleport";
    public static final String ACK = "gtalike_teleport:server_teleport_ack";
    public static final String BYPASS = "gtalike_teleport:bypass_next_server_teleport";

    public static final int SOURCE_EXTERNAL = 1;
    public static final int SOURCE_WARP_PLATE = 2;

    public static final int ACK_TIMEOUT_TICKS = 200;
    public static final int BYPASS_TICKS = 20;

    /** FriendlyByteBuf.writeUtf's default limit (in chars). */
    private static final int MAX_UTF = 32767;

    public static byte[] encodeStart(long requestId, int source, double x, double y, double z, String dimension) {
        String dim = dimension == null ? "" : dimension;
        if (dim.length() > MAX_UTF) throw new IllegalArgumentException("dimension id too long");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(64);
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeLong(requestId);
            out.writeInt(source);
            out.writeDouble(x);
            out.writeDouble(y);
            out.writeDouble(z);
            byte[] utf = dim.getBytes(StandardCharsets.UTF_8);
            writeVarInt(out, utf.length);
            out.write(utf);
        } catch (IOException e) {
            throw new UncheckedIOException(e); // cannot happen on a byte array
        }
        return bytes.toByteArray();
    }

    /** @return the request id, or null if the payload is not exactly one long */
    public static Long decodeAck(byte[] payload) {
        if (payload == null || payload.length != Long.BYTES) return null;
        return ByteBuffer.wrap(payload).getLong();
    }

    static void writeVarInt(DataOutputStream out, int value) throws IOException {
        while ((value & ~0x7F) != 0) {
            out.writeByte((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        out.writeByte(value);
    }
}
