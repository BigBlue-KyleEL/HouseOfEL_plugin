package com.houseofel.weapons.engine;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ThreatRulesTest {
    private final UUID healer = UUID.randomUUID(), tank = UUID.randomUUID(), dps = UUID.randomUUID();

    @Test
    void thresholdThenHighestWins() {
        Map<UUID, Map<SkillTag, Integer>> c = Map.of(healer, Map.of(SkillTag.SUPPORT, 2), dps, Map.of());
        assertNull(ThreatRules.pick(c, ThreatRules.Archetype.ANY, 3), "nobody past 3: enemies choose for themselves");
        c = Map.of(healer, Map.of(SkillTag.SUPPORT, 3), tank, Map.of(SkillTag.TANK, 5));
        assertEquals(tank, ThreatRules.pick(c, ThreatRules.Archetype.ANY, 3), "the tank out-builds the support");
    }

    @Test
    void archetypes() {
        Map<UUID, Map<SkillTag, Integer>> c = Map.of(healer, Map.of(SkillTag.SUPPORT, 4), tank, Map.of(SkillTag.CONTROL, 3, SkillTag.TANK, 3));
        assertEquals(tank, ThreatRules.pick(c, ThreatRules.Archetype.HOLDER, 3));
        assertEquals(healer, ThreatRules.pick(c, ThreatRules.Archetype.DIVER, 3), "divers go for the support");
        Map<UUID, Map<SkillTag, Integer>> onlyTank = Map.of(tank, Map.of(SkillTag.TANK, 4));
        assertEquals(tank, ThreatRules.pick(onlyTank, ThreatRules.Archetype.DIVER, 3), "no support past it: falls back");
    }

    @Test
    void damageDoesNotRaise() {
        assertEquals(false, ThreatRules.raises(SkillTag.DAMAGE));
        assertEquals(true, ThreatRules.raises(SkillTag.UTILITY));
    }
}
