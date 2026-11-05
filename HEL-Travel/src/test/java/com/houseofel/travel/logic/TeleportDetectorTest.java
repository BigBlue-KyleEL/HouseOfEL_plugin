package com.houseofel.travel.logic;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static com.houseofel.travel.logic.TeleportDetector.Decision.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

class TeleportDetectorTest {
    private static final String TAG = "pk.current.player";
    private static final Set<String> WAYSTONE = Set.of("some.other.tag", TAG);

    private static TeleportDetector.Decision d(boolean enabled, String cause, Set<String> tags, boolean known,
                                               boolean travelling, boolean own, boolean vehicle, boolean same,
                                               double dist, double min) {
        return TeleportDetector.decide(enabled, cause, tags, TAG, known, travelling, own, vehicle, true, same, dist, min);
    }

    @Test void waystoneTpFromTheDatapackSwoops() {
        assertEquals(SWOOP, d(true, "COMMAND", WAYSTONE, true, false, false, false, true, 300, 0));
        assertEquals(SWOOP, d(true, "COMMAND", WAYSTONE, true, false, false, false, false, 0, 50)); // other dim
    }

    @Test void plainAdminTpWithoutTheTagIsLeftAlone() {
        assertEquals(NO_WAYSTONE_TAG, d(true, "COMMAND", Set.of(), true, false, false, false, true, 300, 0));
        assertEquals(NO_WAYSTONE_TAG, d(true, "COMMAND", null, true, false, false, false, true, 300, 0));
    }

    @Test void otherCausesAreNeverWaystones() {
        for (String c : new String[]{"PLUGIN", "NETHER_PORTAL", "ENDER_PEARL", "SPECTATE", "UNKNOWN", "EXIT_BED"}) {
            assertEquals(NOT_COMMAND, d(true, c, WAYSTONE, true, false, false, false, true, 300, 0), c);
        }
    }

    @Test void killSwitchWins() {
        assertEquals(DISABLED, d(false, "COMMAND", WAYSTONE, true, false, false, false, true, 300, 0));
    }

    @Test void ourOwnTeleportsAreNeverIntercepted() {
        assertEquals(OWN_TELEPORT, d(true, "COMMAND", WAYSTONE, true, false, true, false, true, 300, 0));
    }

    @Test void midSwoopTeleportsAreCancelledAbortedOrAllowed() {
        for (String c : new String[]{"SPECTATE", "NETHER_PORTAL", "END_PORTAL", "END_GATEWAY", "ENDER_PEARL",
                "CHORUS_FRUIT"}) {
            assertEquals(TeleportDetector.InFlight.CANCEL, TeleportDetector.inFlight(c), c);
        }
        assertEquals(TeleportDetector.InFlight.ABORT, TeleportDetector.inFlight("COMMAND"));
        assertEquals(TeleportDetector.InFlight.ABORT, TeleportDetector.inFlight("PLUGIN"));
        // a refused Bedrock move is snapped back by Paper with cause UNKNOWN: must not end the swoop
        assertEquals(TeleportDetector.InFlight.ALLOW, TeleportDetector.inFlight("UNKNOWN"));
        assertEquals(TeleportDetector.InFlight.ALLOW, TeleportDetector.inFlight("DISMOUNT"));
    }

    @Test void edgeCases() {
        assertEquals(ALREADY_TRAVELLING, d(true, "COMMAND", WAYSTONE, true, true, false, false, true, 300, 0));
        assertEquals(IN_VEHICLE, d(true, "COMMAND", WAYSTONE, true, false, false, true, true, 300, 0));
        assertEquals(NO_DESTINATION, d(true, "COMMAND", WAYSTONE, false, false, false, false, true, 300, 0));
        assertEquals(TOO_SHORT, d(true, "COMMAND", WAYSTONE, true, false, false, false, true, 10, 32));
        assertEquals(SWOOP, TeleportDetector.decide(true, "COMMAND", WAYSTONE, TAG, true, false, false, true,
                false, true, 300, 0)); // vehicle skip turned off
    }
}
