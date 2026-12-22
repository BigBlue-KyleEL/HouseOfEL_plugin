package com.houseofel.weapons;

import org.bukkit.Bukkit;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntFunction;

/**
 * Moves mobs by an exact amount (Kyle 2026-12-19: "I want to be fully control ... No damage"): dragged a number of blocks,
 * or held in the air for a number of ticks. A single push would carry them a different way on every ground, so their speed
 * is set anew every tick; walls and ceilings still stop them. Never hurts them, the landing neither.
 */
final class HadalForce {
    private record Motion(LivingEntity mob, IntFunction<Vector> speed, int ticks, int[] done) {
    }

    private final Map<UUID, Motion> moving = new HashMap<>();

    HadalForce(Plugin plugin) {
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    /** Drags it {@code blocks} toward {@code to} over {@code ticks}, never closer than 1.5 blocks. */
    void drag(LivingEntity mob, Vector to, double blocks, int ticks) {
        Vector way = to.clone().subtract(mob.getLocation().toVector()).setY(0);
        double far = way.length(), go = Math.min(blocks, far - 1.5);
        if (go <= 0.05) return;
        Vector step = way.multiply(go / far / ticks);
        // a small hop at first, over the edge of a block
        moving.put(mob.getUniqueId(), new Motion(mob, t -> step.clone().setY(t < 2 ? 0.22 : mob.getVelocity().getY()), ticks, new int[1]));
    }

    /** Lifts it off the ground in one slow arc, {@code height} blocks high, down again after {@code ticks}. */
    void airborne(LivingEntity mob, double height, int ticks) {
        double k = Math.PI / ticks;
        moving.put(mob.getUniqueId(), new Motion(mob, t -> new Vector(0, height * (Math.sin(k * (t + 1)) - Math.sin(k * t)), 0), ticks, new int[1]));
    }

    private void tick() {
        for (Iterator<Motion> it = moving.values().iterator(); it.hasNext(); ) {
            Motion m = it.next();
            if (!m.mob.isValid() || m.mob.isDead()) {
                it.remove();
                continue;
            }
            m.mob.setFallDistance(0);
            if (m.done[0] >= m.ticks) {
                it.remove();
                m.mob.setVelocity(new Vector(0, Math.min(0, m.mob.getVelocity().getY()), 0));
                if (!m.mob.isOnGround()) m.mob.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 60, 0, true, false, false));
                continue;
            }
            m.mob.setVelocity(m.speed.apply(m.done[0]++));
        }
    }

    boolean moves(LivingEntity mob) {
        return moving.containsKey(mob.getUniqueId());
    }
}
