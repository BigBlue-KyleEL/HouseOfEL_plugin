package com.houseofel.weapons;

import com.houseofel.weapons.fx.BubbleFx;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

/**
 * Deep Breath (kit 2026-10-11, controls 2026-11-05: always on, no button): a proximity aura. While Narashi carries the
 * staff (anywhere in her inventory), every ally within radius of her who is underwater - Narashi too - gets breathing
 * time back (air-per-second ticks of air, against the 20 a second drowning takes), so flooded caves and ocean ruins
 * are safe near her. A couple of her small foam bubbles rise from each helped head. Nothing shows on land.
 */
public final class DeepBreath {
    public record Settings(boolean enabled, double radius, int airPerSecond) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true), c.getDouble("radius", 8), c.getInt("air-per-second", 40));
        }
    }

    private final Settings s;
    private final BubbleFx fx;
    private final WeaponItems items;
    private final String staffId;
    private long helped;

    public DeepBreath(Plugin plugin, Settings settings, BubbleFx fx, WeaponItems items, String staffId) {
        this.s = settings;
        this.fx = fx;
        this.items = items;
        this.staffId = staffId;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 10L, 10L);
    }

    private StaffPose pose;
    private long pumps;

    void pose(StaffPose pose) {
        this.pose = pose;
    }

    public Settings settings() {
        return s;
    }

    private void tick() {
        if (!s.enabled()) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (carriesStaff(p) && around(p.getLocation()) > 0 && pose != null) pose.keep(p, "deep_pump", 12);
        }
    }

    private boolean carriesStaff(Player p) {
        for (ItemStack it : p.getInventory().getContents()) {
            if (it != null && items.read(it).map(h -> h.weapon().id().equals(staffId)).orElse(false)) return true;
        }
        return false;
    }

    /** One half-second of the aura around {@code source}. @return how many were helped. */
    int around(Location source) {
        int n = 0;
        double r = s.radius();
        for (Entity e : source.getWorld().getNearbyEntities(source, r, r, r)) {
            if (!(e instanceof LivingEntity le) || !ally(e) || e.getLocation().distanceSquared(source) > r * r) continue;
            Location eye = le.getEyeLocation();
            if (eye.getBlock().getType() != Material.WATER && !eye.getBlock().isLiquid()) continue;
            if (le.getRemainingAir() >= le.getMaximumAir()) continue;
            le.setRemainingAir(Math.min(le.getMaximumAir(), le.getRemainingAir() + s.airPerSecond() / 2));
            fx.nara().helmet(le, 14);
            if (++pumps % 2 == 0 && eye.distanceSquared(source) > 4) fx.nara().air(source.clone().add(0, 1.6, 0), le);
            n++;
            helped++;
        }
        return n;
    }

    private static boolean ally(Entity e) {
        return (e instanceof Player p && !p.hasMetadata("NPC")) || e.getScoreboardTags().contains("hel_narashi_test");
    }
}
