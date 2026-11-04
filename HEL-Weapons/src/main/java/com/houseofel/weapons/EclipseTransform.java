package com.houseofel.weapons;

import com.houseofel.weapons.engine.Platform;
import com.houseofel.weapons.engine.WeaponSettings;
import com.houseofel.weapons.fx.BedrockFx;
import com.houseofel.weapons.fx.SlashFx;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * The approved Normal <-> Eclipse transformation visuals (TEST ONLY via /hel weapon form; real Eclipse Form rules come
 * later). Java viewers: the client mod sees the held model change and draws the pull-in / burst / ring itself.
 * Bedrock viewers: the pack's tf_* particles. Release: four big Eclipse slashes at 90 degree steps (both platforms) and
 * a 360 degree AOE at reduced damage (default 5) through the shared target filter.
 */
public final class EclipseTransform {
    private static final double ORB_RIGHT = 0.395, ORB_UP = 2.555, ORB_FORWARD = 0.10;

    private final Plugin plugin;
    private final WeaponSettings settings;
    private final Sweep sweep;
    private final SlashFx slashes;
    private final ReapingArc arc;

    public EclipseTransform(Plugin plugin, WeaponSettings settings, Sweep sweep, SlashFx slashes, ReapingArc arc) {
        this.plugin = plugin;
        this.settings = settings;
        this.sweep = sweep;
        this.slashes = slashes;
        this.arc = arc;
    }

    private Location orb(Player p) {
        Location loc = p.getLocation();
        double yaw = Math.toRadians(p.getBodyYaw());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw), rx = -Math.cos(yaw), rz = -Math.sin(yaw);
        return new Location(loc.getWorld(), loc.getX() + rx * ORB_RIGHT + fx * ORB_FORWARD, loc.getY() + ORB_UP,
                loc.getZ() + rz * ORB_RIGHT + fz * ORB_FORWARD);
    }

    public void toEclipse(Player p) {
        World world = p.getWorld();
        world.playSound(p.getLocation(), "block.respawn_anchor.charge", 1.0f, 0.6f);
        for (int i = 0; i < 40; i += 2) {   // ~2 s of pull-in waves converging on where the player is NOW
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!p.isOnline()) return;
                Location centre = p.getLocation().add(0, 1.2, 0);
                BedrockFx.particle(centre, "hel_weapons:tf_implode", settings.viewRange);
                BedrockFx.particle(centre, "hel_weapons:tf_streaks", settings.viewRange);
            }, i);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) world.playSound(p.getLocation(), "block.respawn_anchor.charge", 1.0f, 0.8f);
        }, 20);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            Location f = p.getLocation();
            world.playSound(f, "entity.illusioner.cast_spell", 1.0f, 0.7f);
            world.playSound(f, "entity.warden.sonic_boom", 0.35f, 1.4f);
            BedrockFx.particle(orb(p), "hel_weapons:tf_burst", settings.viewRange);
            BedrockFx.particle(f.clone().add(0, 0.1, 0), "hel_weapons:tf_ring", settings.viewRange);
            release(p);
        }, settings.transformReleaseTicks);
    }

    /** All-around release: the wide Eclipse slash fanned at 0/90/180/270 degrees + the reduced-damage AOE. */
    private void release(Player p) {
        for (int i = 0; i < 4; i++) {
            float yaw = i * 90f;
            slashes.fire(p, 3, true, Platform.JAVA, yaw);
            slashes.fire(p, 3, true, Platform.BEDROCK, yaw);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            int hits = 0;
            for (LivingEntity t : sweep.targets(p, settings.transformAoeRadius, 360)) {
                if (sweep.damage(t, p, settings.transformAoeDamage)) {
                    hits++;
                    arc.spark(t, true);
                }
            }
            plugin.getLogger().info("[eclipse] " + p.getName() + " transform release hit " + hits + " mob(s) for "
                    + settings.transformAoeDamage);
        }, Math.max(1, settings.ribbonAfterSmearTicks));
    }

    public void toNormal(Player p) {
        p.getWorld().playSound(p.getLocation(), "block.respawn_anchor.deplete", 0.8f, 0.8f);
        BedrockFx.particle(orb(p), "hel_weapons:tf_fade", settings.viewRange);
    }
}
