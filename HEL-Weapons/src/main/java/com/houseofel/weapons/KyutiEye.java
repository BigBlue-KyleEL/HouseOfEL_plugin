package com.houseofel.weapons;

import com.houseofel.weapons.engine.KyutiRules;
import com.houseofel.weapons.engine.SkillTag;
import com.houseofel.weapons.fx.KyutiFx;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import io.papermc.paper.event.entity.EntityKnockbackEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.util.Vector;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Eye of the Storm (the big moment): fires on its own when the Wind Gauge is full AND a fight is on (an enemy within
 * ~16 targeting a player) while she holds the staff; otherwise it waits at 100. An ~8 s tornado, radius ~5, that moves
 * with her:
 * <ul>
 *   <li>allies inside (her included) heal ~1 HP every 0.5 s and can't be knocked back;</li>
 *   <li>enemies at its edge (within radius + edge band) spin in place where they are, taking ~1.5 every 0.5 s (bosses
 *       take it but aren't held);</li>
 *   <li>at the end, enemies within ~7 are tossed into one heap a few blocks in front of her (+~4 damage); bosses aren't
 *       moved.</li>
 * </ul>
 * Threat: Support (when it starts). Look: the pack's 3D wind cubes on three tilted rings widening upward (a few big
 * cubes, not streaks), scaled to the radius; the gauge bar turns mint while it runs.
 */
public final class KyutiEye implements Listener {
    public record Settings(boolean enabled, int ticks, double radius, double heal, int healEveryTicks, double edgeBand,
                           double edgeDamage, int damageEveryTicks, double tossRange, double tossDistance,
                           double tossDamage, Set<String> bosses) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            List<String> b = c.getStringList("bosses");
            if (b.isEmpty()) b = List.of("WITHER", "ENDER_DRAGON", "WARDEN", "ELDER_GUARDIAN");
            return new Settings(c.getBoolean("enabled", true), (int) Math.round(c.getDouble("seconds", 8) * 20),
                    c.getDouble("radius", 5), c.getDouble("heal", 1),
                    (int) Math.max(1, Math.round(c.getDouble("heal-interval-ms", 500) / 50.0)), c.getDouble("edge-band", 1.5),
                    c.getDouble("edge-damage", 1.5), (int) Math.max(1, Math.round(c.getDouble("damage-interval-ms", 500) / 50.0)),
                    c.getDouble("toss-range", 7), c.getDouble("toss-distance", 4), c.getDouble("toss-damage", 4), Set.copyOf(b));
        }
    }

    public final class Storm {
        final UUID owner;
        Location center;
        final KyutiFx.Piece tornado;
        /** enemy -> the spot it is held on */
        final Map<UUID, Location> held = new HashMap<>();
        int age;
        public int heals, hits, tossed;

        Storm(UUID owner, Location center) {
            this.owner = owner;
            this.center = center;
            this.tornado = kit.fx().piece(center, "hel_weapons:wind_cubes", "kyuti_wind_cubes", s.radius(), new Vector3f(0, 1, 0), 14f);
        }
    }

    private final Kyuti kit;
    private final Settings s;
    private final Map<UUID, Storm> storms = new HashMap<>();
    private long fired, ticks;

    public KyutiEye(Kyuti kit, Settings settings) {
        this.kit = kit;
        this.s = settings;
        kit.gaugeLock(this::running);
        Bukkit.getScheduler().runTaskTimer(kit.plugin(), this::tick, 1L, 1L);
    }

    public Settings settings() {
        return s;
    }

    public boolean running(Player p) {
        return storms.containsKey(p.getUniqueId());
    }

    /** Starts an Eye on {@code p} now (the auto trigger, and the self-test with a stand-in). */
    public Storm start(UUID owner, Location center) {
        Storm st = new Storm(owner, center.clone());
        storms.put(owner, st);
        fired++;
        center.getWorld().playSound(center, "entity.breeze.wind_burst", 1.0f, 0.7f);
        center.getWorld().playSound(center, "item.trident.riptide_3", 0.7f, 1.3f);
        return st;
    }

    public Storm storm(UUID owner) {
        return storms.get(owner);
    }

    private void tick() {
        ticks++;
        if (ticks % 10 == 0 && s.enabled()) autoTrigger();
        for (Iterator<Map.Entry<UUID, Storm>> it = storms.entrySet().iterator(); it.hasNext(); ) {
            Storm st = it.next().getValue();
            Player owner = Bukkit.getPlayer(st.owner);
            if (owner != null) {
                if (owner.isDead() || owner.getWorld() != st.center.getWorld()) {
                    st.tornado.remove();
                    it.remove();
                    continue;
                }
                st.center = owner.getLocation();
            }
            st.age++;
            step(st, owner);
            if (st.age >= s.ticks()) {
                finish(st, owner);
                it.remove();
            }
        }
    }

    private void autoTrigger() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (running(p) || !kit.holdsStaff(p)) continue;
            KyutiRules.Gauge g = kit.gauge(p);
            if (!KyutiRules.eyeFires(g.full(), kit.fightOn(p), false)) continue;   // full but no fight: it waits at 100
            g.reset();
            start(p.getUniqueId(), p.getLocation());
            ThreatService.record(p, SkillTag.SUPPORT, "Eye of the Storm");
            p.sendActionBar(Component.text("Eye of the Storm!", TextColor.color(0x96ECBE)));
            kit.plugin().getLogger().info("[kyuti] " + p.getName() + " Eye of the Storm");
        }
    }

    private void step(Storm st, Player owner) {
        World w = st.center.getWorld();
        double r = s.radius(), edge = r + s.edgeBand();
        boolean healNow = st.age % s.healEveryTicks() == 0, hitNow = st.age % s.damageEveryTicks() == 0;
        java.util.Set<UUID> seen = new java.util.HashSet<>();
        for (Entity e : w.getNearbyEntities(st.center, edge, edge, edge)) {
            if (!(e instanceof LivingEntity le)) continue;
            double d = horizontal(le.getLocation(), st.center);
            if (Kyuti.ally(le)) {
                if (healNow && d <= r && kit.heal(owner, le, s.heal()) > 0) st.heals++;
                continue;
            }
            if (!kit.enemy(le) || !KyutiRules.onEdge(d, r, s.edgeBand())) continue;
            seen.add(le.getUniqueId());
            boolean boss = s.bosses().contains(le.getType().name());
            if (!boss) {
                Location spot = st.held.computeIfAbsent(le.getUniqueId(), k -> le.getLocation());
                Location to = spot.clone();
                Location now = le.getLocation();
                to.setY(Math.min(now.getY(), spot.getY() + 0.05));
                to.setYaw(now.getYaw() + 40);
                to.setPitch(now.getPitch());
                le.teleport(to);
                le.setVelocity(new Vector(0, Math.min(0, le.getVelocity().getY()), 0));
            }
            if (hitNow && kit.damage(le, owner, s.edgeDamage())) st.hits++;
        }
        st.held.keySet().retainAll(seen);   // she walked away from it: let go
        st.tornado.move(st.center.clone().add(0, 0.1, 0));
        if (st.age % 6 == 0) {
            double a = st.age * 0.35;
            for (int i = 0; i < 2; i++) {
                double b = a + i * Math.PI;
                Vector from = st.center.toVector().add(new Vector(Math.cos(b) * r, 0.4 + (st.age % 18) / 6.0, Math.sin(b) * r));
                Vector tangent = new Vector(-Math.sin(b), 0.15, Math.cos(b)).normalize();
                kit.fx().streak(w, from, tangent, 0.45, 0.3);
            }
        }
    }

    /** The end: enemies within toss-range are thrown into one heap a few blocks in front of her (+damage). */
    private void finish(Storm st, Player owner) {
        st.tornado.remove();
        World w = st.center.getWorld();
        Vector facing = st.center.getDirection().setY(0);
        if (facing.lengthSquared() < 1e-6) facing = new Vector(0, 0, 1);
        Location heap = st.center.clone().add(facing.normalize().multiply(s.tossDistance()));
        double r = s.tossRange();
        List<LivingEntity> toss = new ArrayList<>();
        for (Entity e : w.getNearbyEntities(st.center, r, r, r)) {
            if (e instanceof LivingEntity le && kit.enemy(le) && horizontal(le.getLocation(), st.center) <= r) toss.add(le);
        }
        int i = 0;
        for (LivingEntity le : toss) {
            kit.damage(le, owner, s.tossDamage());
            if (s.bosses().contains(le.getType().name()) || le.isDead()) continue;
            double jitter = 0.5;
            Vector to = heap.toVector().add(new Vector(Math.cos(i) * jitter, 0, Math.sin(i) * jitter)).subtract(le.getLocation().toVector());
            double[] v = KyutiRules.tossVelocity(to.getX(), to.getY(), to.getZ(), 15, 0.08, 0.91, 2.5);
            // next tick, so the hit's own knockback doesn't override the throw
            Bukkit.getScheduler().runTaskLater(kit.plugin(), () -> {
                if (le.isValid() && !le.isDead()) le.setVelocity(new Vector(v[0], v[1], v[2]));
            }, 1L);
            st.tossed++;
            i++;
        }
        kit.fx().ring(w, st.center.toVector().add(new Vector(0, 0.2, 0)), s.radius());
        kit.fx().puff(w, heap.toVector().add(new Vector(0, 0.8, 0)), 10, 0.8);
        w.playSound(st.center, "entity.breeze.wind_burst", 1.0f, 0.9f);
    }

    private static double horizontal(Location a, Location b) {
        return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ());
    }

    /** Allies inside a running Eye can't be knocked back. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onKnockback(EntityKnockbackEvent event) {
        if (storms.isEmpty() || !Kyuti.ally(event.getEntity())) return;
        for (Storm st : storms.values()) {
            if (st.center.getWorld() == event.getEntity().getWorld()
                    && horizontal(event.getEntity().getLocation(), st.center) <= s.radius()) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Storm st = storms.remove(event.getPlayer().getUniqueId());
        if (st != null) st.tornado.remove();
    }

    public void clear() {
        storms.values().forEach(st -> st.tornado.remove());
        storms.clear();
    }

    public long fired() {
        return fired;
    }
}
