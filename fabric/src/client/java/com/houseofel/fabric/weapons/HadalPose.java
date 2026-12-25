package com.houseofel.fabric.weapons;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * One moment of a Hadal Knell clip as joints, so two of them can be mixed without limbs coming off. His own space: player
 * pixels, feet at y 0, y up, he faces -z, his right is +x. {@link #body} and the legs turn in that space, head and arms in the
 * body's frame, the held anchor in the right arm's.
 */
final class HadalPose {
    static final Vector3f HIP = new Vector3f(0, 12, 0), NECK = new Vector3f(0, 24, 0), RIGHT_ARM = new Vector3f(5, 22, 0),
            LEFT_ARM = new Vector3f(-5, 22, 0), RIGHT_LEG = new Vector3f(1.9f, 12, 0), LEFT_LEG = new Vector3f(-1.9f, 12, 0);

    final Quaternionf body = new Quaternionf(), head = new Quaternionf(), rightArm = new Quaternionf(), leftArm = new Quaternionf(),
            rightLeg = new Quaternionf(), leftLeg = new Quaternionf(), anchor = new Quaternionf();
    final Vector3f hip = new Vector3f(HIP), rightHip = new Vector3f(RIGHT_LEG), leftHip = new Vector3f(LEFT_LEG), anchorAt = new Vector3f();
    /** The held anchor's place is known ({@link #anchor}, {@link #anchorAt}: its middle from the shoulder). */
    boolean held;
    /** The whole man turned to the right / tilted forward, degrees; how much he still looks where he looks. */
    float yaw, tilt, look = 1;
    /** 1 = the legs are the clip's, 0 = the game's. */
    float legs = 1;
    /** How far the clip's knees are bent, degrees (0 = the leg is straight, back is negative like in the leg file). */
    float rightBend, leftBend;

    HadalPose set(HadalPose o) {
        body.set(o.body);
        head.set(o.head);
        rightArm.set(o.rightArm);
        leftArm.set(o.leftArm);
        rightLeg.set(o.rightLeg);
        leftLeg.set(o.leftLeg);
        hip.set(o.hip);
        rightHip.set(o.rightHip);
        leftHip.set(o.leftHip);
        if (o.held) {
            anchor.set(o.anchor);
            anchorAt.set(o.anchorAt);
        }
        held = o.held;
        yaw = o.yaw;
        tilt = o.tilt;
        look = o.look;
        legs = o.legs;
        rightBend = o.rightBend;
        leftBend = o.leftBend;
        return this;
    }

    /** Goes {@code k} of the way from here to {@code to}. */
    HadalPose toward(HadalPose to, float k) {
        if (k <= 0) return this;
        upper(to, k);
        legs(to, k);
        yaw += (to.yaw - yaw) * k;
        tilt += (to.tilt - tilt) * k;
        look += (to.look - look) * k;
        legs += (to.legs - legs) * k;
        return this;
    }

    /** ... everything above the hips. */
    HadalPose upper(HadalPose to, float k) {
        body.slerp(to.body, k);
        head.slerp(to.head, k);
        rightArm.slerp(to.rightArm, k);
        leftArm.slerp(to.leftArm, k);
        if (to.held) {
            if (held) {
                anchor.slerp(to.anchor, k);
                anchorAt.lerp(to.anchorAt, k);
            } else {
                anchor.set(to.anchor);
                anchorAt.set(to.anchorAt);
            }
        }
        held = to.held;
        return this;
    }

    private void legs(HadalPose to, float k) {
        rightLeg.slerp(to.rightLeg, k);
        leftLeg.slerp(to.leftLeg, k);
        hip.lerp(to.hip, k);
        rightHip.lerp(to.rightHip, k);
        leftHip.lerp(to.leftHip, k);
        rightBend += (to.rightBend - rightBend) * k;
        leftBend += (to.leftBend - leftBend) * k;
    }
}
