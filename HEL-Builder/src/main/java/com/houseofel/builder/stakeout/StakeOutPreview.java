package com.houseofel.builder.stakeout;

import io.papermc.paper.math.Position;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Shows a planned piece of work in the world before anything is built — the Stake-Out.
 * General on purpose: it takes a list of labelled positions, not a road, so Pathfinder,
 * Terraformer and Land Plan all show their plans the same way. Opened and ticked by
 * {@link StakeOutPreviews}, which also tells it about viewers leaving.
 *
 * <p>Three looks, picked per preview (Pathfinder reads its choice from config):
 * <ul>
 *   <li>{@link Look#MARKER_BLOCKS} — client-side "ghost" blocks on the line, sent with
 *       {@link Player#sendMultiBlockChange}. The world itself never changes, so nothing can
 *       be broken, dropped or left behind by a crash. Re-sent every couple of seconds to
 *       every player near the line, which covers players walking into range and chunks a
 *       client reloads; on close every viewer still online in the world gets the real blocks
 *       back. A viewer who logs out or changes world needs nothing — their client drops the
 *       chunks anyway.</li>
 *   <li>{@link Look#OUTLINE} — particles along the outline stakes (for a road, both edges).</li>
 *   <li>{@link Look#CENTRE_LINE} — particles along the line stakes, bigger and coloured at
 *       STEP and BRIDGE stakes.</li>
 * </ul>
 * Particles are viewer-scoped (only players near the stakes) and capped at
 * {@link #PARTICLES_PER_TICK} per drawing tick across all viewers, nearest stakes first.
 */
public final class StakeOutPreview {

    public enum Look {
        MARKER_BLOCKS, OUTLINE, CENTRE_LINE;

        /** Lenient config read: case-insensitive, "CENTER_LINE" accepted; fallback otherwise. */
        public static Look parse(String raw, Look fallback) {
            if (raw == null) return fallback;
            String key = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
            if (key.equals("CENTER_LINE")) return CENTRE_LINE;
            for (Look look : values()) {
                if (look.name().equals(key)) return look;
            }
            return fallback;
        }
    }

    /** What a stake marks. Each look shows the labels distinctly. */
    public enum Label { LINE, STEP, BRIDGE, POINT }

    /**
     * One staked position. {@code y} is the block the stake marks (for a road, the walkway
     * block); particles float just above it, marker blocks replace it. {@code group} ties
     * stakes to one piece of work (a road's route block) so they can be retired together
     * with {@link #complete} as that piece is built; -1 for none.
     */
    public record Stake(double x, int y, double z, Label label, int group) {
        public Stake(double x, int y, double z, Label label) {
            this(x, y, z, label, -1);
        }

        public int blockX() { return (int) Math.floor(x); }
        public int blockZ() { return (int) Math.floor(z); }
    }

    public static final int PARTICLES_PER_TICK = 200;
    static final int GHOST_RESEND_TICKS = 40;
    static final int PARTICLE_PERIOD_TICKS = 10;
    static final double GHOST_RANGE = 64;
    static final double PARTICLE_RANGE = 40;

    private static final Map<Label, Material> MARKERS = new EnumMap<>(Map.of(
            Label.LINE, Material.LIME_CONCRETE,
            Label.STEP, Material.ORANGE_CONCRETE,
            Label.BRIDGE, Material.LIGHT_BLUE_CONCRETE,
            Label.POINT, Material.MAGENTA_CONCRETE));

    private static final Map<Label, Color> COLOURS = new EnumMap<>(Map.of(
            Label.LINE, Color.fromRGB(120, 255, 90),
            Label.STEP, Color.fromRGB(255, 150, 30),
            Label.BRIDGE, Color.fromRGB(60, 200, 255),
            Label.POINT, Color.fromRGB(255, 70, 220)));

    private final StakeOutPreviews owner;
    private final World world;
    private final List<Stake> line;
    private final List<Stake> outline;
    private final Look look;
    private final long openedTick;
    /** Per viewer, which line stakes currently show as ghosts on their client. */
    private final Map<UUID, Set<Integer>> ghostsShown = new HashMap<>();
    private Map<Label, BlockData> markerData;
    private boolean closed;
    /** Groups already built: their stakes are no longer shown. */
    private final Set<Integer> completed = new HashSet<>();

    StakeOutPreview(StakeOutPreviews owner, World world, List<Stake> line, List<Stake> outline,
                    Look look, long openedTick) {
        this.owner = owner;
        this.world = world;
        this.line = List.copyOf(line);
        this.outline = List.copyOf(outline);
        this.look = look;
        this.openedTick = openedTick;
    }

    public Look look() { return look; }

    public boolean isOpen() { return !closed; }

    /** The marker block each label shows as in {@link Look#MARKER_BLOCKS}. */
    public static Material markerFor(Label label) {
        return MARKERS.get(label);
    }

    public static Color colourFor(Label label) {
        return COLOURS.get(label);
    }

    /** Ends the preview: ghost blocks are replaced with the real blocks for every viewer. */
    public void close() {
        if (closed) return;
        closed = true;
        if (look == Look.MARKER_BLOCKS) restoreAll();
        ghostsShown.clear();
        owner.closed(this);
    }

    /**
     * The work behind this group is built — stop showing its stakes, and give anyone who
     * can see its ghost blocks the real block now in their place (Kyle, 2026-10-09: ghosts
     * stay up while a job runs and disappear as the road replaces them).
     */
    public void complete(int group) {
        if (closed || !completed.add(group)) return;
        if (look != Look.MARKER_BLOCKS) return;
        for (Map.Entry<UUID, Set<Integer>> entry : ghostsShown.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            Map<Position, BlockData> real = new HashMap<>();
            entry.getValue().removeIf(i -> {
                Stake stake = line.get(i);
                if (stake.group() != group) return false;
                if (player != null && player.getWorld() == world && world.isChunkLoaded(stake.blockX() >> 4, stake.blockZ() >> 4)) {
                    real.put(Position.block(stake.blockX(), stake.y(), stake.blockZ()),
                            world.getBlockData(stake.blockX(), stake.y(), stake.blockZ()));
                }
                return true;
            });
            if (player != null && !real.isEmpty()) player.sendMultiBlockChange(real);
        }
    }

    boolean isCompleted(Stake stake) {
        return stake.group() >= 0 && completed.contains(stake.group());
    }

    void tick(long tick) {
        if (closed) return;
        long age = tick - openedTick;
        switch (look) {
            case MARKER_BLOCKS -> {
                if (age % GHOST_RESEND_TICKS == 0) sendGhosts();
            }
            case OUTLINE -> {
                if (age % PARTICLE_PERIOD_TICKS == 0) drawParticles(outline);
            }
            case CENTRE_LINE -> {
                if (age % PARTICLE_PERIOD_TICKS == 0) drawParticles(line);
            }
        }
    }

    /** The viewer's client already dropped our ghosts (logged out / changed world). */
    void forget(UUID viewer) {
        ghostsShown.remove(viewer);
    }

    // --- MARKER_BLOCKS ------------------------------------------------------------------

    private void sendGhosts() {
        if (markerData == null) {
            markerData = new EnumMap<>(Label.class);
            for (Label label : Label.values()) markerData.put(label, markerFor(label).createBlockData());
        }
        for (Player player : world.getPlayers()) {
            Map<Position, BlockData> changes = new HashMap<>();
            Set<Integer> shown = null;
            double px = player.getLocation().getX();
            double pz = player.getLocation().getZ();
            for (int i = 0; i < line.size(); i++) {
                Stake stake = line.get(i);
                if (isCompleted(stake) || !within(stake, px, pz, GHOST_RANGE)) continue;
                if (shown == null) shown = ghostsShown.computeIfAbsent(player.getUniqueId(), id -> new HashSet<>());
                shown.add(i);
                changes.put(Position.block(stake.blockX(), stake.y(), stake.blockZ()), markerData.get(stake.label()));
            }
            if (!changes.isEmpty()) player.sendMultiBlockChange(changes);
        }
    }

    private void restoreAll() {
        for (Map.Entry<UUID, Set<Integer>> entry : ghostsShown.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null || !player.isOnline() || player.getWorld() != world) continue;
            Map<Position, BlockData> real = new HashMap<>();
            for (int i : entry.getValue()) {
                Stake stake = line.get(i);
                int x = stake.blockX();
                int z = stake.blockZ();
                // Never load a chunk just to restore it — an unloaded chunk is resent fresh anyway.
                if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
                real.put(Position.block(x, stake.y(), z), world.getBlockData(x, stake.y(), z));
            }
            if (!real.isEmpty()) player.sendMultiBlockChange(real);
        }
    }

    // --- Particles ----------------------------------------------------------------------

    private void drawParticles(List<Stake> all) {
        List<Stake> stakes = completed.isEmpty() ? all : all.stream().filter(s -> !isCompleted(s)).toList();
        List<Player> viewers = new ArrayList<>();
        for (Player player : world.getPlayers()) {
            double px = player.getLocation().getX();
            double pz = player.getLocation().getZ();
            for (Stake stake : stakes) {
                if (within(stake, px, pz, PARTICLE_RANGE)) {
                    viewers.add(player);
                    break;
                }
            }
        }
        if (viewers.isEmpty()) return;
        int budget = PARTICLES_PER_TICK / viewers.size();
        for (Player viewer : viewers) {
            for (Stake stake : nearest(stakes, viewer, budget)) spawn(viewer, stake);
        }
    }

    private void spawn(Player viewer, Stake stake) {
        double y = stake.y() + 1.15;
        if (stake.label() == Label.POINT) {
            viewer.spawnParticle(Particle.END_ROD, stake.x(), y + 0.4, stake.z(), 1, 0, 0.3, 0, 0);
            return;
        }
        float size = look == Look.CENTRE_LINE && stake.label() != Label.LINE ? 1.8f : 1.0f;
        viewer.spawnParticle(Particle.DUST, stake.x(), y, stake.z(), 1, 0, 0, 0, 0,
                new Particle.DustOptions(colourFor(stake.label()), size));
    }

    /** Up to {@code limit} stakes within range of the viewer, nearest first. */
    static List<Stake> nearest(List<Stake> stakes, Player viewer, int limit) {
        double px = viewer.getLocation().getX();
        double pz = viewer.getLocation().getZ();
        return nearest(stakes, px, pz, PARTICLE_RANGE, limit);
    }

    static List<Stake> nearest(List<Stake> stakes, double px, double pz, double range, int limit) {
        List<Stake> inRange = new ArrayList<>();
        for (Stake stake : stakes) {
            if (within(stake, px, pz, range)) inRange.add(stake);
        }
        if (inRange.size() > limit) {
            inRange.sort((a, b) -> Double.compare(distanceSq(a, px, pz), distanceSq(b, px, pz)));
            return inRange.subList(0, limit);
        }
        return inRange;
    }

    private static boolean within(Stake stake, double px, double pz, double range) {
        return distanceSq(stake, px, pz) <= range * range;
    }

    private static double distanceSq(Stake stake, double px, double pz) {
        double dx = stake.x() - px;
        double dz = stake.z() - pz;
        return dx * dx + dz * dz;
    }
}
