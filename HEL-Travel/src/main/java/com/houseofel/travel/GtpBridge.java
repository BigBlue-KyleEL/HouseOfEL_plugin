package com.houseofel.travel;

import com.houseofel.travel.logic.GtpProtocol;
import com.houseofel.travel.logic.PendingTeleports;
import com.houseofel.travel.logic.TravelSettings;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.bukkit.plugin.messaging.Messenger;

import java.util.List;
import java.util.Locale;

/**
 * The Paper-side stand-in for GTP's Fabric server: holds a waystone teleport back, tells the client to play its
 * swoop, and teleports on the client's ack (or when the ack times out).
 */
final class GtpBridge implements PluginMessageListener {
    private final HELTravel plugin;
    private final BedrockCheck bedrock;
    private final PendingTeleports<Location> pending = new PendingTeleports<>();
    private volatile TravelSettings settings;
    /** Re-entry guard: true only while we perform a held teleport, so our listener lets it through. */
    private boolean delivering;

    GtpBridge(HELTravel plugin, BedrockCheck bedrock, TravelSettings settings) {
        this.plugin = plugin;
        this.bedrock = bedrock;
        this.settings = settings;
    }

    void register() {
        Messenger m = Bukkit.getMessenger();
        m.registerOutgoingPluginChannel(plugin, GtpProtocol.START);
        // registering them as incoming is also what advertises them to the client (minecraft:register), which
        // GTP requires before it will act on a start packet
        m.registerIncomingPluginChannel(plugin, GtpProtocol.ACK, this);
        m.registerIncomingPluginChannel(plugin, GtpProtocol.BYPASS, this);
    }

    void unregister() {
        Messenger m = Bukkit.getMessenger();
        m.unregisterOutgoingPluginChannel(plugin);
        m.unregisterIncomingPluginChannel(plugin);
    }

    TravelSettings settings() { return settings; }

    void settings(TravelSettings s) { settings = s; }

    PendingTeleports<Location> pending() { return pending; }

    BedrockCheck bedrock() { return bedrock; }

    boolean delivering() { return delivering; }

    static boolean hasGtp(Player p) {
        return p.getListeningPluginChannels().contains(GtpProtocol.START);
    }

    /** Hold this trip and ask the client to animate it. The caller has already cancelled the event. */
    void hold(Player p, Location target) {
        PendingTeleports.Entry<Location> prev = pending.pending(p.getUniqueId());
        PendingTeleports.Entry<Location> e = pending.start(p.getUniqueId(), target.clone());
        World w = target.getWorld();
        String dim = w == null ? "" : w.getKey().toString();
        p.sendPluginMessage(plugin, GtpProtocol.START, GtpProtocol.encodeStart(e.id(), GtpProtocol.SOURCE_EXTERNAL,
                target.getX(), target.getY(), target.getZ(), dim));
        debug(p.getName() + ": waystone trip #" + e.id() + " held for the GTP swoop -> " + describe(target)
                + (prev != null ? " (replaces #" + prev.id() + ")" : ""));
        // An instant teleport used to carry the player away from the waystone's barrel GUI, and the server then
        // closed it. Now they stay put until the ack, so close it ourselves (next tick, outside the datapack run).
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (p.isOnline() && pending.isPending(p.getUniqueId())
                    && p.getOpenInventory().getTopInventory().getType() == InventoryType.BARREL) {
                p.closeInventory();
            }
        });
    }

    void tick() {
        List<PendingTeleports.Entry<Location>> expired = pending.tick(settings.ackTimeoutTicks());
        for (PendingTeleports.Entry<Location> e : expired) {
            Player p = Bukkit.getPlayer(e.player());
            debug((p != null ? p.getName() : e.player()) + ": no ack for trip #" + e.id() + " within "
                    + settings.ackTimeoutTicks() + " ticks, teleporting anyway");
            deliver(e);
        }
    }

    /** Drop a held trip without teleporting (quit, death, world change, another teleport won). */
    void drop(Player p, String why) {
        PendingTeleports.Entry<Location> e = pending.remove(p.getUniqueId());
        if (e != null) debug(p.getName() + ": trip #" + e.id() + " dropped (" + why + ")");
    }

    /** Release everything still held (plugin disable): nobody is left stranded at the waystone. */
    void deliverAll() {
        for (PendingTeleports.Entry<Location> e : pending.all()) {
            pending.remove(e.player());
            deliver(e);
        }
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (Bukkit.isPrimaryThread()) handle(channel, player, message);
        else Bukkit.getScheduler().runTask(plugin, () -> handle(channel, player, message));
    }

    private void handle(String channel, Player player, byte[] message) {
        if (GtpProtocol.BYPASS.equals(channel)) {
            pending.bypass(player.getUniqueId());
            debug(player.getName() + ": client asked to bypass its next teleport");
            return;
        }
        if (!GtpProtocol.ACK.equals(channel)) return;
        Long id = GtpProtocol.decodeAck(message);
        if (id == null) {
            debug(player.getName() + ": malformed ack (" + (message == null ? 0 : message.length) + " bytes)");
            return;
        }
        PendingTeleports.Entry<Location> e = pending.ack(player.getUniqueId(), id);
        if (e == null) {
            debug(player.getName() + ": ack for unknown trip #" + id + " ignored");
            return;
        }
        debug(player.getName() + ": ack for trip #" + id + ", teleporting");
        deliver(e);
    }

    private void deliver(PendingTeleports.Entry<Location> e) {
        Player p = Bukkit.getPlayer(e.player());
        if (p == null || !p.isOnline() || p.isDead()) return; // GTP: skipped if disconnected or dead
        Location to = e.target();
        if (to.getWorld() == null || Bukkit.getWorld(to.getWorld().getUID()) == null) {
            plugin.getLogger().warning(p.getName() + ": waystone destination world is gone, trip #" + e.id()
                    + " cancelled");
            return;
        }
        delivering = true;
        boolean ok;
        try {
            ok = p.teleport(to, TeleportCause.PLUGIN);
        } finally {
            delivering = false;
        }
        if (!ok) plugin.getLogger().warning(p.getName() + ": waystone teleport #" + e.id() + " to "
                + describe(to) + " was refused by the server or another plugin");
    }

    void debug(String msg) {
        if (settings.debugLogging()) plugin.getLogger().info("[debug] " + msg);
    }

    static String describe(Location l) {
        return String.format(Locale.ROOT, "%.1f %.1f %.1f in %s", l.getX(), l.getY(), l.getZ(),
                l.getWorld() == null ? "?" : l.getWorld().getName());
    }
}
