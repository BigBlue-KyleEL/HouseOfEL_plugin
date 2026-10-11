package com.houseofel.builder.job;

import com.houseofel.builder.pathfinder.HeightProfile;
import com.houseofel.builder.pathfinder.RouteCodec;
import com.houseofel.builder.pathfinder.RoutePlan;
import com.houseofel.builder.pathfinder.RoadToil;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** A road job saved mid-pass comes back on the same pass, at the same column, with the same route. */
class PathfinderJobStateTest {

    @Test
    void routeRoundTripsExactly() {
        List<RoutePlan.Node> nodes = List.of(
                new RoutePlan.Node(-5, 12, 63, 64, HeightProfile.Kind.PATH, true),
                new RoutePlan.Node(-4, 13, 70, 67, HeightProfile.Kind.STEPS, false),
                new RoutePlan.Node(-3, 13, 55, 63, HeightProfile.Kind.BRIDGE, false),
                new RoutePlan.Node(-2, 14, 64, 64, HeightProfile.Kind.PATH, true));
        assertEquals(nodes, RouteCodec.decode(RouteCodec.encode(nodes)));
    }

    @Test
    void aPhase2SaveLoadsAsTheOldLayout() {
        // What Phase 2 wrote: no roadLayout key at all.
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("jobType", "PATHFINDER");
        yaml.set("npcId", 7);
        yaml.set("playerId", UUID.randomUUID().toString());
        yaml.set("worldName", "world");
        yaml.set("roadNodes", List.of("0,0,64,64,PATH,1", "1,0,64,64,BRIDGE,0", "2,0,64,64,PATH,1"));
        yaml.set("roadStyle", "GRAVEL_PATH");
        yaml.set("roadWidth", 3);
        yaml.set("roadPass", 3);
        yaml.set("roadCursor", 5);
        JobState state = JobStateStore.decode(yaml);
        assertEquals(1, state.roadLayout, "Phase 2 layout — the job restarts this pass to add bridge work");
        assertEquals(3, state.roadPass, "on the same pass");
        assertEquals(3, RouteCodec.decode(state.roadNodes).size(), "same route");
    }

    @Test
    void phase2ToilMemoryFollowsItsColumnsIntoTheNewWorkList() {
        RoadToil old = new RoadToil(3);
        old.credit(0, 64, 64);
        old.credit(2, 65, 64);
        // Phase 2 column 0 is now work item 0, column 1 is item 3, column 2 is item 4.
        RoadToil moved = RoadToil.decode(old.encode(), 3).remap(new int[]{0, 3, 4}, 6);
        assertFalse(moved.credit(0, 64, 64), "column 0's walkway still credited");
        assertFalse(moved.credit(4, 65, 64), "column 2's half-step still credited");
        org.junit.jupiter.api.Assertions.assertTrue(moved.credit(3, 64, 64), "column 1 had nothing");
        org.junit.jupiter.api.Assertions.assertTrue(moved.credit(1, 64, 64), "new rail work starts fresh");
    }

    @Test
    void newSavesRecordTheNewLayout() {
        JobState state = new JobState();
        state.jobType = JobType.PATHFINDER;
        state.npcId = 1;
        state.playerId = UUID.randomUUID();
        state.worldName = "world";
        state.roadLayout = PathfinderJobTask.LAYOUT;
        state.roadPillars = 12;
        state.roadRailings = 40;
        JobState back = JobStateStore.decode(JobStateStore.encode(state));
        assertEquals(5, back.roadLayout, "the boardwalk gets column heights from layout 5");
        assertEquals(12, back.roadPillars);
        assertEquals(40, back.roadRailings);
    }

    @Test
    void passAndCursorSurviveTheSaveFile() throws Exception {
        JobState state = new JobState();
        state.jobType = JobType.PATHFINDER;
        state.npcId = 14;
        state.playerId = UUID.randomUUID();
        state.worldName = "world";
        state.roadNodes = RouteCodec.encode(List.of(
                new RoutePlan.Node(0, 0, 64, 64, HeightProfile.Kind.PATH, true),
                new RoutePlan.Node(1, 0, 64, 64, HeightProfile.Kind.PATH, true)));
        state.roadStyle = "COBBLE_ROAD";
        state.roadWidth = 5;
        state.roadLighting = "SPARSE";
        state.roadPass = 2;
        state.roadCursor = 137;
        state.roadCleared = 400;
        state.roadFilled = 90;
        state.roadPaved = 0;
        state.roadStairs = 0;
        state.roadSlabs = 0;
        state.roadSkipped = List.of("3,-7");
        RoadToil toil = new RoadToil(10);
        toil.credit(4, 64, 64);
        state.roadTouched = toil.encode();
        state.deposited = 256;
        state.carried.put("DIRT", 41);
        state.chests = List.of("10,64,-3");

        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(
                new java.io.StringReader(JobStateStore.encode(state).saveToString()));
        JobState back = JobStateStore.decode(yaml);

        assertEquals(JobType.PATHFINDER, back.jobType);
        assertEquals(state.roadNodes, back.roadNodes);
        assertEquals("COBBLE_ROAD", back.roadStyle);
        assertEquals(5, back.roadWidth);
        assertEquals("SPARSE", back.roadLighting);
        assertEquals(2, back.roadPass, "same pass");
        assertEquals(137, back.roadCursor, "same column");
        assertEquals(400, back.roadCleared);
        assertEquals(90, back.roadFilled);
        assertEquals(List.of("3,-7"), back.roadSkipped);
        assertEquals(256, back.deposited);
        assertEquals(41, back.carried.get("DIRT"), "the load in hand is never lost");
        assertEquals(List.of("10,64,-3"), back.chests);
        assertFalse(RoadToil.decode(back.roadTouched, 10).credit(4, 64, 64), "Toil memory restored");
    }

    @Test
    void laddersSpanTheRoadLessItsEdgesOnWideRoads() {
        // Kyle, 2026-10-11: one ladder up a 7-wide road looked odd.
        assertEquals(1, PathfinderJobTask.ladderSpan(1));
        assertEquals(1, PathfinderJobTask.ladderSpan(3));
        assertEquals(3, PathfinderJobTask.ladderSpan(5));
        assertEquals(5, PathfinderJobTask.ladderSpan(7));
    }
}
