package com.houseofel.weapons;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Hidden feature: <b>Shadow Stroll</b> (kit 2026-10-12): sneaking at night, mobs don't notice her. While she carries the
 * scythe, sneaks, and it is night (world time 13000-23000), hostile mobs can't pick her as a target and lose her if they
 * had her - unless she hit that mob in the last few seconds (attacking breaks the stroll for that mob). Bosses notice.
 */
public final class ShadowStroll implements Listener {
    public record Settings(boolean enabled, long nightFrom, long nightTo, long brokenMs, double radius) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true), c.getLong("night-from", 13000), c.getLong("night-to", 23000),
                    Math.round(c.getDouble("broken-seconds", 6) * 1000), c.getDouble("radius", 24));
        }
    }

    private final Settings s;
    private final WeaponItems items;
    private final String scytheId;
    /** "player:mob" -> when she last hit it. */
    private final Map<String, Long> hits = new HashMap<>();

    public ShadowStroll(Plugin plugin, Settings settings, WeaponItems items, String scytheId) {
        this.s = settings;
        this.items = items;
        this.scytheId = scytheId;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 10L, 10L);
    }

    public Settings settings() {
        return s;
    }

    /** The rule: hidden from this mob right now? */
    static boolean hidden(boolean night, boolean sneaking, boolean carries, boolean boss, long sinceHitMs, long brokenMs) {
        return night && sneaking && carries && !boss && sinceHitMs >= brokenMs;
    }

    boolean night(World w) {
        long t = Math.floorMod(w.getTime(), 24000L);
        return w.getEnvironment() == World.Environment.NORMAL && t >= s.nightFrom() && t <= s.nightTo();
    }

    private boolean carries(Player p) {
        for (ItemStack it : p.getInventory().getContents()) {
            if (it != null && items.read(it).map(h -> h.weapon().id().equals(scytheId)).orElse(false)) return true;
        }
        return false;
    }

    private boolean hiddenFrom(Player p, Entity mob) {
        Long hit = hits.get(p.getUniqueId() + ":" + mob.getUniqueId());
        long since = hit == null ? Long.MAX_VALUE : System.currentTimeMillis() - hit;
        boolean boss = switch (mob.getType().name()) {
            case "WITHER", "ENDER_DRAGON", "WARDEN", "ELDER_GUARDIAN" -> true;
            default -> false;
        };
        return hidden(night(p.getWorld()), p.isSneaking(), carries(p), boss, since, s.brokenMs());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        if (!s.enabled() || !(event.getTarget() instanceof Player p) || !(event.getEntity() instanceof Monster)) return;
        if (event.getReason() == EntityTargetEvent.TargetReason.TARGET_ATTACKED_ENTITY) return;
        if (hiddenFrom(p, event.getEntity())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player p) hits.put(p.getUniqueId() + ":" + event.getEntity().getUniqueId(), System.currentTimeMillis());
    }

    /** Mobs that already had her lose her once she sneaks into the dark. */
    private void tick() {
        if (!s.enabled()) return;
        long now = System.currentTimeMillis();
        hits.values().removeIf(t -> now - t > 60_000);
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.isSneaking() || !night(p.getWorld())) continue;
            for (Entity e : p.getNearbyEntities(s.radius(), s.radius(), s.radius())) {
                if (e instanceof Monster && e instanceof Mob m && p.equals(m.getTarget()) && hiddenFrom(p, m)) m.setTarget(null);
            }
        }
    }
}
