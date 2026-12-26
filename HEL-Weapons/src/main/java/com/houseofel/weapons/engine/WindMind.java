package com.houseofel.weapons.engine;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Which of KyutiCorgi's 24 clips she shows (Kyle 2026-12-24; the table in the Wind Staff V2 handover). Pure rules, one per player,
 * ticked once a tick: the skills say what happens ({@link #gust}, {@link #play}, {@link #keep}, {@link #later}), and {@link #tick}
 * says what to send. Nothing in here ever holds a skill back. Works as Narashi's {@link StaffMind}.
 */
public final class WindMind {
    /** {@code up}: has a version for walking, which leaves her legs to the game. */
    public record Clip(String name, int id, int ticks, boolean loop, boolean up) {
    }

    /** kyuti_clips.txt is written by tools/weapons/kyuti_v2 together with the clips. */
    public static final Map<String, Clip> CLIPS = read();
    /** Two gusts in a row never look the same. */
    static final String GUSTS = "abcacb";
    /** Runs on into the next one by itself. */
    static final Map<String, String> THEN = Map.of("breeze_in", "breeze", "eye_start", "eye", "kite_launch", "kite");
    /** Loops several skills may ask for at once: the first one wins. */
    static final List<String> ORDER = List.of("breeze", "eye", "kite", "garden");
    /** So long another clip waits with SHOWING itself (never the skill): the big moments must be seen. */
    static final Map<String, Integer> FIRM = Map.of("eye_start", 12, "eye_throw", 44, "clear", 9, "whirl", 10, "plant", 8, "kite_launch", 13, "gust_a", 3, "gust_b", 3, "gust_c", 3);
    /** Little things for quiet moments: any step ends them. */
    static final Set<String> QUIET = Set.of("idle_blow", "idle_twirl", "peek", "cheer", "herd");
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
    private final Map<String, Long> later = new LinkedHashMap<>();
    private long tick, since, idleAt;
    private Clip clip;
    private boolean up, fresh;
    private int gusts, legsFor;

    public WindMind(Random random) {
        this.random = random;
        rested();
    }

    public static Clip get(String name) {
        Clip c = CLIPS.get(name);
        if (c == null) throw new IllegalArgumentException("no Wind Staff clip " + name);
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

    private boolean once() {
        return clip != null && !clip.loop && time() < clip.ticks;
    }

    private boolean firm() {
        return once() && time() < FIRM.getOrDefault(clip.name, 0);
    }

    // ------------------------------------------------------------------ what the skills say

    /** A gust left the staff. @return which one: 0, 1, 2 = a, b, c (its effect belongs to the clip) */
    public int gust() {
        int k = GUSTS.charAt(gusts++ % GUSTS.length()) - 'a';
        rested();
        if (!firm() || clip.name.startsWith("gust_")) start("gust_" + (char) ('a' + k));
        return k;
    }

    /** Now, from its first tick. */
    public void play(String name) {
        rested();
        later.clear();
        start(name);
    }

    /** As soon as what she does now is over, if that is within {@code ticks}. */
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
        if (firm()) return;
        String loop = kept.isEmpty() ? null : ORDER.stream().filter(kept::containsKey).findFirst().orElse(null);
        if (once()) {
            // a loop somebody holds waits for a clip to end, but not the breeze she blows with her own finger
            if ("breeze".equals(loop) && !THEN.containsKey(clip.name) && time() >= 6) {
                to("breeze");
                return;
            }
            boolean steps = now.legs && legsFor >= 2 && !up;
            if (!(steps && (QUIET.contains(clip.name) || clip.up && time() >= STEP_ENDS))) return;
        } else if (clip != null && THEN.containsKey(clip.name) && kept.containsKey(THEN.get(clip.name))) {
            to(THEN.get(clip.name));
            return;
        }
        if (!later.isEmpty()) {
            String name = later.keySet().iterator().next();
            later.remove(name);
            start(name);
            return;
        }
        if (loop != null) to(loop);
        else if (now.walks) to(now.sprints ? "run" : "walk");
        else if (tick >= idleAt && is("ready") && !now.legs) {
            rested();
            start(random.nextInt(10) < 7 ? "idle_blow" : "idle_twirl");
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
        try (var in = new BufferedReader(new InputStreamReader(WindMind.class.getResourceAsStream("/kyuti_clips.txt"), StandardCharsets.UTF_8))) {
            for (String line : in.lines().toList()) {
                String[] c = line.split(" ");
                out.put(c[0], new Clip(c[0], Integer.parseInt(c[1]), Integer.parseInt(c[2]), c[3].equals("loop"), c[4].equals("up")));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return Map.copyOf(out);
    }
}
