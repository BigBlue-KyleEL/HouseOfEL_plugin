package com.houseofel.weapons.engine;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Which of Narashi's 42 clips she shows (Kyle 2026-12-25; the table in the Sunset Bubbler V2 handover). Pure rules, one per
 * player, ticked once a tick: the skills say what happens ({@link #shot}, {@link #play}, {@link #keep}, {@link #later}), and
 * {@link #tick} says what to send. Nothing in here ever holds a skill back.
 */
public final class StaffMind {
    /** {@code up}: has a version for walking, which leaves her legs to the game. */
    public record Clip(String name, int id, int ticks, boolean loop, boolean up) {
    }

    /** nara_clips.txt is written by tools/weapons/narashi_v2 together with the clips. */
    public static final Map<String, Clip> CLIPS = read();
    /** Shots never look the same twice in a row. */
    static final String SHOTS = "abcadbacdb";
    /** Runs on into the next one by itself. */
    static final Map<String, String> THEN = Map.of("big_grow", "big_hold", "rain_call", "rain", "ride_call", "ride_up");
    /** Loops several skills may ask for at once: the first one wins. */
    static final List<String> ORDER = List.of("big_grow", "big_hold", "ride_up", "ride_idle", "ride_fly", "ride_fast", "ride_left", "ride_right",
            "ride_dive", "ride_climb", "ride_float", "rain", "deep_pump", "carry_idle");
    /** So long a shot waits with SHOWING itself (never with shooting): the big moments must be seen. */
    static final Map<String, Integer> FIRM = Map.of("big_brace", 14, "gold_yes", 14, "boo", 12, "ride_call", 5, "carry_reel", 5, "rain_call", 16);
    /** Little things for quiet moments: any step ends them. */
    static final Set<String> QUIET = Set.of("idle_blow", "idle_twirl", "idle_shake", "sun_salute");
    /** Rapid tapping (at most every 5 ticks) and holding are this close together; the stream has stopped after GUN_OFF. */
    static final int GUN_ON = 9, GUN_OFF = 8;
    /** One tap on a phone often sends two bursts this close together: still one shot. Three within GUN_THREE are a stream. */
    static final int SAME_TAP = 6, GUN_THREE = 11;
    /** A step ends a clip that was made for standing from this tick on: her feet must not slide. */
    static final int STEP_ENDS = 12;

    /** What the game knows of her this tick. {@code legs}: the game moves them (walking, in the air, sneaking, in a boat). */
    public record Now(boolean legs, boolean walks, boolean sprints) {
    }

    /** Send this clip, from its first tick. */
    public record Send(Clip clip, boolean up) {
        public String name() {
            return clip.name + (up ? "_up" : "");
        }
    }

    private final Random random;
    private final Map<String, Long> kept = new HashMap<>();
    private final Map<String, Long> later = new java.util.LinkedHashMap<>();
    private long tick, since, lastShot = -1000, shotBefore = -2000, gunUntil = -1, idleAt;
    private Clip clip;
    private boolean up, fresh;
    private int shots, legsFor;

    public StaffMind(Random random) {
        this.random = random;
        rested();
    }

    public static Clip get(String name) {
        Clip c = CLIPS.get(name);
        if (c == null) throw new IllegalArgumentException("no Sunset Bubbler clip " + name);
        return c;
    }

    /** The clip now; null = none yet. */
    public String current() {
        return clip == null ? null : clip.name;
    }

    /** Ticks it has run. */
    public int time() {
        return (int) (tick - since);
    }

    public boolean shooting() {
        return tick - lastShot <= GUN_OFF;
    }

    public long sinceShot() {
        return tick - lastShot;
    }

    private boolean once() {
        return clip != null && !clip.loop && time() < clip.ticks;
    }

    private boolean firm() {
        return once() && time() < FIRM.getOrDefault(clip.name, 0);
    }

    // ------------------------------------------------------------------ what the skills say

    /** Bubbles left the staff. {@code high}: at somebody high above her. */
    public void shot(boolean high) {
        long gap = tick - lastShot;
        boolean stream = gap <= GUN_ON && (is("gun") || tick - shotBefore <= GUN_THREE);
        shotBefore = lastShot;
        lastShot = tick;
        rested();
        if (stream) {                                        // the third quick one, or a hold
            gunUntil = tick + GUN_OFF;
            return;
        }
        if (gap <= SAME_TAP) return;
        if (firm() || big()) return;
        if (high && gap > 40) start("look_up");
        else start("shot_" + SHOTS.charAt(shots++ % SHOTS.length()));
    }

    /** Now, from its first tick. */
    public void play(String name) {
        if (big() && !name.startsWith("big_")) return;
        rested();
        if (name.equals("big_send") || name.equals("big_brace")) {
            kept.remove("big_grow");
            kept.remove("big_hold");
        }
        start(name);
    }

    /** As soon as she stops shooting, if that is within {@code ticks}. */
    public void later(String name, int ticks) {
        later.put(name, tick + ticks);
    }

    /** A loop, for as long as somebody asks for it ({@code linger} = ticks until the next asking). */
    public void keep(String name, int linger) {
        kept.put(name, tick + linger);
        rested();
    }

    public void drop(String name) {
        kept.remove(name);
    }

    private boolean big() {
        return kept.containsKey("big_grow") || kept.containsKey("big_hold");
    }

    private void rested() {
        idleAt = tick + 240 + random.nextInt(260);
    }

    // ------------------------------------------------------------------ every tick

    private void start(String name) {
        clip = get(name);
        since = tick;
        fresh = true;
    }

    /** @return what to send now, null = nothing */
    public Send tick(Now now) {
        tick++;
        if (fresh) since = tick;
        kept.values().removeIf(t -> t < tick);
        later.values().removeIf(t -> t < tick);
        legsFor = now.legs ? Math.min(100, Math.max(legsFor, 0) + 1) : Math.max(-100, Math.min(legsFor, 0) - 1);
        if (now.walks) rested();
        if (!fresh) next(now);
        boolean want = clip.up && now.legs;
        if (fresh) up = want;
        // a loop follows her legs, but not every little hop
        else if (clip.loop && want != up && Math.abs(legsFor) >= 3) {
            up = want;
            fresh = true;
        } else if (!clip.loop || (tick - since) % Math.max(40, clip.ticks) != 0) return null;
        if (fresh) since = tick;
        fresh = false;
        return new Send(clip, up);
    }

    private void next(Now now) {
        String loop = kept.isEmpty() ? null : ORDER.stream().filter(kept::containsKey).findFirst().orElse(null);
        boolean charging = loop != null && loop.startsWith("big_"), riding = loop != null && loop.startsWith("ride_");
        if (charging) {
            gunUntil = -1;
            if (is("big_grow") && time() < clip.ticks && loop.equals("big_grow")) return;
            if (firm()) return;
            to(is("big_grow") || is("big_hold") ? "big_hold" : loop);
            return;
        }
        if (firm()) return;
        if (gunUntil >= tick) {
            to("gun");
            return;
        }
        if (is("gun")) {
            start("gun_end");
            return;
        }
        if (!later.isEmpty() && !shooting()) {
            String name = later.keySet().iterator().next();
            later.remove(name);
            start(name);
            return;
        }
        if (once()) {
            boolean steps = now.legs && legsFor >= 2 && !up && !riding && !clip.name.startsWith("ride_");
            if (!(steps && (QUIET.contains(clip.name) || clip.up && time() >= STEP_ENDS))) return;
        } else if (clip != null && THEN.containsKey(clip.name) && kept.containsKey(THEN.get(clip.name))) {
            to(THEN.get(clip.name));
            return;
        }
        if (loop != null) to(loop);
        else if (now.walks) to(now.sprints ? "run" : "walk");
        else if (tick >= idleAt && is("ready") && !now.legs) {
            int r = random.nextInt(10);
            rested();
            start(r < 6 ? "idle_blow" : r < 8 ? "idle_twirl" : "idle_shake");
        } else to("ready");
    }

    private boolean is(String name) {
        return clip != null && clip.name.equals(name);
    }

    private void to(String name) {
        if (!is(name)) start(name);
    }

    private static Map<String, Clip> read() {
        Map<String, Clip> out = new HashMap<>();
        try (var in = new BufferedReader(new InputStreamReader(StaffMind.class.getResourceAsStream("/nara_clips.txt"), StandardCharsets.UTF_8))) {
            for (String line : new ArrayList<>(in.lines().toList())) {
                String[] c = line.split(" ");
                out.put(c[0], new Clip(c[0], Integer.parseInt(c[1]), Integer.parseInt(c[2]), c[3].equals("loop"), c[4].equals("up")));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return Map.copyOf(out);
    }
}
