package com.houseofel.weapons.engine;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** What the Java pack has for the Wind Staff V2 (kyuti_java.json, written by tools/weapons/kyuti_v2/kjfx.py). */
public final class KyutiFrames {
    /**
     * How much the models were shrunk; the model to show in each tick (-1 = nothing). {@code aim}: it is tilted by its number's
     * pitch. A limb of a moving model has a {@code path}: 8 numbers (x y z in blocks, quaternion, size) every {@code every} ticks.
     */
    public record Sheet(double scale, int[] frames, boolean aim, boolean loop, double[] path, int every) {
        /** The model for tick {@code t}, -1 = nothing. */
        public int frame(int t) {
            if (t < 0) t = 0;
            if (loop) return frames[t % frames.length];
            return t < frames.length ? frames[t] : -1;
        }

        /** Where the limb is at step {@code i} of its path (the last one from then on). */
        public double[] step(int i) {
            int n = path.length / 8, k = Math.clamp(i, 0, n - 1) * 8;
            return java.util.Arrays.copyOfRange(path, k, k + 8);
        }
    }

    private final Map<String, Sheet> sheets = new HashMap<>();

    public KyutiFrames(Reader json) {
        for (Map.Entry<String, JsonElement> e : JsonParser.parseReader(json).getAsJsonObject().entrySet()) {
            JsonObject o = e.getValue().getAsJsonObject();
            sheets.put(e.getKey(), new Sheet(o.get("scale").getAsDouble(), o.getAsJsonArray("frames").asList().stream().mapToInt(JsonElement::getAsInt).toArray(),
                    o.has("aim"), o.has("loop"), o.has("path") ? o.getAsJsonArray("path").asList().stream().mapToDouble(JsonElement::getAsDouble).toArray() : null,
                    o.has("every") ? o.get("every").getAsInt() : 1));
        }
    }

    public Sheet of(String name) {
        return sheets.get(name);
    }

    public Set<String> names() {
        return sheets.keySet();
    }
}
