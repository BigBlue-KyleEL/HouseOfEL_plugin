package com.houseofel.blueprint;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.logging.Level;

/**
 * "Java controls, Bedrock follows": when Kyle shares tile schematics through Syncmatica, Bedrock
 * players get each tile's HoloPrint hologram at the same place.
 *
 * SyncmaticaPaper has no API/events, so this polls plugins/SyncmaticaPaper/placements.json every 2 s.
 * Every shared tile is active at once, each with its own carrier. The list goes into
 * plugins/HEL-Blueprint/active.json, which the HEL-BlueprintExt Geyser extension reads to (a) send every
 * active tile's pack to joining Bedrock players and (b) show each carrier text_display as houseofel:blueprint.
 * No classes are shared between the two. tiles.json is re-read whenever it changes (same poll), so a tile the
 * share-sync watcher adds turns on by itself if it is already shared.
 *
 * Bedrock builders control their own view of each hologram (layer, opacity, on/off) with /blueprint
 * (a tap menu) or its subcommands; a control acts on the tile they are inside, else the nearest active one.
 * Views go into plugins/HEL-Blueprint/views.json; the extension sends each player's view to their own copy of
 * that tile's hologram. Java players use Litematica instead. Near a hologram they can also use HoloPrint-style
 * items (see {@link ItemControls}).
 */
public final class HELBlueprint extends JavaPlugin implements Listener {

    private static final String PERMISSION = "hel.blueprint.admin";
    private static final String VIEW_PERMISSION = "hel.blueprint.view";
    private static final String RELOAD_PERMISSION = "hel.blueprint.reload";
    private static final long POLL_TICKS = 40L;
    /** Layer range when no tile is active (a full world height); clamped to the real tile once one is. */
    private static final int NO_TILE_HEIGHT = 384;

    private Path placementsFile;
    private Path tilesFile;
    private Path activeFile;
    private Path viewsFile;
    private ViewStore views = new ViewStore();
    private BlueprintForm form;
    private ItemControls itemControls;

    private TileCatalog catalog = TileCatalog.EMPTY;
    private final BlueprintSelector selector = new BlueprintSelector();
    /** Tile id -> its carrier. */
    private final Map<String, BlueprintCarrier> carriers = new LinkedHashMap<>();
    private ActiveState state = ActiveState.NONE;
    private BlueprintSelector.Decision lastDecision;
    private boolean floodgate;
    /** Bedrock players who get no blueprints, or only skip-allow-tiles. Startup only, like the extension's. */
    private SkipRule skip = SkipRule.NONE;
    /** Bedrock player -> packs (packKey) their session has: those active when they joined, plus ones they were told about. */
    private final Map<UUID, Set<String>> packsSeen = new HashMap<>();

    // Poll bookkeeping (async thread writes, main thread reads for /blueprint status).
    private volatile long lastMtime = -1;
    private volatile long lastSize = -1;
    private volatile String lastParseError;
    private volatile Instant lastRead;
    private int missingPolls;
    private boolean missingHandled;
    private final Set<String> worldWarned = new HashSet<>();
    /** Tiles already reported as "slot pool full" (cleared once they get a slot or end). */
    private final Set<String> slotWarned = new HashSet<>();
    private TilesWatcher tilesWatcher;
    /** One tappable name-tag marker per active build (Bedrock only); tapping it opens that build's menu. */
    private BlueprintMarkers markers;
    /** A tap often arrives as two events (both hands, interact + interact-at, or a hit); one menu per tap. */
    private final ItemControls.Debounce markerTaps = new ItemControls.Debounce(300);
    /** Live wrong-block outlines for Bedrock viewers (null without Floodgate). */
    private WrongBlocks wrongBlocks;

    @Override
    public void onEnable() {
        Path data = getDataFolder().toPath();
        tilesFile = data.resolve("tiles.json");
        activeFile = data.resolve("active.json");
        viewsFile = data.resolve("views.json");
        placementsFile = getDataFolder().getParentFile().toPath().resolve("SyncmaticaPaper").resolve("placements.json");
        if (!Files.exists(tilesFile)) {
            saveResource("tiles.json", false);
        }
        saveDefaultConfig();
        tilesWatcher = new TilesWatcher(tilesFile, getLogger()::warning);
        floodgate = Bukkit.getPluginManager().getPlugin("floodgate") != null;
        if (!floodgate) {
            getLogger().warning("Floodgate not found: no player counts as Bedrock, so nobody will see the blueprints.");
        } else {
            form = new BlueprintForm(this);
            skip = SkipRule.of(getConfig().getStringList("skip-devices"), getConfig().getStringList("skip-players"),
                    getConfig().getStringList("skip-allow-tiles"));
            for (String device : skip.unknown(FloodgateCheck.allDeviceNames())) {
                getLogger().warning("config.yml: skip-devices: unknown device '" + device + "'");
            }
            getLogger().info("No blueprints for devices " + skip.devices()
                    + (skip.players().isEmpty() ? "" : " and players " + skip.players())
                    + (skip.allowTiles().isEmpty() ? "" : ", except " + skip.allowTiles()));
        }
        markers = new BlueprintMarkers(new MarkerEntities(this));
        int leftovers = markers.removeLeftovers();
        if (leftovers > 0) {
            getLogger().info("Removed " + leftovers + " leftover blueprint marker(s)");
        }
        loadTiles();
        restoreState();
        try {
            views = ViewStore.read(viewsFile);
        } catch (IOException | RuntimeException e) {
            getLogger().warning("Could not read " + viewsFile + " (" + e.getMessage() + "); everyone starts on the default view");
        }

        PluginCommand command = Objects.requireNonNull(getCommand("blueprint"));
        command.setExecutor(this);
        command.setTabCompleter(this);
        Bukkit.getPluginManager().registerEvents(this, this);
        if (floodgate) {
            itemControls = new ItemControls(this, itemSettings());
            Bukkit.getPluginManager().registerEvents(itemControls, this);
            wrongBlocks = new WrongBlocks(this);
            wrongBlocks.settings(wrongBlockSettings());
            Bukkit.getPluginManager().registerEvents(wrongBlocks, this);
        }

        Bukkit.getScheduler().runTaskTimerAsynchronously(this, this::pollAsync, 20L, POLL_TICKS);
        Bukkit.getScheduler().runTaskTimer(this, this::reconcile, 60L, POLL_TICKS);
        getLogger().info("Watching " + placementsFile + " and " + tilesFile + " (" + catalog.size() + " tiles known)");
    }

    @Override
    public void onDisable() {
        if (wrongBlocks != null) {
            wrongBlocks.stop();
        }
        carriers.values().forEach(BlueprintCarrier::remove);
        carriers.clear();
        if (markers != null) {
            markers.removeAll();
        }
        // Keep the tiles so a restart keeps their "since"; the carriers themselves are gone.
        if (!state.isEmpty()) {
            writeState(state.withoutCarriers());
        }
    }

    // ------------------------------------------------------------------ files

    /** Main thread: startup and /blueprint reload. */
    private boolean loadTiles() {
        TileCatalog next = tilesWatcher.load();
        if (next == null) {
            return false;
        }
        setCatalog(next, false);
        return true;
    }

    /** Main thread. */
    private void setCatalog(TileCatalog next, boolean auto) {
        TileCatalog before = catalog;
        catalog = next;
        if (wrongBlocks != null) {
            wrongBlocks.clearDesigns();   // a re-share writes a new design file name
        }
        for (String problem : next.problems()) {
            getLogger().warning("tiles.json: skipped " + problem);
        }
        if (auto) {
            List<String> added = next.tiles().keySet().stream().filter(id -> before.get(id) == null).toList();
            getLogger().info("tiles.json changed: " + next.size() + " tiles"
                    + (added.isEmpty() ? "" : ", new: " + String.join(", ", added)));
        }
    }

    /** Reads the last active.json (either format) so tiles that are still shared keep their "since". */
    private void restoreState() {
        if (!Files.exists(activeFile)) {
            writeState(ActiveState.NONE);
            return;
        }
        try {
            ActiveState restored = ActiveState.read(activeFile).withoutCarriers();
            if (!restored.isEmpty()) {
                getLogger().info("Last active blueprints: " + String.join(", ", ids(restored)) + " (kept if still shared)");
            }
            writeState(restored);   // also rewrites an old single-tile file in the list format
        } catch (IOException | RuntimeException e) {
            getLogger().warning("Could not read " + activeFile + " (" + e.getMessage() + "); starting with no blueprint");
            writeState(ActiveState.NONE);
        }
    }

    private static List<String> ids(ActiveState s) {
        return s.tiles().stream().map(ActiveState.Entry::tile).toList();
    }

    /** Every tile in active.json gets a pool slot; tiles the pool can't fit are left out and reported once. */
    private ActiveState slotted(ActiveState next) {
        ActiveState.Slotted r = next.withSlots(slotPoolSize());
        slotWarned.retainAll(r.skipped());
        for (String id : r.skipped()) {
            if (slotWarned.add(id)) {
                BlueprintSelector.Active a = selector.active(id);
                warn(a == null ? null : a.placement(), "All " + slotPoolSize() + " blueprint slots are in use, so " + id
                        + " is not shown to Bedrock players. Unshare a tile, or raise slot-pool-size (in config.yml"
                        + " and the extension's config.properties) and restart.");
            }
        }
        return r.state();
    }

    int slotPoolSize() {
        return Math.max(1, getConfig().getInt("slot-pool-size", 32));
    }

    private void writeState(ActiveState next) {
        next = slotted(next);
        state = next;
        try {
            next.write(activeFile);
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "Could not write " + activeFile, e);
        }
    }

    /** Async, every 2 s: tiles.json and placements.json; applies on the main thread when either changed. */
    private void pollAsync() {
        TileCatalog newCatalog = tilesWatcher.poll();
        List<Placement> newPlacements = pollPlacements();
        if (newCatalog == null && newPlacements == null) {
            return;
        }
        Bukkit.getScheduler().runTask(this, () -> {
            if (newCatalog != null) {
                setCatalog(newCatalog, true);
            }
            apply(newPlacements != null ? newPlacements : selector.lastPlacements());
        });
    }

    /** The new placements when placements.json changed (empty once it's gone), else null. Retries a file mid-write. */
    private List<Placement> pollPlacements() {
        try {
            if (!Files.exists(placementsFile)) {
                // Two misses in a row, so a replace-by-rename in progress doesn't clear the tiles.
                if (++missingPolls >= 2 && !missingHandled) {
                    missingHandled = true;
                    lastMtime = -1;
                    return List.of();
                }
                return null;
            }
            missingPolls = 0;
            missingHandled = false;
            long mtime = Files.getLastModifiedTime(placementsFile).toMillis();
            long size = Files.size(placementsFile);
            if (mtime == lastMtime && size == lastSize) {
                return null;
            }
            PlacementsParser.Result result = PlacementsParser.parse(Files.readString(placementsFile, StandardCharsets.UTF_8));
            if (!result.ok()) {
                if (!Objects.equals(result.error(), lastParseError)) {
                    getLogger().info("placements.json not readable yet (" + result.error() + "); retrying");
                }
                lastParseError = result.error();
                return null;
            }
            lastParseError = null;
            lastMtime = mtime;
            lastSize = size;
            lastRead = Instant.now();
            if (result.skipped() > 0) {
                getLogger().warning("placements.json: skipped " + result.skipped() + " malformed placement(s)");
            }
            return result.placements();
        } catch (IOException e) {
            getLogger().fine("placements.json read failed: " + e.getMessage());
            return null;
        }
    }

    // ------------------------------------------------------------------ main-thread logic

    private void apply(List<Placement> placements) {
        BlueprintSelector.Decision d = selector.update(placements, catalog);
        lastDecision = d;
        if (d.changed() || !d.warnings().isEmpty()) {
            announce(d);
        }
        reconcile();
    }

    private void announce(BlueprintSelector.Decision d) {
        ActiveState next = state;
        List<Tile> tell = new ArrayList<>();
        for (String id : d.ended()) {
            BlueprintCarrier c = carriers.remove(id);
            if (c != null) {
                c.remove();
            }
            next = next.without(id);
            worldWarned.remove(id);
            slotWarned.remove(id);
            if (wrongBlocks != null) {
                wrongBlocks.forget(id);
            }
            getLogger().info("Blueprint ended: " + id);
            toAdmins(null, "Blueprint " + id + " was taken down.", NamedTextColor.YELLOW);
            toViewers(id, "The blueprint " + id + " was taken down.");
        }
        for (Tile tile : d.redefined()) {
            BlueprintCarrier c = carriers.get(tile.id());
            if (c != null) {
                c.remove();   // reconcile respawns it at the new box
            }
            next = next.with(entry(tile, null, next.entry(tile.id())));
            getLogger().info("tiles.json changed " + tile.id() + "; hologram now at " + tile.originText()
                    + " with pack " + tile.pack());
            noPackWarning(tile);
            tell.add(tile);   // only players without this pack version are told
        }
        for (Tile tile : d.started()) {
            Placement p = selector.active(tile.id()).placement();
            next = next.with(entry(tile, null, next.entry(tile.id())));
            getLogger().info("Blueprint active: " + tile.id() + " (shared by " + p.ownerName()
                    + ", " + p.fileName() + " at " + p.originText() + ")");
            toAdmins(p, "Blueprint " + tile.id() + " is now active for Bedrock players.", NamedTextColor.GREEN);
            noPackWarning(tile);
            tell.add(tile);
        }
        for (Tile tile : d.moved()) {
            Placement p = selector.active(tile.id()).placement();
            BlueprintCarrier c = carriers.get(tile.id());
            if (c != null && c.entity() != null
                    && !Objects.equals(c.entity().getWorld().getKey().toString(), p.dimension())) {
                c.remove();
            }
        }
        for (Map.Entry<String, List<String>> e : d.warnings().entrySet()) {
            BlueprintSelector.Active a = selector.active(e.getKey());
            for (String w : e.getValue()) {
                warn(a == null ? null : a.placement(), w);
            }
        }
        if (!next.equals(state)) {
            writeState(next);
        }
        tell.forEach(this::tellRejoin);   // after the write, so the tile's slot is known
    }

    /** A fresh entry for this tile that keeps the previous entry's "since" and slot. */
    private static ActiveState.Entry entry(Tile tile, String carrierUuid, ActiveState.Entry prev) {
        return ActiveState.Entry.of(tile, carrierUuid, since(prev), prev == null ? null : prev.slot());
    }

    /** Keep the restored/previous "since" for a tile that was already listed. */
    private static Instant since(ActiveState.Entry prev) {
        if (prev != null && prev.since() != null) {
            try {
                return Instant.parse(prev.since());
            } catch (RuntimeException ignored) {
                // hand-edited; start fresh
            }
        }
        return Instant.now();
    }

    private void noPackWarning(Tile tile) {
        if (tile.pack() == null) {
            BlueprintSelector.Active a = selector.active(tile.id());
            warn(a == null ? null : a.placement(), tile.id() + " has no pack in tiles.json, so Bedrock players won't see it.");
        }
    }

    /**
     * Which pack (and version, in which slot) a tile needs; a session that loaded this key at join already has the
     * hologram. Null when the tile has no pack or no slot (nothing to see).
     */
    static String packKey(Tile tile, ActiveState.Entry entry) {
        Integer slot = entry == null ? null : entry.slot();
        return tile.pack() == null || slot == null ? null : tile.pack() + "|" + tile.packUuid() + "|" + slot;
    }

    /** Bedrock packs only load at join: tell each online Bedrock player once that this tile needs a rejoin. */
    private void tellRejoin(Tile tile) {
        String key = packKey(tile, state.entry(tile.id()));
        if (key == null) {
            return;
        }
        Component line = Component.text("[Blueprint] ", NamedTextColor.GOLD)
                .append(Component.text("New blueprint: " + tile.id() + " — rejoin to see it.", NamedTextColor.AQUA));
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (sees(player, tile.id()) && packsSeen.computeIfAbsent(player.getUniqueId(), k -> new HashSet<>()).add(key)) {
                player.sendMessage(line);
            }
        }
    }

    /** Main thread, every 2 s and after each change: one live carrier per active tile, none for others. */
    private void reconcile() {
        Set<String> activeIds = new HashSet<>();
        selector.active().forEach(a -> activeIds.add(a.tile().id()));
        carriers.entrySet().removeIf(e -> {
            if (!activeIds.contains(e.getKey())) {
                e.getValue().remove();
                return true;
            }
            return false;
        });
        ActiveState next = state;
        if (lastDecision != null) {   // before the first read, keep the restored list as it is
            for (String id : ids(state)) {
                if (!activeIds.contains(id)) {
                    next = next.without(id);
                }
            }
        }
        for (BlueprintSelector.Active a : selector.active()) {
            if (next.entry(a.tile().id()) == null) {
                next = next.with(ActiveState.Entry.of(a.tile(), null, Instant.now(), null));
            }
        }
        next = slotted(next);   // a tile the pool can't fit drops out here and gets no carrier
        for (BlueprintSelector.Active a : selector.active()) {
            Tile tile = a.tile();
            Placement p = a.placement();
            ActiveState.Entry entry = next.entry(tile.id());
            if (entry == null) {
                BlueprintCarrier stale = carriers.remove(tile.id());
                if (stale != null) {
                    stale.remove();
                }
                continue;
            }
            World world = world(p.dimension());
            if (world == null) {
                if (worldWarned.add(tile.id())) {
                    warn(p, "No loaded world for " + p.dimension() + "; can't place the " + tile.id() + " blueprint.");
                }
                continue;
            }
            worldWarned.remove(tile.id());
            BlueprintCarrier carrier = carriers.computeIfAbsent(tile.id(), k -> new BlueprintCarrier(this));
            boolean spawned = false;
            if (!carrier.isAliveIn(world)) {
                carrier.spawn(tile, world);
                spawned = true;
            }
            String uuid = carrier.uuid().toString();
            if (!uuid.equals(entry.carrierUuid())) {
                next = next.with(entry.withCarrier(uuid));
            }
            if (spawned) {
                // active.json must name the carrier before any Bedrock client gets its spawn packet.
                writeState(next);
                int shown = 0;
                for (Player player : Bukkit.getOnlinePlayers()) {
                    if (sees(player, tile.id())) {
                        carrier.showTo(player);
                        shown++;
                    }
                }
                getLogger().info("Carrier for " + tile.id() + " (slot " + entry.slot() + ") at " + (int) tile.centreX() + " " + (int) tile.centreY() + " "
                        + (int) tile.centreZ() + " in " + p.dimension() + " (" + uuid + "), shown to "
                        + shown + " Bedrock player(s)");
            }
        }
        if (!next.equals(state)) {
            writeState(next);
        }
        markers.reconcile(markerSpecs(selector.active(), state), viewers());
    }

    /**
     * The marker each slotted active build should have: at the share's placement origin from placements.json (the
     * corner Kyle lined it up from, also for rotated shares, whose tile box starts elsewhere), named after the share.
     */
    static Map<String, BlueprintMarkers.Spec> markerSpecs(Collection<BlueprintSelector.Active> active, ActiveState state) {
        Map<String, BlueprintMarkers.Spec> out = new LinkedHashMap<>();
        for (BlueprintSelector.Active a : active) {
            if (state.entry(a.tile().id()) == null) {
                continue;   // not shown to Bedrock (slot pool full)
            }
            Placement p = a.placement();
            String name = p.displayName() == null || p.displayName().isBlank() ? a.tile().id() : p.displayName();
            out.put(a.tile().id(), new BlueprintMarkers.Spec(a.tile().id(), name, p.dimension(), p.x(), p.y(), p.z()));
        }
        return out;
    }

    private List<BlueprintMarkers.Viewer> viewers() {
        List<BlueprintMarkers.Viewer> out = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            out.add(viewer(p));
        }
        return out;
    }

    private BlueprintMarkers.Viewer viewer(Player p) {
        return new BlueprintMarkers.Viewer(p.getUniqueId(), tileId -> sees(p, tileId));
    }

    /** The active builds this player gets: all on Bedrock, only skip-allow-tiles when skipped, none on Java. */
    Collection<BlueprintSelector.Active> visibleBuilds(Player player) {
        return visible(selector.active(), isBedrock(player), isSkipped(player), skip);
    }

    /** Pure part of {@link #visibleBuilds}. */
    static Collection<BlueprintSelector.Active> visible(Collection<BlueprintSelector.Active> active, boolean bedrock,
                                                        boolean skipped, SkipRule skip) {
        if (!bedrock) {
            return List.of();
        }
        return skipped ? active.stream().filter(a -> skip.allows(a.tile().id())).toList() : active;
    }

    /** The build's design file name from tiles.json (in {@link #designsDir}), or null. */
    String designFile(String tileId) {
        return catalog.design(tileId);
    }

    Path designsDir() {
        return getDataFolder().toPath().resolve("designs");
    }

    private WrongBlocks.Settings wrongBlockSettings() {
        return WrongBlocks.Settings.from(getConfig().getConfigurationSection("wrong-blocks"),
                problem -> getLogger().warning("config.yml: " + problem));
    }

    /** The active tile with this id (as it is now), or null. */
    Tile activeTile(String id) {
        BlueprintSelector.Active a = selector.active(id);
        return a == null ? null : a.tile();
    }

    // ------------------------------------------------------------------ marker taps

    /** Tap = interact (either form) or a hit; the event is cancelled and the menu for that marker's build opens. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = false)
    public void onMarkerInteract(PlayerInteractEntityEvent event) {
        markerTapped(event.getPlayer(), event.getRightClicked(), event);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = false)
    public void onMarkerInteractAt(PlayerInteractAtEntityEvent event) {
        markerTapped(event.getPlayer(), event.getRightClicked(), event);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = false)
    public void onMarkerManipulate(PlayerArmorStandManipulateEvent event) {
        markerTapped(event.getPlayer(), event.getRightClicked(), event);
    }

    /** Touch players often "hit" instead of "use". Fires even though the stand is invulnerable. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = false)
    public void onMarkerAttack(PrePlayerAttackEntityEvent event) {
        markerTapped(event.getPlayer(), event.getAttacked(), event);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = false)
    public void onMarkerDamage(EntityDamageEvent event) {
        if (!markers.isMarker(event.getEntity().getUniqueId())) {
            return;
        }
        event.setCancelled(true);
        if (event instanceof EntityDamageByEntityEvent byEntity && byEntity.getDamager() instanceof Player p) {
            markerTapped(p, event.getEntity(), null);
        }
    }

    private void markerTapped(Player player, Entity entity, Cancellable event) {
        String tileId = markers.tileOf(entity.getUniqueId());
        if (tileId == null) {
            return;
        }
        if (event != null) {
            event.setCancelled(true);
        }
        if (!markerTaps.tryAcquire(player.getUniqueId(), System.currentTimeMillis())) {
            return;
        }
        Tile tile = activeTile(tileId);
        if (tile == null || form == null || !sees(player, tileId)) {
            return;
        }
        if (!canView(player)) {
            line(player, "You don't have permission to change the blueprint view.");
            return;
        }
        form.open(player, tile);
    }

    private static World world(String dimension) {
        for (World w : Bukkit.getWorlds()) {
            if (w.getKey().toString().equals(dimension)) {
                return w;
            }
        }
        return null;
    }

    boolean isBedrock(Player player) {
        return floodgate && FloodgateCheck.isBedrock(player.getUniqueId());
    }

    private boolean isSkipped(Player player) {
        return floodgate && FloodgateCheck.isSkipped(player.getUniqueId(), skip);
    }

    /** Whether this player gets this tile's carrier, marker, menu, outlines, controls and messages. */
    private boolean sees(Player player, String tileId) {
        return isBedrock(player) && (!isSkipped(player) || skip.allows(tileId));
    }

    /** Whether blueprint controls make sense for this player: Bedrock, and if skipped, an allowed tile is active. */
    boolean seesBlueprints(Player player) {
        return isBedrock(player) && (!isSkipped(player) || !visibleBuilds(player).isEmpty());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        markers.joined(viewer(player));   // hides the ones they don't get (Java: all)
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (player.isOnline() && isBedrock(player)) {
                // The extension gave this session every pack that was active while it loaded its packs.
                Set<String> seen = new HashSet<>();
                for (BlueprintSelector.Active a : visibleBuilds(player)) {
                    String key = packKey(a.tile(), state.entry(a.tile().id()));
                    if (key != null) {
                        seen.add(key);
                    }
                }
                packsSeen.put(player.getUniqueId(), seen);
                carriers.forEach((id, c) -> {
                    if (sees(player, id)) {
                        c.showTo(player);
                    }
                });
            }
        }, 1L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        packsSeen.remove(event.getPlayer().getUniqueId());
        markerTaps.forget(event.getPlayer().getUniqueId());
    }

    // ------------------------------------------------------------------ chat

    private void warn(Placement p, String message) {
        getLogger().warning(message);
        toAdmins(p, message, NamedTextColor.RED);
    }

    /** Admins plus whoever shared the placement (Kyle). Console logging is done by the caller. */
    private void toAdmins(Placement p, String message, NamedTextColor color) {
        UUID owner = null;
        if (p != null && p.ownerUuid() != null) {
            try {
                owner = UUID.fromString(p.ownerUuid());
            } catch (IllegalArgumentException ignored) {
                // not a UUID; admins still get it
            }
        }
        Component line = Component.text("[Blueprint] ", NamedTextColor.GOLD).append(Component.text(message, color));
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.hasPermission(PERMISSION) || player.getUniqueId().equals(owner)) {
                player.sendMessage(line);
            }
        }
    }

    /** Everyone who gets (or got) this tile. */
    private void toViewers(String tileId, String message) {
        Component line = Component.text("[Blueprint] ", NamedTextColor.GOLD).append(Component.text(message, NamedTextColor.AQUA));
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (sees(player, tileId)) {
                player.sendMessage(line);
            }
        }
    }

    // ------------------------------------------------------------------ /blueprint

    private static final String SKIPPED = "Blueprint holograms are switched off on your device for now.";
    private static final List<String> VIEW_SUBS = List.of("menu", "layer", "mode", "opacity", "toggle", "status");
    private static final List<String> ADMIN_SUBS = List.of("clear", "reload");

    /** The console (and command blocks/RCON) always counts as admin; players need hel.blueprint.admin. */
    private static boolean isAdmin(CommandSender sender) {
        return !(sender instanceof Player) || sender.hasPermission(PERMISSION);
    }

    private static boolean canReload(CommandSender sender) {
        return isAdmin(sender) || sender.hasPermission(RELOAD_PERMISSION);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? (isBedrockSender(sender) ? "menu" : "status") : args[0].toLowerCase();
        if (sub.equals("reload")) {
            if (!canReload(sender)) {
                line(sender, "You don't have permission to do that.");
            } else {
                reload(sender);
            }
            return true;
        }
        if (sub.equals("clear")) {
            if (!isAdmin(sender)) {
                line(sender, "You don't have permission to do that.");
            } else {
                clear(sender, args.length > 1 ? args[1] : null);
            }
            return true;
        }
        if (!isAdmin(sender) && !sender.hasPermission(VIEW_PERMISSION)) {
            line(sender, "You don't have permission to do that.");
            return true;
        }
        if (sub.equals("status")) {
            if (isAdmin(sender)) {
                status(sender);
            }
            if (sender instanceof Player p && isBedrock(p) && !seesBlueprints(p)) {
                line(sender, SKIPPED);
            } else if (sender instanceof Player p && isBedrock(p)) {
                Tile tile = targetTile(p);
                line(sender, "Your view" + (tile == null ? "" : " of " + tile.id()) + ": " + describe(viewOf(p, tile), tile));
                String wrong = wrongBlocks == null ? null : wrongBlocks.statusLine(p, tile);
                if (wrong != null) {
                    line(sender, wrong);
                }
            } else if (!isAdmin(sender)) {
                line(sender, "Active tiles: " + activeList());
            }
            return true;
        }
        if (!VIEW_SUBS.contains(sub)) {
            usage(sender);
            return true;
        }
        if (!(sender instanceof Player player) || !isBedrock(player)) {
            line(sender, "These hologram controls are for Bedrock players. On Java, use Litematica's own layer controls.");
            return true;
        }
        if (!seesBlueprints(player)) {
            line(sender, SKIPPED);
            return true;
        }
        Tile tile = targetTile(player);
        int h = height(tile);
        UnaryOperator<BlueprintView> op = switch (sub) {
            case "menu" -> null;
            case "layer" -> layerOp(args, h);
            case "mode" -> arg(args, 1).equals("single") ? v -> v.mode(BlueprintView.Mode.SINGLE)
                    : arg(args, 1).equals("upto") || arg(args, 1).equals("up_to") ? v -> v.mode(BlueprintView.Mode.UP_TO)
                    : arg(args, 1).equals("all") ? BlueprintView::showAll : null;
            case "opacity" -> arg(args, 1).equals("up") ? BlueprintView::opacityUp
                    : arg(args, 1).equals("down") ? BlueprintView::opacityDown : null;
            case "toggle" -> BlueprintView::toggle;
            default -> null;
        };
        if (sub.equals("menu")) {
            form.open(player);
        } else if (op == null) {
            usage(sender);
        } else {
            changeView(player, tile, op, true);
        }
        return true;
    }

    private static UnaryOperator<BlueprintView> layerOp(String[] args, int height) {
        return switch (arg(args, 1)) {
            case "up" -> v -> v.layerUp(height);
            case "down" -> v -> v.layerDown(height);
            case "all" -> BlueprintView::showAll;
            case "set" -> {
                try {
                    int n = Integer.parseInt(arg(args, 2));
                    yield v -> v.setLayer(n, height);
                } catch (NumberFormatException e) {
                    yield null;
                }
            }
            default -> null;
        };
    }

    private static String arg(String[] args, int i) {
        return args.length > i ? args[i].toLowerCase() : "";
    }

    private void usage(CommandSender s) {
        line(s, "/blueprint - open the hologram menu (Bedrock)");
        line(s, "/blueprint layer up|down|all|set <n>  (n from the bottom of the tile)");
        line(s, "/blueprint mode single|upto  - one layer, or that layer and everything below");
        line(s, "/blueprint opacity up|down, /blueprint toggle, /blueprint status");
        line(s, "Controls change the blueprint you're standing in, or the nearest one.");
        if (isAdmin(s)) {
            line(s, "/blueprint clear [tile] | reload  (admin)");
        } else if (canReload(s)) {
            line(s, "/blueprint reload");
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> subs = new ArrayList<>(VIEW_SUBS);
            if (isAdmin(sender)) {
                subs.addAll(ADMIN_SUBS);
            } else if (canReload(sender)) {
                subs.add("reload");
            }
            return subs.stream().filter(s -> s.startsWith(args[0].toLowerCase())).toList();
        }
        List<String> options = switch (args.length == 2 ? args[0].toLowerCase() : "") {
            case "layer" -> List.of("up", "down", "all", "set");
            case "mode" -> List.of("single", "upto", "all");
            case "opacity" -> List.of("up", "down");
            case "clear" -> isAdmin(sender) ? selector.active().stream().map(a -> a.tile().id()).toList() : List.of();
            default -> List.of();
        };
        return options.stream().filter(s -> s.toLowerCase().startsWith(args[1].toLowerCase())).toList();
    }

    // ------------------------------------------------------------------ per-player views (Bedrock)

    /**
     * The tile a player's controls act on: the active tile they are inside, else the nearest active tile in
     * their world, counting only tiles they get; null when there is none.
     */
    Tile targetTile(Player player) {
        Location at = player.getLocation();
        String world = at.getWorld() == null ? null : at.getWorld().getKey().toString();
        return nearest(visibleBuilds(player), world, at.getX(), at.getY(), at.getZ());
    }

    /** Pure part of {@link #targetTile}: inside wins (distance 0), else the closest box; ties go to share order. */
    static Tile nearest(Collection<BlueprintSelector.Active> active, String world, double x, double y, double z) {
        Tile best = null;
        double bestDist = Double.MAX_VALUE;
        for (BlueprintSelector.Active a : active) {
            if (!Objects.equals(a.placement().dimension(), world)) {
                continue;
            }
            double d = ItemControls.distanceSq(a.tile(), x, y, z);
            if (d < bestDist) {
                best = a.tile();
                bestDist = d;
            }
        }
        return best;
    }

    static int height(Tile tile) {
        return tile == null ? NO_TILE_HEIGHT : Math.max(1, tile.sy());
    }

    static int originY(Tile tile) {
        return tile == null ? 0 : tile.oy();
    }

    /** The player's view of this tile (their base view for a tile they never changed, or when tile is null). */
    BlueprintView viewOf(Player player, Tile tile) {
        return views.get(player.getUniqueId(), tile == null ? null : tile.id());
    }

    private static String describe(BlueprintView view, Tile tile) {
        return view.describe(height(tile), originY(tile));
    }

    boolean canView(Player player) {
        return player.hasPermission(VIEW_PERMISSION) || player.hasPermission(PERMISSION);
    }

    private ItemControls.Settings itemSettings() {
        return ItemControls.Settings.from(getConfig().getConfigurationSection("item-controls"),
                problem -> getLogger().warning("config.yml: " + problem));
    }

    /**
     * Main thread. Saves the player's new view of this tile (the extension picks it up within a moment) and
     * optionally says so. Tile null = no blueprint near them: changes the base view every tile starts from.
     * Returns the new view, or null when it couldn't be saved.
     */
    BlueprintView changeView(Player player, Tile tile, UnaryOperator<BlueprintView> op, boolean tell) {
        BlueprintView next = op.apply(viewOf(player, tile));
        views.put(player.getUniqueId(), tile == null ? null : tile.id(), next);
        try {
            views.write(viewsFile);
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "Could not write " + viewsFile, e);
            line(player, "Couldn't save that change (see the server log).");
            return null;
        }
        if (tell) {
            line(player, "Showing " + describe(next, tile)
                    + (tile == null ? " (no blueprint is shared in this world right now)" : " on " + tile.id()));
        }
        return next;
    }

    private boolean isBedrockSender(CommandSender sender) {
        return sender instanceof Player p && isBedrock(p);
    }

    private String activeList() {
        List<String> ids = selector.active().stream().map(a -> a.tile().id()).toList();
        return ids.isEmpty() ? "none" : String.join(", ", ids);
    }

    private void status(CommandSender s) {
        Collection<BlueprintSelector.Active> active = selector.active();
        line(s, "Active tiles (" + active.size() + "): " + activeList());
        for (BlueprintSelector.Active a : active) {
            Tile tile = a.tile();
            ActiveState.Entry e = state.entry(tile.id());
            BlueprintCarrier c = carriers.get(tile.id());
            TextDisplay d = c == null ? null : c.entity();
            line(s, "- " + tile.id() + (e == null ? " (no slot: pool full)" : " slot " + e.slot() + " since " + e.since())
                    + ", pack " + tile.pack()
                    + " (" + tile.packUuid() + ")");
            line(s, "  carrier " + (d != null && d.isValid()
                    ? d.getUniqueId() + " at " + d.getLocation().getBlockX() + " " + d.getLocation().getBlockY() + " "
                    + d.getLocation().getBlockZ() + " in " + d.getWorld().getKey()
                    : "not spawned"));
            Placement p = a.placement();
            int dupes = lastDecision == null ? 0 : lastDecision.duplicates().getOrDefault(tile.id(), 0);
            line(s, "  placement " + p.fileName() + " at " + p.originText() + " " + p.dimension()
                    + " (" + p.rotation() + "/" + p.mirror() + ") by " + p.ownerName()
                    + (dupes > 0 ? " (+" + dupes + " duplicate" + (dupes == 1 ? "" : "s") + ")" : ""));
        }
        line(s, "Tiles known: " + catalog.size() + (tilesWatcher.error() == null ? "" : " (tiles.json currently unreadable: " + tilesWatcher.error() + ")")
                + "; placements read: " + selector.lastPlacements().size()
                + (lastRead == null ? " (never read)" : " at " + lastRead));
        if (lastDecision != null && !lastDecision.ignoredNames().isEmpty()) {
            line(s, "Not tiles (ignored): " + String.join(", ", lastDecision.ignoredNames()));
        }
        if (lastParseError != null) {
            line(s, "placements.json currently unreadable: " + lastParseError);
        }
        if (!Files.exists(placementsFile)) {
            line(s, "placements.json not found at " + placementsFile);
        }
        long bedrock = Bukkit.getOnlinePlayers().stream().filter(this::isBedrock).count();
        long skipped = Bukkit.getOnlinePlayers().stream().filter(this::isSkipped).count();
        line(s, "Bedrock players online: " + bedrock + (skipped == 0 ? "" : " (" + skipped + " skipped by skip-devices/skip-players: "
                + (skip.allowTiles().isEmpty() ? "no blueprints)" : "only " + String.join(", ", skip.allowTiles()) + ")"))
                + (floodgate ? "" : " (Floodgate missing)"));
    }

    private void clear(CommandSender s, String tileId) {
        List<String> targets;
        if (tileId == null) {
            targets = selector.active().stream().map(a -> a.tile().id()).toList();
        } else {
            BlueprintSelector.Active a = selector.active().stream()
                    .filter(x -> x.tile().id().equalsIgnoreCase(tileId)).findFirst().orElse(null);
            targets = a == null ? List.of() : List.of(a.tile().id());
        }
        if (targets.isEmpty()) {
            line(s, tileId == null ? "No blueprint is active." : tileId + " is not active. Active: " + activeList());
            return;
        }
        selector.dismiss(targets);
        apply(selector.lastPlacements());
        line(s, "Cleared " + String.join(", ", targets) + ". A tile comes back when it is shared again, or after /blueprint reload.");
    }

    private void reload(CommandSender s) {
        boolean tilesOk = loadTiles();
        reloadConfig();
        if (itemControls != null) {
            itemControls.settings(itemSettings());
        }
        if (wrongBlocks != null) {
            wrongBlocks.settings(wrongBlockSettings());
        }
        selector.clearDismissed();
        try {
            if (!Files.exists(placementsFile)) {
                apply(List.of());
                line(s, "Reloaded " + catalog.size() + " tiles; placements.json not found, so no blueprint.");
                return;
            }
            long mtime = Files.getLastModifiedTime(placementsFile).toMillis();
            long size = Files.size(placementsFile);
            PlacementsParser.Result result = PlacementsParser.parse(Files.readString(placementsFile, StandardCharsets.UTF_8));
            if (!result.ok()) {
                line(s, "placements.json not readable right now (" + result.error() + "); try again in a moment.");
                return;
            }
            lastMtime = mtime;
            lastSize = size;
            lastRead = Instant.now();
            apply(result.placements());
            line(s, "Reloaded config.yml, " + catalog.size() + " tiles" + (tilesOk ? "" : " (tiles.json had errors, see console)")
                    + " and " + result.placements().size() + " placements. Active: " + activeList());
        } catch (IOException e) {
            line(s, "Could not read placements.json: " + e.getMessage());
        }
    }

    private static void line(CommandSender s, String text) {
        s.sendMessage(Component.text("[Blueprint] ", NamedTextColor.GOLD).append(Component.text(text, NamedTextColor.GRAY)));
    }
}
