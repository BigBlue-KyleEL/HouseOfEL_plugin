package com.houseofel.fabric.weapons;

import com.houseofel.fabric.base.BaseMovement;
import com.houseofel.fabric.base.BaseTables;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import com.mojang.blaze3d.vertex.PoseStack;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * Kyle's Hadal Knell, all his moves (0.4.5): assets/houseofel/hadal_clips.bin, made by tools/weapons/hadal_clips/build.py
 * from his finished performances. Every joint per tick as a quaternion: in between it turns the short way, whatever the angle.
 */
final class HadalClips {
    static final int ONCE = 0, LOOP = 1, HOLD = 2;
    /** Whole-body turn: as he stands / round with the anchor / facing a direction / the clip's own / coasting back to the front. */
    static final int STAND = 0, ROUND = 1, FACE = 2, OWN = 3, COAST = 4;
    /** Legs: always the clip's / only while he stands / the game's / the clip's steps at his real pace. */
    static final int ALWAYS = 0, STILL = 1, GAME = 2, GAIT = 3;

    static final class Clip {
        String name;
        int ticks, plays, turn, legs, free;
        boolean held;
        HadalPose[] poses;
        /** The same with Kyle's knees (0.5.0, weapon-legs.json): only the legs differ. Null: this clip has none. */
        HadalPose[] knees;
        /** Per tick: how much of the way to the given direction, and the clip's own turn (degrees to the right). */
        float[] gain, own;

        /** The pose at {@code t} ticks (a loop goes round, the others stay on their last tick). */
        void at(float t, HadalPose out) {
            float x = clamp(t);
            int i = Math.min((int) x, ticks - 1);
            HadalPose[] p = knees != null && BaseMovement.on() ? knees : poses;
            out.set(p[i]).toward(p[i + 1], x - i);
        }

        float clamp(float t) {
            if (plays == LOOP) return ((t % ticks) + ticks) % ticks;
            return Math.clamp(t, 0, ticks);
        }

        float gain(float t) {
            return line(gain, t);
        }

        float own(float t) {
            return line(own, t);
        }

        private float line(float[] v, float t) {
            float x = clamp(t);
            int i = Math.min((int) x, ticks - 1);
            return v[i] + (v[i + 1] - v[i]) * (x - i);
        }
    }

    private static final Map<String, Clip> CLIPS = new HashMap<>();
    /** What the pack's held anchor does to the model (its display transform), undone: [0] at his side, [1] while he charges. */
    private static final Matrix4f[] UNPLACED = new Matrix4f[2];

    private HadalClips() {
    }

    static void load() {
        try (InputStream in = HadalClips.class.getResourceAsStream("/assets/houseofel/hadal_clips.bin")) {
            read(new DataInputStream(new BufferedInputStream(in)));
            if (BaseMovement.ready()) for (Clip c : CLIPS.values()) knees(c);
        } catch (IOException | RuntimeException e) {         // then the poses from before 0.4.5 stay
            CLIPS.clear();
            org.slf4j.LoggerFactory.getLogger("houseofel").error("Hadal Knell clips not loaded", e);
        }
    }

    /** Merges the legs from Kyle's leg file; the clip file stays as it is. */
    private static void knees(Clip c) {
        if (c.legs == GAME || BaseTables.gait("hadal", c.name) != null) return;     // these stand on our own legs
        float[] v = BaseTables.legs("hadal", c.name);
        if (v == null || BaseTables.legTicks("hadal", c.name) != c.ticks) {
            BaseMovement.missing("hadal_" + c.name);
            return;
        }
        c.knees = new HadalPose[c.ticks + 1];
        for (int t = 0, i = 0; t <= c.ticks; t++, i += 14) {
            HadalPose p = c.knees[t] = new HadalPose().set(c.poses[t]);
            p.rightHip.set(HadalPose.RIGHT_LEG).add(v[i], v[i + 1], v[i + 2]);
            turn(p.rightLeg, v, i + 3);
            p.rightBend = v[i + 6];
            p.leftHip.set(HadalPose.LEFT_LEG).add(v[i + 7], v[i + 8], v[i + 9]);
            turn(p.leftLeg, v, i + 10);
            p.leftBend = v[i + 13];
        }
    }

    private static void turn(Quaternionf q, float[] v, int i) {
        q.rotationZYX((float) Math.toRadians(v[i + 2]), (float) Math.toRadians(v[i + 1]), (float) Math.toRadians(v[i]));
    }

    static Clip get(String name) {
        return CLIPS.get(name);
    }

    static Matrix4f unplaced(boolean charging) {
        return UNPLACED[charging ? 1 : 0];
    }

    private static void read(DataInputStream d) throws IOException {
        if (d.readInt() != 0x484B4331) throw new IOException("not a clip file");   // HKC1
        for (int i = 0; i < 2; i++) {
            Vector3f turn = vec(d), move = vec(d).div(16), scale = vec(d);
            PoseStack s = new PoseStack();
            new ItemTransform(turn, move, scale).apply(false, s.last());
            UNPLACED[i] = new Matrix4f(s.last().pose()).invert();
        }
        int n = d.readUnsignedShort();
        for (int k = 0; k < n; k++) {
            Clip c = new Clip();
            byte[] name = new byte[d.readUnsignedByte()];
            d.readFully(name);
            c.name = new String(name, java.nio.charset.StandardCharsets.UTF_8);
            c.ticks = d.readUnsignedShort();
            c.plays = d.readUnsignedByte();
            c.turn = d.readUnsignedByte();
            c.legs = d.readUnsignedByte();
            c.free = d.readByte();
            c.held = d.readByte() != 0;
            c.poses = new HadalPose[c.ticks + 1];
            c.gain = new float[c.ticks + 1];
            c.own = new float[c.ticks + 1];
            for (int t = 0; t <= c.ticks; t++) {
                HadalPose p = c.poses[t] = new HadalPose();
                quat(d, p.body);
                place(d, p.hip);
                quat(d, p.head);
                quat(d, p.rightArm);
                quat(d, p.leftArm);
                quat(d, p.rightLeg);
                place(d, p.rightHip);
                quat(d, p.leftLeg);
                place(d, p.leftHip);
                p.held = c.held;
                if (c.held) {
                    quat(d, p.anchor);
                    place(d, p.anchorAt);
                }
                c.gain[t] = d.readFloat();
                c.own[t] = d.readFloat();
            }
            CLIPS.put(c.name, c);
        }
    }

    private static Vector3f vec(DataInputStream d) throws IOException {
        return new Vector3f(d.readFloat(), d.readFloat(), d.readFloat());
    }

    private static void quat(DataInputStream d, Quaternionf q) throws IOException {
        q.set(d.readShort() / 32767f, d.readShort() / 32767f, d.readShort() / 32767f, d.readShort() / 32767f).normalize();
    }

    private static void place(DataInputStream d, Vector3f v) throws IOException {
        v.set(d.readShort() / 256f, d.readShort() / 256f, d.readShort() / 256f);
    }
}
