package com.houseofel.fabric.weapons;

import com.houseofel.fabric.base.BaseMovement;
import com.houseofel.fabric.base.BaseTables;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * Narashi's Sunset Bubbler V2, all 42 clips (0.4.7): assets/houseofel/nara_clips.bin, made by tools/weapons/narashi_v2/java_clips.py
 * from the approved film. Per tick: her body, the staff in her hand, the staff's own moving parts, and the same for her own view.
 */
final class NaraClips {
    /** The turns of a pose. Head and arms in the body's frame, the staff in the right arm's; the rest in her space. */
    static final int BODY = 0, HEAD = 1, RIGHT_ARM = 2, LEFT_ARM = 3, RIGHT_LEG = 4, LEFT_LEG = 5, STAFF = 6, UP_BODY = 7,
            PARTS = 8, OWN_PARTS = 14, OWN = 20, TURNS = 21;
    /** Its places (units). UP_ = the body while the game moves her legs. */
    static final int HIP = 0, RIGHT_HIP = 1, LEFT_HIP = 2, STAFF_AT = 3, UP_HIP = 4, SHIFTS = 5, SIZES = 11, OWN_SHIFTS = 17, OWN_SIZES = 23,
            OWN_AT = 29, PLACES = 30;
    /** The staff's moving parts: crescent, lantern, its bubble, the golden one, two pieces of the tassel. */
    static final int PART_COUNT = 6;

    static final class Pose {
        final Quaternionf[] turn = new Quaternionf[TURNS];
        final Vector3f[] at = new Vector3f[PLACES];
        /** How far her knees are bent, degrees (back is negative, as in the leg file). */
        float rightBend, leftBend;

        Pose() {
            for (int i = 0; i < TURNS; i++) turn[i] = new Quaternionf();
            for (int i = 0; i < PLACES; i++) at[i] = new Vector3f();
        }

        /** Made of the very same turns and places: only for poses that nobody writes to. */
        private Pose(Pose o) {
            System.arraycopy(o.turn, 0, turn, 0, TURNS);
            System.arraycopy(o.at, 0, at, 0, PLACES);
        }

        Pose set(Pose o) {
            for (int i = 0; i < TURNS; i++) turn[i].set(o.turn[i]);
            for (int i = 0; i < PLACES; i++) at[i].set(o.at[i]);
            rightBend = o.rightBend;
            leftBend = o.leftBend;
            return this;
        }

        /** Goes {@code k} of the way from here to {@code to}, every turn the short way. */
        Pose toward(Pose to, float k) {
            if (k <= 0) return this;
            if (k >= 1) return set(to);
            for (int i = 0; i < TURNS; i++) turn[i].slerp(to.turn[i], k);
            for (int i = 0; i < PLACES; i++) at[i].lerp(to.at[i], k);
            rightBend += (to.rightBend - rightBend) * k;
            leftBend += (to.leftBend - leftBend) * k;
            return this;
        }
    }

    static final class Clip {
        String name;
        int ticks;
        /** loop; {@link #walks}: has a version for walking (her legs are the game's then); aimed: the arm follows where she looks. */
        boolean loop, walks, aimed;
        /** Ticks it takes to come in over the last one. */
        float soft;
        Pose[] poses;
        /** The same with knees (0.5.1, the leg file of the base movement): only the legs differ. Null: this clip has none. */
        Pose[] knees;

        void at(float t, Pose out) {
            float x = loop ? ((t % ticks) + ticks) % ticks : Math.clamp(t, 0, ticks);
            int i = Math.min((int) x, ticks - 1);
            Pose[] p = knees != null && BaseMovement.on() ? knees : poses;
            out.set(p[i]).toward(p[i + 1], x - i);
        }
    }

    private static final Map<String, Clip> CLIPS = new HashMap<>();
    /** How big the staff is in her own view; what each part hangs on (-1 = the staff) and the point it turns about. */
    static float ownSize;
    static final int[] HANGS = new int[PART_COUNT];
    static final Vector3f[] PIVOT = new Vector3f[PART_COUNT];
    /** Her own bubbles while she runs: x, y, z, drift x, drift y, life, width; and the one she blows while resting: tick, x, y, z. */
    static final float[][] RUNNING = new float[4][7];
    static float[][] blown = {};

    private NaraClips() {
    }

    static void load() {
        try (InputStream in = NaraClips.class.getResourceAsStream("/assets/houseofel/nara_clips.bin")) {
            read(new DataInputStream(new BufferedInputStream(in, 1 << 16)));
            if (BaseMovement.ready()) for (Clip c : CLIPS.values()) knees(c);
        } catch (IOException | RuntimeException e) {         // then the server's older poses stay
            CLIPS.clear();
            org.slf4j.LoggerFactory.getLogger("houseofel").error("Sunset Bubbler clips not loaded", e);
        }
    }

    /** The legs from the leg file; the clip file stays as it is. Turns and joints that do not change are shared. */
    private static void knees(Clip c) {
        if (BaseTables.gait("bubbler", c.name) != null) return;     // these stand on our own legs
        float[] v = BaseTables.legs("bubbler", c.name);
        if (v == null || BaseTables.legTicks("bubbler", c.name) != c.ticks) {
            BaseMovement.missing("nara_" + c.name);
            return;
        }
        c.knees = new Pose[c.ticks + 1];
        for (int t = 0, i = 0; t <= c.ticks; t++, i += 14) {
            Pose p = c.knees[t] = new Pose(c.poses[t]);
            p.turn[RIGHT_LEG] = turn(v, i + 3);
            p.at[RIGHT_HIP] = new Vector3f(HadalPose.RIGHT_LEG).add(v[i], v[i + 1], v[i + 2]);
            p.rightBend = v[i + 6];
            p.turn[LEFT_LEG] = turn(v, i + 10);
            p.at[LEFT_HIP] = new Vector3f(HadalPose.LEFT_LEG).add(v[i + 7], v[i + 8], v[i + 9]);
            p.leftBend = v[i + 13];
        }
    }

    private static Quaternionf turn(float[] v, int i) {
        return new Quaternionf().rotationZYX((float) Math.toRadians(v[i + 2]), (float) Math.toRadians(v[i + 1]), (float) Math.toRadians(v[i]));
    }

    static Clip get(String name) {
        return CLIPS.get(name);
    }

    private static void read(DataInputStream d) throws IOException {
        if (d.readInt() != 0x4E534331) throw new IOException("not a clip file");   // NSC1
        int n = d.readUnsignedShort();
        ownSize = d.readFloat();
        for (int i = 0; i < PART_COUNT; i++) {
            HANGS[i] = d.readByte();
            PIVOT[i] = new Vector3f(d.readFloat(), d.readFloat(), d.readFloat());
        }
        for (int k = 0; k < n; k++) {
            Clip c = new Clip();
            byte[] name = new byte[d.readUnsignedByte()];
            d.readFully(name);
            c.name = new String(name, java.nio.charset.StandardCharsets.UTF_8);
            c.ticks = d.readUnsignedShort();
            int flags = d.readUnsignedByte();
            c.loop = (flags & 1) != 0;
            c.walks = (flags & 2) != 0;
            c.aimed = (flags & 4) != 0;
            c.soft = d.readFloat();
            c.poses = new Pose[c.ticks + 1];
            for (int t = 0; t <= c.ticks; t++) {
                Pose p = c.poses[t] = new Pose();
                for (Quaternionf q : p.turn) q.set(d.readShort() / 32767f, d.readShort() / 32767f, d.readShort() / 32767f, d.readShort() / 32767f).normalize();
                for (Vector3f v : p.at) v.set(d.readShort() / 256f, d.readShort() / 256f, d.readShort() / 256f);
            }
            CLIPS.put(c.name, c);
        }
        for (float[] r : RUNNING) for (int i = 0; i < r.length; i++) r[i] = d.readFloat();
        blown = new float[d.readUnsignedByte()][4];
        for (float[] r : blown) for (int i = 0; i < r.length; i++) r[i] = d.readFloat();
    }
}
