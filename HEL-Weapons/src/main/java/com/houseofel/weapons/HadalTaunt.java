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
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Ship's Bell's call (Kyle 2026-12-19: "100 block radius, all mobs will come to me, increase their speed by 50% as
 * they come"; third round: "all mobs are taunted to the Anchor not me ... they are attracted to that sound"): every hostile
 * mob in range runs to the bell while it rings and stays there, after nobody. They are walked a stretch at a time, because
 * the game's path finding gives up on far goals.
 */
final class HadalTaunt {
    private static final NamespacedKey HURRY = new NamespacedKey(WeaponItems.NAMESPACE, "hadal_called");
    private static final double STRETCH = 12;

    private static final class Called {
        final Mob mob;
        final Location to;
        final long until;

        Called(Mob mob, Location to, long until) {
            this.mob = mob;
            this.to = to;
            this.until = until;
        }
    }

    private final double speed, arrive;
    private final int max;
    private final Map<UUID, Called> called = new HashMap<>();
    private long ticks;

    /** {@code speed} = +share while coming; {@code arrive} = this close they are at normal speed again. */
    HadalTaunt(double speed, double arrive, int max) {
        this.speed = speed;
        this.arrive = arrive;
        this.max = max;
    }

    /** Hostile mobs only: no villagers, animals or pets; endermen and zombified piglins only from close by. */
    static boolean comes(Entity e, double distance) {
        if (!(e instanceof Mob) || !(e instanceof Enemy) || e.hasMetadata("NPC")) return false;
        return !(e instanceof Enderman || e instanceof PigZombie) || distance <= 12;
    }

    /** Calls everything hostile within {@code range} of {@code at} there. @return how many. */
    int call(Location at, double range, long until) {
        List<Mob> found = new ArrayList<>();
        for (Entity e : at.getWorld().getNearbyEntities(at, range, range, range)) {
            double d = e.getLocation().distance(at);
            if (d <= range && comes(e, d)) found.add((Mob) e);
        }
        found.sort(Comparator.comparingDouble(m -> m.getLocation().distanceSquared(at)));
        int n = Math.min(max, found.size());
        for (Mob m : found.subList(0, n)) {
            called.put(m.getUniqueId(), new Called(m, at.clone(), until));
            m.setTarget(null);
        }
        return n;
    }

    void tick(long now) {
        ticks++;
        for (Iterator<Called> it = called.values().iterator(); it.hasNext(); ) {
            Called c = it.next();
            if (now > c.until || !c.mob.isValid() || c.to.getWorld() != c.mob.getWorld()) {
                hurry(c.mob, false);
                it.remove();
                continue;
            }
            if ((ticks + c.mob.getEntityId()) % 10 != 0) continue;   // a tenth of them each tick
            double d = c.mob.getLocation().distance(c.to);
            hurry(c.mob, d > arrive);
            if (c.mob.getTarget() != null) c.mob.setTarget(null);
            if (d < 2.5) {
                c.mob.getPathfinder().stopPathfinding();
                continue;
            }
            Vector way = c.to.toVector().subtract(c.mob.getLocation().toVector());
            Location next = d <= STRETCH ? c.to : c.mob.getLocation().add(way.multiply(STRETCH / d));
            if (!c.mob.getPathfinder().moveTo(next, 1.0)) c.mob.getPathfinder().moveTo(c.to, 1.0);
        }
    }

    boolean called(UUID mob) {
        return called.containsKey(mob);
    }

    private void hurry(Mob m, boolean on) {
        for (Attribute a : List.of(Attribute.MOVEMENT_SPEED, Attribute.FLYING_SPEED)) {
            var inst = m.getAttribute(a);
            if (inst == null || (inst.getModifier(HURRY) != null) == on) continue;
            inst.removeModifier(HURRY);
            if (on) inst.addTransientModifier(new AttributeModifier(HURRY, speed, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        }
    }

    void clear() {
        called.values().forEach(c -> hurry(c.mob, false));
        called.clear();
    }
}
