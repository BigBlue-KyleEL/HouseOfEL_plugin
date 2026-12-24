package com.houseofel.fabric.weapons;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.slf4j.LoggerFactory;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * ducky's leek V2 as models with moving parts, and where every part is on every tick of every clip. Made by
 * tools/weapons/leek_v2/client_data.py from the scripts of the approved films; nothing in here is set by hand.
 * Units: 16 a block, +x his right, +y up, -z ahead. A part's place turns and moves points of the resting model.
 */
final class LeekArt {
    /** One model. A quad = normal, then x y z u v for top left, top right, bottom left, bottom right (seen from outside). */
    record Model(String texture, String[] bones, Vector3f[] pivots, int[] bone, float[] quads) {
        static final int SIZE = 23;

        int find(String name) {
            for (int i = 0; i < bones.length; i++) if (bones[i].equals(name)) return i;
            return -1;
        }
    }

    /** One part of one clip: a turn and a place per tick (a single one when it never moves). */
    record Track(float[] turn, float[] place) {
        private static int at(int tick, int length, int width) {
            return length == width ? 0 : Math.min(tick, length / width - 1) * width;
        }

        void turn(float t, Quaternionf to) {
            int i = (int) t, a = at(i, turn.length, 4), b = at(i + 1, turn.length, 4);
            to.set(turn[a], turn[a + 1], turn[a + 2], turn[a + 3]);
            if (a != b) to.slerp(new Quaternionf(turn[b], turn[b + 1], turn[b + 2], turn[b + 3]), t - i);
            to.normalize();
        }

        void place(float t, Vector3f to) {
            int i = (int) t, a = at(i, place.length, 3), b = at(i + 1, place.length, 3);
            to.set(place[a], place[a + 1], place[a + 2]);
            if (a != b) to.lerp(new Vector3f(place[b], place[b + 1], place[b + 2]), t - i);
        }
    }

    /** Quaver is: away, on his head, next to him (from the ground between his feet), in front of his eye. */
    static final int AWAY = 0, HEAD = 1, FREE = 2, EYE = 3;

    /** on, size: Quaver's carrier and size per tick. Leek parts are measured from the right arm (or the eye). */
    record Clip(String name, boolean own, boolean aura, boolean loop, int length, Track[] leek, byte[] on, float[] size, Track[] quaver) {
        /** Any running time as a tick of this clip: loops go round, the others hold their last frame. */
        float tick(float time) {
            if (!loop) return Math.clamp(time, 0, length);
            float t = time % length;
            return t < 0 ? t + length : t;
        }
    }

    /** The leek in front of his eye against the one others see; Quaver next to him, and in front of the eye. */
    static float OWN_SCALE = 1, QUAVER = 1.25f, QUAVER_OWN = .9f;
    static final Map<String, Model> MODELS = new HashMap<>();
    private static final Map<String, Clip> OUTSIDE = new HashMap<>(), OWN = new HashMap<>();

    private LeekArt() {
    }

    static boolean loaded() {
        return !OUTSIDE.isEmpty();
    }

    static Clip outside(String name) {
        return OUTSIDE.get(name);
    }

    static Clip own(String name) {
        return OWN.get(name);
    }

    static void load() {
        try (InputStream raw = LeekArt.class.getResourceAsStream("/assets/houseofel/leek_v2/leek.bin")) {
            if (raw == null) throw new IOException("leek.bin is not in this mod");
            read(new DataInputStream(new BufferedInputStream(raw)));
        } catch (IOException | RuntimeException e) {
            OUTSIDE.clear();                                  // without it the leek stays the normal item model
            LoggerFactory.getLogger("houseofel").error("ducky's leek could not be loaded, it stays a plain item", e);
        }
    }

    private static void read(DataInputStream in) throws IOException {
        if (in.readUnsignedByte() != 1) throw new IOException("leek.bin is of another version");
        OWN_SCALE = in.readFloat();
        QUAVER = in.readFloat();
        QUAVER_OWN = QUAVER * .72f;
        for (int m = in.readUnsignedByte(); m > 0; m--) {
            String name = in.readUTF(), texture = in.readUTF();
            String[] bones = new String[in.readUnsignedByte()];
            Vector3f[] pivots = new Vector3f[bones.length];
            for (int i = 0; i < bones.length; i++) {
                bones[i] = in.readUTF();
                pivots[i] = new Vector3f(in.readFloat(), in.readFloat(), in.readFloat());
            }
            int[] bone = new int[in.readUnsignedShort()];
            float[] quads = new float[bone.length * Model.SIZE];
            for (int q = 0, k = 0; q < bone.length; q++) {
                bone[q] = in.readUnsignedByte();
                for (int i = 0; i < Model.SIZE; i++) quads[k++] = in.readFloat();
            }
            MODELS.put(name, new Model(texture, bones, pivots, bone, quads));
        }
        for (int c = in.readUnsignedByte(); c > 0; c--) {
            String name = in.readUTF();
            boolean own = in.readUnsignedByte() != 0, aura = in.readUnsignedByte() != 0, loop = in.readUnsignedByte() != 0;
            int length = in.readUnsignedShort();
            Track[] leek = tracks(in, MODELS.get(aura ? "aura" : "leek").bones.length, length);
            byte[] on = new byte[length + 1];
            in.readFully(on);
            Track[] quaver = new Track[MODELS.get(aura ? "angel" : "quaver").bones.length];
            float[] size = shorts(in, length + 1, 1000);
            for (int i = 0; i < quaver.length; i++) quaver[i] = track(in, length);
            (own ? OWN : OUTSIDE).put(name, new Clip(name, own, aura, loop, length, leek, on, size, quaver));
        }
    }

    private static Track[] tracks(DataInputStream in, int n, int length) throws IOException {
        Track[] t = new Track[n];
        for (int i = 0; i < n; i++) t[i] = track(in, length);
        return t;
    }

    private static Track track(DataInputStream in, int length) throws IOException {
        float[] turn = shorts(in, (in.readUnsignedByte() != 0 ? 1 : length + 1) * 4, 32767);
        return new Track(turn, shorts(in, (in.readUnsignedByte() != 0 ? 1 : length + 1) * 3, 128));
    }

    private static float[] shorts(DataInputStream in, int n, float unit) throws IOException {
        float[] v = new float[n];
        for (int i = 0; i < n; i++) v[i] = in.readShort() / unit;
        return v;
    }
}
