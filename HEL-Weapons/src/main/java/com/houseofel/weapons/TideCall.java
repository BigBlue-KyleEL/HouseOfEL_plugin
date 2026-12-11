package com.houseofel.weapons;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Hadal Knell hidden feature: <b>Tide Call</b> (Kyle 2026-10-13): in a thunderstorm, lightning can strike the anchor while
 * he holds it - no damage; and a max-charge throw brings a lightning strike down where the anchor lands, with a small
 * trickle of extra damage ("just to say there is"). Lightning EFFECT only: no fire, no charged creepers, no conversions.
 */
public final class TideCall {
    private final boolean enabled;
    private final double heldChancePerSecond, trickle;
    private final HadalKnell hadal;
    private final Sweep sweep;

    public TideCall(Plugin plugin, boolean enabled, double heldChancePerSecond, double trickle, HadalKnell hadal, Sweep sweep) {
        this.enabled = enabled;
        this.heldChancePerSecond = heldChancePerSecond;
        this.trickle = trickle;
        this.hadal = hadal;
        this.sweep = sweep;
        hadal.landHooks.add((p, a) -> {
            if (this.enabled && a.maxCharge && !a.returning && a.world.isThundering()) strike(a.pos.toLocation(a.world), p);
        });
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    private void tick() {
        if (!enabled) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getWorld().isThundering() && hadal.inHand(p) && p.getWorld().getHighestBlockYAt(p.getLocation()) <= p.getLocation().getBlockY()
                    && ThreadLocalRandom.current().nextDouble() < heldChancePerSecond) {
                p.getWorld().strikeLightningEffect(p.getLocation());   // the anchor takes it; he takes nothing
            }
        }
    }

    /** The landing strike: effect + a small trickle to enemies right there. @return enemies hit. */
    int strike(Location at, Player owner) {
        at.getWorld().strikeLightningEffect(at);
        int n = 0;
        for (Entity e : at.getWorld().getNearbyEntities(at, 2, 2, 2)) {
            if (!sweep.hittable(e)) continue;
            if (owner != null) sweep.damage((LivingEntity) e, owner, trickle);
            else ((LivingEntity) e).damage(trickle);
            n++;
        }
        return n;
    }
}
