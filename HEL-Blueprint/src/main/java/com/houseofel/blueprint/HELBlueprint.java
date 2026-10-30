package com.houseofel.blueprint;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.logging.Level;

/**
 * "Java controls, Bedrock follows": when Kyle shares a tile schematic through Syncmatica, Bedrock
 * players get that tile's HoloPrint hologram at the same place.
 *
 * SyncmaticaPaper has no API/events, so this polls plugins/SyncmaticaPaper/placements.json every 2 s.
 * The active tile goes into plugins/HEL-Blueprint/active.json, which the HEL-BlueprintExt Geyser
 * extension reads to (a) send the tile's pack to joining Bedrock players and (b) show the carrier
 * text_display as houseofel:blueprint. No classes are shared between the two.
 *
 * Bedrock builders control their own view of the hologram (layer, opacity, on/off) with /blueprint
 * (a tap menu) or its subcommands. Views go into plugins/HEL-Blueprint/views.json; the extension sends
 * each player's view to their own copy of the hologram. Java players use Litematica instead.
 * Near the hologram they can also use HoloPrint-style items (see {@link ItemControls}).
 */
public final class HELBlueprint extends JavaPlugin implements Listener {

    private static final String PERMISSION = "hel.blueprint.admin";
    private static final String VIEW_PERMISSION = "hel.blueprint.view";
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
    private BlueprintCarrier carrier;
    private ActiveState state = ActiveState.none(Instant.now());
    private BlueprintSelector.Decision lastDecision;
    private boolean floodgate;

    // Poll bookkeeping (async thread writes, main thread reads for /blueprint status).
    private volatile long lastMtime = -1;
    private volatile long lastSize = -1;
    private volatile String lastParseError;
    private volatile Instant lastRead;
    private int missingPolls;
    private boolean missingHandled;
    private String worldWarnedFor;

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
        carrier = new BlueprintCarrier(this);
        floodgate = Bukkit.getPluginManager().getPlugin("floodgate") != null;
        if (!floodgate) {
            getLogger().warning("Floodgate not found: no player counts as Bedrock, so nobody will see the blueprint.");
        } else {
            form = new BlueprintForm(this);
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
        }

        Bukkit.getScheduler().runTaskTimerAsynchronously(this, this::pollAsync, 20L, POLL_TICKS);
        Bukkit.getScheduler().runTaskTimer(this, this::reconcile, 60L, POLL_TICKS);
        getLogger().info("Watching " + placementsFile + " (" + catalog.size() + " tiles known)");
    }

    @Override
    public void onDisable() {
        if (carrier != null) {
            carrier.remove();
        }
        // Keep the tile so a restart restores it; the carrier itself is gone.
        if (state.tile() != null && state.carrierUuid() != null) {
            writeState(state.withCarrier(null));
        }
    }

    // ------------------------------------------------------------------ files

    private boolean loadTiles() {
        try {
            catalog = TileCatalog.parse(Files.readString(tilesFile, StandardCharsets.UTF_8));
            for (String problem : catalog.problems()) {
                getLogger().warning("tiles.json: skipped " + problem);
            }
            return true;
        } catch (IOException | IllegalArgumentException e) {
            getLogger().severe("Could not read " + tilesFile + ": " + e.getMessage() + " (keeping the previous tiles)");
            return false;
        }
    }

    private void restoreState() {
        if (!Files.exists(activeFile)) {
            writeState(ActiveState.none(Instant.now()));
            return;
        }
        try {
            state = ActiveState.read(activeFile);
            if (state.tile() != null) {
                selector.restore(state.tile());
                getLogger().info("Restoring blueprint " + state.tile() + " if it is still shared");
            }
        } catch (IOException | RuntimeException e) {
            getLogger().warning("Could not read " + activeFile + " (" + e.getMessage() + "); starting with no blueprint");
            state = ActiveState.none(Instant.now());
        }
    }

    private void writeState(ActiveState next) {
        state = next;
        try {
            next.write(activeFile);
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "Could not write " + activeFile, e);
        }
    }

    /** Async, every 2 s. A file that doesn't parse (mid-write) is retried on the next poll. */
    private void pollAsync() {
        try {
            if (!Files.exists(placementsFile)) {
                // Two misses in a row, so a replace-by-rename in progress doesn't clear the tile.
                if (++missingPolls >= 2 && !missingHandled) {
                    missingHandled = true;
                    lastMtime = -1;
                    Bukkit.getScheduler().runTask(this, () -> apply(List.of()));
                }
                return;
            }
            missingPolls = 0;
            missingHandled = false;
            long mtime = Files.getLastModifiedTime(placementsFile).toMillis();
            long size = Files.size(placementsFile);
            if (mtime == lastMtime && size == lastSize) {
                return;
            }
            PlacementsParser.Result result = PlacementsParser.parse(Files.readString(placementsFile, StandardCharsets.UTF_8));
            if (!result.ok()) {
                if (!Objects.equals(result.error(), lastParseError)) {
                    getLogger().info("placements.json not readable yet (" + result.error() + "); retrying");
                }
                lastParseError = result.error();
                return;
            }
            lastParseError = null;
            lastMtime = mtime;
            lastSize = size;
            lastRead = Instant.now();
            if (result.skipped() > 0) {
                getLogger().warning("placements.json: skipped " + result.skipped() + " malformed placement(s)");
            }
            Bukkit.getScheduler().runTask(this, () -> apply(result.placements()));
        } catch (IOException e) {
            getLogger().fine("placements.json read failed: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------ main-thread logic

    private void apply(List<Placement> placements) {
        BlueprintSelector.Decision d = selector.update(placements, catalog);
        lastDecision = d;
        if (d.changed()) {
            announce(d);
        }
        reconcile();
    }

    private void announce(BlueprintSelector.Decision d) {
        Placement p = d.placement();
        if (d.tileChanged()) {
            carrier.remove();
            if (d.tile() != null) {
                writeState(ActiveState.of(d.tile(), null, Instant.now()));
                getLogger().info("Blueprint active: " + d.tile().id() + " (shared by " + p.ownerName()
                        + ", " + p.fileName() + " at " + p.originText() + ")");
                if (d.supersededTileId() != null) {
                    toAdmins(p, d.tile().id() + " replaced " + d.supersededTileId()
                            + " - only one blueprint at a time, the newest share wins.", NamedTextColor.YELLOW);
                }
                toAdmins(p, "Blueprint " + d.tile().id() + " is now active for Bedrock players.", NamedTextColor.GREEN);
                if (d.tile().pack() == null) {
                    warn(p, d.tile().id() + " has no pack in tiles.json, so Bedrock players won't see anything.");
                }
                toBedrock("A new blueprint is ready (" + d.tile().id() + "). Leave and rejoin the server to load it.");
            } else {
                writeState(ActiveState.none(Instant.now()));
                getLogger().info("Blueprint cleared (was " + d.previousTileId() + ")");
                toAdmins(null, "Blueprint " + d.previousTileId() + " was taken down.", NamedTextColor.YELLOW);
                toBedrock("The blueprint " + d.previousTileId() + " was taken down.");
            }
        } else if (d.placementChanged() && p != null && carrier.entity() != null
                && !Objects.equals(carrier.entity().getWorld().getKey().toString(), p.dimension())) {
            carrier.remove();
        }
        for (String w : d.warnings()) {
            warn(p, w);
        }
    }

    /** Main thread, every 2 s and after each change: make the carrier match the active tile. */
    private void reconcile() {
        Tile tile = catalog.get(selector.activeTileId());
        Placement p = selector.activePlacement();
        if (tile == null || p == null) {
            carrier.remove();
            if (state.tile() != null && lastDecision != null) {
                writeState(ActiveState.none(Instant.now()));
            }
            return;
        }
        World world = world(p.dimension());
        if (world == null) {
            if (!p.dimension().equals(worldWarnedFor)) {
                worldWarnedFor = p.dimension();
                warn(p, "No loaded world for " + p.dimension() + "; can't place the " + tile.id() + " blueprint.");
            }
            return;
        }
        worldWarnedFor = null;
        if (carrier.isAliveIn(world)) {
            return;
        }
        TextDisplay spawned = carrier.spawn(tile, world);
        ActiveState base = tile.id().equals(state.tile()) ? state : ActiveState.of(tile, null, Instant.now());
        writeState(base.withCarrier(spawned.getUniqueId().toString()));
        int shown = 0;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (isBedrock(player)) {
                carrier.showTo(player);
                shown++;
            }
        }
        getLogger().info("Carrier for " + tile.id() + " at " + (int) tile.centreX() + " " + (int) tile.centreY() + " "
                + (int) tile.centreZ() + " in " + p.dimension() + " (" + spawned.getUniqueId() + "), shown to "
                + shown + " Bedrock player(s)");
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

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (player.isOnline() && isBedrock(player)) {
                carrier.showTo(player);
            }
        }, 1L);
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

    private void toBedrock(String message) {
        Component line = Component.text("[Blueprint] ", NamedTextColor.GOLD).append(Component.text(message, NamedTextColor.AQUA));
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (isBedrock(player)) {
                player.sendMessage(line);
            }
        }
    }

    // ------------------------------------------------------------------ /blueprint

    private static final List<String> VIEW_SUBS = List.of("menu", "layer", "mode", "opacity", "toggle", "status");
    private static final List<String> ADMIN_SUBS = List.of("clear", "reload");

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? (isBedrockSender(sender) ? "menu" : "status") : args[0].toLowerCase();
        if (ADMIN_SUBS.contains(sub)) {
            if (!sender.hasPermission(PERMISSION)) {
                line(sender, "You don't have permission to do that.");
                return true;
            }
            if (sub.equals("clear")) {
                clear(sender);
            } else {
                reload(sender);
            }
            return true;
        }
        if (!sender.hasPermission(VIEW_PERMISSION) && !sender.hasPermission(PERMISSION)) {
            line(sender, "You don't have permission to do that.");
            return true;
        }
        if (sub.equals("status")) {
            if (sender.hasPermission(PERMISSION)) {
                status(sender);
            }
            if (sender instanceof Player p && isBedrock(p)) {
                line(sender, "Your view: " + describe(viewOf(p)));
            } else if (!sender.hasPermission(PERMISSION)) {
                line(sender, "Active tile: " + (state.tile() == null ? "none" : state.tile()));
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
        int h = height(activeTile());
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
            changeView(player, op, true);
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
        if (s.hasPermission(PERMISSION)) {
            line(s, "/blueprint clear|reload  (admin)");
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> subs = new java.util.ArrayList<>(VIEW_SUBS);
            if (sender.hasPermission(PERMISSION)) {
                subs.addAll(ADMIN_SUBS);
            }
            return subs.stream().filter(s -> s.startsWith(args[0].toLowerCase())).toList();
        }
        List<String> options = switch (args.length == 2 ? args[0].toLowerCase() : "") {
            case "layer" -> List.of("up", "down", "all", "set");
            case "mode" -> List.of("single", "upto", "all");
            case "opacity" -> List.of("up", "down");
            default -> List.of();
        };
        return options.stream().filter(s -> s.startsWith(args[1].toLowerCase())).toList();
    }

    // ------------------------------------------------------------------ per-player views (Bedrock)

    Tile activeTile() {
        return catalog.get(state.tile());
    }

    static int height(Tile tile) {
        return tile == null ? NO_TILE_HEIGHT : Math.max(1, tile.sy());
    }

    static int originY(Tile tile) {
        return tile == null ? 0 : tile.oy();
    }

    BlueprintView viewOf(Player player) {
        return views.get(player.getUniqueId());
    }

    private String describe(BlueprintView view) {
        Tile tile = activeTile();
        return view.describe(height(tile), originY(tile));
    }

    boolean canView(Player player) {
        return player.hasPermission(VIEW_PERMISSION) || player.hasPermission(PERMISSION);
    }

    /** The world the hologram carrier is in, or null when none is spawned. */
    World carrierWorld() {
        TextDisplay e = carrier.entity();
        return e != null && e.isValid() ? e.getWorld() : null;
    }

    private ItemControls.Settings itemSettings() {
        return ItemControls.Settings.from(getConfig().getConfigurationSection("item-controls"),
                problem -> getLogger().warning("config.yml: " + problem));
    }

    /**
     * Main thread. Saves the player's new view (the extension picks it up within a moment) and optionally says so.
     * Returns the new view, or null when it couldn't be saved.
     */
    BlueprintView changeView(Player player, UnaryOperator<BlueprintView> op, boolean tell) {
        BlueprintView next = op.apply(viewOf(player));
        views.put(player.getUniqueId(), next);
        try {
            views.write(viewsFile);
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "Could not write " + viewsFile, e);
            line(player, "Couldn't save that change (see the server log).");
            return null;
        }
        if (tell) {
            line(player, "Showing " + describe(next) + (state.tile() == null ? " (no blueprint is shared right now)" : ""));
        }
        return next;
    }

    private boolean isBedrockSender(CommandSender sender) {
        return sender instanceof Player p && isBedrock(p);
    }

    private void status(CommandSender s) {
        line(s, "Active tile: " + (state.tile() == null ? "none" : state.tile() + " (since " + state.since() + ")"));
        if (state.tile() != null) {
            line(s, "Pack: " + state.pack() + " (" + state.packUuid() + ")");
            TextDisplay e = carrier.entity();
            line(s, "Carrier: " + (e != null && e.isValid()
                    ? e.getUniqueId() + " at " + e.getLocation().getBlockX() + " " + e.getLocation().getBlockY() + " "
                    + e.getLocation().getBlockZ() + " in " + e.getWorld().getKey()
                    : "not spawned"));
            Placement p = selector.activePlacement();
            if (p != null) {
                line(s, "Placement: " + p.fileName() + " at " + p.originText() + " " + p.dimension()
                        + " (" + p.rotation() + "/" + p.mirror() + ") by " + p.ownerName());
            }
        }
        line(s, "Tiles known: " + catalog.size() + "; placements read: " + selector.lastPlacements().size()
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
        line(s, "Bedrock players online: " + bedrock + (floodgate ? "" : " (Floodgate missing)"));
    }

    private void clear(CommandSender s) {
        String active = selector.activeTileId();
        if (active == null) {
            line(s, "No blueprint is active.");
            return;
        }
        selector.dismissActive();
        apply(selector.lastPlacements());
        line(s, "Cleared " + active + ". It comes back when it is shared again, or after /blueprint reload.");
    }

    private void reload(CommandSender s) {
        boolean tilesOk = loadTiles();
        reloadConfig();
        if (itemControls != null) {
            itemControls.settings(itemSettings());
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
                    + " and " + result.placements().size() + " placements. Active: "
                    + (selector.activeTileId() == null ? "none" : selector.activeTileId()));
        } catch (IOException e) {
            line(s, "Could not read placements.json: " + e.getMessage());
        }
    }

    private static void line(CommandSender s, String text) {
        s.sendMessage(Component.text("[Blueprint] ", NamedTextColor.GOLD).append(Component.text(text, NamedTextColor.GRAY)));
    }
}
