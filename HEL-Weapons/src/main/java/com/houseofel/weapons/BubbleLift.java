package com.houseofel.weapons;

import com.houseofel.weapons.engine.BubbleRules;
import com.houseofel.weapons.fx.BubbleFx;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Bubble Lift (crouch + hold). Round 3 (Kyle 2026-12-13 test notes):
 * <ol>
 *   <li><b>Casting</b> (while she keeps crouch + hold, at most max-cast-seconds): a rising bubble column at her feet;
 *       everyone in it rises (Levitation) to the top (height, 12) and hovers there.</li>
 *   <li><b>Rising on</b> (round 4, Kyle: "when I let go before the top I float down"): letting go doesn't stop the
 *       lift; everyone still in it keeps rising until they are all at the top (at most finish-seconds), then:</li>
 *   <li><b>Raft</b> (when she lets go): the column stays hold-seconds (7) with a floor at the top that everyone can
 *       stand, walk, run and jump on, so they can step off onto the ledge they wanted. The floor is invisible barrier
 *       blocks placed ONLY in empty air, written to lift-rafts.yml first (so a crash can never leave them behind:
 *       they are cleared on the next start) and turned back into air at the end.</li>
 *   <li><b>End</b>: the floor goes and everyone on it or still in the column floats down (Slow Falling).</li>
 * </ol>
 * She herself rides up on her own bubble ({@link BubbleRide}, her note 2026-12-22); the column is for the team.
 * One column per player. Riders: players (and narashi-test's stand-ins).
 */
public final class BubbleLift implements BubbleStream.Hooks {
    public record Settings(boolean enabled, double radius, double height, long maxCastMs, long castGraceMs, long holdMs,
                           double raftRadius, int levitationLevel, int slowFallingTicks, long finishMs) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true), c.getDouble("radius", 2.1), c.getDouble("height", 12),
                    Math.round(c.getDouble("max-cast-seconds", 20) * 1000), c.getLong("cast-grace-ms", 400),
                    Math.round(c.getDouble("hold-seconds", 7) * 1000), c.getDouble("raft-radius", 3.5),
                    c.getInt("levitation-level", 4), (int) Math.round(c.getDouble("slow-falling-seconds", 6) * 20),
                    Math.round(c.getDouble("finish-seconds", 5) * 1000));
        }
    }

    final class Column {
        final UUID owner;
        final World world;
        final Location base;
        final long started;
        long castUntil;
        /** 0 while casting; when the raft phase ends. */
        long holdUntil;
        /** 0 while she holds; when she let go (riders keep rising until all are up, then the raft comes). */
        long releasedAt;
        final Set<UUID> riding = new HashSet<>();
        final List<Block> raft = new ArrayList<>();

        Column(UUID owner, Location base, long now, long castMs) {
            this.owner = owner;
            this.world = base.getWorld();
            this.base = base;
            this.started = now;
            this.castUntil = now + castMs;
        }

        boolean casting() {
            return holdUntil == 0;
        }

        boolean rising() {
            return holdUntil == 0 && releasedAt != 0;
        }

        /** Feet height of someone standing on the raft. */
        double top() {
            return base.getY() + Math.floor(s.height());
        }
    }

    private final Plugin plugin;
    private final Settings s;
    private final BubbleFx fx;
    private final File raftFile;
    final Map<UUID, Column> columns = new HashMap<>();
    private long ticks, lifts;
    private com.houseofel.weapons.fx.FlowFx flow;

    private BubbleRide ride;

    void ride(BubbleRide ride) {
        this.ride = ride;
    }

    /** One of a lift's own floor blocks (the ride bubble flies through them). */
    boolean isRaft(Block b) {
        for (Column c : columns.values()) if (c.raft.contains(b)) return true;
        return false;
    }

    @Override
    public boolean lifting(UUID player) {
        return ride != null && ride.lifting(player);
    }

    void flow(com.houseofel.weapons.fx.FlowFx fx) {
        flow = fx;
    }

    public BubbleLift(Plugin plugin, Settings settings, BubbleFx fx) {
        this.plugin = plugin;
        this.s = settings;
        this.fx = fx;
        this.raftFile = new File(plugin.getDataFolder(), "lift-rafts.yml");
        cleanLeftoverRafts();
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    public Settings settings() {
        return s;
    }

    /** Called every tick while she crouches + holds: opens the column, or keeps the cast going. */
    @Override
    public void lift(Player p) {
        if (!s.enabled()) return;
        Column c = columns.get(p.getUniqueId());
        long now = System.currentTimeMillis();
        if (ride != null) ride.held(p.getUniqueId());
        if (c != null) {
            if (c.casting() && c.releasedAt == 0) c.castUntil = now + s.castGraceMs();
            return;
        }
        if (ride != null && ride.riding(p.getUniqueId())) return;   // she is on her bubble already
        c = open(p.getUniqueId(), p.getLocation(), s.castGraceMs());
        if (ride != null) ride.start(p, c.top());
        plugin.getLogger().info("[bubble_lift] " + p.getName() + " raises a Bubble Lift (" + (int) s.height() + " blocks)");
    }

    /** Opens a column; it casts for {@code castMs} unless kept going by {@link #lift}. */
    Column open(UUID owner, Location at, long castMs) {
        ThreatService.record(Bukkit.getPlayer(owner), com.houseofel.weapons.engine.SkillTag.UTILITY, "Bubble Lift");
        Location base = at.getBlock().getLocation().add(0.5, 0, 0.5);
        Column c = new Column(owner, base, System.currentTimeMillis(), castMs);
        columns.put(owner, c);
        lifts++;
        base.getWorld().playSound(base, "block.bubble_column.upwards_inside", 1f, 1f);
        base.getWorld().playSound(base, "block.bubble_column.whirlpool_ambient", 0.6f, 1.4f);
        return c;
    }

    private void tick() {
        if (columns.isEmpty()) return;
        ticks++;
        long now = System.currentTimeMillis();
        for (Iterator<Column> it = columns.values().iterator(); it.hasNext(); ) {
            Column c = it.next();
            try {
                if (c.casting() && c.releasedAt == 0 && (now > c.castUntil || now - c.started > s.maxCastMs())) {
                    c.releasedAt = now;   // she let go: keep lifting until everyone is up
                }
                if (c.rising() && (allUp(c) || now - c.releasedAt > s.finishMs())) startRaft(c, now);
                if (!c.casting() && now > c.holdUntil) {
                    it.remove();
                    end(c);
                    continue;
                }
                if (c.casting()) ride(c);
                else board(c);
                draw(c);
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "[bubble_lift] tick failed; closing it", e);
                it.remove();
                end(c);
            }
        }
    }

    /** Casting: everyone in the column rises to the top and hovers there. */
    private void ride(Column c) {
        double r = s.radius(), h = c.top() - c.base.getY();
        for (Entity e : c.world.getNearbyEntities(c.base.clone().add(0, h / 2, 0), r + 1, h / 2 + 2, r + 1)) {
            if (!(e instanceof LivingEntity le) || !rider(e)) continue;
            Location l = le.getLocation();
            double dy = l.getY() - c.base.getY();
            if (!BubbleRules.inColumn(l.getX() - c.base.getX(), l.getZ() - c.base.getZ(), dy, r, h + 1)) continue;
            c.riding.add(le.getUniqueId());
            if (dy < h) {
                le.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, 6, s.levitationLevel() - 1, true, false, false));
            } else {   // at the top: hover until she lets go
                le.removePotionEffect(PotionEffectType.LEVITATION);
                le.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 10, 0, true, false, false));
                Vector v = le.getVelocity();
                if (v.getY() < 0) le.setVelocity(v.setY(0.03));
                le.setFallDistance(0);
            }
        }
        // anyone who walked out mid-air never drops
        for (Iterator<UUID> ri = c.riding.iterator(); ri.hasNext(); ) {
            if (!(Bukkit.getEntity(ri.next()) instanceof LivingEntity le)) {
                ri.remove();
                continue;
            }
            Location l = le.getLocation();
            if (!BubbleRules.inColumn(l.getX() - c.base.getX(), l.getZ() - c.base.getZ(), l.getY() - c.base.getY(), r, h + 1)) {
                ri.remove();
                if (!le.isOnGround()) {
                    le.removePotionEffect(PotionEffectType.LEVITATION);
                    slowFall(le);
                }
            }
        }
    }

    /**
     * Raft phase (round 5, Kyle 2026-12-13: "players who want to follow should be lifted as well"): anyone who steps
     * into the column later is carried up too, and set onto the raft when they get near it (never pushed into it).
     */
    private void board(Column c) {
        double r = s.radius(), h = c.top() - c.base.getY();
        for (Entity e : c.world.getNearbyEntities(c.base.clone().add(0, h / 2, 0), r + 1, h / 2 + 1, r + 1)) {
            if (!(e instanceof LivingEntity le) || !rider(e)) continue;
            Location l = le.getLocation();
            double dy = l.getY() - c.base.getY();
            if (dy >= h - 0.3 || !BubbleRules.inColumn(l.getX() - c.base.getX(), l.getZ() - c.base.getZ(), dy, r, h)) continue;
            c.riding.add(le.getUniqueId());
            le.setFallDistance(0);
            // head near the raft's underside (it's a block thick): onto it. Found by narashi-test: a fixed threshold let a
            // rider's head hit the floor first and hang under it.
            if (dy + le.getHeight() >= h - 1 - 0.4) {
                le.removePotionEffect(PotionEffectType.LEVITATION);
                l.setY(c.top() + 0.01);
                le.teleport(l);
            } else {
                le.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, 6, s.levitationLevel() - 1, true, false, false));
            }
        }
    }

    /** Every rider still in the column is at the top (nobody left = true). */
    private boolean allUp(Column c) {
        double top = c.top();
        for (UUID id : c.riding) {
            if (Bukkit.getEntity(id) instanceof LivingEntity le && le.getLocation().getY() < top - 0.05) return false;
        }
        return true;
    }

    /** Everyone is up: riders near the top are set on the raft, the raft appears, it holds for hold-seconds. */
    void startRaft(Column c, long now) {
        c.holdUntil = now + s.holdMs();
        double top = c.top();
        for (UUID id : c.riding) {
            if (!(Bukkit.getEntity(id) instanceof LivingEntity le)) continue;
            le.removePotionEffect(PotionEffectType.LEVITATION);
            Location l = le.getLocation();
            if (l.getY() > top - 3 && l.getY() < top) {   // close to the top: onto the raft (never inside it)
                l.setY(top + 0.01);
                le.teleport(l);
            } else if (l.getY() < top) {
                slowFall(le);   // still low down: floats back down
            }
            le.setFallDistance(0);
        }
        int y = (int) Math.floor(top) - 1;
        int cx = c.base.getBlockX(), cz = c.base.getBlockZ(), rr = (int) Math.ceil(s.raftRadius());
        List<Block> want = new ArrayList<>();
        for (int dx = -rr; dx <= rr; dx++) {
            for (int dz = -rr; dz <= rr; dz++) {
                if (dx * dx + dz * dz > s.raftRadius() * s.raftRadius()) continue;
                Block b = c.world.getBlockAt(cx + dx, y, cz + dz);
                if (b.getType().isAir()) want.add(b);   // never replaces anything
            }
        }
        c.raft.addAll(want);
        saveRafts();   // on disk BEFORE the blocks exist
        for (Block b : want) b.setType(Material.BARRIER, false);
        c.world.playSound(c.base.clone().add(0, top - c.base.getY(), 0), "block.bubble_column.bubble_pop", 1f, 0.8f);
        plugin.getLogger().info("[bubble_lift] raft: " + want.size() + " blocks at y " + y + " for " + s.holdMs() / 1000.0 + " s");
    }

    /** The raft goes; everyone up there floats down. */
    private void end(Column c) {
        removeRaft(c);
        double top = c.top(), half = (top - c.base.getY()) / 2;
        for (Entity e : c.world.getNearbyEntities(c.base.clone().add(0, half, 0), s.raftRadius() + 2, half + 3, s.raftRadius() + 2)) {
            if (!(e instanceof LivingEntity le) || !rider(e)) continue;
            if (!le.isOnGround() || le.getLocation().getY() > top - 0.5) {
                le.removePotionEffect(PotionEffectType.LEVITATION);
                slowFall(le);
            }
        }
        for (UUID id : c.riding) {
            if (Bukkit.getEntity(id) instanceof LivingEntity le && !le.isOnGround()) slowFall(le);
        }
        fx.chunks(c.world, c.base.toVector().add(new Vector(0, top - c.base.getY(), 0)), "foam", 16, s.raftRadius(), 2.5, 0.1, 0.35, -4);
        fx.chunks(c.world, c.base.toVector().add(new Vector(0, 0.3, 0)), "foam", 10, s.radius(), 2.5, 0.1, 0.3, -4);
    }

    private void removeRaft(Column c) {
        if (c.raft.isEmpty()) return;
        for (Block b : c.raft) {
            if (b.getType() == Material.BARRIER) b.setType(Material.AIR, false);
        }
        c.raft.clear();
        saveRafts();
    }

    private void draw(Column c) {
        Vector base = c.base.toVector();
        double h = c.top() - c.base.getY();
        if (flow != null && ticks % 4 == 0) {   // light purple lines flowing up its edge and out above (Kyle 2026-12-19)
            double a = ticks * 0.61, r = s.radius() * (0.75 + 0.3 * java.util.concurrent.ThreadLocalRandom.current().nextDouble());
            flow.line(c.base.clone().add(Math.cos(a) * r, 0.1, Math.sin(a) * r), h);
        }
        if (ticks % 3 == 0) {   // small foam bubbles streaming up from its base (Java: real 3D bubbles too, round 3)
            double spd = 4;
            fx.mini(c.world, base.clone().add(new Vector(0, 0.1, 0)), 5, s.radius() * 0.9, spd, 0, h / spd);
            fx.javaRisers(c.world, base.clone().add(new Vector(0, 0.2, 0)), s.radius() * 0.9, h, 5, (int) (h / spd * 20));
        }
        if (ticks % 4 == 0) fx.wind(c.world, base.clone().add(new Vector(0, 0.1, 0)), s.radius() * 0.95, h, 4);
        // steam puffs on Bedrock only (round 5, Kyle: Java's grey smoke "feels dirty")
        if (ticks % 10 == 0) fx.bedrockChunks(c.world, base.clone().add(new Vector(0, 0.4, 0)), "steam", 5, s.radius() * 0.7, 1.2, 0.1, 0.8, 2.5);
        if (!c.casting() && ticks % 3 == 0) {   // the raft: a foam floor at the top
            fx.mini(c.world, base.clone().add(new Vector(0, h + 0.05, 0)), 8, s.raftRadius(), 0.15, 0, 0.6, 0.22);
        }
        if (ticks % 20 == 0) {
            c.world.playSound(c.base, "block.bubble_column.upwards_ambient", 0.5f, 1.2f);
            c.world.playSound(c.base, "entity.breeze.idle_ground", 0.35f, 1.4f);
        }
    }

    /** Players (the team) ride it; test mobs too (narashi-test). */
    private static boolean rider(Entity e) {
        if (e.isInsideVehicle()) return false;   // her ride bubble (or a boat) carries them
        return (e instanceof Player p && !p.hasMetadata("NPC")) || e.getScoreboardTags().contains("hel_narashi_test");
    }

    private void slowFall(LivingEntity le) {
        le.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, s.slowFallingTicks(), 0, true, false, true));
        le.setFallDistance(0);
    }

    // ------------------------------------------------------------------ raft blocks on disk (crash safety)

    private void saveRafts() {
        YamlConfiguration y = new YamlConfiguration();
        List<String> out = new ArrayList<>();
        for (Column c : columns.values()) {
            for (Block b : c.raft) out.add(b.getWorld().getName() + "," + b.getX() + "," + b.getY() + "," + b.getZ());
        }
        y.set("barriers", out);
        try {
            plugin.getDataFolder().mkdirs();
            y.save(raftFile);
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "[bubble_lift] could not save lift-rafts.yml", e);
        }
    }

    /** Barriers a crash left behind (only ones the file lists, and only if they are still barriers) go back to air. */
    private void cleanLeftoverRafts() {
        if (!raftFile.exists()) return;
        int n = 0;
        for (String line : YamlConfiguration.loadConfiguration(raftFile).getStringList("barriers")) {
            String[] p = line.split(",");
            World w = p.length == 4 ? Bukkit.getWorld(p[0]) : null;
            if (w == null) continue;
            try {
                Block b = w.getBlockAt(Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]));
                if (b.getType() == Material.BARRIER) {
                    b.setType(Material.AIR, false);
                    n++;
                }
            } catch (NumberFormatException ignored) {
            }
        }
        raftFile.delete();
        if (n > 0) plugin.getLogger().info("[bubble_lift] cleared " + n + " leftover raft barrier(s)");
    }

    public void clear() {
        for (Column c : columns.values()) {
            for (Block b : c.raft) {
                if (b.getType() == Material.BARRIER) b.setType(Material.AIR, false);
            }
            c.raft.clear();
        }
        columns.clear();
        if (raftFile.exists()) raftFile.delete();
    }
}
