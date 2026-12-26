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
 * KyutiCorgi's Wind Staff V2, all 24 clips (0.5.2): assets/houseofel/kyuti_clips.bin, made by tools/weapons/kyuti_v2/kjava.py
 * from the approved film. Per tick: her body, the staff in her hand, the staff's own moving parts, how fast its pinwheel turns, and the
 * same for her own view (that staff is the mirrored one).
 */
final class WindClips {
    /** The turns of a pose. Head and arms in the body's frame, the staff in the right arm's; the rest in her space. */
    static final int BODY = 0, HEAD = 1, RIGHT_ARM = 2, LEFT_ARM = 3, RIGHT_LEG = 4, LEFT_LEG = 5, STAFF = 6, UP_BODY = 7, PARTS = 8;
    /** The staff's moving parts: both halves of the wing, ten feathers, three long plumes, and last the pinwheel (it has no turn here). */
    static final int PART_COUNT = 28, WHEEL = PART_COUNT - 1, OWN_PARTS = PARTS + WHEEL, OWN = OWN_PARTS + WHEEL, TURNS = OWN + 1;
    /** Its places (units). UP_ = the body while the game moves her legs; FOLD = the hidden half of the wing slides out. */
    static final int HIP = 0, RIGHT_HIP = 1, LEFT_HIP = 2, STAFF_AT = 3, UP_HIP = 4, FOLD = 5, OWN_FOLD = 6, OWN_AT = 7, PLACES = 8;
    /** The part that {@link #FOLD} moves. */
    static final int WING2 = 1;

    static final class Pose {
        final Quaternionf[] turn = new Quaternionf[TURNS];
        final Vector3f[] at = new Vector3f[PLACES];
        /** How far her knees are bent, degrees (back is negative, as in the leg file). */
        float rightBend, leftBend;
        /** Degrees the pinwheel turns in a tick. */
        float spin;

        Pose() {
            for (int i = 0; i < TURNS; i++) turn[i] = new Quaternionf();
            for (int i = 0; i < PLACES; i++) at[i] = new Vector3f();
        }

        /** Made of the very same turns and places: only for poses that nobody writes to. */
        private Pose(Pose o) {
            System.arraycopy(o.turn, 0, turn, 0, TURNS);
            System.arraycopy(o.at, 0, at, 0, PLACES);
            spin = o.spin;
        }

        Pose set(Pose o) {
            for (int i = 0; i < TURNS; i++) turn[i].set(o.turn[i]);
            for (int i = 0; i < PLACES; i++) at[i].set(o.at[i]);
            rightBend = o.rightBend;
            leftBend = o.leftBend;
            spin = o.spin;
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
            spin += (to.spin - spin) * k;
            return this;
        }
    }

    static final class Clip {
        String name;
        int ticks;
        boolean loop;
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

    private WindClips() {
    }

    static void load() {
        try (InputStream in = WindClips.class.getResourceAsStream("/assets/houseofel/kyuti_clips.bin")) {
            read(new DataInputStream(new BufferedInputStream(in, 1 << 16)));
            if (BaseMovement.ready()) for (Clip c : CLIPS.values()) knees(c);
        } catch (IOException | RuntimeException e) {         // then the server's older poses stay
            CLIPS.clear();
            org.slf4j.LoggerFactory.getLogger("houseofel").error("Wind Staff clips not loaded", e);
        }
    }

    /** The legs from the leg file; the clip file stays as it is. Turns and joints that do not change are shared. */
    private static void knees(Clip c) {
        if (BaseTables.gait("wind", c.name) != null) return;     // these stand on our own legs
        float[] v = BaseTables.legs("wind", c.name);
        if (v == null || BaseTables.legTicks("wind", c.name) != c.ticks) {
            BaseMovement.missing("kyuti_" + c.name);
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
        if (d.readInt() != 0x57534331) throw new IOException("not a clip file");   // WSC1
        int n = d.readUnsignedShort();
        ownSize = d.readFloat();
        if (d.readUnsignedByte() != PART_COUNT) throw new IOException("another staff");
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
            c.loop = d.readUnsignedByte() != 0;
            c.soft = d.readFloat();
            c.poses = new Pose[c.ticks + 1];
            for (int t = 0; t <= c.ticks; t++) {
                Pose p = c.poses[t] = new Pose();
                for (Quaternionf q : p.turn) q.set(d.readShort() / 32767f, d.readShort() / 32767f, d.readShort() / 32767f, d.readShort() / 32767f).normalize();
                for (Vector3f v : p.at) v.set(d.readShort() / 256f, d.readShort() / 256f, d.readShort() / 256f);
                p.spin = d.readShort() / 64f;
            }
            CLIPS.put(c.name, c);
        }
    }
}
