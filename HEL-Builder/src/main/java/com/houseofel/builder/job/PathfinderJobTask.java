package com.houseofel.builder.job;

import com.houseofel.builder.antigrind.FreshLedger;
import com.houseofel.builder.antigrind.RedundancyTracker;
import com.houseofel.builder.antigrind.TaskFingerprint;
import com.houseofel.builder.gui.BlockTool;
import com.houseofel.builder.gui.TaskType;
import com.houseofel.builder.npc.BuilderNpcService;
import com.houseofel.builder.npc.HelperLevelService;
import com.houseofel.builder.npc.Specialization;
import com.houseofel.builder.npc.TicketAwardResult;
import com.houseofel.builder.pathfinder.HeightProfile;
import com.houseofel.builder.pathfinder.PathLighting;
import com.houseofel.builder.pathfinder.PathStyle;
import com.houseofel.builder.pathfinder.PathWidths;
import com.houseofel.builder.pathfinder.RoadClearing;
import com.houseofel.builder.pathfinder.RoadFootprint;
import com.houseofel.builder.pathfinder.RoadSurface;
import com.houseofel.builder.pathfinder.RoadToil;
import com.houseofel.builder.pathfinder.RouteCodec;
import com.houseofel.builder.pathfinder.RoutePlan;
import com.houseofel.builder.pathfinder.SurfaceScan;
import com.houseofel.builder.pathfinder.TerrainSampler;
import com.houseofel.builder.timing.HelperTempo;
import com.houseofel.builder.toil.TicketKind;
import net.citizensnpcs.api.npc.NPC;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Chest;
import org.bukkit.block.Lidded;
import org.bukkit.block.TileState;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Orientable;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.logging.Logger;

/**
 * Pathfinder Phase 2: builds the road that was staked out in Phase 1 — exactly the plan
 * that was previewed, never re-planned. Three separate passes, each walking the route from
 * start to end (Kyle, 2026-10-09):
 * <ol>
 *   <li><b>Clear</b> — across the full width, everything that isn't ground from just above
 *       the real ground up to {@link SurfaceScan#HEADROOM} above the walkway (or above the
 *       ground, where grading will cut it away). A tree whose trunk stands in the road is
 *       felled to the top; leaves outside the road are left to decay on their own.</li>
 *   <li><b>Grade</b> — cut natural ground down to the walkway and fill up to it with the
 *       style's subgrade (at most {@link #MAX_FILL} blocks; a deeper hole is bridged over by
 *       the fill rather than filled to the bottom).</li>
 *   <li><b>Pave</b> — lay each column as {@link RoadSurface} decides: surface palette, kerb
 *       and accents on the edges, stairs on STEPS, half-step slabs on single rises.</li>
 * </ol>
 * BRIDGE columns are left alone in every pass (Phase 3 builds bridges); the Helper is
 * teleported across them to a verified-safe spot rather than swimming. Lighting is stored
 * only (Phase 4).
 *
 * <p><b>Never breaks a build.</b> Every block the job is about to take is checked with
 * {@link RoadClearing}. Something built (or any container) found in the way pauses the job
 * and the Helper says what and where; "Yep" skips that column for the rest of the job,
 * "Wait" stops.
 *
 * <p><b>Spoil.</b> Removed blocks become what Clearing would get for them —
 * {@code block.getDrops(new ItemStack(BlockTool.bestToolFor(type)))} — carried
 * {@link #CARRY_CAPACITY} at a time (the same load as Clearing and Quarryman) and walked back
 * to the chosen chest, with Quarryman's verified teleport-beside-the-chest fallback when the
 * walk stalls. Only the chests the player chose are used: when they're full the job pauses
 * and asks — it never builds more storage, drops, or deletes anything.
 *
 * <p><b>Toil</b> follows Landscaping's rule (one award per real block change on the
 * Helper's GROUNDWORKER_CLEAR_512 ticket, discounted by the redundancy tracker and the fresh
 * ledger), with {@link RoadToil} making sure no position is credited twice across passes.
 */
public final class PathfinderJobTask implements JobTask {

    private enum Phase { WORKING, HAULING, DEPOSITING, WAITING }

    /** What the Helper is waiting to be told. */
    private enum Wait { CHEST_FULL, BLOCKED, STOP_CHEST_FULL }

    /** Same load as Clearing and Quarryman. */
    static final int CARRY_CAPACITY = 4 * 64;
    /** Deepest fill under the walkway; one-line tunable alongside HeightProfile's cut/fill limit. */
    static final int MAX_FILL = RoadToil.ROWS_BELOW;
    private static final int HEADROOM = SurfaceScan.HEADROOM;
    private static final float PATHFINDING_RANGE = 100.0f;
    private static final int MAX_TOLERATED_FALL = 3;
    /** Close enough to a route block to work every column the road has there. */
    private static final double WORK_REACH = 3.0;
    private static final double CHEST_REACH = 3.0;
    private static final double LABEL_HEIGHT_OFFSET = 2.3;
    private static final double PROGRESS_EPSILON = 0.05;
    private static final int NO_PROGRESS_TICKS = 20 * 3;
    private static final int WALK_TIMEOUT_TICKS = 20 * 30;
    private static final int UNLOAD_HOLD_TICKS = 20 * 2;
    private static final int CHECKPOINT_EVERY = 16;
    private static final int REMIND_TICKS = 20 * 60;
    private static final int RETRY_DEPOSIT_TICKS = 20 * 2;
    private static final BlockFace[] HORIZONTAL_FACES = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};

    /** Hands the player the Surveyor's Rod to pick another chest, and takes it back. */
    public interface ChestPicker {
        void pick(Player player, NPC npc, Predicate<Block> onChest);

        void drop(Player player);
    }

    /**
     * Set once at enable by HELBuilder (RegionSelectionService's chest-pick flow), since a
     * resumed job is built from disk without the GUI services.
     */
    private static volatile ChestPicker chestPicker = new ChestPicker() {
        @Override public void pick(Player player, NPC npc, Predicate<Block> onChest) { }
        @Override public void drop(Player player) { }
    };

    public static void setChestPicker(ChestPicker picker) {
        chestPicker = picker;
    }

    private boolean chestPickOffered;

    private final Plugin plugin;
    private final Logger logger;
    private final JobManager jobManager;
    private final HelperLevelService levelService;
    private final RedundancyTracker redundancyTracker;
    private final FreshLedger freshLedger;
    private final UUID playerId;
    private final NPC npc;
    private final Entity npcEntity;
    private final EntityEquipment equipment;
    private final TextDisplay label;
    private final World world;
    private final PathStyle style;
    private final int width;
    private final PathLighting lighting;
    private final List<RoutePlan.Node> nodes;
    private final RoadFootprint footprint;
    private final RoadSurface surface;
    private final List<RoadFootprint.Cell> cells;
    private final List<Block> chests;
    private final Set<Long> skipped;
    private final RoadToil toil;
    private final Map<Material, Integer> carried = new LinkedHashMap<>();
    private final Set<Long> ticketedChunks = new HashSet<>();
    private final long startedAtMillis = System.currentTimeMillis();

    private int pass;
    private int cursor;
    private long cleared;
    private long filled;
    private long paved;
    private long stairs;
    private long slabs;
    private long deposited;
    private int carriedTotal;

    private Phase phase = Phase.WORKING;
    private Wait waiting;
    private Block blocker;
    private boolean finishAfterDeposit;
    private boolean stopAfterDeposit;
    private boolean paused;
    private BukkitTask task;
    private int ticks;
    private int hesitationTicks;
    private int waitTicks;
    private int unloadTicks;
    private int sinceCheckpoint;
    private int lastWorkedNode = -1;
    private Location walkTarget;
    private int walkTicks;
    private int noProgressTicks;
    private double closestApproachSquared = Double.MAX_VALUE;
    private Material currentTool;

    PathfinderJobTask(Plugin plugin, JobManager jobManager, HelperLevelService levelService,
                      RedundancyTracker redundancyTracker, FreshLedger freshLedger, UUID playerId, NPC npc,
                      Entity npcEntity, EntityEquipment equipment, TextDisplay label, World world,
                      PathStyle style, int width, PathLighting lighting, List<RoutePlan.Node> nodes,
                      List<Block> chests, int pass, int cursor, Set<Long> skipped, String touched) {
        this.plugin = plugin;
        this.logger = plugin.getLogger();
        this.jobManager = jobManager;
        this.levelService = levelService;
        this.redundancyTracker = redundancyTracker;
        this.freshLedger = freshLedger;
        this.playerId = playerId;
        this.npc = npc;
        this.npcEntity = npcEntity;
        this.equipment = equipment;
        this.label = label;
        this.world = world;
        this.style = style;
        this.width = width;
        this.lighting = lighting;
        this.nodes = List.copyOf(nodes);
        this.footprint = RoadFootprint.of(this.nodes, width);
        this.surface = new RoadSurface(style, width, this.nodes, footprint);
        this.cells = footprint.cells();
        this.chests = new ArrayList<>(chests);
        this.pass = pass;
        this.cursor = cursor;
        this.skipped = new HashSet<>(skipped);
        this.toil = RoadToil.decode(touched, cells.size());
        this.currentTool = toolForPass(pass);
    }

    /** Rebuilds a saved road job. Null (deferred) when the Helper isn't spawned yet. */
    static PathfinderJobTask resume(Plugin plugin, JobManager jobManager, HelperLevelService levelService,
                                    RedundancyTracker redundancyTracker, FreshLedger freshLedger,
                                    JobState state, NPC npc) {
        Entity entity = npc.getEntity();
        World world = Bukkit.getWorld(state.worldName);
        PathStyle style = PathStyle.fromAction(state.roadStyle);
        if (entity == null || world == null || style == null || state.roadNodes.isEmpty()) return null;
        List<Block> chests = new ArrayList<>();
        for (String encoded : state.chests) chests.add(JobStorage.decodeBlock(world, encoded));
        Set<Long> skipped = new HashSet<>();
        for (String column : state.roadSkipped) skipped.add(JobStorage.decodeColumn(column));
        PathLighting lighting = PathLighting.fromAction(state.roadLighting);
        int pass = Math.clamp(state.roadPass, 1, 3);
        PathfinderJobTask task = new PathfinderJobTask(plugin, jobManager, levelService, redundancyTracker,
                freshLedger, state.playerId, npc, entity,
                ClearJobTask.equipTool(entity, toolForPass(pass), BuilderNpcService.baseNameOf(npc),
                        TaskType.PATHFIND.toolNoun()),
                ClearJobTask.spawnLabel(entity.getLocation()), world, style, state.roadWidth,
                lighting == null ? PathLighting.OFF : lighting, RouteCodec.decode(state.roadNodes), chests,
                pass, state.roadCursor, skipped, state.roadTouched);
        task.cleared = state.roadCleared;
        task.filled = state.roadFilled;
        task.paved = state.roadPaved;
        task.stairs = state.roadStairs;
        task.slabs = state.roadSlabs;
        task.deposited = state.deposited;
        for (Map.Entry<String, Integer> entry : state.carried.entrySet()) {
            Material material = Material.matchMaterial(entry.getKey());
            if (material != null) task.carry(material, entry.getValue());
        }
        plugin.getLogger().info("Resuming " + BuilderNpcService.baseNameOf(npc) + "'s road: pass " + pass
                + ", column " + state.roadCursor + "/" + task.cells.size());
        return task;
    }

    // --- JobTask ---------------------------------------------------------------------------

    @Override public NPC npc() { return npc; }
    @Override public UUID playerId() { return playerId; }
    @Override public boolean isPaused() { return paused; }

    @Override
    public void start() {
        npc.getNavigator().getDefaultParameters()
                .speedModifier(HelperTempo.walkSpeedFor(levelService.levelOf(npc)))
                .range(PATHFINDING_RANGE)
                .fallDistance(MAX_TOLERATED_FALL)
                .stuckAction(SafeStuckAction.INSTANCE);
        paused = false;
        refreshChunkTickets();
        if (cursor == 0 && pass == 1 && phase == Phase.WORKING) say(passIntro(), NamedTextColor.GREEN);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 0L, 1L);
    }

    @Override
    public void pause() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        npc.getNavigator().cancelNavigation();
        closeLids();
        releaseChunkTickets();
        paused = true;
    }

    @Override
    public void resumeTicking() {
        if (paused) start();
    }

    /**
     * Stop cleanly (chat "Wait", /builder cancel, "&lt;name&gt; stop"): the partial road
     * stays, and whatever the Helper is carrying goes into the chest first — never dropped.
     * If the chest can't take it all, the job stays and asks instead of ending.
     */
    @Override
    public void cancelJob() {
        if (carriedTotal > 0 && !storeCarried()) {
            say("I'll stop — but there's no room left for the " + carriedTotal + " block(s) I'm carrying. "
                    + "Make room in " + chestName() + " (or your inventory) and say \"Yep\", "
                    + "or tap a different chest with the rod.", NamedTextColor.YELLOW);
            ask(Wait.STOP_CHEST_FULL, null);
            offerChestPick();
            return;
        }
        end(BuilderNpcService.baseNameOf(npc) + ": Stopping here — " + summary() + " The road so far stays as it is.",
                NamedTextColor.YELLOW);
    }

    @Override
    public JobState toJobState() {
        JobState state = new JobState();
        state.jobType = JobType.PATHFINDER;
        state.npcId = npc.getId();
        state.playerId = playerId;
        state.worldName = world.getName();
        state.storeInChest = true;
        state.roadNodes = RouteCodec.encode(nodes);
        state.roadStyle = style.name();
        state.roadWidth = width;
        state.roadLighting = lighting.name();
        state.roadPass = pass;
        state.roadCursor = cursor;
        state.roadCleared = cleared;
        state.roadFilled = filled;
        state.roadPaved = paved;
        state.roadStairs = stairs;
        state.roadSlabs = slabs;
        state.deposited = deposited;
        for (long column : skipped) state.roadSkipped.add(JobStorage.encodeColumn(column));
        state.roadTouched = toil.encode();
        for (Block chest : chests) state.chests.add(JobStorage.encodeBlock(chest));
        for (Map.Entry<Material, Integer> entry : carried.entrySet()) state.carried.put(entry.getKey().name(), entry.getValue());
        return state;
    }

    @Override
    public long estimatedRemainingMillis() {
        int percent = percentComplete();
        if (percent <= 0) return Long.MAX_VALUE;
        long elapsed = System.currentTimeMillis() - startedAtMillis;
        return Math.max(0, elapsed * 100 / percent - elapsed);
    }

    // --- Chat answers (routed from "Yep"/"Wait" by the Pathfinder service) ---------------

    public boolean isAsking() {
        return phase == Phase.WAITING;
    }

    /** "Yep": skip the blocked column, or try the chest again. */
    public void answerYes() {
        if (phase != Phase.WAITING) {
            say("I'm on it — say \"Wait\" if you want me to stop.", NamedTextColor.GRAY);
            return;
        }
        switch (waiting) {
            case BLOCKED -> {
                RoadFootprint.Cell cell = cells.get(cursor);
                skipped.add(RoadFootprint.key(cell.x(), cell.z()));
                say("Right, I'll leave that column alone and carry on.", NamedTextColor.GREEN);
                cursor++;
                resumeWork();
            }
            case CHEST_FULL -> {
                if (storeCarried()) {
                    say("That's everything put away — back to the road.", NamedTextColor.GREEN);
                    afterDeposit();
                } else {
                    say(chestFullLine(), NamedTextColor.YELLOW);
                }
            }
            case STOP_CHEST_FULL -> {
                if (storeCarried()) cancelJob();
                else say("Still no room for " + carriedTotal + " block(s).", NamedTextColor.YELLOW);
            }
        }
    }

    /** "Wait": stop the job (cleanly — carried blocks are put away first). */
    public void answerNo() {
        if (phase == Phase.WAITING && waiting == Wait.STOP_CHEST_FULL) {
            say("I can't put these down anywhere yet — make room and say \"Yep\".", NamedTextColor.YELLOW);
            return;
        }
        cancelJob();
    }

    // --- Tick --------------------------------------------------------------------------

    private void tick() {
        if (!npcEntity.isValid()) {
            storeCarried();
            end(BuilderNpcService.baseNameOf(npc) + " disappeared mid-job — the road stopped early. " + summary(),
                    NamedTextColor.RED);
            return;
        }
        ticks++;
        if (ticks % 20 == 0) refreshChunkTickets();
        switch (phase) {
            case WORKING -> {
                if (hesitationTicks > 0) hesitationTicks--;
                else work();
            }
            case HAULING -> haul();
            case DEPOSITING -> deposit();
            case WAITING -> keepWaiting();
        }
        updateLabel();
    }

    private void work() {
        // Skipped and bridge columns cost nothing; get past a run of them in one tick.
        while (cursor < cells.size() && !worthWorking(cells.get(cursor))) cursor++;
        if (cursor >= cells.size()) {
            nextPass();
            return;
        }
        RoadFootprint.Cell cell = cells.get(cursor);
        if (!reached(cell.node())) return;

        Block stuck = switch (pass) {
            case 1 -> clearColumn(cell);
            case 2 -> gradeColumn(cell);
            default -> paveColumn(cell);
        };
        if (stuck != null) {
            blocker = stuck;
            say("There's " + describe(stuck.getType()) + " at (" + stuck.getX() + ", " + stuck.getY() + ", "
                    + stuck.getZ() + ") right in the road — I won't break something someone built. "
                    + "Say \"Yep\" and I'll leave that bit and carry on, or \"Wait\" to stop here.", NamedTextColor.YELLOW);
            logger.info(BuilderNpcService.baseNameOf(npc) + "'s road paused: " + stuck.getType() + " at "
                    + stuck.getX() + "," + stuck.getY() + "," + stuck.getZ() + " (pass " + pass + ")");
            ask(Wait.BLOCKED, stuck);
            return;
        }
        lastWorkedNode = cell.node();
        cursor++;
        if (++sinceCheckpoint >= CHECKPOINT_EVERY) checkpoint();
        if (carriedTotal >= CARRY_CAPACITY) {
            startHauling();
            return;
        }
        if (cursor < cells.size() && cells.get(cursor).node() != cell.node()) {
            hesitationTicks = HelperTempo.hesitationTicksFor(levelService.levelOf(npc));
        }
    }

    private boolean worthWorking(RoadFootprint.Cell cell) {
        return surface.builds(cell) && !skipped.contains(RoadFootprint.key(cell.x(), cell.z()));
    }

    private void nextPass() {
        checkpoint();
        if (pass < 3) {
            pass++;
            cursor = 0;
            lastWorkedNode = -1;
            currentTool = toolForPass(pass);
            if (equipment != null) {
                ClearJobTask.equipTool(npcEntity, currentTool, BuilderNpcService.baseNameOf(npc), TaskType.PATHFIND.toolNoun());
            }
            say(passIntro(), NamedTextColor.GREEN);
            checkpoint();
            return;
        }
        if (carriedTotal > 0) {
            finishAfterDeposit = true;
            startHauling();
            return;
        }
        complete();
    }

    private String passIntro() {
        String name = BuilderNpcService.baseNameOf(npc);
        return switch (pass) {
            case 1 -> name + ": First pass — clearing the way, start to end.";
            case 2 -> name + ": Cleared. Second pass — grading it level.";
            default -> name + ": Graded. Last pass — laying the " + style.label() + ".";
        };
    }

    private static Material toolForPass(int pass) {
        return pass == 1 ? Material.IRON_AXE : Material.IRON_SHOVEL;
    }

    // --- Pass 1: clear -----------------------------------------------------------------

    private Block clearColumn(RoadFootprint.Cell cell) {
        int x = cell.x();
        int z = cell.z();
        int h = surface.height(cell);
        int ground = TerrainSampler.inspectLive(world, x, z).column().groundY();
        int top = Math.max(ground, h) + HEADROOM;
        // Check the whole band first, so nothing is half-cleared when the job has to stop.
        for (int y = top; y > ground; y--) {
            Block block = world.getBlockAt(x, y, z);
            if (decide(block) == RoadClearing.Action.NEVER) return block;
        }
        boolean felled = false;
        for (int y = top; y > ground; y--) {
            Block block = world.getBlockAt(x, y, z);
            if (decide(block) != RoadClearing.Action.REMOVE) continue;
            felled |= RoadClearing.isTrunk(block.getType());
            take(block, cell, h);
            cleared++;
        }
        // A trunk in the road comes down whole; the canopy outside the road decays on its own.
        Block above = world.getBlockAt(x, top + 1, z);
        if (felled || RoadClearing.isTrunk(above.getType())) {
            while (RoadClearing.isTrunk(above.getType()) && decide(above) == RoadClearing.Action.REMOVE) {
                take(above, cell, h);
                cleared++;
                above = above.getRelative(BlockFace.UP);
            }
        }
        return null;
    }

    // --- Pass 2: grade -----------------------------------------------------------------

    private Block gradeColumn(RoadFootprint.Cell cell) {
        int x = cell.x();
        int z = cell.z();
        int h = surface.height(cell);
        int ground = TerrainSampler.inspectLive(world, x, z).column().groundY();
        if (ground > h) {
            for (int y = ground; y > h; y--) {
                Block block = world.getBlockAt(x, y, z);
                if (decide(block) == RoadClearing.Action.NEVER) return block;
            }
            for (int y = ground; y > h; y--) {
                Block block = world.getBlockAt(x, y, z);
                if (decide(block) == RoadClearing.Action.REMOVE) {
                    take(block, cell, h);
                    cleared++;
                }
            }
        } else if (ground < h - 1) {
            // Fill from just under the walkway downward, at most MAX_FILL deep.
            int bottom = Math.max(ground + 1, h - MAX_FILL);
            for (int y = h - 1; y >= bottom; y--) {
                Block block = world.getBlockAt(x, y, z);
                if (decide(block) == RoadClearing.Action.NEVER) return block;
            }
            for (int y = h - 1; y >= bottom; y--) {
                if (fill(world.getBlockAt(x, y, z), cell, h)) filled++;
            }
        }
        return null;
    }

    /** Puts subgrade into an open spot (taking any plant there first). True if it placed. */
    private boolean fill(Block block, RoadFootprint.Cell cell, int h) {
        RoadClearing.Action action = decide(block);
        if (action == RoadClearing.Action.REMOVE && !block.getType().isSolid()) take(block, cell, h);
        else if (action != RoadClearing.Action.SKIP) return false; // already solid ground
        place(block, style.road().subgrade().createBlockData(), cell, h);
        return true;
    }

    // --- Pass 3: pave ------------------------------------------------------------------

    private Block paveColumn(RoadFootprint.Cell cell) {
        RoadSurface.Placement placement = surface.at(cell);
        if (placement == null) return null;
        int x = cell.x();
        int z = cell.z();
        int h = surface.height(cell);
        Block walkway = world.getBlockAt(x, h, z);
        Block step = world.getBlockAt(x, h + 1, z);
        if (decide(walkway) == RoadClearing.Action.NEVER) return walkway;
        if (placement.slabAbove() != null && decide(step) == RoadClearing.Action.NEVER) return step;

        // A loose surface (gravel) needs something under it.
        Block under = world.getBlockAt(x, h - 1, z);
        if (!under.getType().isSolid() && fill(under, cell, h)) filled++;

        BlockData data = walkwayData(placement);
        if (!walkway.getBlockData().matches(data)) {
            if (decide(walkway) == RoadClearing.Action.REMOVE) take(walkway, cell, h);
            place(walkway, data, cell, h);
        }
        paved++;
        if (placement.stairFacing() != null) stairs++;
        if (placement.slabAbove() != null) {
            BlockData slab = placement.slabAbove().createBlockData();
            if (slab instanceof Slab s) s.setType(Slab.Type.BOTTOM);
            if (slab instanceof Waterlogged w) w.setWaterlogged(false);
            if (!step.getBlockData().matches(slab)) {
                if (decide(step) == RoadClearing.Action.REMOVE) take(step, cell, h);
                place(step, slab, cell, h);
            }
            slabs++;
        }
        return null;
    }

    private static BlockData walkwayData(RoadSurface.Placement placement) {
        BlockData data = placement.walkway().createBlockData();
        if (data instanceof Stairs stair && placement.stairFacing() != null) {
            stair.setFacing(placement.stairFacing());
            stair.setHalf(Bisected.Half.BOTTOM);
            stair.setShape(Stairs.Shape.STRAIGHT);
        }
        if (data instanceof Orientable log && placement.beamAxis() != null) log.setAxis(placement.beamAxis());
        if (data instanceof Waterlogged w) w.setWaterlogged(false);
        return data;
    }

    // --- Taking and placing ------------------------------------------------------------

    private RoadClearing.Action decide(Block block) {
        Material type = block.getType();
        boolean persistent = block.getBlockData() instanceof Leaves leaves && leaves.isPersistent();
        boolean blockEntity = block.getState(false) instanceof TileState;
        boolean badlands = type.name().endsWith("TERRACOTTA") && isBadlands(block);
        return RoadClearing.decide(type, persistent, blockEntity, badlands);
    }

    private static boolean isBadlands(Block block) {
        Biome biome = block.getBiome();
        return biome == Biome.BADLANDS || biome == Biome.ERODED_BADLANDS || biome == Biome.WOODED_BADLANDS;
    }

    /** Removes a natural block into the Helper's load: what Clearing would get for it. */
    private void take(Block block, RoadFootprint.Cell cell, int h) {
        Material type = block.getType();
        for (ItemStack drop : block.getDrops(new ItemStack(BlockTool.bestToolFor(type)))) {
            carry(drop.getType(), drop.getAmount());
        }
        world.spawnParticle(Particle.BLOCK, block.getLocation().add(0.5, 0.5, 0.5), 6, 0.25, 0.25, 0.25,
                block.getBlockData());
        awardToil(block, cell, h);
        block.setType(Material.AIR, true);
    }

    /** Places a conjured road block. No physics, so stairs keep their shape and paths stay paths. */
    private void place(Block block, BlockData data, RoadFootprint.Cell cell, int h) {
        awardToil(block, cell, h);
        block.setBlockData(data, false);
        jobManager.placed(npc);
        world.playSound(block.getLocation(), data.getSoundGroup().getPlaceSound(), 0.6f, 1.0f);
        liftHelperOutOf(block);
    }

    private void carry(Material material, int amount) {
        if (amount <= 0 || material.isAir()) return;
        carried.merge(material, amount, Integer::sum);
        carriedTotal += amount;
    }

    /** Never leave the Helper standing inside a block it just placed. */
    private void liftHelperOutOf(Block placed) {
        Location at = npcEntity.getLocation();
        if (at.getBlockX() != placed.getX() || at.getBlockZ() != placed.getZ()) return;
        if (at.getBlockY() != placed.getY() && at.getBlockY() + 1 != placed.getY()) return;
        Location safe = safeStandAt(placed.getX(), placed.getZ(), placed.getY());
        if (safe != null) npc.teleport(safe, PlayerTeleportEvent.TeleportCause.PLUGIN);
    }

    /** Landscaping's rule, with RoadToil keeping it to one award per position across passes. */
    private void awardToil(Block block, RoadFootprint.Cell cell, int h) {
        if (!toil.credit(cursor, block.getY(), h)) return;
        if (levelService.specializationOf(npc) != Specialization.GROUNDWORKER) return;
        int units = creditUnitsFor(block);
        if (units <= 0) return;
        for (TicketAwardResult result : levelService.awardProgress(npc, TicketKind.GROUNDWORKER_CLEAR_512, 512 * 4, units)) {
            for (String line : result.announcementLines()) say(line, NamedTextColor.GREEN);
        }
    }

    private int creditUnitsFor(Block block) {
        long now = System.currentTimeMillis();
        TaskFingerprint fingerprint = new TaskFingerprint(TaskType.PATHFIND, world.getName(),
                block.getX(), block.getY(), block.getZ(), ClearJobTask.canonicalMaterialClass(block));
        RedundancyTracker.CreditTier tier = redundancyTracker.check(npc.getUniqueId(), fingerprint, now);
        if (freshLedger.isFresh(block, now)) return 0;
        return switch (tier) {
            case ZERO -> 0;
            case REDUCED -> 1;
            case FULL -> 4;
        };
    }

    // --- Walking along the route -------------------------------------------------------

    /**
     * True once the Helper is close enough to work route block {@code node}. Walks there
     * otherwise — but hops across a bridge gap, out of water, or past a stalled walk by
     * teleporting to a verified-safe spot instead of swimming or falling.
     */
    private boolean reached(int node) {
        RoutePlan.Node target = nodes.get(node);
        Location at = npcEntity.getLocation();
        double dx = at.getX() - (target.x() + 0.5);
        double dz = at.getZ() - (target.z() + 0.5);
        if (dx * dx + dz * dz <= WORK_REACH * WORK_REACH && Math.abs(at.getY() - (target.walkwayY() + 1)) <= 6) {
            walkTarget = null;
            return true;
        }
        if (crossesGap(node) || npcEntity.isInWater()) {
            if (teleportToNode(node)) return true;
        }
        if (walkTarget == null) {
            walkTarget = standOrCentre(node);
            npc.getNavigator().setTarget(walkTarget);
            walkTicks = 0;
            noProgressTicks = 0;
            closestApproachSquared = Double.MAX_VALUE;
            return false;
        }
        double distSq = at.distanceSquared(walkTarget);
        if (distSq < closestApproachSquared - PROGRESS_EPSILON) {
            closestApproachSquared = distSq;
            noProgressTicks = 0;
        } else {
            noProgressTicks++;
        }
        walkTicks++;
        if (noProgressTicks > NO_PROGRESS_TICKS || walkTicks > WALK_TIMEOUT_TICKS) {
            walkTarget = null;
            // Stalled: go straight there if a safe spot checks out; otherwise work from here.
            teleportToNode(node);
            return true;
        }
        if (walkTicks > 20 && !npc.getNavigator().isNavigating()) npc.getNavigator().setTarget(walkTarget);
        return false;
    }

    /** True when a bridge stretch lies between the last block worked and this one. */
    private boolean crossesGap(int node) {
        int from = lastWorkedNode < 0 ? Math.max(0, node - 1) : lastWorkedNode;
        for (int i = Math.min(from, node) + 1; i < Math.max(from, node); i++) {
            if (nodes.get(i).kind() == HeightProfile.Kind.BRIDGE) return true;
        }
        return false;
    }

    private boolean teleportToNode(int node) {
        RoutePlan.Node target = nodes.get(node);
        Location safe = safeStandAt(target.x(), target.z(), target.walkwayY());
        if (safe == null) return false;
        npc.getNavigator().cancelNavigation();
        npc.teleport(safe, PlayerTeleportEvent.TeleportCause.PLUGIN);
        walkTarget = null;
        return true;
    }

    private Location standOrCentre(int node) {
        RoutePlan.Node target = nodes.get(node);
        Location safe = safeStandAt(target.x(), target.z(), target.walkwayY());
        return safe != null ? safe : new Location(world, target.x() + 0.5, target.walkwayY() + 1, target.z() + 0.5);
    }

    /**
     * A verified standing spot in this column near {@code aroundY}: two blocks of open air
     * for feet and head, something solid underfoot, nothing fluid. Null rather than a guess.
     */
    private Location safeStandAt(int x, int z, int aroundY) {
        for (int i = 0; i <= 12; i++) {
            int y = aroundY + 1 + ((i % 2 == 0) ? i / 2 : -(i + 1) / 2);
            Block feet = world.getBlockAt(x, y, z);
            if (isStandable(feet)) return feet.getLocation().add(0.5, 0, 0.5);
        }
        return null;
    }

    private static boolean isStandable(Block feet) {
        Block head = feet.getRelative(BlockFace.UP);
        Block below = feet.getRelative(BlockFace.DOWN);
        return feet.isPassable() && !feet.isLiquid() && head.isPassable() && !head.isLiquid()
                && below.getType().isSolid();
    }

    // --- Hauling -----------------------------------------------------------------------

    private void startHauling() {
        checkpoint();
        Block chest = primaryChest();
        if (chest == null) {
            ask(Wait.CHEST_FULL, null);
            say("I've lost track of the chest — tap one with the rod for me.", NamedTextColor.YELLOW);
            offerChestPick();
            return;
        }
        walkTarget = chest.getLocation().add(0.5, 0.5, 0.5);
        npc.getNavigator().setTarget(walkTarget);
        walkTicks = 0;
        noProgressTicks = 0;
        closestApproachSquared = Double.MAX_VALUE;
        phase = Phase.HAULING;
    }

    private void haul() {
        Location chest = walkTarget;
        double distSq = npcEntity.getLocation().distanceSquared(chest);
        if (distSq <= CHEST_REACH * CHEST_REACH) {
            beginDeposit();
            return;
        }
        if (distSq < closestApproachSquared - PROGRESS_EPSILON) {
            closestApproachSquared = distSq;
            noProgressTicks = 0;
        } else {
            noProgressTicks++;
        }
        walkTicks++;
        // Quarryman's fallback: a stuck (or swimming) haul puts the Helper beside the chest
        // on a verified spot, or unloads from where it stands — never a blind teleport.
        if (npcEntity.isInWater() || noProgressTicks > NO_PROGRESS_TICKS || walkTicks > WALK_TIMEOUT_TICKS) {
            Location beside = safeSpotBeside(chest.getBlock());
            if (beside != null) {
                npc.getNavigator().cancelNavigation();
                npc.teleport(beside, PlayerTeleportEvent.TeleportCause.PLUGIN);
            } else {
                logger.warning(BuilderNpcService.baseNameOf(npc)
                        + ": no confirmed-safe spot beside the road chest — unloading from here.");
            }
            beginDeposit();
            return;
        }
        if (walkTicks > 20 && !npc.getNavigator().isNavigating()) npc.getNavigator().setTarget(chest);
    }

    private static Location safeSpotBeside(Block chest) {
        for (BlockFace face : HORIZONTAL_FACES) {
            Block candidate = chest.getRelative(face);
            if (isStandable(candidate)) return candidate.getLocation().add(0.5, 0, 0.5);
        }
        Block above = chest.getRelative(BlockFace.UP);
        return isStandable(above) ? above.getLocation().add(0.5, 0, 0.5) : null;
    }

    private void beginDeposit() {
        npc.getNavigator().cancelNavigation();
        Block chest = primaryChest();
        if (chest != null) {
            npc.faceLocation(chest.getLocation().add(0.5, 0.5, 0.5));
            openLid(chest);
            world.playSound(chest.getLocation(), Sound.BLOCK_CHEST_OPEN, 0.7f, 1.0f);
        }
        unloadTicks = UNLOAD_HOLD_TICKS;
        phase = Phase.DEPOSITING;
    }

    private void deposit() {
        if (unloadTicks-- > 0) {
            Block chest = primaryChest();
            if (chest != null && unloadTicks % 10 == 0) {
                world.spawnParticle(Particle.HAPPY_VILLAGER, chest.getLocation().add(0.5, 1.1, 0.5), 3, 0.25, 0.2, 0.25, 0.01);
            }
            return;
        }
        boolean all = storeCarried();
        closeLids();
        if (!all) {
            say(chestFullLine(), NamedTextColor.YELLOW);
            logger.info(BuilderNpcService.baseNameOf(npc) + "'s road paused: chest full, carrying " + carriedTotal);
            ask(Wait.CHEST_FULL, null);
            offerChestPick();
            return;
        }
        afterDeposit();
    }

    private void afterDeposit() {
        checkpoint();
        if (finishAfterDeposit) {
            complete();
            return;
        }
        resumeWork();
    }

    /** Moves what's carried into the chosen chests only. True when nothing is left over. */
    private boolean storeCarried() {
        if (carriedTotal == 0) return true;
        Map<Material, Integer> remaining = new HashMap<>(carried);
        for (int i = chests.size() - 1; i >= 0 && !remaining.isEmpty(); i--) {
            if (chests.get(i).getState() instanceof Chest chest) remaining = addAll(chest.getInventory(), remaining);
        }
        int left = remaining.values().stream().mapToInt(Integer::intValue).sum();
        deposited += carriedTotal - left;
        carried.clear();
        carried.putAll(remaining);
        carriedTotal = left;
        return left == 0;
    }

    private static Map<Material, Integer> addAll(Inventory inventory, Map<Material, Integer> items) {
        Map<Material, Integer> leftover = new HashMap<>();
        for (Map.Entry<Material, Integer> entry : items.entrySet()) {
            int count = entry.getValue();
            while (count > 0) {
                int batch = Math.min(count, entry.getKey().getMaxStackSize());
                Map<Integer, ItemStack> rejected = inventory.addItem(new ItemStack(entry.getKey(), batch));
                int notTaken = rejected.values().stream().mapToInt(ItemStack::getAmount).sum();
                count -= batch - notTaken;
                if (notTaken > 0) {
                    leftover.put(entry.getKey(), count);
                    break;
                }
            }
        }
        return leftover;
    }

    private Block primaryChest() {
        for (int i = chests.size() - 1; i >= 0; i--) {
            Block chest = chests.get(i);
            if (chest.getType() == Material.CHEST || chest.getType() == Material.TRAPPED_CHEST) return chest;
        }
        return null;
    }

    private String chestName() {
        Block chest = primaryChest();
        return chest == null ? "the chest" : "the chest at (" + chest.getX() + ", " + chest.getY() + ", " + chest.getZ() + ")";
    }

    private String chestFullLine() {
        return BuilderNpcService.baseNameOf(npc) + ": " + capitalise(chestName()) + " is full and I'm still holding "
                + carriedTotal + " block(s). Empty it and say \"Yep\", tap a different chest with the rod, "
                + "or say \"Wait\" to stop here.";
    }

    /** Gives the owner the rod to pick another chest; a picked chest is used straight away. */
    private void offerChestPick() {
        Player player = Bukkit.getPlayer(playerId);
        if (player == null) return;
        chestPickOffered = true;
        chestPicker.pick(player, npc, chest -> {
            chestPickOffered = false;
            if (chest.getWorld() != world) {
                player.sendMessage(Component.text("Choose a chest in the same world as the road.", NamedTextColor.RED));
                return false;
            }
            if (footprint.at(chest.getX(), chest.getZ()) != null) {
                player.sendMessage(Component.text("That chest is on the road itself — pick one beside it.", NamedTextColor.RED));
                return false;
            }
            chests.remove(chest);
            chests.add(chest);
            say("Got it, I'll use that chest from now on.", NamedTextColor.GREEN);
            if (phase == Phase.WAITING) answerYes();
            return true;
        });
    }

    private void openLid(Block chest) {
        if (chest.getState() instanceof Lidded lidded) lidded.open();
    }

    private void closeLids() {
        for (Block chest : chests) {
            if (chest.getState() instanceof Lidded lidded && lidded.isOpen()) lidded.close();
        }
    }

    // --- Waiting -----------------------------------------------------------------------

    private void ask(Wait wait, Block stuck) {
        npc.getNavigator().cancelNavigation();
        waiting = wait;
        blocker = stuck;
        waitTicks = 0;
        phase = Phase.WAITING;
        checkpoint();
    }

    private void keepWaiting() {
        waitTicks++;
        // A chest with room again is enough to carry on — no need to say anything.
        if ((waiting == Wait.CHEST_FULL || waiting == Wait.STOP_CHEST_FULL) && waitTicks % RETRY_DEPOSIT_TICKS == 0
                && storeCarried()) {
            if (waiting == Wait.STOP_CHEST_FULL) {
                cancelJob();
                return;
            }
            say("There's room in the chest now — back to the road.", NamedTextColor.GREEN);
            afterDeposit();
            return;
        }
        if (waitTicks % REMIND_TICKS == 0) {
            switch (waiting) {
                case BLOCKED -> say("Still waiting on you about the " + (blocker == null ? "block"
                        : describe(blocker.getType()).replaceFirst("^an? ", "")) + " in the road — \"Yep\" to skip it, "
                        + "\"Wait\" to stop.", NamedTextColor.GRAY);
                case CHEST_FULL -> say(chestFullLine(), NamedTextColor.GRAY);
                case STOP_CHEST_FULL -> say("Still holding " + carriedTotal + " block(s) with nowhere to put them.",
                        NamedTextColor.GRAY);
            }
        }
    }

    private void resumeWork() {
        waiting = null;
        blocker = null;
        walkTarget = null;
        phase = Phase.WORKING;
        takeBackChestPick();
    }

    /** The chest freed up on its own — the rod handed over for a new pick isn't needed any more. */
    private void takeBackChestPick() {
        if (!chestPickOffered) return;
        chestPickOffered = false;
        Player player = Bukkit.getPlayer(playerId);
        if (player != null) chestPicker.drop(player);
    }

    // --- Ending ------------------------------------------------------------------------

    private void complete() {
        long bridgeGaps = countBridgeStretches();
        String message = BuilderNpcService.baseNameOf(npc) + ": The road's done! " + summary()
                + (bridgeGaps > 0 ? " I've left " + bridgeGaps + " gap" + (bridgeGaps == 1 ? "" : "s")
                + " for bridges — those come in the next update." : "");
        end(message, NamedTextColor.GREEN);
    }

    private String summary() {
        boolean done = pass == 3 && cursor >= cells.size();
        String laid = paved + " road block(s) laid, " + stairs + " step(s), " + slabs + " half-step(s)";
        String head = done
                ? "Paved " + Math.round(pavedLength()) + " blocks of " + style.label() + " road, "
                        + PathWidths.label(width) + " wide (" + laid + ")"
                : "So far: " + laid;
        return head + "; cleared " + cleared + " block(s), filled " + filled + ", and put "
                + deposited + " item(s) in the chest.";
    }

    /** Route length over the stretches that aren't bridges. */
    private double pavedLength() {
        double length = 0;
        for (int i = 1; i < nodes.size(); i++) {
            if (nodes.get(i).kind() == HeightProfile.Kind.BRIDGE) continue;
            RoutePlan.Node a = nodes.get(i - 1);
            RoutePlan.Node b = nodes.get(i);
            length += Math.hypot(b.x() - a.x(), b.z() - a.z());
        }
        return length;
    }

    private long countBridgeStretches() {
        long count = 0;
        for (int i = 0; i < nodes.size(); i++) {
            if (nodes.get(i).kind() == HeightProfile.Kind.BRIDGE
                    && (i == 0 || nodes.get(i - 1).kind() != HeightProfile.Kind.BRIDGE)) count++;
        }
        return count;
    }

    private void end(String message, NamedTextColor colour) {
        takeBackChestPick();
        if (task != null) {
            task.cancel();
            task = null;
        }
        npc.getNavigator().cancelNavigation();
        closeLids();
        releaseChunkTickets();
        label.remove();
        if (equipment != null) equipment.setItemInMainHand(null);
        Player player = Bukkit.getPlayer(playerId);
        if (player != null) player.sendMessage(Component.text(message, colour));
        else jobManager.queueOfflineNotification(playerId, message);
        logger.info(message + " [pass=" + pass + ", cursor=" + cursor + "/" + cells.size() + "]");
        jobManager.onJobEnded(npc.getId());
    }

    // --- Bookkeeping -------------------------------------------------------------------

    private void checkpoint() {
        sinceCheckpoint = 0;
        jobManager.checkpoint(this);
    }

    private int percentComplete() {
        if (cells.isEmpty()) return 100;
        long done = (long) (pass - 1) * cells.size() + Math.min(cursor, cells.size());
        return (int) (done * 100 / (3L * cells.size()));
    }

    private void updateLabel() {
        String what = phase == Phase.WAITING ? "Waiting" : switch (pass) {
            case 1 -> "Clearing";
            case 2 -> "Grading";
            default -> "Paving";
        };
        label.text(Component.text(what + " " + percentComplete() + "%", NamedTextColor.YELLOW));
        label.teleport(npcEntity.getLocation().add(0, LABEL_HEIGHT_OFFSET, 0));
    }

    /** Tickets only the chunks being worked right now: the Helper's, the next column's, and the chest's while hauling. */
    private void refreshChunkTickets() {
        Set<Long> desired = new HashSet<>();
        desired.add(chunkKey(npcEntity.getLocation().getBlockX() >> 4, npcEntity.getLocation().getBlockZ() >> 4));
        if (cursor < cells.size()) desired.add(chunkKey(cells.get(cursor).x() >> 4, cells.get(cursor).z() >> 4));
        Block chest = primaryChest();
        if (chest != null && (phase == Phase.HAULING || phase == Phase.DEPOSITING || phase == Phase.WAITING)) {
            desired.add(chunkKey(chest.getX() >> 4, chest.getZ() >> 4));
        }
        for (long key : desired) {
            if (ticketedChunks.add(key)) jobManager.requestChunk(world, (int) (key >> 32), (int) (long) key);
        }
        ticketedChunks.removeIf(key -> {
            if (desired.contains(key)) return false;
            jobManager.releaseChunk(world, (int) (key >> 32), (int) (long) key);
            return true;
        });
    }

    private void releaseChunkTickets() {
        for (long key : ticketedChunks) jobManager.releaseChunk(world, (int) (key >> 32), (int) (long) key);
        ticketedChunks.clear();
    }

    private static long chunkKey(int chunkX, int chunkZ) {
        return ((long) chunkX << 32) ^ (chunkZ & 0xffffffffL);
    }

    private void say(String text, NamedTextColor colour) {
        Player player = Bukkit.getPlayer(playerId);
        if (player == null) return;
        String name = BuilderNpcService.baseNameOf(npc);
        player.sendMessage(text.startsWith(name + ":") || text.startsWith(name + " ")
                ? Component.text(text, colour)
                : Component.text(name + ": ", NamedTextColor.DARK_AQUA).append(Component.text(text, colour)));
    }

    private static String describe(Material type) {
        String name = type.name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
        return ("aeiou".indexOf(name.charAt(0)) >= 0 ? "an " : "a ") + name;
    }

    private static String capitalise(String text) {
        return text.isEmpty() ? text : Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }
}
