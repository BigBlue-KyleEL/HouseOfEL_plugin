package com.houseofel.builder.visual;

/**
 * Keeps a Helper in one place while he celebrates a level (Kyle, 2026-12-23). The job stands still
 * with him: it asks {@link HelperVisuals#holding} every tick and does nothing, so none of its own
 * counters run. The entity itself is never frozen: he still falls and can still be hurt.
 */
final class LevelUpHold {
    enum Step {
        /** Not standing still yet; the clip has to wait. */ STOPPING,
        /** He stands: start the celebration now. */ PLAY,
        HOLDING,
        /** Let go at once and drop the rest of the celebration. */ CUT,
        /** Far longer than the clips take: let go, something went wrong. */ STUCK
    }

    /** He may still be falling or sliding when the hold starts; past this the clip starts anyway. */
    static final int STOP_LIMIT = 40;

    private final Object job;
    private final long since;
    private final long limit;
    private boolean playing;

    /** @param job the job that was running, or null when he had none (or a paused one) */
    LevelUpHold(Object job, long now, long limit) { this.job = job; this.since = now; this.limit = limit; }

    /** A celebration waits while he is in water or lava, or in the middle of something the job must finish. */
    static boolean mayStart(boolean wanted, boolean inFluid, boolean jobMustFinishFirst) {
        return wanted && !inFluid && !jobMustFinishFirst;
    }

    /**
     * @param running the job running now; null when there is none or it is paused
     * @param disturbed he was teleported (summoned), or water or lava reached him
     */
    Step tick(long now, Object running, boolean disturbed, boolean still) {
        if (disturbed || job != null && running != job) return Step.CUT;
        if (now - since > limit) return Step.STUCK;
        if (playing) return Step.HOLDING;
        if (!still && now - since < STOP_LIMIT) return Step.STOPPING;
        playing = true;
        return Step.PLAY;
    }
}
