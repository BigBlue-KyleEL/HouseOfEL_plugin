package com.houseofel.blueprintext;

import org.geysermc.api.util.BedrockPlatform;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

class DeviceRuleTest {

    private final List<String> warnings = new ArrayList<>();

    private DeviceRule rule(String prefix, String... keysAndValues) {
        Properties p = new Properties();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            p.setProperty(keysAndValues[i], keysAndValues[i + 1]);
        }
        return DeviceRule.from(p, prefix, warnings::add);
    }

    @Test
    void onlySwitchByDefault() {
        assertEquals("Switch", BedrockPlatform.NX.toString());
        for (String prefix : List.of("skip", "slim")) {
            DeviceRule r = rule(prefix);
            for (BedrockPlatform p : BedrockPlatform.values()) {
                assertEquals(p == BedrockPlatform.NX, r.applies(p, "Someone"), prefix + " " + p.name());
            }
        }
    }

    @Test
    void deviceListTakesBothKindsOfNameAndReportsTypos() {
        DeviceRule r = rule("skip", "skip-devices", " switch, GOOGLE ,Switchh");
        assertTrue(r.applies(BedrockPlatform.NX, null));
        assertTrue(r.applies(BedrockPlatform.GOOGLE, null));
        assertFalse(r.applies(BedrockPlatform.IOS, null));
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).contains("Switchh"));
        assertTrue(rule("slim", "slim-devices", "NX").applies(BedrockPlatform.NX, null));
    }

    @Test
    void emptyDeviceListPicksNobody() {
        assertFalse(rule("skip", "skip-devices", "").applies(BedrockPlatform.NX, "Narashi12"));
        assertTrue(warnings.isEmpty());
    }

    @Test
    void namedPlayersMatchOnAnyDeviceWithOrWithoutTheDot() {
        DeviceRule r = rule("skip", "skip-players", ".KyleEL9084, Some Name");
        assertTrue(r.applies(BedrockPlatform.UWP, "KyleEL9084"));
        assertTrue(r.applies(BedrockPlatform.UWP, ".kyleel9084"));
        assertTrue(r.applies(BedrockPlatform.IOS, ".Some_Name"));
        assertFalse(r.applies(BedrockPlatform.UWP, "KyleEL"));
        assertFalse(r.applies(BedrockPlatform.UWP, null));
    }

    @Test
    void theTwoRulesReadTheirOwnKeys() {
        assertFalse(rule("skip", "slim-players", ".KyleEL9084").applies(BedrockPlatform.UWP, "KyleEL9084"));
    }

    @Test
    void slimCopiesAreOnlyNeededForSomeoneWhoIsNotSkipped() {
        DeviceRule skip = rule("skip");
        assertFalse(rule("slim").addsTo(skip), "by default every slim device is skipped");
        assertTrue(rule("slim", "slim-players", "KyleEL9084").addsTo(skip));
        assertTrue(rule("slim").addsTo(rule("skip", "skip-devices", "")));
    }
}
