package com.houseofel.weapons;

import com.houseofel.weapons.engine.BubbleRules;
import com.houseofel.weapons.fx.BubbleFx;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Narashi's soap (kit 2026-10-12): Bubble Stream soaps what it hits for soap-seconds.
 * <ul>
 *   <li><b>Lather</b>: soaping the same enemy stacks up to 3 times (at most one new stack per stack-interval, so a
 *       machine-gun burst is not an instant 3); each stack makes its chain pop (Big Bubble) hit harder.</li>
 *   <li><b>Slippery</b>: soaped enemies are slowed and take extra damage from every player (the whole team): a flat
 *       share of each hit, capped per hit, and it never stacks with itself (Personal Weapons: "the team damage amp
 *       should be capped and not stack with itself").</li>
 * </ul>
 * The soap marker is foam bubbles clinging to the mob, more of them per stack (fx/BubbleFx#mini).
 */
public final class Soap implements Listener {
    public record Settings(long soapMs, int maxStacks, long stackIntervalMs, double popBase, double popPerStack,
                           boolean slippery, int slownessLevel, double bonus, double maxExtra, int maxMarkers) {
        static Settings from(ConfigurationSection lather, ConfigurationSection slip, long soapMs) {
            ConfigurationSection l = lather == null ? new MemoryConfiguration() : lather;
            ConfigurationSection s = slip == null ? new MemoryConfiguration() : slip;
            return new Settings(soapMs, l.getInt("max-stacks", 3), l.getLong("stack-interval-ms", 750),
                    l.getDouble("pop-damage", 4), l.getDouble("pop-damage-per-stack", 2),
                    s.getBoolean("enabled", true), s.getInt("slowness-level", 1), s.getDouble("damage-bonus", 0.2),
                    s.getDouble("max-extra-damage", 3), l.getInt("max-markers", 24));
        }
    }

    private static final class State {
        long until, lastStackAt;
        int stacks;
        UUID by;
    }

    private final Settings s;
    private final BubbleFx fx;
    private final Map<UUID, State> soaped = new HashMap<>();
    /** The foam that is seen on them. */
    private final Map<UUID, com.houseofel.weapons.fx.NaraFx.Suds> suds = new HashMap<>();
    private long ticks;

    public Soap(Plugin plugin, Settings settings, BubbleFx fx) {
        this.s = settings;
        this.fx = fx;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 5L, 5L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::draw, 1L, 1L);
    }

    public Settings settings() {
        return s;
    }

    /** One soaping hit. @return the mob's Lather stacks after it. */
    public int soap(LivingEntity mob, UUID by, long now) {
        State st = soaped.get(mob.getUniqueId());
        boolean fresh = st == null || st.until < now;
        if (fresh) {
            st = new State();
            soaped.put(mob.getUniqueId(), st);
        }
        int before = st.stacks;
        st.stacks = BubbleRules.addStack(fresh ? 0 : st.stacks, st.lastStackAt, now, s.stackIntervalMs(), s.maxStacks());
        if (st.stacks != before) st.lastStackAt = now;
        st.until = now + s.soapMs();
        st.by = by;
        if (fresh) mob.getWorld().playSound(mob.getLocation(), "block.honey_block.slide", 0.6f, 1.6f);
        else if (st.stacks > before) mob.getWorld().playSound(mob.getLocation(), "block.bubble_column.bubble_pop", 0.5f, 0.9f + 0.2f * st.stacks);
        if (s.slippery() && fresh) slow(mob);
        return st.stacks;
    }

    public boolean isSoaped(Entity e) {
        State st = soaped.get(e.getUniqueId());
        return st != null && st.until > System.currentTimeMillis();
    }

    public int stacks(Entity e) {
        return isSoaped(e) ? soaped.get(e.getUniqueId()).stacks : 0;
    }

    /** Lather: this mob's chain-pop damage. */
    public double popDamage(Entity e) {
        return BubbleRules.popDamage(stacks(e), s.maxStacks(), s.popBase(), s.popPerStack());
    }

    /** Washes the soap off (it popped). */
    public void clear(Entity e) {
        soaped.remove(e.getUniqueId());   // Slippery's slowness simply runs out (1.5 s)
    }

    /** Every soaped, living mob in {@code world} within {@code range} of {@code centre}. */
    public List<LivingEntity> soapedWithin(World world, Location centre, double range) {
        List<LivingEntity> out = new ArrayList<>();
        long now = System.currentTimeMillis();
        double r2 = range * range;
        for (Map.Entry<UUID, State> e : soaped.entrySet()) {
            if (e.getValue().until < now) continue;
            if (Bukkit.getEntity(e.getKey()) instanceof LivingEntity le && le.isValid() && !le.isDead()
                    && le.getWorld() == world && le.getLocation().distanceSquared(centre) <= r2) out.add(le);
        }
        return out;
    }

    public int count() {
        return soaped.size();
    }

    /** Slippery: the damage a soaped {@code victim} takes from a player's hit of {@code damage}. */
    public double amplified(Entity victim, double damage) {
        if (!s.slippery() || !isSoaped(victim)) return damage;
        return damage + BubbleRules.slipperyExtra(damage, s.bonus(), s.maxExtra());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!s.slippery() || !isSoaped(event.getEntity())) return;
        Entity d = event.getDamager();
        boolean player = d instanceof Player || (d instanceof Projectile pr && pr.getShooter() instanceof Player);
        if (!player && !(event.getDamageSource().getCausingEntity() instanceof Player)) return;
        event.setDamage(amplified(event.getEntity(), event.getDamage()));
    }

    @EventHandler
    public void onDeath(EntityDeathEvent event) {
        soaped.remove(event.getEntity().getUniqueId());
    }

    private void slow(LivingEntity mob) {
        if (s.slownessLevel() <= 0) return;
        mob.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 30, s.slownessLevel() - 1, true, false, false));
    }

    /** 4x a second: forget washed-off mobs, keep Slippery's slowness on, and (2x a second) draw the foam marker. */
    private void tick() {
        ticks++;
        long now = System.currentTimeMillis();
        soaped.entrySet().removeIf(e -> e.getValue().until < now);
        for (Map.Entry<UUID, State> e : soaped.entrySet()) {
            if (s.slippery() && Bukkit.getEntity(e.getKey()) instanceof LivingEntity le && le.isValid()) slow(le);
        }
    }

    /** V2: the foam sits on the mob and shows how much soap it carries: feet, a ring round the waist, hat and beard. */
    private void draw() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, State> e : soaped.entrySet()) {
            var d = suds.get(e.getKey());
            if (d == null && e.getValue().until >= now && suds.size() < s.maxMarkers()
                    && Bukkit.getEntity(e.getKey()) instanceof LivingEntity le && le.isValid() && !le.isDead()) {
                suds.put(e.getKey(), fx.nara().suds(le, e.getValue().stacks));
            } else if (d != null) d.level(e.getValue().stacks);
        }
        suds.entrySet().removeIf(e -> {
            State st = soaped.get(e.getKey());
            if (st != null && st.until >= now && e.getValue().tick()) return false;
            e.getValue().end();
            return true;
        });
    }
}
