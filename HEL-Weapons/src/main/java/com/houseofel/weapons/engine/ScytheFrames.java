package com.houseofel.weapons.engine;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * Which picture of an effect a Java viewer sees when. The Java pack has one model for every moment
 * (tools/weapons/scythe_v2/java_bake.py, which also writes scythe_java.json: the frames' names and numbers); this is the
 * same clockwork the Bedrock pack runs by itself, in {@code fx_hook.py}, {@code fx_crescent.py} and {@code fx_rift.py}.
 */
public final class ScytheFrames {
    /** Lengths (pixels) the chains were made for; must match java_bake.py. */
    static final int[] LENGTHS = {40, 51, 65, 82, 104, 133, 169, 215, 273, 347, 430}, SIDE = {16, 24, 34, 48, 66, 90};

    /** Pixels a tick one of ducky's notes flies: 1.95 blocks. */
    static final double NOTE_SPEED = 31.2;

    /** One effect: how much its models were shrunk, and its frames. */
    public record Sheet(double scale, Map<String, Integer> frames, TreeMap<Integer, Integer> byTick) {
    }

    /** What to show: the frame (-1 = nothing), how far it is stretched along its way, how far along it stands (pixels). */
    public record Look(int frame, double stretch, double along) {
    }

    private final Map<String, Sheet> sheets = new HashMap<>();
    private final Map<String, int[]> hand = new HashMap<>();

    public ScytheFrames(Reader json) {
        add(json);
    }

    /** Another weapon's pictures (leek_java.json) on top. */
    public void add(Reader json) {
        for (Map.Entry<String, JsonElement> e : JsonParser.parseReader(json).getAsJsonObject().entrySet()) {
            JsonObject o = e.getValue().getAsJsonObject();
            if (e.getKey().equals("hand")) {
                o.entrySet().forEach(form -> form.getValue().getAsJsonObject().entrySet().forEach(skill ->
                        hand.put(form.getKey() + skill.getKey(), skill.getValue().getAsJsonArray().asList().stream().mapToInt(JsonElement::getAsInt).toArray())));
                continue;
            }
            Map<String, Integer> frames = new HashMap<>();
            TreeMap<Integer, Integer> ticks = new TreeMap<>();
            o.getAsJsonObject("frames").entrySet().forEach(f -> {
                frames.put(f.getKey(), f.getValue().getAsInt());
                if (f.getKey().matches("t\\d+")) ticks.put(Integer.parseInt(f.getKey().substring(1)), f.getValue().getAsInt());
            });
            sheets.put(e.getKey(), new Sheet(o.get("scale").getAsDouble(), frames, ticks));
        }
    }

    /** What others and she herself see differs only on Bedrock, where she always plays in first person. */
    public static String sheet(String effect) {
        return effect.endsWith("_h") && !effect.startsWith("sun") ? effect.substring(0, effect.length() - 1) + "o" : effect;
    }

    public Sheet of(String effect) {
        return sheets.get(sheet(effect));
    }

    public java.util.Set<String> names() {
        return sheets.keySet();
    }

    /** The held scythe's frame {@code t} ticks into a skill. */
    public int hand(boolean eclipse, ScytheSkill skill, int t) {
        int[] row = hand.get((eclipse ? "e" : "n") + skill.id);
        return row == null ? 0 : row[Math.clamp(t, 0, row.length - 1)];
    }

    public static int phase(int variant) {
        return variant / 1000000;
    }

    /** Minecraft's pitch, + = down. */
    public static double pitch(int variant) {
        return variant / 1000 % 1000 / 5.0 - 90;
    }

    public static int length(int variant) {
        return variant % 1000;
    }

    /** @param step only every {@code step}-th length has a model */
    private static int near(int[] of, double px, int step) {
        int best = step - 1;
        for (int i = step - 1; i < of.length; i += step) if (Math.abs(Math.log(of[i] / px)) < Math.abs(Math.log(of[best] / px))) best = i;
        return best;
    }

    /** How far the crescent is off its start after {@code t} ticks, pixels. */
    static double flown(double t) {
        return 10 + 19.2 * t + 16 * Math.max(0, 1 - t / 5);
    }

    /**
     * @param age    ticks since it appeared
     * @param since  ticks since its phase changed
     * @param joined a rift that had its twin
     */
    public Look look(String effect, int variant, int age, int since, boolean joined) {
        Sheet s = of(effect);
        String kind = effect.replaceAll("_[ne]$", "");
        int phase = phase(variant);
        double px = Math.max(8, length(variant));
        switch (kind) {
            case "crescent" -> {
                if (phase == 1) return new Look(since < 4 ? frame(s, "stop" + since) : -1, 1, px);
                return new Look(frame(s, "fly" + (age < 9 ? age : 5 + (age - 5) % 4)), 1, Math.min(flown(age + .5), px));
            }
            case "hook_out" -> {
                if (phase == 3) {
                    int i = near(LENGTHS, px, 2);
                    return new Look(since < 6 ? frame(s, "back" + since + "_" + i) : -1, px / LENGTHS[i], 0);
                }
                double n = Math.min((age + .5) * 48, px);
                int i = near(LENGTHS, n, 1);
                return new Look(frame(s, "fly" + i), n / LENGTHS[i], 0);
            }
            case "hook_in" -> {
                int i = near(LENGTHS, px, phase == 4 ? 2 : 1);
                return new Look(phase != 4 ? frame(s, "on" + i) : since < 4 ? frame(s, "off" + since + "_" + i) : -1, px / LENGTHS[i], 0);
            }
            case "hook_side" -> {
                int i = near(SIDE, px, 1);
                return new Look(frame(s, "on" + i), px / SIDE[i], 0);
            }
            case "hook_wrap", "hook_wrap_small" -> {
                return new Look(frame(s, "t" + (age < 18 ? age : 3 + (age - 3) % 15)), 1, 0);
            }
            case "rift" -> {
                String k = phase == 9 ? since < 4 ? "shut" + (joined ? 1 : 0) + since : null
                        : phase == 0 ? age < 8 ? "open" + age : "wait" + age / 2 % 24
                        : phase == 1 && since < 7 ? "join" + since
                        : phase > 1 && since < 4 ? "flare" + since : "both" + age / 2 % 24;
                return new Look(k == null ? -1 : frame(s, k), 1, 0);
            }
            case "leek_note" -> {                              // born where Quaver is (or behind him), then it flies (fx_note.py)
                int n = Math.max(0, phase - 1);
                if (age < 2) return new Look(frame(s, "w" + n / 10 + "k" + n % 10 + "t" + age), 1, 0);
                return new Look(frame(s, "k" + n % 10 + "f" + age % 3), 1, NOTE_SPEED * (age + .5));
            }
            case "leek_tail" -> {                              // a piece of stave, as long as he came (fx_sonic.py)
                return new Look(frame(s, "n" + Math.max(0, phase - 1) + "t" + Math.min(age, 11)), px / 16, 0);
            }
            case "leek_rush" -> {
                return new Look(phase < 1 ? -1 : frame(s, "l" + phase + "t" + age % 12), 1, 0);
            }
            case "leek_sparks" -> {
                return new Look(frame(s, "t" + age % 22), 1, 0);
            }
            case "leek_echo" -> {                              // fx_return.py: which copy; the followers wait out the breath
                int n = Math.max(0, phase - 1);
                return new Look(n % EchoPath.COPIES > 0 && age < EchoPath.BREATH || age >= EchoPath.TICKS ? -1 : frame(s, "n" + n + "t" + age), 1, 0);
            }
            case "leek_pearl" -> {
                return new Look(frame(s, "t" + age % 16), 1, 0);
            }
            case "leek_pause" -> {
                return new Look(frame(s, "t" + age % 39), 1, 0);
            }
            case "rift_link" -> {
                return new Look(age < 7 ? frame(s, "t" + age) : -1, px / 160, 0);
            }
            default -> {
                if (kind.startsWith("line_")) {                // its number is how far she came, in pixels
                    int l = Math.clamp(Math.round(variant / 16f), 1, 9) * 16;
                    return new Look(s.frames.getOrDefault(l + "_" + age, -1), 1, 0);
                }
                var f = s.byTick.floorEntry(age);
                return new Look(f == null ? -1 : f.getValue(), 1, 0);
            }
        }
    }

    private static int frame(Sheet s, String key) {
        Integer f = s.frames.get(key);
        if (f == null) throw new IllegalStateException("no Java frame " + key);
        return f;
    }
}
