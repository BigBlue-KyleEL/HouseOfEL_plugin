package com.houseofel.weapons.fx;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/**
 * Server -> House of EL client mod (Java). One channel, first byte = what it is:
 * <ul>
 *   <li>1 ANIM: VarInt entity id, String clip (VarInt length + UTF-8). Clips: unsheathe, idle_ready, swing_right,
 *       swing_left, sheathe, idle_relaxed, off. The mod plays them through Player Animation Library (Better Combat's
 *       animations when Better Combat is installed).</li>
 *   <li>2 SPARK: float x, y, z, byte form (0 normal, 1 eclipse) - crisp hit sparks drawn by the mod.</li>
 *   <li>3 UMBRA: float value, float max, byte form - the player's own Umbra bar above the hunger bar; max 0 hides it.</li>
 * </ul>
 * A client that registers this channel has the mod (the join check uses exactly that).
 */
public final class ClientChannel {
    public static final String CHANNEL = "houseofel:weapon";
    public static final byte OP_ANIM = 1, OP_SPARK = 2, OP_UMBRA = 3;

    private final Plugin plugin;

    public ClientChannel(Plugin plugin) {
        this.plugin = plugin;
    }

    public void register() {
        plugin.getServer().getMessenger().registerOutgoingPluginChannel(plugin, CHANNEL);
    }

    public void unregister() {
        plugin.getServer().getMessenger().unregisterOutgoingPluginChannel(plugin, CHANNEL);
    }

    public static boolean hasMod(Player p) {
        return p.getListeningPluginChannels().contains(CHANNEL);
    }

    /** Tells every modded Java client what animation {@code target} is in. @return clients reached */
    public int anim(Player target, String clip) {
        byte[] data = animBytes(target.getEntityId(), clip);
        int sent = 0;
        for (Player viewer : plugin.getServer().getOnlinePlayers()) {
            if (hasMod(viewer)) {
                viewer.sendPluginMessage(plugin, CHANNEL, data);
                sent++;
            }
        }
        return sent;
    }

    public void spark(Location at, boolean eclipse, double range) {
        byte[] data = sparkBytes((float) at.getX(), (float) at.getY(), (float) at.getZ(), eclipse);
        double r2 = range * range;
        for (Player viewer : at.getWorld().getPlayers()) {
            if (hasMod(viewer) && viewer.getLocation().distanceSquared(at) <= r2) viewer.sendPluginMessage(plugin, CHANNEL, data);
        }
    }

    /** The player's own Umbra bar (max 0 = hide). */
    public void umbra(Player p, double value, double max, boolean eclipse) {
        p.sendPluginMessage(plugin, CHANNEL, umbraBytes((float) value, (float) max, eclipse));
    }

    public static byte[] umbraBytes(float value, float max, boolean eclipse) {
        return ByteBuffer.allocate(10).put(OP_UMBRA).putFloat(value).putFloat(max).put((byte) (eclipse ? 1 : 0)).array();
    }

    public static byte[] animBytes(int entityId, String clip) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(OP_ANIM);
        writeVarInt(out, entityId);
        byte[] name = clip.getBytes(StandardCharsets.UTF_8);
        writeVarInt(out, name.length);
        out.writeBytes(name);
        return out.toByteArray();
    }

    public static byte[] sparkBytes(float x, float y, float z, boolean eclipse) {
        return ByteBuffer.allocate(14).put(OP_SPARK).putFloat(x).putFloat(y).putFloat(z)
                .put((byte) (eclipse ? 1 : 0)).array();
    }

    static void writeVarInt(ByteArrayOutputStream out, int v) {
        while ((v & ~0x7F) != 0) {
            out.write((v & 0x7F) | 0x80);
            v >>>= 7;
        }
        out.write(v);
    }
}
