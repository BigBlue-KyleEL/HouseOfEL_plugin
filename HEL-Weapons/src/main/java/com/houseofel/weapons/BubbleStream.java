package com.houseofel.weapons;

import com.houseofel.weapons.engine.SkillDefinition;
import com.houseofel.weapons.engine.SkillTag;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Narashi's normal attack, Bubble Stream (tap; kit confirmed 2026-10-11, controls 2026-11-05): every tap releases
 * 3-4 fast, long-range bubbles; rapid tapping is a machine gun. Bubbles drift slightly toward the enemy she is aiming
 * at (touch aim help), deal light damage and SOAP what they hit (soap is what Big Bubble chain-pops later).
 *
 * <p>Built as server-side simulated bubbles (no entities): each live bubble moves every tick and ray-traces blocks and
 * entities. Visuals: crisp pixel bubbles from the pack (fx/BubbleFx; placeholder dust replaced 2026-12-11). A bubble hitting an ally player just pops for now (Bubble Shield builds on that later).
 */
public final class BubbleStream implements org.bukkit.event.Listener {
    public static final SkillDefinition DEFINITION = new SkillDefinition("bubble_stream", "Bubble Stream", java.util.Set.of(SkillTag.DAMAGE));


    /** All Bubble Stream numbers (config section bubble-stream). */
    public record Settings(int minBubbles, int maxBubbles, int releaseGapTicks, long minTapMs, double speed, double range,
                           double spreadDegrees, double damage, long targetHitMs, double hitRadius, double assistDegrees,
                           double assistRange, double assistTurn, long soapMs, int maxPerPlayer, int maxServer,
                           double viewRange, float particleSize, boolean traceInput) {
        static Settings from(ConfigurationSection c) {
            return new Settings(c.getInt("bubbles-per-tap.min", 3), c.getInt("bubbles-per-tap.max", 4),
                    c.getInt("release-gap-ticks", 1), c.getLong("min-tap-interval-ms", 220), c.getDouble("speed", 1.6),
                    c.getDouble("range", 32), c.getDouble("spread-degrees", 2.5), c.getDouble("damage", 1.5),
                    c.getLong("target-hit-interval-ms", 250), c.getDouble("hit-radius", 0.35),
                    c.getDouble("aim-assist.degrees", 12), c.getDouble("aim-assist.range", 32),
                    c.getDouble("aim-assist.turn", 0.12), Math.round(c.getDouble("soap-seconds", 10) * 1000),
                    c.getInt("max-bubbles.per-player", 32), c.getInt("max-bubbles.server", 160),
                    c.getDouble("view-range", 64), (float) c.getDouble("particle-size", 0.9),
                    c.getBoolean("trace-input", true));
        }
    }

    private static final class Bubble {
        final UUID shooter;
        final World world;
        Vector pos, dir;
        final LivingEntity target;
        double travelled;
        int age;
        double speed, range;
        /** Where it is seen at first, beside its true line: the ring of the staff (looks only). */
        Vector side;
        /** A partly-fed Big Bubble's spread bubble: it soaps and hurts like the stream, but never feeds a Big Bubble. */
        boolean spread;
        /** Its 3D look (round 2): made on its first step, removed when it ends. */
        com.houseofel.weapons.fx.BubbleFx.Mote mote;

        Bubble(UUID shooter, World world, Vector pos, Vector dir, LivingEntity target) {
            this.shooter = shooter;
            this.world = world;
            this.pos = pos;
            this.dir = dir;
            this.target = target;
        }
    }

    /**
     * What the rest of Narashi's kit plugs into the stream (2026-12-11). Every method has a do-nothing default, so a
     * piece can be switched off or rolled back on its own.
     */
    public interface Hooks {
        /** Big Bubble: does this stream segment run into a Big Bubble? true = it fed it (the bubble is used up). */
        default boolean feedBigBubble(UUID shooter, World w, Vector from, Vector dir, double len) {
            return false;
        }

        /** The long hold: grow / keep her Big Bubble at the staff this tick. */
        default void growBigBubble(Player p, long heldMs) {
        }

        /** The hold ended (or turned into something else): send a growing Big Bubble off. */
        default void releaseBigBubble(Player p) {
        }

        /** True while one of her Big Bubbles is FLOATING (then a long hold keeps streaming, to feed it); a growing one
         *  does not count. */
        default boolean hasBigBubble(UUID owner) {
            return false;
        }

        /** Crouch + hold: Bubble Lift. */
        default void lift(Player p) {
        }

        /** She is being lifted on her ride bubble: the hold that did it stays a lift until she lets go. */
        default boolean lifting(UUID player) {
            return false;
        }

        /** A stream bubble reached an ally player (Bubble Shield, Fire Fizz). */
        default void hitAlly(Player shooter, Player ally) {
        }

        /** A stream bubble reached a mob the weapon filter protects (Bubble Carry). @return true = it took the bubble.
         *  Called with shooter null as a pure question ("would you take this mob?") by the ray filter: no side effects. */
        default boolean hitOther(Player shooter, LivingEntity mob) {
            return false;
        }

        /** Whose Bubble Carry this mob is in right now (null = nobody's). */
        default UUID carrier(LivingEntity mob) {
            return null;
        }

        /** A stream bubble hit an enemy (Bubble Trap on fully-lathered hostiles). */
        default void hitEnemy(Player shooter, LivingEntity mob, int stacks) {
        }

        /** The bubble is at this spot this tick (Fire Fizz). @return true = it popped there. */
        default boolean touch(Player shooter, World w, Vector at) {
            return false;
        }

        /** The palette her bubbles use right now (Sunset Shimmer). */
        default com.houseofel.weapons.fx.BubbleFx.Pal palette(World w) {
            return com.houseofel.weapons.fx.BubbleFx.Pal.N;
        }

        /** Extra look on top of a moving bubble (Sunset Shimmer sparks). */
        default void decorate(World w, Vector at) {
        }

        /** Extra look around a big bubble of radius r (Sunset Shimmer sparks on its edge). */
        default void decorateBig(World w, Vector at, double r) {
        }

        /** Hooks that ask every hook in turn. */
        static Hooks all(java.util.List<Hooks> hooks) {
            return new Hooks() {
                public boolean feedBigBubble(UUID s, World w, Vector f, Vector d, double l) {
                    for (Hooks h : hooks) if (h.feedBigBubble(s, w, f, d, l)) return true;
                    return false;
                }

                public void growBigBubble(Player p, long ms) {
                    hooks.forEach(h -> h.growBigBubble(p, ms));
                }

                public void releaseBigBubble(Player p) {
                    hooks.forEach(h -> h.releaseBigBubble(p));
                }

                public boolean hasBigBubble(UUID o) {
                    for (Hooks h : hooks) if (h.hasBigBubble(o)) return true;
                    return false;
                }

                public void lift(Player p) {
                    hooks.forEach(h -> h.lift(p));
                }

                public boolean lifting(UUID p) {
                    for (Hooks h : hooks) if (h.lifting(p)) return true;
                    return false;
                }

                public void hitAlly(Player s, Player a) {
                    hooks.forEach(h -> h.hitAlly(s, a));
                }

                public boolean hitOther(Player s, LivingEntity m) {
                    for (Hooks h : hooks) if (h.hitOther(s, m)) return true;
                    return false;
                }

                public UUID carrier(LivingEntity m) {
                    for (Hooks h : hooks) {
                        UUID who = h.carrier(m);
                        if (who != null) return who;
                    }
                    return null;
                }

                public void hitEnemy(Player s, LivingEntity m, int st) {
                    hooks.forEach(h -> h.hitEnemy(s, m, st));
                }

                public boolean touch(Player s, World w, Vector at) {
                    for (Hooks h : hooks) if (h.touch(s, w, at)) return true;
                    return false;
                }

                public com.houseofel.weapons.fx.BubbleFx.Pal palette(World w) {
                    com.houseofel.weapons.fx.BubbleFx.Pal pal = com.houseofel.weapons.fx.BubbleFx.Pal.N;
                    for (Hooks h : hooks) {
                        com.houseofel.weapons.fx.BubbleFx.Pal q = h.palette(w);
                        if (q != com.houseofel.weapons.fx.BubbleFx.Pal.N) pal = q;
                    }
                    return pal;
                }

                public void decorate(World w, Vector at) {
                    hooks.forEach(h -> h.decorate(w, at));
                }

                public void decorateBig(World w, Vector at, double r) {
                    hooks.forEach(h -> h.decorateBig(w, at, r));
                }
            };
        }
    }

    private final java.util.List<Hooks> hookList = new java.util.ArrayList<>();
    private Hooks hooks = new Hooks() { };

    public void addHooks(Hooks h) {
        hookList.add(h);
        hooks = Hooks.all(java.util.List.copyOf(hookList));
    }

    public Hooks hooks() {
        return hooks;
    }

    /** Controls (Kyle 2026-12-11): long hold = Big Bubble, crouch + hold = Lift. Config narashi.controls. */
    public record Controls(long bigAfterMs, long liftAfterMs, long holdGapMs) {
        static Controls from(ConfigurationSection c) {
            return new Controls(Math.round(c.getDouble("big-bubble-hold-seconds", 1.5) * 1000),
                    c.getLong("lift-hold-ms", 250), c.getLong("hold-gap-ms", 350));
        }
    }

    private Controls controls = new Controls(1500, 250, 350);
    private StaffPose pose;

    void pose(StaffPose pose) {
        this.pose = pose;
    }

    /** Per player: when the current hold began (0 = not holding) and the last hold-type input. */
    private final Map<UUID, long[]> holds = new HashMap<>();

    public void controls(Controls c) {
        this.controls = c;
    }

    private final Plugin plugin;
    private final Settings s;
    private final Sweep sweep;
    private final List<Bubble> live = new ArrayList<>();
    private final Map<UUID, Integer> livePerPlayer = new HashMap<>();
    private final Map<UUID, Long> lastTap = new HashMap<>();
    /** (shooter, target) -> when that target last took this shooter's stream damage. */
    private final Map<String, Long> lastDamage = new HashMap<>();
    /** Soap, Lather and Slippery (shared with Big Bubble's chain pop). */
    private Soap soap;
    private long taps, hits, ticks;

    private final WeaponItems items;
    private final String weaponId;

    private final com.houseofel.weapons.fx.BubbleFx fx;

    public BubbleStream(Plugin plugin, ConfigurationSection section, Sweep sweep, WeaponItems items, String weaponId,
                        com.houseofel.weapons.fx.BubbleFx fx) {
        this.fx = fx;
        this.items = items;
        this.weaponId = weaponId;
        this.plugin = plugin;
        this.s = Settings.from(section == null ? new org.bukkit.configuration.MemoryConfiguration() : section);
        this.sweep = sweep;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
        items.customize(weaponId, BubbleStream::holdToUse);
    }

    /**
     * Hold to fire (Kyle 2026-11-07): the staff is a hold-to-use item, like drawing a bow. A Bedrock touch client sends
     * nothing while a finger rests on empty sky (input trace 2026-11-07), but for a usable item it reports both the
     * press and the release, so the server sees the hand raised the whole time and keeps firing. Java gets the same by
     * holding right click. Never actually consumed (very long use time, and the consume event is cancelled), silent,
     * no use pose. Geyser builds the Bedrock side from the same component in the staff's custom-item mapping.
     */
    static void holdToUse(org.bukkit.inventory.ItemStack stack) {
        stack.setData(io.papermc.paper.datacomponent.DataComponentTypes.CONSUMABLE,
                io.papermc.paper.datacomponent.item.Consumable.consumable()
                        .consumeSeconds(HOLD_SECONDS)
                        .animation(io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation.NONE)
                        .sound(net.kyori.adventure.key.Key.key("minecraft", "intentionally_empty"))
                        .hasConsumeParticles(false).build());
        // full speed while holding (Kyle 2026-11-08: using an item normally slows you to a crawl); sprinting allowed
        stack.setData(io.papermc.paper.datacomponent.DataComponentTypes.USE_EFFECTS,
                io.papermc.paper.datacomponent.item.UseEffects.useEffects().canSprint(true).speedMultiplier(1.0f).build());
        stack.setData(io.papermc.paper.datacomponent.DataComponentTypes.MAX_STACK_SIZE, 1);
    }

    /** Must match consume_seconds in the staff's Geyser mapping (tools/weapons/port_spike_packs.py). */
    static final float HOLD_SECONDS = 3600f;

    private java.util.Optional<WeaponItems.Held> staff(Player p) {
        return items.held(p).filter(h -> h.weapon().id().equals(weaponId));
    }

    @org.bukkit.event.EventHandler(ignoreCancelled = true)
    public void onConsume(org.bukkit.event.player.PlayerItemConsumeEvent event) {
        if (items.read(event.getItem()).map(h -> h.weapon().id().equals(weaponId)).orElse(false)) event.setCancelled(true);
    }

    public Settings settings() {
        return s;
    }

    /**
     * Any shooting input: a swing (tap / click), and on Bedrock a "use" (tap on a block in reach, long-press) or a
     * block hit (tap + hold on a block). Holding sends these repeatedly, so a hold fires continuously; the fire-rate
     * cap in {@link #tap} turns every input into at most one burst per min-tap-interval.
     */
    public void input(Player p, String kind) {
        if (s.traceInput() && traced < 400 && !kind.equals("hold")) {
            traced++;
            plugin.getLogger().info("[bubble_stream] input " + kind + " from " + p.getName() + " at " + (System.currentTimeMillis() % 100000));
        }
        long now = System.currentTimeMillis();
        if (hooks.lifting(p.getUniqueId())) {   // sitting down ends the crouch: it must not turn into a Big Bubble
            if (!kind.equals("swing")) {
                long[] h = holds.computeIfAbsent(p.getUniqueId(), k -> new long[]{now, now});
                if (kind.equals("hold") || kind.equals("block-hit")) h[1] = now;
                hooks.lift(p);
            }
            return;
        }
        long heldMs = 0;
        if (!kind.equals("swing") || holding(p, now)) {   // a tap (swing) on its own is never a hold
            long[] h = holds.computeIfAbsent(p.getUniqueId(), k -> new long[]{now, now});
            // only a real hold extends it: the hand raised (hold-to-use item) or a held block hit. Taps on blocks arrive
            // as single "use" inputs; machine-gun tapping must never add up to a Big Bubble.
            if (kind.equals("hold") || kind.equals("block-hit")) h[1] = now;
            heldMs = now - h[0];
        }
        // Kyle 2026-12-11: tap / short hold = Stream, longer hold = Big Bubble, crouch + hold = Lift, crouched = no stream
        switch (com.houseofel.weapons.engine.BubbleRules.action(p.isSneaking(), heldMs, controls.bigAfterMs(),
                controls.liftAfterMs(), !hooks.hasBigBubble(p.getUniqueId()))) {
            case STREAM -> {
                shot.put(p.getUniqueId(), now);
                tap(p, now);
            }
            case BIG_BUBBLE -> {
                shot.put(p.getUniqueId(), now);
                hooks.growBigBubble(p, heldMs - controls.bigAfterMs());
            }
            case LIFT -> hooks.lift(p);
            case NOTHING -> { }
        }
    }

    private final Map<UUID, Long> shot = new java.util.HashMap<>();

    /** When she last shot or fed a Big Bubble (ms; 0 = never): {@link StaffPose} points the staff then. */
    public long lastShot(UUID id) {
        return shot.getOrDefault(id, 0L);
    }

    /** Is a hold going on: the hand raised (hold-to-use item), or a hold-type input within the gap. */
    private boolean holding(Player p, long now) {
        if (p.isHandRaised()) return true;
        long[] h = holds.get(p.getUniqueId());
        return h != null && now - h[1] <= controls.holdGapMs();
    }

    /** Drops the hold when the finger / button lets go; a growing Big Bubble is sent off then. */
    private void endHolds(long now) {
        for (Iterator<Map.Entry<UUID, long[]>> it = holds.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, long[]> e = it.next();
            Player p = Bukkit.getPlayer(e.getKey());
            if (p != null && staff(p).isPresent() && holding(p, now)) continue;
            it.remove();
            if (p != null) hooks.releaseBigBubble(p);
        }
    }

    private int traced;

    /** One burst, unless the fire-rate cap says it is too soon. */
    public void tap(Player p, long now) {
        Long last = lastTap.get(p.getUniqueId());
        if (last != null && now - last < s.minTapMs()) return;   // fire-rate cap
        lastTap.put(p.getUniqueId(), now);
        int n = s.minBubbles() + ThreadLocalRandom.current().nextInt(Math.max(1, s.maxBubbles() - s.minBubbles() + 1));
        LivingEntity target = assistTarget(p);
        if (pose != null) pose.shot(p, target != null ? steep(p, target) : p.getPitch() < -45);
        for (int i = 0; i < n; i++) {
            long delay = (long) i * s.releaseGapTicks();
            if (delay == 0) release(p, target, i == 0);
            else Bukkit.getScheduler().runTaskLater(plugin, () -> release(p, target, false), delay);
        }
        if (++taps % 50 == 1) {
            plugin.getLogger().info("[bubble_stream] " + p.getName() + " tap: " + n + " bubbles"
                    + (target != null ? ", aim help on " + target.getType() : "") + "; " + taps + " taps, " + hits + " hits so far");
        }
    }

    /** Somebody high above her: more than 35 degrees up. */
    private static boolean steep(Player p, LivingEntity target) {
        Vector to = target.getEyeLocation().toVector().subtract(p.getEyeLocation().toVector());
        return to.getY() > 0.7 * Math.hypot(to.getX(), to.getZ()) && to.getY() > 3;
    }

    private void release(Player p, LivingEntity target, boolean sound) {
        if (!p.isOnline()) return;
        UUID id = p.getUniqueId();
        if (live.size() >= s.maxServer() || livePerPlayer.getOrDefault(id, 0) >= s.maxPerPlayer()) return;
        Location eye = p.getEyeLocation();
        Vector dir = jitter(eye.getDirection().normalize(), s.spreadDegrees());
        // start just in front of her, slightly right and below the eye (roughly where the staff head is)
        Vector right = new Vector(-dir.getZ(), 0, dir.getX());
        if (right.lengthSquared() < 1e-6) right = new Vector(1, 0, 0);
        right.normalize();
        Vector start = eye.toVector().add(dir.clone().multiply(0.6)).add(right.multiply(0.25)).add(new Vector(0, -0.15, 0));
        Bubble b = new Bubble(id, p.getWorld(), start, dir, target);
        b.side = right.clone().multiply(2).add(new Vector(0, -0.15, 0));   // right is a quarter block here
        b.speed = s.speed();
        b.range = s.range();
        live.add(b);
        livePerPlayer.merge(id, 1, Integer::sum);
        if (sound) {
            p.getWorld().playSound(eye, "block.bubble_column.upwards_inside", 0.5f, 1.8f);
            fx.nara().shot(p, dir, palette(p.getWorld()));   // V2: a hoop of soap and drops out of the ring
        }
    }

    /**
     * One extra bubble from anywhere (a partly-fed Big Bubble's 360-degree spread): flies {@code range} blocks at
     * {@code speed} blocks a tick, soaps and hurts like the stream, never feeds a Big Bubble. Only the server cap
     * applies. @return false when the server cap is full.
     */
    public boolean spawnSpread(UUID shooter, World w, Vector start, Vector dir, double speed, double range) {
        if (live.size() >= s.maxServer()) return false;
        Bubble b = new Bubble(shooter, w, start.clone(), dir.clone().normalize(), null);
        b.speed = speed;
        b.range = range;
        b.spread = true;
        live.add(b);
        livePerPlayer.merge(shooter, 1, Integer::sum);
        return true;
    }

    public int liveCount() {
        return live.size();
    }

    /** The enemy closest to her aim inside the assist cone (touch aim help), or null. */
    public LivingEntity assistTarget(Player p) {
        if (s.assistDegrees() <= 0) return null;
        Location eye = p.getEyeLocation();
        Vector look = eye.getDirection().normalize();
        double cos = Math.cos(Math.toRadians(s.assistDegrees()));
        LivingEntity best = null;
        double bestDot = cos;
        double r = s.assistRange();
        for (Entity e : p.getNearbyEntities(r, r, r)) {
            if (!sweep.hittable(e)) continue;
            LivingEntity le = (LivingEntity) e;
            Vector to = le.getLocation().add(0, le.getHeight() / 2, 0).toVector().subtract(eye.toVector());
            double dist = to.length();
            if (dist < 0.5 || dist > r) continue;
            double dot = to.multiply(1 / dist).dot(look);
            if (dot > bestDot && p.hasLineOfSight(le)) {
                bestDot = dot;
                best = le;
            }
        }
        return best;
    }

    private static Vector jitter(Vector dir, double degrees) {
        if (degrees <= 0) return dir;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double a = Math.toRadians(degrees);
        return dir.clone().add(new Vector(r.nextGaussian() * a * 0.5, r.nextGaussian() * a * 0.5, r.nextGaussian() * a * 0.5)).normalize();
    }

    private void tick() {
        long now = System.currentTimeMillis();
        for (Iterator<Bubble> it = live.iterator(); it.hasNext(); ) {
            Bubble b = it.next();
            Player shooter = Bukkit.getPlayer(b.shooter);
            if (shooter == null || !step(b, shooter, now)) {
                it.remove();
                if (b.mote != null) b.mote.remove();
                livePerPlayer.computeIfPresent(b.shooter, (k, v) -> v <= 1 ? null : v - 1);
            }
        }
        ticks++;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.isHandRaised() && staff(p).isPresent()) input(p, "hold");   // held down: keep firing (rate-capped)
            else if (holds.containsKey(p.getUniqueId()) && staff(p).isPresent() && holding(p, now)) {
                input(p, "held");   // a hold on a block (repeated block hits): keep the hold clock running
            }
            if (ticks % 20 == 0) staff(p).ifPresent(h -> {
                if (!h.stack().hasData(io.papermc.paper.datacomponent.DataComponentTypes.USE_EFFECTS)) items.refresh(h);
            });
        }
        endHolds(now);
        if (ticks % 10 == 0) lastDamage.entrySet().removeIf(e -> now - e.getValue() > 10_000);
    }

    /** Moves one bubble one tick. @return false when it popped or ran out of range. */
    private boolean step(Bubble b, Player shooter, long now) {
        if (b.target != null && b.target.isValid() && !b.target.isDead()) {
            Vector to = b.target.getLocation().add(0, b.target.getHeight() / 2, 0).toVector().subtract(b.pos);
            if (to.lengthSquared() > 1e-4) {
                b.dir = b.dir.clone().multiply(1 - s.assistTurn()).add(to.normalize().multiply(s.assistTurn())).normalize();
            }
        }
        double len = Math.min(b.speed, b.range - b.travelled);
        if (len <= 0) {
            pop(b.world, b.pos, false);
            return false;
        }
        if (hooks.touch(shooter, b.world, b.pos)) return false;   // e.g. Fire Fizz put a fire out here
        RayTraceResult hit = ray(b.shooter, b.world, b.pos, b.dir, len, b.target != null, b.spread);
        double hitLen = hit == null ? len : hit.getHitPosition().clone().subtract(b.pos).length();
        if (!b.spread && hooks.feedBigBubble(b.shooter, b.world, b.pos, b.dir, hitLen)) return false;   // fed her Big Bubble
        if (hit != null) {
            Vector at = hit.getHitPosition();
            if (hit.getHitEntity() instanceof LivingEntity le && sweep.hittable(le)) {
                hitMob(shooter, le, now, at);
            } else if (hit.getHitEntity() instanceof Player ally) {
                hooks.hitAlly(shooter, ally);   // Bubble Shield, Fire Fizz
            } else if (hit.getHitEntity() instanceof LivingEntity other && hooks.hitOther(shooter, other)) {
                return false;   // Bubble Carry took it (its own look)
            }
            pop(b.world, at, true);
            return false;
        }
        Vector next = b.pos.clone().add(b.dir.clone().multiply(len));
        trail(b, next);
        b.pos = next;
        b.travelled += len;
        b.age++;
        return true;
    }

    /** The first thing a bubble of this shooter runs into on this segment (block, enemy, ally, mob to carry). */
    RayTraceResult ray(UUID shooter, World w, Vector from, Vector dir, double len, boolean hasTarget, boolean spread) {
        return w.rayTrace(from.toLocation(w), dir, len, FluidCollisionMode.NEVER, true, s.hitRadius(),
                e -> !e.getUniqueId().equals(shooter) && (sweep.hittable(e) || isAllyPlayer(e)
                        || carriable(e) && !fliesThrough(shooter, (LivingEntity) e, hasTarget, spread)));
    }

    /**
     * No accidental pops (Narashi 2026-12-22): a mob she is carrying does not stop her bubble while she shoots at an
     * enemy (aim help has a target), feeds a floating Big Bubble, or for a Big Bubble's spread bubbles. Someone else's
     * carried mob never stops it: only the one carrying it pops it.
     */
    boolean fliesThrough(UUID shooter, LivingEntity mob, boolean hasTarget, boolean spread) {
        UUID carrier = hooks.carrier(mob);
        return carrier != null && (!carrier.equals(shooter) || hasTarget || spread || hooks.hasBigBubble(shooter));
    }

    /** Passive / protected mobs a hook may want (Bubble Carry); the plain stream flies through them. */
    private boolean carriable(Entity e) {
        return e instanceof LivingEntity le && !(e instanceof Player) && !le.isDead() && !sweep.hittable(e)
                && hooks.hitOther(null, le);
    }

    private static boolean isAllyPlayer(Entity e) {
        return e instanceof Player p && !p.hasMetadata("NPC") && !p.isDead();
    }

    private void hitMob(Player shooter, LivingEntity mob, long now, Vector at) {
        String key = shooter.getUniqueId() + ":" + mob.getUniqueId();
        Long last = lastDamage.get(key);
        if (last == null || now - last >= s.targetHitMs()) {
            if (sweep.damage(mob, shooter, s.damage())) {
                lastDamage.put(key, now);
                hits++;
                fx.nara().hit(mob.getWorld(), at);
            }
        }
        if (mob.isValid() && !mob.isDead()) {
            int stacks = soap.soap(mob, shooter.getUniqueId(), now);   // Lather stacks + Slippery
            hooks.hitEnemy(shooter, mob, stacks);
        }
    }

    /** True while {@code e} carries Narashi's soap (for Big Bubble's chain pop). */
    public boolean isSoaped(Entity e) {
        return soap.isSoaped(e);
    }

    public Soap soap() {
        return soap;
    }

    void soap(Soap soap) {
        this.soap = soap;
    }

    // ------------------------------------------------------------- visuals (fx/BubbleFx: pack art, both platforms)

    private void trail(Bubble b, Vector next) {
        // V2: it is seen leaving the ring of the staff and joins its true line within three blocks (looks only)
        double k = b.side == null ? 0 : 1 - com.houseofel.weapons.engine.BubbleRules.smooth((b.travelled + b.speed - 0.25) / 2.75);
        Vector seen = k <= 0 ? next : next.clone().add(b.side.clone().multiply(k));
        if (b.mote == null) b.mote = fx.mote(b.world, seen, palette(b.world), com.houseofel.weapons.fx.BubbleFx.MOTE);
        else b.mote.move(seen);
        if (b.age % 2 == 0) hooks.decorate(b.world, next);
    }

    private void pop(World w, Vector at, boolean loud) {
        fx.nara().pop(w, at, palette(w));
        if (loud) w.playSound(at.toLocation(w), "block.bubble_column.bubble_pop", 0.7f, 1.3f + ThreadLocalRandom.current().nextFloat() * 0.4f);
    }

    /** The palette her bubbles use right now (Sunset Shimmer swaps in the warmer ramp at in-game sunset). */
    public com.houseofel.weapons.fx.BubbleFx.Pal palette(World w) {
        return hooks.palette(w);
    }

    public void forget(UUID player) {
        lastTap.remove(player);
        holds.remove(player);
    }
}
