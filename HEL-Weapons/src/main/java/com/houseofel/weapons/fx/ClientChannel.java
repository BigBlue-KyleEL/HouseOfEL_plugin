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
 *   <li>4 PACT_LINK: VarInt entity id, byte cubes (0 = remove), byte form - the void cubes orbiting a player covered by
 *       Pact. Re-sent every second while it lasts; the mod drops a link that is not refreshed for a few seconds.</li>
 *   <li>5 PACT_PULSE: VarInt from entity id (the ally), VarInt to entity id (the holder), byte form, byte travel ticks -
 *       the absorb pulse, crisp pixels streaking from the ally to her.</li>
 *   <li>6 CAMERA: byte mode - 1 = third person from behind (ducky's All Might Chop stance, Kyle 2026-12-14), 0 = his own
 *       camera back. Client mod 0.3.3+ (ChopCamera); older mods skip it.</li>
 *   <li>7 THUMP: byte strength 0..100 - something heavy hit the ground near him: a short camera kick. Mod 0.3.5+.</li>
 *   <li>8 wind gauge: value, max, eye flag (KyutiHud). Mod 0.3.6+.</li>
 * </ul>
 * Older mods skip ops they do not know (their decoder skips the rest of the message), so new ops are safe to add.
 * A client that registers this channel has the mod (the join check uses exactly that).
 */
public final class ClientChannel {
    public static final String CHANNEL = "houseofel:weapon";
    /** Client mod -> server (0.3.7+): one byte while the Hadal Knell is in hand, 1 = left click held, 0 = let go. */
    public static final String INPUT = "houseofel:weapon_input";
    /** Client mod 0.4.3+ registers this too: it has miriyoku's V2 clips. */
    public static final String SCYTHE_V2 = "houseofel:scythe_v2";
    /** Client mod 0.4.5+ registers this too: it has all of the Hadal Knell's clips. */
    public static final String HADAL_V2 = "houseofel:hadal_v2";
    /** Client mod 0.5.2+ registers this too: it has all clips of KyutiCorgi's Wind Staff V2. */
    public static final String KYUTI_V2 = "houseofel:kyuti_v2";
    /** Client mod 0.4.7+ registers this too: it has all of Narashi's clips and her moving staff. */
    public static final String NARA_V2 = "houseofel:nara_v2";
    /** Client mod 0.4.8+: ducky's leek V2. op 1 = VarInt entity id, String skill clip ("" = none), VarInt ticks it has run. */
    public static final String LEEK_V2 = "houseofel:leek_v2";
    /** Client mod 0.5.9+ registers this too: it has the leek's stance, slash-throw, shot behind him and guard. */
    public static final String LEEK_GUARD = "houseofel:leek_guard";
    public static final byte OP_ANIM = 1, OP_SPARK = 2, OP_UMBRA = 3, OP_PACT_LINK = 4, OP_PACT_PULSE = 5, OP_CAMERA = 6, OP_THUMP = 7;

    /** Op 7: a camera kick, strength 0..1; up to 1.27 = a long, hard shake (mod 0.4.1+; older ones stop at 1). */
    public static byte[] thumpBytes(double strength) {
        return new byte[]{OP_THUMP, (byte) Math.max(0, Math.min(127, Math.round(strength * 100)))};
    }

    /** Op 6: third person (true) or his own camera back (false). */
    public static byte[] cameraBytes(boolean thirdPerson) {
        return new byte[]{OP_CAMERA, (byte) (thirdPerson ? 1 : 0)};
    }

    private final Plugin plugin;

    public ClientChannel(Plugin plugin) {
        this.plugin = plugin;
    }

    public void register() {
        plugin.getServer().getMessenger().registerOutgoingPluginChannel(plugin, CHANNEL);
        plugin.getServer().getMessenger().registerOutgoingPluginChannel(plugin, SCYTHE_V2);
        plugin.getServer().getMessenger().registerOutgoingPluginChannel(plugin, LEEK_V2);
        plugin.getServer().getMessenger().registerOutgoingPluginChannel(plugin, LEEK_GUARD);
        plugin.getServer().getMessenger().registerOutgoingPluginChannel(plugin, HADAL_V2);
        plugin.getServer().getMessenger().registerOutgoingPluginChannel(plugin, NARA_V2);
        plugin.getServer().getMessenger().registerOutgoingPluginChannel(plugin, KYUTI_V2);
    }

    public void unregister() {
        plugin.getServer().getMessenger().unregisterOutgoingPluginChannel(plugin, CHANNEL);
        plugin.getServer().getMessenger().unregisterOutgoingPluginChannel(plugin, SCYTHE_V2);
        plugin.getServer().getMessenger().unregisterOutgoingPluginChannel(plugin, LEEK_V2);
        plugin.getServer().getMessenger().unregisterOutgoingPluginChannel(plugin, LEEK_GUARD);
        plugin.getServer().getMessenger().unregisterOutgoingPluginChannel(plugin, HADAL_V2);
        plugin.getServer().getMessenger().unregisterOutgoingPluginChannel(plugin, NARA_V2);
        plugin.getServer().getMessenger().unregisterOutgoingPluginChannel(plugin, KYUTI_V2);
    }

    public static boolean hasMod(Player p) {
        return p.getListeningPluginChannels().contains(CHANNEL);
    }

    /** Tells every modded Java client what animation {@code target} is in. @return clients reached */
    public int anim(Player target, String clip) {
        byte[] data = animBytes(target.getEntityId(), clip);
        String old = beforeV2(clip);
        byte[] oldData = old == null ? null : animBytes(target.getEntityId(), old);
        int sent = 0;
        for (Player viewer : plugin.getServer().getOnlinePlayers()) {
            if (!hasMod(viewer)) continue;
            byte[] d = clip.startsWith("v2_") && !viewer.getListeningPluginChannels().contains(SCYTHE_V2) ? oldData : data;
            if (d == null) continue;
            tell(viewer, CHANNEL, d);
            sent++;
        }
        return sent;
    }

    /** A Hadal Knell clip for mods that have them all; {@code old} = what the ones from before 0.4.5 get instead (null = nothing). */
    public void hadal(Player target, String clip, String old) {
        byte[] data = animBytes(target.getEntityId(), clip), before = old == null ? null : animBytes(target.getEntityId(), old);
        for (Player viewer : plugin.getServer().getOnlinePlayers()) {
            if (!hasMod(viewer)) continue;
            byte[] d = viewer.getListeningPluginChannels().contains(HADAL_V2) ? data : before;
            if (d != null) tell(viewer, CHANNEL, d);
        }
    }

    /** One of Narashi's clips for mods that have them; {@code old} = the pose the ones from before 0.4.7 get. */
    public void nara(Player target, String clip, String old) {
        byte[] data = animBytes(target.getEntityId(), clip), before = animBytes(target.getEntityId(), old);
        for (Player viewer : plugin.getServer().getOnlinePlayers()) {
            if (hasMod(viewer)) tell(viewer, CHANNEL, viewer.getListeningPluginChannels().contains(NARA_V2) ? data : before);
        }
    }

    /** One of KyutiCorgi's clips, for mods that have them; the others go on seeing a plain staff in her hand. */
    public void kyuti(Player target, String clip) {
        byte[] data = animBytes(target.getEntityId(), clip);
        for (Player viewer : plugin.getServer().getOnlinePlayers()) {
            if (hasMod(viewer) && viewer.getListeningPluginChannels().contains(KYUTI_V2)) tell(viewer, CHANNEL, data);
        }
    }

    /** Her own scythe while a skill runs, for herself seen from outside (0.4.3+): a frame of hel_weapons:fx/v2/hand, -1 = the real one. */
    public void hand(Player p, int frame) {
        if (!p.getListeningPluginChannels().contains(SCYTHE_V2)) return;
        tell(p, SCYTHE_V2, ByteBuffer.allocate(5).put((byte) 1).putInt(frame).array());
    }

    /** ducky's skill clip for everyone near who can draw it. @return clients reached */
    public int leek(Player target, String clip, int late) {
        byte[] data = leekBytes(target.getEntityId(), clip, late);
        String old = beforeGuard(clip);
        byte[] before = old == null ? null : leekBytes(target.getEntityId(), old, late);
        int sent = 0;
        for (Player v : target.getWorld().getPlayers()) {
            if (!v.getListeningPluginChannels().contains(LEEK_V2)) continue;
            byte[] d = hasGuard(v) ? data : before;
            if (d == null) continue;
            tell(v, LEEK_V2, d);
            sent++;
        }
        return sent;
    }

    /** His game can draw the guard and the stance. */
    public static boolean hasGuard(Player v) {
        return v.getListeningPluginChannels().contains(LEEK_GUARD);
    }

    /** What a mod from before 0.5.9 gets instead of one of the newer leek clips; "" = the skill before it is over. */
    static String beforeGuard(String clip) {
        if (clip.equals("slash_throw")) return "pearl_throw";     // the leek has to leave his hand there too
        return clip.startsWith("back_") || clip.startsWith("guard") ? "" : clip;
    }

    static byte[] leekBytes(int entityId, String clip, int late) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(1);
        writeVarInt(out, entityId);
        byte[] s = clip.getBytes(StandardCharsets.UTF_8);
        writeVarInt(out, s.length);
        out.writeBytes(s);
        writeVarInt(out, late);
        return out.toByteArray();
    }

    /** What a mod from before 0.4.3 plays instead of a V2 clip; null = nothing (it keeps its pose). */
    static String beforeV2(String clip) {
        return switch (clip) {
            case "v2_ready", "v2_ready_up", "v2_run" -> "idle_ready";
            case "v2_hit1", "v2_hit1_up" -> "swing_right";
            case "v2_hit2", "v2_hit2_up" -> "swing_left";
            default -> null;
        };
    }

    public void spark(Location at, boolean eclipse, double range) {
        byte[] data = sparkBytes((float) at.getX(), (float) at.getY(), (float) at.getZ(), eclipse);
        double r2 = range * range;
        for (Player viewer : at.getWorld().getPlayers()) {
            if (hasMod(viewer) && viewer.getLocation().distanceSquared(at) <= r2) tell(viewer, CHANNEL, data);
        }
    }

    /** The player's own Umbra bar (max 0 = hide). */
    public void umbra(Player p, double value, double max, boolean eclipse) {
        tell(p, CHANNEL, umbraBytes((float) value, (float) max, eclipse));
    }

    /** The server refuses messages from a plugin that is shutting down, with an error that would stop the rest of the shutdown. */
    private void tell(Player p, String channel, byte[] data) {
        if (plugin.isEnabled()) p.sendPluginMessage(plugin, channel, data);
    }

    /** Sends raw bytes to one modded viewer. */
    public void send(Player viewer, byte[] data) {
        if (hasMod(viewer)) tell(viewer, CHANNEL, data);
    }

    public static byte[] pactLinkBytes(int entityId, int cubes, boolean eclipse) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(OP_PACT_LINK);
        writeVarInt(out, entityId);
        out.write(Math.max(0, Math.min(127, cubes)));
        out.write(eclipse ? 1 : 0);
        return out.toByteArray();
    }

    public static byte[] pactPulseBytes(int fromEntityId, int toEntityId, boolean eclipse, int travelTicks) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(OP_PACT_PULSE);
        writeVarInt(out, fromEntityId);
        writeVarInt(out, toEntityId);
        out.write(eclipse ? 1 : 0);
        out.write(Math.max(1, Math.min(127, travelTicks)));
        return out.toByteArray();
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
