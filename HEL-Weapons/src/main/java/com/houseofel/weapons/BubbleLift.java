package com.houseofel.weapons;

import com.houseofel.weapons.engine.BubbleRules;
import com.houseofel.weapons.fx.BubbleFx;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Bubble Lift (kit 2026-10-11; controls 2026-11-05 / 2026-12-11: crouch + hold): a rising bubble column at her feet that
 * the whole team can ride up cliffs or builds for a few seconds. Inside it players get vanilla Levitation; at the top
 * they get Slow Falling instead (and keep it a while), so nobody drops. Anyone who leaves the column mid-air, or is
 * still in it when it ends, also gets Slow Falling. One column per player at a time.
 */
public final class BubbleLift implements BubbleStream.Hooks {
    public record Settings(boolean enabled, double radius, double height, long ms, int levitationLevel,
                           int slowFallingTicks) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true), c.getDouble("radius", 1.5), c.getDouble("height", 12),
                    Math.round(c.getDouble("seconds", 6) * 1000), c.getInt("levitation-level", 4),
                    (int) Math.round(c.getDouble("slow-falling-seconds", 6) * 20));
        }
    }

    final class Column {
        final UUID owner;
        final World world;
        final Location base;
        final long until;
        final Set<UUID> riding = new HashSet<>(), topped = new HashSet<>();

        Column(UUID owner, Location base, long until) {
            this.owner = owner;
            this.world = base.getWorld();
            this.base = base;
            this.until = until;
        }
    }

    private final Plugin plugin;
    private final Settings s;
    private final BubbleFx fx;
    final Map<UUID, Column> columns = new HashMap<>();
    private long ticks, lifts;

    public BubbleLift(Plugin plugin, Settings settings, BubbleFx fx) {
        this.plugin = plugin;
        this.s = settings;
        this.fx = fx;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    public Settings settings() {
        return s;
    }

    @Override
    public void lift(Player p) {
        if (!s.enabled() || columns.containsKey(p.getUniqueId())) return;
        open(p.getUniqueId(), p.getLocation());
        plugin.getLogger().info("[bubble_lift] " + p.getName() + " raises a Bubble Lift (" + (int) s.height() + " blocks)");
    }

    Column open(UUID owner, Location at) {
        ThreatService.record(Bukkit.getPlayer(owner), com.houseofel.weapons.engine.SkillTag.UTILITY, "Bubble Lift");
        Location base = at.getBlock().getLocation().add(0.5, 0, 0.5);
        Column c = new Column(owner, base, System.currentTimeMillis() + s.ms());
        columns.put(owner, c);
        lifts++;
        base.getWorld().playSound(base, "block.bubble_column.upwards_inside", 1f, 1f);
        base.getWorld().playSound(base, "block.bubble_column.whirlpool_ambient", 0.6f, 1.4f);
        return c;
    }

    private void tick() {
        if (columns.isEmpty()) return;
        ticks++;
        long now = System.currentTimeMillis();
        for (Iterator<Column> it = columns.values().iterator(); it.hasNext(); ) {
            Column c = it.next();
            boolean over = now > c.until;
            List<LivingEntity> inside = new ArrayList<>();
            double r = s.radius(), h = s.height();
            for (Entity e : c.world.getNearbyEntities(c.base.clone().add(0, h / 2, 0), r + 1, h / 2 + 1, r + 1)) {
                if (!(e instanceof LivingEntity le) || !rider(e)) continue;
                Location l = le.getLocation();
                double dy = l.getY() - c.base.getY();
                if (!over && BubbleRules.inColumn(l.getX() - c.base.getX(), l.getZ() - c.base.getZ(), dy, r, h)) {
                    inside.add(le);
                    if (dy >= h - 0.6 || c.topped.contains(le.getUniqueId())) {
                        // at the top: stop rising, float
                        if (c.topped.add(le.getUniqueId())) {
                            le.removePotionEffect(PotionEffectType.LEVITATION);
                            slowFall(le);
                            fx.mini(c.world, l.toVector().add(new Vector(0, 0.2, 0)), 6, 0.5, 0.8, 0, 0.5);
                        }
                    } else {
                        le.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, 6, s.levitationLevel() - 1, true, false, false));
                        c.riding.add(le.getUniqueId());
                    }
                }
            }
            // left the column mid-air (or it ended under them): never drop anyone
            for (Iterator<UUID> ri = c.riding.iterator(); ri.hasNext(); ) {
                UUID id = ri.next();
                if (inside.stream().anyMatch(le -> le.getUniqueId().equals(id)) && !over) continue;
                ri.remove();
                if (Bukkit.getEntity(id) instanceof LivingEntity le && !le.isOnGround()) {
                    le.removePotionEffect(PotionEffectType.LEVITATION);
                    slowFall(le);
                }
            }
            if (over) {
                it.remove();
                fx.chunks(c.world, c.base.toVector().add(new Vector(0, 0.3, 0)), "foam", 10, s.radius(), 2.5, 0.1, 0.3, -4);
                continue;
            }
            if (ticks % 3 == 0) {   // the column: small foam bubbles streaming up from its base
                double spd = 4;
                fx.mini(c.world, c.base.toVector().add(new Vector(0, 0.1, 0)), 5, s.radius() * 0.9, spd, 0, s.height() / spd);
            }
            if (ticks % 4 == 0) {   // round 2 (Kyle 2026-12-13): wind spiralling up with the bubbles
                fx.wind(c.world, c.base.toVector().add(new Vector(0, 0.1, 0)), s.radius() * 0.95, s.height(), 4);
            }
            if (ticks % 10 == 0) {   // and a puff of smoke-like steam chunks rising off the base
                fx.chunks(c.world, c.base.toVector().add(new Vector(0, 0.4, 0)), "steam", 5, s.radius() * 0.7, 1.2, 0.1, 0.8, 2.5);
            }
            if (ticks % 20 == 0) {
                c.world.playSound(c.base, "block.bubble_column.upwards_ambient", 0.5f, 1.2f);
                c.world.playSound(c.base, "entity.breeze.idle_ground", 0.35f, 1.4f);
            }
        }
    }

    /** Players (the team) ride it; test mobs too (narashi-test). */
    private static boolean rider(Entity e) {
        return (e instanceof Player p && !p.hasMetadata("NPC")) || e.getScoreboardTags().contains("hel_narashi_test");
    }

    private void slowFall(LivingEntity le) {
        le.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, s.slowFallingTicks(), 0, true, false, true));
    }

    public void clear() {
        columns.clear();
    }
}
