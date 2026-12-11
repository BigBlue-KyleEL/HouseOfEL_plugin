package com.houseofel.weapons;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Axolotl;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Hidden feature: <b>Axolotl Friend</b> (kit 2026-10-12, her animal pick): while she is in water carrying the scythe,
 * axolotls near her swim after her (staying a few blocks away), and attack the mob she last hit underwater (they swim
 * at it and bite it: bite damage a second within bite-range, credited to the axolotl). Leashed
 * axolotls are left to their owner.
 */
public final class AxolotlFriend implements Listener {
    public record Settings(boolean enabled, double radius, double keep, double speed, long helpMs, double bite,
                           double biteRange) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true), c.getDouble("radius", 16), c.getDouble("keep-distance", 3),
                    c.getDouble("speed", 1.3), Math.round(c.getDouble("help-seconds", 6) * 1000), c.getDouble("bite", 2),
                    c.getDouble("bite-range", 2));
        }
    }

    private final Settings s;
    private final WeaponItems items;
    private final Sweep sweep;
    private final String scytheId;
    /** Her last hit: player -> (mob, when). */
    private final Map<UUID, Object[]> lastHit = new HashMap<>();
    private long rallied, bites;

    long bites() {
        return bites;
    }

    public AxolotlFriend(Plugin plugin, Settings settings, WeaponItems items, Sweep sweep, String scytheId) {
        this.s = settings;
        this.items = items;
        this.sweep = sweep;
        this.scytheId = scytheId;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    public Settings settings() {
        return s;
    }

    private boolean carries(Player p) {
        for (ItemStack it : p.getInventory().getContents()) {
            if (it != null && items.read(it).map(h -> h.weapon().id().equals(scytheId)).orElse(false)) return true;
        }
        return false;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player p && event.getEntity() instanceof LivingEntity le && sweep.hittable(le)) {
            lastHit.put(p.getUniqueId(), new Object[]{le, System.currentTimeMillis()});
        }
    }

    private void tick() {
        if (!s.enabled()) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.isInWater() || !carries(p)) continue;
            Object[] h = lastHit.get(p.getUniqueId());
            LivingEntity prey = h != null && System.currentTimeMillis() - (long) h[1] < s.helpMs() ? (LivingEntity) h[0] : null;
            rally(p.getLocation(), prey);
        }
    }

    /** Axolotls around {@code her}: attack {@code prey} (if in water and alive), else follow her. @return how many. */
    int rally(Location her, LivingEntity prey) {
        int n = 0;
        double r = s.radius();
        for (Entity e : her.getWorld().getNearbyEntities(her, r, r, r)) {
            if (!(e instanceof Axolotl a) || a.isLeashed() || a.isDead()) continue;
            if (prey != null && prey.isValid() && !prey.isDead() && prey.isInWater() && prey.getLocation().distanceSquared(her) <= r * r) {
                // axolotls run on the "brain" AI, where setTarget doesn't stick: swim at it and bite it ourselves
                a.setTarget(prey);
                a.getPathfinder().moveTo(prey, s.speed());
                if (a.getLocation().distanceSquared(prey.getLocation()) <= s.biteRange() * s.biteRange()) {
                    prey.damage(s.bite(), a);
                    bites++;
                }
            } else if (a.getLocation().distanceSquared(her) > s.keep() * s.keep()) {
                a.getPathfinder().moveTo(her, s.speed());
            }
            n++;
            rallied++;
        }
        return n;
    }
}
