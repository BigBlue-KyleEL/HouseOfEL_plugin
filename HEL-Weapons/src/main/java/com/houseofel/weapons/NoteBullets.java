package com.houseofel.weapons;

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
 * recoil, which lifts him, pushes him back and lets him fly: {@link LeekFlight}. Server-simulated
 * like Narashi's stream (no entity per note). Left click = one note; holding right click (not sneaking) keeps firing.
 * A note that reaches Narashi's Big Bubble feeds it instead of hitting anything (Synergies: Notes x Big Bubble).
 * Numbers 39-flavoured (kit): 39 blocks a second, 39 blocks range.
 */
public final class NoteBullets {
    public record Settings(long minGapMs, double speed, double range, double damage, double hitRadius, int maxLive) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getLong("min-gap-ms", 130), c.getDouble("speed", 1.95), c.getDouble("range", 39),
                    c.getDouble("damage", 1.0), c.getDouble("hit-radius", 0.3), c.getInt("max-live", 39));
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
        List<com.houseofel.weapons.fx.ScytheFx.Drawn> drawn = List.of();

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
    private final NoteLook look;
    private final DuckyLeek leek;
    private final LeekFlight flight;
    private final java.util.function.Supplier<BubbleFeeding> narashi;
    private final List<Note> live = new ArrayList<>();
    private final Map<UUID, Long> lastShot = new HashMap<>();
    private final List<Listener> listeners = new ArrayList<>();
    private long shots, hits, fed;

    public NoteBullets(Plugin plugin, Settings settings, Sweep sweep, NoteLook look, DuckyLeek leek, LeekFlight flight,
                       java.util.function.Supplier<BubbleFeeding> narashi) {
        this.plugin = plugin;
        this.s = settings;
        this.sweep = sweep;
        this.look = look;
        this.leek = leek;
        this.flight = flight;
        this.narashi = narashi;
        leek.on(DuckyLeek.LEEK, "swing", (p, sneaking) -> {
            if (sneaking && !flight.holdsOn.test(p)) behind(p);       // on Hadal's chain crouching means holding on
            else fire(p, false);
        });
        leek.on(DuckyLeek.LEEK, "use", (p, sneaking) -> {
            if (!sneaking) fire(p, true);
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

    void fire(Player p, boolean held) {
        if (tooSoon(p)) return;
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        Location from = eye.clone().add(0, -0.2, 0);
        Note note = born(p, from, dir);
        int push = flight.shot(p, dir);
        land(note, look.shot(p, from, held, push == LeekFlight.LIFTED, push == LeekFlight.PUSHED));
    }

    /** How high the leek lies at his hip. */
    private static final double HIP = 0.85;

    /** Sneak + left click: the same note, out of the leek's other end, away from where he looks. So it pushes him there. */
    void behind(Player p) {
        if (tooSoon(p)) return;
        Location from = p.getLocation().add(0, HIP, 0);
        Vector dir = p.getEyeLocation().getDirection().normalize().multiply(-1);
        Note note = born(p, from, dir);
        boolean ground = p.isOnGround();
        flight.shot(p, dir, true);
        land(note, look.behind(p, from, dir, ground));
    }

    private boolean tooSoon(Player p) {
        long now = System.currentTimeMillis();
        Long last = lastShot.get(p.getUniqueId());
        if (last != null && now - last < s.minGapMs()) return true;
        lastShot.put(p.getUniqueId(), now);
        return false;
    }

    /** @return the note on its way, null = there are too many already */
    private Note born(Player p, Location from, Vector dir) {
        Note note = null;
        if (live.size() < s.maxLive() * 4) {
            live.add(note = new Note(p.getUniqueId(), p.getWorld(), from.toVector().add(dir.clone().multiply(0.6)), dir));
            shots++;
        }
        // round 2 (Kyle 2026-12-14): "a random spread of pitches in her range" (Miku), not a tune
        float pitch = com.houseofel.weapons.engine.DuckyRules.mikuPitch(java.util.concurrent.ThreadLocalRandom.current().nextInt(1 << 20));
        p.getWorld().playSound(p.getEyeLocation(), "block.note_block.pling", 0.5f, pitch);
        p.getWorld().playSound(p.getEyeLocation(), "block.note_block.bell", 0.12f, pitch);
        return note;
    }

    private static void land(Note note, List<com.houseofel.weapons.fx.ScytheFx.Drawn> drawn) {
        if (note != null) note.drawn = drawn;
        else drawn.forEach(com.houseofel.weapons.fx.ScytheFx.Drawn::end);
    }

    private void tick() {
        if (live.isEmpty()) return;
        for (Iterator<Note> it = live.iterator(); it.hasNext(); ) {
            Note n = it.next();
            Player p = Bukkit.getPlayer(n.shooter);
            if (p != null && step(n, p)) continue;
            it.remove();
            n.drawn.forEach(com.houseofel.weapons.fx.ScytheFx.Drawn::end);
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
            look.hit(p, n.world, at, n.dir, hit);
            return false;
        }
        n.pos = n.pos.clone().add(n.dir.clone().multiply(len));
        n.travelled += len;
        return true;
    }

    /** Holding right click in Leek Mode keeps firing (hold-to-use item); not with the button he still holds from before a Return. */
    void holdTick() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.isHandRaised() && !p.isSneaking() && !leek.gripped(p)) leek.leek(p).filter(h -> h.isForm(DuckyLeek.LEEK)).ifPresent(h -> fire(p, true));
        }
    }

    long fed() {
        return fed;
    }
}
