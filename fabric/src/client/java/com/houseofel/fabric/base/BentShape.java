package com.houseofel.fabric.base;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayDeque;
import java.util.Arrays;

/**
 * A bent limb as Bendable Cuboids draws it, kept for the next player and the next frame. That mod works out some 220 small faces
 * for every limb of every player in every frame; but all players share the same limbs, and a knee bent by 40 degrees always looks
 * the same. So each half degree is worked out once and only turned and moved into place after that (KneesMixin).
 */
public final class BentShape implements VertexConsumer {
    /** Steps a degree is cut into: at the foot half a degree is 1/20 of a skin pixel. */
    private static final int STEPS = 2;
    /** Shapes kept, about 20 KB each. The oldest goes first. */
    private static final int KEPT = 1500;
    private static final ArrayDeque<Runnable> OLD = new ArrayDeque<>();

    /** Four corners x y z u v, then the way the face looks. */
    private static final int FACE = 23;
    private float[] faces = new float[FACE * 256];
    private int corner;

    public static float step(float bend) {
        return (float) Math.toRadians(Math.round(Math.toDegrees(bend) * STEPS) / (double) STEPS);
    }

    public static int index(float bend) {
        return Math.round((float) Math.toDegrees(bend) * STEPS);
    }

    /** A new shape has been put away; {@code forget} takes it out again when there are too many. */
    public static void kept(Runnable forget) {
        OLD.add(forget);
        if (OLD.size() > KEPT) OLD.poll().run();
    }

    public float[] done() {
        return Arrays.copyOf(faces, corner / 4 * FACE);
    }

    @Override
    public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
        int i = corner / 4 * FACE, k = i + corner % 4 * 5;
        if (i + FACE > faces.length) faces = Arrays.copyOf(faces, faces.length * 2);
        faces[k] = x;
        faces[k + 1] = y;
        faces[k + 2] = z;
        faces[k + 3] = u;
        faces[k + 4] = v;
        faces[i + 20] = nx;
        faces[i + 21] = ny;
        faces[i + 22] = nz;
        corner++;
    }

    public static void draw(float[] f, PoseStack.Pose pose, VertexConsumer to, int light, int overlay, int color) {
        Matrix4f m = pose.pose();
        Matrix3f n = pose.normal();
        float a = m.m00(), b = m.m01(), c = m.m02(), d = m.m10(), e = m.m11(), g = m.m12(), h = m.m20(), i = m.m21(), j = m.m22(), x0 = m.m30(), y0 = m.m31(), z0 = m.m32();
        for (int q = 0; q < f.length; q += FACE) {
            float x = f[q + 20], y = f[q + 21], z = f[q + 22];
            float nx = n.m00() * x + n.m10() * y + n.m20() * z, ny = n.m01() * x + n.m11() * y + n.m21() * z, nz = n.m02() * x + n.m12() * y + n.m22() * z;
            for (int k = q; k < q + 20; k += 5) {
                x = f[k];
                y = f[k + 1];
                z = f[k + 2];
                to.addVertex(a * x + d * y + h * z + x0, b * x + e * y + i * z + y0, c * x + g * y + j * z + z0, color, f[k + 3], f[k + 4], overlay, light, nx, ny, nz);
            }
        }
    }

    // ---- the rest of a consumer is never asked for here
    private static UnsupportedOperationException no() {
        return new UnsupportedOperationException("a bent limb is only drawn as whole corners");
    }

    @Override public VertexConsumer addVertex(float x, float y, float z) { throw no(); }
    @Override public VertexConsumer setColor(int r, int g, int b, int a) { throw no(); }
    @Override public VertexConsumer setColor(int color) { throw no(); }
    @Override public VertexConsumer setUv(float u, float v) { throw no(); }
    @Override public VertexConsumer setUv1(int u, int v) { throw no(); }
    @Override public VertexConsumer setUv2(int u, int v) { throw no(); }
    @Override public VertexConsumer setUv3(float u, float v) { throw no(); }
    @Override public VertexConsumer setNormal(float x, float y, float z) { throw no(); }
    @Override public VertexConsumer setLineWidth(float w) { throw no(); }
}
