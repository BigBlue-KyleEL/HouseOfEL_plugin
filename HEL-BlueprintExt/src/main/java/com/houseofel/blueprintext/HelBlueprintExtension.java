package com.houseofel.blueprintext;

import org.geysermc.event.subscribe.Subscribe;
import org.geysermc.geyser.api.entity.custom.CustomEntityDefinition;
import org.geysermc.geyser.api.entity.data.GeyserEntityDataTypes;
import org.geysermc.geyser.api.event.bedrock.SessionLoadResourcePacksEvent;
import org.geysermc.geyser.api.event.java.ServerSpawnEntityEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineEntitiesEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserPostInitializeEvent;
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
import java.util.Objects;
import java.util.Properties;
import java.util.UUID;

/**
 * Bedrock half of "Java controls, Bedrock follows" (HEL-Blueprint is the Paper half).
 *
 * <ul>
 *   <li>Registers the custom entity houseofel:blueprint (the client entity in every *.blueprint.mcpack).</li>
 *   <li>When the Java carrier named in active.json spawns for a Bedrock player, sends it as
 *       houseofel:blueprint instead of Geyser's usual text_display stand-in.</li>
 *   <li>When a Bedrock session loads its packs, adds only the active tile's pack from packs/
 *       (nothing when no tile is active). Per session, so changing tiles never touches Geyser's global packs.</li>
 * </ul>
 *
 * No classes are shared with the plugin; active.json is the whole contract.
 */
public class HelBlueprintExtension implements Extension {

    private static final Identifier BLUEPRINT_ID = Identifier.of("houseofel:blueprint");
    // Geyser drops item_display/block_display before the Entity API sees them; text_display gets through
    // (weapon-visuals spike 2026-10-11).
    private static final Identifier CARRIER_TYPE = Identifier.of("minecraft:text_display");

    private CustomEntityDefinition blueprintDef;
    private ActiveFile active;
    private Path packsDir;
    private Path activeOverride;

    private Path cachedPackPath;
    private long cachedPackMtime;
    private long cachedPackSize;
    private ResourcePack cachedPack;

    @Subscribe
    public void onDefineEntities(GeyserDefineEntitiesEvent event) {
        blueprintDef = CustomEntityDefinition.of(BLUEPRINT_ID);
        event.register(blueprintDef);
        logger().info("Registered custom entity " + BLUEPRINT_ID);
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
        ActiveFile.Snapshot now = active.get();
        logger().info("Packs from " + packsDir + "; active.json at " + locateActiveFile()
                + "; current tile: " + (now.tile() == null ? "none" : now.tile()));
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

    @Subscribe
    public void onLoadPacks(SessionLoadResourcePacksEvent event) {
        if (active == null) {
            return;
        }
        ActiveFile.Snapshot s = active.get();
        String who = event.connection().bedrockUsername();
        if (!s.hasPack()) {
            if (active.problem() != null) {
                logger().debug(who + ": no blueprint pack (" + active.problem() + ")");
            }
            return;
        }
        ResourcePack pack = pack(packsDir.resolve(s.pack()));
        if (pack == null) {
            return;
        }
        UUID manifestUuid = pack.manifest().header().uuid();
        if (s.packUuid() != null && !s.packUuid().equals(manifestUuid)) {
            logger().warning(s.pack() + " has manifest UUID " + manifestUuid + " but tiles.json says "
                    + s.packUuid() + " (sending it anyway; fix tiles.json)");
        }
        try {
            // Non-deprecated form (the boolean register(pack) is deprecated in 2.11.3); no options = Geyser defaults.
            event.register(pack, new ResourcePackOption<?>[0]);
            logger().info(who + ": added blueprint pack " + s.pack() + " for " + s.tile());
        } catch (ResourcePackException e) {
            logger().warning(who + ": Geyser refused " + s.pack() + " (" + e.cause()
                    + "; already in Geyser's global packs folder?)");
        }
    }

    /** ResourcePack.create reads and hashes the whole file, so reuse it until the file changes. */
    private synchronized ResourcePack pack(Path file) {
        try {
            if (!Files.isRegularFile(file)) {
                logger().warning("Blueprint pack missing: " + file);
                return null;
            }
            long mtime = Files.getLastModifiedTime(file).toMillis();
            long size = Files.size(file);
            if (cachedPack == null || !file.equals(cachedPackPath) || mtime != cachedPackMtime || size != cachedPackSize) {
                cachedPack = ResourcePack.create(PackCodec.path(file));
                cachedPackPath = file;
                cachedPackMtime = mtime;
                cachedPackSize = size;
                logger().info("Loaded blueprint pack " + file.getFileName() + " (" + cachedPack.manifest().header().name()
                        + ", " + cachedPack.manifest().header().uuid() + ")");
            }
            return cachedPack;
        } catch (IOException | RuntimeException e) {
            logger().error("Could not load blueprint pack " + file, e);
            cachedPack = null;
            return null;
        }
    }

    // ------------------------------------------------------------------ carrier -> houseofel:blueprint

    /** Netty thread, once per Bedrock viewer. ignoreCancelled = true means "also run for cancelled events". */
    @Subscribe(ignoreCancelled = true)
    public void onSpawn(ServerSpawnEntityEvent event) {
        if (active == null || blueprintDef == null || !event.entityType().is(CARRIER_TYPE)) {
            return;
        }
        ActiveFile.Snapshot s = active.get();
        if (s.carrierUuid() == null || !Objects.equals(s.carrierUuid(), event.uuid())) {
            return;
        }
        event.definition(blueprintDef);
        event.preSpawnConsumer(entity -> {
            // Geyser shows text_display as a scale-0 armour stand; the hologram needs a normal scale.
            entity.override(GeyserEntityDataTypes.SCALE, 1.0f);
            entity.override(GeyserEntityDataTypes.WIDTH, 1.0f);
            entity.override(GeyserEntityDataTypes.HEIGHT, 1.0f);
        });
        logger().info(event.connection().bedrockUsername() + ": carrier " + event.uuid() + " -> " + BLUEPRINT_ID
                + " (" + s.tile() + ")");
    }
}
