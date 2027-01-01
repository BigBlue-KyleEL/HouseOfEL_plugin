package com.houseofel.weapons;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import io.papermc.paper.event.entity.EntityKnockbackEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Enemies that KyutiCorgi's wind carries round (Whirl and Eye of the Storm, Kyle 2026-12-24). A mob is told every tick where to be;
 * it goes there in small steps, never through a block: at a wall it stays on its last free point (or slides along it, or steps over
 * a single block). While it is carried it does nothing and does not fall; let go, it is itself again, and that one fall never hurts.
 * Whatever ends a skill lets go of everything ({@link #clear}); a mob a crash left hanging is put right when its chunk loads.
 */
public final class WindCarry implements Listener {
    static final String TAG = "hel_kyuti_carried";
    /** One tick never moves a mob further than this, and it looks at its way every STEP blocks. */
    private static final double MOST = 1.2, STEP = 0.3;
    /** How high above the wind's own path it may step to get over a block. */
    private static final double OVER = 1.3;
    /** Ticks in which a fall after letting go does no harm. */
    private static final int SOFT = 200;

    /** One mob in the wind. */
    public final class Rider {
        public final LivingEntity mob;
        private final boolean aware, gravity;
        private Location at;
        private boolean gone;

        private Rider(LivingEntity mob) {
            this.mob = mob;
            aware = !(mob instanceof Mob m) || m.isAware();
            gravity = mob.hasGravity();
            if (mob.isInsideVehicle()) mob.leaveVehicle();
            at = mob.getLocation();
            mob.addScoreboardTag(TAG);
            mob.setGravity(false);
            if (mob instanceof Mob m) m.setAware(false);
            mob.setVelocity(new Vector());
        }

        /** Towards {@code goal}, looking {@code yaw}. @return false when it is gone (dead, removed, another world) */
        public boolean to(Location goal, float yaw) {
            if (gone || !mob.isValid() || mob.isDead() || mob.getWorld() != goal.getWorld()) return false;
            if (locked.test(mob)) {                               // locked while it rode: it hangs where the chain has it
                at = mob.getLocation();
                return true;
            }
            Vector from = at.toVector(), way = goal.toVector().subtract(from);
            double n = way.length();
            if (n > MOST) way.multiply(MOST / n);
            int steps = Math.max(1, (int) Math.ceil(Math.min(n, MOST) / STEP));
            Vector d = way.multiply(1.0 / steps), p = from;
            for (int i = 0; i < steps; i++) {
                Vector q = step(p, d, goal.getY());
                if (q == null) break;
                p = q;
            }
            Location l = p.toLocation(goal.getWorld(), yaw, 0);
            if (!l.isChunkLoaded()) return true;                  // it waits here
            at = l;
            mob.teleport(l);
            mob.setFallDistance(0);
            if (mob.getVelocity().lengthSquared() > 1e-4) mob.setVelocity(new Vector());
            return true;
        }

        private Vector step(Vector p, Vector d, double high) {
            Vector q = p.clone().add(d);
            if (free(q)) return q;
            Vector flat = new Vector(d.getX(), 0, d.getZ());
            if (flat.lengthSquared() > 1e-6) {
                q = p.clone().add(flat);
                if (free(q)) return q;
                for (double up : new double[]{0.55, 1.05}) {
                    q = p.clone().add(flat).add(new Vector(0, up, 0));
                    if (q.getY() <= high + OVER && free(q) && free(p.clone().add(new Vector(0, up, 0)))) return q;
                }
                for (Vector along : new Vector[]{new Vector(d.getX(), 0, 0), new Vector(0, 0, d.getZ())}) {
                    q = p.clone().add(along);
                    if (along.lengthSquared() > 1e-6 && free(q)) return q;
                }
            }
            q = p.clone().add(new Vector(0, d.getY(), 0));
            return Math.abs(d.getY()) > 1e-6 && free(q) ? q : null;
        }

        private boolean free(Vector p) {
            // its whole body: the game lets a mob that is a little inside a wall be pushed right through it
            double w = Math.max(0.1, mob.getWidth() / 2 - 0.001);
            return !mob.wouldCollideUsing(new BoundingBox(p.getX() - w, p.getY() + 0.001, p.getZ() - w, p.getX() + w, p.getY() + Math.max(0.2, mob.getHeight() - 0.001), p.getZ() + w));
        }

        /** Where the wind has it. */
        public Location at() {
            return at.clone();
        }

        /** It is itself again, where it is. */
        public void letGo() {
            if (gone) return;
            gone = true;
            riders.remove(mob.getUniqueId());
            if (!mob.isValid() && mob.isDead()) return;
            if (mob.isValid() && !mob.isDead() && mob.getWorld() == at.getWorld() && !free(mob.getLocation().toVector()) && free(at.toVector())) mob.teleport(at);
            free0(mob, aware, gravity);
            soft.put(mob.getUniqueId(), Bukkit.getCurrentTick() + SOFT);
        }
    }

    private static void free0(LivingEntity mob, boolean aware, boolean gravity) {
        mob.removeScoreboardTag(TAG);
        mob.setGravity(gravity);
        if (mob instanceof Mob m) m.setAware(aware);
        mob.setVelocity(new Vector());
        mob.setFallDistance(0);
    }

    private final Map<UUID, Rider> riders = new HashMap<>();
    /** Let go a moment ago: until which server tick a fall is soft. */
    private final Map<UUID, Integer> soft = new HashMap<>();

    public WindCarry(Plugin plugin) {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getWorlds().forEach(w -> right(w.getEntities()));
        Bukkit.getScheduler().runTaskTimer(plugin, () -> soft.values().removeIf(t -> t < Bukkit.getCurrentTick()), 100L, 100L);
    }

    /** Locked on Kyle's chain: that is stronger than the wind, or the two would pull it to and fro every tick. */
    public java.util.function.Predicate<LivingEntity> locked = m -> false;

    /** @return null when the wind has it already, or when Kyle's chain holds it */
    public Rider take(LivingEntity mob) {
        if (riders.containsKey(mob.getUniqueId()) || locked.test(mob)) return null;
        Rider r = new Rider(mob);
        riders.put(mob.getUniqueId(), r);
        return r;
    }

    public boolean carries(Entity e) {
        return riders.containsKey(e.getUniqueId());
    }

    public int count() {
        return riders.size();
    }

    /** A throw that must not hurt when it lands (the Eye's heap). */
    void softFall(LivingEntity mob) {
        soft.put(mob.getUniqueId(), Bukkit.getCurrentTick() + SOFT);
    }

    /** Lets go of every one of them (server stop). */
    public void clear() {
        List.copyOf(riders.values()).forEach(Rider::letGo);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL) return;
        UUID id = event.getEntity().getUniqueId();
        if (riders.containsKey(id)) event.setCancelled(true);
        else {
            Integer t = soft.remove(id);
            if (t != null && t >= Bukkit.getCurrentTick()) event.setCancelled(true);
        }
    }

    /** The wind's own damage (or a friend's hit) does not knock it about: only the wind moves it. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onKnock(EntityKnockbackEvent event) {
        if (riders.containsKey(event.getEntity().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler
    public void onLoad(EntitiesLoadEvent event) {
        right(event.getEntities());
    }

    private void right(List<Entity> found) {
        for (Entity e : found) {
            if (e instanceof LivingEntity l && l.getScoreboardTags().contains(TAG) && !riders.containsKey(l.getUniqueId())) free0(l, true, true);
        }
    }
}
