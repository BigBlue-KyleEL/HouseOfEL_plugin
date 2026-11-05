package com.houseofel.travel.logic;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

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
    }

    @Test void everyShippedKeyIsReadByTheCode() throws Exception {
        YamlConfiguration cfg = shipped();
        TravelSettings defaults = TravelSettings.defaults();
        for (String key : cfg.getKeys(true)) {
            if (cfg.isConfigurationSection(key)) continue;
            Object v = cfg.get(key);
            YamlConfiguration changed = shipped();
            changed.set(key, v instanceof Boolean b ? !b : v instanceof Number n ? n.doubleValue() + 1.0 : "LINEAR");
            assertFalse(defaults.equals(read(changed)), "config key not wired into TravelSettings: " + key);
        }
    }

    @Test void wrongTypesFallBackToDefaults() {
        TravelSettings s = TravelSettings.from(p -> "nonsense");
        TravelSettings d = TravelSettings.defaults();
        assertEquals(d.liftSeconds(), s.liftSeconds());
        assertEquals(d.enabled(), s.enabled());
        assertEquals("nonsense", s.waystoneTag()); // strings are taken as given
    }
}
