package com.houseofel.travel.logic;

import java.util.Set;

/**
 * Decides whether a teleport is a pkWaystones waystone trip.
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

    public enum Decision {
        SWOOP, DISABLED, NOT_COMMAND, NO_WAYSTONE_TAG, ALREADY_TRAVELLING, OWN_TELEPORT, IN_VEHICLE, TOO_SHORT,
        NO_DESTINATION
    }

    /** What to do with a teleport of a traveller that we did not start ourselves. */
    public enum InFlight {
        /** Refuse it: spectator hops, portals, pearls and chorus fruit must not move someone mid-swoop. */
        CANCEL,
        /** A real move by an admin command or another plugin: end the swoop and let it win. */
        ABORT,
        /** Server-side setbacks (a refused move snaps back with cause UNKNOWN) and the like: harmless, allow. */
        ALLOW
    }

    public static InFlight inFlight(String cause) {
        return switch (cause) {
            case "SPECTATE", "NETHER_PORTAL", "END_PORTAL", "END_GATEWAY", "ENDER_PEARL", "CHORUS_FRUIT",
                 "CONSUMABLE_EFFECT" -> InFlight.CANCEL;
            case "COMMAND", "PLUGIN" -> InFlight.ABORT;
            default -> InFlight.ALLOW;
        };
    }

    /**
     * @param cause             the teleport cause name ({@code PlayerTeleportEvent.TeleportCause#name()})
     * @param tags              the player's scoreboard tags at event time
     * @param horizontalDistance distance of the trip (ignored when {@code sameWorld} is false)
     */
    public static Decision decide(boolean enabled, String cause, Set<String> tags, String waystoneTag,
                                  boolean destinationKnown, boolean alreadyTravelling, boolean ownTeleport,
                                  boolean inVehicle, boolean skipInVehicle, boolean sameWorld,
                                  double horizontalDistance, double minDistance) {
        if (!enabled) return Decision.DISABLED;
        if (ownTeleport) return Decision.OWN_TELEPORT;
        if (!"COMMAND".equals(cause)) return Decision.NOT_COMMAND;
        if (tags == null || !tags.contains(waystoneTag)) return Decision.NO_WAYSTONE_TAG;
        if (!destinationKnown) return Decision.NO_DESTINATION;
        if (alreadyTravelling) return Decision.ALREADY_TRAVELLING;
        if (inVehicle && skipInVehicle) return Decision.IN_VEHICLE;
        if (sameWorld && horizontalDistance < minDistance) return Decision.TOO_SHORT;
        return Decision.SWOOP;
    }
}
