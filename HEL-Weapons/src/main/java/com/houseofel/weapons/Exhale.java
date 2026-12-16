package com.houseofel.weapons;

import com.houseofel.weapons.fx.BedrockFx;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * miriyoku's <b>Exhale</b> (kit 2026-10-11: "Exhale (ending it): scythe plants and detonates"; built by Claude Duet
 * 2026-12-11). The moment Eclipse Form ends, an Eclipse scythe is planted in the ground at her feet, void pulls in to it
 * for plant-ticks, then it detonates: every enemy within radius takes damage and is thrown back. No block damage,
 * players never hurt. Look: the Eclipse transform's own approved particles (implode, then burst + ground ring) on
 * Bedrock; Java viewers see the planted Eclipse scythe model (item_display, blade down) and a void dust burst.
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
    private final PlatformService platforms;
    private final double viewRange;
    private long exhales, hits;

    public Exhale(Plugin plugin, Settings settings, Sweep sweep, PlatformService platforms, double viewRange) {
        this.plugin = plugin;
        this.s = settings;
        this.sweep = sweep;
        this.platforms = platforms;
        this.viewRange = viewRange;
    }

    public Settings settings() {
        return s;
    }

    void exhale(Player p) {
        if (s.enabled()) plant(p.getLocation(), p);
    }

    /** Plants at {@code at} and detonates plant-ticks later (owner may be null: plain damage). */
    void plant(Location at, Player owner) {
        Location feet = at.clone();
        exhales++;
        BedrockFx.particle(feet.clone().add(0, 0.8, 0), "hel_weapons:tf_implode", viewRange);
        ItemDisplay planted = javaScythe(feet);
        feet.getWorld().playSound(feet, "item.trident.hit_ground", 1f, 0.6f);
        feet.getWorld().playSound(feet, "block.respawn_anchor.charge", 0.7f, 0.5f);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (planted != null) planted.remove();
            detonate(feet, owner);
        }, s.plantTicks());
        plugin.getLogger().info("[exhale] " + (owner != null ? owner.getName() : "test") + " leaves Eclipse: scythe planted");
    }

    private void detonate(Location c, Player owner) {
        int n = 0;
        double r = s.radius();
        for (Entity e : c.getWorld().getNearbyEntities(c, r, r, r)) {
            if (!sweep.hittable(e) || e.getLocation().distanceSquared(c) > r * r) continue;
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
        Location mid = c.clone().add(0, 0.8, 0);
        BedrockFx.particle(mid, "hel_weapons:tf_burst", viewRange);
        BedrockFx.particle(c.clone().add(0, 0.1, 0), "hel_weapons:tf_ring", viewRange);
        for (Player v : c.getWorld().getPlayers()) {
            if (platforms.isBedrock(v) || v.getLocation().distanceSquared(c) > viewRange * viewRange) continue;
            v.spawnParticle(Particle.DUST, mid, 30, r * 0.4, 0.5, r * 0.4, 0, new Particle.DustOptions(Color.fromRGB(140, 60, 200), 1.6f), true);
            v.spawnParticle(Particle.DUST, mid, 20, r * 0.5, 0.2, r * 0.5, 0, new Particle.DustOptions(Color.fromRGB(30, 0, 12), 1.8f), true);
        }
        c.getWorld().playSound(c, "entity.generic.explode", 0.9f, 0.7f);
        c.getWorld().playSound(c, "block.beacon.deactivate", 1f, 0.6f);
        plugin.getLogger().info("[exhale] detonation hit " + n + " enem" + (n == 1 ? "y" : "ies"));
    }

    /** Java viewers: the Eclipse scythe stuck in the ground, blade down. */
    private ItemDisplay javaScythe(Location feet) {
        boolean anyJava = false;
        for (Player v : feet.getWorld().getPlayers()) {
            if (!platforms.isBedrock(v) && v.getLocation().distanceSquared(feet) <= viewRange * viewRange) anyJava = true;
        }
        if (!anyJava) return null;
        ItemStack stack = new ItemStack(Material.NETHERITE_HOE);
        ItemMeta meta = stack.getItemMeta();
        meta.setItemModel(NamespacedKey.fromString(WeaponItems.look("hel_weapons:miriyoku_scythe_eclipse")));
        stack.setItemMeta(meta);
        ItemDisplay d = feet.getWorld().spawn(feet.clone().add(0, 0.9, 0), ItemDisplay.class, e -> {
            e.setPersistent(false);
            e.setVisibleByDefault(false);
            e.setItemStack(stack);
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            e.setBrightness(new Display.Brightness(15, 15));
            e.setTransformation(new Transformation(new Vector3f(), new Quaternionf().rotateZ((float) Math.toRadians(135)),
                    new Vector3f(1.6f, 1.6f, 1.6f), new Quaternionf()));
        });
        for (Player v : feet.getWorld().getPlayers()) {
            if (!platforms.isBedrock(v) && v.getLocation().distanceSquared(feet) <= viewRange * viewRange) v.showEntity(plugin, d);
        }
        return d;
    }

    long hits() {
        return hits;
    }
}
