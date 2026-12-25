package com.houseofel.weapons;

import com.houseofel.weapons.engine.BubbleRules;
import com.houseofel.weapons.fx.BubbleFx;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Feeding the Big Bubble + its three pop stages (kit, revised by Kyle 2026-10-11):
 * <ol>
 *   <li><b>Unfed</b> popped: the explosion + chain pop (BigBubble).</li>
 *   <li><b>Partly fed</b>, popped early: explosion + a 360-degree spread of stream bubbles; the spread grows with the
 *       feed, and its bubbles soap what they hit.</li>
 *   <li><b>Fully fed</b>: it turns PURPLE with 3D gold dust orbiting it. Popping it = <b>Bubble Barrage</b>: bubbles rain
 *       down, enemies hit take damage, allies hit are healed. Nobody pops it: it auto-bursts into Barrage after 6 s
 *       (Kyle 2026-11-05), so a full feed is never wasted.</li>
 * </ol>
 * Her own Bubble Stream feeds it (each bubble that runs into it is one feed) and it rises with every feed; once she
 * stops, it settles back toward its target. ducky's Note Bullets will feed it too (Synergies, confirmed 2026-10-11):
 * {@link #feedFromNotes} is the hook his weapon calls; nothing calls it yet.
 */
public final class BubbleFeeding implements BigBubble.Feeding, BubbleStream.Hooks {
    public record Settings(double fullAt, double risePerFeed, long sinkAfterMs, int spreadMin, int spreadMax,
                           double spreadSpeed, double spreadRange, long autoBurstMs, boolean barrageChainPop,
                           int drops, int barrageTicks, double barrageRadius, double fallSpeed, double dropDamage,
                           double dropHeal, double dropHitRadius, int maxDrops, int arcMinTicks, int arcMaxTicks,
                           long dropHitCooldownMs) {
        static Settings from(ConfigurationSection feeding, ConfigurationSection purple, ConfigurationSection barrage) {
            ConfigurationSection f = feeding == null ? new MemoryConfiguration() : feeding;
            ConfigurationSection p = purple == null ? new MemoryConfiguration() : purple;
            ConfigurationSection b = barrage == null ? new MemoryConfiguration() : barrage;
            return new Settings(f.getDouble("full-at", 24), f.getDouble("rise-per-feed", 0.12),
                    f.getLong("sink-after-ms", 1200), f.getInt("spread.min", 6), f.getInt("spread.max", 24),
                    f.getDouble("spread.speed", 1.0), f.getDouble("spread.range", 10),
                    Math.round(p.getDouble("auto-burst-seconds", 6) * 1000), p.getBoolean("chain-pop", true),
                    b.getInt("drops", 140), (int) Math.round(b.getDouble("seconds", 5) * 20), b.getDouble("radius", 14),
                    b.getDouble("fall-speed", 0.6), b.getDouble("damage", 3), b.getDouble("heal", 2),
                    b.getDouble("hit-radius", 0.8), b.getInt("max-drops", 200),
                    (int) Math.round(b.getDouble("arc-min-seconds", 0.55) * 20),
                    (int) Math.round(b.getDouble("arc-max-seconds", 0.85) * 20),
                    Math.round(b.getDouble("hit-cooldown-seconds", 0.5) * 1000));
        }
    }

    /** One Bubble Rain drop: arcs out of the gold bubble down to a spot on the ground (round 2, Kyle 2026-12-13). */
    private static final class Drop {
        final UUID owner;
        final World world;
        Vector pos, vel;
        int age;
        BubbleFx.Mote mote;

        Drop(UUID owner, World world, Vector pos, Vector vel) {
            this.owner = owner;
            this.world = world;
            this.pos = pos;
            this.vel = vel;
        }
    }

    /** A popped gold bubble that stays up while it rains, then bursts (round 2: "the Big Bubble should still remain"). */
    private static final class Rain {
        final UUID owner;
        final World world;
        final Vector pos;
        final double radius;
        final com.houseofel.weapons.fx.NaraFx.Big orb;
        final int ticks, total;
        int age, made;

        Rain(BigBubble.Bubble b, int ticks, int total) {
            this.owner = b.owner;
            this.world = b.world;
            this.pos = b.pos.clone();
            this.radius = b.radius;
            this.orb = b.orb;
            this.ticks = ticks;
            this.total = total;
        }
    }

    /** Drop gravity, blocks per tick per tick. */
    static final double DROP_GRAVITY = 0.06;

    private final Plugin plugin;
    private final Settings s;
    private final BigBubble big;
    private final BubbleStream stream;
    private final Sweep sweep;
    private final BubbleFx fx;
    private final List<Drop> drops = new ArrayList<>();
    private final List<Rain> rains = new ArrayList<>();
    /** Drop hits per target (owner + target), so a crowd of drops can't hit one mob every tick. */
    private final java.util.Map<String, Long> lastDropHit = new java.util.HashMap<>();
    /** Something that wants to know about every feed (Bloom Pop). */
    private java.util.function.BiConsumer<BigBubble.Bubble, Vector> onFeed = (b, at) -> { };
    private long feeds, barrages, dropsHit, heals;

    public BubbleFeeding(Plugin plugin, Settings settings, BigBubble big, BubbleStream stream, Sweep sweep, BubbleFx fx) {
        this.plugin = plugin;
        this.s = settings;
        this.big = big;
        this.stream = stream;
        this.sweep = sweep;
        this.fx = fx;
        big.feeding = this;
        Bukkit.getScheduler().runTaskTimer(plugin, this::dropTick, 1L, 1L);
    }

    private StaffPose pose;

    void pose(StaffPose pose) {
        this.pose = pose;
    }

    public Settings settings() {
        return s;
    }

    void onFeed(java.util.function.BiConsumer<BigBubble.Bubble, Vector> listener) {
        this.onFeed = listener;
    }

    // ------------------------------------------------------------------ feeding

    /** BubbleStream.Hooks: her stream segment runs into a floating Big Bubble = one feed. */
    @Override
    public boolean feedBigBubble(UUID shooter, World w, Vector from, Vector dir, double len) {
        BigBubble.Bubble b = hitBy(w, from, dir, len);
        if (b == null) return false;
        feed(b, 1, false, from.clone().add(dir.clone().multiply(Math.max(0, b.pos.clone().subtract(from).dot(dir) - b.radius))));
        return true;
    }

    /**
     * ducky's Note Bullets (Synergies: Notes x Big Bubble, confirmed 2026-10-11): his weapon calls this for each note
     * segment; a note that reaches a Big Bubble feeds it (never detonates it) and is used up. Notes count toward the
     * feed like her bubbles do, and are remembered so a partly-fed spread can include notes. HOOK ONLY: his weapon does
     * not exist yet (2026-12-11), nothing calls this.
     * @return true when the note fed a Big Bubble (the caller removes the note).
     */
    public boolean feedFromNotes(UUID shooter, World w, Vector from, Vector dir, double len, double amount) {
        BigBubble.Bubble b = hitBy(w, from, dir, len);
        if (b == null) return false;
        feed(b, amount, true, b.pos.clone());
        return true;
    }

    private BigBubble.Bubble hitBy(World w, Vector from, Vector dir, double len) {
        for (BigBubble.Bubble b : big.live) {
            if (b.growing || b.popped || b.world != w) continue;
            if (BubbleRules.segmentHitsSphere(from.getX(), from.getY(), from.getZ(), dir.getX(), dir.getY(), dir.getZ(),
                    len, b.pos.getX(), b.pos.getY(), b.pos.getZ(), b.radius)) return b;
        }
        return null;
    }

    /** One feed: it rises, and at full-at it turns purple with its gold dust. */
    void feed(BigBubble.Bubble b, double amount, boolean notes, Vector at) {
        long now = System.currentTimeMillis();
        boolean wasFull = b.fed >= s.fullAt();
        b.fed += amount;
        if (notes) b.notesFed += amount;
        b.lastFedAt = now;
        feeds++;
        Block above = b.world.getBlockAt(b.pos.toLocation(b.world).add(0, b.radius + s.risePerFeed(), 0));
        if (!above.getType().isSolid()) b.pos = b.pos.clone().add(new Vector(0, s.risePerFeed(), 0));   // rises with each feed
        Location l = at.toLocation(b.world);
        b.orb.feed(at);
        float pitch = (float) (0.8 + Math.min(1.0, b.fed / s.fullAt()) * 1.0);
        b.world.playSound(l, "block.bubble_column.bubble_pop", 0.6f, pitch);
        if (!wasFull && b.fed >= s.fullAt()) {
            b.purple = true;
            b.purpleAt = now;
            if (pose != null) pose.play(org.bukkit.Bukkit.getPlayer(b.owner), "gold_yes");
            b.world.playSound(b.location(), "block.amethyst_block.resonate", 1f, 1.6f);
            b.world.playSound(b.location(), "block.amethyst_cluster.break", 0.8f, 1.6f);
            plugin.getLogger().info("[big_bubble] fully fed: gold (auto-burst in " + s.autoBurstMs() / 1000.0 + " s)");
        }
        onFeed.accept(b, at);
    }

    // ------------------------------------------------------------------ BigBubble.Feeding

    @Override
    public boolean tick(BigBubble.Bubble b, long now) {
        if (b.purple && now - b.purpleAt >= s.autoBurstMs()) {
            big.pop(b, "auto-burst");
            return true;
        }
        return false;
    }

    @Override
    public boolean heldUp(BigBubble.Bubble b, long now) {
        return b.lastFedAt > 0 && now - b.lastFedAt < s.sinkAfterMs();
    }

    @Override
    public BubbleRules.Stage stage(BigBubble.Bubble b) {
        return BubbleRules.stage(b.fed, s.fullAt());
    }

    @Override
    public double full(BigBubble.Bubble b) {
        return Math.min(1, b.fed / Math.max(1e-6, s.fullAt()));
    }

    @Override
    public boolean barrageChainPops() {
        return s.barrageChainPop();
    }

    /** Partly fed: a 360-degree spread of stream bubbles, more the more it was fed (they soap what they hit). */
    @Override
    public void spread(BigBubble.Bubble b) {
        int n = BubbleRules.spreadCount(b.fed, s.fullAt(), s.spreadMin(), s.spreadMax());
        int made = 0;
        for (double[] d : BubbleRules.spreadDirections(n, 0.45)) {
            Vector dir = new Vector(d[0], d[1], d[2]);
            Vector start = b.pos.clone().add(dir.clone().multiply(b.radius * 0.9));
            if (stream.spawnSpread(b.owner, b.world, start, dir, s.spreadSpeed(), s.spreadRange())) made++;
        }
        b.world.playSound(b.location(), "entity.puffer_fish.blow_up", 0.8f, 1.5f);
        plugin.getLogger().info("[big_bubble] spread: " + made + "/" + n + " bubbles (fed " + BigBubble.round(b.fed) + "/"
                + (int) s.fullAt() + (b.notesFed > 0 ? ", " + BigBubble.round(b.notesFed) + " by notes" : "") + ")");
    }

    /**
     * Fully fed: Bubble Rain (round 2, Kyle 2026-12-13). The gold bubble stops and STAYS for the whole rain; drops arc
     * out of it down to random spots in a circle of barrage radius (14) for barrage seconds (5), then it bursts.
     */
    @Override
    public void barrage(BigBubble.Bubble b, Player owner) {
        barrages++;
        Location c = b.location();
        b.orbKept = true;
        if (near(b.owner, c)) {
            pose.play(owner, "rain_call");
            pose.keep(owner, "rain", 20);
        }
        b.orb.rain();
        b.world.playSound(c, "block.amethyst_block.resonate", 1.2f, 0.8f);
        b.world.playSound(c, "block.bubble_column.whirlpool_inside", 1f, 1.4f);
        rains.add(new Rain(b, Math.max(1, s.barrageTicks()), s.drops()));
        plugin.getLogger().info("[big_bubble] Bubble Rain #" + barrages + ": " + s.drops() + " drops over "
                + s.barrageTicks() / 20.0 + " s, radius " + s.barrageRadius());
    }

    private void dropTick() {
        for (Iterator<Rain> it = rains.iterator(); it.hasNext(); ) {
            Rain r = it.next();
            try {
                if (!rain(r)) it.remove();
            } catch (RuntimeException e) {
                it.remove();
                r.orb.remove();
                plugin.getLogger().log(java.util.logging.Level.WARNING, "[big_bubble] rain failed", e);
            }
        }
        if (drops.isEmpty()) return;
        for (Iterator<Drop> it = drops.iterator(); it.hasNext(); ) {
            Drop d = it.next();
            boolean alive;
            try {
                alive = fly(d);
            } catch (RuntimeException e) {
                alive = false;
                plugin.getLogger().log(java.util.logging.Level.WARNING, "[big_bubble] rain drop failed", e);
            }
            if (!alive) {
                it.remove();
                if (d.mote != null) d.mote.remove();
            }
        }
        if (drops.isEmpty()) lastDropHit.clear();
    }

    /** She is there to conduct it. */
    private boolean near(UUID owner, Location at) {
        Player p = pose == null ? null : Bukkit.getPlayer(owner);
        return p != null && p.getWorld() == at.getWorld() && p.getLocation().distanceSquared(at) < 40 * 40;
    }

    /** One tick of a raining gold bubble: a gentle bob, its share of drops. @return false when it burst. */
    private boolean rain(Rain r) {
        r.age++;
        Vector at = r.pos.clone().add(new Vector(0, Math.sin(r.age / 6.0) * 0.06, 0));
        r.orb.move(at, r.radius, BubbleFx.Pal.G, 1);
        if (r.age % 3 == 0) fx.sparks(r.world, at, 2, r.radius * 1.05);
        int due = (int) Math.min(r.total, Math.round((double) r.total * r.age / r.ticks));
        for (; r.made < due; r.made++) {
            if (drops.size() >= s.maxDrops()) continue;
            launch(r, at);
        }
        if (r.age % 6 == 0) r.world.playSound(at.toLocation(r.world), "block.bubble_column.bubble_pop", 0.5f, 1.4f + r.age % 5 * 0.1f);
        boolean near = near(r.owner, at.toLocation(r.world));
        if (near) pose.keep(Bukkit.getPlayer(r.owner), "rain", 2);
        if (r.age < r.ticks) return true;
        if (near) {
            pose.drop(Bukkit.getPlayer(r.owner), "rain");
            pose.play(Bukkit.getPlayer(r.owner), "rain_end");
        }
        r.orb.finale();
        r.orb.remove();
        Location l = at.toLocation(r.world);
        r.world.playSound(l, "block.amethyst_block.break", 1.2f, 0.8f);
        r.world.playSound(l, "block.bubble_column.bubble_pop", 1.2f, 0.5f);
        return false;
    }

    /** A drop leaves the bubble's surface on a ballistic arc that lands on a random spot of the rain circle. */
    private void launch(Rain r, Vector centre) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        double a = rnd.nextDouble(Math.PI * 2), dist = Math.sqrt(rnd.nextDouble()) * s.barrageRadius();
        Vector land = ground(r.world, centre.getX() + Math.cos(a) * dist, centre.getY(), centre.getZ() + Math.sin(a) * dist);
        Vector out = new Vector(Math.cos(a), 0.35, Math.sin(a)).normalize();
        Vector start = centre.clone().add(out.multiply(r.radius * 0.95));
        int t = rnd.nextInt(Math.min(s.arcMinTicks(), s.arcMaxTicks()), Math.max(s.arcMinTicks(), s.arcMaxTicks()) + 1);
        t = Math.max(4, t);
        double[] v = BubbleRules.arcVelocity(start.getX(), start.getY(), start.getZ(), land.getX(), land.getY(), land.getZ(),
                t, DROP_GRAVITY);
        Vector vel = new Vector(v[0], v[1], v[2]);
        drops.add(new Drop(r.owner, r.world, start, vel));
    }

    /** The first solid block top below (x, fromY, z), at most 40 blocks down. */
    private static Vector ground(World w, double x, double fromY, double z) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        int y = (int) Math.floor(fromY);
        for (int k = 0; k < 40 && y > w.getMinHeight(); k++, y--) {
            Block b = w.getBlockAt(bx, y - 1, bz);
            if (b.getType().isSolid() || b.isLiquid()) return new Vector(x, y, z);
        }
        return new Vector(x, fromY - 40, z);
    }

    /** One tick of one drop. @return false when it splashed. */
    private boolean fly(Drop d) {
        if (++d.age > 80) return false;
        Location at = d.pos.toLocation(d.world);
        double r = s.dropHitRadius();
        long now = System.currentTimeMillis();
        for (Entity e : d.world.getNearbyEntities(at, r, r + 0.5, r)) {
            if (sweep.hittable(e)) {
                if (ready(d.owner, e, now)) {
                    big.hurt((LivingEntity) e, Bukkit.getPlayer(d.owner), s.dropDamage());
                    fx.nara().hit(d.world, d.pos);
                }
                splash(d, false);
                dropsHit++;
                return false;
            }
            if (e instanceof Player ally && !ally.hasMetadata("NPC") && !ally.isDead()) {
                if (ready(d.owner, e, now)) {
                    heal(ally);
                    ThreatService.record(Bukkit.getPlayer(d.owner), com.houseofel.weapons.engine.SkillTag.SUPPORT, "Barrage heal");
                    fx.nara().heal(ally);
                    d.world.playSound(at, "block.amethyst_block.chime", 0.8f, 1.5f);
                }
                splash(d, false);
                return false;
            }
        }
        Vector next = d.pos.clone().add(d.vel);
        d.vel = d.vel.clone().setY(d.vel.getY() - DROP_GRAVITY);
        Block block = d.world.getBlockAt(next.toLocation(d.world));
        if (block.getType().isSolid() || block.isLiquid()) {
            splash(d, true);
            return false;
        }
        if (d.mote == null) d.mote = fx.mote(d.world, next, BubbleFx.Pal.G, BubbleFx.DROP);
        else d.mote.move(next);
        d.pos = next;
        return true;
    }

    /** On the ground it drips and leaves a gold ring, on somebody it bursts. */
    private void splash(Drop d, boolean ground) {
        if (d.mote != null) d.mote.remove();
        d.mote = null;
        if (!ground) fx.nara().pop(d.world, d.pos, BubbleFx.Pal.G);
        else {
            Vector on = d.pos.clone();
            on.setY(Math.floor(on.getY() + 0.3) + 0.02);
            fx.nara().splash(d.world, on);
        }
    }

    /** One drop hit per target every hit-cooldown (a crowd of drops landing on one mob doesn't stack up). */
    private boolean ready(UUID owner, Entity e, long now) {
        String key = owner + ":" + e.getUniqueId();
        Long last = lastDropHit.get(key);
        if (last != null && now - last < s.dropHitCooldownMs()) return false;
        lastDropHit.put(key, now);
        return true;
    }

    private void heal(Player p) {
        var max = p.getAttribute(Attribute.MAX_HEALTH);
        double cap = max == null ? 20 : max.getValue();
        p.setHealth(Math.min(cap, p.getHealth() + s.dropHeal()));
        heals++;
    }

    public int dropsFalling() {
        return drops.size();
    }

    public int raining() {
        return rains.size();
    }

    long dropsHit() {
        return dropsHit;
    }

    long feeds() {
        return feeds;
    }

    @Override
    public void clear() {
        drops.forEach(d -> {
            if (d.mote != null) d.mote.remove();
        });
        drops.clear();
        rains.forEach(r -> r.orb.remove());
        rains.clear();
    }
}
