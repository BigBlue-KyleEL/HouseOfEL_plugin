package com.houseofel.blueprint;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.zip.GZIPInputStream;

/**
 * One build's whole design box, from share-sync: plugins/HEL-Blueprint/designs/&lt;tile&gt;.design.json.gz, written by
 * Plugin-Source/tools/holoprint/share-diff.py (design_doc):
 * {"format": 1, "tile": id, "origin": [x, y, z], "size": [sx, sy, sz],
 *  "palette": [null, "&lt;normalised state&gt;", ...], "encoding": "u16le"|"u32le", "indices": base64}
 * One palette index per cell, cells in order y, then z, then x ((y * sz + z) * sx + x). Palette entry 0 (null) =
 * not part of any schematic region, never compared. States are already normalised ({@link StateNorm}) and already
 * rotated/mirrored the way the share is placed, so the box is world-aligned.
 */
final class Design {

    final int ox;
    final int oy;
    final int oz;
    final int sx;
    final int sy;
    final int sz;
    private final String[] palette;
    /** Palette index per cell. */
    private final int[] cells;
    /** Palette index of minecraft:air, or -1. */
    private final int air;

    Design(int ox, int oy, int oz, int sx, int sy, int sz, String[] palette, int[] cells) {
        if (sx <= 0 || sy <= 0 || sz <= 0 || (long) sx * sy * sz != cells.length) {
            throw new IllegalArgumentException("size " + sx + "x" + sy + "x" + sz + " doesn't match " + cells.length + " cells");
        }
        this.ox = ox;
        this.oy = oy;
        this.oz = oz;
        this.sx = sx;
        this.sy = sy;
        this.sz = sz;
        this.palette = palette;
        this.cells = cells;
        int a = -1;
        for (int i = 0; i < palette.length; i++) {
            if (StateNorm.AIR.equals(palette[i])) {
                a = i;
            }
        }
        this.air = a;
        for (int c : cells) {
            if (c < 0 || c >= palette.length) {
                throw new IllegalArgumentException("cell index " + c + " outside the palette (" + palette.length + ")");
            }
        }
    }

    boolean contains(int x, int y, int z) {
        return x >= ox && x < ox + sx && y >= oy && y < oy + sy && z >= oz && z < oz + sz;
    }

    /** The design's normalised state at this world block, or null (outside the box, or not part of any region). */
    String at(int x, int y, int z) {
        if (!contains(x, y, z)) {
            return null;
        }
        return palette[cells[((y - oy) * sz + (z - oz)) * sx + (x - ox)]];
    }

    boolean isAir(String state) {
        return StateNorm.AIR.equals(state);
    }

    int paletteSize() {
        return palette.length;
    }

    // ------------------------------------------------------------------ file

    static Design read(Path file) throws IOException {
        try (InputStream in = new GZIPInputStream(Files.newInputStream(file));
             Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return parse(JsonParser.parseReader(r).getAsJsonObject());
        }
    }

    static Design parse(JsonObject o) {
        int format = o.has("format") ? o.get("format").getAsInt() : 1;
        if (format != 1) {
            throw new IllegalArgumentException("design format " + format + " (this plugin reads 1)");
        }
        int[] origin = triple(o, "origin");
        int[] size = triple(o, "size");
        JsonArray pal = o.getAsJsonArray("palette");
        String[] palette = new String[pal.size()];
        for (int i = 0; i < palette.length; i++) {
            JsonElement e = pal.get(i);
            palette[i] = e == null || e.isJsonNull() ? null : e.getAsString();
        }
        String enc = o.get("encoding").getAsString();
        ByteBuffer raw = ByteBuffer.wrap(Base64.getDecoder().decode(o.get("indices").getAsString())).order(ByteOrder.LITTLE_ENDIAN);
        int width = switch (enc) {
            case "u16le" -> 2;
            case "u32le" -> 4;
            default -> throw new IllegalArgumentException("unknown encoding " + enc);
        };
        int n = raw.remaining() / width;
        int[] cells = new int[n];
        for (int i = 0; i < n; i++) {
            cells[i] = width == 2 ? Short.toUnsignedInt(raw.getShort()) : raw.getInt();
        }
        return new Design(origin[0], origin[1], origin[2], size[0], size[1], size[2], palette, cells);
    }

    /** The file format share-diff writes (used by tests and for round trips). */
    JsonObject toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("format", 1);
        o.add("origin", arr(ox, oy, oz));
        o.add("size", arr(sx, sy, sz));
        JsonArray pal = new JsonArray();
        for (String p : palette) {
            pal.add(p);
        }
        o.add("palette", pal);
        boolean small = palette.length <= 0xFFFF;
        ByteBuffer raw = ByteBuffer.allocate(cells.length * (small ? 2 : 4)).order(ByteOrder.LITTLE_ENDIAN);
        for (int c : cells) {
            if (small) {
                raw.putShort((short) c);
            } else {
                raw.putInt(c);
            }
        }
        o.addProperty("encoding", small ? "u16le" : "u32le");
        o.addProperty("indices", Base64.getEncoder().encodeToString(raw.array()));
        return o;
    }

    private static JsonArray arr(int a, int b, int c) {
        JsonArray x = new JsonArray();
        x.add(a);
        x.add(b);
        x.add(c);
        return x;
    }

    private static int[] triple(JsonObject o, String key) {
        JsonArray a = o.getAsJsonArray(key);
        if (a == null || a.size() != 3) {
            throw new IllegalArgumentException("\"" + key + "\" must be [x, y, z]");
        }
        return new int[]{a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt()};
    }
}
