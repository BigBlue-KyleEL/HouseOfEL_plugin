package com.houseofel.weapons;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Drowned;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

/**
 * Hadal Knell hidden feature: <b>Drowned Fear</b> (Kyle 2026-10-13; lore: they sense the Kraken in his weapon). While he
 * carries the anchor, Drowned within radius can't target him, drop their target and keep their distance, the way
 * creepers fear Narashi.
 */
public final class DrownedFear implements Listener {
    private final boolean enabled;
    private final double radius;
    private final WeaponItems items;
    private final String weaponId;

    public DrownedFear(Plugin plugin, boolean enabled, double radius, WeaponItems items, String weaponId) {
        this.enabled = enabled;
        this.radius = radius;
        this.items = items;
        this.weaponId = weaponId;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 10L, 10L);
    }

    private boolean carries(Player p) {
        for (ItemStack it : p.getInventory().getContents()) {
            if (it != null && items.read(it).map(h -> h.weapon().id().equals(weaponId)).orElse(false)) return true;
        }
        return false;
    }

    private void tick() {
        if (!enabled) return;
        for (Player p : Bukkit.getOnlinePlayers()) if (carries(p)) keepAway(p.getLocation());
    }

    /** Every Drowned within radius of {@code from}: no target, and it backs off. @return how many. */
    int keepAway(Location from) {
        int n = 0;
        for (Entity e : from.getWorld().getNearbyEntities(from, radius, radius, radius)) {
            if (!(e instanceof Drowned d) || d.getLocation().distanceSquared(from) > radius * radius) continue;
            d.setTarget(null);
            Vector away = d.getLocation().toVector().subtract(from.toVector()).setY(0);
            if (away.lengthSquared() < 1e-4) away = new Vector(1, 0, 0);
            d.getPathfinder().moveTo(d.getLocation().add(away.normalize().multiply(radius)), 1.2);
            n++;
        }
        return n;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        if (enabled && event.getEntity() instanceof Drowned && event.getTarget() instanceof Player p && carries(p)) event.setCancelled(true);
    }
}
