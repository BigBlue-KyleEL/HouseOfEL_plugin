package com.houseofel.travel;

import com.destroystokyo.paper.event.player.PlayerStopSpectatingEntityEvent;
import com.houseofel.travel.logic.RestorePolicy;
import com.houseofel.travel.logic.TeleportDetector;
import com.houseofel.travel.logic.TravelSettings;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.util.UUID;

/** Waystone detection, mid-swoop protection, and the logout/death/join safety nets. */
final class TravelListener implements Listener {
    private final HELTravel plugin;
    private final TravelService service;

    TravelListener(HELTravel plugin, TravelService service) {
        this.plugin = plugin;
        this.service = service;
    }

    // ------------------------------------------------------------------ detection

    /**
     * HIGHEST + ignoreCancelled: any plugin that blocks the trip (region rules, combat tag) has already spoken, so a
     * cancelled waystone teleport never plays a swoop. We cancel the instant teleport and fly there instead.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        Player p = e.getPlayer();
        UUID id = p.getUniqueId();
        boolean own = service.isInternal(id);
        if (service.travelling(id) && !own) {
            switch (TeleportDetector.inFlight(e.getCause().name())) {
                case CANCEL -> e.setCancelled(true); // spectator hops, portals, pearls while we hold the camera
                // someone else moved them mid-swoop (admin /tp, another plugin): their teleport wins
                case ABORT -> service.finish(service.swoop(id), RestorePolicy.Reason.EXTERNAL_TELEPORT);
                case ALLOW -> { /* e.g. Paper snapping a refused Bedrock move back */ }
            }
            return;
        }
        Location to = e.getTo();
        TravelSettings s = service.settings();
        boolean known = to != null && to.getWorld() != null;
        boolean same = known && to.getWorld() == e.getFrom().getWorld();
        double dist = same ? Math.hypot(to.getX() - e.getFrom().getX(), to.getZ() - e.getFrom().getZ()) : 0;
        TeleportDetector.Decision d = TeleportDetector.decide(s.enabled(), e.getCause().name(), p.getScoreboardTags(),
                s.waystoneTag(), known, service.travelling(id), own, p.isInsideVehicle(), s.skipInVehicle(), same,
                dist, s.minDistance());
        if (d == TeleportDetector.Decision.IN_VEHICLE) {
            plugin.getLogger().info(p.getName() + " used a waystone while riding; plain teleport, no swoop.");
        }
        if (d != TeleportDetector.Decision.SWOOP) return;
        e.setCancelled(true);
        Location dest = to.clone();
        // start on the next tick, outside the datapack's function run
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            TravelService.Swoop sw = service.start(p, dest, false);
            if (sw != null) service.resolveName(sw);
        });
    }

    // ------------------------------------------------------------------ protection

    private boolean traveller(Object entity) {
        return entity instanceof Player p && service.travelling(p.getUniqueId());
    }

    private void block(Cancellable c, Object who) {
        if (traveller(who)) c.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamage(EntityDamageEvent e) { block(e, e.getEntity()); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onTarget(EntityTargetEvent e) { block(e, e.getTarget()); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent e) { block(e, e.getPlayer()); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteractEntity(PlayerInteractEntityEvent e) { block(e, e.getPlayer()); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrop(PlayerDropItemEvent e) { block(e, e.getPlayer()); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onSwap(PlayerSwapHandItemsEvent e) { block(e, e.getPlayer()); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onConsume(PlayerItemConsumeEvent e) { block(e, e.getPlayer()); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPickup(EntityPickupItemEvent e) { block(e, e.getEntity()); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onFood(FoodLevelChangeEvent e) { block(e, e.getEntity()); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onOpen(InventoryOpenEvent e) { block(e, e.getPlayer()); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBreak(BlockBreakEvent e) { block(e, e.getPlayer()); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlace(BlockPlaceEvent e) { block(e, e.getPlayer()); }

    /**
     * Bedrock travellers keep their game mode, so their own movement is refused (on top of Geyser's movement lock).
     * Java travellers are spectating the camera; the server snaps them to it, so their moves are left alone.
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onMove(PlayerMoveEvent e) {
        if (e instanceof PlayerTeleportEvent) return;
        TravelService.Swoop s = service.swoop(e.getPlayer().getUniqueId());
        if (s == null || (s.state != TravelService.State.PRELOAD && !s.bedrock)) return;
        Location f = e.getFrom(), t = e.getTo();
        if (f.getX() != t.getX() || f.getY() != t.getY() || f.getZ() != t.getZ()) e.setCancelled(true);
    }

    /** Sneaking out of the camera (Java spectator) is not allowed mid-swoop. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onStopSpectating(PlayerStopSpectatingEntityEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        if (service.travelling(id) && !service.isInternal(id)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGameMode(PlayerGameModeChangeEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        if (service.travelling(id) && !service.isInternal(id)) {
            service.finish(service.swoop(id), RestorePolicy.Reason.EXTERNAL_GAMEMODE);
        }
    }

    // ------------------------------------------------------------------ safety nets

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDeath(PlayerDeathEvent e) {
        TravelService.Swoop s = service.swoop(e.getEntity().getUniqueId());
        if (s != null) service.finish(s, RestorePolicy.Reason.DEATH);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent e) {
        TravelService.Swoop s = service.swoop(e.getPlayer().getUniqueId());
        if (s != null) service.finish(s, RestorePolicy.Reason.QUIT);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (service.store().has(p.getUniqueId())) service.recover(p);
        for (TravelService.Swoop s : service.all()) {
            if (s.player != p) p.hidePlayer(plugin, s.player);
        }
    }
}
