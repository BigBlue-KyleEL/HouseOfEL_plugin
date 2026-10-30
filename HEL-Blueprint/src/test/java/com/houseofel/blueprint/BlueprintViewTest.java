package com.houseofel.blueprint;

import com.houseofel.blueprint.BlueprintView.Mode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BlueprintViewTest {

    static final int H = 71;   // SnowyIsland tiles: 71 layers, origin Y 40

    @Test
    void defaultIsHoloPrintsDefault() {
        assertEquals(new BlueprintView(0, Mode.ALL, 4, true), BlueprintView.DEFAULT);
        assertEquals(80, BlueprintView.DEFAULT.opacityPercent());
    }

    @Test
    void upFromAllStartsAtTheBottomLayerOnly() {
        BlueprintView v = BlueprintView.DEFAULT.layerUp(H);
        assertEquals(Mode.SINGLE, v.mode());
        assertEquals(0, v.layer());
        assertEquals(1, v.layerUp(H).layer());
    }

    @Test
    void downFromAllStartsAtTheTopLayer() {
        BlueprintView v = BlueprintView.DEFAULT.layerDown(H);
        assertEquals(Mode.SINGLE, v.mode());
        assertEquals(H - 1, v.layer());
    }

    @Test
    void steppingPastEitherEndWrapsToAllLayers() {
        assertEquals(Mode.ALL, BlueprintView.DEFAULT.setLayer(H - 1, H).layerUp(H).mode());
        assertEquals(Mode.ALL, BlueprintView.DEFAULT.setLayer(0, H).layerDown(H).mode());
    }

    @Test
    void upToModeIsKeptWhileStepping() {
        BlueprintView v = BlueprintView.DEFAULT.setLayer(10, H).mode(Mode.UP_TO);
        assertEquals(new BlueprintView(11, Mode.UP_TO, 4, true), v.layerUp(H));
        assertEquals(new BlueprintView(9, Mode.UP_TO, 4, true), v.layerDown(H));
        assertEquals(Mode.UP_TO, v.setLayer(3, H).mode(), "set keeps up-to");
    }

    @Test
    void setClampsToTheTile() {
        assertEquals(H - 1, BlueprintView.DEFAULT.setLayer(500, H).layer());
        assertEquals(0, BlueprintView.DEFAULT.setLayer(-4, H).layer());
        assertEquals(Mode.SINGLE, BlueprintView.DEFAULT.setLayer(5, H).mode());
    }

    @Test
    void layerFromATallerTileIsClampedOnASmallerOne() {
        BlueprintView v = BlueprintView.DEFAULT.setLayer(200, 384);
        assertEquals(H - 1, v.clampLayer(H));
        assertEquals(H - 2, v.layerDown(H).layer());
    }

    @Test
    void opacityStopsAtBothEnds() {
        BlueprintView v = BlueprintView.DEFAULT;
        for (int i = 0; i < 10; i++) {
            v = v.opacityUp();
        }
        assertEquals(6, v.opacity());
        assertEquals(100, v.opacityPercent());
        for (int i = 0; i < 10; i++) {
            v = v.opacityDown();
        }
        assertEquals(0, v.opacity());
        assertEquals(40, v.opacityPercent());
    }

    @Test
    void toggleAndShowAllKeepOtherSettings() {
        BlueprintView v = BlueprintView.DEFAULT.setLayer(7, H).opacityDown();
        assertFalse(v.toggle().visible());
        assertTrue(v.toggle().toggle().visible());
        assertEquals(new BlueprintView(7, Mode.ALL, 3, true), v.showAll());
    }

    @Test
    void describeShowsRelativeAndAbsoluteY() {
        assertEquals("all layers, opacity 80%", BlueprintView.DEFAULT.describe(H, 40));
        assertEquals("layer 5 of 71 (Y 45) only, opacity 80%", BlueprintView.DEFAULT.setLayer(5, H).describe(H, 40));
        assertEquals("layers up to 5 of 71 (Y 45), opacity 80%, hidden",
                BlueprintView.DEFAULT.setLayer(5, H).mode(Mode.UP_TO).toggle().describe(H, 40));
    }
}
