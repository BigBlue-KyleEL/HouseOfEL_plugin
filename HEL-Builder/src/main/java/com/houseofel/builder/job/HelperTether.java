package com.houseofel.builder.job;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Keeps a running job tied to its Helper's NPC rather than to one particular entity.
 *
 * <p>Citizens can despawn a Helper's entity and spawn a fresh one at any moment (chunk
 * shuffles, teleports, its own "needs respawn" handling). Before this, every job held the
 * entity it was dispatched with and ended the moment that object went invalid — so a
 * respawn read exactly like the Helper vanishing for good (live 2026-11-21: Walter's
 * clearing job "disappeared mid-job" in the same second Citizens re-attached his model).
 *
 * <p>Each tick, {@link #check()} says what happened since the last tick:
 * <ul>
 *   <li>{@link Status#OK} — same entity, still valid.</li>
 *   <li>{@link Status#REBOUND} — the NPC has a new valid entity; the job must switch to
 *       {@link #bound()} (navigator target, tool, label) and carry on.</li>
 *   <li>{@link Status#WAITING} — no valid entity right now, still inside the grace
 *       period; the job should do nothing this tick.</li>
 *   <li>{@link Status#LOST} — still no entity once the grace period ran out; the job
 *       should be paused and saved, not thrown away.</li>
 *   <li>{@link Status#DIED} — a real death (the Death Policy owns what happens next);
 *       the job ends exactly as it always did.</li>
 * </ul>
 * Generic over the entity type so the decision logic is unit-tested without a server.
 */
final class HelperTether<E> {

    enum Status { OK, REBOUND, WAITING, LOST, DIED }

    /** How long a job waits for Citizens to bring the entity back: 10 s at one check per tick. */
    static final int DEFAULT_GRACE_TICKS = 20 * 10;

    private final Supplier<E> currentEntity;
    private final Predicate<E> isValid;
    private final Predicate<E> hasDied;
    private final BooleanSupplier deathReported;
    private final int graceTicks;

    private E bound;
    private int missingTicks;

    /**
     * @param initial       the entity the job was dispatched (or resumed) with
     * @param currentEntity the NPC's entity right now ({@code npc.getEntity()}), may be null
     * @param isValid       whether an entity is alive and in the world
     * @param hasDied       whether the previously bound entity died (not just got removed)
     * @param deathReported whether a death was reported for this NPC since the job began
     */
    HelperTether(E initial, Supplier<E> currentEntity, Predicate<E> isValid, Predicate<E> hasDied,
                 BooleanSupplier deathReported, int graceTicks) {
        this.bound = Objects.requireNonNull(initial, "initial");
        this.currentEntity = currentEntity;
        this.isValid = isValid;
        this.hasDied = hasDied;
        this.deathReported = deathReported;
        this.graceTicks = graceTicks;
    }

    Status check() {
        if (deathReported.getAsBoolean()) {
            return Status.DIED;
        }
        E current = currentEntity.get();
        if (current != null && isValid.test(current)) {
            missingTicks = 0;
            if (current == bound) {
                return Status.OK;
            }
            bound = current;
            return Status.REBOUND;
        }
        // The NPC has no usable entity. If the one we had actually died, that is the end
        // of the job; otherwise it was just removed and Citizens is expected to respawn it.
        if (missingTicks == 0 && hasDied.test(bound)) {
            return Status.DIED;
        }
        missingTicks++;
        if (missingTicks > graceTicks) {
            // The job parks itself on LOST; when it is resumed later the wait starts over.
            missingTicks = 0;
            return Status.LOST;
        }
        return Status.WAITING;
    }

    /** The entity the job should act through (the newest valid one seen). */
    E bound() {
        return bound;
    }

    /** Consecutive checks without a valid entity (0 while bound). */
    int missingTicks() {
        return missingTicks;
    }

    /** Starts the grace period over — used when a parked job is resumed. */
    void resetGrace() {
        missingTicks = 0;
    }
}
