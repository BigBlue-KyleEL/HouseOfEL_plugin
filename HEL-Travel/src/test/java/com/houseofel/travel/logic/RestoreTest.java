package com.houseofel.travel.logic;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static com.houseofel.travel.logic.RestorePolicy.Reason.*;
import static com.houseofel.travel.logic.RestorePolicy.Target.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RestoreTest {

    @Test void everyNormalEndingLandsAtTheDestination() {
        for (RestorePolicy.Reason r : new RestorePolicy.Reason[]{COMPLETE, QUIT, DISABLE, ERROR, RECOVERY}) {
            assertEquals(DESTINATION, RestorePolicy.target(r, true, true, false), r.name());
        }
    }

    @Test void refusedOrMissingDestinationFallsBackToOrigin() {
        assertEquals(ORIGIN, RestorePolicy.target(COMPLETE, true, true, true));
        assertEquals(ORIGIN, RestorePolicy.target(RECOVERY, false, true, false));
        assertEquals(STAY, RestorePolicy.target(RECOVERY, false, false, false));
    }

    @Test void deathAndOutsideChangesDoNotMoveThePlayer() {
        assertEquals(STAY, RestorePolicy.target(DEATH, true, true, false));
        assertEquals(STAY, RestorePolicy.target(EXTERNAL_TELEPORT, true, true, false));
        assertEquals(STAY, RestorePolicy.target(EXTERNAL_GAMEMODE, true, true, false));
    }

    @Test void failedTeleportFallback() {
        assertEquals(ORIGIN, RestorePolicy.fallback(DESTINATION, true));
        assertEquals(STAY, RestorePolicy.fallback(DESTINATION, false));
        assertEquals(STAY, RestorePolicy.fallback(ORIGIN, true));
    }

    private static InFlightRecord sample() {
        return new InFlightRecord(UUID.fromString("0f3a1c2e-1111-2222-3333-444455556666"), "SURVIVAL", true, false,
                false, new InFlightRecord.Spot("world", 10.5, 64, -3.25, 90f, 12.5f),
                new InFlightRecord.Spot("world_nether", -100.5, 40, 7, -45f, 0f), false, 1762300000000L);
    }

    @Test void markerRoundTrips() {
        InFlightRecord r = sample();
        assertEquals(r, InFlightRecord.parse(r.serialize()));
        InFlightRecord refused = r.withDestinationRefused();
        assertTrue(InFlightRecord.parse(refused.serialize()).destinationRefused());
    }

    @Test void brokenMarkersAreIgnoredNotFatal() {
        assertNull(InFlightRecord.parse(""));
        assertNull(InFlightRecord.parse("player=not-a-uuid\norigin.world=world"));
        assertNull(InFlightRecord.parse("player=" + UUID.randomUUID())); // no spots at all
        // a damaged destination still keeps the origin, so the player can at least go back
        String text = sample().serialize().replace("destination.x=-100.5", "destination.x=abc");
        InFlightRecord r = InFlightRecord.parse(text);
        assertNotNull(r);
        assertNull(r.destination());
        assertEquals(ORIGIN, RestorePolicy.target(RECOVERY, r.destination() != null, true, false));
    }

    @Test void gameModeIsNormalisedAndDefaulted() {
        String text = sample().serialize().replace("gamemode=SURVIVAL", "gamemode=adventure");
        assertEquals("ADVENTURE", InFlightRecord.parse(text).gameMode());
        assertEquals("SURVIVAL", InFlightRecord.parse(sample().serialize().replace("gamemode=SURVIVAL", "gamemode="))
                .gameMode());
    }
}
