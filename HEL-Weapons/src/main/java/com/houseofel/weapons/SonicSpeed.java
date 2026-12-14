package com.houseofel.weapons;

import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.util.Vector;

import com.houseofel.weapons.engine.DuckyRules;
import com.houseofel.weapons.fx.DuckyFx;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * ducky's Aura Mode movement, <b>0.39 m/s&sup2;</b> + <b>Sparkly Molotovs</b> (kit 2026-10-11, balance 2026-10-12;
 * round 2 2026-12-14: Kyle "I don't feel fast" -> +13% a landing up to +117%, bolts trail him, every landing bursts):
 * chaining sprint-jumps stacks speed: +3.9% a landing from the 3rd hop, capped at +59% (just under Speed III), as a
 * movement-speed modifier. Every landing with a stack sets off a sparkly molotov where he lands: its size and damage grow
 * with the stack (small fizz early, big boom at the cap); enemies only, no blocks, no friendly fire. The stack breaks
 * when he is hurt (a hit his Bubble Shield fully soaks doesn't count: Bubble Shield x Sonic Speed), when he stops
 * sprint-jumping (on the ground longer than reset-ms), or when he leaves Aura Mode.
 */
public final class SonicSpeed implements Listener {
    private static final NamespacedKey KEY = new NamespacedKey(WeaponItems.NAMESPACE, "sonic_speed");

    public record Settings(boolean enabled, double step, double cap, long resetMs, double minRadius, double maxRadius,
                           double minDamage, double maxDamage, long decayStepMs, boolean hurtBreaks) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true), c.getDouble("step", 0.13), c.getDouble("cap", 1.17),
                    c.getLong("reset-ms", 4000), c.getDouble("molotov.min-radius", 2.0), c.getDouble("molotov.max-radius", 7.8),
                    c.getDouble("molotov.min-damage", 1.0), c.getDouble("molotov.max-damage", 9.0),
                    c.getLong("decay-step-ms", 500), c.getBoolean("hurt-breaks", false));
        }
    }

    private static final class State {
        boolean wasOnGround = true, sprintJump;
        int landings;
        long groundSince, lastDecay;
    }

    private final Plugin plugin;
    private final Settings s;
    private final DuckyLeek leek;
    private final Sweep sweep;
    private final DuckyFx fx;
    private final Map<UUID, State> states = new HashMap<>();
    private long molotovs;

    public SonicSpeed(Plugin plugin, Settings settings, DuckyLeek leek, Sweep sweep, DuckyFx fx) {
        this.plugin = plugin;
        this.s = settings;
        this.leek = leek;
        this.sweep = sweep;
        this.fx = fx;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
        leek.onModeChange((p, mode) -> {
            if (!mode.equals(DuckyLeek.AURA)) reset(p);
        });
    }

    public Settings settings() {
        return s;
    }

    private void tick() {
        if (!s.enabled()) return;
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            State st = states.get(p.getUniqueId());
            if (!leek.aura(p)) {
                if (st != null) reset(p);
                continue;
            }
            if (st == null) states.put(p.getUniqueId(), st = new State());
            boolean ground = p.isOnGround();
            if (st.wasOnGround && !ground) st.sprintJump = p.isSprinting();          // took off
            if (!st.wasOnGround && ground) {                                          // landed
                st.groundSince = now;
                if (st.sprintJump) land(p, st);   // round 3: a plain landing no longer resets (it just starts the hold)
            }
            // round 3 (Kyle 2026-12-14: "longer uptime" / "should decay, not instantly gone"): on the ground the speed
            // holds reset-ms (4 s) after the last landing, then fades one landing's worth every decay-step-ms
            if (ground && st.landings > 0 && now - st.groundSince > s.resetMs() && now - st.lastDecay >= s.decayStepMs()) {
                st.lastDecay = now;
                st.landings--;
                double bonus = DuckyRules.speedBonus(st.landings, s.step(), s.cap());
                if (bonus <= 0) reset(p);
                else apply(p, bonus);
            }
            st.wasOnGround = ground;
            trail(p, st);
        }
    }

    private void land(Player p, State st) {
        st.landings++;
        double bonus = DuckyRules.speedBonus(st.landings, s.step(), s.cap());
        apply(p, bonus);
        if (bonus > 0) {
            molotov(p.getLocation(), p, bonus);
            if (bonus >= s.cap()) p.sendActionBar(net.kyori.adventure.text.Component.text("Sound barrier!",
                    net.kyori.adventure.text.format.TextColor.color(0x39C5BB)));
        }
    }

    /**
     * Round 2 (Kyle 2026-12-14: "reworked to our standard style"): while the stack is up and he is moving, electric
     * teal bolts streak out behind him (more as he gets faster), lying along his run.
     */
    private void trail(Player p, State st) {
        if (st.landings == 0) return;
        double bonus = DuckyRules.speedBonus(st.landings, s.step(), s.cap());
        if (bonus <= 0) return;
        Vector v = p.getVelocity().setY(0);
        if (v.lengthSquared() < 0.01) return;
        long every = bonus >= s.cap() ? 1 : bonus > s.cap() / 2 ? 2 : 3;
        if (Bukkit.getCurrentTick() % every != 0) return;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        Vector dir = v.clone().normalize();
        Vector at = p.getLocation().toVector().subtract(dir.clone().multiply(r.nextDouble(0.6, 1.4)))
                .add(new Vector(r.nextDouble(-0.4, 0.4), r.nextDouble(0.3, 1.6), r.nextDouble(-0.4, 0.4)));
        fx.bolt(p.getWorld(), at, (float) Math.toDegrees(Math.atan2(-dir.getX(), dir.getZ())), (float) r.nextDouble(360),
                0.6 + 0.5 * bonus / s.cap());
    }

    /** The sparkly molotov at {@code at} for a speed bonus (owner null = test). @return enemies hit. */
    int molotov(Location at, Player owner, double bonus) {
        double[] rd = DuckyRules.molotov(bonus, s.cap(), s.minRadius(), s.maxRadius(), s.minDamage(), s.maxDamage());
        double r = rd[0];
        int n = 0;
        for (Entity e : at.getWorld().getNearbyEntities(at, r, r, r)) {
            if (!sweep.hittable(e) || e.getLocation().distanceSquared(at) > r * r) continue;
            LivingEntity m = (LivingEntity) e;
            if (owner != null) sweep.damage(m, owner, rd[1]);
            else {
                m.setNoDamageTicks(0);
                m.damage(rd[1]);
            }
            n++;
        }
        molotovs++;
        org.bukkit.util.Vector c = at.toVector().add(new org.bukkit.util.Vector(0, 0.3, 0));
        fx.chunks(at.getWorld(), c, 6 + (int) (r * 6), r * 0.5, 2 + r * 1.5, 0.09, 0.35, -7);
        fx.ring(at.getWorld(), at.toVector().add(new org.bukkit.util.Vector(0, 0.1, 0)), r);   // round 2: every landing
        fx.boltBurst(at.getWorld(), c, 2 + (int) Math.round(6 * bonus / s.cap()), r * 0.45, 0.6 + 0.5 * bonus / s.cap());
        at.getWorld().playSound(at, "entity.splash_potion.break", 0.5f + (float) (r / 8), 1.6f - (float) (r / 8));
        return n;
    }

    private void apply(Player p, double bonus) {
        AttributeInstance a = p.getAttribute(Attribute.MOVEMENT_SPEED);
        if (a == null) return;
        a.removeModifier(KEY);
        if (bonus > 0) a.addModifier(new AttributeModifier(KEY, bonus, AttributeModifier.Operation.ADD_SCALAR));
    }

    void reset(Player p) {
        State st = states.get(p.getUniqueId());
        if (st != null) {
            st.landings = 0;
            st.sprintJump = false;
        }
        apply(p, 0);
    }

    /** Hurt = the stack breaks (MONITOR: after a Bubble Shield took its share; a fully soaked hit is 0). */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        // round 3 (Kyle 2026-12-14: "shouldn't be interrupted when attacked"): off unless hurt-breaks is on
        if (s.hurtBreaks() && event.getEntity() instanceof Player p && event.getFinalDamage() > 0) {
            State st = states.get(p.getUniqueId());
            if (st != null && st.landings > 0) reset(p);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        apply(event.getPlayer(), 0);   // never leave the modifier on a player
        states.remove(event.getPlayer().getUniqueId());
    }

    public void clear() {
        Bukkit.getOnlinePlayers().forEach(p -> apply(p, 0));
    }
}
