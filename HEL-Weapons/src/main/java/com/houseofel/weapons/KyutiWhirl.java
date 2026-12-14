package com.houseofel.weapons;

import com.houseofel.weapons.engine.KyutiRules;
import com.houseofel.weapons.engine.SkillTag;
import com.houseofel.weapons.fx.KyutiFx;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Whirl (skill button, slot 8): up to 3 nearest enemies within ~8 spin in place for ~3 s, taking ~1 damage every
 * 0.5 s; cooldown ~10 s. A hold in place ONLY (Kyle 2026-12-14): no pull, no pin, nothing moves them toward her; each
 * one stays on the spot it was standing on (gravity still works) and turns round and round. Bosses take the damage but
 * aren't held. Threat: Control. Look: a small ring of 3D wind cubes spinning around each one.
 */
public final class KyutiWhirl {
    public record Settings(boolean enabled, double radius, int maxTargets, int ticks, double damage, int damageEveryTicks,
                           long cooldownMs, float spinPerTick, Set<String> bosses) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            List<String> b = c.getStringList("bosses");
            if (b.isEmpty()) b = List.of("WITHER", "ENDER_DRAGON", "WARDEN", "ELDER_GUARDIAN");
            return new Settings(c.getBoolean("enabled", true), c.getDouble("radius", 8), c.getInt("max-targets", 3),
                    (int) Math.round(c.getDouble("seconds", 3) * 20), c.getDouble("damage", 1),
                    (int) Math.max(1, Math.round(c.getDouble("damage-interval-ms", 500) / 50.0)),
                    Math.round(c.getDouble("cooldown-seconds", 10) * 1000), (float) c.getDouble("spin-degrees-per-tick", 36),
                    Set.copyOf(b));
        }
    }

    private final class Spin {
        final UUID owner;
        final LivingEntity mob;
        final Location spot;
        final boolean held;
        final KyutiFx.Piece cubes;
        int age;

        Spin(UUID owner, LivingEntity mob, boolean held) {
            this.owner = owner;
            this.mob = mob;
            this.spot = mob.getLocation();
            this.held = held;
            this.cubes = kit.fx().piece(ring(mob), "hel_weapons:wind_cubes", "kyuti_wind_cubes",
                    Math.max(0.7, mob.getWidth() * 1.4), new Vector3f(0, 1, 0), 24f);
        }
    }

    private final Kyuti kit;
    private final Settings s;
    private final List<Spin> spins = new ArrayList<>();
    private long casts, ticksHeld, damageTicks;

    public KyutiWhirl(Kyuti kit, Settings settings) {
        this.kit = kit;
        this.s = settings;
        Bukkit.getScheduler().runTaskTimer(kit.plugin(), this::tick, 1L, 1L);
    }

    public Settings settings() {
        return s;
    }

    /** The button. @return true when at least one enemy was caught (only then does the cooldown start) */
    public boolean press(Player p) {
        if (!s.enabled()) return false;
        int n = whirlAt(p, p.getLocation());
        if (n == 0) {
            p.sendActionBar(Component.text("Whirl: no enemies near", TextColor.color(0x6ED6CE)));
            return false;
        }
        ThreatService.record(p, SkillTag.CONTROL, "Whirl");
        p.getWorld().playSound(p.getLocation(), "entity.breeze.charge", 0.8f, 1.4f);
        return true;
    }

    /** Catches the nearest enemies around {@code center} (owner may be null: self-test). @return how many */
    public int whirlAt(Player owner, Location center) {
        List<LivingEntity> found = new ArrayList<>();
        double r = s.radius();
        for (Entity e : center.getWorld().getNearbyEntities(center, r, r, r)) {
            if (kit.enemy(e) && !spinning(e)) found.add((LivingEntity) e);
        }
        double[] d = new double[found.size()];
        for (int i = 0; i < d.length; i++) d[i] = found.get(i).getLocation().distance(center);
        int n = 0;
        for (int i : KyutiRules.nearest(d, r, s.maxTargets())) {
            LivingEntity mob = found.get(i);
            boolean boss = s.bosses().contains(mob.getType().name());
            spins.add(new Spin(owner == null ? null : owner.getUniqueId(), mob, !boss));
            n++;
        }
        if (n > 0) casts++;
        return n;
    }

    public boolean spinning(Entity e) {
        for (Spin sp : spins) if (sp.mob.equals(e)) return true;
        return false;
    }

    public int active() {
        return spins.size();
    }

    private static Location ring(LivingEntity mob) {
        return mob.getLocation().add(0, mob.getHeight() * 0.15, 0);
    }

    private void tick() {
        for (Iterator<Spin> it = spins.iterator(); it.hasNext(); ) {
            Spin sp = it.next();
            sp.age++;
            LivingEntity mob = sp.mob;
            if (!mob.isValid() || mob.isDead() || sp.age > s.ticks()) {
                sp.cubes.remove();
                if (mob.isValid()) kit.fx().puff(mob.getWorld(), mob.getLocation().toVector().add(new Vector(0, 0.6, 0)), 5, 0.4);
                it.remove();
                continue;
            }
            if (sp.held) {
                // stay on the spot (x / z); falling is allowed, never pulled anywhere; turn round and round
                Location now = mob.getLocation();
                Location to = sp.spot.clone();
                to.setY(Math.min(now.getY(), sp.spot.getY() + 0.05));
                to.setYaw(now.getYaw() + s.spinPerTick());
                to.setPitch(now.getPitch());
                mob.teleport(to);
                Vector v = mob.getVelocity();
                mob.setVelocity(new Vector(0, Math.min(0, v.getY()), 0));
                ticksHeld++;
            }
            if (sp.age % s.damageEveryTicks() == 0) {
                Player owner = sp.owner == null ? null : Bukkit.getPlayer(sp.owner);
                kit.damage(mob, owner, s.damage());
                damageTicks++;
            }
            sp.cubes.move(ring(mob));
        }
    }

    public void clear() {
        spins.forEach(sp -> sp.cubes.remove());
        spins.clear();
    }

    public String describe() {
        return casts + " Whirls, " + ticksHeld + " held ticks, " + damageTicks + " damage ticks";
    }
}
