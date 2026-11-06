package com.houseofel.travel.logic;

import java.util.Set;

/**
 * Decides whether a teleport is a pkWaystones waystone trip that the GTP client should animate.
 *
 * <p>How a waystone teleport reaches the server (checked against pk_waystones V.3.5.1 and Paper 26.1.2-74):
 * the datapack's {@code blocks/waystone/use/gui/triggers/tp/group_tp} function runs
 * {@code execute in <dim> run tp @s <x> <y> <z>}. Paper's {@code /tp} calls
 * {@code Entity#teleportTo(..., TeleportCause.COMMAND)}, so every waystone trip is a {@code PlayerTeleportEvent}
 * with cause COMMAND. During that function the traveller carries the datapack's scoreboard tag
 * {@code pk.current.player} (added and removed inside {@code blocks/waystone/use/tick} the same tick), which an
 * ordinary {@code /tp} by an admin does not have. Neither pkWaystonesCompanion nor pkWaystonesFix fires an event
 * or exposes a teleport API, so this event + tag is the hook; their jars and the datapack stay untouched.
 */
public final class TeleportDetector {
    private TeleportDetector() {}

    public static final String WAYSTONE_TAG = "pk.current.player";

    public enum Decision {
        /** Hold the teleport and let the client's GTP swoop hand it over. */
        BRIDGE,
        DISABLED, OWN_TELEPORT, NOT_COMMAND, NO_WAYSTONE_TAG, NO_DESTINATION, NOT_ALIVE,
        /** The client asked (bypass packet) not to wrap its next teleport. */
        BYPASSED,
        /** Floodgate/Bedrock player: GTP is a Java mod. */
        BEDROCK,
        /** Java client without GTP (it never registered the start channel). */
        NO_GTP,
        /**
         * The waystone is moving a group (riding, or with a vehicle or leashed companion). The datapack teleports
         * those entities instantly; holding only the player back would break the leash or leave them behind.
         */
        GROUP
    }

    /**
     * @param bypassed  a bypass window was open for this player (already consumed by the caller)
     * @param groupTrip the player is riding, or the datapack flagged a vehicle/companion for this trip
     */
    public static Decision decide(boolean enabled, boolean ownTeleport, String cause, Set<String> tags,
                                  boolean destinationKnown, boolean alive, boolean bypassed, boolean bedrock,
                                  boolean gtpListening, boolean groupTrip) {
        if (ownTeleport) return Decision.OWN_TELEPORT;
        if (!enabled) return Decision.DISABLED;
        if (!"COMMAND".equals(cause)) return Decision.NOT_COMMAND;
        if (tags == null || !tags.contains(WAYSTONE_TAG)) return Decision.NO_WAYSTONE_TAG;
        if (!destinationKnown) return Decision.NO_DESTINATION;
        if (!alive) return Decision.NOT_ALIVE;
        if (bypassed) return Decision.BYPASSED;
        if (bedrock) return Decision.BEDROCK;
        if (!gtpListening) return Decision.NO_GTP;
        if (groupTrip) return Decision.GROUP;
        return Decision.BRIDGE;
    }

    /**
     * A teleport of a player whose waystone trip is still waiting for the ack, that we did not start. Paper's
     * setbacks (a refused move snapped back) come in as UNKNOWN and leave the trip alone; any real move (another
     * command, a plugin, a portal, a pearl) wins and drops the held trip.
     */
    public static boolean dropsPendingTrip(String cause) {
        return !"UNKNOWN".equals(cause);
    }

    /** GTP consumes the bypass window on the next real teleport, whatever it is; setbacks do not count. */
    public static boolean consumesBypass(String cause) {
        return !"UNKNOWN".equals(cause);
    }
}
