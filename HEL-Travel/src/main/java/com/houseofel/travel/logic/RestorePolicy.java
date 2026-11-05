package com.houseofel.travel.logic;

/** Where a traveller ends up when a swoop ends, however it ends. */
public final class RestorePolicy {
    private RestorePolicy() {}

    public enum Reason {
        /** The swoop played to the end. */
        COMPLETE,
        /** Logout or kick mid-swoop. */
        QUIT,
        /** Plugin disable or server stop. */
        DISABLE,
        /** An exception inside the swoop. */
        ERROR,
        /** Recovering a marker left by a crash or a restart, on the next join (or plugin enable). */
        RECOVERY,
        /** The player died (only possible via /kill and the like): respawn decides the position. */
        DEATH,
        /** Something else teleported the player mid-swoop: let that teleport win. */
        EXTERNAL_TELEPORT,
        /** Something else changed the player's game mode mid-swoop: hand back without moving them. */
        EXTERNAL_GAMEMODE
    }

    public enum Target { DESTINATION, ORIGIN, STAY }

    /**
     * @param destinationRefused another plugin cancelled our final teleport to the destination
     */
    public static Target target(Reason reason, boolean destinationWorldLoaded, boolean originWorldLoaded,
                                boolean destinationRefused) {
        return switch (reason) {
            case DEATH, EXTERNAL_TELEPORT -> Target.STAY;
            case EXTERNAL_GAMEMODE -> Target.STAY;
            default -> {
                if (destinationWorldLoaded && !destinationRefused) yield Target.DESTINATION;
                if (originWorldLoaded) yield Target.ORIGIN;
                yield Target.STAY;
            }
        };
    }

    /** Fallback when the chosen teleport itself fails: destination falls back to origin, origin to staying put. */
    public static Target fallback(Target failed, boolean originWorldLoaded) {
        return failed == Target.DESTINATION && originWorldLoaded ? Target.ORIGIN : Target.STAY;
    }
}
