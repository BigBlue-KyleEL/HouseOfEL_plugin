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
}
