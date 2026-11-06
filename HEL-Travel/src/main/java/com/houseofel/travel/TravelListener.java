package com.houseofel.travel;

import com.houseofel.travel.logic.TeleportDetector;
import com.houseofel.travel.logic.TravelSettings;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;

import java.util.UUID;

/** Waystone detection and the clean-up of held trips. */
final class TravelListener implements Listener {
    private final GtpBridge bridge;

    TravelListener(GtpBridge bridge) {
        this.bridge = bridge;
    }

    /**
     * HIGHEST + ignoreCancelled: any plugin that blocks the trip (region rules, combat tag) has already spoken, so a
     * cancelled waystone teleport is never bridged. A bridged trip is cancelled here and performed on the ack.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        if (bridge.delivering()) return; // our own delayed teleport
        Player p = e.getPlayer();
        UUID id = p.getUniqueId();
        String cause = e.getCause().name();
        boolean bypassed = TeleportDetector.consumesBypass(cause) && bridge.pending().consumeBypass(id);
        Location to = e.getTo();
        TravelSettings s = bridge.settings();
        boolean waystone = "COMMAND".equals(cause) && p.getScoreboardTags().contains(TeleportDetector.WAYSTONE_TAG);
        TeleportDetector.Decision d = TeleportDetector.decide(s.enabled(), false, cause, p.getScoreboardTags(),
                to != null && to.getWorld() != null, !p.isDead(), bypassed,
                waystone && bridge.bedrock().isBedrock(id), waystone && GtpBridge.hasGtp(p),
                waystone && groupTrip(p));
        if (d != TeleportDetector.Decision.BRIDGE) {
            if (waystone) bridge.debug(p.getName() + ": waystone teleport left instant (" + d + ")");
            if (bridge.pending().isPending(id) && TeleportDetector.dropsPendingTrip(cause)) {
                bridge.drop(p, "another " + cause + " teleport");
            }
            return;
        }
        e.setCancelled(true);
        bridge.hold(p, to);
    }

    /**
     * Riding, or the datapack flagged a vehicle or leashed companion for this trip. pk_waystones'
     * group_prepare sets the fake-player scores {@code $has_vehicle} / {@code $has_companion} in objective
     * {@code pk.temp} right before group_tp runs; those entities are teleported instantly by the datapack, so the
     * player must go with them.
     */
    private static boolean groupTrip(Player p) {
        if (p.isInsideVehicle()) return true;
        Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
        Objective temp = main.getObjective("pk.temp");
        if (temp == null) return false;
        return flagged(temp, "$has_companion") || flagged(temp, "$has_vehicle");
    }

    private static boolean flagged(Objective o, String entry) {
        Score s = o.getScore(entry);
        return s.isScoreSet() && s.getScore() >= 1;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent e) {
        bridge.drop(e.getEntity(), "death");
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) {
        bridge.drop(e.getPlayer(), "quit");
        bridge.pending().clearBypass(e.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent e) {
        if (!bridge.delivering()) bridge.drop(e.getPlayer(), "changed world");
    }
}
