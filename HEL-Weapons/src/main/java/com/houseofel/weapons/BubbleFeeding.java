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
                           double dropHeal, double dropHitRadius, int maxDrops) {
        static Settings from(ConfigurationSection feeding, ConfigurationSection purple, ConfigurationSection barrage) {
            ConfigurationSection f = feeding == null ? new MemoryConfiguration() : feeding;
            ConfigurationSection p = purple == null ? new MemoryConfiguration() : purple;
            ConfigurationSection b = barrage == null ? new MemoryConfiguration() : barrage;
            return new Settings(f.getDouble("full-at", 24), f.getDouble("rise-per-feed", 0.12),
                    f.getLong("sink-after-ms", 1200), f.getInt("spread.min", 6), f.getInt("spread.max", 24),
                    f.getDouble("spread.speed", 1.0), f.getDouble("spread.range", 10),
                    Math.round(p.getDouble("auto-burst-seconds", 6) * 1000), p.getBoolean("chain-pop", true),
                    b.getInt("drops", 30), (int) Math.round(b.getDouble("seconds", 2.5) * 20), b.getDouble("radius", 7),
                    b.getDouble("fall-speed", 0.6), b.getDouble("damage", 3), b.getDouble("heal", 2),
                    b.getDouble("hit-radius", 0.8), b.getInt("max-drops", 60));
        }
    }

    /** One falling Barrage bubble. */
    private static final class Drop {
        final UUID owner;
        final World world;
        Vector pos;
        int age;

        Drop(UUID owner, World world, Vector pos) {
            this.owner = owner;
            this.world = world;
            this.pos = pos;
        }
    }

    private final Plugin plugin;
    private final Settings s;
    private final BigBubble big;
    private final BubbleStream stream;
    private final Sweep sweep;
    private final BubbleFx fx;
    private final List<Drop> drops = new ArrayList<>();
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
        fx.chunks(b.world, at, "foam", 3, 0.1, 1.5, 0.07, 0.25, -3);
        float pitch = (float) (0.8 + Math.min(1.0, b.fed / s.fullAt()) * 1.0);
        b.world.playSound(l, "block.bubble_column.bubble_pop", 0.6f, pitch);
        if (!wasFull && b.fed >= s.fullAt()) {
            b.purple = true;
            b.purpleAt = now;
            b.orb.gold(true);
            b.world.playSound(b.location(), "block.amethyst_block.resonate", 1f, 1.2f);
            b.world.playSound(b.location(), "block.amethyst_cluster.break", 0.8f, 1.6f);
            fx.chunks(b.world, b.pos, "gold", 10, b.radius, 2.5, 0.1, 0.3, 1);
            plugin.getLogger().info("[big_bubble] fully fed: purple (auto-burst in " + s.autoBurstMs() / 1000.0 + " s)");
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

    /** Fully fed: Bubble Barrage. Drops rain from the bubble's height over a circle for barrage seconds. */
    @Override
    public void barrage(BigBubble.Bubble b, Player owner) {
        barrages++;
        Location c = b.location();
        fx.chunks(b.world, b.pos, "p", 30, b.radius, 6.5, 0.16, 0.4, -8);
        fx.chunks(b.world, b.pos, "gold", 12, b.radius, 4, 0.11, 0.35, -5);
        b.world.playSound(c, "block.amethyst_block.break", 1.2f, 0.8f);
        b.world.playSound(c, "block.bubble_column.bubble_pop", 1.2f, 0.5f);
        int total = s.drops(), ticks = Math.max(1, s.barrageTicks());
        for (int i = 0; i < total; i++) {
            long when = (long) i * ticks / total;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (drops.size() >= s.maxDrops()) return;
                ThreadLocalRandom r = ThreadLocalRandom.current();
                double a = r.nextDouble(Math.PI * 2), d = Math.sqrt(r.nextDouble()) * s.barrageRadius();
                Vector start = b.pos.clone().add(new Vector(Math.cos(a) * d, r.nextDouble(0.3, 1.8), Math.sin(a) * d));
                drops.add(new Drop(b.owner, b.world, start));
            }, when);
        }
        plugin.getLogger().info("[big_bubble] Bubble Barrage #" + barrages + ": " + total + " drops over " + ticks / 20.0 + " s");
    }

    private void dropTick() {
        if (drops.isEmpty()) return;
        Vector down = new Vector(0, -1, 0);
        for (Iterator<Drop> it = drops.iterator(); it.hasNext(); ) {
            Drop d = it.next();
            try {
                if (!fall(d, down)) it.remove();
            } catch (RuntimeException e) {
                it.remove();
                plugin.getLogger().log(java.util.logging.Level.WARNING, "[big_bubble] barrage drop failed", e);
            }
        }
    }

    /** One tick of one drop. @return false when it splashed. */
    private boolean fall(Drop d, Vector down) {
        if (++d.age > 80) return false;
        Location at = d.pos.toLocation(d.world);
        double r = s.dropHitRadius();
        for (Entity e : d.world.getNearbyEntities(at, r, r + 0.5, r)) {
            if (sweep.hittable(e)) {
                big.hurt((LivingEntity) e, Bukkit.getPlayer(d.owner), s.dropDamage());
                fx.hitPop(d.world, d.pos, BubbleFx.Pal.P);
                d.world.playSound(at, "block.bubble_column.bubble_pop", 0.7f, 1.1f);
                dropsHit++;
                return false;
            }
            if (e instanceof Player ally && !ally.hasMetadata("NPC") && !ally.isDead()) {
                heal(ally);
                ThreatService.record(Bukkit.getPlayer(d.owner), com.houseofel.weapons.engine.SkillTag.SUPPORT, "Barrage heal");
                fx.chunks(d.world, ally.getLocation().add(0, 1, 0).toVector(), "gold", 6, 0.35, 1.5, 0.08, 0.35, 2.5);
                d.world.playSound(at, "block.amethyst_block.chime", 0.8f, 1.5f);
                return false;
            }
        }
        Vector next = d.pos.clone().add(down.clone().multiply(s.fallSpeed()));
        Block block = d.world.getBlockAt(next.toLocation(d.world));
        if (block.getType().isSolid() || block.isLiquid()) {
            fx.hitPop(d.world, d.pos, BubbleFx.Pal.P);
            return false;
        }
        fx.streamBubble(d.world, next, down, s.fallSpeed(), BubbleFx.Pal.P);
        d.pos = next;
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

    long dropsHit() {
        return dropsHit;
    }

    long feeds() {
        return feeds;
    }

    @Override
    public void clear() {
        drops.clear();
    }
}
