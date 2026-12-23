package com.houseofel.builder.visual;

import com.google.gson.*;
import com.houseofel.builder.visual.GroundworkerAnimation.Speeds;
import kr.toxicity.model.api.animation.*;
import kr.toxicity.model.api.bone.*;
import kr.toxicity.model.api.data.blueprint.*;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Assumptions;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class GroundworkerPlaybackTest {
    /** BetterModel 3.6.0 starts a new clip one 25ms step after it is added (3.0.2 took two). */
    private static final int STARTUP = 1;
    private static Speeds work(float speed) { return new Speeds(speed, 1, 1); }
    private static BoneName bone(String name) { return new BoneName(Set.of(), name, name); }
    private static Map<String, BlueprintAnimation> imported(JsonObject model) {
        Map<String, BlueprintAnimation> result = new HashMap<>();
        for (var element : model.getAsJsonArray("animations")) {
            var a = element.getAsJsonObject();
            Map<BoneName, BlueprintAnimator> animators = new HashMap<>();
            a.getAsJsonObject("animators").entrySet().forEach(e -> {
                var raw = e.getValue().getAsJsonObject();
                var bone = bone(raw.get("name").getAsString());
                animators.put(bone, new BlueprintAnimator(bone, new AnimationKeyframe(new AnimationProgress[]{AnimationProgress.EMPTY})));
            });
            var name = a.get("name").getAsString();
            result.put(name, new BlueprintAnimation(name, AnimationIterator.Type.LOOP, a.get("length").getAsFloat(),
                    false, animators, null, AnimationProgress.emptyStorage(0)));
        }
        return result;
    }
    private static JsonObject fixture() {
        var model = JsonParser.parseString("""
                {"meta":{"format_version":"5.0"},"animations":[{"name":"dig","length":1.8,"animators":{
                "a":{"name":"groundworker","type":"bone","keyframes":[]},
                "b":{"name":"shovel_motion","type":"bone","keyframes":[]},
                "c":{"name":"headband","type":"bone","keyframes":[]}}}]}
                """).getAsJsonObject();
        var a = model.getAsJsonArray("animations").get(0).getAsJsonObject();
        a.getAsJsonObject("animators").entrySet().forEach(e -> {
            var keys = e.getValue().getAsJsonObject().getAsJsonArray("keyframes");
            for (int i = 0; i <= 144; i++) {
                var key = new JsonObject(); key.addProperty("channel", "position");
                key.addProperty("time", i * 0.0125); key.addProperty("interpolation", "linear");
                var point = new JsonObject(); point.addProperty("x", i); point.addProperty("y", 0); point.addProperty("z", 0);
                var points = new JsonArray(); points.add(point); key.add("data_points", points); keys.add(key);
            }
        });
        return model;
    }
    /** Exercises BetterModel's actual state handler, not a mock timer. */
    private static int lastPoseTick(BlueprintAnimation clip) {
        var keyframes = clip.animator().values().iterator().next().keyframe();
        int[] tick = {0}, lastTick = {0};
        var state = new AnimationStateHandler<AnimationProgress>(AnimationProgress.EMPTY, (before, after) -> {
            if (after == keyframes.getLast()) lastTick[0] = tick[0];
        });
        state.addAnimation(clip.name(), AnimationIterator.Type.HOLD_ON_LAST.create(keyframes),
                AnimationModifier.builder().start(0).end(0).speed(1).build(), () -> {});
        while (lastTick[0] == 0 && tick[0] < 10000) { tick[0]++; state.tick(); }
        assertNotEquals(0, lastTick[0]);
        return lastTick[0];
    }
    @Test void denseSourceActuallyPlaysTwiceAsFastInBetterModel() {
        var source = fixture(); String before = source.toString();
        var one = GroundworkerPlayback.prepare(source, imported(source), work(1)).get("dig");
        var two = GroundworkerPlayback.prepare(source, imported(source), work(2)).get("dig");
        assertEquals(1.8f, one.length()); assertEquals(0.9f, two.length());
        assertEquals(73, one.animator().values().iterator().next().keyframe().size());
        assertEquals(37, two.animator().values().iterator().next().keyframe().size());
        assertEquals(2 * (lastPoseTick(two) - STARTUP), lastPoseTick(one) - STARTUP,
                "Subtract the engine's fixed startup; motion duration must halve");
        var endpoint = two.animator().get(bone("groundworker")).keyframe().getLast()
                .animate(new BoneMovement(), new BoneMovement());
        assertEquals(-9f, endpoint.position().x);
        assertEquals(before, source.toString(), "Resampling must not mutate the source model");
    }
    @Test void configuredSpeedDoesNotChangeAmbientOrCelebrationClips() {
        var source = fixture();
        var raw = source.getAsJsonArray("animations").get(0).getAsJsonObject();
        for (String name : List.of("idle", "walk", "walk_trudge", "greet", "greet_work", "levelup", "levelup_recover", "rusted_idle")) {
            raw.addProperty("name", name);
            var original = GroundworkerPlayback.prepare(source, imported(source), work(1)).get(name);
            var fastConfig = GroundworkerPlayback.prepare(source, imported(source), work(2)).get(name);
            assertEquals(original.length(), fastConfig.length());
            assertEquals(lastPoseTick(original), lastPoseTick(fastConfig));
        }
    }
    @Test void completionWaitsForEveryBoneAndFiresOnlyOncePerPlay() {
        var source = fixture(); var finished = new AtomicInteger();
        var prepared = GroundworkerPlayback.prepare(source, imported(source), work(2)).get("dig");
        var wrapped = GroundworkerPlayback.onLastPose(prepared, finished::incrementAndGet);
        var bones = new ArrayList<>(wrapped.animator().values());
        for (int i = 0; i < bones.size(); i++) {
            assertEquals(0, finished.get());
            bones.get(i).keyframe().getLast().animate(new BoneMovement(), new BoneMovement());
        }
        assertEquals(1, finished.get());
        bones.forEach(b -> b.keyframe().getLast().animate(new BoneMovement(), new BoneMovement()));
        assertEquals(1, finished.get());
        assertTrue(wrapped.animator().containsKey(bone("headband")));
    }
    @Test void recoveryStepKeepsEquivalentAnglesAndSkipsInterpolation() {
        var source = fixture(); var raw = source.getAsJsonArray("animations").get(0).getAsJsonObject();
        var animator = raw.getAsJsonObject("animators").getAsJsonObject("a");
        animator.add("keyframes", JsonParser.parseString("""
                [{"channel":"rotation","time":0,"interpolation":"step","data_points":[{"x":-702.2467,"y":0,"z":0}]},
                {"channel":"rotation","time":0.05,"interpolation":"linear","data_points":[{"x":-342.2467,"y":0,"z":0}]}]
                """));
        var frames = GroundworkerPlayback.prepare(source, imported(source), work(2)).get("dig")
                .animator().get(bone("groundworker")).keyframe();
        assertTrue(frames.get(1).skipInterpolation());
        var initial = frames.get(0).animate(new BoneMovement(), new BoneMovement());
        var next = frames.get(1).animate(new BoneMovement(), new BoneMovement());
        assertEquals(360f, initial.rawRotation().x - next.rawRotation().x, 0.001f);
        assertEquals(1f, Math.abs(initial.rotation().dot(next.rotation())), 0.0001f);
    }
    private static AnimationProgress pose(float x, float y, float z, float px) {
        var frame = AnimationKeyframe.builder(1, false);
        frame.write(0, new Vector3f(px, 0, 0), new Vector3f(), new Vector3f(x, y, z), false);
        return frame.build().get(0);
    }
    private static BlueprintAnimation clip(AnimationProgress... frames) {
        var b = bone("groundworker"); var keys = new AnimationKeyframe(frames);
        return new BlueprintAnimation("x", AnimationIterator.Type.LOOP, 1, false, Map.of(b, new BlueprintAnimator(b, keys)), null, keys.toEmpty());
    }
    private static double degrees(BoneMovement a, BoneMovement b) {
        return Math.toDegrees(2 * Math.acos(Math.min(1, Math.abs(a.rotation().dot(b.rotation())))));
    }
    private static List<BoneMovement> frames(BlueprintAnimation clip, BoneName bone) {
        return Arrays.stream(clip.animator().get(bone).keyframe().progresses())
                .map(f -> f.animate(new BoneMovement(), new BoneMovement())).toList();
    }
    private static double turned(BlueprintAnimation blend) {
        var all = frames(blend, bone("groundworker")); double sum = 0;
        for (int i = 1; i < all.size(); i++) sum += degrees(all.get(i - 1), all.get(i));
        return sum;
    }
    @Test void blendTakesTheShortWayAcrossTheHalfTurnAndFullTurns() {
        var across = GroundworkerPlayback.blend(new GroundworkerPlayback.Pose(clip(pose(0, 0, 175, 0)), 0), clip(pose(0, 0, -175, 0)), "b");
        assertEquals(10, turned(across), 0.1, "175 to -175 is 10 degrees, not 350");
        var wound = GroundworkerPlayback.blend(new GroundworkerPlayback.Pose(clip(pose(740, 0, 0, 0)), 0), clip(pose(0, 0, 0, 0)), "b");
        assertEquals(20, turned(wound), 0.1, "two full turns are not unwound");
        var same = GroundworkerPlayback.blend(new GroundworkerPlayback.Pose(clip(pose(720, 0, 0, 0)), 0), clip(pose(0, 0, 0, 0)), "b");
        assertNull(same, "720 degrees is the same pose, so there is no pause");
    }
    @Test void blendStartsAtTheShownPoseAndEndsOnTheNextClip() {
        var from = clip(pose(0, 0, 0, 0), pose(30, 40, 50, 6)); var to = clip(pose(-60, 10, 0, -4), pose(0, 0, 0, 0));
        var blend = GroundworkerPlayback.blend(new GroundworkerPlayback.Pose(from, 1), to, "b");
        var all = frames(blend, bone("groundworker"));
        assertEquals(GroundworkerPlayback.BLEND_FRAMES + 1, all.size());
        assertEquals(0.2f, blend.length(), 1e-6, "four server ticks");
        var a = frames(from, bone("groundworker")).get(1); var b = frames(to, bone("groundworker")).get(0);
        assertEquals(0, degrees(a, all.getFirst()), 0.1); assertEquals(0, degrees(b, all.getLast()), 0.1);
        assertEquals(0, a.position().distance(all.getFirst().position()), 1e-5);
        assertEquals(0, b.position().distance(all.getLast().position()), 1e-5);
        assertNull(GroundworkerPlayback.blend(new GroundworkerPlayback.Pose(to, 0), to, "b"));
    }
    @Test void observedReportsTheFrameThatIsReallyShown() {
        List<Integer> seen = new ArrayList<>();
        var source = clip(pose(0, 0, 0, 0), pose(1, 0, 0, 0), pose(2, 0, 0, 0));
        var observed = GroundworkerPlayback.observed(source, "main", seen::add);
        assertEquals("main", observed.name());
        frames(observed, bone("groundworker"));
        assertEquals(List.of(0, 1, 2), seen);
    }
    @Test void optionalRealModelProbeChecksEveryClipAndEveryJoin() throws Exception {
        String path = System.getenv("GROUNDWORKER_TEST_MODEL");
        Assumptions.assumeTrue(path != null);
        var file = Path.of(path); byte[] before = Files.readAllBytes(file);
        var raw = JsonParser.parseString(new String(before, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        var clips = GroundworkerPlayback.load(file, imported(raw), Speeds.AUTHORED);
        assertEquals(14, clips.size());
        for (var c : GroundworkerAnimation.Clip.values()) {
            var clip = clips.get(c.name);
            assertEquals(c.ticks * 2, lastPoseTick(clip) - STARTUP, c.name);
            assertEquals(27, clip.animator().size(), c.name);
        }
        String[][] joins = {{"idle", "0", "shovel_draw"}, {"shovel_draw", "1", "dig"}, {"dig", "0", "shovel_stow"},
                {"shovel_stow", "1", "idle"}, {"dig", "0", "place"}, {"place", "1", "dig"}, {"dig", "0", "greet_work"},
                {"greet_work", "1", "dig"}, {"idle", "0", "greet"}, {"greet", "1", "idle"}, {"dig", "0", "levelup"},
                {"levelup", "1", "levelup_recover"}, {"levelup_recover", "1", "dig"}};
        for (var j : joins) {
            var from = clips.get(j[0]);
            int frame = j[1].equals("0") ? 0 : from.animator().values().iterator().next().keyframe().size() - 1;
            assertNull(GroundworkerPlayback.blend(new GroundworkerPlayback.Pose(from, frame), clips.get(j[2]), "b"),
                    String.join(" ", j) + " already matches and must not pause");
        }
        // Any interrupted moment of any loop: no bone may turn further than the short way, ever.
        for (var c : GroundworkerAnimation.Clip.values()) if (c.loop) for (var next : clips.values()) {
            var from = clips.get(c.name);
            for (int frame = 0; frame < c.ticks * 2; frame += 13) {
                var pose = new GroundworkerPlayback.Pose(from, frame);
                var blend = GroundworkerPlayback.blend(pose, next, "b");
                if (blend == null) continue;
                for (var bone : blend.animator().keySet()) {
                    var all = frames(blend, bone); double sum = 0;
                    for (int i = 1; i < all.size(); i++) sum += degrees(all.get(i - 1), all.get(i));
                    assertTrue(sum <= degrees(all.getFirst(), all.getLast()) + 0.5, c.name + " -> " + next.name() + " " + bone.rawName());
                }
            }
        }
        assertArrayEquals(before, Files.readAllBytes(file));
    }
}
