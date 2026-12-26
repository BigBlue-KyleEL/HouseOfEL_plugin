package com.houseofel.weapons;

import com.houseofel.weapons.engine.KyutiRules;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Gusts (tap): a wind bolt flies ~12 blocks; the first enemy it reaches takes 2 and a small push. Every ally it passes
 * within 1 block heals 1 HP (at most once per ally per second); allies don't stop it. Passive mobs and pets are never
 * hurt (config {@code tap-hurts-passive}): the gust only pushes them and wakes the hidden features
 * ({@link Kyuti.Hooks#touchedPassive}). Fire-rate cap ~300 ms. A small aim help bends it toward the enemy closest to her
 * aim (phone). Simulated server-side like Narashi's bubbles (no entities); drawn by {@link com.houseofel.weapons.fx.KyutiFx#gust}.
 */
public final class KyutiGusts implements Kyuti.Hooks {
    public record Settings(double range, double speed, double damage, double knockback, long minTapMs, double hitRadius,
                           double heal, double allyRadius, long allyHealMs, double assistDegrees, double assistTurn,
                           int maxPerPlayer, int maxServer) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getDouble("range", 12), c.getDouble("speed", 1.5), c.getDouble("damage", 2),
                    c.getDouble("knockback", 0.35), c.getLong("min-tap-interval-ms", 300), c.getDouble("hit-radius", 0.4),
                    c.getDouble("ally-heal", 1), c.getDouble("ally-radius", 1), c.getLong("ally-heal-interval-ms", 1000),
                    c.getDouble("aim-assist.degrees", 10), c.getDouble("aim-assist.turn", 0.15),
                    c.getInt("max.per-player", 4), c.getInt("max.server", 40));
        }
    }

    private static final class Bolt {
        final UUID shooter;
        final World world;
        Vector pos, dir;
        final LivingEntity target;
        double travelled;
        /** The wind that is drawn; it flies by itself. */
        com.houseofel.weapons.fx.KyutiFx.Lasting wind;

        Bolt(UUID shooter, World world, Vector pos, Vector dir, LivingEntity target) {
            this.shooter = shooter;
            this.world = world;
            this.pos = pos;
            this.dir = dir;
            this.target = target;
        }
    }

    private final Kyuti kit;
    private final Settings s;
    private final List<Bolt> live = new ArrayList<>();
    private final Map<UUID, Long> lastGust = new HashMap<>();
    private final Map<UUID, Long> allyHealed = new HashMap<>();
    private long fired, hits, heals, pushes, ticks;

    public KyutiGusts(Kyuti kit, Settings settings) {
        this.kit = kit;
        this.s = settings;
        Bukkit.getScheduler().runTaskTimer(kit.plugin(), this::tick, 1L, 1L);
    }

    public Settings settings() {
        return s;
    }

    @Override
    public void gust(Player p) {
        long now = System.currentTimeMillis();
        if (!KyutiRules.gustReady(lastGust.get(p.getUniqueId()), now, s.minTapMs())) return;   // fire-rate cap
        long mine = live.stream().filter(b -> b.shooter.equals(p.getUniqueId())).count();
        if (live.size() >= s.maxServer() || mine >= s.maxPerPlayer()) return;
        lastGust.put(p.getUniqueId(), now);
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        Vector right = new Vector(-dir.getZ(), 0, dir.getX());
        if (right.lengthSquared() < 1e-6) right = new Vector(1, 0, 0);
        Vector start = eye.toVector().add(dir.clone().multiply(0.6)).add(right.normalize().multiply(0.25)).add(new Vector(0, -0.15, 0));
        Bolt b = new Bolt(p.getUniqueId(), p.getWorld(), start, dir, assistTarget(p));
        // the aim help bends its way: what is drawn flies straight there
        Vector to = b.target == null ? dir : b.target.getLocation().add(0, b.target.getHeight() / 2, 0).toVector().subtract(start).normalize();
        b.wind = kit.fx().gust(p, start.toLocation(p.getWorld()), to, kit.pose().gust(p));
        live.add(b);
        fired++;
        p.getWorld().playSound(eye, "entity.breeze.shoot", 0.45f, 1.6f);
    }

    /** Fires one gust from a spot (self-test: no player needed for the flight itself). */
    public void spawn(UUID shooter, World w, Vector start, Vector dir) {
        Bolt b = new Bolt(shooter, w, start.clone(), dir.clone().normalize(), null);
        b.wind = kit.fx().gust(null, start.toLocation(w), b.dir, 0);
        live.add(b);
    }

    public int liveCount() {
        return live.size();
    }

    public long hits() {
        return hits;
    }

    public long heals() {
        return heals;
    }

    public long pushes() {
        return pushes;
    }

    private LivingEntity assistTarget(Player p) {
        if (s.assistDegrees() <= 0) return null;
        Location eye = p.getEyeLocation();
        Vector look = eye.getDirection().normalize();
        double cos = Math.cos(Math.toRadians(s.assistDegrees()));
        LivingEntity best = null;
        double bestDot = cos, r = s.range();
        for (Entity e : p.getNearbyEntities(r, r, r)) {
            if (!kit.tapEnemy(e)) continue;
            LivingEntity le = (LivingEntity) e;
            Vector to = le.getLocation().add(0, le.getHeight() / 2, 0).toVector().subtract(eye.toVector());
            double d = to.length();
            if (d < 0.5 || d > r) continue;
            double dot = to.multiply(1 / d).dot(look);
            if (dot > bestDot && p.hasLineOfSight(le)) {
                bestDot = dot;
                best = le;
            }
        }
        return best;
    }

    private void tick() {
        long now = System.currentTimeMillis();
        for (Iterator<Bolt> it = live.iterator(); it.hasNext(); ) {
            Bolt b = it.next();
            if (!step(b, Bukkit.getPlayer(b.shooter), now)) it.remove();
        }
        if (++ticks % 200 == 0) allyHealed.entrySet().removeIf(e -> now - e.getValue() > 10_000);
    }

    /** Moves a gust one tick. @return false when it ended. */
    private boolean step(Bolt b, Player shooter, long now) {
        if (b.target != null && b.target.isValid() && !b.target.isDead()) {
            Vector to = b.target.getLocation().add(0, b.target.getHeight() / 2, 0).toVector().subtract(b.pos);
            if (to.lengthSquared() > 1e-4) b.dir = b.dir.clone().multiply(1 - s.assistTurn()).add(to.normalize().multiply(s.assistTurn())).normalize();
        }
        double len = Math.min(s.speed(), s.range() - b.travelled);
        if (len <= 0) return false;      // it met nothing: the wind thins out by itself
        RayTraceResult hit = b.world.rayTrace(b.pos.toLocation(b.world), b.dir, len, FluidCollisionMode.NEVER, true,
                s.hitRadius(), e -> !e.getUniqueId().equals(b.shooter) && (kit.tapEnemy(e) || kit.gentle(e)));
        Vector end = hit == null ? b.pos.clone().add(b.dir.clone().multiply(len)) : hit.getHitPosition();
        if (shooter != null) healAllies(shooter, b, end, now);   // allies along this tick's stretch
        if (hit != null) {
            if (hit.getHitEntity() instanceof LivingEntity le) {
                Vector push = b.dir.clone().setY(0);
                if (push.lengthSquared() > 1e-6) push.normalize();
                if (kit.tapEnemy(le)) {
                    if (kit.damage(le, shooter, s.damage())) hits++;
                    if (le.isValid() && !le.isDead()) le.setVelocity(le.getVelocity().add(push.multiply(s.knockback())).setY(0.18));
                } else {
                    // passive mob / pet: never hurt, only pushed; the hidden features take it from here
                    le.setVelocity(le.getVelocity().add(push.multiply(kit.settings().passivePush())).setY(0.15));
                    pushes++;
                    if (shooter != null) kit.passiveTouched(shooter, le);
                }
            }
            if (b.wind != null) b.wind.end();
            kit.fx().gustHit(end.toLocation(b.world));
            if (shooter != null) b.world.playSound(end.toLocation(b.world), "entity.breeze.wind_burst", 0.35f, 1.7f);
            return false;
        }
        b.pos = end;
        b.travelled += len;
        return true;
    }

    private void healAllies(Player shooter, Bolt b, Vector end, long now) {
        double r = s.allyRadius();
        double[] a = {b.pos.getX(), b.pos.getY(), b.pos.getZ()}, z = {end.getX(), end.getY(), end.getZ()};
        for (Player ally : b.world.getPlayers()) {
            if (ally.getUniqueId().equals(b.shooter) || !Kyuti.ally(ally)) continue;
            Location l = ally.getLocation();
            if (l.distanceSquared(end.toLocation(b.world)) > (s.speed() + 3) * (s.speed() + 3)) continue;
            // closest point of her body (feet to head) to the gust
            double best = Double.MAX_VALUE;
            for (double h = 0.2; h <= ally.getHeight(); h += 0.4) {
                best = Math.min(best, KyutiRules.distToSegment(new double[]{l.getX(), l.getY() + h, l.getZ()}, a, z));
            }
            if (best > r) continue;
            Long last = allyHealed.get(ally.getUniqueId());
            if (last != null && now - last < s.allyHealMs()) continue;
            allyHealed.put(ally.getUniqueId(), now);
            if (kit.heal(shooter, ally, s.heal()) > 0) heals++;
        }
    }

    public String describe() {
        return fired + " gusts, " + hits + " hits, " + heals + " ally heals, " + pushes + " gentle pushes";
    }
}
