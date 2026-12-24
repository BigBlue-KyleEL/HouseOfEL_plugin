package com.houseofel.weapons;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

/**
 * miriyoku's <b>Exhale</b> (kit 2026-10-11: "Exhale (ending it): scythe plants and detonates"), its rules: plant-ticks
 * after Eclipse Form ends, every enemy within radius of her takes damage and is thrown back. No block damage, players
 * never hurt. The film around it (V2, 2026-12-24) is {@link EclipseTransform}'s.
 */
public final class Exhale {
    public record Settings(boolean enabled, int plantTicks, double radius, double damage, double knockback) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true), c.getInt("plant-ticks", 15), c.getDouble("radius", 5),
                    c.getDouble("damage", 8), c.getDouble("knockback", 0.7));
        }
    }

    private final Plugin plugin;
    private final Settings s;
    private final Sweep sweep;
    private long exhales, hits;

    public Exhale(Plugin plugin, Settings settings, Sweep sweep) {
        this.plugin = plugin;
        this.s = settings;
        this.sweep = sweep;
    }

    public Settings settings() {
        return s;
    }

    /** The rules alone, without her (duet-test): the blast at {@code at}, plant-ticks from now. */
    void plant(Location at) {
        Location feet = at.clone();
        Bukkit.getScheduler().runTaskLater(plugin, () -> detonate(feet, null, true), s.plantTicks());
    }

    /** The planted scythe goes off round {@code c} (owner may be null: plain damage); {@code hurts} false = only the noise. */
    void detonate(Location c, Player owner, boolean hurts) {
        exhales++;
        int n = 0;
        double r = s.radius();
        for (Entity e : c.getWorld().getNearbyEntities(c, r, r, r)) {
            if (!hurts || !sweep.hittable(e) || e.getLocation().distanceSquared(c) > r * r) continue;
            LivingEntity m = (LivingEntity) e;
            if (owner != null && owner.isOnline()) sweep.damage(m, owner, s.damage());
            else {
                m.setNoDamageTicks(0);
                m.damage(s.damage());
            }
            Vector push = m.getLocation().toVector().subtract(c.toVector()).setY(0);
            push = (push.lengthSquared() < 1e-4 ? new Vector(1, 0, 0) : push.normalize()).multiply(s.knockback()).setY(0.4);
            if (m.isValid()) m.setVelocity(m.getVelocity().add(push));
            n++;
        }
        hits += n;
        c.getWorld().playSound(c, "entity.generic.explode", 0.9f, 0.7f);
        c.getWorld().playSound(c, "block.beacon.deactivate", 1f, 0.6f);
        plugin.getLogger().info("[exhale] detonation hit " + n + " enem" + (n == 1 ? "y" : "ies"));
    }

    long hits() {
        return hits;
    }
}
