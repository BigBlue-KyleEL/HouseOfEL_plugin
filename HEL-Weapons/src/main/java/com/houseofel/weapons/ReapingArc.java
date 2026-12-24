package com.houseofel.weapons;

import com.houseofel.weapons.engine.ArcMath;
import com.houseofel.weapons.engine.EffectCap;
import com.houseofel.weapons.engine.HitTiming;
import com.houseofel.weapons.engine.Platform;
import com.houseofel.weapons.engine.PlayerWeaponState;
import com.houseofel.weapons.engine.SkillDefinition;
import com.houseofel.weapons.engine.SkillTag;
import com.houseofel.weapons.engine.SwingClock;
import com.houseofel.weapons.engine.WeaponSettings;
import com.houseofel.weapons.fx.BedrockFx;
import com.houseofel.weapons.fx.ClientChannel;
import com.houseofel.weapons.fx.ScytheFx;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.List;
import java.util.Set;
import java.util.function.Function;

/**
 * miriyoku's normal attack, Reaping Arc (approved in the spike; 2-hit since 2026-11-04): alternating horizontal slashes,
 * hit 2 releases a wind gust that knocks back. Left click (Java) / tap (Bedrock), with or without a target.
 */
public final class ReapingArc {
    public static final SkillDefinition DEFINITION = new SkillDefinition("reaping_arc", "Reaping Arc", Set.of(SkillTag.DAMAGE));

    private final Plugin plugin;
    private final WeaponSettings settings;
    private final PlatformService platforms;
    private final Sweep sweep;
    private final ScytheFx slashes;
    private final ClientChannel channel;
    private final ThirdPerson thirdPerson;
    private final Function<Player, PlayerWeaponState> states;
    private final EffectCap cap;
    /** Set after construction (FormService needs this class's sparks): reacts to Umbra changes. */
    private java.util.function.Consumer<Player> afterUmbraChange;

    public void onUmbraChange(java.util.function.Consumer<Player> listener) {
        this.afterUmbraChange = listener;
    }
    /** How long the longer cut stays (the pack's own lifetime). */
    private static final int SLASH_TICKS = 11;
    private long swings, capped;

    public ReapingArc(Plugin plugin, WeaponSettings settings, PlatformService platforms, Sweep sweep, ScytheFx slashes,
                      ClientChannel channel, ThirdPerson thirdPerson, Function<Player, PlayerWeaponState> states, EffectCap cap) {
        this.cap = cap;
        this.plugin = plugin;
        this.settings = settings;
        this.platforms = platforms;
        this.sweep = sweep;
        this.slashes = slashes;
        this.channel = channel;
        this.thirdPerson = thirdPerson;
        this.states = states;
    }

    /** A real attack click (already debounced). */
    public void click(Player p, WeaponItems.Held held, long now) {
        if (thirdPerson.busy(p)) return;   // changing form: her hands are full
        Platform pf = platforms.of(p);
        PlayerWeaponState st = states.apply(p);
        long swingMs = settings.swingMs(pf);
        SwingClock.Swing swing = st.swings.click(now, swingMs, settings.comboResetMs, settings.hits.size());
        if (swing == null) return;   // one swing already queued
        boolean eclipse = held.isForm("eclipse");
        HitTiming t = settings.timing(pf);
        long start = swing.ticksUntilStart(now);

        later(start, () -> thirdPerson.swing(p, swing.step(), swing.startMs(), swingMs));
        if (cap.tryAcquire(p.getUniqueId(), settings.maxEffectsPerPlayer, settings.maxEffectsServer)) {
            // the cut is drawn once for everyone: V2's swing is the same on both platforms
            String cut = "slash_hit" + (swing.step() == 2 ? 2 : 1) + (eclipse ? "_e" : "_n");
            long at = start + t.slashTicks(pf);
            later(at, () -> {
                if (p.isOnline() && !p.isDead()) slashes.draw(cut, p.getLocation(), ScytheFx.BODY, SLASH_TICKS);
            });
            Bukkit.getScheduler().runTaskLater(plugin, () -> cap.release(p.getUniqueId()), at + SLASH_TICKS);
        } else if (++capped % 20 == 1) {
            plugin.getLogger().info("[reaping_arc] effect cap reached, skipped " + capped + " effect(s) so far");
        }
        later(start + t.soundTicks(), () -> sound(p, eclipse));
        later(start + t.damageTicks(), () -> resolve(p, swing.step(), eclipse));
        if (++swings % 25 == 1) {
            plugin.getLogger().info("[reaping_arc] " + p.getName() + " (" + pf + ") hit " + swing.step()
                    + (eclipse ? " Eclipse" : "") + " start +" + start + "t, damage +" + t.damageTicks() + "t; " + swings + " swings");
        }
    }

    /** Only what hit {@code step} looks and sounds like (/hel weapon scythe-show). */
    void show(Player p, int step, boolean eclipse) {
        HitTiming t = settings.timing(platforms.of(p));
        thirdPerson.swing(p, step, System.currentTimeMillis(), settings.swingMs(platforms.of(p)));
        later(t.slashTicks(platforms.of(p)), () -> {
            if (p.isOnline()) slashes.draw("slash_hit" + (step == 2 ? 2 : 1) + (eclipse ? "_e" : "_n"), p.getLocation(), ScytheFx.BODY, SLASH_TICKS);
        });
        later(t.soundTicks(), () -> sound(p, eclipse));
    }

    private void later(long ticks, Runnable r) {
        if (ticks <= 0) r.run();
        else Bukkit.getScheduler().runTaskLater(plugin, r, ticks);
    }

    private void sound(Player p, boolean eclipse) {
        if (!p.isOnline()) return;
        Location eye = p.getEyeLocation();
        World w = p.getWorld();
        w.playSound(eye, "entity.player.attack.sweep", 1.0f, eclipse ? 0.55f : 0.65f);
        w.playSound(eye, "block.respawn_anchor.deplete", 0.5f, 1.6f);
        if (eclipse) w.playSound(eye, "entity.warden.attack_impact", 0.6f, 0.6f);
    }

    /** Damage lands: everything valid in the arc takes this hit; hit 2 also blows them back. */
    private void resolve(Player p, int step, boolean eclipse) {
        if (!p.isOnline()) return;
        WeaponSettings.ComboHit hit = settings.hit(step);
        double dmg = settings.damage(step, eclipse);
        List<LivingEntity> targets = sweep.targets(p, settings.reach(eclipse), settings.arcDegrees);
        int landed = 0;
        Location eye = p.getEyeLocation();
        double yaw = Math.toRadians(eye.getYaw());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        for (LivingEntity target : targets) {
            if (!sweep.damage(target, p, dmg)) continue;   // e.g. a protected region cancelled it
            landed++;
            spark(target, eclipse);
            if (hit.knockback()) {
                Location c = target.getLocation();
                double[] v = ArcMath.knockback(c.getX() - eye.getX(), c.getZ() - eye.getZ(), fx, fz,
                        settings.knockbackHorizontal, settings.knockbackVertical);
                // next tick, so it replaces the damage event's own small knockback
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (target.isValid()) target.setVelocity(new Vector(v[0], v[1], v[2]));
                });
            }
        }
        if (hit.knockback()) {
            p.getWorld().playSound(eye, "entity.breeze.wind_burst", (float) settings.gustVolume, 1.1f);
            Location front = eye.clone().add(fx * 1.5, -0.4, fz * 1.5);
            // Kyle 2026-11-05: the full gust read as an explosion; smaller by default, NONE turns it off
            if (!settings.gustParticle.equalsIgnoreCase("NONE") && settings.gustCount > 0) {
                try {
                    p.getWorld().spawnParticle(Particle.valueOf(settings.gustParticle.toUpperCase(java.util.Locale.ROOT)),
                            front, settings.gustCount);
                } catch (IllegalArgumentException e) {   // a typo in config must not cost the hit its Umbra
                    plugin.getLogger().warning("[reaping_arc] unknown reaping-arc.gust.particle: " + settings.gustParticle);
                }
            }
        }
        if (landed > 0) {
            PlayerWeaponState st = states.apply(p);
            st.umbra.gain(settings.umbraGain(landed, eclipse), settings.umbraMax);
            if (afterUmbraChange != null) afterUmbraChange.accept(p);   // full Umbra -> Eclipse Form
        }
    }

    /** Crisp hit sparks: Bedrock pack particle for Bedrock viewers, the client mod draws them for Java viewers. */
    public void spark(LivingEntity target, boolean eclipse) {
        if (!settings.hitSparks) return;
        Location c = target.getLocation().add(0, target.getHeight() * 0.55, 0);
        BedrockFx.particle(c, settings.bedrockSparkId(eclipse), settings.viewRange);
        channel.spark(c, eclipse, settings.viewRange);
        c.getWorld().playSound(c, "entity.player.attack.crit", 0.8f, 0.6f);
    }
}
