package com.houseofel.weapons;

import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.PigZombie;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * The Ship's Bell's call (Kyle 2026-12-19: "100 block radius, all mobs will come to me, increase their speed by 50% as
 * they come"): every hostile mob in range runs to him while the bell rings. The game's own mobs give up on a target
 * beyond about 16-35 blocks, so far ones are walked toward him a stretch at a time and only then set on him.
 */
final class HadalTaunt {
    private static final NamespacedKey HURRY = new NamespacedKey(WeaponItems.NAMESPACE, "hadal_called");
    /** Within this they chase him by themselves; a stretch for the ones further out. */
    private static final double CHASE = 14, STRETCH = 12;

    private static final class Called {
        final Mob mob;
        final UUID by;
        final long until;

        Called(Mob mob, UUID by, long until) {
            this.mob = mob;
            this.by = by;
            this.until = until;
        }
    }

    private final double speed, arrive;
    private final int max;
    private final Function<UUID, Player> players;
    private final Map<UUID, Called> called = new HashMap<>();
    private long ticks;

    /** {@code speed} = +share while coming; {@code arrive} = this close they are at normal speed again. */
    HadalTaunt(double speed, double arrive, int max, Function<UUID, Player> players) {
        this.speed = speed;
        this.arrive = arrive;
        this.max = max;
        this.players = players;
    }

    /** Hostile mobs only: no villagers, animals or pets; endermen and zombified piglins only from close by. */
    static boolean comes(Entity e, double distance) {
        if (!(e instanceof Mob) || !(e instanceof Enemy) || e.hasMetadata("NPC")) return false;
        return !(e instanceof Enderman || e instanceof PigZombie) || distance <= 12;
    }

    /** Calls everything hostile within {@code range} of {@code at} to {@code by}. @return how many. */
    int call(UUID by, Location at, double range, long until) {
        List<Mob> found = new ArrayList<>();
        for (Entity e : at.getWorld().getNearbyEntities(at, range, range, range)) {
            double d = e.getLocation().distance(at);
            if (d <= range && comes(e, d)) found.add((Mob) e);
        }
        found.sort(Comparator.comparingDouble(m -> m.getLocation().distanceSquared(at)));
        int n = Math.min(max, found.size());
        Player p = players.apply(by);
        for (Mob m : found.subList(0, n)) {
            called.put(m.getUniqueId(), new Called(m, by, until));
            if (p != null) ThreatService.force(m, p, until - System.currentTimeMillis());
        }
        return n;
    }

    void tick(long now) {
        ticks++;
        for (Iterator<Called> it = called.values().iterator(); it.hasNext(); ) {
            Called c = it.next();
            Player p = players.apply(c.by);
            if (now > c.until || !c.mob.isValid() || p == null || p.isDead() || p.getWorld() != c.mob.getWorld()) {
                hurry(c.mob, false);
                it.remove();
                continue;
            }
            if ((ticks + c.mob.getEntityId()) % 10 != 0) continue;   // a tenth of them each tick
            double d = c.mob.getLocation().distance(p.getLocation());
            hurry(c.mob, d > arrive);
            if (d <= CHASE) {
                c.mob.setTarget(p);
                continue;
            }
            if (c.mob.getTarget() != null && c.mob.getTarget() != p) c.mob.setTarget(null);
            if ((ticks + c.mob.getEntityId()) % 20 != 0) continue;
            Vector way = p.getLocation().toVector().subtract(c.mob.getLocation().toVector());
            Location next = c.mob.getLocation().add(way.multiply(STRETCH / d));
            if (!c.mob.getPathfinder().moveTo(next, 1.0)) c.mob.getPathfinder().moveTo(p, 1.0);
        }
    }

    private void hurry(Mob m, boolean on) {
        for (Attribute a : List.of(Attribute.MOVEMENT_SPEED, Attribute.FLYING_SPEED)) {
            var inst = m.getAttribute(a);
            if (inst == null || (inst.getModifier(HURRY) != null) == on) continue;
            inst.removeModifier(HURRY);
            if (on) inst.addTransientModifier(new AttributeModifier(HURRY, speed, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        }
    }

    boolean hurried(Mob m) {
        var inst = m.getAttribute(Attribute.MOVEMENT_SPEED);
        return inst != null && inst.getModifier(HURRY) != null;
    }

    void clear() {
        called.values().forEach(c -> hurry(c.mob, false));
        called.clear();
    }
}
