package com.houseofel.travel.logic;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PendingTeleportsTest {
    private final UUID a = UUID.randomUUID(), b = UUID.randomUUID();

    @Test void idsStartAtOneAndAckDeliversOnce() {
        PendingTeleports<String> t = new PendingTeleports<>();
        var e = t.start(a, "spawn");
        assertEquals(1L, e.id());
        assertTrue(t.isPending(a));
        assertNull(t.ack(b, 1L), "another player's ack does nothing");
        assertTrue(t.isPending(a));
        assertNull(t.ack(a, 99L), "unknown id does nothing");
        assertEquals("spawn", t.ack(a, 1L).target());
        assertFalse(t.isPending(a));
        assertNull(t.ack(a, 1L), "second ack for the same id is a no-op");
    }

    @Test void secondWaystoneUseReplacesTheFirst() {
        PendingTeleports<String> t = new PendingTeleports<>();
        var first = t.start(a, "one");
        var second = t.start(a, "two");
        assertEquals(1, t.size());
        assertEquals(2L, second.id());
        assertNull(t.ack(a, first.id()), "the old trip's late ack is ignored");
        assertEquals("two", t.ack(a, second.id()).target());
    }

    @Test void timeoutFiresAfterTheLimitNotOn() {
        PendingTeleports<String> t = new PendingTeleports<>();
        t.start(a, "x");
        for (int i = 0; i < 200; i++) assertTrue(t.tick(200).isEmpty(), "tick " + (i + 1));
        List<PendingTeleports.Entry<String>> out = t.tick(200);  // age 201 > 200, as in GTP
        assertEquals(1, out.size());
        assertEquals("x", out.get(0).target());
        assertFalse(t.isPending(a));
        assertTrue(t.tick(200).isEmpty());
    }

    @Test void removeDropsWithoutDelivering() {
        PendingTeleports<String> t = new PendingTeleports<>();
        var e = t.start(a, "x");
        t.start(b, "y");
        assertEquals(e, t.remove(a));
        assertNull(t.remove(a));
        assertNull(t.ack(a, e.id()));
        assertEquals(1, t.size());
        for (int i = 0; i < 300; i++) t.tick(200);
        assertEquals(0, t.size());
    }

    @Test void bypassLastsTwentyTicksAndIsUsedOnce() {
        PendingTeleports<String> t = new PendingTeleports<>();
        t.bypass(a);
        assertTrue(t.consumeBypass(a));
        assertFalse(t.consumeBypass(a));

        t.bypass(a);
        for (int i = 0; i < 19; i++) t.tick(200);
        assertTrue(t.consumeBypass(a), "still open after 19 ticks");

        t.bypass(a);
        for (int i = 0; i < 20; i++) t.tick(200);
        assertFalse(t.consumeBypass(a), "closed after 20 ticks");

        t.bypass(b);
        t.clearBypass(b);
        assertFalse(t.consumeBypass(b));
    }
}
