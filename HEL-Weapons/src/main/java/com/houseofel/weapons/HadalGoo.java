package com.houseofel.weapons;

import com.houseofel.weapons.fx.GooFx;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The black goo of one Kraken's Maw (Kyle 2026-12-22: "an actual strand that grabs hold of the enemies within range and
 * pulling them to the center ... like the chained version, but the one restraining them is the black goo"): an arm of it
 * shoots out of the anchor to every enemy in range, wraps round it, holds it fast and hauls it in, in heaves, until the
 * slam. Drawn by {@link GooFx}; the haul is the same formula on both sides, so Bedrock's arms can run by themselves.
 */
final class HadalGoo {
    private static final NamespacedKey STUCK = new NamespacedKey(WeaponItems.NAMESPACE, "hadal_goo");
    private static final List<Attribute> STILL = List.of(Attribute.MOVEMENT_SPEED, Attribute.FLYING_SPEED, Attribute.JUMP_STRENGTH);
    /** New arms a tick: they lash out one after the other. */
    private static final int A_TICK = 3;
    /** This far above and below it (blocks): not what walks in a cave under it. */
    static final double HIGH = 8;

    private static final class Grab {
        final LivingEntity mob;
        final GooFx.Arm arm;
        int age, blocked;
        Vector last;

        Grab(LivingEntity mob, GooFx.Arm arm) {
            this.mob = mob;
            this.arm = arm;
        }
    }

    private final Location at;
    private final double radius;
    private final Sweep sweep;
    private final GooFx fx;
    private final Map<UUID, Grab> held = new HashMap<>();

    HadalGoo(Location at, double radius, Sweep sweep, GooFx fx) {
        this.at = at;
        this.radius = radius;
        this.sweep = sweep;
        this.fx = fx;
    }

    /** Every tick while the Maw is open. */
    void tick() {
        fx.tick();
        int fresh = 0;
        List<LivingEntity> near = new ArrayList<>();
        for (Entity e : at.getWorld().getNearbyEntities(at, radius, HIGH, radius)) {
            if (sweep.hittable(e) && !held.containsKey(e.getUniqueId()) && covers(e)) near.add((LivingEntity) e);
        }
        near.sort(java.util.Comparator.comparingDouble(e -> e.getLocation().distanceSquared(at)));
        for (LivingEntity e : near) {
            if (fresh++ >= A_TICK) break;
            held.put(e.getUniqueId(), new Grab(e, fx.arm(e)));
            still(e, true);
            e.getWorld().playSound(e.getLocation(), "entity.slime.attack", 1f, 0.5f);
            e.getWorld().playSound(e.getLocation(), "block.honey_block.slide", 1f, 0.6f);
        }
        for (Iterator<Grab> it = held.values().iterator(); it.hasNext(); ) {
            Grab g = it.next();
            if (!g.mob.isValid() || g.mob.isDead() || g.mob.getWorld() != at.getWorld() || g.mob.getLocation().distance(at) > radius + 4) {
                still(g.mob, false);
                g.arm.remove();
                it.remove();
                continue;
            }
            haul(g);
            g.arm.tick(g.mob);
        }
    }

    private void haul(Grab g) {
        g.age++;
        Vector in = at.toVector().subtract(g.mob.getLocation().toVector()).setY(0);
        double far = in.length(), step = GooFx.pulled((g.age + 1) / 20.0) - GooFx.pulled(g.age / 20.0);
        Vector now = g.mob.getLocation().toVector();
        // a step in the way: over it
        g.blocked = g.last != null && step > 0.03 && far > GooFx.NEAR + 0.3 && now.clone().subtract(g.last).setY(0).length() < step * 0.3 ? g.blocked + 1 : 0;
        g.last = now;
        double y = g.blocked >= 3 ? 0.42 : Math.min(0, g.mob.getVelocity().getY());
        if (g.blocked >= 3) g.blocked = 0;
        Vector v = far <= GooFx.NEAR || step <= 0 ? new Vector() : in.multiply(Math.min(step, far - GooFx.NEAR) / far);
        g.mob.setVelocity(v.setY(y));
        g.mob.setFallDistance(0);
    }

    private static void still(LivingEntity mob, boolean on) {
        for (Attribute a : STILL) {
            var inst = mob.getAttribute(a);
            if (inst == null) continue;
            inst.removeModifier(STUCK);
            if (on) inst.addTransientModifier(new AttributeModifier(STUCK, -1, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        }
    }

    /** Inside this Maw: the goo's, not the chain's. */
    boolean covers(Entity e) {
        if (e.getWorld() != at.getWorld()) return false;
        double dx = e.getLocation().getX() - at.getX(), dz = e.getLocation().getZ() - at.getZ();
        return dx * dx + dz * dz <= radius * radius && Math.abs(e.getLocation().getY() - at.getY()) <= HIGH;
    }

    boolean holds(Entity e) {
        return held.containsKey(e.getUniqueId());
    }

    int size() {
        return held.size();
    }

    /** The arms snap, everything is free. */
    void end() {
        for (Grab g : held.values()) {
            still(g.mob, false);
            g.arm.remove();
        }
        held.clear();
        fx.remove();
    }
}
