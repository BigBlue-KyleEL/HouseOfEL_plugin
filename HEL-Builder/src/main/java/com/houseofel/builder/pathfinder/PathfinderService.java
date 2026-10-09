package com.houseofel.builder.pathfinder;

import com.houseofel.builder.job.JobManager;
import com.houseofel.builder.npc.BuilderNpcService;
import com.houseofel.builder.region.RegionSelectionService;
import com.houseofel.builder.region.SurveyorRod;
import com.houseofel.builder.stakeout.StakeOutPreview;
import com.houseofel.builder.stakeout.StakeOutPreviews;
import net.citizensnpcs.api.npc.NPC;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

/**
 * Pathfinder Phase 1: a Landscaper Groundworker who picked PATHFINDER at L16 marks a road
 * route with the Surveyor's Rod, sees it planned and previewed, and confirms or cancels.
 * <b>No world blocks change in this phase</b> — confirming only clears the preview; the
 * build itself is Phase 2.
 *
 * <p>One session per player, in three phases:
 * <ol>
 *   <li><b>Marking</b> — click adds a waypoint (the first is the start), sneak + click sets
 *       the end. Each point is checked on the spot (Overworld only, inside the world border
 *       and HEL-Core's rect border, route under {@link RoutePlanner#MAX_ROUTE_LENGTH}); a bad
 *       point is refused with the reason and marking carries on.</li>
 *   <li><b>Planning</b> — {@link TerrainSampler} reads the corridor's terrain, time-sliced on
 *       the main thread; {@link RoutePlanner} runs on an async thread. A route that can't be
 *       planned is refused with where it got stuck, and marking starts over with the same rod.</li>
 *   <li><b>Preview</b> — a {@link StakeOutPreview} shows the plan, the Helper reads out the
 *       summary, and the player says "Yep"/"Wait" (or {@code /builder confirm|cancel}), the
 *       same confirm flow every other job uses on Java and Bedrock.</li>
 * </ol>
 * Every way out — confirm, cancel, preview timeout, quitting, a new job, shutdown — goes
 * through {@link #end}, which stops the sampler (releasing its chunk tickets), closes the
 * preview (restoring any ghost blocks) and takes the rod back.
 */
public final class PathfinderService implements Listener {

    /** Inside the world border and HEL-Core's rectangle border. */
    @FunctionalInterface
    public interface Bounds {
        boolean inside(World world, int x, int z);
    }

    private static final int MAX_POINTS = 64;
    private static final long DEBOUNCE_MILLIS = 300;
    private static final int MARKER_PERIOD_TICKS = 10;
    private static final int PROGRESS_PERIOD_TICKS = 20;
    private static final int DEFAULT_PREVIEW_TIMEOUT_SECONDS = 600;

    private final Plugin plugin;
    private final Logger logger;
    private final JobManager jobManager;
    private final StakeOutPreviews previews;
    private final SurveyorRod rod;
    private final Bounds bounds;
    private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();

    public PathfinderService(Plugin plugin, JobManager jobManager, StakeOutPreviews previews,
                             SurveyorRod rod, Bounds bounds) {
        this.plugin = plugin;
        this.logger = plugin.getLogger();
        this.jobManager = jobManager;
        this.previews = previews;
        this.rod = rod;
        this.bounds = bounds;
    }

    /** Hands over the rod for a chest pick — RegionSelectionService's existing flow. */
    @FunctionalInterface
    public interface ChestPicker {
        void accept(Player player, NPC npc, java.util.function.Predicate<org.bukkit.block.Block> onChest);
    }

    private com.houseofel.builder.job.JobExecutionService jobs;
    private ChestPicker chestPicker = (player, npc, onChest) -> { };

    /** Set once at enable: what "Yep" on a preview starts (Phase 2 builds the road). */
    public void setBuilder(com.houseofel.builder.job.JobExecutionService jobs, ChestPicker chestPicker) {
        this.jobs = jobs;
        this.chestPicker = chestPicker;
    }

    // --- The running road job's questions ("Yep"/"Wait" while it builds) ---------------

    /** Thread-safe: true while this player has a road being built. */
    public boolean hasRoadJob(UUID playerId) {
        return jobManager.roadJobOf(playerId) != null;
    }

    public void answerRoadJob(Player player, boolean yes) {
        com.houseofel.builder.job.PathfinderJobTask road = jobManager.roadJobOf(player.getUniqueId());
        if (road == null) return;
        if (yes) road.answerYes();
        else road.answerNo();
    }

    private enum Phase { MARKING, PLANNING, PREVIEW }

    private static final class Session {
        final NPC npc;
        final PathStyle style;
        final int width;
        final PathLighting lighting;
        final List<Location> points = new ArrayList<>();
        Phase phase = Phase.MARKING;
        long lastClickMillis;
        BukkitTask markerTask;
        BukkitTask markingTimeout;
        BukkitTask previewTimeout;
        TerrainSampler sampler;
        StakeOutPreview preview;
        /** The plan being previewed — built exactly as shown if the player says "Yep". */
        RoutePlan plan;

        Session(NPC npc, PathStyle style, int width, PathLighting lighting) {
            this.npc = npc;
            this.style = style;
            this.width = width;
            this.lighting = lighting;
        }
    }

    // --- Entry points -------------------------------------------------------------------

    /** The rod has already been handed over by {@link RegionSelectionService}. */
    public void begin(Player player, NPC npc, PathStyle style, int width, PathLighting lighting) {
        discard(player);
        Session session = new Session(npc, style, width, lighting);
        sessions.put(player.getUniqueId(), session);
        session.markerTask = Bukkit.getScheduler().runTaskTimer(plugin,
                () -> drawMarkers(player, session), 0L, MARKER_PERIOD_TICKS);
        if (RegionSelectionService.TIMEOUT_ENABLED) {
            session.markingTimeout = Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (sessions.get(player.getUniqueId()) != session || session.phase != Phase.MARKING) return;
                say(player, session, "We've stood here long enough — marking timed out.", NamedTextColor.RED);
                end(player, session, true);
            }, RegionSelectionService.TIMEOUT_TICKS);
        }
        say(player, session, "A " + style.label() + ", " + PathWidths.label(width) + " wide. Click where the road "
                + "starts, click again for each bend, and sneak + click where it ends. Say \"Wait\" to call it off.",
                NamedTextColor.WHITE);
        logger.info(player.getName() + " began a Pathfinder route with " + BuilderNpcService.baseNameOf(npc)
                + " (" + style + ", width " + width + ", lighting " + lighting + ")");
    }

    /** Thread-safe: the async chat listener asks this before cancelling a "Yep"/"Wait". */
    public boolean owns(UUID playerId) {
        return sessions.containsKey(playerId);
    }

    public void onClick(Player player, Location location, boolean sneaking) {
        Session session = sessions.get(player.getUniqueId());
        if (session == null) return;
        long now = System.currentTimeMillis();
        if (now - session.lastClickMillis < DEBOUNCE_MILLIS) return;
        session.lastClickMillis = now;

        if (session.phase == Phase.PLANNING) {
            say(player, session, "Hang on — I'm still looking over the ground.", NamedTextColor.YELLOW);
            return;
        }
        if (session.phase == Phase.PREVIEW) {
            say(player, session, "Say \"Yep\" and I'll build it (you'll pick a chest for what I dig up), or \"Wait\" to call it off.", NamedTextColor.YELLOW);
            return;
        }

        World world = location.getWorld();
        int x = location.getBlockX();
        int z = location.getBlockZ();
        if (world.getEnvironment() == World.Environment.NETHER || world.getEnvironment() == World.Environment.THE_END) {
            say(player, session, "I only lay roads in the Overworld — not out here.", NamedTextColor.RED);
            return;
        }
        if (!session.points.isEmpty() && session.points.getFirst().getWorld() != world) {
            say(player, session, "The whole route has to be in one world.", NamedTextColor.RED);
            return;
        }
        if (!bounds.inside(world, x, z)) {
            say(player, session, "That spot's past the world border — I can't build out there.", NamedTextColor.RED);
            return;
        }
        if (!session.points.isEmpty()) {
            Location last = session.points.getLast();
            if (last.getBlockX() == x && last.getBlockZ() == z) {
                if (sneaking && session.points.size() >= 2) {
                    finishMarking(player, session);
                } else {
                    say(player, session, "There's already a point there.", NamedTextColor.YELLOW);
                }
                return;
            }
        }
        // Check the point on the spot, across the whole road width, so a bad spot is
        // refused now rather than after the route is finished (Kyle, 2026-10-08).
        TerrainSampler.PointBlocker blocker = TerrainSampler.blockerNear(world, x, z, PathWidths.halfWidth(session.width));
        if (blocker != null) {
            boolean onPoint = blocker.x() == x && blocker.z() == z;
            say(player, session, "There's " + describeBlock(blocker.type()) + " " + (onPoint ? "right there" : "in the way")
                    + " at (" + blocker.x() + ", " + blocker.y() + ", " + blocker.z() + ") — a "
                    + session.width + "-wide road won't fit. Move this point a little.", NamedTextColor.RED);
            logger.info(player.getName() + " Pathfinder point at (" + x + ", " + z + ") refused: "
                    + blocker.type() + " at " + blocker.x() + "," + blocker.y() + "," + blocker.z());
            return;
        }
        if (session.points.size() >= MAX_POINTS) {
            say(player, session, "That's plenty of bends — sneak + click to set the end.", NamedTextColor.YELLOW);
            return;
        }
        List<GridAStar.Point> withNew = flatPoints(session.points);
        withNew.add(new GridAStar.Point(x, z));
        double length = RouteGeometry.straightLength(withNew);
        if (length > RoutePlanner.MAX_ROUTE_LENGTH) {
            say(player, session, "That would make the route " + Math.round(length) + " blocks — I can only manage "
                    + "1,000 in one go. Pick a closer spot; a longer road can be a second job.", NamedTextColor.RED);
            return;
        }

        session.points.add(location.toBlockLocation());
        int count = session.points.size();
        String coords = "(" + x + ", " + location.getBlockY() + ", " + z + ")";
        if (count == 1) {
            say(player, session, "Start set at " + coords + ". Click for each bend; sneak + click for the end.",
                    NamedTextColor.AQUA);
            if (sneaking) say(player, session, "That's the start — I need somewhere to go too.", NamedTextColor.YELLOW);
            return;
        }
        String soFar = Math.round(length) + " blocks";
        if (sneaking) {
            say(player, session, "End set at " + coords + " — " + soFar + " in all.", NamedTextColor.AQUA);
            finishMarking(player, session);
        } else {
            say(player, session, "Waypoint " + count + " set — " + soFar + " so far.", NamedTextColor.AQUA);
            player.sendActionBar(Component.text("Waypoint " + count + " — " + soFar + " so far", NamedTextColor.AQUA));
        }
    }

    public void confirm(Player player) {
        Session session = sessions.get(player.getUniqueId());
        if (session == null) return;
        switch (session.phase) {
            case MARKING -> say(player, session, session.points.size() < 2
                    ? "Mark the start and sneak + click the end first."
                    : "Sneak + click to set the end point first.", NamedTextColor.YELLOW);
            case PLANNING -> say(player, session, "Still looking over the ground — give me a moment.", NamedTextColor.YELLOW);
            case PREVIEW -> {
                logger.info(player.getName() + " confirmed a Pathfinder route (" + session.style + ", width "
                        + session.width + ", lighting " + session.lighting + ") — choosing a chest");
                World world = session.points.getFirst().getWorld();
                RoutePlan plan = session.plan;
                end(player, session, true);
                // Same chest-backed start as the other dig jobs: tap a chest, then the job runs.
                java.util.function.Predicate<org.bukkit.block.Block> needsChest = jobs == null ? null
                        : jobs.dispatchPathfinder(player, session.npc, world, plan, session.style, session.width,
                                session.lighting);
                if (needsChest != null) chestPicker.accept(player, session.npc, needsChest);
            }
        }
    }

    public void cancel(Player player) {
        Session session = sessions.get(player.getUniqueId());
        if (session == null) return;
        end(player, session, true);
        player.sendMessage(Component.text(BuilderNpcService.baseNameOf(session.npc)
                + " lowers the rod. Come find me again when you're ready for a new job.", NamedTextColor.RED));
    }

    /** Silently drops any session — another job is starting, or the player left. */
    public void discard(Player player) {
        Session session = sessions.get(player.getUniqueId());
        if (session != null) end(player, session, false);
    }

    public void shutdown() {
        for (UUID id : List.copyOf(sessions.keySet())) {
            Session session = sessions.get(id);
            Player player = Bukkit.getPlayer(id);
            if (session != null) {
                if (player != null) end(player, session, true);
                else cleanUp(id, session);
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Session session = sessions.get(event.getPlayer().getUniqueId());
        if (session == null) return;
        end(event.getPlayer(), session, true);
        logger.info("Cleared Pathfinder session for disconnected " + event.getPlayer().getName());
    }

    // --- Planning -----------------------------------------------------------------------

    private void finishMarking(Player player, Session session) {
        session.phase = Phase.PLANNING;
        if (session.markingTimeout != null) session.markingTimeout.cancel();
        World world = session.points.getFirst().getWorld();
        List<GridAStar.Point> points = flatPoints(session.points);
        var chunks = RouteGeometry.corridorChunks(points, session.width);
        say(player, session, "Right — let me look over the ground along there.", NamedTextColor.WHITE);
        logger.info(player.getName() + " marked a " + Math.round(RouteGeometry.straightLength(points))
                + "-block Pathfinder route with " + points.size() + " points; sampling " + chunks.size() + " chunks");

        int[] ticks = {0};
        session.sampler = new TerrainSampler(plugin, jobManager, world, chunks,
                (x, z) -> bounds.inside(world, x, z),
                sampled -> {
                    if (++ticks[0] % PROGRESS_PERIOD_TICKS == 0) {
                        player.sendActionBar(Component.text("Looking over the ground… " + sampled + " / "
                                + chunks.size() + " chunks", NamedTextColor.GRAY));
                    }
                },
                terrain -> plan(player, session, points, terrain),
                failure -> refusePlan(player, session, failure));
        session.sampler.start();
    }

    private void plan(Player player, Session session, List<GridAStar.Point> points, TerrainView terrain) {
        session.sampler = null; // finished; nothing left to release
        player.sendActionBar(Component.text("Working out the route…", NamedTextColor.GRAY));
        long started = System.nanoTime();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            RoutePlanner.Outcome outcome;
            try {
                outcome = RoutePlanner.plan(points, session.width, terrain);
            } catch (RuntimeException e) {
                logger.warning("Pathfinder planning failed: " + e);
                outcome = new RoutePlanner.Outcome(null, "Something went wrong working that out — try marking it again.");
            }
            RoutePlanner.Outcome result = outcome;
            long millis = (System.nanoTime() - started) / 1_000_000;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (sessions.get(player.getUniqueId()) != session || !player.isOnline()) return;
                logger.info("Pathfinder planning for " + player.getName() + " took " + millis + " ms: "
                        + (result.ok() ? result.plan().nodes().size() + " blocks" : "refused"));
                if (result.ok()) showPreview(player, session, result.plan());
                else refusePlan(player, session, result.failure());
            });
        });
    }

    /** The route can't be planned: say why, then let them mark it again with the same rod. */
    private void refusePlan(Player player, Session session, String reason) {
        if (sessions.get(player.getUniqueId()) != session) return;
        logger.info(player.getName() + " Pathfinder plan refused: " + reason);
        session.sampler = null;
        session.points.clear();
        session.phase = Phase.MARKING;
        say(player, session, reason, NamedTextColor.RED);
        say(player, session, "Mark the route again from the start, or say \"Wait\" to call it off.", NamedTextColor.YELLOW);
    }

    // --- Preview ------------------------------------------------------------------------

    private void showPreview(Player player, Session session, RoutePlan plan) {
        if (session.markerTask != null) {
            session.markerTask.cancel();
            session.markerTask = null;
        }
        List<StakeOutPreview.Stake> line = new ArrayList<>();
        int[] stakeY = new int[plan.nodes().size()];
        for (int i = 0; i < plan.nodes().size(); i++) {
            RoutePlan.Node node = plan.nodes().get(i);
            // A bridge marks its deck; elsewhere mark whichever is higher, the walkway or the
            // ground, so the line stays visible through cuts.
            stakeY[i] = node.kind() == HeightProfile.Kind.BRIDGE ? node.walkwayY()
                    : Math.max(node.walkwayY(), node.groundY());
            StakeOutPreview.Label label = node.waypoint() ? StakeOutPreview.Label.POINT : labelOf(node.kind());
            line.add(new StakeOutPreview.Stake(node.x() + 0.5, stakeY[i], node.z() + 0.5, label));
        }
        List<StakeOutPreview.Stake> outline = new ArrayList<>();
        for (RouteGeometry.Edge edge : RouteGeometry.edges(plan.nodes(), session.width)) {
            RoutePlan.Node node = plan.nodes().get(edge.nodeIndex());
            outline.add(new StakeOutPreview.Stake(edge.x(), stakeY[edge.nodeIndex()], edge.z(), labelOf(node.kind())));
        }

        StakeOutPreview.Look look = previewLook();
        World world = session.points.getFirst().getWorld();
        session.preview = previews.open(world, line, outline, look);
        session.plan = plan;
        session.phase = Phase.PREVIEW;
        int timeout = previewTimeoutSeconds();
        if (timeout > 0) {
            session.previewTimeout = Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (sessions.get(player.getUniqueId()) != session) return;
                end(player, session, true);
                say(player, session, "I've pulled the stakes up — that preview timed out. Come find me to mark it again.",
                        NamedTextColor.RED);
            }, timeout * 20L);
        }
        sendSummary(player, session, plan.stats(), look);
    }

    private static StakeOutPreview.Label labelOf(HeightProfile.Kind kind) {
        return switch (kind) {
            case PATH -> StakeOutPreview.Label.LINE;
            case STEPS -> StakeOutPreview.Label.STEP;
            case BRIDGE -> StakeOutPreview.Label.BRIDGE;
        };
    }

    private void sendSummary(Player player, Session session, RoutePlan.Stats stats, StakeOutPreview.Look look) {
        say(player, session, "Here's the way I'd take it — " + describe(look) + ".", NamedTextColor.WHITE);
        detail(player, "Length: " + Math.round(stats.length()) + " blocks  |  " + session.style.label() + ", "
                + PathWidths.label(session.width) + " wide, lighting: " + session.lighting.label());
        detail(player, "Bridges: " + stats.bridges()
                + (stats.bridges() == 0 ? "" : " (" + Math.round(stats.bridgeLength()) + " blocks in all)")
                + "  |  Step stretches: " + stats.stepStretches());
        detail(player, "Highest climb: " + stats.highestClimb() + " blocks  |  Deepest cut: " + stats.deepestCut()
                + "  |  Highest fill: " + stats.highestFill());
        player.sendMessage(Component.text("Say \"Yep\" and I'll build it (you'll pick a chest for what I dig up), or \"Wait\" to call it off.", NamedTextColor.AQUA));
    }

    static String describe(StakeOutPreview.Look look) {
        return switch (look) {
            case MARKER_BLOCKS -> "marker blocks show it: lime road, orange steps, light-blue bridges, magenta for your points";
            case OUTLINE -> "particles trace both edges of the road: green road, orange steps, blue bridges";
            case CENTRE_LINE -> "particles run down the middle: green road, big orange steps, big blue bridges";
        };
    }

    // --- Config (read fresh each time, so editing config.yml needs no restart) -----------

    private StakeOutPreview.Look previewLook() {
        return StakeOutPreview.Look.parse(liveConfigString("pathfinder.preview-style"),
                StakeOutPreview.Look.MARKER_BLOCKS);
    }

    private int previewTimeoutSeconds() {
        String raw = liveConfigString("pathfinder.preview-timeout-seconds");
        try {
            return raw == null ? DEFAULT_PREVIEW_TIMEOUT_SECONDS : Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return DEFAULT_PREVIEW_TIMEOUT_SECONDS;
        }
    }

    private String liveConfigString(String path) {
        File file = new File(plugin.getDataFolder(), "config.yml");
        if (file.isFile()) {
            String value = YamlConfiguration.loadConfiguration(file).getString(path);
            if (value != null) return value;
        }
        return plugin.getConfig().getString(path);
    }

    // --- Lifecycle ----------------------------------------------------------------------

    /** The one way out of a session. {@code takeRod} is false when another job is handing a new rod over. */
    private void end(Player player, Session session, boolean takeRod) {
        cleanUp(player.getUniqueId(), session);
        if (takeRod) rod.removeAllFrom(player);
    }

    private void cleanUp(UUID playerId, Session session) {
        sessions.remove(playerId, session);
        if (session.markerTask != null) session.markerTask.cancel();
        if (session.markingTimeout != null) session.markingTimeout.cancel();
        if (session.previewTimeout != null) session.previewTimeout.cancel();
        if (session.sampler != null) session.sampler.cancel();
        if (session.preview != null) session.preview.close();
        session.markerTask = null;
        session.markingTimeout = null;
        session.previewTimeout = null;
        session.sampler = null;
        session.preview = null;
    }

    // --- Helpers ------------------------------------------------------------------------

    private void drawMarkers(Player player, Session session) {
        if (!player.isOnline()) return;
        for (int i = 0; i < session.points.size(); i++) {
            Location point = session.points.get(i);
            if (point.getWorld() != player.getWorld()) continue;
            Color colour = i == 0 ? Color.fromRGB(90, 255, 90) : Color.fromRGB(255, 225, 60);
            Particle.DustOptions dust = new Particle.DustOptions(colour, 1.2f);
            double x = point.getBlockX() + 0.5;
            double z = point.getBlockZ() + 0.5;
            for (double dy = 1.1; dy <= 2.1; dy += 0.5) {
                player.spawnParticle(Particle.DUST, x, point.getBlockY() + dy, z, 1, 0, 0, 0, 0, dust);
            }
            player.spawnParticle(Particle.END_ROD, x, point.getBlockY() + 2.4, z, 1, 0, 0, 0, 0);
        }
    }

    /** "a chest", "an oak fence" — readable block name with its article. */
    static String describeBlock(org.bukkit.Material type) {
        String name = type.name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
        return ("aeiou".indexOf(name.charAt(0)) >= 0 ? "an " : "a ") + name;
    }

    private static List<GridAStar.Point> flatPoints(List<Location> points) {
        List<GridAStar.Point> flat = new ArrayList<>(points.size() + 1);
        for (Location point : points) flat.add(new GridAStar.Point(point.getBlockX(), point.getBlockZ()));
        return flat;
    }

    private static void say(Player player, Session session, String text, NamedTextColor colour) {
        player.sendMessage(Component.text(BuilderNpcService.baseNameOf(session.npc) + ": ", NamedTextColor.DARK_AQUA)
                .append(Component.text(text, colour)));
    }

    private static void detail(Player player, String text) {
        player.sendMessage(Component.text("  " + text, NamedTextColor.GRAY));
    }
}
