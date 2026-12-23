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
import com.houseofel.builder.pathfinder.DeckLayout;
import com.houseofel.builder.pathfinder.HeightProfile;
import com.houseofel.builder.pathfinder.PathLighting;
import com.houseofel.builder.pathfinder.PathStyle;
import com.houseofel.builder.pathfinder.PassOrder;
import com.houseofel.builder.pathfinder.PathWidths;
import com.houseofel.builder.pathfinder.RoadClearing;
import com.houseofel.builder.pathfinder.RoadFootprint;
import com.houseofel.builder.pathfinder.RoadMaterials;
import com.houseofel.builder.pathfinder.RoadMaterials.Part;
import com.houseofel.builder.pathfinder.RoadSurface;
import com.houseofel.builder.pathfinder.RoadToil;
import com.houseofel.builder.pathfinder.RouteCodec;
import com.houseofel.builder.pathfinder.RoutePlan;
import com.houseofel.builder.pathfinder.SurfaceScan;
import com.houseofel.builder.pathfinder.TerrainColumn;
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
import org.bukkit.block.DoubleChest;
import org.bukkit.block.Lidded;
import org.bukkit.block.TileState;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.MultipleFacing;
import org.bukkit.block.data.Orientable;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.block.data.type.Fence;
import org.bukkit.block.data.type.Ladder;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.block.data.type.Wall;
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
 * that was previewed, never re-planned. Three separate passes (Kyle, 2026-10-09), turning
 * round at each end so the Helper never trails back to the start ({@link PassOrder}):
 * <ol>
 *   <li><b>Clear</b>, start → end — across the full width, everything that isn't ground from just above
 *       the real ground up to {@link SurfaceScan#HEADROOM} above the walkway (or above the
 *       ground, where grading will cut it away). A tree whose trunk stands in the road is
 *       felled to the top; leaves outside the road are left to decay on their own.</li>
 *   <li><b>Grade</b> (with decks and pillars), end → start — cut natural ground down to the walkway and fill up to it with the
 *       style's subgrade (at most {@link #MAX_FILL} blocks; a deeper hole is bridged over by
 *       the fill rather than filled to the bottom).</li>
 *   <li><b>Pave</b> (with railings), start → end — lay each column as {@link RoadSurface} decides: surface palette, kerb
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
    private enum Wait { CHEST_FULL, BLOCKED, STOP_CHEST_FULL, MATERIALS }

    /** A part of the road ran out mid-column: the column is redone once more arrives (every step is idempotent). */
    private static final class OutOfMaterial extends RuntimeException {
        final Part part;

        OutOfMaterial(Part part) {
            super(null, null, false, false);
            this.part = part;
        }
    }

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
    /** Working a bridge block with nowhere to stand on it: from footing this close is fine. */
    private static final double REMOTE_REACH = 12.0;
    /** How far along the route to look for footing (shore or finished deck). */
    private static final int FOOTING_SEARCH = 64;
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

    /** Where running jobs show their ghost markers, and in which look — set once at enable. */
    private static volatile com.houseofel.builder.stakeout.StakeOutPreviews ghostPreviews;
    private static volatile java.util.function.Supplier<com.houseofel.builder.stakeout.StakeOutPreview.Look> ghostLook;

    public static void setGhosts(com.houseofel.builder.stakeout.StakeOutPreviews previews,
                                 java.util.function.Supplier<com.houseofel.builder.stakeout.StakeOutPreview.Look> look) {
        ghostPreviews = previews;
        ghostLook = look;
    }

    /** The staked route, kept up while the road is built; each block's marker goes once it's laid. */
    private com.houseofel.builder.stakeout.StakeOutPreview ghosts;

    private boolean chestPickOffered;

    private final Plugin plugin;
    private final Logger logger;
    private final JobManager jobManager;
    private final HelperLevelService levelService;
    private final RedundancyTracker redundancyTracker;
    private final FreshLedger freshLedger;
    private final UUID playerId;
    private final NPC npc;
    /** Re-assigned when Citizens swaps the entity out mid-job — see {@link HelperBinding}. */
    private Entity npcEntity;
    private EntityEquipment equipment;
    /** Created on the first tick (the job is fully built by then). */
    private HelperBinding binding;
    private final TextDisplay label;
    private final World world;
    private final PathStyle style;
    private final int width;
    private final PathLighting lighting;
    private final List<RoutePlan.Node> nodes;
    private final RoadFootprint footprint;
    private final RoadSurface surface;
    private final DeckLayout deck;
    /** Loaded from a Phase 2 save (see {@link #inTheWay}). */
    private final boolean legacySave;
    private final List<DeckLayout.Work> cells;
    private final List<Block> chests;
    private final Set<Long> skipped;
    private final RoadToil toil;
    /** Saves from before real materials (layout &lt; 6) keep conjuring, so a running road isn't stranded. */
    private final boolean conjured;
    private final Map<Part, java.util.Set<Material>> accepted;
    /** What the road needs per part (worked out once, at the first start) and what it has used. */
    private final java.util.EnumMap<Part, Integer> needed = new java.util.EnumMap<>(Part.class);
    private final java.util.EnumMap<Part, Integer> used = new java.util.EnumMap<>(Part.class);
    private Part shortage;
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
    private long pillarBlocks;
    private long railings;
    private long ladderRungs;
    private long walls;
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
                      List<Block> chests, int pass, int cursor, Set<Long> skipped, String touched, int layout) {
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
        // Column-by-column heights from save layout 4 on; an older save keeps the heights it was built with.
        this.footprint = RoadFootprint.of(this.nodes, width, layout >= PassOrder.LAYOUT_COLUMNS
                && (!style.raised() || layout >= PassOrder.LAYOUT_POLISH));
        this.surface = new RoadSurface(style, width, this.nodes, footprint);
        this.deck = new DeckLayout(style, width, this.nodes, footprint);
        this.cells = deck.work();
        this.chests = new ArrayList<>(chests);
        this.pass = pass;
        this.skipped = new HashSet<>(skipped);
        this.legacySave = layout <= PassOrder.LAYOUT_PHASE2;
        this.conjured = layout < PassOrder.LAYOUT_MATERIALS;
        this.accepted = RoadMaterials.accepted(style);
        // A Phase 2 save (road columns only) re-runs the current pass from its starting end
        // so this pass's bridge work isn't skipped; so does a Phase 3 save made mid-pass-2,
        // whose forward cursor doesn't fit a backwards pass (see PassOrder#resumeStep).
        // Finished columns cost nothing (already cleared / graded / identical blocks are left
        // alone) and their Toil memory carries over.
        this.cursor = PassOrder.resumeStep(layout, pass, cursor, cells.size());
        this.toil = layout > PassOrder.LAYOUT_PHASE2
                ? RoadToil.decode(touched, cells.size())
                : RoadToil.decode(touched, footprint.cells().size()).remap(phase2Mapping(), cells.size());
        this.currentTool = toolForPass(pass);
    }

    /** Save-file layout written by this build; see {@link PassOrder}. */
    static final int LAYOUT = PassOrder.LAYOUT;

    /** Work-list index of the column the cursor is on (pass 2 walks the list backwards). */
    private int at() {
        return PassOrder.index(pass, cursor, cells.size());
    }

    /** Index in the Phase 3 work list of each Phase 2 road column. */
    private int[] phase2Mapping() {
        int[] mapping = new int[footprint.cells().size()];
        Map<Long, Integer> workIndex = new HashMap<>();
        for (int i = 0; i < cells.size(); i++) {
            DeckLayout.Work w = cells.get(i);
            if (w.kind() != DeckLayout.Kind.RAIL) workIndex.put(RoadFootprint.key(w.x(), w.z()), i);
        }
        for (int i = 0; i < mapping.length; i++) {
            RoadFootprint.Cell cell = footprint.cells().get(i);
            mapping[i] = workIndex.get(RoadFootprint.key(cell.x(), cell.z()));
        }
        return mapping;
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
                pass, state.roadCursor, skipped, state.roadTouched, state.roadLayout);
        task.cleared = state.roadCleared;
        task.filled = state.roadFilled;
        task.paved = state.roadPaved;
        task.stairs = state.roadStairs;
        task.slabs = state.roadSlabs;
        task.pillarBlocks = state.roadPillars;
        task.railings = state.roadRailings;
        task.ladderRungs = state.roadLadders;
        task.walls = state.roadWalls;
        for (Map.Entry<String, Integer> e : state.roadNeeds.entrySet()) task.needed.put(Part.valueOf(e.getKey()), e.getValue());
        for (Map.Entry<String, Integer> e : state.roadUsed.entrySet()) task.used.put(Part.valueOf(e.getKey()), e.getValue());
        task.deposited = state.deposited;
        for (Map.Entry<String, Integer> entry : state.carried.entrySet()) {
            Material material = Material.matchMaterial(entry.getKey());
            if (material != null) task.carry(material, entry.getValue());
        }
        String note = "";
        if (state.roadLayout <= PassOrder.LAYOUT_PHASE2) {
            note = " (Phase 2 save — restarting this pass to add the bridge work)";
        } else if (state.roadLayout < LAYOUT && PassOrder.backwards(pass)) {
            note = " (saved before pass 2 ran backwards — restarting it from the end)";
        }
        plugin.getLogger().info("Resuming " + BuilderNpcService.baseNameOf(npc) + "'s road: pass " + pass
                + (PassOrder.backwards(pass) ? " (end → start)" : " (start → end)")
                + ", step " + task.cursor + "/" + task.cells.size() + note);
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
        if (!conjured && needed.isEmpty()) workOutNeeds();
        showGhosts();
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
        state.roadPillars = pillarBlocks;
        state.roadRailings = railings;
        state.roadLadders = ladderRungs;
        state.roadWalls = walls;
        for (Map.Entry<Part, Integer> e : needed.entrySet()) state.roadNeeds.put(e.getKey().name(), e.getValue());
        for (Map.Entry<Part, Integer> e : used.entrySet()) state.roadUsed.put(e.getKey().name(), e.getValue());
        state.deposited = deposited;
        for (long column : skipped) state.roadSkipped.add(JobStorage.encodeColumn(column));
        state.roadTouched = toil.encode();
        state.roadLayout = LAYOUT;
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
                DeckLayout.Work cell = cells.get(at());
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
            case MATERIALS -> {
                if (available(shortage) > 0) {
                    say("Got it — back to the road.", NamedTextColor.GREEN);
                    resumeWork();
                } else {
                    say(shortageLine(), NamedTextColor.YELLOW);
                }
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
        if (binding == null) {
            binding = new HelperBinding(npc, npcEntity, jobManager, logger);
        }
        switch (binding.check()) {
            case OK -> { }
            case REBOUND -> {
                npcEntity = binding.entity();
                equipment = binding.moveTool(equipment);
            }
            case WAITING -> {
                return;
            }
            case LOST -> {
                jobManager.parkMissingHelper(this);
                return;
            }
            case DIED -> {
                storeCarried();
                end(BuilderNpcService.baseNameOf(npc) + " disappeared mid-job — the road stopped early. " + summary(),
                        NamedTextColor.RED);
                return;
            }
        }
        ticks++;
        if (ticks % 20 == 0) refreshChunkTickets();
        // Celebrating a level: no work, no walking, and no counter below runs.
        if (jobManager.held(npc)) {
            updateLabel();
            return;
        }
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
        // Skipped columns cost nothing; get past a run of them in one tick.
        while (cursor < cells.size() && !worthWorking(cells.get(at()))) cursor++;
        if (cursor >= cells.size()) {
            nextPass();
            return;
        }
        DeckLayout.Work cell = cells.get(at());
        if (!reached(cell.node())) return;
        jobManager.working(npc);

        Block stuck;
        try {
            stuck = switch (pass) {
                case 1 -> clearColumn(cell);
                case 2 -> gradeColumn(cell);
                default -> paveColumn(cell);
            };
        } catch (OutOfMaterial out) {
            askForMaterial(out.part);
            return;
        }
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
        if (ghosts != null && laidNow(cell)) ghosts.complete(cell.node());
        cursor++;
        if (++sinceCheckpoint >= CHECKPOINT_EVERY) checkpoint();
        if (carriedTotal >= CARRY_CAPACITY) {
            startHauling();
            return;
        }
        if (cursor < cells.size() && cells.get(at()).node() != cell.node()) {
            hesitationTicks = HelperTempo.hesitationTicksFor(levelService.levelOf(npc));
        }
    }

    // --- Ghost markers -----------------------------------------------------------------

    /**
     * Puts the staked route back up (Kyle, 2026-10-09: keep the ghosts while the job runs,
     * each disappearing once the road replaces it). Markers sit at the walkway the job is
     * building to — the deck on bridges and the boardwalk — so a cut column's marker shows
     * once grading reaches it. On a resume, blocks already laid stay retired — decks from the
     * far end back, since pass 2 runs backwards.
     */
    private void showGhosts() {
        if (ghosts != null || ghostPreviews == null) return;
        java.util.function.IntUnaryOperator y = deck::deckY;
        ghosts = ghostPreviews.open(world, com.houseofel.builder.pathfinder.RouteStakes.line(nodes, y),
                com.houseofel.builder.pathfinder.RouteStakes.outline(nodes, width, y), ghostLook.get());
        for (int node : PassOrder.laidNodes(nodes, cells, pass, cursor)) ghosts.complete(node);
    }

    private void closeGhosts() {
        if (ghosts != null) ghosts.close();
        ghosts = null;
    }

    private boolean laidNow(DeckLayout.Work cell) {
        return PassOrder.isCentre(nodes, cell) && pass == PassOrder.layingPass(cell);
    }

    private boolean worthWorking(DeckLayout.Work cell) {
        return !skipped.contains(RoadFootprint.key(cell.x(), cell.z()));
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
        boolean decks = deck.bridgeCount() > 0 || style.raised();
        return switch (pass) {
            case 1 -> name + ": First pass — clearing the way, start to end.";
            case 2 -> name + ": Cleared. Second pass — grading it level" + (decks ? " and putting the decks in" : "")
                    + ", working back towards the start.";
            default -> name + ": Graded. Last pass — laying the " + style.label() + (decks ? " and the railings" : "")
                    + ", start to end again.";
        };
    }

    private static Material toolForPass(int pass) {
        return pass == 1 ? Material.IRON_AXE : Material.IRON_SHOVEL;
    }

    /** The plan's walkway at a column — the reference height RoadToil's rows are counted from. */
    private int walkway(DeckLayout.Work cell) {
        RoadFootprint.Cell column = cell.kind() == DeckLayout.Kind.RAIL ? null : footprint.at(cell.x(), cell.z());
        return column != null ? column.walkwayY() : nodes.get(cell.node()).walkwayY();
    }

    private RoadFootprint.Cell road(DeckLayout.Work cell) {
        return footprint.at(cell.x(), cell.z());
    }

    // --- Pass 1: clear -----------------------------------------------------------------

    /**
     * Road columns: from just above the real ground to HEADROOM above the walkway (or the
     * ground, where grading will cut it). The Boardwalk's raised deck counts as its walkway.
     * Bridge decks and rail columns: from deck level up — the water and drop below stay.
     */
    private Block clearColumn(DeckLayout.Work cell) {
        int x = cell.x();
        int z = cell.z();
        int deckY = deck.deckAt(cell.x(), cell.z());
        int bottom;
        int top;
        if (cell.kind() == DeckLayout.Kind.RAIL || deck.isBridge(cell.node())) {
            bottom = deckY;
            top = deckY + HEADROOM;
        } else {
            int ground = TerrainSampler.inspectLive(world, x, z).column().groundY();
            bottom = ground + 1;
            top = Math.max(ground, walkway(cell) + deck.raise()) + HEADROOM;
        }
        // A ladder's column is climbed all the way to the top of the cliff.
        int[] face = ladderFace(cell);
        if (face != null) top = Math.max(top, deck.deckAt(face[0], face[1]) + HEADROOM);
        return clearBand(cell, x, z, bottom, top);
    }

    private Block clearBand(DeckLayout.Work cell, int x, int z, int bottom, int top) {
        int h = walkway(cell);
        // Check the whole band first, so nothing is half-cleared when the job has to stop.
        for (int y = top; y >= bottom; y--) {
            Block block = world.getBlockAt(x, y, z);
            if (decide(block) == RoadClearing.Action.NEVER) return block;
        }
        boolean felled = false;
        for (int y = top; y >= bottom; y--) {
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

    // --- Pass 2: grade, plus decks and their substructure ------------------------------

    private Block gradeColumn(DeckLayout.Work cell) {
        Block stuck = switch (cell.kind()) {
            case ROAD -> grade(cell, walkway(cell), walkway(cell) - 1);
            case DECK -> deck.isBridge(cell.node()) ? buildBridgeDeck(cell) : buildBoardwalkDeck(cell);
            case RAIL -> buildEdgeRow(cell);
        };
        return stuck != null ? stuck : backLadder(cell);
    }

    /** Cuts natural ground above {@code cutAbove} and fills with subgrade up to {@code fillTo}. */
    private Block grade(DeckLayout.Work cell, int cutAbove, int fillTo) {
        return grade(cell, cutAbove, fillTo, true);
    }

    private Block grade(DeckLayout.Work cell, int cutAbove, int fillTo, boolean fill) {
        int x = cell.x();
        int z = cell.z();
        int h = walkway(cell);
        int ground = TerrainSampler.inspectLive(world, x, z).column().groundY();
        if (ground > cutAbove) {
            for (int y = ground; y > cutAbove; y--) {
                Block block = world.getBlockAt(x, y, z);
                if (decide(block) == RoadClearing.Action.NEVER) return block;
            }
            for (int y = ground; y > cutAbove; y--) {
                Block block = world.getBlockAt(x, y, z);
                if (decide(block) == RoadClearing.Action.REMOVE) {
                    take(block, cell, h);
                    cleared++;
                }
            }
        } else if (fill && ground < fillTo) {
            // Fill from just under the walkway downward, at most MAX_FILL deep.
            int bottom = Math.max(ground + 1, fillTo - MAX_FILL + 1);
            for (int y = fillTo; y >= bottom; y--) {
                Block block = world.getBlockAt(x, y, z);
                if (decide(block) == RoadClearing.Action.NEVER) return block;
            }
            for (int y = fillTo; y >= bottom; y--) {
                if (fill(world.getBlockAt(x, y, z), cell, h)) filled++;
            }
        }
        return null;
    }

    /**
     * The Boardwalk's raised road: ground above the gap under the deck is cut away, but low
     * ground is never filled — the deck stands on its posts, which run straight down to the
     * ground (Kyle, 2026-10-09: no dirt built up under it). Then the deck is laid one above
     * the plan's walkway — planks, stairs, half-steps — now, so the Helper can walk it in
     * pass 3. Its two ends sit on the ground and step down with a stair.
     */
    private Block buildBoardwalkDeck(DeckLayout.Work cell) {
        int h = walkway(cell);
        RoadFootprint.Cell roadCell = road(cell);
        boolean end = surface.isBoardwalkEnd(roadCell);
        Block stuck = end ? grade(cell, h, h) : grade(cell, h - 1, h - 1, false);
        if (stuck != null) return stuck;
        return withPillar(cell, lay(cell, surface.at(roadCell), deck.deckAt(cell.x(), cell.z())));
    }

    /** A bridge deck block at the planned height, with a half-step where it meets higher road. */
    private Block buildBridgeDeck(DeckLayout.Work cell) {
        int deckY = deck.deckAt(cell.x(), cell.z());
        RoadSurface.Placement stair = surface.deckStair(road(cell));
        if (stair != null) return withPillar(cell, lay(cell, stair, deckY));
        Material slab = surface.slabAbove(road(cell));
        return withPillar(cell, lay(cell, new RoadSurface.Placement(deck.deck(cell).material(), null, slab, null), deckY));
    }

    /** Once a deck column is laid, the middle pillar under it if it's one (narrow decks). */
    private Block withPillar(DeckLayout.Work cell, Block stuck) {
        if (stuck == null && deck.pillarAt(cell.x(), cell.z())) buildPillar(cell, deck.deckAt(cell.x(), cell.z()));
        return stuck;
    }

    /** The rail row's edge row at deck level, and the pillar under it on wide decks' pillar columns. */
    private Block buildEdgeRow(DeckLayout.Work cell) {
        int h = walkway(cell);
        // The boardwalk's rail row is levelled like its road, so its posts stand clear under the beam.
        if (style.raised() && !deck.isBridge(cell.node())) {
            boolean end = cell.node() == 0 || cell.node() == nodes.size() - 1;
            Block stuck = end ? grade(cell, h, h) : grade(cell, h - 1, h - 1, false);
            if (stuck != null) return stuck;
        }
        int deckY = deck.deckAt(cell.x(), cell.z());
        Block edge = world.getBlockAt(cell.x(), deckY, cell.z());
        BlockData wanted = data(deck.edge(cell));
        if (inTheWay(edge, wanted, Part.EDGES)) return edge;
        put(edge, wanted, cell, Part.EDGES);
        if (deck.pillarAt(cell.x(), cell.z())) buildPillar(cell, deckY);
        return null;
    }

    /**
     * Straight down from just under the deck to the first solid, non-fluid block — the
     * riverbed, ravine floor or ground — through any water (never deliberately
     * waterlogged; the water a block displaces is the only water moved), and one block into
     * it. A bed deeper than {@link DeckLayout#MAX_PILLAR_DEPTH} skips the pillar; a bed that's
     * something built isn't sunk into. Then a brace either side of its top.
     */
    private void buildPillar(DeckLayout.Work cell, int deckY) {
        int bedY = Integer.MIN_VALUE;
        int waterTop = TerrainColumn.NO_WATER;
        int floor = Math.max(world.getMinHeight(), deckY - 2 - DeckLayout.MAX_PILLAR_DEPTH);
        // Our own pillar from an earlier go (a pause for blocks, a restart): look past it. If
        // it already reaches solid ground it's finished; if it stops in mid-air, carry on down.
        int start = deckY - 1;
        while (start >= floor && isPillarBlock(world.getBlockAt(cell.x(), start, cell.z()).getType())) start--;
        if (start < deckY - 1) {
            Block below = world.getBlockAt(cell.x(), start, cell.z());
            if (!(below.isPassable() || below.isLiquid())) {
                buildBraces(cell, deckY);
                return;
            }
        }
        for (int y = start; y >= floor; y--) {
            Block block = world.getBlockAt(cell.x(), y, cell.z());
            if (block.getType() == Material.WATER || block.getType() == Material.BUBBLE_COLUMN) {
                if (waterTop == TerrainColumn.NO_WATER) waterTop = y;
                continue;
            }
            if (block.isPassable() && !block.isLiquid()) continue; // air, kelp, grass...
            bedY = y;
            break;
        }
        if (bedY == Integer.MIN_VALUE) return;
        Block bed = world.getBlockAt(cell.x(), bedY, cell.z());
        boolean sink = decide(bed) == RoadClearing.Action.REMOVE;
        List<DeckLayout.PillarBlock> pillar = deck.pillar(cell, bedY, waterTop, sink);
        for (DeckLayout.PillarBlock part : pillar) {
            Block block = world.getBlockAt(cell.x(), part.y(), cell.z());
            BlockData wanted = data(part.block());
            if (inTheWay(block, wanted, Part.PILLARS)) continue;
            put(block, wanted, cell, Part.PILLARS);
            pillarBlocks++;
        }
        if (!pillar.isEmpty()) buildBraces(cell, deckY);
    }

    /** A block one of our pillars could be made of: the style's pillar mixes, or a stand-in from the checklist. */
    private boolean isPillarBlock(Material m) {
        PathStyle.Bridge b = style.bridge();
        if (b.pillar().contains(m) || m == b.caps()) return true;
        if (b.footing() != null && b.footing().contains(m)) return true;
        if (b.nearWater() != null && b.nearWater().contains(m)) return true;
        return !conjured && accepted.get(Part.PILLARS).contains(RoadMaterials.itemFor(m));
    }

    /**
     * An upside-down stair under the deck on each side of a pillar's top, back to the pillar,
     * where it hangs in open air (not sat on the ground, not in water, not over something built).
     */
    private void buildBraces(DeckLayout.Work cell, int deckY) {
        int y = deckY - 1;
        for (DeckLayout.Brace b : deck.braces(cell.x(), cell.z())) {
            Block at = world.getBlockAt(b.x(), y, b.z());
            BlockData wanted = braceData(b, y);
            if (isDone(at, wanted, Part.STAIRS)) continue;
            if (at.getType().isSolid() || at.isLiquid() || decide(at) == RoadClearing.Action.NEVER) continue;
            if (world.getBlockAt(b.x(), y - 1, b.z()).getType().isSolid()) continue;
            put(at, wanted, cell, Part.STAIRS);
        }
    }

    private BlockData braceData(DeckLayout.Brace b, int y) {
        BlockData data = deck.brace(b, y, style.road()).createBlockData();
        if (data instanceof Stairs s) {
            s.setHalf(Bisected.Half.TOP);
            s.setFacing(b.facing());
            s.setShape(Stairs.Shape.STRAIGHT);
        }
        if (data instanceof Waterlogged w) w.setWaterlogged(false);
        return data;
    }

    /** Puts subgrade into an open spot (taking any plant there first). True if it placed. */
    private boolean fill(Block block, DeckLayout.Work cell, int h) {
        RoadClearing.Action action = decide(block);
        boolean plant = action == RoadClearing.Action.REMOVE && !block.getType().isSolid();
        if (!plant && action != RoadClearing.Action.SKIP) return false; // already solid ground
        BlockData use = supply(Part.FILL, style.road().subgrade().createBlockData());
        if (plant) take(block, cell, h, false);
        place(block, use, cell, h);
        return true;
    }

    // --- Pass 3: pave and rail ---------------------------------------------------------

    private Block paveColumn(DeckLayout.Work cell) {
        Block stuck = switch (cell.kind()) {
            case ROAD -> lay(cell, surface.at(road(cell)), walkway(cell));
            case DECK -> null; // laid in pass 2 so the Helper could walk it
            case RAIL -> buildRailing(cell);
        };
        if (stuck != null || cell.kind() == DeckLayout.Kind.RAIL) return stuck;
        stuck = buildLadder(cell);
        if (stuck == null) stuck = railLadderTop(cell);
        if (stuck == null) dressWalls(cell);
        return stuck;
    }

    // --- Walls (Kyle, 2026-10-09: "walls should also be decorated") ----------------------

    /** How high a dressed cut wall goes above the road; the hillside above is left natural. */
    static final int WALL_HEIGHT = 3;

    /**
     * Faces the bare earth the road leaves showing, in the style's own deck material
     * (planks for the timber styles, stone bricks, cobble, cut sandstone...):
     * <ul>
     *   <li>a <b>drop inside the road</b> — the cliff a ladder climbs, the wall between two
     *       hairpin legs: the high column's face, from just above the low side to just
     *       under its walkway;</li>
     *   <li>a <b>cut</b> — the hillside standing above the road beside it: the hillside
     *       column's face, up to {@link #WALL_HEIGHT} above the road;</li>
     *   <li>a <b>fill</b> (ground styles; the boardwalk stands on posts) — the road standing
     *       above the ground beside it: the road column's own face down to that ground.</li>
     * </ul>
     * Only natural ground and the road's own subgrade are faced; air, plants, ladders and
     * anything built are left alone. Decoration never stops the job.
     */
    private void dressWalls(DeckLayout.Work cell) {
        RoadFootprint.Cell here = road(cell);
        if (here == null || deck.isBridge(cell.node())) return;
        int top = deck.deckAt(cell.x(), cell.z());
        for (BlockFace face : HORIZONTAL_FACES) {
            int nx = cell.x() + face.getModX();
            int nz = cell.z() + face.getModZ();
            RoadFootprint.Cell n = footprint.at(nx, nz);
            if (n != null) {
                int nTop = deck.deckAt(nx, nz);
                // A drop inside the road: faced solid, gaps and all — on the boardwalk the
                // space under a higher deck would otherwise show (Kyle, 2026-10-11).
                if (top - nTop >= 2) faceColumn(cell, cell.x(), cell.z(), nTop + 1, top - 1, true);
                continue;
            }
            if (deck.railAt(nx, nz) != null) continue; // the rail row has its own edge row and posts
            int ground = TerrainSampler.inspectLive(world, nx, nz).column().groundY();
            if (ground > top) {
                faceColumn(cell, nx, nz, top + 1, Math.min(ground, top + WALL_HEIGHT), false);
            } else if (!style.raised() && ground < top - 1) {
                faceColumn(cell, cell.x(), cell.z(), Math.max(ground + 1, top - MAX_FILL), top - 1, false);
            }
        }
    }

    private void faceColumn(DeckLayout.Work cell, int x, int z, int from, int to, boolean fillGaps) {
        for (int y = from; y <= to; y++) {
            Block block = world.getBlockAt(x, y, z);
            if (block.getType() == Material.LADDER) continue;
            if (!block.getType().isSolid() && !(fillGaps && decide(block) != RoadClearing.Action.NEVER)) continue;
            BlockData wanted = wallBlock(x, y, z);
            if (isDone(block, wanted, Part.WALLS)) continue;
            boolean ours = block.getType() == style.road().subgrade();
            RoadClearing.Action action = decide(block);
            if (!ours && action != RoadClearing.Action.REMOVE && !(fillGaps && action == RoadClearing.Action.SKIP)) continue;
            put(block, wanted, cell, Part.WALLS);
            walls++;
        }
    }

    // --- Ladders (Direct climb) ---------------------------------------------------------

    /**
     * For the centre column of a ladder's foot block: the route block at the top of the
     * ladder, else -1. The ladder stands in the foot's centre column against the top
     * block's face. Landings keep two ladders from ever sharing a foot.
     */
    /**
     * How many columns wide a ladder is (Kyle, 2026-10-11: one ladder up a 7-wide road looked
     * odd): one on 1- and 3-wide roads, the road's width less its two edge columns on 5 and 7
     * — the edges get railings at the top.
     */
    static int ladderSpan(int width) {
        return width >= 5 ? width - 2 : 1;
    }

    /** The route block at the top of the ladder whose foot is route block {@code foot}, else -1. */
    private int ladderTopOf(int foot) {
        for (int i : new int[]{foot, foot + 1}) {
            if (RoutePlan.ladderBefore(nodes, i) && RoutePlan.ladderFoot(nodes, i) == foot) return i == foot ? foot - 1 : foot + 1;
        }
        return -1;
    }

    /** Sideways distance of a column from its route block, across the ladder's climbing direction, or -1. */
    private int ladderOffset(DeckLayout.Work cell, int from, int to) {
        RoutePlan.Node a = nodes.get(from);
        RoutePlan.Node b = nodes.get(to);
        int dx = b.x() - a.x();
        int dz = b.z() - a.z();
        int ox = cell.x() - a.x();
        int oz = cell.z() - a.z();
        if (ox * dx + oz * dz != 0) return -1; // not in the block's row across the climb
        return Math.abs(ox) + Math.abs(oz);
    }

    /**
     * For a column of a ladder's foot within the ladder's span: the column it hangs on —
     * one step up the climb, [x, z] — else null. The ladder stands in this column.
     */
    private int[] ladderFace(DeckLayout.Work cell) {
        if (cell.kind() == DeckLayout.Kind.RAIL) return null;
        int foot = cell.node();
        int top = ladderTopOf(foot);
        if (top < 0) return null;
        int offset = ladderOffset(cell, foot, top);
        if (offset < 0 || offset > (ladderSpan(width) - 1) / 2) return null;
        RoutePlan.Node a = nodes.get(foot);
        RoutePlan.Node b = nodes.get(top);
        int fx = cell.x() + (b.x() - a.x());
        int fz = cell.z() + (b.z() - a.z());
        return footprint.at(fx, fz) == null ? null : new int[]{fx, fz};
    }

    /** A top-of-ladder column within the ladder's span: where a climber steps off, so never railed. */
    private boolean ladderExit(DeckLayout.Work cell) {
        if (cell.kind() == DeckLayout.Kind.RAIL) return false;
        int top = cell.node();
        for (int foot : new int[]{top - 1, top + 1}) {
            if (foot < 0 || foot >= nodes.size() || ladderTopOf(foot) != top) continue;
            int offset = ladderOffset(cell, top, foot);
            return offset >= 0 && offset <= (ladderSpan(width) - 1) / 2;
        }
        return false;
    }

    /** Lowest rung: just above the walkway, or above the half-step slab if the foot has one. */
    private int lowestRung(DeckLayout.Work cell) {
        int y = deck.deckAt(cell.x(), cell.z()) + 1;
        RoadFootprint.Cell roadCell = road(cell);
        return roadCell != null && surface.slabAbove(roadCell) != null ? y + 1 : y;
    }

    /**
     * Pass 2: the face the ladder hangs on must be solid. Caves and gaps — or the whole face,
     * for a ladder up to a point in mid-air — are built in the style's wall material, the
     * same as the dressed walls.
     */
    private Block backLadder(DeckLayout.Work cell) {
        int[] face = ladderFace(cell);
        if (face == null) return null;
        for (int y = lowestRung(cell); y <= deck.deckAt(face[0], face[1]); y++) {
            Block block = world.getBlockAt(face[0], y, face[1]);
            if (block.getType().isSolid()) continue;
            if (decide(block) == RoadClearing.Action.NEVER) return block;
            put(block, wallBlock(face[0], y, face[1]), cell, Part.WALLS);
            walls++;
        }
        return null;
    }

    private BlockData wallBlock(int x, int y, int z) {
        Material m = style.bridge().deck().pick(x, y, z, 9);
        // A deck mix can include slabs; a wall is whole blocks.
        if (m.name().endsWith("_SLAB")) m = style.bridge().deck().main();
        return data(new DeckLayout.Block(m, null, false, java.util.Set.of()));
    }

    /**
     * What the whole road needs, part by part — worked out once at the first start, from the
     * plan alone (no chunk loading): exact for surface, stairs, half-steps, deck, edges,
     * railings and ladders; pillars, walls and fill estimated from the ground heights sampled
     * when the route was planned. The checklist shows it; the job asks when a part runs out.
     */
    private void workOutNeeds() {
        for (DeckLayout.Work cell : cells) {
            RoadFootprint.Cell roadCell = road(cell);
            RoutePlan.Node node = nodes.get(cell.node());
            switch (cell.kind()) {
                case ROAD -> {
                    countWalkway(roadCell);
                    int fill = Math.min(MAX_FILL, walkway(cell) - 1 - node.groundY());
                    if (fill > 0) need(Part.FILL, fill);
                }
                case DECK -> {
                    if (deck.isBridge(cell.node())) {
                        if (surface.deckStair(roadCell) != null) {
                            need(Part.STAIRS, 1);
                        } else {
                            need(Part.DECK, 1);
                            if (surface.slabAbove(roadCell) != null) need(Part.SLABS, 1);
                        }
                    } else {
                        countWalkway(roadCell);
                    }
                }
                case RAIL -> {
                    need(Part.EDGES, 1);
                    need(Part.RAILINGS, 1);
                }
            }
            if (deck.pillarAt(cell.x(), cell.z())) {
                int depth = deck.deckAt(cell.x(), cell.z()) - 1 - node.groundY();
                if (depth > 0 && depth <= DeckLayout.MAX_PILLAR_DEPTH) {
                    need(Part.PILLARS, depth + 1);
                    if (depth >= 2) need(Part.STAIRS, deck.braces(cell.x(), cell.z()).size());
                }
            }
            int[] face = ladderFace(cell);
            if (face != null) need(Part.LADDERS, deck.deckAt(face[0], face[1]) - lowestRung(cell) + 1);
            if (needsDropRail(cell)) need(Part.RAILINGS, 1);
            if (roadCell != null && cell.kind() != DeckLayout.Kind.RAIL && !deck.isBridge(cell.node())) {
                int top = deck.deckAt(cell.x(), cell.z());
                for (BlockFace f : HORIZONTAL_FACES) {
                    int nx = cell.x() + f.getModX();
                    int nz = cell.z() + f.getModZ();
                    if (footprint.at(nx, nz) != null) {
                        int drop = top - deck.deckAt(nx, nz);
                        if (drop >= 2) need(Part.WALLS, drop - 1);
                    } else if (deck.railAt(nx, nz) == null) {
                        int cut = node.groundY() - top;
                        if (cut > 0) need(Part.WALLS, Math.min(cut, WALL_HEIGHT));
                    }
                }
            }
        }
        logger.info(BuilderNpcService.baseNameOf(npc) + "'s road needs " + needed);
    }

    private void countWalkway(RoadFootprint.Cell roadCell) {
        RoadSurface.Placement p = surface.at(roadCell);
        if (p == null) return;
        need(p.stairFacing() != null ? Part.STAIRS : Part.SURFACE, 1);
        if (p.slabAbove() != null) need(Part.SLABS, 1);
    }

    private void need(Part part, int count) {
        if (count > 0) needed.merge(part, count, Integer::sum);
    }

    /** Pass 3: the rungs, from the foot's walkway up to the top block's walkway, across the ladder's span. */
    private Block buildLadder(DeckLayout.Work cell) {
        int[] face = ladderFace(cell);
        if (face == null) return null;
        BlockData data = Material.LADDER.createBlockData();
        if (data instanceof Ladder ladder) {
            // A ladder faces away from the block it hangs on.
            ladder.setFacing(faceToward(face[0], face[1], cell.x(), cell.z()));
            ladder.setWaterlogged(false);
        }
        int bottom = lowestRung(cell);
        int y0 = deck.deckAt(face[0], face[1]);
        for (int y = bottom; y <= y0; y++) {
            Block block = world.getBlockAt(cell.x(), y, cell.z());
            if (inTheWay(block, data, Part.LADDERS)) return block;
        }
        for (int y = bottom; y <= y0; y++) {
            Block block = world.getBlockAt(cell.x(), y, cell.z());
            if (isDone(block, data, Part.LADDERS)) continue;
            BlockData use = supply(Part.LADDERS, data);
            if (decide(block) == RoadClearing.Action.REMOVE) take(block, cell, walkway(cell), false);
            // Ladders are fittings, like a lamp: placing them earns no Toil (the clearing does).
            set(block, use);
            ladderRungs++;
        }
        return null;
    }

    /**
     * Pass 3: a railing on a column at the edge of a drop inside the road — the top of a
     * ladder (its own column stays open), the cliff beside it, or the wall between two
     * hairpin legs ({@link RoadSurface#dropRail}).
     */
    private Block railLadderTop(DeckLayout.Work cell) {
        if (!needsDropRail(cell)) return null;
        RoadFootprint.Cell roadCell = road(cell);
        if (roadCell == null || surface.slabAbove(roadCell) != null) return null;
        int y = walkway(cell) + deck.raise() + 1;
        Block rail = world.getBlockAt(cell.x(), y, cell.z());
        java.util.Set<BlockFace> joins = java.util.EnumSet.noneOf(BlockFace.class);
        for (BlockFace face : HORIZONTAL_FACES) {
            RoadFootprint.Cell n = footprint.at(cell.x() + face.getModX(), cell.z() + face.getModZ());
            if (n != null && needsDropRail(new DeckLayout.Work(n.x(), n.z(), n.node(), DeckLayout.Kind.ROAD,
                    n.left(), false)) && n.walkwayY() == roadCell.walkwayY()) joins.add(face);
        }
        Material m = style.bridge().railing().pick(cell.x(), y, cell.z(), 7);
        BlockData wanted = data(new DeckLayout.Block(m, null, false, java.util.Set.copyOf(joins)));
        if (inTheWay(rail, wanted, Part.RAILINGS)) return rail;
        put(rail, wanted, cell, Part.RAILINGS);
        railings++;
        return null;
    }

    private boolean needsDropRail(DeckLayout.Work cell) {
        RoadFootprint.Cell roadCell = road(cell);
        return cell.kind() != DeckLayout.Kind.RAIL && roadCell != null && !ladderExit(cell)
                && (isLadderTopSide(cell) || surface.dropRail(roadCell));
    }

    /** A road column of the route block at the top of a ladder, outside the ladder's span. */
    private boolean isLadderTopSide(DeckLayout.Work cell) {
        if (cell.kind() == DeckLayout.Kind.RAIL || ladderExit(cell)) return false;
        int node = cell.node();
        for (int i : new int[]{node, node + 1}) {
            if (RoutePlan.ladderBefore(nodes, i) && RoutePlan.ladderFoot(nodes, i) != node) return true;
        }
        return false;
    }

    private static BlockFace faceToward(int fromX, int fromZ, int toX, int toZ) {
        int dx = Integer.signum(toX - fromX);
        int dz = Integer.signum(toZ - fromZ);
        if (dx > 0) return BlockFace.EAST;
        if (dx < 0) return BlockFace.WEST;
        return dz > 0 ? BlockFace.SOUTH : BlockFace.NORTH;
    }

    private Block buildRailing(DeckLayout.Work cell) {
        Block rail = world.getBlockAt(cell.x(), deck.deckAt(cell.x(), cell.z()) + 1, cell.z());
        BlockData wanted = data(deck.railing(cell));
        if (inTheWay(rail, wanted, Part.RAILINGS)) return rail;
        put(rail, wanted, cell, Part.RAILINGS);
        railings++;
        return null;
    }

    /** Lays a walkway or deck block (stair, slab, beam...) at {@code y}, plus any half-step on top. */
    private Block lay(DeckLayout.Work cell, RoadSurface.Placement placement, int y) {
        if (placement == null) return null;
        int x = cell.x();
        int z = cell.z();
        int h = walkway(cell);
        Block walkway = world.getBlockAt(x, y, z);
        Block step = world.getBlockAt(x, y + 1, z);
        BlockData data = walkwayData(placement);
        BlockData slab = null;
        if (placement.slabAbove() != null) {
            slab = placement.slabAbove().createBlockData();
            if (slab instanceof Slab s) s.setType(Slab.Type.BOTTOM);
            if (slab instanceof Waterlogged w) w.setWaterlogged(false);
        }
        Part part = placement.stairFacing() != null ? Part.STAIRS
                : cell.kind() == DeckLayout.Kind.DECK && deck.isBridge(cell.node()) ? Part.DECK : Part.SURFACE;
        if (inTheWay(walkway, data, part)) return walkway;
        if (slab != null && inTheWay(step, slab, Part.SLABS)) return step;

        // A loose surface (gravel) needs something under it — but a bridge deck spans open air.
        if (cell.kind() == DeckLayout.Kind.ROAD) {
            Block under = world.getBlockAt(x, y - 1, z);
            if (!under.getType().isSolid() && fill(under, cell, h)) filled++;
        }

        if (!isDone(walkway, data, part)) {
            BlockData use = supply(part, data);
            if (decide(walkway) == RoadClearing.Action.REMOVE) take(walkway, cell, h, false);
            place(walkway, use, cell, h);
        }
        paved++;
        if (placement.stairFacing() != null) stairs++;
        if (slab != null) {
            if (!isDone(step, slab, Part.SLABS)) {
                BlockData use = supply(Part.SLABS, slab);
                if (decide(step) == RoadClearing.Action.REMOVE) take(step, cell, h, false);
                place(step, use, cell, h);
            }
            slabs++;
        }
        return null;
    }

    /**
     * True when this block stops the job: it isn't already what we'd put there, and it's
     * something built. A re-run pass (after a restart) meets its own deck and railings —
     * identical to what it would place, so they pass the first test. A Phase 2 save resumed
     * after this update may meet road blocks the new layout would place differently (the
     * boardwalk's old kerb beams); for that one case only, the style's own materials count as
     * ours, so a player's cobblestone beside a Cobble Road is still never touched.
     */
    private boolean inTheWay(Block block, BlockData wanted, Part part) {
        if (isDone(block, wanted, part)) return false;
        if (decide(block) != RoadClearing.Action.NEVER) return false;
        return !(legacySave && isStyleMaterial(block.getType()));
    }

    private boolean isStyleMaterial(Material type) {
        PathStyle.Road r = style.road();
        PathStyle.Bridge b = style.bridge();
        return r.surface().contains(type) || r.slab().contains(type) || (r.stairs() != null && r.stairs().contains(type))
                || (r.kerb() != null && r.kerb().contains(type)) || (r.accent() != null && r.accent().material() == type)
                || type == r.subgrade() || b.deck().contains(type) || b.deckEdge().contains(type)
                || b.railing().contains(type) || b.pillar().contains(type) || type == b.railPost() || type == b.caps()
                || (b.footing() != null && b.footing().contains(type)) || (b.nearWater() != null && b.nearWater().contains(type));
    }

    /** Places a conjured block unless the same block is already there; takes whatever natural block it replaces. */
    private void put(Block block, BlockData data, DeckLayout.Work cell, Part part) {
        if (isDone(block, data, part)) return;
        BlockData use = supply(part, data);
        int h = walkway(cell);
        if (decide(block) == RoadClearing.Action.REMOVE) take(block, cell, h, false);
        place(block, use, cell, h);
    }

    // --- Materials (Kyle, 2026-10-11: the player supplies them) --------------------------

    /**
     * Already built: the block wanted there, or another block of the same part standing in
     * for it in the same shape (so a resumed or re-run pass never pays twice).
     */
    private boolean isDone(Block block, BlockData wanted, Part part) {
        if (block.getBlockData().matches(wanted)) return true;
        if (conjured) return false;
        Material m = block.getType();
        if (!accepted.get(part).contains(RoadMaterials.itemFor(m))) return false;
        return block.getBlockData().matches(RoadMaterials.substitute(wanted, m));
    }

    /**
     * Takes one block for {@code part} — the designed one if it's to hand, otherwise the part's
     * best-stocked other block — from what the Helper is carrying first (what he dug up counts),
     * then the chests. Throws {@link OutOfMaterial} when the part has nothing left.
     */
    private BlockData supply(Part part, BlockData wanted) {
        if (conjured) return wanted;
        java.util.Set<Material> ok = accepted.get(part);
        Material designed = RoadMaterials.itemFor(wanted.getMaterial());
        Material use = null;
        if (ok.contains(designed) && available(designed) > 0) {
            use = designed;
        } else {
            int best = 0;
            for (Material m : ok) {
                int have = available(m);
                if (have > best) {
                    best = have;
                    use = m;
                }
            }
        }
        if (use == null) throw new OutOfMaterial(part);
        consume(use);
        used.merge(part, 1, Integer::sum);
        return RoadMaterials.substitute(wanted, use);
    }

    /** How many of an item the Helper is carrying plus what's in the chosen chests. */
    private int available(Material m) {
        int count = carried.getOrDefault(m, 0);
        for (Inventory inventory : chestInventories()) {
            for (ItemStack stack : inventory.getContents()) {
                if (stack != null && stack.getType() == m) count += stack.getAmount();
            }
        }
        return count;
    }

    private int available(Part part) {
        if (part == null) return 0;
        int count = 0;
        for (Material m : accepted.get(part)) count += available(m);
        return count;
    }

    private void consume(Material m) {
        Integer held = carried.get(m);
        if (held != null && held > 0) {
            if (held == 1) carried.remove(m);
            else carried.put(m, held - 1);
            carriedTotal--;
            return;
        }
        for (Inventory inventory : chestInventories()) {
            if (inventory.containsAtLeast(new ItemStack(m), 1)) {
                inventory.removeItem(new ItemStack(m, 1));
                return;
            }
        }
    }

    /** The chosen chests' inventories, a double chest counted once. */
    private List<Inventory> chestInventories() {
        List<Inventory> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Block chest : chests) {
            if (!(chest.getState() instanceof Chest state)) continue;
            Inventory inventory = state.getInventory();
            Location at = inventory.getLocation();
            String key = at == null ? chest.toString() : at.getBlockX() + "," + at.getBlockY() + "," + at.getBlockZ();
            if (seen.add(key)) out.add(inventory);
        }
        return out;
    }

    private void askForMaterial(Part part) {
        shortage = part;
        say(shortageLine(), NamedTextColor.YELLOW);
        logger.info(BuilderNpcService.baseNameOf(npc) + "'s road paused: out of " + part + " (pass " + pass + ")");
        ask(Wait.MATERIALS, null);
    }

    private String shortageLine() {
        Part part = shortage == null ? Part.SURFACE : shortage;
        int left = Math.max(0, needed.getOrDefault(part, 0) - used.getOrDefault(part, 0));
        return BuilderNpcService.baseNameOf(npc) + ": I'm out of " + part.label().toLowerCase(java.util.Locale.ROOT)
                + " blocks" + (left > 0 ? " (about " + left + " more needed)" : "") + ". Put some "
                + RoadMaterials.describe(accepted.get(part)) + " in " + chestName() + " and I'll carry on.";
    }

    /** One checklist line: a part, the block to show for it, what's to hand, and what's still needed. */
    public record MaterialLine(Part part, Material icon, int have, int need) {
        public boolean done() { return have >= need; }
    }

    /** The checklist for the chest window: every part the road still needs or has used. */
    public List<MaterialLine> checklist() {
        List<MaterialLine> lines = new ArrayList<>();
        for (Part part : Part.values()) {
            int need = Math.max(0, needed.getOrDefault(part, 0) - used.getOrDefault(part, 0));
            if (need == 0 && !needed.containsKey(part)) continue;
            Material icon = accepted.get(part).iterator().next();
            int best = 0;
            int have = 0;
            for (Material m : accepted.get(part)) {
                int n = available(m);
                have += n;
                if (n > best) {
                    best = n;
                    icon = m;
                }
            }
            lines.add(new MaterialLine(part, icon, have, need));
        }
        return lines;
    }

    public boolean usesChest(Block block) {
        for (Block chest : chests) {
            if (chest.equals(block)) return true;
            for (Block half : chestHalves(chest)) if (half.equals(block)) return true;
        }
        return false;
    }

    public boolean usesRealMaterials() {
        return !conjured;
    }

    private static BlockData data(DeckLayout.Block spec) {
        BlockData data = spec.material().createBlockData();
        if (data instanceof Orientable log && spec.axis() != null) log.setAxis(spec.axis());
        if (data instanceof Slab slab) slab.setType(spec.topSlab() ? Slab.Type.TOP : Slab.Type.BOTTOM);
        if (data instanceof Fence fence) {
            for (BlockFace face : fence.getAllowedFaces()) fence.setFace(face, spec.connections().contains(face));
        }
        if (data instanceof Wall wall) {
            for (BlockFace face : new BlockFace[]{BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST}) {
                wall.setHeight(face, spec.connections().contains(face) ? Wall.Height.LOW : Wall.Height.NONE);
            }
            // A wall shows a post unless it runs straight through (exactly two opposite joins).
            Set<BlockFace> j = spec.connections();
            boolean straight = j.size() == 2 && ((j.contains(BlockFace.NORTH) && j.contains(BlockFace.SOUTH))
                    || (j.contains(BlockFace.EAST) && j.contains(BlockFace.WEST)));
            wall.setUp(!straight);
        }
        if (data instanceof Waterlogged w) w.setWaterlogged(false);
        return data;
    }

    private static BlockData walkwayData(RoadSurface.Placement placement) {
        BlockData data = placement.walkway().createBlockData();
        if (data instanceof Stairs stair && placement.stairFacing() != null) {
            stair.setFacing(placement.stairFacing());
            stair.setHalf(Bisected.Half.BOTTOM);
            stair.setShape(Stairs.Shape.STRAIGHT);
        }
        // A slab as a walkway block (bridge decks mix some in) sits in the top half, flush.
        if (data instanceof Slab slab) slab.setType(Slab.Type.TOP);
        if (data instanceof Orientable log && placement.beamAxis() != null) log.setAxis(placement.beamAxis());
        // A mushroom block in a surface mix shows its pale "inside" on every face, not the cap.
        if (data instanceof MultipleFacing faces && placement.walkway().name().endsWith("_MUSHROOM_BLOCK")) {
            for (BlockFace face : faces.getAllowedFaces()) faces.setFace(face, false);
        }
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
    private void take(Block block, DeckLayout.Work cell, int h) {
        take(block, cell, h, true);
    }

    /**
     * @param physics false when a block goes straight into its place: no neighbour update for
     *                the moment of air, so a ladder hanging on the block being swapped stays
     *                (Kyle, 2026-10-11: dressing the wall behind a ladder knocked it off)
     */
    private void take(Block block, DeckLayout.Work cell, int h, boolean physics) {
        Material type = block.getType();
        for (ItemStack drop : block.getDrops(new ItemStack(BlockTool.bestToolFor(type)))) {
            carry(drop.getType(), drop.getAmount());
        }
        world.spawnParticle(Particle.BLOCK, block.getLocation().add(0.5, 0.5, 0.5), 6, 0.25, 0.25, 0.25,
                block.getBlockData());
        awardToil(block, cell, h);
        block.setType(Material.AIR, physics);
    }

    /** Places a conjured road block. No physics, so stairs keep their shape and paths stay paths. */
    private void place(Block block, BlockData data, DeckLayout.Work cell, int h) {
        awardToil(block, cell, h);
        set(block, data);
    }

    private void set(Block block, BlockData data) {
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
    private void awardToil(Block block, DeckLayout.Work cell, int h) {
        if (!toil.credit(at(), block.getY(), h)) return;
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
        int standY = deck.deckY(node);
        Location at = npcEntity.getLocation();
        double dx = at.getX() - (target.x() + 0.5);
        double dz = at.getZ() - (target.z() + 0.5);
        if (dx * dx + dz * dz <= WORK_REACH * WORK_REACH && Math.abs(at.getY() - (standY + 1)) <= 6) {
            walkTarget = null;
            return true;
        }
        if (safeStandAt(target.x(), target.z(), standY) == null) {
            // Nowhere to stand here yet — open water, or a drop before its deck is in. Work
            // from the nearest footing instead (the shore, or the deck laid so far); never swim.
            if (dx * dx + dz * dz <= REMOTE_REACH * REMOTE_REACH && !npcEntity.isInWater()) return true;
            Location footing = nearestFooting(node);
            if (footing != null && at.distanceSquared(footing) > 4) {
                npc.getNavigator().cancelNavigation();
                npc.teleport(footing, PlayerTeleportEvent.TeleportCause.PLUGIN);
            }
            walkTarget = null;
            return true;
        }
        if (crossesGap(node) || npcEntity.isInWater()) {
            if (teleportToNode(node)) return true;
        }
        if (walkTarget == null) {
            walkTarget = standOrCentre(node);
            // Reach 0: he works while walking on and is never stopped at WORK_REACH.
            jobManager.heading(npc, walkTarget, 0);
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
        if (walkTicks > 20 && !npc.getNavigator().isNavigating()) {
            jobManager.heading(npc, walkTarget, 0);
            npc.getNavigator().setTarget(walkTarget);
        }
        return false;
    }

    /**
     * True when a bridge stretch or a ladder lies between the last block worked and this
     * one — the Helper hops to a verified spot rather than swim or try to climb.
     */
    private boolean crossesGap(int node) {
        int from = lastWorkedNode < 0 ? Math.clamp(node - PassOrder.direction(pass), 0, nodes.size() - 1) : lastWorkedNode;
        for (int i = Math.min(from, node) + 1; i <= Math.max(from, node); i++) {
            if (RoutePlan.ladderBefore(nodes, i)) return true;
            if (i < Math.max(from, node) && nodes.get(i).kind() == HeightProfile.Kind.BRIDGE) return true;
        }
        return false;
    }

    private boolean teleportToNode(int node) {
        RoutePlan.Node target = nodes.get(node);
        Location safe = safeStandAt(target.x(), target.z(), deck.deckY(node));
        if (safe == null) return false;
        npc.getNavigator().cancelNavigation();
        npc.teleport(safe, PlayerTeleportEvent.TeleportCause.PLUGIN);
        walkTarget = null;
        return true;
    }

    /**
     * The nearest route block (either way along the route) with a verified place to stand,
     * trying the side the pass came from first — that's where the shore or the deck laid so
     * far is, whichever way the pass runs.
     */
    private Location nearestFooting(int node) {
        int behind = -PassOrder.direction(pass);
        for (int offset = 1; offset <= FOOTING_SEARCH; offset++) {
            for (int i : new int[]{node + behind * offset, node - behind * offset}) {
                if (i < 0 || i >= nodes.size()) continue;
                RoutePlan.Node n = nodes.get(i);
                Location safe = safeStandAt(n.x(), n.z(), deck.deckY(i));
                if (safe != null) return safe;
            }
        }
        return null;
    }

    private Location standOrCentre(int node) {
        RoutePlan.Node target = nodes.get(node);
        int y = deck.deckY(node);
        Location safe = safeStandAt(target.x(), target.z(), y);
        return safe != null ? safe : new Location(world, target.x() + 0.5, y + 1, target.z() + 0.5);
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
        jobManager.heading(npc, walkTarget, CHEST_REACH);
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
        if (walkTicks > 20 && !npc.getNavigator().isNavigating()) {
            jobManager.heading(npc, chest, CHEST_REACH);
            npc.getNavigator().setTarget(chest);
        }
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

    /** Lidded only swings the block it's called on, so a double chest needs both halves opened. */
    private void openLid(Block chest) {
        for (Block half : chestHalves(chest)) {
            if (half.getState() instanceof Lidded lidded) lidded.open();
        }
    }

    private void closeLids() {
        for (Block chest : chests) {
            for (Block half : chestHalves(chest)) {
                if (half.getState() instanceof Lidded lidded && lidded.isOpen()) lidded.close();
            }
        }
    }

    /** Both halves of a double chest (as the server pairs them, like Quarryman's), or just the one block. */
    private static List<Block> chestHalves(Block chest) {
        List<Block> halves = new ArrayList<>();
        if (chest.getState() instanceof Chest state && state.getInventory().getHolder() instanceof DoubleChest pair) {
            if (pair.getLeftSide() instanceof Chest left) halves.add(left.getBlock());
            if (pair.getRightSide() instanceof Chest right) halves.add(right.getBlock());
        }
        if (halves.isEmpty()) halves.add(chest);
        return halves;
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
        // Materials arrived (the player filled the chest): carry on without being told.
        if (waiting == Wait.MATERIALS && waitTicks % RETRY_DEPOSIT_TICKS == 0 && available(shortage) > 0) {
            say("That's what I needed — back to the road.", NamedTextColor.GREEN);
            resumeWork();
            return;
        }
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
                case MATERIALS -> say(shortageLine(), NamedTextColor.GRAY);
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
        end(BuilderNpcService.baseNameOf(npc) + ": The road's done! " + summary(), NamedTextColor.GREEN);
    }

    private String summary() {
        boolean done = pass == 3 && cursor >= cells.size();
        String laid = paved + " road block(s) laid, " + stairs + " step(s), " + slabs + " half-step(s)";
        String head = done
                ? "Paved " + Math.round(pavedLength()) + " blocks of " + style.label()
                        + (style.raised() ? " (raised)" : " road") + ", " + PathWidths.label(width) + " wide (" + laid + ")"
                : "So far: " + laid;
        int bridges = deck.bridgeCount();
        String bridgeLine = bridges == 0 ? "" : (done ? ", and built " : ", with ") + bridges + " bridge"
                + (bridges == 1 ? "" : "s") + " (" + Math.round(deck.bridgeLength()) + " blocks in all"
                + (done ? ", " + pillarBlocks + " pillar block(s), " + railings + " railing block(s)" : "") + ")";
        String ladderLine = (ladderRungs == 0 ? "" : ", " + ladderRungs + " ladder rung(s)")
                + (walls == 0 ? "" : ", " + walls + " wall block(s) faced");
        return head + bridgeLine + ladderLine + "; cleared " + cleared + " block(s), filled " + filled + ", and put "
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

    private void end(String message, NamedTextColor colour) {
        takeBackChestPick();
        closeGhosts();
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
        return PassOrder.percent(pass, cursor, cells.size());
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
        if (cursor < cells.size()) desired.add(chunkKey(cells.get(at()).x() >> 4, cells.get(at()).z() >> 4));
        Block chest = primaryChest();
        // With real materials every block comes out of the chest, so its chunk stays loaded.
        if (chest != null && (!conjured || phase == Phase.HAULING || phase == Phase.DEPOSITING || phase == Phase.WAITING)) {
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
