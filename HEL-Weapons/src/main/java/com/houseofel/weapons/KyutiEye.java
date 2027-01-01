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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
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
 *   <li>enemies within radius + edge band are swept into its wall and carried round HER, wherever she walks (Kyle 2026-12-24),
 *       taking ~1.5 every 0.5 s (bosses take it but are never moved);</li>
 *   <li>at the end, enemies within ~7 are tossed into one heap a few blocks in front of her (+~4 damage); bosses aren't
 *       moved.</li>
 * </ul>
 * Whoever is carried is let go when she dies, leaves, changes world or puts the staff away. Threat: Support (when it starts).
 * Look: the storm of the Wind Staff V2, seen from above her pinwheel; at the end it folds into two great wings that clap. The
 * gauge bar turns mint while it runs.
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

    /** One enemy in the wall. */
    private static final class Caught {
        final WindCarry.Rider rider;
        final double angle, distance;
        final int number;
        int age;

        Caught(WindCarry.Rider rider, double angle, double distance, int number) {
            this.rider = rider;
            this.angle = angle;
            this.distance = distance;
            this.number = number;
        }
    }

    public final class Storm {
        final UUID owner;
        Location center;
        final KyutiFx.Storm look;
        final Map<UUID, Caught> carried = new LinkedHashMap<>();
        int age, seen;
        public int heals, hits, tossed;

        Storm(UUID owner, Location center) {
            this.owner = owner;
            this.center = center;
            this.look = kit.fx().storm(owner, center);
        }

        void letGo() {
            carried.values().forEach(c -> c.rider.letGo());
            carried.clear();
        }

        void remove() {
            letGo();
            look.end();
        }
    }

    /** eye_throw begins so long before the end: the throw is on its 24th tick. The wings unfold two ticks later. */
    private static final int THROW = 24, WINGS = 22;
    /** She walked away and a wall holds it: further than this from its place, the wind lets go. */
    private static final double LOST = 4;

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
        Storm old = storms.remove(owner);
        if (old != null) old.remove();
        Storm st = new Storm(owner, center.clone());
        storms.put(owner, st);
        kit.pose().play(Bukkit.getPlayer(owner), "eye_start");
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
        // a copy: an enemy with thorns can kill her while the wind hurts it, and her death takes the storm away
        for (Storm st : List.copyOf(storms.values())) {
            if (storms.get(st.owner) != st) continue;
            Player owner = Bukkit.getPlayer(st.owner);
            if (owner != null) {
                if (owner.isDead() || owner.getWorld() != st.center.getWorld()) {
                    storms.remove(st.owner);
                    st.remove();
                    continue;
                }
                st.center = owner.getLocation();
            }
            st.age++;
            step(st, owner);
            if (st.age >= s.ticks() && storms.get(st.owner) == st) {
                finish(st, owner);                                   // still hers: the toss doesn't fill the gauge
                storms.remove(st.owner, st);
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
        boolean hers = owner == null || kit.holdsStaff(owner);        // the staff put away: it lets go of them
        if (!hers) st.letGo();
        for (Entity e : w.getNearbyEntities(st.center, edge, edge, edge)) {
            if (!(e instanceof LivingEntity le)) continue;
            double d = horizontal(le.getLocation(), st.center);
            if (Kyuti.ally(le)) {
                // hearts only every second time: one a second is enough to see
                KyutiFx.Heal look = st.age / s.healEveryTicks() % 2 == 1 ? KyutiFx.Heal.EYE : KyutiFx.Heal.NONE;
                if (healNow && d <= r && kit.heal(owner, le, s.heal(), look, 0) > 0) st.heals++;
                continue;
            }
            if (!kit.enemy(le) || !KyutiRules.onEdge(d, r, s.edgeBand())) continue;
            if (hers && !s.bosses().contains(le.getType().name()) && !st.carried.containsKey(le.getUniqueId())) {
                WindCarry.Rider rider = kit.carry().take(le);
                if (rider != null) st.carried.put(le.getUniqueId(), new Caught(rider, KyutiRules.angle(le.getX() - st.center.getX(), le.getZ() - st.center.getZ()), d, st.seen++));
            }
            if (hitNow && !st.carried.containsKey(le.getUniqueId()) && kit.damage(le, owner, s.edgeDamage())) st.hits++;
        }
        for (Caught c : List.copyOf(st.carried.values())) {
            KyutiRules.Ride at = KyutiRules.eye(c.number, ++c.age, c.angle, c.distance);
            double[] o = at.offset();
            Location goal = st.center.clone().add(o[0], o[1], o[2]);
            boolean on = c.rider.to(goal, KyutiWhirl.turned(c.rider.at().getYaw(), at.yaw())) && horizontal(c.rider.at(), goal) <= LOST;
            if (on && hitNow) {
                if (kit.damage(c.rider.mob, owner, s.edgeDamage())) st.hits++;
                on = c.rider.mob.isValid() && !c.rider.mob.isDead();
            }
            if (!on) {
                c.rider.letGo();
                st.carried.remove(c.rider.mob.getUniqueId());
            }
        }
        if (storms.get(st.owner) != st) return;                       // she died of it: all is over already
        st.look.move(st.center);
        if (owner != null && st.age < s.ticks() - THROW) kit.pose().keep(owner, "eye", 3);
        if (owner != null && hers && st.age == s.ticks() - THROW) kit.pose().play(owner, "eye_throw");
        if (st.age == s.ticks() - WINGS) st.look.wings(owner, st.center);
    }

    /** For the self-tests: this storm ends now, with its throw. */
    void burst(UUID id) {
        Storm st = storms.remove(id);
        if (st != null) finish(st, null);
    }

    /** The end: enemies within toss-range are thrown into one heap a few blocks in front of her (+damage). */
    private void finish(Storm st, Player owner) {
        st.remove();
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
            if (s.bosses().contains(le.getType().name()) || le.isDead() || kit.carry().locked.test(le)) continue;   // Kyle's chain is stronger
            double jitter = 0.5;
            Vector to = heap.toVector().add(new Vector(Math.cos(i) * jitter, 0, Math.sin(i) * jitter)).subtract(le.getLocation().toVector());
            double[] v = KyutiRules.tossVelocity(to.getX(), to.getY(), to.getZ(), 15, 0.08, 0.91, 2.5);
            // next tick, so the hit's own knockback doesn't override the throw
            Bukkit.getScheduler().runTaskLater(kit.plugin(), () -> {
                if (!le.isValid() || le.isDead()) return;
                le.setVelocity(new Vector(v[0], v[1], v[2]));
                kit.carry().softFall(le);
            }, 1L);
            st.tossed++;
            i++;
        }
        st.look.clap(st.center);
        if (st.tossed > 0) Bukkit.getScheduler().runTaskLater(kit.plugin(), () -> kit.fx().heap(heap), 15L);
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

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(org.bukkit.event.entity.PlayerDeathEvent event) {
        Storm st = storms.remove(event.getEntity().getUniqueId());
        if (st != null) st.remove();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Storm st = storms.remove(event.getPlayer().getUniqueId());
        if (st != null) st.remove();
    }

    public void clear() {
        storms.values().forEach(Storm::remove);
        storms.clear();
    }

    public long fired() {
        return fired;
    }
}
