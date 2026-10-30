package com.houseofel.blueprint;

import com.houseofel.blueprint.BlueprintView.Mode;
import com.houseofel.blueprint.ItemControls.Action;
import com.houseofel.blueprint.ItemControls.Debounce;
import com.houseofel.blueprint.ItemControls.Settings;
import org.bukkit.Material;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ItemControlsTest {

    static final UUID A = UUID.fromString("00000000-0000-0000-0009-01cdc0ffee01");
    static final UUID B = UUID.fromString("00000000-0000-0000-0009-01cdc0ffee02");

    /** Like SnowyIsland_A2_T01: 71 layers, origin 745,40,-5325. */
    static final Tile T01 = new Tile("SnowyIsland_A2_T01", 745, 40, -5325, 64, 71, 64, "minecraft:overworld", null, null);

    // ------------------------------------------------------------------ item -> action

    @Test
    void defaultItemsMapToTheirActions() {
        Settings s = Settings.DEFAULT;
        assertEquals(Action.LAYER_UP, s.action(Material.LEATHER, false));
        assertEquals(Action.LAYER_DOWN, s.action(Material.LEATHER, true));
        assertEquals(Action.OPACITY_UP, s.action(Material.AMETHYST_SHARD, false));
        assertEquals(Action.OPACITY_DOWN, s.action(Material.AMETHYST_SHARD, true));
        assertEquals(Action.TOGGLE, s.action(Material.BRICK, false));
        assertEquals(Action.TOGGLE, s.action(Material.BRICK, true), "sneaking doesn't change toggle");
    }

    @Test
    void otherItemsAndEmptyHandDoNothing() {
        Settings s = Settings.DEFAULT;
        assertNull(s.action(Material.DIAMOND_PICKAXE, false));
        assertNull(s.action(Material.AIR, false));
        assertNull(s.action(Material.RABBIT_HIDE, true));
        assertNull(s.action(null, false));
    }

    @Test
    void eachActionIsTheSameChangeAsTheCommand() {
        int h = T01.sy();
        BlueprintView v = BlueprintView.DEFAULT.setLayer(10, h);
        assertEquals(v.layerUp(h), ItemControls.op(Action.LAYER_UP, h).apply(v));
        assertEquals(v.layerDown(h), ItemControls.op(Action.LAYER_DOWN, h).apply(v));
        assertEquals(v.opacityUp(), ItemControls.op(Action.OPACITY_UP, h).apply(v));
        assertEquals(v.opacityDown(), ItemControls.op(Action.OPACITY_DOWN, h).apply(v));
        assertEquals(v.toggle(), ItemControls.op(Action.TOGGLE, h).apply(v));
    }

    // ------------------------------------------------------------------ config

    @Test
    void shippedConfigIsTheDefault() throws IOException, InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        try (InputStream in = Objects.requireNonNull(getClass().getClassLoader().getResourceAsStream("config.yml"))) {
            yaml.loadFromString(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
        List<String> warnings = new ArrayList<>();
        assertEquals(Settings.DEFAULT, Settings.from(yaml.getConfigurationSection("item-controls"), warnings::add));
        assertEquals(List.of(), warnings);
    }

    @Test
    void configChangesItemsRadiusAndToggles() throws InvalidConfigurationException {
        Settings s = parse("""
                item-controls:
                  enabled: false
                  radius: 32
                  cancel-interaction: false
                  layer-item: minecraft:stick
                  opacity-item: FEATHER
                  toggle-item: bone
                """, new ArrayList<>());
        assertEquals(new Settings(false, 32, false, Material.STICK, Material.FEATHER, Material.BONE), s);
        assertEquals(Action.LAYER_UP, s.action(Material.STICK, false));
        assertNull(s.action(Material.LEATHER, false), "the old item no longer controls anything");
    }

    @Test
    void missingSectionOrKeysUseDefaults() throws InvalidConfigurationException {
        assertEquals(Settings.DEFAULT, Settings.from(null, w -> fail(w)));
        assertEquals(Settings.DEFAULT, parse("item-controls:\n  radius: 96\n", new ArrayList<>()));
    }

    @Test
    void badItemNamesAreWarnedAndFallBack() throws InvalidConfigurationException {
        List<String> warnings = new ArrayList<>();
        Settings s = parse("""
                item-controls:
                  layer-item: not_a_thing
                  opacity-item: air
                  radius: -5
                """, warnings);
        assertEquals(Material.LEATHER, s.layerItem());
        assertEquals(Material.AMETHYST_SHARD, s.opacityItem(), "an empty hand can't be a control");
        assertEquals(0, s.radius());
        assertEquals(2, warnings.size(), warnings.toString());
    }

    private static Settings parse(String yamlText, List<String> warnings) throws InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(yamlText);
        return Settings.from(yaml.getConfigurationSection("item-controls"), warnings::add);
    }

    // ------------------------------------------------------------------ debounce

    @Test
    void secondTapWithin250msIsIgnored() {
        Debounce d = new Debounce(ItemControls.DEBOUNCE_MILLIS);
        assertTrue(d.tryAcquire(A, 1_000));
        assertFalse(d.tryAcquire(A, 1_100));
        assertFalse(d.tryAcquire(A, 1_249));
        assertTrue(d.tryAcquire(A, 1_250));
    }

    @Test
    void ignoredTapsDontExtendTheWait() {
        Debounce d = new Debounce(250);
        assertTrue(d.tryAcquire(A, 0));
        for (long t = 50; t < 250; t += 50) {
            assertFalse(d.tryAcquire(A, t));
        }
        assertTrue(d.tryAcquire(A, 250), "held button: one step every 250 ms, not stuck");
    }

    @Test
    void holdingForOneSecondStepsAtMostFourTimes() {
        Debounce d = new Debounce(250);
        int steps = 0;
        for (long t = 0; t < 1_000; t += 50) {   // a swing every tick
            if (d.tryAcquire(A, t)) {
                steps++;
            }
        }
        assertEquals(4, steps);
    }

    @Test
    void playersAreDebouncedSeparately() {
        Debounce d = new Debounce(250);
        assertTrue(d.tryAcquire(A, 0));
        assertTrue(d.tryAcquire(B, 10));
        assertFalse(d.tryAcquire(A, 20));
        d.forget(A);
        assertTrue(d.tryAcquire(A, 30), "forgotten after quitting");
    }

    // ------------------------------------------------------------------ radius

    @Test
    void insideTheTileIsAlwaysInRange() {
        assertTrue(ItemControls.inRange(T01, 777, 75, -5293, 96));
        assertTrue(ItemControls.inRange(T01, 777, 75, -5293, 0));
        assertTrue(ItemControls.inRange(T01, 745, 40, -5325, 0), "the min corner");
    }

    @Test
    void distanceIsMeasuredFromTheTileEdge() {
        // East edge is x = 745 + 64 = 809.
        assertTrue(ItemControls.inRange(T01, 809 + 96, 75, -5293, 96));
        assertFalse(ItemControls.inRange(T01, 809 + 96.5, 75, -5293, 96));
        // Above the top (y = 111) and west of the west edge (x = 745).
        assertTrue(ItemControls.inRange(T01, 777, 111 + 50, -5293, 96));
        assertFalse(ItemControls.inRange(T01, 777, 111 + 97, -5293, 96));
        assertFalse(ItemControls.inRange(T01, 745 - 97, 75, -5293, 96));
    }

    @Test
    void cornersUseRealDistance() {
        // 70 out past the corner on both x and z = ~99 blocks away.
        assertFalse(ItemControls.inRange(T01, 809 + 70, 75, -5261 + 70, 96));
        assertTrue(ItemControls.inRange(T01, 809 + 60, 75, -5261 + 60, 96));
    }

    // ------------------------------------------------------------------ action bar

    @Test
    void feedbackShowsLayerOfHeightWithAbsoluteY() {
        int h = 71;
        assertEquals("Layer 12/71 (Y 52) · single",
                ItemControls.feedback(Action.LAYER_UP, BlueprintView.DEFAULT.setLayer(12, h), h, 40));
        assertEquals("Layer 3/71 (Y 43) · up to",
                ItemControls.feedback(Action.LAYER_DOWN, BlueprintView.DEFAULT.setLayer(3, h).mode(Mode.UP_TO), h, 40));
        assertEquals("All layers", ItemControls.feedback(Action.LAYER_UP, BlueprintView.DEFAULT, h, 40));
    }

    @Test
    void feedbackForOpacityAndToggle() {
        assertEquals("Opacity 60%", ItemControls.feedback(Action.OPACITY_DOWN,
                BlueprintView.DEFAULT.opacityDown().opacityDown(), 71, 40));
        assertEquals("Hologram hidden", ItemControls.feedback(Action.TOGGLE, BlueprintView.DEFAULT.toggle(), 71, 40));
        assertEquals("Hologram shown", ItemControls.feedback(Action.TOGGLE, BlueprintView.DEFAULT, 71, 40));
        assertEquals("Opacity 100% (hidden)", ItemControls.feedback(Action.OPACITY_UP,
                new BlueprintView(0, Mode.ALL, 6, false), 71, 40), "a reminder when changing an invisible hologram");
    }
}
