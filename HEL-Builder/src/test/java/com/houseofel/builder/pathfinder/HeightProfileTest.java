package com.houseofel.builder.pathfinder;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static com.houseofel.builder.pathfinder.HeightProfile.Kind.BRIDGE;
import static com.houseofel.builder.pathfinder.HeightProfile.Kind.PATH;
import static com.houseofel.builder.pathfinder.HeightProfile.Kind.STEPS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HeightProfileTest {

    private static final int NO = TerrainColumn.NO_WATER;

    private static int[] dry(int n) {
        int[] water = new int[n];
        Arrays.fill(water, NO);
        return water;
    }

    private static HeightProfile.Result solve(int[] ground, int[] water) {
        HeightProfile.Result result = HeightProfile.solve(ground, water, HeightProfile.Rules.DEFAULT);
        assertRules(ground, result);
        return result;
    }

    /** The invariants every profile must keep, whatever the terrain. */
    private static void assertRules(int[] ground, HeightProfile.Result result) {
        int[] y = result.walkwayY();
        for (int i = 1; i < y.length; i++) {
            assertTrue(Math.abs(y[i] - y[i - 1]) <= 1, "walkway rises at most 1 per block at " + i);
        }
        for (int i = 0; i < y.length; i++) {
            if (result.kind()[i] == PATH) {
                assertTrue(Math.abs(y[i] - ground[i]) <= 3, "PATH cut/fill within 3 at " + i);
            }
        }
    }

    @Test
    void flatGroundIsAllPathWithNoEarthwork() {
        int[] ground = new int[20];
        Arrays.fill(ground, 64);
        HeightProfile.Result result = solve(ground, dry(20));
        for (int i = 0; i < 20; i++) {
            assertEquals(64, result.walkwayY()[i]);
            assertEquals(PATH, result.kind()[i]);
        }
    }

    @Test
    void smallBumpIsGradedFlat() {
        int[] ground = {64, 64, 64, 64, 66, 64, 64, 64, 64};
        HeightProfile.Result result = solve(ground, dry(ground.length));
        assertEquals(64, result.walkwayY()[4], "a 2-block bump is cut away");
        assertTrue(Arrays.stream(result.kind()).allMatch(k -> k == PATH));
    }

    @Test
    void gentleSlopeStaysPath() {
        int[] ground = new int[21];
        for (int i = 0; i < ground.length; i++) ground[i] = 64 + i / 2; // 1 up every 2 blocks
        HeightProfile.Result result = solve(ground, dry(ground.length));
        assertTrue(Arrays.stream(result.kind()).allMatch(k -> k == PATH), Arrays.toString(result.kind()));
    }

    @Test
    void steadyFortyFiveDegreeClimbIsSteps() {
        int[] ground = new int[12];
        for (int i = 0; i < 4; i++) ground[i] = 64;
        for (int i = 4; i < 12; i++) ground[i] = 64 + (i - 3); // rises 1 per block for 8 blocks
        HeightProfile.Result result = solve(ground, dry(ground.length));
        assertTrue(Arrays.stream(result.kind()).anyMatch(k -> k == STEPS), Arrays.toString(result.kind()));
        assertEquals(72, result.walkwayY()[11], "it still reaches the top");
    }

    @Test
    void cliffBecomesStepsCutIntoTheTopNotABridge() {
        int[] ground = new int[24];
        for (int i = 0; i < 24; i++) ground[i] = i < 12 ? 64 : 74; // a 10-block cliff
        HeightProfile.Result result = solve(ground, dry(ground.length));
        assertTrue(Arrays.stream(result.kind()).anyMatch(k -> k == STEPS));
        assertTrue(Arrays.stream(result.kind()).noneMatch(k -> k == BRIDGE),
                "no bridge-ramp built out from the cliff foot: " + Arrays.toString(result.kind()));
    }

    @Test
    void riverIsBridgedAtWaterLevel() {
        int n = 20;
        int[] ground = new int[n];
        int[] water = dry(n);
        Arrays.fill(ground, 64);
        for (int i = 8; i < 13; i++) {
            ground[i] = 58;
            water[i] = 63;
        }
        HeightProfile.Result result = solve(ground, water);
        for (int i = 8; i < 13; i++) {
            assertEquals(BRIDGE, result.kind()[i]);
            assertTrue(result.walkwayY()[i] >= 64, "deck above the water");
        }
        assertEquals(PATH, result.kind()[2]);
    }

    @Test
    void shallowWaterIsStillABridge() {
        int[] ground = {64, 64, 64, 63, 63, 64, 64, 64};
        int[] water = {NO, NO, NO, 64, 64, NO, NO, NO};
        HeightProfile.Result result = solve(ground, water);
        assertEquals(BRIDGE, result.kind()[3]);
        assertEquals(BRIDGE, result.kind()[4]);
    }

    @Test
    void ravineIsBridged() {
        int n = 20;
        int[] ground = new int[n];
        Arrays.fill(ground, 70);
        for (int i = 8; i < 14; i++) ground[i] = 55; // 15 deep, 6 wide
        HeightProfile.Result result = solve(ground, dry(n));
        for (int i = 8; i < 14; i++) assertEquals(BRIDGE, result.kind()[i], "over the ravine at " + i);
    }

    @Test
    void emptyRouteIsEmpty() {
        HeightProfile.Result result = HeightProfile.solve(new int[0], new int[0], HeightProfile.Rules.DEFAULT);
        assertEquals(0, result.walkwayY().length);
    }
}
