package com.houseofel.blueprint;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BlueprintFormTest {

    static final Tile WITCH = new Tile("Witch's Reach", 1672, 69, -5886, 33, 34, 37, "minecraft:overworld", "w.mcpack", null);

    @Test
    void titleAndFirstLineNameTheBuild() {
        assertEquals("Witch's Reach", BlueprintForm.title(WITCH));
        String text = BlueprintForm.content(WITCH, "all layers", false);
        assertEquals("Witch's Reach", text.lines().findFirst().orElseThrow());
        assertFalse(text.contains("nearest"), "the menu is for this build, not a guess");
        assertTrue(text.contains("Y 69"));
    }

    @Test
    void withSeveralBuildsItSaysHowToPickAnother() {
        assertTrue(BlueprintForm.content(WITCH, "all layers", true).contains("name tag"));
        assertFalse(BlueprintForm.content(WITCH, "all layers", false).contains("name tag"));
    }

    @Test
    void noBuild() {
        assertEquals("Blueprint", BlueprintForm.title(null));
        assertTrue(BlueprintForm.content(null, "all layers", false).startsWith("No blueprint is shared"));
    }
}
