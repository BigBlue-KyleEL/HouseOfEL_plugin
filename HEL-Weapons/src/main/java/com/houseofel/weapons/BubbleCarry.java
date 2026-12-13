package com.houseofel.weapons;

import com.houseofel.weapons.fx.BubbleFx;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Animals;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.WaterMob;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Hidden feature: <b>Bubble Carry</b> (kit 2026-10-12). Her stream bubbles wrap a passive mob (animals, and villagers
 * unless switched off) in a bubble and tow it behind her - moving animals is a classic Minecraft pain. It floats a
 * little off the ground at follow-distance behind her for carry-seconds after the last bubble, then is set down gently
 * (Slow Falling). Tamed pets, Helper NPCs and anything else protected are never carried.
 * On hostiles it becomes <b>Bubble Trap</b>: a fully-lathered enemy (3 stacks) that she keeps hitting floats helplessly
 * for trap-seconds (no AI, no gravity), then drops back; once per trap-cooldown per mob; bosses never.
 * Safety: carried / trapped mobs carry a scoreboard tag; if the server stops mid-carry they are put back to normal the
 * next time their chunk loads.
 */
public final class BubbleCarry implements Listener, BubbleStream.Hooks {
    static final String TAG = "hel_bubble_carried";

    public record Settings(boolean enabled, long ms, int max, double follow, boolean villagers, double maxDistance,
                           boolean trap, long trapMs, long trapCooldownMs, Set<String> notTrapped, int trapStacks,
                           double turnPerTick) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            List<String> boss = c.getStringList("trap.not-trapped");
            return new Settings(c.getBoolean("enabled", true), Math.round(c.getDouble("seconds", 10) * 1000),
                    c.getInt("max", 3), c.getDouble("follow-distance", 3), c.getBoolean("villagers", true),
                    c.getDouble("max-distance", 24), c.getBoolean("trap.enabled", true),
                    Math.round(c.getDouble("trap.seconds", 3) * 1000), Math.round(c.getDouble("trap.cooldown-seconds", 12) * 1000),
                    new HashSet<>(boss.isEmpty() ? List.of("WITHER", "ENDER_DRAGON", "WARDEN", "ELDER_GUARDIAN") : boss),
                    c.getInt("trap.stacks", 3), c.getDouble("turn-degrees-per-second", 60) / 20.0);
        }
    }

    final class Held {
        final UUID mob, owner;
        long until;
        final boolean trap;
        final boolean hadGravity, hadAware;
        final double floatY;
        Location anchor;   // narashi-test: follow this instead of an online owner
        /** Where around her it floats (yaw-style degrees from her); drifts to her back at turn-degrees-per-second. */
        double bearing = Double.NaN;
        BubbleFx.Orb orb;

        Held(LivingEntity m, UUID owner, long until, boolean trap) {
            this.mob = m.getUniqueId();
            this.owner = owner;
            this.until = until;
            this.trap = trap;
            this.hadGravity = m.hasGravity();
            this.hadAware = !(m instanceof Mob mm) || mm.isAware();
            this.floatY = m.getLocation().getY() + 1.6;
        }
    }

    private final Plugin plugin;
    private final Settings s;
    private final BubbleFx fx;
    private final BubbleStream stream;
    final Map<UUID, Held> held = new HashMap<>();
    private final Map<UUID, Long> trapCooldown = new HashMap<>();
    private long carries, traps;

    public BubbleCarry(Plugin plugin, Settings settings, BubbleFx fx, BubbleStream stream) {
        this.plugin = plugin;
        this.s = settings;
        this.fx = fx;
        this.stream = stream;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
        Bukkit.getWorlds().forEach(w -> w.getEntities().forEach(this::restoreLeftover));
    }

    public Settings settings() {
        return s;
    }

    /** Passive and carriable: animals / water mobs / villagers (config), never pets, NPCs, players, armor stands. */
    boolean carriable(Entity e) {
        if (!(e instanceof LivingEntity) || e instanceof Player || e instanceof ArmorStand || e.hasMetadata("NPC")) return false;
        if (e instanceof Tameable t && t.isTamed()) return false;
        if (e instanceof AbstractVillager) return s.villagers();
        return e instanceof Animals || e instanceof WaterMob;
    }

    @Override
    public boolean hitOther(Player shooter, LivingEntity mob) {
        if (!s.enabled() || !carriable(mob)) return false;
        if (shooter == null) return true;   // the stream's ray filter asking: yes, a bubble can reach this mob
        carry(mob, shooter.getUniqueId(), null);
        return true;
    }

    /** Starts / refreshes a carry. */
    Held carry(LivingEntity mob, UUID owner, Location anchor) {
        long now = System.currentTimeMillis();
        Held h = held.get(mob.getUniqueId());
        if (h != null) {
            if (!h.trap) h.until = now + s.ms();
            return h;
        }
        long mine = held.values().stream().filter(x -> x.owner.equals(owner) && !x.trap).count();
        if (mine >= s.max()) return null;
        h = new Held(mob, owner, now + s.ms(), false);
        h.anchor = anchor;
        start(mob, h);
        carries++;
        plugin.getLogger().info("[bubble_carry] carrying a " + mob.getType().name().toLowerCase());
        return h;
    }

    /** Bubble Trap: a fully-lathered hostile she keeps hitting. */
    @Override
    public void hitEnemy(Player shooter, LivingEntity mob, int stacks) {
        if (!s.trap() || stacks < s.trapStacks()) return;
        trap(mob, shooter.getUniqueId());
    }

    Held trap(LivingEntity mob, UUID owner) {
        long now = System.currentTimeMillis();
        if (held.containsKey(mob.getUniqueId()) || s.notTrapped().contains(mob.getType().name())) return null;
        Long cd = trapCooldown.get(mob.getUniqueId());
        if (cd != null && now < cd) return null;
        Held h = new Held(mob, owner, now + s.trapMs(), true);
        start(mob, h);
        if (mob instanceof Mob m) m.setAware(false);
        trapCooldown.put(mob.getUniqueId(), now + s.trapMs() + s.trapCooldownMs());
        traps++;
        plugin.getLogger().info("[bubble_carry] Bubble Trap on a " + mob.getType().name().toLowerCase());
        return h;
    }

    private void start(LivingEntity mob, Held h) {
        ThreatService.record(Bukkit.getPlayer(h.owner), h.trap ? com.houseofel.weapons.engine.SkillTag.CONTROL : com.houseofel.weapons.engine.SkillTag.UTILITY, h.trap ? "Bubble Trap" : "Bubble Carry");
        held.put(mob.getUniqueId(), h);
        mob.addScoreboardTag(TAG);
        mob.setGravity(false);
        mob.setVelocity(new Vector(0, 0.25, 0));
        h.orb = fx.orb(mob.getWorld(), centre(mob), shell(mob), stream.palette(mob.getWorld()), null);
        mob.getWorld().playSound(mob.getLocation(), "block.bubble_column.upwards_inside", 0.7f, 1.6f);
    }

    private static double shell(LivingEntity m) {
        return Math.max(0.6, Math.max(m.getWidth(), m.getHeight()) * 0.65);
    }

    private static Vector centre(LivingEntity m) {
        return m.getLocation().add(0, m.getHeight() * 0.5, 0).toVector();
    }

    private void tick() {
        if (held.isEmpty()) return;
        long now = System.currentTimeMillis();
        for (Iterator<Held> it = held.values().iterator(); it.hasNext(); ) {
            Held h = it.next();
            Entity e = Bukkit.getEntity(h.mob);
            if (!(e instanceof LivingEntity m) || !m.isValid() || m.isDead()) {
                h.orb.remove();
                it.remove();
                continue;
            }
            Location goal = goal(h, m);
            if (now > h.until || goal == null) {
                it.remove();
                release(m, h);
                continue;
            }
            Vector to = goal.toVector().subtract(m.getLocation().toVector());
            double max = h.trap ? 0.15 : 0.6;
            Vector v = to.multiply(0.25);
            if (v.length() > max) v = v.normalize().multiply(max);
            m.setVelocity(v);
            m.setFallDistance(0);
            Vector c = centre(m);
            h.orb.move(c, v, shell(m), stream.palette(m.getWorld()));
        }
    }

    /** Where it floats to: behind her (carry) / up in place (trap). null = let go (she is gone or too far). */
    private Location goal(Held h, LivingEntity m) {
        if (h.trap) {
            Location l = m.getLocation();
            l.setY(h.floatY);
            return l;
        }
        if (h.anchor != null) return h.anchor;
        Player owner = Bukkit.getPlayer(h.owner);
        if (owner == null || owner.getWorld() != m.getWorld()
                || owner.getLocation().distanceSquared(m.getLocation()) > s.maxDistance() * s.maxDistance()) return null;
        // Round 2 (Kyle 2026-12-13): not pinned to her back. It keeps its place around her and drifts slowly behind
        // her, so when she turns to look it is still in view for a few seconds.
        Location o = owner.getLocation();
        double behind = o.getYaw() + 180;
        if (Double.isNaN(h.bearing)) {
            Vector from = m.getLocation().toVector().subtract(o.toVector()).setY(0);
            h.bearing = from.lengthSquared() < 1e-4 ? behind : Math.toDegrees(Math.atan2(-from.getX(), from.getZ()));
        }
        h.bearing = com.houseofel.weapons.engine.BubbleRules.turnToward(h.bearing, behind, s.turnPerTick());
        double a = Math.toRadians(h.bearing);
        return o.clone().add(-Math.sin(a) * s.follow(), 1.0, Math.cos(a) * s.follow());
    }

    private void release(LivingEntity m, Held h) {
        m.setGravity(h.hadGravity);
        if (m instanceof Mob mm && h.trap) mm.setAware(h.hadAware);
        m.removeScoreboardTag(TAG);
        m.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 60, 0, true, false, false));
        fx.chunks(m.getWorld(), h.orb.position(), stream.palette(m.getWorld()).chunks, 12, shell(m), 3.5, 0.11, 0.33, -7);
        m.getWorld().playSound(m.getLocation(), "block.bubble_column.bubble_pop", 0.9f, 1.0f);
        h.orb.remove();
    }

    /** After a crash mid-carry: a tagged mob gets gravity and its AI back. */
    private void restoreLeftover(Entity e) {
        if (!e.getScoreboardTags().contains(TAG) || held.containsKey(e.getUniqueId())) return;
        e.setGravity(true);
        if (e instanceof Mob m) m.setAware(true);
        e.removeScoreboardTag(TAG);
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        event.getEntities().forEach(this::restoreLeftover);
    }

    public void clear() {
        for (Held h : List.copyOf(held.values())) {
            if (Bukkit.getEntity(h.mob) instanceof LivingEntity m) release(m, h);
        }
        held.clear();
    }
}
