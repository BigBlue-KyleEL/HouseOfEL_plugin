package com.houseofel.travel.logic;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** The shipped config.yml and the code defaults must agree, so a missing key never changes behaviour. */
class ConfigDefaultsTest {

    private static YamlConfiguration shipped() throws Exception {
        var in = ConfigDefaultsTest.class.getClassLoader().getResourceAsStream("config.yml");
        assertNotNull(in, "config.yml on the classpath");
        try (var r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return YamlConfiguration.loadConfiguration(r);
        }
    }

    private static TravelSettings read(YamlConfiguration cfg) {
        return TravelSettings.from(p -> {
            Object v = cfg.get(p);
            return v instanceof ConfigurationSection ? null : v;
        });
    }

    @Test void shippedConfigEqualsCodeDefaults() throws Exception {
        assertEquals(TravelSettings.defaults(), read(shipped()));
        assertEquals(new TravelSettings(true, GtpProtocol.ACK_TIMEOUT_TICKS, false), TravelSettings.defaults());
    }

    @Test void configHasExactlyTheThreeKeys() throws Exception {
        assertEquals(Set.of("enabled", "ack-timeout-ticks", "debug-logging"), shipped().getKeys(true));
    }

    @Test void everyShippedKeyIsReadByTheCode() throws Exception {
        TravelSettings defaults = TravelSettings.defaults();
        for (String key : shipped().getKeys(true)) {
            Object v = shipped().get(key);
            YamlConfiguration changed = shipped();
            changed.set(key, v instanceof Boolean b ? !b : v instanceof Number n ? n.intValue() + 1 : "x");
            assertFalse(defaults.equals(read(changed)), "config key not wired into TravelSettings: " + key);
        }
    }

    @Test void wrongTypesAndSillyTimeoutsFallBackToDefaults() {
        assertEquals(TravelSettings.defaults(), TravelSettings.from(p -> "nonsense"));
        assertEquals(GtpProtocol.ACK_TIMEOUT_TICKS, TravelSettings.from(p -> 0).ackTimeoutTicks());
        assertEquals(GtpProtocol.ACK_TIMEOUT_TICKS, TravelSettings.from(p -> -5).ackTimeoutTicks());
        assertEquals(40, TravelSettings.from(p -> p.equals("ack-timeout-ticks") ? 40 : null).ackTimeoutTicks());
    }
}
