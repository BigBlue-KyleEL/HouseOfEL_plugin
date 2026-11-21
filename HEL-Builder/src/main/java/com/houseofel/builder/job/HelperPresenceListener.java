package com.houseofel.builder.job;

import com.houseofel.builder.npc.BuilderNpcService;
import net.citizensnpcs.api.event.NPCDeathEvent;
import net.citizensnpcs.api.event.NPCDespawnEvent;
import net.citizensnpcs.api.event.NPCSpawnEvent;
import org.bukkit.Location;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.logging.Logger;

/**
 * Watches Citizens' spawn/despawn/death events for Helpers that have a job, so a job can
 * tell a real death from Citizens swapping the entity out (see {@link HelperTether}), and
 * so the log says WHY a working Helper's entity went away. The live 2026-11-21 case
 * (Walter re-spawned twice right after a scaffold step) left no trace of the reason;
 * these lines are what the next occurrence will be diagnosed from.
 */
public final class HelperPresenceListener implements Listener {

    private final JobManager jobManager;
    private final Logger logger;

    public HelperPresenceListener(JobManager jobManager, Logger logger) {
        this.jobManager = jobManager;
        this.logger = logger;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(NPCDeathEvent event) {
        if (jobManager.find(event.getNPC().getId()) != null) {
            jobManager.noteDeath(event.getNPC().getId());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDespawn(NPCDespawnEvent event) {
        JobTask task = jobManager.find(event.getNPC().getId());
        if (task == null || task.isPaused()) return;
        Location at = event.getNPC().getEntity() == null ? null : event.getNPC().getEntity().getLocation();
        logger.info("[helper] " + BuilderNpcService.baseNameOf(event.getNPC()) + " (NPC #" + event.getNPC().getId()
                + ") despawned mid-job, reason " + event.getReason() + (at == null ? "" : " at " + describe(at)));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSpawn(NPCSpawnEvent event) {
        JobTask task = jobManager.find(event.getNPC().getId());
        if (task == null || task.isPaused()) return;
        logger.info("[helper] " + BuilderNpcService.baseNameOf(event.getNPC()) + " (NPC #" + event.getNPC().getId()
                + ") spawned mid-job, reason " + event.getReason() + " at " + describe(event.getLocation()));
    }

    /** The Bukkit-level reason the entity left the world (unload, discard, death...), for the same diagnosis. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntityRemoved(org.bukkit.event.entity.EntityRemoveEvent event) {
        var npc = net.citizensnpcs.api.CitizensAPI.getNPCRegistry().getNPC(event.getEntity());
        if (npc == null) return;
        JobTask task = jobManager.find(npc.getId());
        if (task == null || task.isPaused()) return;
        logger.info("[helper] " + BuilderNpcService.baseNameOf(npc) + " (NPC #" + npc.getId()
                + ") entity removed from the world mid-job, cause " + event.getCause()
                + " at " + describe(event.getEntity().getLocation()));
    }

    private static String describe(Location at) {
        return at.getBlockX() + "," + at.getBlockY() + "," + at.getBlockZ();
    }
}
