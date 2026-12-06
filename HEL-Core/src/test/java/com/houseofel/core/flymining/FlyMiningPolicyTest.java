package com.houseofel.core.flymining;

import org.bukkit.GameMode;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Bedrock survival-fly block breaking: the x5 modifier exists only for Bedrock + survival/adventure + flying. */
class FlyMiningPolicyTest {

    /** One player's block_break_speed modifier, recording every add/remove. */
    static final class FakePlayer implements FlyMiningPolicy.Target {
        final boolean bedrock;
        GameMode mode = GameMode.SURVIVAL;
        boolean flying;
        Double modifier;
        final List<String> calls = new ArrayList<>();

        FakePlayer(boolean bedrock) {
            this.bedrock = bedrock;
        }

        @Override
        public Double currentAmount() {
            return modifier;
        }

        @Override
        public void add(double amount) {
            calls.add("add " + amount);
            modifier = amount;
        }

        @Override
        public void remove() {
            calls.add("remove");
            modifier = null;
        }

        /** What the service does on each event / recheck. */
        void sync(boolean enabled, double multiplier) {
            FlyMiningPolicy.reconcile(this, FlyMiningPolicy.wants(enabled, bedrock, mode, flying),
                    FlyMiningPolicy.amountFor(multiplier));
        }

        void sync() {
            sync(true, 5.0);
        }
    }

    @Test
    void onlyBedrockFlyingInSurvivalOrAdventure() {
        assertTrue(FlyMiningPolicy.wants(true, true, GameMode.SURVIVAL, true));
        assertTrue(FlyMiningPolicy.wants(true, true, GameMode.ADVENTURE, true));
        assertFalse(FlyMiningPolicy.wants(true, true, GameMode.SURVIVAL, false), "not flying");
        assertFalse(FlyMiningPolicy.wants(true, true, GameMode.CREATIVE, true), "creative breaks instantly anyway");
        assertFalse(FlyMiningPolicy.wants(true, true, GameMode.SPECTATOR, true));
        assertFalse(FlyMiningPolicy.wants(true, false, GameMode.SURVIVAL, true), "Java player");
        assertFalse(FlyMiningPolicy.wants(false, true, GameMode.SURVIVAL, true), "disabled in config");
    }

    @Test
    void bedrockTakesOffThenLands() {
        FakePlayer bedrock = new FakePlayer(true);
        bedrock.sync();                       // join, on the ground
        assertNull(bedrock.modifier);
        bedrock.flying = true;                // PlayerToggleFlightEvent(isFlying=true)
        bedrock.sync();
        assertEquals(4.0, bedrock.modifier, "x5 = MULTIPLY_SCALAR_1 +4.0");
        bedrock.sync();                       // 10-tick recheck: no churn
        assertEquals(List.of("add 4.0"), bedrock.calls);
        bedrock.flying = false;               // landing toggle
        bedrock.sync();
        assertNull(bedrock.modifier);
    }

    @Test
    void gamemodeChangeRemovesIt() {
        FakePlayer bedrock = new FakePlayer(true);
        bedrock.flying = true;
        bedrock.sync();
        assertEquals(4.0, bedrock.modifier);
        bedrock.mode = GameMode.CREATIVE;
        bedrock.sync();
        assertNull(bedrock.modifier);
        bedrock.mode = GameMode.ADVENTURE;    // back to a survival-style mode, still flying
        bedrock.sync();
        assertEquals(4.0, bedrock.modifier);
    }

    @Test
    void quitAndDisableAlwaysRemoveIt() {
        FakePlayer bedrock = new FakePlayer(true);
        bedrock.flying = true;
        bedrock.sync();
        FlyMiningPolicy.reconcile(bedrock, false, 4.0);   // onQuit / clearAll: apply(player, false)
        assertNull(bedrock.modifier);
    }

    @Test
    void javaPlayersNeverGetIt() {
        FakePlayer java = new FakePlayer(false);
        for (GameMode mode : GameMode.values()) {
            for (boolean flying : new boolean[] {false, true}) {
                java.mode = mode;
                java.flying = flying;
                java.sync();
                assertNull(java.modifier, mode + " flying=" + flying);
            }
        }
        assertTrue(java.calls.isEmpty());
    }

    @Test
    void multiplierFromConfig() {
        assertEquals(4.0, FlyMiningPolicy.amountFor(5.0));
        assertEquals(2.0, FlyMiningPolicy.amountFor(3.0));
        assertEquals(0.0, FlyMiningPolicy.amountFor(1.0));
        assertEquals(4.0, FlyMiningPolicy.amountFor(0.5), "below 1 would slow them down: use the default");
        assertEquals(4.0, FlyMiningPolicy.amountFor(Double.NaN));

        FakePlayer bedrock = new FakePlayer(true);
        bedrock.flying = true;
        bedrock.sync(true, 5.0);
        bedrock.sync(true, 3.0);              // config changed: replaced, not stacked
        assertEquals(2.0, bedrock.modifier);
        assertEquals(List.of("add 4.0", "remove", "add 2.0"), bedrock.calls);
        bedrock.sync(false, 3.0);             // disabled
        assertNull(bedrock.modifier);
    }
}
