package com.houseofel.weapons;

import com.houseofel.weapons.engine.SkillDefinition;
import com.houseofel.weapons.engine.SkillTag;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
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
 * entities. Visuals are PLACEHOLDER vanilla dust particles in the sunset colours; the crisp pixel bubbles come with
 * the Effects stage. A bubble hitting an ally player just pops for now (Bubble Shield builds on that later).
 */
public final class BubbleStream implements org.bukkit.event.Listener {
    public static final SkillDefinition DEFINITION = new SkillDefinition("bubble_stream", "Bubble Stream", java.util.Set.of(SkillTag.DAMAGE));

    /** Sunset band colours (Style Guide, Narashi): amber, coral, pink, violet. */
    private static final Color[] SUNSET = {Color.fromRGB(0xF2A33A), Color.fromRGB(0xEE6A4D), Color.fromRGB(0xE0508F), Color.fromRGB(0x9A4CC8)};
    private static final Color FOAM = Color.fromRGB(0xF4EEF8);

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

        Bubble(UUID shooter, World world, Vector pos, Vector dir, LivingEntity target) {
            this.shooter = shooter;
            this.world = world;
            this.pos = pos;
            this.dir = dir;
            this.target = target;
        }
    }

    private final Plugin plugin;
    private final Settings s;
    private final Sweep sweep;
    private final List<Bubble> live = new ArrayList<>();
    private final Map<UUID, Integer> livePerPlayer = new HashMap<>();
    private final Map<UUID, Long> lastTap = new HashMap<>();
    /** (shooter, target) -> when that target last took this shooter's stream damage. */
    private final Map<String, Long> lastDamage = new HashMap<>();
    /** Soaped mobs -> soap expiry (ms). Read by Big Bubble's chain pop later. */
    private final Map<UUID, Long> soaped = new HashMap<>();
    private long taps, hits, ticks;

    private final WeaponItems items;
    private final String weaponId;

    public BubbleStream(Plugin plugin, ConfigurationSection section, Sweep sweep, WeaponItems items, String weaponId) {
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
        tap(p, System.currentTimeMillis());
    }

    private int traced;

    /** One burst, unless the fire-rate cap says it is too soon. */
    public void tap(Player p, long now) {
        Long last = lastTap.get(p.getUniqueId());
        if (last != null && now - last < s.minTapMs()) return;   // fire-rate cap
        lastTap.put(p.getUniqueId(), now);
        int n = s.minBubbles() + ThreadLocalRandom.current().nextInt(Math.max(1, s.maxBubbles() - s.minBubbles() + 1));
        LivingEntity target = assistTarget(p);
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
        live.add(new Bubble(id, p.getWorld(), start, dir, target));
        livePerPlayer.merge(id, 1, Integer::sum);
        if (sound) p.getWorld().playSound(eye, "block.bubble_column.upwards_inside", 0.5f, 1.8f);
    }

    /** The enemy closest to her aim inside the assist cone (touch aim help), or null. */
    private LivingEntity assistTarget(Player p) {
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
                livePerPlayer.computeIfPresent(b.shooter, (k, v) -> v <= 1 ? null : v - 1);
            }
        }
        ticks++;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.isHandRaised() && staff(p).isPresent()) input(p, "hold");   // held down: keep firing (rate-capped)
            if (ticks % 20 == 0) staff(p).ifPresent(h -> {
                if (!h.stack().hasData(io.papermc.paper.datacomponent.DataComponentTypes.USE_EFFECTS)) items.refresh(h);
            });
        }
        if (ticks % 10 == 0) {   // twice a second: foam on soaped mobs, forget old entries
            soaped.entrySet().removeIf(e -> e.getValue() < now);
            lastDamage.entrySet().removeIf(e -> now - e.getValue() > 10_000);
            for (UUID id : soaped.keySet()) {
                if (Bukkit.getEntity(id) instanceof LivingEntity le && le.isValid()) {
                    Location c = le.getLocation().add(0, le.getHeight() * 0.6, 0);
                    dust(c, FOAM, 0.7f, 3, le.getWidth() * 0.35);
                }
            }
        }
    }

    /** Moves one bubble one tick. @return false when it popped or ran out of range. */
    private boolean step(Bubble b, Player shooter, long now) {
        if (b.target != null && b.target.isValid() && !b.target.isDead()) {
            Vector to = b.target.getLocation().add(0, b.target.getHeight() / 2, 0).toVector().subtract(b.pos);
            if (to.lengthSquared() > 1e-4) {
                b.dir = b.dir.clone().multiply(1 - s.assistTurn()).add(to.normalize().multiply(s.assistTurn())).normalize();
            }
        }
        double len = Math.min(s.speed(), s.range() - b.travelled);
        if (len <= 0) {
            pop(b.world, b.pos, false);
            return false;
        }
        Location from = b.pos.toLocation(b.world);
        RayTraceResult hit = b.world.rayTrace(from, b.dir, len, FluidCollisionMode.NEVER, true, s.hitRadius(),
                e -> e.getUniqueId() != b.shooter && (sweep.hittable(e) || isAllyPlayer(e)));
        if (hit != null) {
            Vector at = hit.getHitPosition();
            if (hit.getHitEntity() instanceof LivingEntity le && sweep.hittable(le)) {
                hitMob(shooter, le, now);
            }
            // blocks and ally players: the bubble just pops (Bubble Shield on allies comes later)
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

    private static boolean isAllyPlayer(Entity e) {
        return e instanceof Player p && !p.hasMetadata("NPC") && !p.isDead();
    }

    private void hitMob(Player shooter, LivingEntity mob, long now) {
        String key = shooter.getUniqueId() + ":" + mob.getUniqueId();
        Long last = lastDamage.get(key);
        if (last == null || now - last >= s.targetHitMs()) {
            if (sweep.damage(mob, shooter, s.damage())) {
                lastDamage.put(key, now);
                hits++;
            }
        }
        if (mob.isValid() && !mob.isDead()) {
            boolean fresh = !soaped.containsKey(mob.getUniqueId());
            soaped.put(mob.getUniqueId(), now + s.soapMs());
            if (fresh) mob.getWorld().playSound(mob.getLocation(), "block.honey_block.slide", 0.6f, 1.6f);
        }
    }

    /** True while {@code e} carries Narashi's soap (for Big Bubble's chain pop). */
    public boolean isSoaped(Entity e) {
        Long until = soaped.get(e.getUniqueId());
        return until != null && until > System.currentTimeMillis();
    }

    // ------------------------------------------------------------- placeholder visuals (vanilla dust, both platforms)

    private void trail(Bubble b, Vector next) {
        Color c = SUNSET[(b.age / 2) % SUNSET.length];
        Location at = next.toLocation(b.world);
        b.world.spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, new Particle.DustOptions(c, s.particleSize()), true);
        // a second, paler dot half a step back so fast bubbles read as one line
        Location mid = b.pos.clone().add(next).multiply(0.5).toLocation(b.world);
        b.world.spawnParticle(Particle.DUST, mid, 1, 0, 0, 0, 0, new Particle.DustOptions(FOAM, s.particleSize() * 0.6f), true);
    }

    private void pop(World w, Vector at, boolean loud) {
        Location l = at.toLocation(w);
        for (Color c : SUNSET) dust(l, c, s.particleSize() * 0.8f, 2, 0.18);
        if (loud) w.playSound(l, "block.bubble_column.bubble_pop", 0.7f, 1.3f + ThreadLocalRandom.current().nextFloat() * 0.4f);
    }

    private void dust(Location l, Color c, float size, int count, double spread) {
        l.getWorld().spawnParticle(Particle.DUST, l, count, spread, spread, spread, 0, new Particle.DustOptions(c, size), true);
    }

    public void forget(UUID player) {
        lastTap.remove(player);
    }
}
