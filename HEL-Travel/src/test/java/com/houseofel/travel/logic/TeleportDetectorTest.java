package com.houseofel.travel.logic;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static com.houseofel.travel.logic.TeleportDetector.Decision.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TeleportDetectorTest {
    private static final Set<String> WAYSTONE = Set.of("some.other.tag", TeleportDetector.WAYSTONE_TAG);

    /** A waystone trip by a living Java player with GTP, alone, no bypass: the one case that is bridged. */
    private static TeleportDetector.Decision base() {
        return TeleportDetector.decide(true, false, "COMMAND", WAYSTONE, true, true, false, false, true, false);
    }

    @Test void waystoneTripOfAGtpPlayerIsBridged() {
        assertEquals(BRIDGE, base());
    }

    @Test void plainAdminTpWithoutTheTagIsLeftAlone() {
        assertEquals(NO_WAYSTONE_TAG, TeleportDetector.decide(true, false, "COMMAND", Set.of(), true, true, false,
                false, true, false));
        assertEquals(NO_WAYSTONE_TAG, TeleportDetector.decide(true, false, "COMMAND", null, true, true, false,
                false, true, false));
    }

    @Test void otherCausesAreNeverWaystones() {
        for (String c : new String[]{"PLUGIN", "NETHER_PORTAL", "ENDER_PEARL", "SPECTATE", "UNKNOWN", "EXIT_BED"}) {
            assertEquals(NOT_COMMAND, TeleportDetector.decide(true, false, c, WAYSTONE, true, true, false, false,
                    true, false), c);
        }
    }

    @Test void killSwitchAndOwnTeleport() {
        assertEquals(DISABLED, TeleportDetector.decide(false, false, "COMMAND", WAYSTONE, true, true, false, false,
                true, false));
        // the re-entry guard wins over everything, even with the switch off
        assertEquals(OWN_TELEPORT, TeleportDetector.decide(false, true, "COMMAND", WAYSTONE, true, true, false,
                false, true, false));
    }

    @Test void instantForBedrockNoGtpBypassGroupsAndTheDead() {
        assertEquals(BEDROCK, TeleportDetector.decide(true, false, "COMMAND", WAYSTONE, true, true, false, true,
                true, false));
        assertEquals(NO_GTP, TeleportDetector.decide(true, false, "COMMAND", WAYSTONE, true, true, false, false,
                false, false));
        assertEquals(BYPASSED, TeleportDetector.decide(true, false, "COMMAND", WAYSTONE, true, true, true, false,
                true, false));
        assertEquals(GROUP, TeleportDetector.decide(true, false, "COMMAND", WAYSTONE, true, true, false, false,
                true, true));
        assertEquals(NOT_ALIVE, TeleportDetector.decide(true, false, "COMMAND", WAYSTONE, true, false, false,
                false, true, false));
        assertEquals(NO_DESTINATION, TeleportDetector.decide(true, false, "COMMAND", WAYSTONE, false, true, false,
                false, true, false));
    }

    @Test void setbacksNeitherDropATripNorUseUpABypass() {
        assertFalse(TeleportDetector.dropsPendingTrip("UNKNOWN"));
        assertFalse(TeleportDetector.consumesBypass("UNKNOWN"));
        for (String c : new String[]{"COMMAND", "PLUGIN", "NETHER_PORTAL", "ENDER_PEARL", "END_GATEWAY"}) {
            assertTrue(TeleportDetector.dropsPendingTrip(c), c);
            assertTrue(TeleportDetector.consumesBypass(c), c);
        }
    }
}
