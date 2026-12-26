package com.houseofel.weapons;

import com.houseofel.weapons.engine.KyutiRules;
import com.houseofel.weapons.engine.SkillTag;
import com.houseofel.weapons.fx.KyutiFx;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Clearing Wind (skill button, slot 7): a burst around her (radius ~6, cooldown ~12 s). Every ally inside, her
 * included, loses fire, poison, wither and slowness and heals ~6 HP. Fire blocks within 2 of each ally go out (only
 * FIRE / SOUL_FIRE: campfires, candles and every other block stay as they are). Threat: Support.
 */
public final class KyutiClearingWind {
    public record Settings(boolean enabled, double radius, long cooldownMs, double heal, Set<PotionEffectType> cleanse,
                           double extinguishRadius, Set<Material> fireBlocks) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            List<String> effects = c.getStringList("cleanse");
            if (effects.isEmpty()) effects = List.of("POISON", "WITHER", "SLOWNESS");
            List<String> fires = c.getStringList("fire-blocks");
            if (fires.isEmpty()) fires = List.of("FIRE", "SOUL_FIRE");
            return new Settings(c.getBoolean("enabled", true), c.getDouble("radius", 6),
                    Math.round(c.getDouble("cooldown-seconds", 12) * 1000), c.getDouble("heal", 6),
                    effects.stream().map(n -> org.bukkit.Registry.EFFECT.get(org.bukkit.NamespacedKey.minecraft(n.toLowerCase(Locale.ROOT))))
                            .filter(java.util.Objects::nonNull).collect(Collectors.toSet()),
                    c.getDouble("extinguish-radius", 2),
                    fires.stream().map(Material::matchMaterial).filter(java.util.Objects::nonNull).collect(Collectors.toSet()));
        }
    }

    /** Ticks between the press and the burst. */
    public static final int BREATH = 4;

    private final Kyuti kit;
    private final Settings s;
    private long casts;

    public KyutiClearingWind(Kyuti kit, Settings settings) {
        this.kit = kit;
        this.s = settings;
    }

    public Settings settings() {
        return s;
    }

    /**
     * The button. Always fires (the burst goes off even with nobody to help). Clip and cooldown start now; the staff hits the ground
     * {@link #BREATH} ticks later, and only then, from where she stands then, it heals (Kyle 2026-12-24).
     */
    public boolean press(Player p) {
        if (!s.enabled()) return false;
        kit.pose().play(p, "clear");
        kit.fx().clearIn(p);
        int deaths = p.getStatistic(org.bukkit.Statistic.DEATHS);
        burst(p, () -> !p.isOnline() || p.isDead() || p.getStatistic(org.bukkit.Statistic.DEATHS) != deaths ? null : p.getLocation());
        return true;
    }

    /** The burst, {@link #BREATH} ticks from now, from wherever {@code from} then is; null = she is gone, nothing happens. */
    void burst(Player p, java.util.function.Supplier<Location> from) {
        Bukkit.getScheduler().runTaskLater(kit.plugin(), () -> {
            Location at = from.get();
            if (at == null) return;
            clearAt(p, at);
            if (p != null) ThreatService.record(p, SkillTag.SUPPORT, "Clearing Wind");
        }, BREATH);
    }

    /** The burst at {@code center}; {@code healer} may be null (self-test). @return {allies helped, fires put out} */
    public int[] clearAt(Player healer, Location center) {
        casts++;
        int helped = 0, fires = 0;
        List<LivingEntity> allies = new ArrayList<>();
        if (healer != null && Kyuti.ally(healer)) allies.add(healer);
        double r = s.radius();
        for (Entity e : center.getWorld().getNearbyEntities(center, r, r, r)) {
            if (e instanceof LivingEntity le && Kyuti.ally(le) && (healer == null || !e.equals(healer))
                    && e.getLocation().distanceSquared(center) <= r * r) allies.add(le);
        }
        for (LivingEntity a : allies) {
            int late = KyutiRules.ringReaches(Math.hypot(a.getLocation().getX() - center.getX(), a.getLocation().getZ() - center.getZ()));
            if (a.getFireTicks() > 0) kit.fx().tornOff(a, "doused", center, late);
            if (a.hasPotionEffect(PotionEffectType.WITHER)) kit.fx().tornOff(a, "cleansed_wither", center, late);
            else if (a.hasPotionEffect(PotionEffectType.POISON)) kit.fx().tornOff(a, "cleansed_poison", center, late);
            a.setFireTicks(0);
            for (PotionEffectType t : s.cleanse()) a.removePotionEffect(t);
            kit.heal(healer, a, s.heal(), KyutiFx.Heal.BIG, late);
            fires += extinguish(a.getLocation());
            helped++;
        }
        kit.fx().clear(healer, center);
        center.getWorld().playSound(center, "entity.breeze.wind_burst", 0.9f, 1.2f);
        if (fires > 0) center.getWorld().playSound(center, "block.fire.extinguish", 0.6f, 1.4f);
        return new int[]{helped, fires};
    }

    private int extinguish(Location at) {
        int n = 0, r = (int) Math.ceil(s.extinguishRadius());
        double r2 = s.extinguishRadius() * s.extinguishRadius();
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (dx * dx + dy * dy + dz * dz > r2 + 0.5) continue;
                    Block b = at.getBlock().getRelative(dx, dy, dz);
                    if (s.fireBlocks().contains(b.getType())) {
                        b.setType(Material.AIR);
                        n++;
                    }
                }
            }
        }
        return n;
    }

    public long casts() {
        return casts;
    }
}
