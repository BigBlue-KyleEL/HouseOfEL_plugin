package com.houseofel.fabric.base;

import com.zigythebird.playeranimcore.animation.Animation;
import com.zigythebird.playeranimcore.animation.keyframe.BoneAnimation;
import com.zigythebird.playeranimcore.animation.keyframe.Keyframe;
import com.zigythebird.playeranimcore.animation.keyframe.KeyframeStack;
import org.redlance.mocha.parser.ast.Expression;
import org.redlance.mocha.parser.ast.FloatExpression;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Knees for the weapon clips (0.5.0). When Player Animation Library has loaded its clips, ours get the legs from Kyle's
 * weapon-legs.json (position, turn, bend per tick) in place of their own, and every arm, torso and head a clip poses is
 * told to be straight: an unkeyed bend would let the walk's elbow show under it. The clip files stay as they are.
 * No Minecraft classes, so that tools/base_movement/check.sh can run it on the library's own player.
 */
public final class ClipLegs {
    private static final Set<String> STRAIGHT = Set.of("torso", "head", "right_arm", "left_arm", "right_leg", "left_leg");

    private ClipLegs() {
    }

    /** Where a clip of the namespace houseofel is found in the leg file: {weapon, name}. Null: not a weapon clip. */
    public static String[] key(String clip) {
        if (clip.startsWith("v2_")) return new String[]{"scythe", clip};
        if (clip.startsWith("ducky_chop_hurt_")) return null;     // only differences, laid over the stance: they have no legs to stand on
        if (clip.startsWith("ducky_")) return new String[]{"leek", clip};
        if (clip.startsWith("hadal_")) return new String[]{"hadal", clip.substring(6)};
        if (clip.startsWith("kyuti_")) return new String[]{"wind", clip.substring(6)};
        if (clip.startsWith("nara_")) return new String[]{"bubbler", clip.substring(5)};
        return null;
    }

    /** The clip with knees. {@code missing} hears the name of a clip with legs of its own that the leg file does not fit. */
    public static Animation knees(Animation a, String clip, Consumer<String> missing) {
        Map<String, BoneAnimation> bones = new HashMap<>(a.boneAnimations());
        boolean legs = bones.containsKey("right_leg") || bones.containsKey("left_leg");
        String[] key = key(clip);
        if (legs && key != null) {
            float[] v = BaseTables.legs(key[0], key[1]);
            int ticks = Math.round(a.length());
            if (BaseTables.gait(key[0], key[1]) != null) {          // walks on our own stride: no legs in the clip
                bones.remove("right_leg");
                bones.remove("left_leg");
            } else if (v != null && BaseTables.legTicks(key[0], key[1]) == ticks) {
                bones.put("right_leg", leg(v, 0, ticks));
                bones.put("left_leg", leg(v, 7, ticks));
            } else {
                missing.accept(clip);
            }
        }
        for (String name : STRAIGHT) {
            BoneAnimation b = bones.get(name);
            if (b != null && b.bendKeyFrames().isEmpty()) {
                bones.put(name, new BoneAnimation(b.rotationKeyFrames(), b.positionKeyFrames(), b.scaleKeyFrames(), List.of(key(1, 0, 0))));
            }
        }
        return new Animation(a.data(), a.length(), a.loopType(), bones, a.keyFrames(), a.bones(), a.parents());
    }

    /** Rows of 14 numbers, from column {@code at}: in the library's space x is mirrored and angles are radians. */
    private static BoneAnimation leg(float[] v, int at, int ticks) {
        double[][] r = new double[ticks + 1][7];
        for (int t = 0; t <= ticks; t++) {
            for (int k = 0; k < 7; k++) r[t][k] = v[t * 14 + at + k];
            r[t][0] = -r[t][0];
            r[t][3] = -r[t][3];
            r[t][4] = -r[t][4];
            r[t][6] = -r[t][6];
            for (int k = 3; k < 7; k++) r[t][k] = Math.toRadians(r[t][k]);
            if (t > 0) for (int k = 3; k < 6; k++) r[t][k] = r[t - 1][k] + Math.IEEEremainder(r[t][k] - r[t - 1][k], 2 * Math.PI);
        }
        return new BoneAnimation(new KeyframeStack(line(r, 3), line(r, 4), line(r, 5)), new KeyframeStack(line(r, 0), line(r, 1), line(r, 2)),
                new KeyframeStack(), line(r, 6));
    }

    private static List<Keyframe> line(double[][] r, int k) {
        List<Keyframe> l = new ArrayList<>(r.length);
        for (int t = 0; t + 1 < r.length; t++) l.add(key(1, r[t][k], r[t + 1][k]));
        return l;
    }

    private static Keyframe key(float ticks, double from, double to) {
        return new Keyframe(ticks, value(from), value(to));
    }

    private static List<Expression> value(double v) {
        return List.of(FloatExpression.of((float) v));
    }
}
