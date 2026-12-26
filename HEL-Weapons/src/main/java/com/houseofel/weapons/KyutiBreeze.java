package com.houseofel.weapons;

import com.houseofel.weapons.engine.KyutiRules;
import com.houseofel.weapons.engine.SkillTag;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Breeze (hold): a breeze cone in front of her (~6 blocks, ~60 degrees). Allies inside heal ~1 HP a second; enemies
 * inside get Slowness I while they stay in it (a short effect refreshed every pulse, so it ends soon after they leave).
 * Threat: Support, once per heal pulse that healed someone. Look: wavy ribbons that fan out of her pinwheel (V2, 2026-12-24).
 */
public final class KyutiBreeze implements Kyuti.Hooks {
    public record Settings(boolean enabled, double range, double angle, double healPerSecond, int slownessLevel,
                           int pulseTicks) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true), c.getDouble("range", 6), c.getDouble("angle", 60),
                    c.getDouble("heal-per-second", 1), c.getInt("slowness-level", 1), c.getInt("pulse-ticks", 5));
        }
    }

    /** Two ribbons leave the pinwheel every so many ticks (kfx.py, BREEZE). */
    private static final int SHOT = 7;

    private final Kyuti kit;
    private final Settings s;
    /** Per player: ticks the current hold has run (pulses count from the start of the hold). */
    private final Map<UUID, Integer> held = new HashMap<>();
    private long heals, slows;

    public KyutiBreeze(Kyuti kit, Settings settings) {
        this.kit = kit;
        this.s = settings;
    }

    public Settings settings() {
        return s;
    }

    @Override
    public void breeze(Player p, long heldMs) {
        if (!s.enabled()) return;
        int t = held.merge(p.getUniqueId(), 1, Integer::sum);
        if (t == 1) kit.pose().play(p, "breeze_in");
        kit.pose().keep(p, "breeze", 3);
        if (t % SHOT == 3) kit.fx().breeze(p, kit.pose().wheel(p), t / SHOT);
        if (t % Math.max(1, s.pulseTicks()) == 1 || s.pulseTicks() <= 1) {
            Location eye = p.getEyeLocation();
            pulse(p, p.getWorld(), eye.toVector(), eye.getDirection().normalize(), t % 20 == 1);
        }
        if (t % 20 == 1) p.getWorld().playSound(p.getLocation(), "entity.breeze.idle_ground", 0.35f, 1.8f);
    }

    @Override
    public void breezeEnd(Player p) {
        if (held.remove(p.getUniqueId()) == null) return;
        kit.pose().drop(p, "breeze");
        String now = kit.pose().current(p);
        if (now != null && now.startsWith("breeze")) kit.pose().play(p, "breeze_out");
    }

    /**
     * One pulse of the cone from {@code eye} along unit {@code look}: slows enemies inside; when {@code healNow}, heals
     * allies inside (healer = {@code p}, may be null in the self-test). @return {enemies slowed, allies healed}
     */
    public int[] pulse(Player p, World w, Vector eye, Vector look, boolean healNow) {
        int slowed = 0, healed = 0;
        double r = s.range();
        Location at = eye.toLocation(w);
        for (Entity e : w.getNearbyEntities(at, r + 1, r + 1, r + 1)) {
            if (!(e instanceof LivingEntity le) || (p != null && e.getUniqueId().equals(p.getUniqueId()))) continue;
            Vector mid = le.getLocation().toVector().add(new Vector(0, le.getHeight() / 2, 0)).subtract(eye);
            if (!KyutiRules.inCone(mid.getX(), mid.getY(), mid.getZ(), look.getX(), look.getY(), look.getZ(), r, s.angle())) continue;
            if (kit.enemy(le)) {
                le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, s.pulseTicks() + 10,
                        Math.max(0, s.slownessLevel() - 1), false, false, true));
                kit.fx().slow(le, s.pulseTicks() + 5);
                slowed++;
            } else if (healNow && Kyuti.ally(le)) {
                if (kit.heal(p, le, s.healPerSecond()) > 0) healed++;
            }
        }
        slows += slowed;
        heals += healed;
        if (healed > 0 && p != null) ThreatService.record(p, SkillTag.SUPPORT, "Breeze heal");
        return new int[]{slowed, healed};
    }

    public String describe() {
        return heals + " Breeze heals, " + slows + " slows";
    }
}
