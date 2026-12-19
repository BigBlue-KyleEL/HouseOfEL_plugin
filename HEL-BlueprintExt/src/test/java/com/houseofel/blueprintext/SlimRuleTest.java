package com.houseofel.blueprintext;

import org.geysermc.api.util.BedrockPlatform;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

class SlimRuleTest {

    private final List<String> warnings = new ArrayList<>();

    private SlimRule rule(String... keysAndValues) {
        Properties p = new Properties();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            p.setProperty(keysAndValues[i], keysAndValues[i + 1]);
        }
        return SlimRule.from(p, warnings::add);
    }

    @Test
    void onlySwitchByDefault() {
        SlimRule r = rule();
        for (BedrockPlatform p : BedrockPlatform.values()) {
            assertEquals(p == BedrockPlatform.NX, r.applies(p, "Someone"), p.name());
        }
        assertEquals("Switch", BedrockPlatform.NX.toString());
        assertTrue(r.used());
    }

    @Test
    void deviceListIsConfigurableAndTypesAreReported() {
        SlimRule r = rule("slim-devices", " nx, GOOGLE ,Switchh");
        assertTrue(r.applies(BedrockPlatform.NX, null));
        assertTrue(r.applies(BedrockPlatform.GOOGLE, null));
        assertFalse(r.applies(BedrockPlatform.IOS, null));
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).contains("Switchh"));
    }

    @Test
    void emptyDeviceListTurnsItOff() {
        SlimRule r = rule("slim-devices", "");
        assertFalse(r.applies(BedrockPlatform.NX, "Narashi12"));
        assertFalse(r.used());
        assertTrue(warnings.isEmpty());
    }

    @Test
    void namedPlayersGetSlimOnAnyDeviceWithOrWithoutTheDot() {
        SlimRule r = rule("slim-players", ".KyleEL9084, Some Name");
        assertTrue(r.applies(BedrockPlatform.UWP, "KyleEL9084"));
        assertTrue(r.applies(BedrockPlatform.UWP, ".kyleel9084"));
        assertTrue(r.applies(BedrockPlatform.IOS, ".Some_Name"));
        assertFalse(r.applies(BedrockPlatform.UWP, "KyleEL"));
    }
}
