package com.houseofel.weapons;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.PigZombie;
import org.bukkit.entity.Player;
import org.bukkit.entity.Slime;
import org.bukkit.entity.Spider;
import org.bukkit.entity.Warden;
import org.bukkit.entity.Wither;
import org.bukkit.entity.Zombie;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * The Ship's Bell's call (Kyle 2026-12-19: "100 block radius, all mobs will come to me, increase their speed by 50% as
 * they come"; third round: "all mobs are taunted to the Anchor not me ... they are attracted to that sound"): every hostile
 * mob in range runs to the bell while it rings and stays there, after nobody. They are walked a stretch at a time, because
 * the game's path finding gives up on far goals.
 *
 * <p><b>Bell Brawl</b> (Kyle 2026-12-24: "when a friend holds the anchor and I use Ship's Bell, all taunted mobs would
 * immediately attack the one holding the anchor"): while a friend carries it they run after that friend and hit. The hitting
 * is ours and the same for every mob; the game's own target stays empty all the while, so no creeper ever swells and no
 * skeleton ever draws its bow. The damage is the mob's own (armour, difficulty, death message, the short immunity after
 * a hit), once a second each, not all at the same moment.
 */
final class HadalTaunt {
    private static final NamespacedKey HURRY = new NamespacedKey(WeaponItems.NAMESPACE, "hadal_called");
    private static final double STRETCH = 12;
    /** How far past its own box a mob reaches: the game's own number for a hit by hand. */
    private static final double REACH = 0.83;

    /** Where one bell's mobs go; it moves with the anchor once a friend has had it. */
    static final class Goal {
        /** Where it rang: the giants go nowhere else. */
        final Location rang;
        final long until;
        Location at;
        /** Who carries the anchor and may be hit; null = they only come. */
        Player holder;
        int hits;
        double dealt;

        Goal(Location at, long until) {
            this.rang = at.clone();
            this.at = at.clone();
            this.until = until;
        }
    }

    private static final class Called {
        final Mob mob;
        final Goal goal;
        /** It may hit again in this tick of ours; -1 = it has not been in reach of this holder yet. */
        long next = -1;
        boolean armsUp;
        /** A creeper is held calm for so many more ticks, see {@link #calm}. */
        int calm = 6;

        Called(Mob mob, Goal goal) {
            this.mob = mob;
            this.goal = goal;
        }
    }

    private final double speed, arrive, least;
    private final int max, pause;
    private final Map<UUID, Called> called = new HashMap<>();
    /** Locked on Kyle's chain right now: it hits only what comes into its reach. */
    Predicate<Mob> pinned = m -> false;
    private long ticks;
    /** Whom one of them hits this very moment. */
    Player hitting;

    /**
     * {@code speed} = +share while coming; {@code arrive} = this close they are at normal speed again; {@code least} = a hit
     * does at least this much; {@code pause} = ticks between one mob's hits.
     */
    HadalTaunt(double speed, double arrive, int max, double least, int pause) {
        this.speed = speed;
        this.arrive = arrive;
        this.max = max;
        this.least = least;
        this.pause = Math.max(1, pause);
    }

    /** Hostile mobs only: no villagers, animals or pets; endermen and zombified piglins only from close by. */
    static boolean comes(Entity e, double distance) {
        if (!(e instanceof Mob) || !(e instanceof Enemy) || e.hasMetadata("NPC")) return false;
        return !(e instanceof Enderman || e instanceof PigZombie) || distance <= 12;
    }

    /** These come as they always did, and never hit through the bell. */
    static boolean giant(Entity e) {
        return e instanceof Wither || e instanceof Warden || e instanceof EnderDragon;
    }

    static boolean mayBeHit(Player p) {
        return p.isValid() && !p.isDead() && !p.isInvulnerable() && (p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE);
    }

    /** Calls everything hostile within {@code range} of the goal there. @return how many. */
    int call(Goal goal, double range) {
        Location at = goal.at;
        List<Mob> found = new ArrayList<>();
        for (Entity e : at.getWorld().getNearbyEntities(at, range, range, range)) {
            double d = e.getLocation().distance(at);
            if (d <= range && comes(e, d)) found.add((Mob) e);
        }
        found.sort(Comparator.comparingDouble(m -> m.getLocation().distanceSquared(at)));
        int n = Math.min(max, found.size());
        for (Mob m : found.subList(0, n)) {
            Called c = new Called(m, goal);
            Called old = called.put(m.getUniqueId(), c);
            if (old != null) c.armsUp = old.armsUp;
            m.setTarget(null);
            if (m instanceof Creeper k) {                    // one that was already swelling stops
                k.setIgnited(false);
                calm(k);
            }
        }
        return n;
    }

    /**
     * Fuse out, and its swelling turned round. One that was swelling at somebody when it was called remembers whom, target or
     * not, and would go on until it blows up; it looks every other tick whether it still should, so this has to be done for a
     * few ticks in a row. One that has been lit goes on by itself, too. No API for the direction, so by its own name.
     */
    static void calm(Creeper k) {
        if (k.isIgnited()) return;
        k.setFuseTicks(0);
        try {
            Object handle = k.getClass().getMethod("getHandle").invoke(k);
            handle.getClass().getMethod("setSwellDir", int.class).invoke(handle, -1);
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!told) org.bukkit.Bukkit.getLogger().warning("[hadal] cannot turn a creeper's swelling round: " + e);
            told = true;
        }
    }

    private static boolean told;

    void tick(long now) {
        ticks++;
        for (Iterator<Called> it = called.values().iterator(); it.hasNext(); ) {
            Called c = it.next();
            if (now > c.goal.until || !c.mob.isValid() || c.goal.at.getWorld() != c.mob.getWorld()) {
                free(c);
                it.remove();
                continue;
            }
            if (c.mob instanceof Creeper k) {
                if (k.getFuseTicks() > 0) c.calm = 6;
                if (c.calm-- > 0) calm(k);
            }
            if (!c.mob.isAware()) {                              // in KyutiCorgi's wind, a bubble, ducky's encore: it does nothing at all
                c.next = -1;
                continue;
            }
            Player holder = giant(c.mob) ? null : c.goal.holder;
            boolean reach = holder != null && holder.getWorld() == c.mob.getWorld() && reaches(c.mob, holder);
            if (holder == null) c.next = -1;
            else if (reach) {
                if (c.mob.getPathfinder().hasPath()) c.mob.getPathfinder().stopPathfinding();   // not on into the friend: a crowd walks a player away
                brawl(c, holder);
            }
            arms(c, holder != null);
            // a tenth of them each tick; those near a friend who may be running from them look twice as often
            boolean close = holder != null && c.mob.getLocation().distanceSquared(holder.getLocation()) < 36;
            if ((ticks + c.mob.getEntityId()) % (close ? 5 : 10) != 0) continue;
            Location to = giant(c.mob) ? c.goal.rang : c.goal.at;
            double d = c.mob.getLocation().distance(to);
            hurry(c.mob, holder != null ? !reach : d > arrive);   // whoever carries it may walk away from them
            if (c.mob.getTarget() != null) c.mob.setTarget(null);
            if (holder != null ? reach : d < 2.5) {
                c.mob.getPathfinder().stopPathfinding();
                continue;
            }
            if (holder != null && d <= STRETCH) {
                if (c.mob instanceof Slime s && s.isOnGround() && !pinned.test(s)) hop(s, holder, 0.3 + 0.05 * Math.min(4, s.getSize()), 0.4);   // it knows no paths
                else c.mob.getPathfinder().moveTo(holder, 1.0);
                continue;
            }
            Vector way = to.toVector().subtract(c.mob.getLocation().toVector());
            Location next = d <= STRETCH ? to : c.mob.getLocation().add(way.multiply(STRETCH / d));
            if (!c.mob.getPathfinder().moveTo(next, 1.0)) c.mob.getPathfinder().moveTo(to, 1.0);
        }
    }

    static boolean reaches(Mob m, Player p) {
        return m.getBoundingBox().expand(REACH, 0, REACH).overlaps(p.getBoundingBox()) && m.hasLineOfSight(p);
    }

    /** In reach of the one who holds the anchor. */
    private void brawl(Called c, Player p) {
        Mob m = c.mob;
        m.lookAt(p);
        if (c.next < 0) c.next = ticks + Math.floorMod(m.getEntityId() * 7, pause);   // they do not all start at once
        if (ticks < c.next) return;
        c.next = ticks + pause + java.util.concurrent.ThreadLocalRandom.current().nextInt(-2, 3);   // or two of them keep step for good, and only one ever hurts
        if (!pinned.test(m)) {
            if (m instanceof Creeper) hop(m, p, 0.22, 0.26);        // it has only its head for this
            else if (m instanceof Spider) hop(m, p, 0.24, 0.2);
        }
        m.swingMainHand();
        // the short immunity after a hit: this one only looks like it. Asked for anyway, the game would tell everyone about a hit
        // that does nothing, and ducky's Three Nines would count it: a crowd would fill the Chop at once
        if (p.getNoDamageTicks() > p.getMaximumNoDamageTicks() / 2) return;
        var own = m.getAttribute(Attribute.ATTACK_DAMAGE);
        double before = p.getHealth() + p.getAbsorptionAmount();
        hitting = p;
        try {
            p.damage(Math.max(least, own == null ? 0 : own.getValue()), m);
        } finally {
            hitting = null;
        }
        double lost = before - (p.isDead() ? 0 : p.getHealth() + p.getAbsorptionAmount());
        if (lost > 0) {
            c.goal.hits++;
            c.goal.dealt += lost;
        }
    }

    private static void hop(Mob m, Player p, double ahead, double up) {
        if (!m.isOnGround()) return;
        Vector v = p.getLocation().toVector().subtract(m.getLocation().toVector()).setY(0);
        if (v.lengthSquared() < 1e-4) v = m.getLocation().getDirection().setY(0);
        if (v.lengthSquared() < 1e-4) return;
        m.setVelocity(v.normalize().multiply(ahead).setY(up));
    }

    /** Zombies come with their arms out, as they do when they are after somebody. (A skeleton would draw its bow.) */
    private static void arms(Called c, boolean up) {
        if (c.armsUp == up || !(c.mob instanceof Zombie)) return;
        c.armsUp = up;
        c.mob.setAggressive(up);
    }

    boolean called(UUID mob) {
        return called.containsKey(mob);
    }

    int count() {
        return called.size();
    }

    private void hurry(Mob m, boolean on) {
        for (Attribute a : List.of(Attribute.MOVEMENT_SPEED, Attribute.FLYING_SPEED)) {
            var inst = m.getAttribute(a);
            if (inst == null || (inst.getModifier(HURRY) != null) == on) continue;
            inst.removeModifier(HURRY);
            if (on) inst.addTransientModifier(new AttributeModifier(HURRY, speed, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        }
    }

    /** Its own master again. */
    private void free(Called c) {
        hurry(c.mob, false);
        arms(c, false);
        if (c.mob.isValid()) c.mob.getPathfinder().stopPathfinding();
    }

    void clear() {
        called.values().forEach(this::free);
        called.clear();
    }
}
