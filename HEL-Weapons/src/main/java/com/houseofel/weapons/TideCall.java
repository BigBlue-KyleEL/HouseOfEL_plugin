package com.houseofel.weapons;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Hadal Knell hidden feature: <b>Tide Call</b> (Kyle 2026-10-13): in a thunderstorm, lightning can strike the anchor while
 * he holds it, and a max-charge throw brings a lightning strike down where the anchor lands. No damage (Kyle 2026-12-19: his
 * weapon is control only). Lightning EFFECT only: no fire, no charged creepers, no conversions.
 */
public final class TideCall {
    private final boolean enabled;
    private final double heldChancePerSecond;
    private final HadalKnell hadal;

    public TideCall(Plugin plugin, boolean enabled, double heldChancePerSecond, HadalKnell hadal) {
        this.enabled = enabled;
        this.heldChancePerSecond = heldChancePerSecond;
        this.hadal = hadal;
        hadal.landHooks.add((p, a) -> {
            if (this.enabled && a.maxCharge && !a.returning && a.world.isThundering()) a.world.strikeLightningEffect(a.pos.toLocation(a.world));
        });
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    private void tick() {
        if (!enabled) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getWorld().isThundering() && hadal.inHand(p) && p.getWorld().getHighestBlockYAt(p.getLocation()) <= p.getLocation().getBlockY()
                    && ThreadLocalRandom.current().nextDouble() < heldChancePerSecond) {
                p.getWorld().strikeLightningEffect(p.getLocation());   // the anchor takes it; he takes nothing
                if (!p.isInsideVehicle()) hadal.clips.rest(p, "lightning", Double.NaN);
            }
        }
    }
}
