package com.houseofel.weapons;

import com.houseofel.weapons.engine.BubbleRules;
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
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Hidden feature: <b>Bubble Carry</b> (kit 2026-10-12, reworked from Narashi's feedback 2026-12-22). Her stream bubbles
 * wrap a passive mob (animals, and villagers unless switched off) in a bubble, and it circles around her until she pops
 * it by shooting it again - no time limit, whatever she holds. A burst or a held stream never pops what it just caught:
 * a hit counts only when none of her bubbles hit that mob for pop-delay-seconds. Set down gently (Slow Falling), also
 * when she logs out, changes world or is farther than max-distance. Tamed pets, Helper NPCs and anything else protected
 * are never carried. Carried mobs push nobody: not collidable, and in a no-push team because a Java client works out
 * its own pushes and only knows the team rule.
 * On hostiles it becomes <b>Bubble Trap</b>: a fully-lathered enemy (3 stacks) that she keeps hitting floats helplessly
 * for trap-seconds (no AI, no gravity), then drops back; once per trap-cooldown per mob; bosses never.
 * Safety: carried / trapped mobs carry a scoreboard tag; if the server stops mid-carry they are put back to normal the
 * next time their chunk loads.
 */
public final class BubbleCarry implements Listener, BubbleStream.Hooks {
    static final String TAG = "hel_bubble_carried";
    /** Extra tag: this mob was already not collidable before the carry (so it is not made collidable afterwards). */
    static final String TAG_NO_COLLIDE = "hel_bubble_carried_nocollide";
    static final String TEAM = "hel_bubble_carry";
    /** Per tick: how much of the way to its place on the circle / to its spot in the air a mob covers. */
    private static final double SPREAD_EASE = 0.08, FOLLOW = 0.3, CATCH_UP = 0.6;
    /** Ticks of her own movement the circle is ahead: a client shows other entities about this late. */
    private static final double LEAD = 2;

    public record Settings(boolean enabled, int max, double radius, double speed, double bobHeight,
                           double bobSeconds, long popDelayMs, boolean villagers, double maxDistance,
                           boolean trap, long trapMs, long trapCooldownMs, Set<String> notTrapped, int trapStacks) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            List<String> boss = c.getStringList("trap.not-trapped");
            return new Settings(c.getBoolean("enabled", true), c.getInt("max", 3),
                    c.getDouble("circle-radius", 4.5), c.getDouble("circle-speed", 1.0), c.getDouble("bob-height", 0.25),
                    c.getDouble("bob-seconds", 2.5), Math.round(c.getDouble("pop-delay-seconds", 1.0) * 1000), c.getBoolean("villagers", true),
                    c.getDouble("max-distance", 24), c.getBoolean("trap.enabled", true),
                    Math.round(c.getDouble("trap.seconds", 3) * 1000), Math.round(c.getDouble("trap.cooldown-seconds", 12) * 1000),
                    new HashSet<>(boss.isEmpty() ? List.of("WITHER", "ENDER_DRAGON", "WARDEN", "ELDER_GUARDIAN") : boss),
                    c.getInt("trap.stacks", 3));
        }
    }

    final class Held {
        final UUID mob, owner;
        final long until;   // Bubble Trap only; a carry has no time limit
        final boolean trap;
        final boolean hadGravity, hadAware;
        final double floatY;
        Location anchor;   // narashi-test: circle around this instead of an online owner
        /** Its place on the circle (radians, on top of the circle's own turning); NaN until it is first moved. */
        double offset = Double.NaN;
        /** Which point of the bob it is at (0, 1, 2: thirds of a bob). */
        int slot;
        /** How far out it circles and how high above her feet: less while something is in the way. */
        double radius = Double.NaN, room, lift = 1, headroom = 1;
        /** Something is between it and its place: the furthest point of her own way it can fly to (it follows her through doors). */
        Vector crumb, aside;
        com.houseofel.weapons.fx.NaraFx.Hold orb;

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

    /** One owner's circle: how far it has turned, and how she moves (so it stays centered on her). */
    private static final class Circle {
        double turned;
        Location at;
        Vector move = new Vector();
        /** Her way, a point every block, newest first. */
        final java.util.ArrayDeque<Vector> way = new java.util.ArrayDeque<>();
    }

    enum Hit { CAUGHT, POPPED, NOTHING }

    private final Plugin plugin;
    private final Settings s;
    private final BubbleFx fx;
    private final BubbleStream stream;
    final Map<UUID, Held> held = new LinkedHashMap<>();   // in the order they were caught
    private final Map<UUID, Long> trapCooldown = new HashMap<>();
    private final Map<UUID, Circle> circles = new HashMap<>();
    /** Owner -> mob -> when her last bubble hit it. */
    private final Map<UUID, Map<UUID, Long>> lastHit = new HashMap<>();
    private long ticks;

    public BubbleCarry(Plugin plugin, Settings settings, BubbleFx fx, BubbleStream stream) {
        this.plugin = plugin;
        this.s = settings;
        this.fx = fx;
        this.stream = stream;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
        Bukkit.getWorlds().forEach(w -> w.getEntities().forEach(this::restoreLeftover));
    }

    private StaffPose pose;

    void pose(StaffPose pose) {
        this.pose = pose;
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
        Hit what = hit(mob, shooter.getUniqueId(), null);
        if (pose != null && what == Hit.CAUGHT) pose.later(shooter, "carry_reel");
        if (pose != null && what == Hit.POPPED && carriedBy(shooter.getUniqueId()).isEmpty()) pose.later(shooter, "carry_wave");
        return true;
    }

    @Override
    public UUID carrier(LivingEntity mob) {
        Held h = held.get(mob.getUniqueId());
        return h == null || h.trap ? null : h.owner;
    }

    /** One of her bubbles hit a carriable mob: catches it, pops it, or (within the pop delay) only restarts the delay. */
    Hit hit(LivingEntity mob, UUID owner, Location anchor) {
        Held h = held.get(mob.getUniqueId());
        if (h != null && (h.trap || !h.owner.equals(owner))) return Hit.NOTHING;
        if (h == null && carriedBy(owner).size() >= s.max()) return Hit.NOTHING;   // her hands are full
        long now = System.currentTimeMillis();
        Long last = lastHit.computeIfAbsent(owner, k -> new HashMap<>()).put(mob.getUniqueId(), now);
        if (!BubbleRules.freshHit(last, now, s.popDelayMs())) return Hit.NOTHING;
        if (h != null) {
            held.remove(mob.getUniqueId());
            release(mob, h);
            plugin.getLogger().info("[bubble_carry] popped a " + mob.getType().name().toLowerCase());
            return Hit.POPPED;
        }
        h = new Held(mob, owner, 0, false);
        h.anchor = anchor;
        List<Held> others = carriedBy(owner);
        while (hasSlot(others, h.slot)) h.slot++;
        stopPushing(mob);
        start(mob, h);
        plugin.getLogger().info("[bubble_carry] carrying a " + mob.getType().name().toLowerCase());
        return Hit.CAUGHT;
    }

    private static boolean hasSlot(List<Held> list, int slot) {
        for (Held h : list) if (h.slot == slot) return true;
        return false;
    }

    /** Everything this player carries, longest carried first (Bubble Traps not included). */
    private List<Held> carriedBy(UUID owner) {
        List<Held> out = new ArrayList<>();
        for (Held h : held.values()) if (!h.trap && h.owner.equals(owner)) out.add(h);
        return out;
    }

    /** Bubble Trap: a fully-lathered hostile she keeps hitting. */
    @Override
    public void hitEnemy(Player shooter, LivingEntity mob, int stacks) {
        if (!s.trap() || stacks < s.trapStacks()) return;
        if (trap(mob, shooter.getUniqueId()) != null && pose != null) pose.later(shooter, "trap_laugh");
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
        plugin.getLogger().info("[bubble_carry] Bubble Trap on a " + mob.getType().name().toLowerCase());
        return h;
    }

    private void start(LivingEntity mob, Held h) {
        ThreatService.record(Bukkit.getPlayer(h.owner), h.trap ? com.houseofel.weapons.engine.SkillTag.CONTROL : com.houseofel.weapons.engine.SkillTag.UTILITY, h.trap ? "Bubble Trap" : "Bubble Carry");
        held.put(mob.getUniqueId(), h);
        mob.addScoreboardTag(TAG);
        mob.setGravity(false);
        mob.setVelocity(new Vector(0, 0.25, 0));
        h.orb = fx.nara().hold(mob.getWorld(), h.owner, centre(mob), shell(mob), stream.palette(mob.getWorld()), h.trap);
        mob.getWorld().playSound(mob.getLocation(), "block.bubble_column.upwards_inside", 0.7f, 1.6f);
    }

    private static double shell(LivingEntity m) {
        return Math.max(0.6, Math.max(m.getWidth(), m.getHeight()) * 0.65);
    }

    private static Vector centre(LivingEntity m) {
        return m.getLocation().add(0, m.getHeight() * 0.5, 0).toVector();
    }

    private void tick() {
        ticks++;
        long now = System.currentTimeMillis();
        if (ticks % 100 == 0) {
            lastHit.values().forEach(m -> m.values().removeIf(at -> BubbleRules.freshHit(at, now, s.popDelayMs())));
            lastHit.values().removeIf(Map::isEmpty);
        }
        if (held.isEmpty()) {
            circles.clear();
            return;
        }
        turnCircles();
        for (Iterator<Held> it = held.values().iterator(); it.hasNext(); ) {
            Held h = it.next();
            Entity e = Bukkit.getEntity(h.mob);
            if (!(e instanceof LivingEntity m) || !m.isValid() || m.isDead()) {
                h.orb.remove();
                if (!h.trap) leaveTeam(h.mob);
                it.remove();
                continue;
            }
            Vector v = h.trap ? trapVelocity(h, m, now) : carryVelocity(h, m);
            if (v == null) {
                it.remove();
                release(m, h);
                continue;
            }
            m.setVelocity(v);
            m.setFallDistance(0);
            h.orb.move(centre(m), m.getWorld(), stream.palette(m.getWorld()));
        }
    }

    /** Bubble Trap: floats up in place. null = its time is over. */
    private Vector trapVelocity(Held h, LivingEntity m, long now) {
        if (now > h.until) return null;
        return capped(new Vector(0, (h.floatY - m.getLocation().getY()) * 0.25, 0), 0.15);
    }

    /** Turns every owner's circle one tick, follows how she moves, and eases the mobs on it into even places. */
    private void turnCircles() {
        Set<UUID> owners = new HashSet<>();
        for (Held h : held.values()) if (!h.trap) owners.add(h.owner);
        circles.keySet().retainAll(owners);
        for (UUID owner : owners) {
            List<Held> mine = carriedBy(owner);
            Location at = centreOf(mine.get(0));
            if (at == null) continue;
            Circle c = circles.computeIfAbsent(owner, k -> new Circle());
            if (pose != null) pose.keep(Bukkit.getPlayer(owner), "carry_idle", 2);
            c.turned = (c.turned + BubbleRules.orbitStep(s.speed(), s.radius())) % (2 * Math.PI);
            Vector moved = c.at == null || c.at.getWorld() != at.getWorld() ? new Vector() : at.toVector().subtract(c.at.toVector());
            if (moved.lengthSquared() > 16) moved = new Vector();   // a teleport, not a step
            c.at = at;
            if (c.way.isEmpty() || c.way.peekFirst().distanceSquared(at.toVector()) > 1) c.way.addFirst(at.toVector());
            if (c.way.size() > 32) c.way.removeLast();
            c.move = c.move.multiply(0.6).add(moved.multiply(0.4));   // smoothed: positions from a phone arrive unevenly
            double[] offsets = new double[mine.size()];
            for (int i = 0; i < offsets.length; i++) {
                Held h = mine.get(i);
                if (Double.isNaN(h.offset)) {   // just caught: it joins the circle on the side it comes from
                    Entity e = Bukkit.getEntity(h.mob);
                    Vector from = e == null ? new Vector() : e.getLocation().toVector().subtract(at.toVector());
                    h.offset = Math.atan2(from.getZ(), from.getX()) - c.turned;
                }
                offsets[i] = h.offset;
            }
            double[] even = BubbleRules.evenSpread(offsets);
            for (int i = 0; i < even.length; i++) mine.get(i).offset = BubbleRules.easeAngle(offsets[i], even[i], SPREAD_EASE);
        }
    }

    /** Where the circle's middle is: her feet. null = she is not online. */
    private static Location centreOf(Held h) {
        if (h.anchor != null) return h.anchor.clone();
        Player owner = Bukkit.getPlayer(h.owner);
        return owner == null ? null : owner.getLocation();
    }

    /** One tick toward its place on her circle, plus her own movement. null = let go (she is gone or too far). */
    private Vector carryVelocity(Held h, LivingEntity m) {
        Location at = centreOf(h);
        Circle c = circles.get(h.owner);
        if (at == null || c == null || at.getWorld() != m.getWorld()
                || at.distanceSquared(m.getLocation()) > s.maxDistance() * s.maxDistance()) return null;
        if (Double.isNaN(h.radius) || (ticks + h.slot) % 3 == 0) look(h, m, at, c);
        h.radius = BubbleRules.easeRadius(h.radius, h.room);
        h.lift = BubbleRules.easeRadius(h.lift, h.headroom);
        double[] p = BubbleRules.orbitPoint(c.turned + h.offset, h.radius);
        double bob = BubbleRules.bob(ticks, s.bobSeconds(), h.slot / (double) Math.max(1, s.max()), s.bobHeight());
        Vector goal = at.toVector().add(new Vector(p[0] + c.move.getX() * LEAD, h.lift + bob * h.lift, p[1] + c.move.getZ() * LEAD));
        if (h.crumb != null) return capped(h.crumb.clone().subtract(m.getLocation().toVector()).multiply(FOLLOW), CATCH_UP);
        return capped(goal.subtract(m.getLocation().toVector()).multiply(FOLLOW), CATCH_UP).add(c.move);
    }

    /** Never closer to her than this, and how many degrees ahead on its way it looks for walls. */
    private static final double CLOSEST = 0.8, STEP = 0.45;
    private static final double[] AHEAD = {0, 12, 26};

    /**
     * What is in the way of its circle (Kyle 2026-12-25: 4.5 blocks wide, but no animal may get stuck indoors, under a low ceiling or
     * between trees): it draws in until it fits, and lower under a ceiling. Is there a wall between it and her, it takes her own way.
     */
    private void look(Held h, LivingEntity m, Location at, Circle c) {
        org.bukkit.util.BoundingBox box = m.getBoundingBox();
        double w = box.getWidthX() / 2, tall = box.getHeight(), angle = c.turned + h.offset;
        Vector feet = at.toVector();
        double lift = 1;
        while (lift > 0.1 && !fits(m, feet.clone().add(new Vector(0, lift, 0)), Math.min(w, 0.3), tall + s.bobHeight())) lift -= 0.3;
        h.headroom = Math.max(0.1, lift);
        double room = s.radius();
        for (double a : AHEAD) {
            double turn = angle + Math.toRadians(a);
            room = BubbleRules.room(r -> {
                double[] q = BubbleRules.orbitPoint(turn, r);
                return fits(m, feet.clone().add(new Vector(q[0], h.headroom, q[1])), w, tall);
            }, Math.min(CLOSEST, room), room, STEP);
        }
        h.room = room;
        if (Double.isNaN(h.radius)) h.radius = Math.min(room, Math.max(CLOSEST, m.getLocation().toVector().subtract(feet).setY(0).length()));
        h.crumb = null;
        double[] q = BubbleRules.orbitPoint(angle, Math.min(h.radius, room));
        if (clear(m, feet.clone().add(new Vector(q[0], h.headroom, q[1])), w, tall)) return;
        for (Vector p : c.way) {
            Vector stop = stop(m, p, w, tall);
            if (stop == null) continue;
            if (!clear(m, stop, w, tall)) stop = lineUp(m, stop, w, tall);
            if (stop == null) continue;
            h.crumb = stop;
            return;
        }
        if (ticks / 3 % 3 == 0) h.aside = aside(m, c, w, tall);
        h.crumb = h.aside;
    }

    /** A doorway as narrow as the animal, and it stands a little beside it: first in line with it, then through. null = not that either. */
    private static Vector lineUp(LivingEntity m, Vector stop, double w, double tall) {
        Vector from = m.getLocation().toVector();
        if (from.distanceSquared(stop) > 16) return null;
        for (Vector corner : new Vector[]{new Vector(stop.getX(), stop.getY(), from.getZ()), new Vector(from.getX(), stop.getY(), stop.getZ())}) {
            if (clear(from, m, corner, w, tall) && clear(corner, m, stop, w, tall)) return corner;
        }
        return null;
    }

    /** Pressed against a trunk or a corner, no point of her way in a straight line: a step to the side from where there is one. */
    private static Vector aside(LivingEntity m, Circle c, double w, double tall) {
        Vector from = m.getLocation().toVector();
        for (double far = 1; far < 3; far++) {
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4;
                Vector to = from.clone().add(new Vector(Math.cos(a) * far, 0, Math.sin(a) * far));
                if (!clear(from, m, to, w, tall)) continue;
                for (Vector p : c.way) {
                    if (p.distanceSquared(to) > 16) continue;
                    Vector stop = stop(m, p, w, tall);
                    if (stop != null && clear(to, m, stop, w, tall)) return to;
                }
            }
        }
        return null;
    }

    /** Where it fits at a point of her way: right there, or in the middle of that block (a doorway); null = nowhere. */
    private static Vector stop(LivingEntity m, Vector p, double w, double tall) {
        for (double up : new double[]{0.5, 0.1}) {
            Vector there = p.clone().add(new Vector(0, up, 0)), middle = new Vector(Math.floor(p.getX()) + 0.5, p.getY() + up, Math.floor(p.getZ()) + 0.5);
            if (fits(m, there, w, tall)) return there;
            if (fits(m, middle, w, tall)) return middle;
        }
        return null;
    }

    /** It can fly there in a straight line, its whole body. As strict as the game itself: 2 cm of door frame are enough to hold it. */
    private static boolean clear(LivingEntity m, Vector to, double w, double tall) {
        return clear(m.getLocation().toVector(), m, to, w, tall);
    }

    private static boolean clear(Vector from, LivingEntity m, Vector to, double w, double tall) {
        Vector way = to.clone().subtract(from);
        int n = (int) Math.ceil(way.length() / 0.4);
        for (int i = 1; i <= n; i++) {
            if (!fits(m, from.clone().add(way.clone().multiply(i / (double) n)), w - 1e-4, tall - 1e-4)) return false;
        }
        return true;
    }

    private static boolean fits(LivingEntity m, Vector feet, double half, double tall) {
        return !m.getWorld().hasCollisionsIn(new org.bukkit.util.BoundingBox(feet.getX() - half, feet.getY() + 0.02, feet.getZ() - half,
                feet.getX() + half, feet.getY() + tall, feet.getZ() + half));
    }

    private static Vector capped(Vector v, double max) {
        return v.length() > max ? v.normalize().multiply(max) : v;
    }

    // ------------------------------------------------------------------ no pushing while carried

    private void stopPushing(LivingEntity m) {
        if (!m.isCollidable()) m.addScoreboardTag(TAG_NO_COLLIDE);
        m.setCollidable(false);
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        String entry = m.getUniqueId().toString();
        if (board.getEntryTeam(entry) != null) return;   // it is in someone's team: leave that alone
        Team team = board.getTeam(TEAM);
        if (team == null) team = board.registerNewTeam(TEAM);
        team.setOption(Team.Option.COLLISION_RULE, Team.OptionStatus.NEVER);
        team.addEntry(entry);
    }

    private static void pushAgain(LivingEntity m) {
        m.setCollidable(!m.getScoreboardTags().contains(TAG_NO_COLLIDE));
        m.removeScoreboardTag(TAG_NO_COLLIDE);
        leaveTeam(m.getUniqueId());
    }

    private static void leaveTeam(UUID mob) {
        Team team = Bukkit.getScoreboardManager().getMainScoreboard().getTeam(TEAM);
        if (team != null) team.removeEntry(mob.toString());
    }

    private void release(LivingEntity m, Held h) {
        m.setGravity(h.hadGravity);
        if (m instanceof Mob mm && h.trap) mm.setAware(h.hadAware);
        if (!h.trap) pushAgain(m);
        m.removeScoreboardTag(TAG);
        m.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 60, 0, true, false, false));
        m.getWorld().playSound(m.getLocation(), "block.bubble_column.bubble_pop", 0.9f, 1.0f);
        h.orb.burst();
    }

    /** After a crash mid-carry: a tagged mob gets gravity, its AI and its collision back. */
    void restoreLeftover(Entity e) {
        if (!e.getScoreboardTags().contains(TAG) || held.containsKey(e.getUniqueId())) return;
        e.setGravity(true);
        if (e instanceof Mob m) m.setAware(true);
        if (e instanceof LivingEntity m) pushAgain(m);
        e.removeScoreboardTag(TAG);
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        event.getEntities().forEach(this::restoreLeftover);
    }

    /** She logs out: set down now, while the mobs' chunks are still loaded. */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        releaseAll(event.getPlayer().getUniqueId());
        lastHit.remove(event.getPlayer().getUniqueId());
    }

    /** Sets down everything this player carries. */
    void releaseAll(UUID owner) {
        for (Held h : carriedBy(owner)) {
            held.remove(h.mob);
            if (Bukkit.getEntity(h.mob) instanceof LivingEntity m) release(m, h);
            else h.orb.remove();
        }
    }

    public void clear() {
        for (Held h : List.copyOf(held.values())) {
            if (Bukkit.getEntity(h.mob) instanceof LivingEntity m) release(m, h);
        }
        held.clear();
    }
}
