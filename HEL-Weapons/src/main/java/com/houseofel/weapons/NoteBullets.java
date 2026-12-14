package com.houseofel.weapons;

import com.houseofel.weapons.fx.DuckyFx;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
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

/**
 * ducky's Leek Mode attack, <b>Musical Note Bullets</b> (kit 2026-10-11): rapid-fire notes, chip damage, and the
 * jetpack / recoil: firing straight down lifts him, firing at a wall close in front pushes him back. Server-simulated
 * like Narashi's stream (no entity per note). Left click = one note; holding right click (not sneaking) keeps firing.
 * A note that reaches Narashi's Big Bubble feeds it instead of hitting anything (Synergies: Notes x Big Bubble).
 * Numbers 39-flavoured (kit): 39 blocks a second, 39 blocks range.
 */
public final class NoteBullets {
    public record Settings(long minGapMs, double speed, double range, double damage, double hitRadius, double jetpackPitch,
                           double lift, double maxLiftVy, double wallRange, double push, int maxLive) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getLong("min-gap-ms", 130), c.getDouble("speed", 1.95), c.getDouble("range", 39),
                    c.getDouble("damage", 1.0), c.getDouble("hit-radius", 0.3), c.getDouble("jetpack.min-pitch", 60),
                    c.getDouble("jetpack.lift", 0.39), c.getDouble("jetpack.max-vertical-speed", 0.78),
                    c.getDouble("recoil.wall-range", 3.9), c.getDouble("recoil.push", 0.39), c.getInt("max-live", 39));
        }
    }

    /** What else wants to know about notes (Concert, Encore). */
    public interface Listener {
        default void hitMob(Player p, LivingEntity mob) {
        }

        default void miss(Player p) {
        }

        /** @return true = it handled the block (the note just ends there). */
        default boolean hitBlock(Player p, Block b) {
            return false;
        }
    }

    private static final class Note {
        final UUID shooter;
        final World world;
        Vector pos;
        final Vector dir;
        double travelled;

        Note(UUID shooter, World world, Vector pos, Vector dir) {
            this.shooter = shooter;
            this.world = world;
            this.pos = pos;
            this.dir = dir;
        }
    }

    private final Plugin plugin;
    private final Settings s;
    private final Sweep sweep;
    private final DuckyFx fx;
    private final DuckyLeek leek;
    private final java.util.function.Supplier<BubbleFeeding> narashi;
    private final List<Note> live = new ArrayList<>();
    private final Map<UUID, Long> lastShot = new HashMap<>();
    private final List<Listener> listeners = new ArrayList<>();
    private long shots, hits, fed;

    public NoteBullets(Plugin plugin, Settings settings, Sweep sweep, DuckyFx fx, DuckyLeek leek,
                       java.util.function.Supplier<BubbleFeeding> narashi) {
        this.plugin = plugin;
        this.s = settings;
        this.sweep = sweep;
        this.fx = fx;
        this.leek = leek;
        this.narashi = narashi;
        leek.on(DuckyLeek.LEEK, "swing", (p, sneaking) -> fire(p));
        leek.on(DuckyLeek.LEEK, "use", (p, sneaking) -> {
            if (!sneaking) fire(p);
        });
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::holdTick, 1L, 1L);
    }

    public Settings settings() {
        return s;
    }

    public void listen(Listener l) {
        listeners.add(l);
    }

    void fire(Player p) {
        long now = System.currentTimeMillis();
        Long last = lastShot.get(p.getUniqueId());
        if (last != null && now - last < s.minGapMs()) return;
        lastShot.put(p.getUniqueId(), now);
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        if (live.size() < s.maxLive() * 4) {
            live.add(new Note(p.getUniqueId(), p.getWorld(), eye.toVector().add(dir.clone().multiply(0.6)).add(new Vector(0, -0.2, 0)), dir));
            shots++;
        }
        // round 2 (Kyle 2026-12-14): "a random spread of pitches in her range" (Miku), not a tune
        float pitch = com.houseofel.weapons.engine.DuckyRules.mikuPitch(java.util.concurrent.ThreadLocalRandom.current().nextInt(1 << 20));
        p.getWorld().playSound(eye, "block.note_block.pling", 0.5f, pitch);
        p.getWorld().playSound(eye, "block.note_block.bell", 0.12f, pitch);
        recoil(p, dir);
    }

    /** Jetpack (firing down) / recoil (firing at a close wall). */
    private void recoil(Player p, Vector dir) {
        if (p.getLocation().getPitch() >= s.jetpackPitch()) {
            Vector v = p.getVelocity();
            v.setY(Math.min(s.maxLiftVy(), Math.max(v.getY(), 0) + s.lift()));
            p.setVelocity(v);
            p.setFallDistance(0);
            return;
        }
        RayTraceResult wall = p.getWorld().rayTraceBlocks(p.getEyeLocation(), dir, s.wallRange(), FluidCollisionMode.NEVER, true);
        if (wall != null) p.setVelocity(p.getVelocity().add(dir.clone().setY(0).multiply(-s.push())));
    }

    private void tick() {
        if (live.isEmpty()) return;
        for (Iterator<Note> it = live.iterator(); it.hasNext(); ) {
            Note n = it.next();
            Player p = Bukkit.getPlayer(n.shooter);
            if (p == null || !step(n, p)) it.remove();
        }
    }

    private boolean step(Note n, Player p) {
        double len = Math.min(s.speed(), s.range() - n.travelled);
        if (len <= 0) {
            listeners.forEach(l -> l.miss(p));
            return false;
        }
        BubbleFeeding feeding = narashi.get();
        if (feeding != null && feeding.feedFromNotes(n.shooter, n.world, n.pos, n.dir, len, 1.0)) {
            fed++;
            return false;   // fed Narashi's Big Bubble (never detonates it)
        }
        RayTraceResult hit = n.world.rayTrace(n.pos.toLocation(n.world), n.dir, len, FluidCollisionMode.NEVER, true,
                s.hitRadius(), e -> !e.getUniqueId().equals(n.shooter) && sweep.hittable(e));
        if (hit != null) {
            Vector at = hit.getHitPosition();
            if (hit.getHitEntity() instanceof LivingEntity mob) {
                sweep.damage(mob, p, s.damage());
                hits++;
                listeners.forEach(l -> l.hitMob(p, mob));
            } else {
                Block b = hit.getHitBlock();
                boolean handled = false;
                for (Listener l : listeners) handled |= b != null && l.hitBlock(p, b);
                if (!handled) listeners.forEach(l -> l.miss(p));
            }
            fx.chunks(n.world, at, 4, 0.1, 2, 0.06, 0.25, -5);
            return false;
        }
        Vector next = n.pos.clone().add(n.dir.clone().multiply(len));
        fx.note(n.world, next, n.dir, s.speed(), 0.22, 0.075);
        n.pos = next;
        n.travelled += len;
        return true;
    }

    /** Holding right click in Leek Mode keeps firing (hold-to-use item). */
    void holdTick() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.isHandRaised() && !p.isSneaking()) leek.leek(p).filter(h -> h.isForm(DuckyLeek.LEEK)).ifPresent(h -> fire(p));
        }
    }

    long fed() {
        return fed;
    }
}
