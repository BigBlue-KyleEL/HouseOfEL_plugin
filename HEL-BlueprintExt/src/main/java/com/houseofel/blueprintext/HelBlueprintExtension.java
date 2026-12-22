package com.houseofel.blueprintext;

import org.geysermc.event.subscribe.Subscribe;
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.geyser.api.entity.custom.CustomEntityDefinition;
import org.geysermc.geyser.api.entity.data.GeyserEntityDataTypes;
import org.geysermc.geyser.api.entity.property.type.GeyserBooleanEntityProperty;
import org.geysermc.geyser.api.entity.property.type.GeyserIntEntityProperty;
import org.geysermc.geyser.api.entity.type.GeyserEntity;
import org.geysermc.geyser.api.event.bedrock.SessionDisconnectEvent;
import org.geysermc.geyser.api.event.bedrock.SessionLoadResourcePacksEvent;
import org.geysermc.geyser.api.event.java.ServerSpawnEntityEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineEntitiesEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineEntityPropertiesEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserPostInitializeEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserShutdownEvent;
import org.geysermc.geyser.api.extension.Extension;
import org.geysermc.geyser.api.pack.PackCodec;
import org.geysermc.geyser.api.pack.ResourcePack;
import org.geysermc.geyser.api.pack.exception.ResourcePackException;
import org.geysermc.geyser.api.pack.option.ResourcePackOption;
import org.geysermc.geyser.api.util.Identifier;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Bedrock half of "Java controls, Bedrock follows" (HEL-Blueprint is the Paper half).
 *
 * <ul>
 *   <li>Registers a pool of custom entities houseofel:blueprint_0 .. _{N-1} (slot-pool-size, default 32), plus the
 *       plain houseofel:blueprint for setups from before slots. Geyser only allows this at startup, hence a pool.</li>
 *   <li>Each active tile in active.json has a slot. When a Bedrock session loads its packs, every active tile's pack is
 *       added as that slot's copy ({@link PackRewriter}, cached by {@link SlotPacks} under data/slot-packs/): the copy
 *       defines houseofel:blueprint_&lt;slot&gt; and slot-suffixed HoloPrint ids, so several tiles' packs never fight
 *       over the same definitions (before slots, every carrier drew one tile's hologram: 2026-11-20). Per session, so
 *       changing tiles never touches Geyser's global packs.</li>
 *   <li>Sessions on skip-devices (default: Switch, which likely runs out of memory with them: 2026-12-19) get no packs and no
 *       holograms, except the tiles in skip-allow-tiles, always as slim packs. HEL-Blueprint has the same settings and
 *       hides the other carriers and markers from them.</li>
 *   <li>Sessions on slim-devices that aren't skipped get each copy's slim variant instead ({@link SlimPack}: 3 opacity
 *       textures instead of 7). It defines the same ids, so everything after the download is the same.</li>
 *   <li>When a tile's Java carrier spawns for a Bedrock player whose session loaded that tile's copy, it is sent as
 *       houseofel:blueprint_&lt;slot&gt; instead of Geyser's usual text_display stand-in. A session without it (the tile
 *       came after they joined) keeps the invisible stand-in until they rejoin.</li>
 *   <li>Gives every blueprint entity four properties (layer, layer_mode, opacity, visible) that the pack's rewritten
 *       HoloPrint script reads (flatten-pack.py, server controls), and keeps each Bedrock player's own copy of each
 *       carrier in step with their entry in views.json (per tile, falling back to their base view).
 *       Every player has their own copy, so each builder controls their own view of each tile.</li>
 * </ul>
 *
 * No classes are shared with the plugin; active.json and views.json are the whole contract.
 */
public class HelBlueprintExtension implements Extension {

    private static final Identifier LEGACY_ID = Identifier.of(PackRewriter.ENTITY_PREFIX);
    // Geyser drops item_display/block_display before the Entity API sees them; text_display gets through
    // (weapon-visuals spike 2026-10-11).
    private static final Identifier CARRIER_TYPE = Identifier.of("minecraft:text_display");
    private static final long VIEW_POLL_MS = 250;

    /** The view properties of one blueprint entity type. */
    private record Props(GeyserIntEntityProperty layer, GeyserIntEntityProperty mode,
                         GeyserIntEntityProperty opacity, GeyserBooleanEntityProperty visible) {
    }

    /** One blueprint entity type (a pool slot, or the legacy plain id) and its view properties (null: none). */
    private record Kind(CustomEntityDefinition def, Props props) {
        boolean hasProps() {
            return props != null;
        }
    }

    private Properties config;
    private int poolSize = SlotPacks.DEFAULT_POOL;
    /** Sessions that get no blueprint packs or holograms, except {@link #skipAllow}. */
    private DeviceRule skipRule;
    /** The only tiles skipped sessions still get, as slim packs. */
    private AllowedTiles skipAllow;
    private DeviceRule slimRule;
    /** Slot -> its entity definition / properties; slot -1 is the legacy plain houseofel:blueprint. Startup only. */
    private final Map<Integer, CustomEntityDefinition> defs = new ConcurrentHashMap<>();
    private final Map<Integer, Props> props = new ConcurrentHashMap<>();
    private ActiveFile active;
    private ViewsFile views;
    private Path packsDir;
    private SlotPacks slotPacks;
    private Path activeOverride;

    /** Per session: slot (-1 legacy) -> loadKey of the tile whose pack it loaded there. */
    private final Map<GeyserConnection, Map<Integer, String>> loaded = new ConcurrentHashMap<>();
    /** Per session: carrier UUID -> the kind it was sent as (only those get view updates). */
    private final Map<GeyserConnection, Map<UUID, Kind>> converted = new ConcurrentHashMap<>();
    /** Java UUID -> (carrier UUID -> view last sent to that player's copy of that carrier). */
    private final Map<UUID, Map<UUID, ViewsFile.View>> pushed = new ConcurrentHashMap<>();
    private ScheduledExecutorService viewPoller;

    /** One loaded pack file, reused until the file changes. */
    private record CachedPack(long mtime, long size, ResourcePack pack) {
    }

    private final Map<Path, CachedPack> packCache = new HashMap<>();

    private static Identifier slotId(int slot) {
        return Identifier.of(PackRewriter.entityId(slot));
    }

    /** Both define events need the pool size, in whichever order Geyser fires them. */
    private synchronized void ensureConfig() {
        if (config == null) {
            config = readConfig();
            poolSize = SlotPacks.poolSize(config.getProperty("slot-pool-size"));
            skipRule = DeviceRule.from(config, "skip", logger()::warning);
            skipAllow = AllowedTiles.parse(config.getProperty("skip-allow-tiles"));
            slimRule = DeviceRule.from(config, "slim", logger()::warning);
        }
    }

    private static Identifier idOf(int slot) {
        return slot < 0 ? LEGACY_ID : slotId(slot);
    }

    private Kind kind(int slot) {
        CustomEntityDefinition def = defs.get(slot);
        return def == null ? null : new Kind(def, props.get(slot));
    }

    @Subscribe
    public void onDefineEntities(GeyserDefineEntitiesEvent event) {
        ensureConfig();
        for (int slot = -1; slot < poolSize; slot++) {
            CustomEntityDefinition def = CustomEntityDefinition.of(idOf(slot));
            event.register(def);
            defs.put(slot, def);
        }
        logger().info("Registered custom entities " + LEGACY_ID + " and " + slotId(0) + " .. " + slotId(poolSize - 1)
                + " (slot-pool-size " + poolSize + ")");
    }

    @Subscribe
    public void onDefineProperties(GeyserDefineEntityPropertiesEvent event) {
        ensureConfig();
        ViewsFile.View d = ViewsFile.View.DEFAULT;
        for (int slot = -1; slot < poolSize; slot++) {
            Identifier id = idOf(slot);
            props.put(slot, new Props(
                    event.registerIntegerProperty(id, Identifier.of("houseofel:layer"), 0, ViewsFile.MAX_LAYER, d.layer()),
                    event.registerIntegerProperty(id, Identifier.of("houseofel:layer_mode"), 0, 2, d.mode()),
                    event.registerIntegerProperty(id, Identifier.of("houseofel:opacity"), 0, ViewsFile.MAX_OPACITY, d.opacity()),
                    event.registerBooleanProperty(id, Identifier.of("houseofel:visible"), d.visible())));
        }
        logger().info("Registered properties houseofel:layer, layer_mode, opacity, visible on " + props.size() + " blueprint entities");
    }

    @Subscribe
    public void onPostInit(GeyserPostInitializeEvent event) {
        packsDir = dataFolder().resolve("packs");
        try {
            Files.createDirectories(packsDir);
        } catch (IOException e) {
            logger().error("Could not create " + packsDir, e);
        }
        ensureConfig();
        slotPacks = new SlotPacks(dataFolder().resolve("slot-packs"), logger()::info);
        String override = config.getProperty("active-file");
        activeOverride = override == null || override.isBlank() ? null : Path.of(override.trim());
        active = new ActiveFile(this::locateActiveFile);
        views = new ViewsFile(() -> {
            Path a = locateActiveFile();
            return a == null ? null : a.resolveSibling("views.json");
        });
        ActiveFile.Snapshot now = active.get();
        logger().info("Packs from " + packsDir + "; active.json at " + locateActiveFile()
                + "; active tiles: " + (now.tiles().isEmpty() ? "none" : tileIds(now)));
        logger().info("No blueprint holograms for " + skipRule + (skipAllow.isEmpty() ? "" : ", except " + skipAllow.ids()));
        if (slimRule.addsTo(skipRule)) {
            logger().info("Slim blueprint packs for " + slimRule + " (unless skipped)");
        }
        viewPoller = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "HEL-BlueprintExt views");
            t.setDaemon(true);
            return t;
        });
        if (props.size() == defs.size() && !props.isEmpty()) {
            viewPoller.scheduleWithFixedDelay(this::pushViews, 1000, VIEW_POLL_MS, TimeUnit.MILLISECONDS);
        } else {
            logger().warning("Entity properties were not registered; Bedrock hologram controls are off");
        }
        // Build slot copies ahead of the next join (a big pack takes a moment to rewrite).
        viewPoller.scheduleWithFixedDelay(this::prebuild, 2, 5, TimeUnit.SECONDS);
    }

    @Subscribe
    public void onShutdown(GeyserShutdownEvent event) {
        if (viewPoller != null) {
            viewPoller.shutdownNow();
        }
    }

    @Subscribe
    public void onDisconnect(SessionDisconnectEvent event) {
        loaded.remove(event.connection());
        converted.remove(event.connection());
        UUID player = event.connection().javaUuid();
        if (player != null) {
            pushed.remove(player);
        }
    }

    // ------------------------------------------------------------------ per-player views

    /** View poller thread: send changed views to each player's own copy of every active tile's carrier. */
    private void pushViews() {
        try {
            ActiveFile.Snapshot s = active.get();
            if (s.tiles().isEmpty()) {
                pushed.clear();
                return;
            }
            Map<UUID, ViewsFile.PlayerViews> all = views.get();
            for (GeyserConnection conn : GeyserApi.api().onlineConnections()) {
                UUID player = conn.javaUuid();
                Map<UUID, Kind> mineConverted = converted.get(conn);
                if (player == null || mineConverted == null) {
                    continue;
                }
                Map<UUID, ViewsFile.View> mine = pushed.computeIfAbsent(player, k -> new ConcurrentHashMap<>());
                mine.keySet().removeIf(c -> s.byCarrier(c) == null);
                mineConverted.keySet().removeIf(c -> s.byCarrier(c) == null);
                ViewsFile.PlayerViews pv = all.getOrDefault(player, ViewsFile.PlayerViews.DEFAULT);
                for (ActiveFile.Tile t : s.tiles()) {
                    UUID carrier = t.carrierUuid();
                    Kind kind = carrier == null ? null : mineConverted.get(carrier);
                    if (kind == null) {
                        continue;   // not spawned for them yet (onSpawn applies it), or not drawn for them
                    }
                    ViewsFile.View v = pv.of(t.tile());
                    if (v.equals(mine.get(carrier))) {
                        continue;
                    }
                    GeyserEntity copy = conn.entities().byUuid(carrier);
                    if (copy == null) {
                        continue;
                    }
                    apply(copy, kind, v);
                    mine.put(carrier, v);
                    logger().debug(conn.bedrockUsername() + ": blueprint view of " + t.tile() + " " + v);
                }
            }
        } catch (RuntimeException e) {
            logger().error("Could not update blueprint views", e);
        }
    }

    private static String tileIds(ActiveFile.Snapshot s) {
        return String.join(", ", s.tiles().stream().map(t -> t.tile() + (t.slot() == null ? "" : " (slot " + t.slot() + ")")).toList());
    }

    /** Safe from any thread: Geyser runs it on the session's event loop. false = queue the packet normally. */
    private static void apply(GeyserEntity entity, Kind kind, ViewsFile.View v) {
        entity.updatePropertiesBatched(batch -> {
            Props p = kind.props();
            batch.update(p.layer(), v.layer());
            batch.update(p.mode(), v.mode());
            batch.update(p.opacity(), v.opacity());
            batch.update(p.visible(), v.visible());
        }, false);
    }

    /**
     * Optional dataFolder/config.properties: active-file=&lt;path&gt; for unusual folder layouts, and
     * slot-pool-size=&lt;n&gt; (default 32; keep it equal to HEL-Blueprint's slot-pool-size), and
     * skip-devices / skip-players and slim-devices / slim-players ({@link DeviceRule}), and skip-allow-tiles
     * ({@link AllowedTiles}). UTF-8, for tile names. Read at startup only.
     */
    private Properties readConfig() {
        Properties p = new Properties();
        Path file = dataFolder().resolve("config.properties");
        if (Files.isRegularFile(file)) {
            try (Reader in = new InputStreamReader(Files.newInputStream(file), StandardCharsets.UTF_8)) {
                p.load(in);
            } catch (IOException e) {
                logger().warning("Could not read " + file + ": " + e.getMessage());
            }
        }
        return p;
    }

    /**
     * dataFolder is plugins/Geyser-Spigot/extensions/helblueprint; active.json lives in plugins/HEL-Blueprint/.
     * Walks up rather than hard-coding the depth, and keeps looking on later calls if the plugin's folder
     * doesn't exist yet (first ever start).
     */
    private Path locateActiveFile() {
        if (activeOverride != null) {
            return activeOverride;
        }
        Path dir = dataFolder().toAbsolutePath().getParent();
        for (int i = 0; i < 5 && dir != null; i++, dir = dir.getParent()) {
            Path candidate = dir.resolve("HEL-Blueprint");
            if (Files.isDirectory(candidate)) {
                return candidate.resolve("active.json");
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ packs (per session)

    /** Adds every active tile's pack (its slot's copy) to this Bedrock session, and remembers what it got. */
    @Subscribe
    public void onLoadPacks(SessionLoadResourcePacksEvent event) {
        if (active == null) {
            return;
        }
        String who = event.connection().bedrockUsername();
        boolean skipped = skipRule.applies(event.connection().platform(), who);
        if (skipped && skipAllow.isEmpty()) {
            loaded.remove(event.connection());   // nothing loaded, so onSpawn never sends them a blueprint entity
            converted.remove(event.connection());
            logger().info(who + ": on " + event.connection().platform() + ", blueprint holograms not sent");
            return;
        }
        ActiveFile.Snapshot s = active.get();
        List<ActiveFile.Tile> withPacks = skipped ? skipAllow.of(s.withPacks()) : s.withPacks();
        if (withPacks.isEmpty() && !skipped) {
            if (active.problem() != null) {
                logger().debug(who + ": no blueprint pack (" + active.problem() + ")");
            }
            return;
        }
        Map<Integer, String> got = new ConcurrentHashMap<>();
        List<String> added = new ArrayList<>();
        long bytes = 0;
        boolean slim = skipped || slimRule.applies(event.connection().platform(), who);
        for (ActiveFile.Tile t : withPacks) {
            if (t.slot() != null && t.slot() >= poolSize) {
                logger().warning(t.tile() + " is in slot " + t.slot() + " but this extension only has " + poolSize
                        + " slots (slot-pool-size in config.properties must match HEL-Blueprint's); not sent");
                continue;
            }
            Path source = packsDir.resolve(t.pack());
            Path slimFile = slim && t.slot() != null ? slimCopy(source, t.slot()) : null;
            if (skipped && slimFile == null) {
                logger().warning(who + ": no slim copy of " + t.tile() + ", so it isn't sent (never the full pack on skipped devices)");
                continue;
            }
            Path file = slimFile != null ? slimFile : t.slot() == null ? source : slotCopy(source, t.slot());
            ResourcePack pack = file == null ? null : pack(file);
            if (pack == null) {
                continue;
            }
            if (t.slot() == null) {
                UUID manifestUuid = pack.manifest().header().uuid();
                if (t.packUuid() != null && !t.packUuid().equals(manifestUuid)) {
                    logger().warning(t.pack() + " has manifest UUID " + manifestUuid + " but tiles.json says "
                            + t.packUuid() + " (sending it anyway; fix tiles.json)");
                }
            }
            try {
                // Non-deprecated form (the boolean register(pack) is deprecated in 2.11.3); no options = Geyser defaults.
                event.register(pack, new ResourcePackOption<?>[0]);
                got.put(t.slot() == null ? -1 : t.slot(), t.loadKey());
                added.add(t.tile() + (t.slot() == null ? "" : " [" + t.slot() + "]")
                        + (slim && slimFile == null ? " (full: no slim copy)" : ""));
                bytes += pack.codec().size();
            } catch (ResourcePackException e) {
                logger().warning(who + ": Geyser refused " + file.getFileName() + " (" + e.cause()
                        + "; already in Geyser's global packs folder?)");
            }
        }
        loaded.put(event.connection(), got);
        converted.remove(event.connection());
        if (skipped) {
            logger().info(who + ": on " + event.connection().platform() + ", only allowed blueprints sent: "
                    + (added.isEmpty() ? "none (not active)" : String.join(", ", added)) + ", " + mib(bytes) + " MiB");
        } else if (!added.isEmpty()) {
            logger().info(who + " (" + event.connection().platform() + "): added " + added.size()
                    + (slim ? " slim" : "") + " blueprint pack(s), " + mib(bytes) + " MiB in all: "
                    + String.join(", ", added));
        }
    }

    private static String mib(long bytes) {
        return String.format(java.util.Locale.ROOT, "%.1f", bytes / (1024.0 * 1024.0));
    }

    /** The slot copy of a pack, or null (logged) when the source is missing or can't be rewritten. */
    private Path slotCopy(Path source, int slot) {
        if (!Files.isRegularFile(source)) {
            logger().warning("Blueprint pack missing: " + source);
            return null;
        }
        try {
            return slotPacks.get(source, slot);
        } catch (IOException | RuntimeException e) {
            logger().error("Could not build the slot " + slot + " copy of " + source.getFileName(), e);
            return null;
        }
    }

    /** The slim variant of a pack's slot copy, or null (logged) when it can't be made: the full copy is sent then. */
    private Path slimCopy(Path source, int slot) {
        if (!Files.isRegularFile(source)) {
            return null;   // slotCopy reports it
        }
        try {
            return slotPacks.getSlim(source, slot);
        } catch (IOException | RuntimeException e) {
            logger().error("Could not build the slim slot " + slot + " copy of " + source.getFileName(), e);
            return null;
        }
    }

    /** Poller thread, every few seconds: make sure every active tile's slot copy exists (and is loaded) before anyone joins. */
    private void prebuild() {
        try {
            for (ActiveFile.Tile t : active.get().withPacks()) {
                if (t.slot() != null && t.slot() < poolSize) {
                    Path source = packsDir.resolve(t.pack());
                    if (Files.isRegularFile(source)) {
                        Path copy = slotCopy(source, t.slot());
                        if (copy != null) {
                            pack(copy);
                        }
                        Path slim = copy == null || !(slimRule.addsTo(skipRule) || skipAllow.allows(t.tile())) ? null : slimCopy(source, t.slot());
                        if (slim != null) {
                            pack(slim);
                        }
                    }
                }
            }
        } catch (RuntimeException e) {
            logger().error("Could not prepare blueprint packs", e);
        }
    }

    /** ResourcePack.create reads and hashes the whole file, so reuse it until the file changes. */
    private synchronized ResourcePack pack(Path file) {
        try {
            if (!Files.isRegularFile(file)) {
                logger().warning("Blueprint pack missing: " + file);
                packCache.remove(file);
                return null;
            }
            long mtime = Files.getLastModifiedTime(file).toMillis();
            long size = Files.size(file);
            CachedPack c = packCache.get(file);
            if (c == null || c.mtime() != mtime || c.size() != size) {
                c = new CachedPack(mtime, size, ResourcePack.create(PackCodec.path(file)));
                packCache.put(file, c);
                packCache.keySet().removeIf(p -> !Files.exists(p));   // superseded slot copies
                logger().info("Loaded blueprint pack " + file.getFileName() + " (" + c.pack().manifest().header().name()
                        + ", " + c.pack().manifest().header().uuid() + ")");
            }
            return c.pack();
        } catch (IOException | RuntimeException e) {
            logger().error("Could not load blueprint pack " + file, e);
            packCache.remove(file);
            return null;
        }
    }

    // ------------------------------------------------------------------ carrier -> houseofel:blueprint_<slot>

    /** Netty thread, once per Bedrock viewer per carrier. ignoreCancelled = true means "also run for cancelled events". */
    @Subscribe(ignoreCancelled = true)
    public void onSpawn(ServerSpawnEntityEvent event) {
        if (active == null || defs.isEmpty() || !event.entityType().is(CARRIER_TYPE)) {
            return;
        }
        ActiveFile.Tile tile = active.get().byCarrier(event.uuid());
        if (tile == null) {
            return;
        }
        GeyserConnection conn = event.connection();
        if (skipRule.applies(conn.platform(), conn.bedrockUsername()) && !skipAllow.allows(tile.tile())) {
            return;   // HEL-Blueprint hides this carrier from them; if one still comes it stays Geyser's invisible stand-in
        }
        int slot = tile.slot() == null ? -1 : tile.slot();
        Kind kind = kind(slot);
        Map<Integer, String> got = loaded.get(conn);
        // Unslotted tiles (older plugin) only need the plain pack loaded at all; those can collide, as before slots.
        boolean has = got != null && (slot < 0 ? got.containsKey(-1) : tile.loadKey().equals(got.get(slot)));
        if (kind == null || !has) {
            // Their session doesn't have this tile's pack in this slot (it came after they joined, or the slot now
            // holds another tile): drawing it would show the wrong hologram. HEL-Blueprint told them to rejoin.
            logger().info(conn.bedrockUsername() + ": carrier " + event.uuid() + " (" + tile.tile()
                    + ") left hidden; their session doesn't have that pack in slot " + slot + " (rejoin needed)");
            return;
        }
        event.definition(kind.def());
        UUID player = conn.javaUuid();
        UUID carrier = event.uuid();
        converted.computeIfAbsent(conn, k -> new ConcurrentHashMap<>()).put(carrier, kind);
        event.preSpawnConsumer(entity -> {
            // Geyser shows text_display as a scale-0 armour stand; the hologram needs a normal scale.
            entity.override(GeyserEntityDataTypes.SCALE, 1.0f);
            entity.override(GeyserEntityDataTypes.WIDTH, 1.0f);
            entity.override(GeyserEntityDataTypes.HEIGHT, 1.0f);
            if (kind.hasProps() && player != null) {
                // A fresh copy starts at the property defaults; give it this player's view of this tile straight away.
                ViewsFile.View v = views.of(player, tile.tile());
                apply(entity, kind, v);
                pushed.computeIfAbsent(player, k -> new ConcurrentHashMap<>()).put(carrier, v);
            }
        });
        logger().info(conn.bedrockUsername() + ": carrier " + carrier + " -> "
                + idOf(slot) + " (" + tile.tile() + ")");
    }
}
