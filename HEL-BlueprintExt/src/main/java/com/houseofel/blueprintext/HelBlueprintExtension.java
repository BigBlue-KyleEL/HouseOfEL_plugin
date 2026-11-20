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
import java.io.InputStream;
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
 *   <li>Registers the custom entity houseofel:blueprint (the client entity in every *.blueprint.mcpack).</li>
 *   <li>When any Java carrier listed in active.json spawns for a Bedrock player, sends it as
 *       houseofel:blueprint instead of Geyser's usual text_display stand-in (one carrier per active tile).</li>
 *   <li>When a Bedrock session loads its packs, adds the pack of every active tile from packs/
 *       (nothing when no tile is active). Per session, so changing tiles never touches Geyser's global packs.</li>
 *   <li>Gives houseofel:blueprint four properties (layer, layer_mode, opacity, visible) that the pack's
 *       rewritten HoloPrint script reads (flatten-pack.py, server controls), and keeps each Bedrock player's own
 *       copy of each carrier in step with their entry in views.json (per tile, falling back to their base view).
 *       Every player has their own copy, so each builder controls their own view of each tile.</li>
 * </ul>
 *
 * No classes are shared with the plugin; active.json and views.json are the whole contract.
 */
public class HelBlueprintExtension implements Extension {

    private static final Identifier BLUEPRINT_ID = Identifier.of("houseofel:blueprint");
    // Geyser drops item_display/block_display before the Entity API sees them; text_display gets through
    // (weapon-visuals spike 2026-10-11).
    private static final Identifier CARRIER_TYPE = Identifier.of("minecraft:text_display");
    private static final long VIEW_POLL_MS = 250;

    private CustomEntityDefinition blueprintDef;
    private ActiveFile active;
    private ViewsFile views;
    private Path packsDir;
    private Path activeOverride;

    private GeyserIntEntityProperty layerProp;
    private GeyserIntEntityProperty layerModeProp;
    private GeyserIntEntityProperty opacityProp;
    private GeyserBooleanEntityProperty visibleProp;
    /** Java UUID -> (carrier UUID -> view last sent to that player's copy of that carrier). */
    private final Map<UUID, Map<UUID, ViewsFile.View>> pushed = new ConcurrentHashMap<>();
    private ScheduledExecutorService viewPoller;

    /** One loaded pack file, reused until the file changes. */
    private record CachedPack(long mtime, long size, ResourcePack pack) {
    }

    private final Map<Path, CachedPack> packCache = new HashMap<>();

    @Subscribe
    public void onDefineEntities(GeyserDefineEntitiesEvent event) {
        blueprintDef = CustomEntityDefinition.of(BLUEPRINT_ID);
        event.register(blueprintDef);
        logger().info("Registered custom entity " + BLUEPRINT_ID);
    }

    @Subscribe
    public void onDefineProperties(GeyserDefineEntityPropertiesEvent event) {
        ViewsFile.View d = ViewsFile.View.DEFAULT;
        layerProp = event.registerIntegerProperty(BLUEPRINT_ID, Identifier.of("houseofel:layer"), 0, ViewsFile.MAX_LAYER, d.layer());
        layerModeProp = event.registerIntegerProperty(BLUEPRINT_ID, Identifier.of("houseofel:layer_mode"), 0, 2, d.mode());
        opacityProp = event.registerIntegerProperty(BLUEPRINT_ID, Identifier.of("houseofel:opacity"), 0, ViewsFile.MAX_OPACITY, d.opacity());
        visibleProp = event.registerBooleanProperty(BLUEPRINT_ID, Identifier.of("houseofel:visible"), d.visible());
        logger().info("Registered properties houseofel:layer, layer_mode, opacity, visible on " + BLUEPRINT_ID);
    }

    @Subscribe
    public void onPostInit(GeyserPostInitializeEvent event) {
        packsDir = dataFolder().resolve("packs");
        try {
            Files.createDirectories(packsDir);
        } catch (IOException e) {
            logger().error("Could not create " + packsDir, e);
        }
        activeOverride = readOverride();
        active = new ActiveFile(this::locateActiveFile);
        views = new ViewsFile(() -> {
            Path a = locateActiveFile();
            return a == null ? null : a.resolveSibling("views.json");
        });
        ActiveFile.Snapshot now = active.get();
        logger().info("Packs from " + packsDir + "; active.json at " + locateActiveFile()
                + "; active tiles: " + (now.tiles().isEmpty() ? "none" : tileIds(now)));
        if (layerProp != null) {
            viewPoller = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "HEL-BlueprintExt views");
                t.setDaemon(true);
                return t;
            });
            viewPoller.scheduleWithFixedDelay(this::pushViews, 1000, VIEW_POLL_MS, TimeUnit.MILLISECONDS);
        } else {
            logger().warning("Entity properties were not registered; Bedrock hologram controls are off");
        }
    }

    @Subscribe
    public void onShutdown(GeyserShutdownEvent event) {
        if (viewPoller != null) {
            viewPoller.shutdownNow();
        }
    }

    @Subscribe
    public void onDisconnect(SessionDisconnectEvent event) {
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
                if (player == null) {
                    continue;
                }
                Map<UUID, ViewsFile.View> mine = pushed.computeIfAbsent(player, k -> new ConcurrentHashMap<>());
                mine.keySet().removeIf(c -> s.byCarrier(c) == null);
                ViewsFile.PlayerViews pv = all.getOrDefault(player, ViewsFile.PlayerViews.DEFAULT);
                for (ActiveFile.Tile t : s.tiles()) {
                    UUID carrier = t.carrierUuid();
                    if (carrier == null) {
                        continue;
                    }
                    ViewsFile.View v = pv.of(t.tile());
                    if (v.equals(mine.get(carrier))) {
                        continue;
                    }
                    GeyserEntity copy = conn.entities().byUuid(carrier);
                    if (copy == null) {
                        continue;   // carrier not spawned for them yet; onSpawn applies it
                    }
                    apply(copy, v);
                    mine.put(carrier, v);
                    logger().debug(conn.bedrockUsername() + ": blueprint view of " + t.tile() + " " + v);
                }
            }
        } catch (RuntimeException e) {
            logger().error("Could not update blueprint views", e);
        }
    }

    private static String tileIds(ActiveFile.Snapshot s) {
        return String.join(", ", s.tiles().stream().map(ActiveFile.Tile::tile).toList());
    }

    /** Safe from any thread: Geyser runs it on the session's event loop. false = queue the packet normally. */
    private void apply(GeyserEntity entity, ViewsFile.View v) {
        entity.updatePropertiesBatched(batch -> {
            batch.update(layerProp, v.layer());
            batch.update(layerModeProp, v.mode());
            batch.update(opacityProp, v.opacity());
            batch.update(visibleProp, v.visible());
        }, false);
    }

    /** Optional dataFolder/config.properties with active-file=<path>, for unusual folder layouts. */
    private Path readOverride() {
        Path config = dataFolder().resolve("config.properties");
        if (!Files.isRegularFile(config)) {
            return null;
        }
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(config)) {
            p.load(in);
        } catch (IOException e) {
            logger().warning("Could not read " + config + ": " + e.getMessage());
            return null;
        }
        String value = p.getProperty("active-file");
        return value == null || value.isBlank() ? null : Path.of(value.trim());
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

    /** Adds the pack of every active tile (each pack file once) to this Bedrock session. */
    @Subscribe
    public void onLoadPacks(SessionLoadResourcePacksEvent event) {
        if (active == null) {
            return;
        }
        ActiveFile.Snapshot s = active.get();
        String who = event.connection().bedrockUsername();
        List<ActiveFile.Tile> withPacks = s.withPacks();
        if (withPacks.isEmpty()) {
            if (active.problem() != null) {
                logger().debug(who + ": no blueprint pack (" + active.problem() + ")");
            }
            return;
        }
        List<String> added = new ArrayList<>();
        for (ActiveFile.Tile t : withPacks) {
            ResourcePack pack = pack(packsDir.resolve(t.pack()));
            if (pack == null) {
                continue;
            }
            UUID manifestUuid = pack.manifest().header().uuid();
            if (t.packUuid() != null && !t.packUuid().equals(manifestUuid)) {
                logger().warning(t.pack() + " has manifest UUID " + manifestUuid + " but tiles.json says "
                        + t.packUuid() + " (sending it anyway; fix tiles.json)");
            }
            try {
                // Non-deprecated form (the boolean register(pack) is deprecated in 2.11.3); no options = Geyser defaults.
                event.register(pack, new ResourcePackOption<?>[0]);
                added.add(t.tile());
            } catch (ResourcePackException e) {
                logger().warning(who + ": Geyser refused " + t.pack() + " (" + e.cause()
                        + "; already in Geyser's global packs folder, or two tiles share a manifest UUID?)");
            }
        }
        if (!added.isEmpty()) {
            logger().info(who + ": added " + added.size() + " blueprint pack(s) for " + String.join(", ", added));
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

    // ------------------------------------------------------------------ carrier -> houseofel:blueprint

    /** Netty thread, once per Bedrock viewer per carrier. ignoreCancelled = true means "also run for cancelled events". */
    @Subscribe(ignoreCancelled = true)
    public void onSpawn(ServerSpawnEntityEvent event) {
        if (active == null || blueprintDef == null || !event.entityType().is(CARRIER_TYPE)) {
            return;
        }
        ActiveFile.Tile tile = active.get().byCarrier(event.uuid());
        if (tile == null) {
            return;
        }
        event.definition(blueprintDef);
        UUID player = event.connection().javaUuid();
        UUID carrier = event.uuid();
        event.preSpawnConsumer(entity -> {
            // Geyser shows text_display as a scale-0 armour stand; the hologram needs a normal scale.
            entity.override(GeyserEntityDataTypes.SCALE, 1.0f);
            entity.override(GeyserEntityDataTypes.WIDTH, 1.0f);
            entity.override(GeyserEntityDataTypes.HEIGHT, 1.0f);
            if (layerProp != null && player != null) {
                // A fresh copy starts at the property defaults; give it this player's view of this tile straight away.
                ViewsFile.View v = views.of(player, tile.tile());
                apply(entity, v);
                pushed.computeIfAbsent(player, k -> new ConcurrentHashMap<>()).put(carrier, v);
            }
        });
        logger().info(event.connection().bedrockUsername() + ": carrier " + carrier + " -> " + BLUEPRINT_ID
                + " (" + tile.tile() + ")");
    }
}
