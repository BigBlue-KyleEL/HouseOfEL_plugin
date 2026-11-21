package com.houseofel.builder.job;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/** A job follows its Helper's NPC through entity swaps; only a real death ends it. */
class HelperTetherTest {

    /** Stand-in for a Bukkit entity: valid until removed, dead only if it died. */
    static final class FakeEntity {
        boolean valid = true;
        boolean died;
    }

    private final AtomicReference<FakeEntity> npcEntity = new AtomicReference<>();
    private final AtomicBoolean deathReported = new AtomicBoolean();

    private HelperTether<FakeEntity> tether(FakeEntity initial, int grace) {
        npcEntity.set(initial);
        return new HelperTether<>(initial, npcEntity::get, e -> e.valid, e -> e.died, deathReported::get, grace);
    }

    @Test
    void sameEntityStaysOk() {
        FakeEntity walter = new FakeEntity();
        HelperTether<FakeEntity> t = tether(walter, 200);
        assertEquals(HelperTether.Status.OK, t.check());
        assertEquals(HelperTether.Status.OK, t.check());
        assertSame(walter, t.bound());
    }

    @Test
    void entityReplacedInTheSameTickRebindsAndCarriesOn() {
        FakeEntity old = new FakeEntity();
        HelperTether<FakeEntity> t = tether(old, 200);
        old.valid = false;
        FakeEntity fresh = new FakeEntity();
        npcEntity.set(fresh);
        assertEquals(HelperTether.Status.REBOUND, t.check());
        assertSame(fresh, t.bound());
        assertEquals(HelperTether.Status.OK, t.check());
    }

    @Test
    void briefDespawnWaitsThenRebindsToTheRespawnedEntity() {
        // The live case: entity gone at 08:28:30, Citizens' respawns landed 0-5 s later.
        FakeEntity old = new FakeEntity();
        HelperTether<FakeEntity> t = tether(old, 200);
        old.valid = false;
        npcEntity.set(null);
        for (int tick = 0; tick < 100; tick++) {
            assertEquals(HelperTether.Status.WAITING, t.check());
        }
        FakeEntity respawned = new FakeEntity();
        npcEntity.set(respawned);
        assertEquals(HelperTether.Status.REBOUND, t.check());
        assertSame(respawned, t.bound());
        assertEquals(0, t.missingTicks());
    }

    @Test
    void realDeathEndsTheJobAsBefore() {
        FakeEntity walter = new FakeEntity();
        HelperTether<FakeEntity> t = tether(walter, 200);
        walter.valid = false;
        walter.died = true;
        npcEntity.set(null);
        assertEquals(HelperTether.Status.DIED, t.check());
    }

    @Test
    void reportedDeathWinsEvenIfCitizensRespawnsTheNpc() {
        FakeEntity walter = new FakeEntity();
        HelperTether<FakeEntity> t = tether(walter, 200);
        deathReported.set(true);
        npcEntity.set(new FakeEntity());
        assertEquals(HelperTether.Status.DIED, t.check());
    }

    @Test
    void despawnLongerThanTheGracePeriodParksTheJob() {
        FakeEntity old = new FakeEntity();
        HelperTether<FakeEntity> t = tether(old, 200);
        old.valid = false;
        npcEntity.set(null);
        for (int tick = 0; tick < 200; tick++) {
            assertEquals(HelperTether.Status.WAITING, t.check());
        }
        assertEquals(HelperTether.Status.LOST, t.check());
        // Resumed later while still gone: a fresh full wait, not an instant second LOST.
        assertEquals(HelperTether.Status.WAITING, t.check());
        // And once the Helper is back the resumed job picks up the new entity.
        FakeEntity back = new FakeEntity();
        npcEntity.set(back);
        assertEquals(HelperTether.Status.REBOUND, t.check());
        assertSame(back, t.bound());
    }
}
