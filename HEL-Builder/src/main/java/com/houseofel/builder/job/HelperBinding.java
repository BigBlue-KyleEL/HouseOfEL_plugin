package com.houseofel.builder.job;

import com.houseofel.builder.npc.BuilderNpcService;
import net.citizensnpcs.api.npc.NPC;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;

import java.util.logging.Logger;

/**
 * The server side of {@link HelperTether}: binds a job to its Helper by NPC id, and on a
 * respawn carries what lived on the old entity over to the new one — the tool in hand and
 * the walk that was in progress. The Groundworker model re-attaches itself on Citizens'
 * spawn event, and the floating job label follows whatever entity the job hands it, so
 * neither needs anything here.
 */
final class HelperBinding {

    private final NPC npc;
    private final Logger logger;
    private final HelperTether<Entity> tether;
    /** Where the navigator was heading on the last tick the entity was fine. */
    private Location lastNavTarget;
    private Location lastSeenAt;

    HelperBinding(NPC npc, Entity initial, JobManager jobManager, Logger logger) {
        this.npc = npc;
        this.logger = logger;
        this.lastSeenAt = initial.getLocation();
        jobManager.clearDeath(npc.getId());
        this.tether = new HelperTether<>(initial, npc::getEntity, Entity::isValid,
                HelperBinding::diedRatherThanRemoved, () -> jobManager.diedDuringJob(npc.getId()),
                HelperTether.DEFAULT_GRACE_TICKS);
    }

    private static boolean diedRatherThanRemoved(Entity entity) {
        return entity instanceof LivingEntity living && living.getHealth() <= 0;
    }

    /** Call first thing every job tick. See {@link HelperTether.Status} for what each result asks of the job. */
    HelperTether.Status check() {
        HelperTether.Status status = tether.check();
        String name = BuilderNpcService.baseNameOf(npc);
        switch (status) {
            case OK -> {
                lastSeenAt = tether.bound().getLocation();
                lastNavTarget = npc.getNavigator().isNavigating() ? npc.getNavigator().getTargetAsLocation() : null;
            }
            case REBOUND -> {
                Entity entity = tether.bound();
                logger.info("[helper] " + name + "'s entity was replaced mid-job (Citizens respawned NPC #"
                        + npc.getId() + " at " + describe(entity.getLocation()) + ") — re-bound, job continues.");
                if (lastNavTarget != null && lastNavTarget.getWorld() == entity.getWorld()) {
                    npc.getNavigator().setTarget(lastNavTarget);
                }
            }
            case WAITING -> {
                if (tether.missingTicks() == 1) {
                    logger.info("[helper] " + name + " (NPC #" + npc.getId() + ") has no entity mid-job, last seen at "
                            + describe(lastSeenAt) + " — waiting up to "
                            + HelperTether.DEFAULT_GRACE_TICKS / 20 + " s for Citizens to respawn it.");
                }
            }
            case LOST -> logger.warning("[helper] " + name + " (NPC #" + npc.getId() + ") stayed despawned for "
                    + HelperTether.DEFAULT_GRACE_TICKS / 20 + " s — pausing the job for resume.");
            case DIED -> { }
        }
        return status;
    }

    Entity entity() {
        return tether.bound();
    }

    /** Puts the tool the old entity was holding into the new entity's hand; returns the new equipment. */
    EntityEquipment moveTool(EntityEquipment oldEquipment) {
        if (!(tether.bound() instanceof LivingEntity living) || living.getEquipment() == null) {
            return oldEquipment;
        }
        EntityEquipment fresh = living.getEquipment();
        ItemStack held = oldEquipment == null ? null : oldEquipment.getItemInMainHand();
        if (held != null && !held.getType().isAir()) {
            fresh.setItemInMainHand(held.clone());
        }
        return fresh;
    }

    /** A parked job is being resumed: give Citizens a fresh grace period. */
    void resetGrace() {
        tether.resetGrace();
    }

    private static String describe(Location at) {
        return at == null ? "?" : at.getBlockX() + "," + at.getBlockY() + "," + at.getBlockZ();
    }
}
