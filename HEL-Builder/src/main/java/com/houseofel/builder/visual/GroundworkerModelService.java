package com.houseofel.builder.visual;

import com.houseofel.builder.death.DeathRecordStore;
import com.houseofel.builder.job.JobManager;
import com.houseofel.builder.job.JobTask;
import com.houseofel.builder.npc.BuilderNpcService;
import com.houseofel.builder.npc.HelperLevelService;
import com.houseofel.builder.npc.Specialization;
import com.houseofel.builder.timing.HelperTempo;
import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.event.ModelSpawnAtPlayerEvent;
import kr.toxicity.model.api.event.ModelEventListener;
import kr.toxicity.model.api.tracker.Tracker;
import kr.toxicity.model.api.data.blueprint.BlueprintAnimation;
import kr.toxicity.model.api.data.renderer.ModelRenderer;
import kr.toxicity.model.api.animation.AnimationIterator;
import kr.toxicity.model.api.animation.AnimationModifier;
import kr.toxicity.model.api.bukkit.platform.BukkitAdapter;
import kr.toxicity.model.api.tracker.EntityTracker;
import kr.toxicity.model.api.tracker.TrackerModifier;
import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.ai.event.NavigationBeginEvent;
import net.citizensnpcs.api.event.NPCDespawnEvent;
import net.citizensnpcs.api.event.NPCRemoveEvent;
import net.citizensnpcs.api.event.NPCRightClickEvent;
import net.citizensnpcs.api.event.NPCSpawnEvent;
import net.citizensnpcs.api.npc.NPC;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.geysermc.floodgate.api.FloodgateApi;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Owns packet visuals. Never replaces, scales, mounts or freezes the Citizens entity. The one thing that
 * reaches the job is the level-up hold: he stops, the job waits, and he walks on to the same place after.
 */
public final class GroundworkerModelService implements HelperVisuals, Listener, CommandExecutor {
    private final JavaPlugin plugin;
    private final BuilderNpcService npcs;
    private final HelperLevelService levels;
    private final DeathRecordStore deaths;
    private final JobManager jobs;
    private final String model;
    private final double nameHeight;
    private final GroundworkerAnimation.Speeds speeds;
    private final double stillBelow;
    private final double trudgeUpTo;
    private final float trudgeSpeed;
    private final Map<UUID, Entry> entries = new HashMap<>();
    private final BukkitTask task;
    private final GroundworkerAudience<Tracker> audience = new GroundworkerAudience<>(GroundworkerModelService::bedrock);
    private final ModelEventListener spawnListener;
    private volatile long ticks;
    private ModelRenderer playbackRenderer;
    private Map<String, BlueprintAnimation> playback;
    private boolean warned;
    private final class Entry {
        final NPC npc;
        final EntityTracker tracker;
        final TextDisplay label;
        final boolean previousNameplate;
        final GroundworkerAnimation animation;
        final GroundworkerWalk walk = new GroundworkerWalk(stillBelow, trudgeUpTo);
        Location previous;
        int stillTicks;
        int parkedTicks;
        boolean rusted;
        /** Where the job says he is going; used once, by the navigation that follows it. */
        Location headingPoint;
        double headingReach;
        Unsettled unsettled;
        /** Where the running move goes, so it can be picked up again after a celebration. */
        Location movePoint;
        double moveReach;
        LevelUpHold hold;
        /** The celebration has started, so its end is the end of the hold. */
        boolean heldClip;
        Location resume;
        /** This move needs full speed to get anywhere, whatever walk it shows. */
        boolean pushing;
        int bogged;
        /** Ticks the current clip has had a running renderer, in case its last pose is never reported. */
        int playedTicks;
        volatile long renderedAfter = Long.MAX_VALUE;
        /** The newest clip to show; a request that was never drawn is simply replaced. */
        final AtomicReference<Request> request = new AtomicReference<>();
        volatile Request playing;
        /** Touched on the renderer thread only, apart from being forgotten while nobody watches. */
        volatile GroundworkerPlayback.Pose shown;
        boolean tookControl;
        final Map<String, BlueprintAnimation> clips;
        Entry(NPC npc, EntityTracker tracker, TextDisplay label) {
            this.npc = npc; this.tracker = tracker; this.label = label;
            clips = playback;
            previousNameplate = npc.data().get(NPC.Metadata.NAMEPLATE_VISIBLE.getKey(), true);
            previous = npc.getEntity().getLocation();
            animation = new GroundworkerAnimation(clip -> play(this, clip), speeds, () -> rendered(this));
        }
    }
    private record Request(GroundworkerAnimation.Clip clip) {
        // Identity matters: replaying the same clip is a new request.
        @Override public boolean equals(Object other) { return this == other; }
        @Override public int hashCode() { return System.identityHashCode(this); }
    }
    public GroundworkerModelService(JavaPlugin plugin, BuilderNpcService npcs, HelperLevelService levels,
                                   DeathRecordStore deaths, JobManager jobs) {
        this.plugin = plugin; this.npcs = npcs; this.levels = levels; this.deaths = deaths; this.jobs = jobs;
        model = plugin.getConfig().getString("helpers.custom-model.model", "groundworker");
        speeds = new GroundworkerAnimation.Speeds(positive("animation-speed", 1.0),
                positive("walk.hustle-playback", 1.25), positive("walk.trudge-playback", 1.0));
        trudgeSpeed = positive("walk.trudge-speed", 0.5);
        double still = setting("walk.still-below", 0.5), trudge = setting("walk.trudge-up-to", 2.0);
        if (!(still >= 0) || !(trudge >= still) || !Double.isFinite(trudge)) {
            plugin.getLogger().warning("Invalid helpers.custom-model.walk distances; using 0.5 and 2.0");
            still = 0.5; trudge = 2.0;
        }
        stillBelow = still; trudgeUpTo = trudge;
        nameHeight = plugin.getConfig().getDouble("helpers.custom-model.nameplate-height", 2.6);
        // viewFilter only filters later display updates; it does NOT reject the spawn or source hiding.
        // Cancel before RenderPipeline puts a Floodgate viewer in its spawned-player map.
        spawnListener = BetterModel.eventBus().subscribe(plugin::isEnabled, ModelSpawnAtPlayerEvent.class, event -> {
            if (audience.cancelSpawn(event.getTracker(), event.getPlayer().uuid())) {
                event.setCancelled(true);
                if (plugin.getConfig().getBoolean("helpers.custom-model.debug", false))
                    plugin.getLogger().info("[groundworker-model] Bedrock spawn excluded: " + event.getPlayer().uuid());
            }
        });
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getCommand("helpermodel").setExecutor(this);
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
        plugin.getLogger().info("Groundworker custom visuals enabled; BetterModel "
                + plugin.getServer().getPluginManager().getPlugin("BetterModel").getPluginMeta().getVersion() + "; Java-only spawn gate; Bedrock retains the base entity.");
    }
    private double setting(String key, double fallback) {
        return plugin.getConfig().getDouble("helpers.custom-model." + key, fallback);
    }
    private float positive(String key, double fallback) {
        try {
            return GroundworkerAnimation.validateSpeed(setting(key, fallback));
        } catch (IllegalArgumentException ex) {
            plugin.getLogger().warning("Invalid helpers.custom-model." + key + "; using " + fallback);
            return (float) fallback;
        }
    }
    private static boolean bedrock(UUID uuid) {
        try { return FloodgateApi.getInstance().isFloodgatePlayer(uuid); }
        catch (LinkageError | IllegalStateException e) { return false; }
    }
    public void scan() {
        for (NPC npc : CitizensAPI.getNPCRegistry()) attach(npc);
    }
    private void attach(NPC npc) {
        if (!npc.isSpawned() || !npcs.isHelper(npc) || levels.specializationOf(npc) != Specialization.GROUNDWORKER)
            return;
        Entry existing = entries.get(npc.getUniqueId());
        if (existing != null && !existing.tracker.isClosed()) return;
        if (existing != null) detach(npc);
        var renderer = BetterModel.modelOrNull(model);
        if (renderer == null) {
            if (!warned) plugin.getLogger().warning("Groundworker model not loaded: " + model + "; leaving Citizens visible.");
            warned = true; return;
        }
        for (var clip : GroundworkerAnimation.Clip.values()) {
            if (renderer.animation(clip.name).isEmpty()) throw new IllegalStateException("Missing approved animation " + clip.name);
        }
        if (playbackRenderer != renderer) {
            try {
                var betterModel = plugin.getServer().getPluginManager().getPlugin("BetterModel");
                playback = GroundworkerPlayback.load(betterModel.getDataFolder().toPath()
                        .resolve("models").resolve(model + ".bbmodel"), renderer.animations(), speeds);
                playbackRenderer = renderer;
                plugin.getLogger().info("Groundworker runtime playback prepared: " + playback.size()
                        + " clips, " + speeds + ", 25ms cadence, 4-tick blends; model file read only");
            } catch (java.io.IOException | RuntimeException ex) {
                if (!warned) plugin.getLogger().log(java.util.logging.Level.SEVERE,
                        "Cannot prepare Groundworker runtime playback; leaving Citizens visible", ex);
                warned = true; return;
            }
        }
        if (!(npc.getEntity() instanceof LivingEntity living)) return;
        EntityTracker tracker = renderer.create(BukkitAdapter.adapt(living),
                new TrackerModifier(false, false, false), t -> {
                    // This callback runs before registry refreshSpawn(), covering players already nearby.
                    audience.attach(t);
                    t.handleCloseEvent((closed, reason) -> audience.detach(closed));
                });
        // No hitbox tags exist in the approved asset. Reject rather than silently change collision/pathing.
        if (tracker.bone("groundworker") == null || tracker.bone("shovel_motion") == null) {
            tracker.close(); throw new IllegalStateException("BetterModel did not retain both approved root bones");
        }
        TextDisplay label = living.getWorld().spawn(living.getLocation().add(0, nameHeight, 0), TextDisplay.class, d -> {
            // Opt in Java viewers before tracking; Bedrock already renders the native villager name.
            d.setVisibleByDefault(false);
            d.text(Component.text(npc.getName())); d.setBillboard(Display.Billboard.CENTER);
            d.setPersistent(false); d.setInvulnerable(true); d.setGravity(false);
            d.setShadowed(true); d.setSeeThrough(false);
            d.addScoreboardTag("hel-groundworker-nameplate");
            d.removeScoreboardTag("hoel-groundworker-nameplate");
        });
        Entry entry = new Entry(npc, tracker, label);
        entries.put(npc.getUniqueId(), entry);
        for (Player viewer : plugin.getServer().getOnlinePlayers()) updateNameplate(viewer, label);
        npc.data().set(NPC.Metadata.NAMEPLATE_VISIBLE.getKey(), false);
        plugin.getLogger().info("Attached Groundworker model to NPC #" + npc.getId() + " (" + living.getType()
                + "), roots=" + tracker.bones().size() + " bones; Citizens type/hitbox/pathing untouched.");
    }
    private void updateNameplate(Player viewer, TextDisplay label) {
        if (audience.showRaisedNameplate(viewer.getUniqueId())) viewer.showEntity(plugin, label);
        else viewer.hideEntity(plugin, label);
    }
    private void refreshNameplates(Player viewer) {
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!viewer.isOnline()) return;
            for (Entry entry : entries.values()) updateNameplate(viewer, entry.label);
        });
    }
    @EventHandler(priority = EventPriority.MONITOR)
    public void join(PlayerJoinEvent event) { refreshNameplates(event.getPlayer()); }
    @EventHandler(priority = EventPriority.MONITOR)
    public void changedWorld(PlayerChangedWorldEvent event) { refreshNameplates(event.getPlayer()); }
    private void detach(NPC npc) {
        Entry e = entries.remove(npc.getUniqueId());
        if (e == null) return;
        e.tracker.close(); e.label.remove();
        npc.data().set(NPC.Metadata.NAMEPLATE_VISIBLE.getKey(), e.previousNameplate);
    }
    private void tick() {
        ticks++;
        if (ticks % 20 == 0) scan(); // self-heal for assigned-after-spawn NPCs and model reloads
        for (Entry e : java.util.List.copyOf(entries.values())) {
            if (!e.npc.isSpawned() || e.tracker.isClosed()) { detach(e.npc); continue; }
            Location at = e.npc.getEntity().getLocation();
            // Over the ground only: hopping up a block is not distance walked.
            double moved = at.getWorld() == e.previous.getWorld()
                    ? Math.hypot(at.getX() - e.previous.getX(), at.getZ() - e.previous.getZ()) : 0;
            boolean teleported = at.getWorld() != e.previous.getWorld() || moved >= 1 || at.getY() - e.previous.getY() > 1.5;
            e.previous = at;
            hold(e, moved, teleported);
            GroundworkerWalk.Gait gait = e.hold != null ? GroundworkerWalk.Gait.NONE : gait(e, moved);
            e.label.teleport(at.clone().add(0, nameHeight, 0));
            e.label.text(Component.text(e.npc.getName()));
            // Title changes may restore the original plate; suppress it while our higher plate exists.
            e.npc.data().set(NPC.Metadata.NAMEPLATE_VISIBLE.getKey(), false);
            if (e.tracker.isScheduled()) e.playedTicks++;
            boolean session = working(e);
            boolean rusted = ticks % 20 == 0 ? deaths.rustFor(e.npc.getUniqueId()) != null : e.rusted;
            e.rusted = rusted;
            e.animation.tick(ticks, session, gait, rusted);
            if (e.hold != null && e.heldClip && !e.animation.celebrating()) letGo(e, true);
        }
    }
    private void hold(Entry e, double moved, boolean teleported) {
        var body = e.npc.getEntity();
        boolean inFluid = body.isInWater() || body.isInLava();
        JobTask job = running(e);
        if (e.hold == null) {
            if (!LevelUpHold.mayStart(e.animation.wantsCelebration(), inFluid, job != null && job.mustFinishFirst())) return;
            long clips = 0;
            for (var clip : new GroundworkerAnimation.Clip[]{GroundworkerAnimation.Clip.STOW, GroundworkerAnimation.Clip.DRAW,
                    GroundworkerAnimation.Clip.LEVELUP, GroundworkerAnimation.Clip.RECOVER, GroundworkerAnimation.Clip.STOW})
                clips += speeds.ticks(clip);
            e.hold = new LevelUpHold(job, ticks, clips + 240);
            e.heldClip = false;
            e.resume = null;
            e.walk.end();
        }
        var navigator = e.npc.getNavigator();
        if (navigator.isNavigating()) {
            Location goal = navigator.getTargetAsLocation();
            if (goal != null) e.resume = goal.clone();
            navigator.cancelNavigation();
        }
        switch (e.hold.tick(ticks, job, teleported || inFluid, moved < 0.003 && body.isOnGround())) {
            case PLAY -> { e.heldClip = true; e.animation.celebrate(); }
            case CUT -> {
                // Water before he even began: the level keeps waiting until he is out of it.
                boolean later = !e.heldClip && inFluid && !teleported;
                letGo(e, inFluid && !teleported);
                if (later) e.animation.levelUp();
            }
            case STUCK -> {
                plugin.getLogger().warning("Level-up of NPC #" + e.npc.getId() + " did not finish (" + e.animation.clip() + "); letting him go.");
                letGo(e, true);
            }
            default -> { }
        }
    }
    /** @param walkOn the job goes on as before, so he picks his walk up again */
    private void letGo(Entry e, boolean walkOn) {
        Location goal = e.resume;
        e.hold = null;
        e.resume = null;
        e.animation.stopCelebrating();
        if (!walkOn || goal == null || goal.getWorld() != e.npc.getEntity().getWorld()) return;
        if (e.movePoint != null) { e.headingPoint = e.movePoint; e.headingReach = e.moveReach; }
        e.npc.getNavigator().setTarget(goal);
    }
    @Override public boolean holding(NPC npc) {
        Entry e = entries.get(npc.getUniqueId());
        return e != null && e.hold != null;
    }
    @Override public void release(NPC npc) {
        Entry e = entries.get(npc.getUniqueId());
        if (e != null && e.hold != null) letGo(e, false);
    }
    /** The walk he is showing now. His feet only move while Citizens is really walking him somewhere. */
    private GroundworkerWalk.Gait gait(Entry e, double moved) {
        if (!e.npc.getNavigator().isNavigating()) {
            // The jobs may re-ask for a path that was slow to engage; past that the move is over.
            if (++e.parkedTicks > 30) e.walk.end();
            return GroundworkerWalk.Gait.NONE;
        }
        e.parkedTicks = 0;
        if (!settled(e)) return GroundworkerWalk.Gait.NONE;
        e.stillTicks = moved > 0.01 ? 0 : e.stillTicks + 1;
        // More than a block in one tick is a teleport, not a step.
        if (moved < 1 && e.walk.travelled(moved)) pace(e);
        // Trudge speed barely moves him in water (or soul sand, or snow), and the jobs give up on a
        // block after 60 ticks without progress. The ground slows him enough by itself there.
        e.bogged = moved < 0.02 ? e.bogged + 1 : 0;
        if (!e.pushing && e.walk.gait() == GroundworkerWalk.Gait.TRUDGE && (e.npc.getEntity().isInWater() || e.bogged > 15)) {
            e.pushing = true;
            pace(e);
        }
        return e.stillTicks > 4 ? GroundworkerWalk.Gait.NONE : e.walk.gait();
    }
    /** Local parameters only: Citizens copies them fresh for every navigation. */
    private void pace(Entry e) {
        e.npc.getNavigator().getLocalParameters().speedModifier(e.walk.gait() == GroundworkerWalk.Gait.TRUDGE && !e.pushing
                ? trudgeSpeed : HelperTempo.walkSpeedFor(levels.levelOf(e.npc)));
    }
    @EventHandler(priority = EventPriority.MONITOR)
    public void navigate(NavigationBeginEvent event) {
        NPC npc = event.getNPC();
        Entry e = entries.get(npc.getUniqueId());
        Location goal = event.getNavigator().getTargetAsLocation();
        if (e == null || goal == null || !npc.isSpawned()) return;
        Location point = e.headingPoint == null ? goal : e.headingPoint;
        double reach = e.headingPoint == null ? 0 : e.headingReach;
        e.headingPoint = null;
        e.movePoint = point.clone();
        e.moveReach = reach;
        e.stillTicks = e.parkedTicks = 0;
        e.unsettled = null;
        e.bogged = 0;
        e.pushing = npc.getEntity().isInWater();
        if (!e.walk.continues(goal.toVector())) {
            Unsettled move = new Unsettled(npc.getEntity().getLocation().toVector(), point.toVector(), reach, working(e), ticks);
            e.walk.begin(goal.toVector(), GroundworkerWalk.distance(move.from, null, move.point, reach), move.working);
            // Citizens finds the route on its next update; only then is the real distance known.
            if (event.getNavigator().getPathStrategy() != null && event.getNavigator().getPathStrategy().getPath() != null)
                e.unsettled = move;
        }
        pace(e);
    }
    private boolean working(Entry e) { return running(e) != null; }
    private JobTask running(Entry e) {
        JobTask job = jobs.find(e.npc.getId());
        return job == null || job.isPaused() ? null : job;
    }
    /** A move whose route is not known yet. */
    private record Unsettled(Vector from, Vector point, double reach, boolean working, long since) {}
    /** Chooses the walk from the real route. False while it is still unknown: no walk is shown until then. */
    private boolean settled(Entry e) {
        Unsettled move = e.unsettled;
        if (move == null) return true;
        var strategy = e.npc.getNavigator().getPathStrategy();
        var route = new java.util.ArrayList<Vector>();
        if (strategy != null && strategy.getPath() != null)
            // Route points are block corners; he walks through the middle of the blocks.
            for (Vector node : strategy.getPath()) route.add(new Vector(node.getBlockX() + 0.5, node.getY(), node.getBlockZ() + 0.5));
        if (route.isEmpty() && ticks - move.since < 4) return false;
        e.unsettled = null;
        double distance = GroundworkerWalk.distance(move.from, route, move.point, move.reach);
        e.walk.settle(distance, move.working);
        pace(e);
        return true;
    }
    private boolean rendered(Entry e) {
        // Nobody is watching: the renderer is asleep and will never report, so the clock decides.
        if (!e.tracker.isScheduled()) return true;
        return ticks >= e.renderedAfter || e.playedTicks > speeds.ticks(e.animation.clip()) + 40;
    }
    private void play(Entry e, GroundworkerAnimation.Clip clip) {
        var next = new Request(clip);
        e.playing = next;
        e.renderedAfter = Long.MAX_VALUE;
        e.playedTicks = 0;
        if (!e.tracker.isScheduled()) e.shown = null; // nobody saw that pose, so nothing to blend from
        // The renderer thread owns the pose, so it also does the switch. One queued task at a time.
        if (e.request.getAndSet(next) == null) e.tracker.task(() -> {
            try { show(e, e.request.getAndSet(null)); }
            catch (RuntimeException | LinkageError ex) { // would silently end the renderer's own timer
                plugin.getLogger().log(java.util.logging.Level.SEVERE, "Cannot show " + clip.name + " for NPC #" + e.npc.getId(), ex);
            }
        });
        if (plugin.getConfig().getBoolean("helpers.custom-model.debug", false))
            plugin.getLogger().info("[groundworker-model] NPC #" + e.npc.getId() + " -> " + clip.name);
    }
    private static final String MAIN = "hel_main", BLEND = "hel_blend";
    /** Runs inside a renderer tick, right before the next frame is drawn. */
    private void show(Entry e, Request next) {
        var clip = next.clip();
        var source = e.clips.get(clip.name);
        var prepared = GroundworkerPlayback.observed(source, MAIN, frame -> e.shown = new GroundworkerPlayback.Pose(source, frame));
        if (!clip.loop) prepared = GroundworkerPlayback.onLastPose(prepared, () -> {
            // Allow one server tick for the final display interpolation, then transition immediately.
            if (e.playing == next) e.renderedAfter = ticks + 1;
        });
        var blend = e.shown == null ? null : GroundworkerPlayback.blend(e.shown, source, BLEND);
        // Every stop or start would otherwise draw a frame of its own, in between poses.
        e.tracker.pause(true);
        try {
            if (!e.tookControl) {
                e.tookControl = true; // BetterModel starts these by itself once
                for (String own : new String[]{"idle", "walk", "idle_fly", "walk_fly"}) e.tracker.stopAnimation(own);
            }
            e.tracker.stopAnimation(BLEND);
            e.tracker.stopAnimation(MAIN);
            // Timed clips run once and hold their final pose until the controller releases it.
            // This avoids a reset between the engine's 25ms clock and the server's 50ms clock.
            boolean started = e.tracker.animate(prepared, AnimationModifier.builder().start(0).end(0).priority(100).speed(1)
                    .type(clip.loop ? AnimationIterator.Type.LOOP : AnimationIterator.Type.HOLD_ON_LAST).build());
            if (!started) plugin.getLogger().warning("Cannot play " + clip.name + " for NPC #" + e.npc.getId());
            if (blend != null) e.tracker.animate(
                    GroundworkerPlayback.observed(blend, BLEND, frame -> e.shown = new GroundworkerPlayback.Pose(blend, frame)),
                    AnimationModifier.builder().start(0).end(0).priority(200).speed(1).type(AnimationIterator.Type.PLAY_ONCE).build());
        } finally {
            e.tracker.pause(false);
        }
    }
    @Override public void levelUp(NPC npc) {
        Entry e = entries.get(npc.getUniqueId()); if (e != null) e.animation.levelUp();
    }
    @Override public void placed(NPC npc) {
        Entry e = entries.get(npc.getUniqueId()); if (e != null) e.animation.place();
    }
    @Override public void working(NPC npc) {
        Entry e = entries.get(npc.getUniqueId());
        if (e == null) return;
        e.walk.end();
        e.animation.working();
    }
    @Override public void heading(NPC npc, Location point, double reach) {
        Entry e = entries.get(npc.getUniqueId());
        if (e == null) return;
        e.headingPoint = point.clone(); e.headingReach = reach;
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void spawn(NPCSpawnEvent event) { plugin.getServer().getScheduler().runTask(plugin, () -> attach(event.getNPC())); }
    @EventHandler(priority = EventPriority.MONITOR) public void despawn(NPCDespawnEvent event) { detach(event.getNPC()); }
    @EventHandler(priority = EventPriority.MONITOR) public void remove(NPCRemoveEvent event) { detach(event.getNPC()); }
    @EventHandler(priority = EventPriority.MONITOR) public void chunk(ChunkLoadEvent event) {
        plugin.getServer().getScheduler().runTask(plugin, this::scan);
    }
    @EventHandler(priority = EventPriority.MONITOR)
    public void greet(NPCRightClickEvent event) {
        Entry e = entries.get(event.getNPC().getUniqueId()); if (e != null) e.animation.greet();
    }
    @Override public void close() {
        task.cancel();
        for (Entry e : java.util.List.copyOf(entries.values())) detach(e.npc);
        spawnListener.unregister();
        audience.clear();
    }
    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (sender instanceof org.bukkit.entity.Player && !sender.hasPermission("houseofel.builder.modeltest")) {
            sender.sendMessage("You do not have houseofel.builder.modeltest."); return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("status")) {
            sender.sendMessage("Groundworker model=" + model + "; " + speeds + "; attached=" + entries.size() + "; Java-only visuals");
            for (Entry e : entries.values()) {
                sender.sendMessage("NPC #" + e.npc.getId() + " " + e.npc.getName()
                        + ": " + e.animation.clip() + "; shovel " + (e.animation.drawn() ? "in hands" : "on back") + "; viewer scheduler=" + e.tracker.isScheduled()
                        + "; source invisible=" + ((LivingEntity) e.npc.getEntity()).isInvisible());
                for (var viewer : plugin.getServer().getOnlinePlayers()) {
                    if (viewer.getWorld() != e.npc.getEntity().getWorld()) continue;
                    sender.sendMessage("  " + viewer.getName() + ": bedrock=" + bedrock(viewer.getUniqueId())
                            + "; model spawned=" + e.tracker.isSpawned(viewer.getUniqueId())
                            + "; raised nameplate=" + viewer.canSee(e.label));
                }
            }
            return true;
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("play")) {
            try {
                int id = Integer.parseInt(args[1]);
                Entry e = entries.values().stream().filter(v -> v.npc.getId() == id).findFirst().orElse(null);
                if (e == null) { sender.sendMessage("No attached Groundworker #" + id); return true; }
                var clip = java.util.Arrays.stream(GroundworkerAnimation.Clip.values())
                        .filter(c -> c.name.equals(args[2])).findFirst().orElseThrow();
                e.animation.preview(clip);
                sender.sendMessage("Visual preview: " + clip.name + " on NPC #" + id + " (no level changes)");
            } catch (IllegalArgumentException ex) { sender.sendMessage("Unknown NPC id or clip."); }
            return true;
        }
        sender.sendMessage("/helpermodel status | /helpermodel play <npcId> <clip>"); return true;
    }
}
