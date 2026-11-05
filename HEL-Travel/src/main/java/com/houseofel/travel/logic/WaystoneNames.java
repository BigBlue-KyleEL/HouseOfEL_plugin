package com.houseofel.travel.logic;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a waystone's name for the arrival title, two ways (both read-only):
 * <ol>
 *   <li>the datapack's own {@code pk:common temp.targeted_waystone} storage (the waystone the player just clicked),
 *       read with {@code data get storage} the tick after the teleport. Its location must match the landing spot.</li>
 *   <li>the {@code pk_waystones.json} cache files that pkWaystonesCompanion / pkWaystonesFix keep in their data
 *       folders (id, x, y, z, dimension, name), matched by the landing spot.</li>
 * </ol>
 * The datapack lands players 1 block (2 with a companion) off the waystone's centre on its facing axis, so
 * "matches" means within {@link #HORIZONTAL_TOLERANCE} blocks horizontally and {@link #VERTICAL_TOLERANCE} vertically.
 */
public final class WaystoneNames {
    public static final double HORIZONTAL_TOLERANCE = 3.0;
    public static final double VERTICAL_TOLERANCE = 2.5;

    private WaystoneNames() {}

    public record Waystone(String name, String dimension, double x, double y, double z) {}

    private static final Pattern NUM = Pattern.compile("-?\\d+(?:\\.\\d+)?");

    /** Whether a waystone block at (wx, wy, wz) is the one a player landing at (x, y, z) came to. */
    public static boolean matches(Waystone w, String dimension, double x, double y, double z) {
        if (w.dimension() != null && dimension != null && !w.dimension().equals(dimension)) return false;
        double cx = w.x() + 0.5, cz = w.z() + 0.5;
        return Math.hypot(cx - x, cz - z) <= HORIZONTAL_TOLERANCE && Math.abs(w.y() - y) <= VERTICAL_TOLERANCE;
    }

    /**
     * Parses the SNBT of {@code temp.targeted_waystone} (as printed by {@code data get storage}).
     * Returns null when no location can be read.
     */
    public static Waystone parseStorage(String snbt) {
        if (snbt == null) return null;
        String loc = compoundAfter(snbt, "location");
        if (loc == null) return null;
        Double x = number(loc, "x"), y = number(loc, "y"), z = number(loc, "z");
        if (x == null || y == null || z == null) return null;
        String dim = quoted(loc, "dimension");
        return new Waystone(nameOf(snbt), dim, x, y, z);
    }

    /** Name text from an SNBT compound holding {@code name:...} (plain string or text component). */
    public static String nameOf(String snbt) {
        int i = keyIndex(snbt, "name");
        if (i < 0) return null;
        int v = skipSpaces(snbt, i);
        if (v >= snbt.length()) return null;
        char c = snbt.charAt(v);
        if (c == '"' || c == '\'') return clean(readQuoted(snbt, v));
        if (c != '{') return null;
        String comp = balanced(snbt, v);
        if (comp == null) return null;
        // concatenate every text:"..." in the component (covers {text:"",extra:[{text:"Home"}]})
        StringBuilder sb = new StringBuilder();
        Matcher m = Pattern.compile("\\btext\\s*:\\s*").matcher(comp);
        while (m.find()) {
            int q = m.end();
            if (q < comp.length() && (comp.charAt(q) == '"' || comp.charAt(q) == '\'')) {
                String t = readQuoted(comp, q);
                if (t != null) sb.append(t);
            }
        }
        return clean(sb.toString());
    }

    /** Parses a companion/fix {@code pk_waystones.json} cache. Unreadable files give an empty list. */
    public static List<Waystone> parseCache(String json) {
        List<Waystone> out = new ArrayList<>();
        try {
            JsonElement root = JsonParser.parseString(json);
            if (!root.isJsonObject()) return out;
            JsonElement arr = root.getAsJsonObject().get("waystones");
            if (arr == null || !arr.isJsonArray()) return out;
            for (JsonElement e : (JsonArray) arr) {
                if (!e.isJsonObject()) continue;
                JsonObject o = e.getAsJsonObject();
                if (!o.has("x") || !o.has("y") || !o.has("z")) continue;
                String name = o.has("name") && o.get("name").isJsonPrimitive() ? o.get("name").getAsString() : null;
                String dim = o.has("dimension") && o.get("dimension").isJsonPrimitive()
                        ? o.get("dimension").getAsString() : null;
                out.add(new Waystone(clean(name), dim, o.get("x").getAsDouble(), o.get("y").getAsDouble(),
                        o.get("z").getAsDouble()));
            }
        } catch (RuntimeException ignored) {
            // a broken cache just means no title
        }
        return out;
    }

    /** Name of the cached waystone a landing spot belongs to, or null. Closest wins if several match. */
    public static String lookup(List<Waystone> all, String dimension, double x, double y, double z) {
        Waystone best = null;
        double bestD = Double.MAX_VALUE;
        for (Waystone w : all) {
            if (!matches(w, dimension, x, y, z)) continue;
            double d = Math.hypot(w.x() + 0.5 - x, w.z() + 0.5 - z);
            if (d < bestD) {
                bestD = d;
                best = w;
            }
        }
        return best == null ? null : best.name();
    }

    private static String clean(String s) {
        if (s == null) return null;
        String t = s.strip();
        return t.isEmpty() ? null : t;
    }

    // --- tiny SNBT helpers (only what the waystone compound needs) ---

    /**
     * Index just after {@code key:} at the top level of the first compound in {@code s} (so a nested
     * {@code name} inside, say, an item component is never mistaken for the waystone's own name). -1 if absent.
     */
    private static int keyIndex(String s, String key) {
        int open = s.indexOf('{');
        if (open < 0) return -1;
        int depth = 0;
        char quote = 0;
        for (int i = open; i < s.length(); i++) {
            char c = s.charAt(i);
            if (quote != 0) {
                if (c == '\\') i++;
                else if (c == quote) quote = 0;
                continue;
            }
            if (c == '"' || c == '\'') {
                quote = c;
            } else if (c == '{' || c == '[') {
                depth++;
            } else if (c == '}' || c == ']') {
                if (--depth == 0) return -1;
            } else if (depth == 1 && s.startsWith(key, i)) {
                char prev = s.charAt(i - 1);
                int j = skipSpaces(s, i + key.length());
                if ((prev == '{' || prev == ',' || Character.isWhitespace(prev)) && j < s.length()
                        && s.charAt(j) == ':') return j + 1;
            }
        }
        return -1;
    }

    private static int skipSpaces(String s, int i) {
        while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
        return i;
    }

    private static String compoundAfter(String s, String key) {
        int i = keyIndex(s, key);
        if (i < 0) return null;
        int v = skipSpaces(s, i);
        return v < s.length() && s.charAt(v) == '{' ? balanced(s, v) : null;
    }

    private static String balanced(String s, int open) {
        int depth = 0;
        char quote = 0;
        for (int i = open; i < s.length(); i++) {
            char c = s.charAt(i);
            if (quote != 0) {
                if (c == '\\') i++;
                else if (c == quote) quote = 0;
                continue;
            }
            if (c == '"' || c == '\'') quote = c;
            else if (c == '{' || c == '[') depth++;
            else if (c == '}' || c == ']') {
                depth--;
                if (depth == 0) return s.substring(open, i + 1);
            }
        }
        return null;
    }

    private static String readQuoted(String s, int q) {
        char quote = s.charAt(q);
        StringBuilder sb = new StringBuilder();
        for (int i = q + 1; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                sb.append(s.charAt(++i));
            } else if (c == quote) {
                return sb.toString();
            } else {
                sb.append(c);
            }
        }
        return null;
    }

    private static Double number(String compound, String key) {
        int i = keyIndex(compound, key);
        if (i < 0) return null;
        Matcher m = NUM.matcher(compound);
        return m.find(skipSpaces(compound, i)) && m.start() == skipSpaces(compound, i)
                ? Double.parseDouble(m.group()) : null;
    }

    private static String quoted(String compound, String key) {
        int i = keyIndex(compound, key);
        if (i < 0) return null;
        int v = skipSpaces(compound, i);
        return v < compound.length() && (compound.charAt(v) == '"' || compound.charAt(v) == '\'')
                ? readQuoted(compound, v) : null;
    }
}
