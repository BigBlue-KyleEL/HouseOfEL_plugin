package com.houseofel.weapons;

import com.houseofel.weapons.fx.DuckyFx;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Hidden feature: <b>Encore</b> (kit 2026-10-11): 39 Note Bullet hits in a row without a miss -> a huge note burst with
 * an original little jingle, and nearby mobs are stunned for a moment (no AI). A note that ends without hitting a mob
 * (range, a wall) is a miss and resets the count.
 */
public final class Encore implements NoteBullets.Listener {
    public record Settings(boolean enabled, int hits, double radius, int stunTicks) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true), c.getInt("hits", 39), c.getDouble("radius", 6),
                    c.getInt("stun-ticks", 39));
        }
    }

    /** Mi-Ku: a short rising jingle (pitches), one every 3 ticks. */
    private static final float[] JINGLE = {0.84f, 1.0f, 1.12f, 1.33f, 1.12f, 1.5f, 1.68f};

    private final Plugin plugin;
    private final Settings s;
    private final Sweep sweep;
    private final DuckyFx fx;
    private final Map<UUID, Integer> streak = new HashMap<>();
    private long encores;

    public Encore(Plugin plugin, Settings settings, Sweep sweep, DuckyFx fx) {
        this.plugin = plugin;
        this.s = settings;
        this.sweep = sweep;
        this.fx = fx;
    }

    public Settings settings() {
        return s;
    }

    /** @return true when this hit completes an Encore. */
    boolean count(UUID who) {
        int n = streak.merge(who, 1, Integer::sum);
        if (n >= s.hits()) {
            streak.put(who, 0);
            return true;
        }
        return false;
    }

    @Override
    public void hitMob(Player p, LivingEntity mob) {
        if (s.enabled() && count(p.getUniqueId())) encore(p);
    }

    @Override
    public void miss(Player p) {
        streak.put(p.getUniqueId(), 0);
    }

    void encore(Player p) {
        encores++;
        org.bukkit.util.Vector c = p.getLocation().add(0, 1.6, 0).toVector();
        fx.noteBurst(p.getWorld(), c, 39, s.radius());
        fx.chunks(p.getWorld(), c, 24, 1, 5, 0.12, 0.4, -4);
        for (int i = 0; i < JINGLE.length; i++) {
            float pitch = JINGLE[i];
            Bukkit.getScheduler().runTaskLater(plugin, () -> p.getWorld().playSound(p.getLocation(), "block.note_block.bell", 1f, pitch), i * 3L);
        }
        double r = s.radius();
        for (Entity e : p.getNearbyEntities(r, r, r)) {
            if (!(e instanceof Mob m) || !sweep.hittable(e) || !m.isAware()) continue;
            m.setAware(false);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (m.isValid()) m.setAware(true);
            }, s.stunTicks());
        }
        p.sendActionBar(net.kyori.adventure.text.Component.text("Encore!", net.kyori.adventure.text.format.TextColor.color(0x39C5BB)));
        plugin.getLogger().info("[encore] " + p.getName() + " hit 39 in a row");
    }
}
