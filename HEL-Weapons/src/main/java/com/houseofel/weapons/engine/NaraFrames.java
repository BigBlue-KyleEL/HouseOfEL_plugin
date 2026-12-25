package com.houseofel.weapons.engine;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** What the Java pack has for the Sunset Bubbler V2 (nara_java.json, written by tools/weapons/narashi_v2/jfx.py). */
public final class NaraFrames {
    /** How much the models were shrunk; the model to show in each tick, -1 = nothing. */
    public record Sheet(double scale, int[] frames) {
    }

    /** How tall a mob is for its width, in percent: there is a model of the soap for each (jfx.py, TALL). */
    static final int[] TALL = {20, 35, 50, 70, 100, 140, 190};

    private final Map<String, Sheet> sheets = new HashMap<>();

    public NaraFrames(Reader json) {
        for (Map.Entry<String, JsonElement> e : JsonParser.parseReader(json).getAsJsonObject().entrySet()) {
            JsonObject o = e.getValue().getAsJsonObject();
            sheets.put(e.getKey(), new Sheet(o.get("scale").getAsDouble(),
                    o.getAsJsonArray("frames").asList().stream().mapToInt(JsonElement::getAsInt).toArray()));
        }
    }

    public Sheet of(String name) {
        return sheets.get(name);
    }

    public Set<String> names() {
        return sheets.keySet();
    }

    /** Which model of the soap fits: level 1-3, {@code percent} = tall for its width. */
    public static int soap(int level, int percent) {
        int best = 0;
        for (int i = 1; i < TALL.length; i++) if (Math.abs(Math.log((double) TALL[i] / percent)) < Math.abs(Math.log((double) TALL[best] / percent))) best = i;
        return (Math.clamp(level, 1, 3) - 1) * TALL.length + best;
    }
}
