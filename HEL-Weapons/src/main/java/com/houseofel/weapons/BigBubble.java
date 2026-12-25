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
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Narashi's Big Bubble (kit 2026-10-11; button Kyle 2026-12-11: a longer hold, default 1.5 s, turns the stream into a
 * Big Bubble). While the hold goes on it grows at the staff head; on release it floats toward an enemy (not a bomb).
 * It pops when it touches an enemy, when ANY player attacks it (a melee swing that reaches it, or a player's projectile
 * flying into it), or when its lifetime runs out. The pop: a huge explosion (enemies only, no block damage, a push for
 * players caught in it) and every soaped enemy within ~50 blocks of Narashi pops too (Lather damage per stack).
 * One floating Big Bubble per player; while it floats, a long hold just keeps streaming (to feed it).
 */
public final class BigBubble implements Listener, BubbleStream.Hooks {
    public record Settings(long growMs, double startRadius, double maxRadius, long maxHoldMs, double floatSpeed,
                           double seekRange, long lifetimeMs, double explosionRadius, double explosionDamage,
                           double knockback, double chainRange, int chainPerTick, double detonateReach, int maxServer) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(Math.round(c.getDouble("grow-seconds", 1.5) * 1000), c.getDouble("start-radius", 0.5),
                    c.getDouble("max-radius", 1.4), Math.round(c.getDouble("max-hold-seconds", 8) * 1000),
                    c.getDouble("float-speed", 0.12), c.getDouble("seek-range", 24),
                    Math.round(c.getDouble("lifetime-seconds", 15) * 1000), c.getDouble("explosion-radius", 4.5),
                    c.getDouble("explosion-damage", 10), c.getDouble("knockback", 0.6), c.getDouble("chain-pop-range", 50),
                    c.getInt("chain-pops-per-tick", 4), c.getDouble("detonate-reach", 4.5), c.getInt("max-server", 8));
        }
    }

    /** One Big Bubble. */
    final class Bubble {
        final UUID owner;
        final World world;
        Vector pos;
        Vector vel = new Vector();
        double radius;
        final long born = System.currentTimeMillis();
        long launchedAt;
        boolean growing = true;
        LivingEntity target;
        final BubbleFx.Orb orb;
        /** Feeding (next piece): how much it was fed, when last fed, notes fed (ducky's Note Bullets). */
        double fed, notesFed;
        long lastFedAt;
        boolean purple;
        long purpleAt;
        int blooms;
        boolean popped;
        /** Bubble Rain took its look over (round 2: the gold bubble stays up while it rains); don't remove the orb. */
        boolean orbKept;
        /** narashi-test only: stays where it is (no seeking), so a timer can be tested on its own. */
        boolean pinned;

        Bubble(UUID owner, World world, Vector pos, double radius) {
            this.owner = owner;
            this.world = world;
            this.pos = pos;
            this.radius = radius;
            this.orb = fx.orb(world, pos, radius, basePal(world), null);
        }

        Location location() {
            return pos.toLocation(world);
        }
    }

    private final Plugin plugin;
    private final Settings s;
    private final Sweep sweep;
    private final Soap soap;
    private final BubbleStream stream;
    private final BubbleFx fx;
    private final WeaponItems items;
    private final String staffId;
    final List<Bubble> live = new ArrayList<>();
    private final List<Runnable> chainQueue = new ArrayList<>();
    private long pops, chainPops;
    private com.houseofel.weapons.fx.FlowFx flow;

    private StaffPose pose;

    void pose(StaffPose pose) {
        this.pose = pose;
    }

    void flow(com.houseofel.weapons.fx.FlowFx fx) {
        flow = fx;
    }

    public BigBubble(Plugin plugin, Settings settings, Sweep sweep, Soap soap, BubbleStream stream, BubbleFx fx,
                     WeaponItems items, String staffId) {
        this.plugin = plugin;
        this.s = settings;
        this.sweep = sweep;
        this.soap = soap;
        this.stream = stream;
        this.fx = fx;
        this.items = items;
        this.staffId = staffId;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    public Settings settings() {
        return s;
    }

    BubbleFx.Pal basePal(World w) {
        return stream.palette(w);
    }

    // ------------------------------------------------------------------ controls (BubbleStream.Hooks)

    @Override
    public boolean hasBigBubble(UUID owner) {
        for (Bubble b : live) if (b.owner.equals(owner) && !b.growing) return true;
        return false;
    }

    private Bubble growingOf(UUID owner) {
        for (Bubble b : live) if (b.owner.equals(owner) && b.growing) return b;
        return null;
    }

    @Override
    public void growBigBubble(Player p, long grownMs) {
        Bubble b = growingOf(p.getUniqueId());
        if (b == null) {
            if (live.size() >= s.maxServer()) return;
            b = new Bubble(p.getUniqueId(), p.getWorld(), staffHead(p, s.startRadius()), s.startRadius());
            live.add(b);
            p.getWorld().playSound(p.getLocation(), "block.bubble_column.whirlpool_inside", 0.6f, 1.6f);
            plugin.getLogger().info("[big_bubble] " + p.getName() + " starts a Big Bubble");
        }
        if (flow != null && p.getTicksLived() % 3 == 0) flow.gather(b.location(), b.radius + 1.5);   // Kyle 2026-12-19
        if (flow != null && p.getTicksLived() % 24 == 0 && p.isOnGround()) flow.wave(p.getLocation());
        double before = b.radius;
        b.radius = BubbleRules.radius(grownMs, s.growMs(), s.startRadius(), s.maxRadius());
        if (b.radius > before + 0.2 || (b.radius >= s.maxRadius() && before < s.maxRadius())) {
            p.getWorld().playSound(p.getLocation(), "block.bubble_column.upwards_ambient", 0.5f, 1.2f + (float) b.radius * 0.2f);
        }
        if (pose != null) pose.keep(p, b.radius >= s.maxRadius() ? "big_hold" : "big_grow", 2);
        if (grownMs >= s.maxHoldMs()) launch(b, p);   // held too long: it goes on its own
    }

    @Override
    public void releaseBigBubble(Player p) {
        Bubble b = growingOf(p.getUniqueId());
        if (b != null) launch(b, p);
    }

    /** Where the bubble sits while it grows: in front of the staff head, its back edge clear of her face. */
    private static Vector staffHead(Player p, double radius) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        Vector right = new Vector(-dir.getZ(), 0, dir.getX());
        if (right.lengthSquared() < 1e-6) right = new Vector(1, 0, 0);
        return eye.toVector().add(dir.multiply(1.1 + radius)).add(right.normalize().multiply(0.3)).add(new Vector(0, -0.2, 0));
    }

    private void launch(Bubble b, Player p) {
        b.growing = false;
        b.launchedAt = System.currentTimeMillis();
        if (pose != null) pose.play(p, "big_send");
        b.target = stream.assistTarget(p);
        if (b.target == null) b.target = nearestEnemy(b);
        // no enemy anywhere near: it drifts the way she looked
        b.vel = p.getEyeLocation().getDirection().setY(0).normalize().multiply(s.floatSpeed());
        p.getWorld().playSound(p.getLocation(), "entity.puffer_fish.blow_out", 0.7f, 1.4f);
        plugin.getLogger().info("[big_bubble] " + p.getName() + " sends a Big Bubble (radius " + round(b.radius) + ")"
                + (b.target != null ? " toward " + b.target.getType() : ", no enemy in range"));
    }

    /** Self-test / API: a floating Big Bubble at {@code at} (owner may be offline or null-like). */
    Bubble spawnFloating(UUID owner, World w, Vector at, double radius) {
        Bubble b = new Bubble(owner, w, at.clone(), radius);
        b.growing = false;
        b.launchedAt = System.currentTimeMillis();
        b.target = nearestEnemy(b);
        live.add(b);
        return b;
    }

    private LivingEntity nearestEnemy(Bubble b) {
        LivingEntity best = null;
        double bestD = s.seekRange() * s.seekRange();
        Location c = b.location();
        for (Entity e : b.world.getNearbyEntities(c, s.seekRange(), s.seekRange(), s.seekRange())) {
            if (!sweep.hittable(e)) continue;
            double d = e.getLocation().distanceSquared(c);
            if (d < bestD) {
                bestD = d;
                best = (LivingEntity) e;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ every tick

    private void tick() {
        long now = System.currentTimeMillis();
        for (Iterator<Bubble> it = live.iterator(); it.hasNext(); ) {
            Bubble b = it.next();
            try {
                if (!b.popped) step(b, now);
            } catch (RuntimeException e) {
                plugin.getLogger().log(java.util.logging.Level.WARNING, "[big_bubble] tick failed; popping it", e);
                b.popped = true;
            }
            if (b.popped) {
                if (!b.orbKept) b.orb.remove();
                it.remove();
            }
        }
        for (int i = 0; i < s.chainPerTick() && !chainQueue.isEmpty(); i++) chainQueue.remove(0).run();
    }

    private void step(Bubble b, long now) {
        Player owner = Bukkit.getPlayer(b.owner);
        if (b.growing) {
            if (owner == null || !owner.isOnline() || owner.getWorld() != b.world || !holdsStaff(owner)) {
                b.popped = true;   // she switched items / left mid-hold: it just bursts quietly
                fx.hitPop(b.world, b.pos, basePal(b.world));
                return;
            }
            Vector to = staffHead(owner, b.radius);
            b.orb.move(to, to.clone().subtract(b.pos), b.radius, bubblePal(b));
            b.pos = to;
            if (touchesEnemy(b)) pop(b, "touched an enemy at the staff");
            return;
        }
        if (now - b.launchedAt > s.lifetimeMs()) {
            pop(b, "lifetime over");
            return;
        }
        if (stagesTick(b, now)) return;
        if (b.pinned) {
            b.orb.move(b.pos, new Vector(), b.radius, bubblePal(b));
            return;
        }
        if (b.target == null || !b.target.isValid() || b.target.isDead()) {
            if (b.target != null || (now / 50) % 10 == 0) b.target = nearestEnemy(b);
        }
        Vector v = b.vel.clone();
        if (b.target != null) {
            Vector aim = b.target.getLocation().add(0, b.target.getHeight() * 0.5, 0).toVector().subtract(b.pos);
            if (heldUp(b, now)) aim.setY(0);      // just fed: it stays up (Feeding)
            if (aim.lengthSquared() > 1e-6) v = aim.normalize().multiply(s.floatSpeed());
        } else {
            v.setY(heldUp(b, now) ? 0 : Math.sin(now / 400.0) * 0.01);   // a gentle bob while drifting
        }
        Vector next = b.pos.clone().add(v);
        if (b.world.getBlockAt(next.toLocation(b.world)).getType().isSolid()) {
            next = b.pos.clone().add(new Vector(0, v.getY() > 0 ? 0 : 0.02, 0));   // blocked: wait / slide up a little
            v = next.clone().subtract(b.pos);
        }
        b.orb.move(next, v, b.radius, bubblePal(b));
        b.pos = next;
        b.vel = v;
        if ((now / 50) % 4 == 0 && !b.purple) stream.hooks().decorateBig(b.world, b.pos, b.radius);   // Sunset Shimmer
        if (touchesEnemy(b)) {
            pop(b, "touched an enemy");
            return;
        }
        if ((now / 50) % 2 == 0) projectileCheck(b);
    }

    /** The feeding piece overrides these through its own logic; unfed bubbles just float. */
    boolean stagesTick(Bubble b, long now) {
        return feeding != null && feeding.tick(b, now);
    }

    boolean heldUp(Bubble b, long now) {
        return feeding != null && feeding.heldUp(b, now);
    }

    BubbleFx.Pal bubblePal(Bubble b) {
        return b.purple ? BubbleFx.Pal.G : basePal(b.world);
    }

    private boolean touchesEnemy(Bubble b) {
        double r = b.radius;
        for (Entity e : b.world.getNearbyEntities(b.location(), r + 1, r + 1, r + 1)) {
            if (!sweep.hittable(e)) continue;
            BoundingBox box = e.getBoundingBox();
            if (BubbleRules.distanceToBox(b.pos.getX(), b.pos.getY(), b.pos.getZ(), box.getMinX(), box.getMinY(),
                    box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ()) <= r) return true;
        }
        return false;
    }

    /** A player's arrow, trident, snowball... flying into it pops it (any player attacking it). */
    private void projectileCheck(Bubble b) {
        double r = b.radius + 0.3;
        for (Entity e : b.world.getNearbyEntities(b.location(), r, r, r)) {
            if (e instanceof Projectile pr && pr.getShooter() instanceof Player shooter
                    && e.getLocation().toVector().distanceSquared(b.pos) <= r * r) {
                pop(b, shooter.getName() + "'s " + e.getType().name().toLowerCase() + " hit it");
                return;
            }
        }
    }

    /** Any player's melee swing that reaches it pops it (her own staff taps are stream bubbles: they feed it). */
    @EventHandler
    public void onSwing(PlayerAnimationEvent event) {
        if (event.getAnimationType() != PlayerAnimationType.ARM_SWING || live.isEmpty()) return;
        Player p = event.getPlayer();
        if (holdsStaff(p)) return;
        Location eye = p.getEyeLocation();
        Vector d = eye.getDirection().normalize();
        for (Bubble b : live) {
            if (b.growing || b.popped || b.world != p.getWorld()) continue;
            if (BubbleRules.segmentHitsSphere(eye.getX(), eye.getY(), eye.getZ(), d.getX(), d.getY(), d.getZ(),
                    s.detonateReach(), b.pos.getX(), b.pos.getY(), b.pos.getZ(), b.radius)) {
                pop(b, p.getName() + " hit it");
                return;
            }
        }
    }

    private boolean holdsStaff(Player p) {
        return items.held(p).map(h -> h.weapon().id().equals(staffId)).orElse(false);
    }

    // ------------------------------------------------------------------ the pop

    /** Pops it now. Stage effects (spread, Barrage) come from the feeding piece. */
    void pop(Bubble b, String why) {
        if (b.popped) return;
        b.popped = true;
        pops++;
        Player owner = Bukkit.getPlayer(b.owner);
        BubbleRules.Stage stage = feeding == null ? BubbleRules.Stage.UNFED : feeding.stage(b);
        plugin.getLogger().info("[big_bubble] pop #" + pops + " (" + why + ", " + stage + ", radius " + round(b.radius) + ")");
        if (stage == BubbleRules.Stage.FULL) {
            feeding.barrage(b, owner);
        } else {
            if (pose != null && owner != null && owner.getWorld() == b.world && owner.getLocation().distanceSquared(b.location()) < 16 * 16) pose.play(owner, "big_brace");
            explode(b, owner);
            if (stage == BubbleRules.Stage.PARTLY_FED) feeding.spread(b);
        }
        if (stage != BubbleRules.Stage.FULL || feeding.barrageChainPops()) chainPop(b, owner);
    }

    /** The huge explosion: enemies in range take damage and get pushed; players in it only get pushed. No blocks. */
    private void explode(Bubble b, Player owner) {
        Location c = b.location();
        double r = s.explosionRadius() + b.radius;
        int hit = 0;
        for (Entity e : b.world.getNearbyEntities(c, r, r, r)) {
            if (e.getLocation().distanceSquared(c) > r * r && !(e instanceof LivingEntity le
                    && le.getEyeLocation().distanceSquared(c) <= r * r)) continue;
            Vector push = e.getLocation().toVector().subtract(b.pos).setY(0);
            push = (push.lengthSquared() < 1e-4 ? new Vector(0, 0, 0) : push.normalize().multiply(s.knockback())).setY(0.35);
            if (sweep.hittable(e)) {
                hurt((LivingEntity) e, owner, s.explosionDamage());
                if (e.isValid()) e.setVelocity(e.getVelocity().add(push));
                hit++;
            } else if (e instanceof Player pl && !pl.hasMetadata("NPC")) {
                pl.setVelocity(pl.getVelocity().add(push.multiply(0.8)));   // caught in the blast: pushed, not hurt
            }
        }
        BubbleFx.Pal pal = bubblePal(b);
        fx.chunks(b.world, b.pos, pal.chunks, 28, b.radius, 7.5, 0.16, 0.42, -9);
        fx.chunks(b.world, b.pos, "foam", 10, b.radius * 0.6, 4.5, 0.11, 0.3, -6);
        b.world.playSound(c, "entity.generic.explode", 0.7f, 1.5f);
        b.world.playSound(c, "block.bubble_column.bubble_pop", 1.2f, 0.6f);
        plugin.getLogger().info("[big_bubble] explosion hit " + hit + " enem" + (hit == 1 ? "y" : "ies"));
    }

    /** Every soaped enemy within chain-pop-range of Narashi (of the bubble when she is away) pops, a few per tick. */
    private void chainPop(Bubble b, Player owner) {
        Location centre = owner != null && owner.getWorld() == b.world ? owner.getLocation() : b.location();
        List<LivingEntity> soaped = soap.soapedWithin(b.world, centre, s.chainRange());
        soaped.sort(java.util.Comparator.comparingDouble(m -> m.getLocation().distanceSquared(b.location())));
        for (LivingEntity m : soaped) {
            chainQueue.add(() -> {
                if (!m.isValid() || m.isDead() || !soap.isSoaped(m)) return;
                double dmg = soap.popDamage(m);
                soap.clear(m);
                Vector at = m.getLocation().add(0, m.getHeight() * 0.55, 0).toVector();
                fx.chunks(m.getWorld(), at, basePal(m.getWorld()).chunks, 12, Math.max(0.3, m.getWidth() * 0.6), 4, 0.11, 0.33, -8);
                fx.chunks(m.getWorld(), at, "foam", 6, 0.3, 3, 0.09, 0.28, -6);
                m.getWorld().playSound(m.getLocation(), "block.bubble_column.bubble_pop", 1f, 0.8f);
                hurt(m, Bukkit.getPlayer(b.owner), dmg);
                chainPops++;
            });
        }
        if (!soaped.isEmpty()) plugin.getLogger().info("[big_bubble] chain pop: " + soaped.size() + " soaped enem"
                + (soaped.size() == 1 ? "y" : "ies") + " within " + (int) s.chainRange() + " blocks");
    }

    /** Damage as her (Slippery, protection plugins and kill credit see her), or plain damage when she is away. */
    void hurt(LivingEntity target, Player owner, double amount) {
        if (owner != null && owner.isOnline()) sweep.damage(target, owner, amount);
        else {
            target.setNoDamageTicks(0);
            target.damage(amount);
        }
    }

    long chainPops() {
        return chainPops;
    }

    /** Clears everything (plugin disable). */
    public void clear() {
        live.forEach(b -> b.orb.remove());
        live.clear();
        if (feeding != null) feeding.clear();
    }

    static double round(double v) {
        return Math.round(v * 100) / 100.0;
    }

    // ------------------------------------------------------------------ feeding (next piece plugs in here)

    /** Feeding + 3 pop stages + Barrage; null until that piece is on. */
    interface Feeding {
        boolean tick(Bubble b, long now);

        boolean heldUp(Bubble b, long now);

        BubbleRules.Stage stage(Bubble b);

        void barrage(Bubble b, Player owner);

        void spread(Bubble b);

        boolean barrageChainPops();

        void clear();
    }

    Feeding feeding;
}
