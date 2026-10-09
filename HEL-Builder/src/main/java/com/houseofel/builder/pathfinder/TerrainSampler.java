package com.houseofel.builder.pathfinder;

import com.houseofel.builder.job.JobManager;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.HeightMap;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Reads the terrain a route needs into plain {@link TerrainColumn}s, without stalling the
 * server, so {@link RoutePlanner} can run on an async thread.
 *
 * <p><b>Why time-sliced main-thread sampling, not async {@code ChunkSnapshot}s.</b>
 * Chunk <em>loading</em> is async either way: every chunk comes in through
 * {@link World#getChunkAtAsync(int, int)}, a bounded number at a time, so generation and
 * disk reads happen on Paper's worker threads. The choice is only how each loaded chunk is
 * read:
 * <ul>
 *   <li>A {@code ChunkSnapshot} copies every section of the chunk. A 1,000-block route's
 *       corridor is ~400 chunks, so that is tens of MB of copies to read a few blocks per
 *       column — and snapshots don't carry the {@code MOTION_BLOCKING_NO_LEAVES} heightmap,
 *       so the "trees aren't ground" surface would have to be re-derived by hand.</li>
 *   <li>Reading on the main thread uses the real heightmap directly and touches only what
 *       {@link SurfaceScan} needs — about ten block reads per column, ~2,500 per chunk.
 *       That work is sliced: each tick samples whole chunks until
 *       {@link #BUDGET_NANOS} (3 ms of the 50 ms tick) is spent, then stops until the next
 *       tick. A 400-chunk route takes a few seconds of wall time and never more than 3 ms
 *       of any one tick, so TPS stays flat however long the route is.</li>
 * </ul>
 * The compact result (three numbers per column, a few MB for the longest route) is handed
 * to the planner thread once sampling is done and never touched again on the main thread.
 *
 * <p><b>Chunk tickets.</b> Each chunk holds a plugin ticket from the moment it finishes
 * loading until it has been sampled (usually the same or the next tick), and no longer —
 * nothing needs the chunk once its columns are copied. Tickets go through
 * {@link JobManager}'s shared ref-count, because Paper keys tickets by (chunk, plugin) and
 * a running job may hold the same chunk. {@link #cancel()} releases everything still held,
 * and a load that completes after cancelling never takes one.
 */
public final class TerrainSampler {

    /** Main-thread time spent sampling per tick. */
    static final long BUDGET_NANOS = 3_000_000L;
    /** Chunk loads requested at once; the rest wait their turn. */
    static final int MAX_IN_FLIGHT = 12;
    /** Give up if no chunk arrives for this long (a stuck generator, a dead disk). */
    static final long STALL_TIMEOUT_MILLIS = 60_000L;

    /** Which columns may be used at all — the world border and HEL-Core's rect border. */
    @FunctionalInterface
    public interface Bounds {
        boolean inside(int x, int z);
    }

    /** Sampling finished: chunk key → 256 columns (index z*16 + x), null entries outside the bounds. */
    public record Sampled(Map<Long, TerrainColumn[]> chunks) implements TerrainView {
        @Override
        public TerrainColumn column(int x, int z) {
            TerrainColumn[] columns = chunks.get(RouteGeometry.chunkKey(x >> 4, z >> 4));
            return columns == null ? null : columns[(z & 15) * 16 + (x & 15)];
        }
    }

    private final Plugin plugin;
    private final JobManager jobManager;
    private final World world;
    private final Bounds bounds;
    private final ArrayDeque<Long> toLoad;
    private final ArrayDeque<Long> loaded = new ArrayDeque<>();
    private final Set<Long> ticketed = new HashSet<>();
    private final Map<Long, TerrainColumn[]> result = new HashMap<>();
    private final int total;
    private final Consumer<Integer> progress;
    private final Consumer<Sampled> done;
    private final Consumer<String> failed;
    private int inFlight;
    private long lastArrival;
    private BukkitTask task;
    private boolean cancelled;

    public TerrainSampler(Plugin plugin, JobManager jobManager, World world, Set<Long> chunks, Bounds bounds,
                          Consumer<Integer> progress, Consumer<Sampled> done, Consumer<String> failed) {
        this.plugin = plugin;
        this.jobManager = jobManager;
        this.world = world;
        this.bounds = bounds;
        this.toLoad = new ArrayDeque<>(chunks);
        this.total = chunks.size();
        this.progress = progress;
        this.done = done;
        this.failed = failed;
    }

    public int total() { return total; }

    public void start() {
        lastArrival = System.currentTimeMillis();
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 0L, 1L);
    }

    /** Stops sampling and releases every chunk ticket this sampler still holds. */
    public void cancel() {
        if (cancelled) return;
        cancelled = true;
        if (task != null) task.cancel();
        for (long key : ticketed) {
            jobManager.releaseChunk(world, RouteGeometry.chunkX(key), RouteGeometry.chunkZ(key));
        }
        ticketed.clear();
        loaded.clear();
        toLoad.clear();
    }

    private void tick() {
        if (cancelled) return;
        while (inFlight < MAX_IN_FLIGHT && !toLoad.isEmpty()) request(toLoad.poll());

        long deadline = System.nanoTime() + BUDGET_NANOS;
        while (!loaded.isEmpty() && System.nanoTime() < deadline) sample(loaded.poll());

        if (result.size() == total) {
            task.cancel();
            done.accept(new Sampled(Map.copyOf(result)));
            return;
        }
        progress.accept(result.size());
        if (System.currentTimeMillis() - lastArrival > STALL_TIMEOUT_MILLIS) {
            cancel();
            failed.accept("The ground out there isn't loading — I gave up after a minute.");
        }
    }

    private void request(long key) {
        inFlight++;
        int cx = RouteGeometry.chunkX(key);
        int cz = RouteGeometry.chunkZ(key);
        world.getChunkAtAsync(cx, cz).whenComplete((chunk, error) -> {
            // Paper completes these on the main thread; hop there anyway if it ever doesn't.
            Runnable arrive = () -> arrived(key, chunk, error);
            if (Bukkit.isPrimaryThread()) arrive.run();
            else Bukkit.getScheduler().runTask(plugin, arrive);
        });
    }

    private void arrived(long key, Chunk chunk, Throwable error) {
        inFlight--;
        lastArrival = System.currentTimeMillis();
        if (cancelled) return;
        if (error != null || chunk == null) {
            plugin.getLogger().warning("Pathfinder: chunk " + RouteGeometry.chunkX(key) + ","
                    + RouteGeometry.chunkZ(key) + " failed to load" + (error == null ? "" : ": " + error));
            result.put(key, new TerrainColumn[256]); // unknown columns: the planner routes round them
            return;
        }
        jobManager.requestChunk(world, chunk.getX(), chunk.getZ());
        ticketed.add(key);
        loaded.add(key);
    }

    private void sample(long key) {
        int cx = RouteGeometry.chunkX(key);
        int cz = RouteGeometry.chunkZ(key);
        Chunk chunk = world.getChunkAt(cx, cz); // already loaded and ticketed
        Map<Integer, List<Integer>> blockEntities = new HashMap<>();
        for (BlockState state : chunk.getTileEntities(false)) {
            int column = (state.getZ() & 15) * 16 + (state.getX() & 15);
            blockEntities.computeIfAbsent(column, c -> new ArrayList<>()).add(state.getY());
        }

        TerrainColumn[] columns = new TerrainColumn[256];
        int minY = world.getMinHeight();
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int x = (cx << 4) + lx;
                int z = (cz << 4) + lz;
                if (!bounds.inside(x, z)) continue;
                int top = world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
                List<Integer> entities = blockEntities.getOrDefault(lz * 16 + lx, List.of());
                columns[lz * 16 + lx] = SurfaceScan.scan(new LiveColumn(world, x, z), top, minY, entities::contains);
            }
        }
        result.put(key, columns);
        jobManager.releaseChunk(world, cx, cz);
        ticketed.remove(key);
    }

    /** Something that stops a road being built at a marked point, for the refusal message. */
    public record PointBlocker(int x, int y, int z, Material type) {}

    /**
     * Checks a marked point on the spot: the same scan the planner uses, over every column a
     * road of this half-width would cover there, nearest the point first. Main thread only;
     * the point is next to the player so its chunks are loaded, and any that aren't are
     * skipped rather than loaded. Null when the road fits.
     */
    public static PointBlocker blockerNear(World world, int x, int z, int halfWidth) {
        Set<Long> blockEntities = new HashSet<>();
        Set<Long> chunksRead = new HashSet<>();
        List<int[]> offsets = new ArrayList<>();
        for (int dx = -halfWidth; dx <= halfWidth; dx++) {
            for (int dz = -halfWidth; dz <= halfWidth; dz++) offsets.add(new int[]{dx, dz});
        }
        offsets.sort((a, b) -> Integer.compare(Math.abs(a[0]) + Math.abs(a[1]), Math.abs(b[0]) + Math.abs(b[1])));
        int minY = world.getMinHeight();
        for (int[] offset : offsets) {
            int cx = x + offset[0];
            int cz = z + offset[1];
            if (!world.isChunkLoaded(cx >> 4, cz >> 4)) continue;
            if (chunksRead.add(RouteGeometry.chunkKey(cx >> 4, cz >> 4))) {
                for (BlockState state : world.getChunkAt(cx >> 4, cz >> 4).getTileEntities(false)) {
                    blockEntities.add(blockKey(state.getX(), state.getY(), state.getZ()));
                }
            }
            int top = world.getHighestBlockYAt(cx, cz, HeightMap.MOTION_BLOCKING_NO_LEAVES);
            SurfaceScan.Inspection inspection = SurfaceScan.inspect(new LiveColumn(world, cx, cz), top, minY,
                    y -> blockEntities.contains(blockKey(cx, y, cz)));
            if (inspection.blocker() != null) {
                return new PointBlocker(cx, inspection.blockerY(), cz, inspection.blocker());
            }
        }
        return null;
    }

    private static long blockKey(int x, int y, int z) {
        return RouteCodec.blockKey(x, y, z);
    }

    /**
     * The planner's scan of one live column, for the road job at build time: where the
     * real ground is now (trees and plants excluded). Main thread; the column's chunk must
     * be loaded (the job tickets the chunk it works in).
     */
    public static SurfaceScan.Inspection inspectLive(World world, int x, int z) {
        Set<Integer> entityYs = new HashSet<>();
        for (BlockState state : world.getChunkAt(x >> 4, z >> 4).getTileEntities(false)) {
            if (state.getX() == x && state.getZ() == z) entityYs.add(state.getY());
        }
        int top = world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        return SurfaceScan.inspect(new LiveColumn(world, x, z), top, world.getMinHeight(), entityYs::contains);
    }

    /** {@link SurfaceScan.ColumnAccess} over the live world; never loads a neighbouring chunk. */
    private static final class LiveColumn implements SurfaceScan.ColumnAccess {
        private final World world;
        private final int x;
        private final int z;

        LiveColumn(World world, int x, int z) {
            this.world = world;
            this.x = x;
            this.z = z;
        }

        @Override
        public Material type(int y) {
            return world.getType(x, y, z);
        }

        @Override
        public boolean persistentLeaves(int y) {
            return world.getBlockData(x, y, z) instanceof Leaves leaves && leaves.isPersistent();
        }

        @Override
        public boolean naturalLeavesNear(int y) {
            for (int dy = 0; dy <= 2; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        int nx = x + dx;
                        int nz = z + dz;
                        if (!world.isChunkLoaded(nx >> 4, nz >> 4)) continue;
                        BlockData data = world.getBlockData(nx, y + dy, nz);
                        if (data instanceof Leaves leaves && !leaves.isPersistent()) return true;
                    }
                }
            }
            return false;
        }

        @Override
        public boolean inBadlands(int y) {
            Biome biome = world.getBiome(x, y, z);
            return biome == Biome.BADLANDS || biome == Biome.ERODED_BADLANDS || biome == Biome.WOODED_BADLANDS;
        }
    }
}
