package com.houseofel.builder.npc.summon;

import com.houseofel.builder.death.DeathRecordStore;
import com.houseofel.builder.job.JobManager;
import com.houseofel.builder.npc.BuilderNpcService;
import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.npc.NPC;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.Plugin;

import java.util.EnumSet;
import java.util.Set;

/**
 * Calls a living Helper to its owner's side — the one shared entry point for the chat
 * phrase ({@link HelperSummonListener}) and any future {@code /builder summon}. Main thread only.
 *
 * <p>A spawned Helper is teleported; one Citizens despawned with its chunk is spawned at
 * the destination. Refuses — and never moves him — while he is mid-job, lies fallen with a
 * pending Work Ledger (that book is the only way back from death), or is in another world.
 */
public final class HelperSummonService {

    public enum Outcome { SUMMONED, BUSY, FALLEN, OTHER_WORLD, NO_SAFE_SPOT }

    static final String CONFIG_ROOT = "helper-summon";

    private static final Set<Material> HAZARDS = EnumSet.of(
            Material.LAVA, Material.FIRE, Material.SOUL_FIRE, Material.MAGMA_BLOCK, Material.CACTUS,
            Material.CAMPFIRE, Material.SOUL_CAMPFIRE, Material.SWEET_BERRY_BUSH, Material.POWDER_SNOW,
            Material.WITHER_ROSE, Material.POINTED_DRIPSTONE, Material.COBWEB);

    private final Plugin plugin;
    private final JobManager jobManager;
    private final DeathRecordStore deathRecordStore;

    public HelperSummonService(Plugin plugin, JobManager jobManager, DeathRecordStore deathRecordStore) {
        this.plugin = plugin;
        this.jobManager = jobManager;
        this.deathRecordStore = deathRecordStore;
    }

    /** Summon and tell the player how it went, in the Helper's own voice. */
    public Outcome summonAndReply(Player player, NPC npc) {
        Outcome outcome = summon(player, npc);
        player.sendMessage(Component.text(reply(outcome, BuilderNpcService.baseNameOf(npc)), NamedTextColor.YELLOW));
        return outcome;
    }

    public Outcome summon(Player player, NPC npc) {
        boolean spawned = npc.isSpawned() && npc.getEntity() != null;
        boolean fallen = !spawned && deathRecordStore.isPending(npc.getUniqueId());
        boolean busy = jobManager.find(npc.getId()) != null;
        World helperWorld = spawned ? npc.getEntity().getWorld() : worldOf(npc.getStoredLocation());
        boolean sameWorld = helperWorld == null || helperWorld.getUID().equals(player.getWorld().getUID());

        Outcome refusal = refusalFor(fallen, busy, sameWorld);
        if (refusal != null) return refusal;

        Location destination = destinationBeside(player);
        if (destination == null) return Outcome.NO_SAFE_SPOT;

        if (spawned) {
            jobManager.release(npc);
            npc.getNavigator().cancelNavigation();
            npc.teleport(destination, PlayerTeleportEvent.TeleportCause.PLUGIN);
        } else if (!npc.spawn(destination)) {
            plugin.getLogger().warning("Summon: Citizens refused to spawn " + BuilderNpcService.baseNameOf(npc)
                    + " (#" + npc.getId() + ") beside " + player.getName() + ".");
            return Outcome.NO_SAFE_SPOT;
        }
        // Citizens only writes saves.yml on its hourly autosave or a graceful stop; the dev
        // server is force-killed, so save now or the new position is lost on restart
        // (same reason as WorkLedgerRecoveryListener).
        CitizensAPI.getNPCRegistry().saveToStore();
        return Outcome.SUMMONED;
    }

    /** Which refusal applies, most serious first; null when nothing stands in the way. */
    static Outcome refusalFor(boolean fallen, boolean busy, boolean sameWorld) {
        if (fallen) return Outcome.FALLEN;
        if (busy) return Outcome.BUSY;
        if (!sameWorld) return Outcome.OTHER_WORLD;
        return null;
    }

    String reply(Outcome outcome, String name) {
        FileConfiguration config = plugin.getConfig();
        String key = switch (outcome) {
            case SUMMONED -> "success";
            case BUSY -> "busy";
            case FALLEN -> "fallen";
            case OTHER_WORLD -> "other-world";
            case NO_SAFE_SPOT -> "no-safe-spot";
        };
        String template = config.getString(CONFIG_ROOT + ".replies." + key, defaultReply(outcome));
        return template.replace("{name}", name);
    }

    static String defaultReply(Outcome outcome) {
        return switch (outcome) {
            case SUMMONED -> "{name}: Aye, good friend, I come anon!";
            case BUSY -> "{name}: Forgive me, friend, mine hands are full with labour. Bid me cease my task first.";
            case FALLEN -> "{name} lieth fallen. Seek the Work Ledger to raise him.";
            case OTHER_WORLD -> "{name}: Alas, I cannot reach thee from yonder realm.";
            case NO_SAFE_SPOT -> "{name}: I find no firm ground beside thee, friend.";
        };
    }

    private static World worldOf(Location location) {
        return location == null ? null : location.getWorld();
    }

    private static Location destinationBeside(Player player) {
        World world = player.getWorld();
        Location at = player.getLocation();
        SafeSpotFinder.Spot spot = SafeSpotFinder.find(at.getBlockX(), at.getBlockY(), at.getBlockZ(),
                (x, y, z) -> kindOf(world, x, y, z));
        if (spot == null) return null;
        Location destination = new Location(world, spot.x() + 0.5, spot.y(), spot.z() + 0.5);
        // Turn to face the player who called.
        org.bukkit.util.Vector toPlayer = at.toVector().subtract(destination.toVector());
        if (toPlayer.lengthSquared() > 1.0E-4) destination.setDirection(toPlayer);
        destination.setPitch(0f);
        return destination;
    }

    /** What a block counts as for {@link SafeSpotFinder} — shared with the clearing job's return-to-work step. */
    public static SafeSpotFinder.Kind kindOf(World world, int x, int y, int z) {
        if (y < world.getMinHeight() || y >= world.getMaxHeight()) return SafeSpotFinder.Kind.BLOCKED;
        Block block = world.getBlockAt(x, y, z);
        BlockData data = block.getBlockData();
        if (block.isLiquid() || (data instanceof Waterlogged w && w.isWaterlogged())) return SafeSpotFinder.Kind.LIQUID;
        if (HAZARDS.contains(block.getType())) return SafeSpotFinder.Kind.HAZARD;
        if (block.isPassable()) return SafeSpotFinder.Kind.OPEN;
        if (block.getType().isSolid()) return SafeSpotFinder.Kind.SOLID;
        return SafeSpotFinder.Kind.BLOCKED;
    }

    boolean enabled() {
        return plugin.getConfig().getBoolean(CONFIG_ROOT + ".enabled", true);
    }

    String phrase() {
        return plugin.getConfig().getString(CONFIG_ROOT + ".phrase", "prithee come hither");
    }

    long cooldownMillis() {
        return Math.max(0L, Math.round(plugin.getConfig().getDouble(CONFIG_ROOT + ".cooldown-seconds", 3.0) * 1000));
    }
}
