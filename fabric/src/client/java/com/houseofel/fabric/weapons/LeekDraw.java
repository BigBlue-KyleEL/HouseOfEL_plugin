package com.houseofel.fabric.weapons;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Draws the parts of ducky's leek, its hologram and Quaver where {@link LeekV2} puts them. */
final class LeekDraw {
    /** Where one part is: turn, place and size. */
    static final class Spot {
        final Quaternionf turn = new Quaternionf();
        final Vector3f place = new Vector3f();
        float size = 1;

        Spot set(Spot o) {
            turn.set(o.turn);
            place.set(o.place);
            size = o.size;
            return this;
        }

        Spot lerp(Spot to, float w) {
            turn.slerp(to.turn, w);
            place.lerp(to.place, w);
            size += (to.size - size) * w;
            return this;
        }

        /** this, seen from outside a carrier that is itself turned and moved. */
        Spot in(Quaternionf turn, Vector3f place) {
            this.place.rotate(turn).add(place);
            this.turn.premul(turn);
            return this;
        }

        Matrix4f matrix() {
            return new Matrix4f().translationRotateScale(place, turn, size);
        }

        Vector3f at(float x, float y, float z) {
            return new Vector3f(x, y, z).mul(size).rotate(turn).add(place);
        }
    }

    private static final Map<String, RenderType> SOLID = new HashMap<>();
    /** The leek's middle: the hologram grows about it. */
    static final float MIDDLE = 4.6f;
    /** Lowest point and height of the model, for the band and the lines that climb the hologram. */
    private static final float LOW = 4.2f, HIGH = 20.2f, STEP = 1.25f, LINE = .32f;
    private static final float SEE = .34f, EDGE = .72f, EDGE_WIDE = .2f, BAR = 39;

    private LeekDraw() {
    }

    private static RenderType solid(String texture) {
        return SOLID.computeIfAbsent(texture, t -> RenderTypes.entityCutout(Identifier.fromNamespaceAndPath("houseofel", "textures/leek_v2/" + t + ".png")));
    }

    /** Block light at least this high: things of his that shine a little by themselves. */
    static int glow(int light, int level) {
        int block = (light >> 4) & 15, sky = (light >> 20) & 15;
        return Math.max(block, level) << 4 | sky << 20;
    }

    /**
     * shine: 0 = shaded like anything else, 1 = as bright as a face pointing up from every side. up: which way is up here
     * (the game's model stands on its head).
     */
    static void model(LeekArt.Model m, Spot[] at, PoseStack stack, SubmitNodeCollector collector, int light, int color, float shine, int up) {
        model(m, m.texture(), ALL, at, stack, collector, light, color, shine, up);
    }

    /** Every part. */
    static final int ALL = -1;

    /** Only these parts of it (bit = part), and with this texture. */
    static void model(LeekArt.Model m, String texture, int parts, Spot[] at, PoseStack stack, SubmitNodeCollector collector, int light, int color, float shine, int up) {
        if (parts == 0) return;
        Matrix4f[] place = matrices(at);
        Quaternionf[] turn = turns(at);
        collector.submitCustomGeometry(stack, solid(texture), (pose, out) -> {
            float[] q = m.quads();
            Vector3f v = new Vector3f(), n = new Vector3f();
            for (int i = 0, k = 0; i < m.bone().length; i++, k += LeekArt.Model.SIZE) {
                int b = m.bone()[i];
                if (parts != ALL && (parts >> b & 1) == 0) continue;
                n.set(q[k], q[k + 1], q[k + 2]).rotate(turn[b]).mul(1 - shine).add(0, up * shine, 0).normalize();
                for (int c : CORNERS) {
                    int o = k + 3 + c * 5;
                    place[b].transformPosition(q[o], q[o + 1], q[o + 2], v);
                    out.addVertex(pose, v.x, v.y, v.z).setColor(color).setUv(q[o + 3], q[o + 4]).setOverlay(OverlayTexture.NO_OVERLAY)
                            .setLight(light).setNormal(pose, n.x, n.y, n.z);
                }
            }
        });
    }

    /** Little lightning running over the plasma leek: a new pair every tick and a half, now and then none. */
    static void crackle(int lines, Spot leek, float now, PoseStack stack, SubmitNodeCollector collector, int up) {
        LeekArt.Model m = LeekArt.MODELS.get("bolts");
        int pairs = m.bones().length / 2, k = Math.floorMod((int) Math.floor(now / 1.5f) * 7, pairs + 3);
        if (k >= pairs) return;
        Spot[] at = new Spot[m.bones().length];
        java.util.Arrays.fill(at, leek);
        model(m, m.texture(), (lines > 1 ? 3 : 1) << 2 * k, at, stack, collector, 0xF000F0, -1, 1, up);
    }

    private static final int[] CORNERS = {0, 2, 3, 1};

    private static Matrix4f[] matrices(Spot[] at) {
        Matrix4f[] m = new Matrix4f[at.length];
        for (int i = 0; i < m.length; i++) m[i] = at[i].matrix();
        return m;
    }

    private static Quaternionf[] turns(Spot[] at) {
        Quaternionf[] t = new Quaternionf[at.length];
        for (int i = 0; i < t.length; i++) t[i] = new Quaternionf(at[i].turn);
        return t;
    }

    /** A face of the hologram: corners in view, their share of the light, and how far off it is. */
    private record Face(float[] v, float far) {
    }

    /**
     * The hologram: a bigger, see-through copy of the leek. First the real leek once more, invisible and half a block
     * nearer, so hardly anything shows over it; then the faces towards the eye, nearest first; then, behind them, the
     * back of a slightly thicker copy, which leaves a bright edge all around.
     */
    static void hologram(LeekArt.Model m, Spot[] real, Spot[] at, float strength, float time, PoseStack stack, SubmitNodeCollector collector) {
        if (strength <= .02f) return;
        Matrix4f[] realAt = matrices(real), holoAt = matrices(at);
        Quaternionf[] realTurn = turns(real), holoTurn = turns(at);
        int roots = m.find("roots"), halo = m.find("halo");
        PoseStack flat = new PoseStack();                     // corners are worked out here, in view
        Matrix4f view = new Matrix4f(stack.last().pose());
        collector.submitCustomGeometry(flat, LeekGlow.HOLOGRAM, (pose, out) -> {
            List<Face> mask = new ArrayList<>(), front = new ArrayList<>(1024), back = new ArrayList<>(1024);
            float[] q = m.quads();
            Vector3f n = new Vector3f();
            Vector3f[] c = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
            float glow = SEE * (1 + .12f * (float) Math.sin(2 * Math.PI * time / BAR)), band = time % BAR / BAR * 30 - 4, climb = time * .11f % STEP;
            for (int i = 0, k = 0; i < m.bone().length; i++, k += LeekArt.Model.SIZE) {
                int b = m.bone()[i];
                corners(q, k, realAt[b], view, c, 0);
                normal(q, k, realTurn[b], view, n);
                if (n.dot(c[0]) < 0) {
                    float[] f = new float[24];
                    for (int j = 0; j < 4; j++) {
                        float d = c[j].length(), near = Math.max(.5f, (d - .5f) / Math.max(d, .01f));
                        put(f, j, c[j].x * near, c[j].y * near, c[j].z * near, 0, 0, 0);
                    }
                    mask.add(new Face(f, 0));
                }
                if (b == roots || b == halo) continue;
                normal(q, k, holoTurn[b], view, n);
                corners(q, k, holoAt[b], view, c, 0);
                if (n.dot(c[0]) < 0) {
                    front(q, k, c, front, glow, band, climb, strength);
                } else {
                    corners(q, k, holoAt[b], view, c, EDGE_WIDE / 1.5f);
                    float[] f = new float[24];
                    for (int j = 0; j < 4; j++) {
                        int o = k + 3 + j * 5;
                        put(f, j, c[j].x, c[j].y, c[j].z, q[o + 3], q[o + 4], EDGE * root(q[o + 1]) * strength);
                    }
                    back.add(new Face(f, far(c)));
                }
            }
            front.sort(Comparator.comparingDouble(Face::far));
            back.sort(Comparator.comparingDouble(Face::far));
            write(mask, pose, out);
            write(front, pose, out);
            write(back, pose, out);
        });
    }

    private static float far(Vector3f[] c) {
        return new Vector3f(c[0]).add(c[1]).add(c[2]).add(c[3]).lengthSquared();
    }

    private static void put(float[] f, int j, float x, float y, float z, float u, float v, float alpha) {
        int o = j * 6;
        f[o] = x;
        f[o + 1] = y;
        f[o + 2] = z;
        f[o + 3] = u;
        f[o + 4] = v;
        f[o + 5] = alpha;
    }

    /** The four corners in view, pushed out by "grow" units along the face and away from it. */
    private static void corners(float[] q, int k, Matrix4f at, Matrix4f view, Vector3f[] c, float grow) {
        Vector3f mid = new Vector3f();
        for (int j = 0; j < 4; j++) {
            int o = k + 3 + j * 5;
            c[j].set(q[o], q[o + 1], q[o + 2]);
            mid.add(c[j]);
        }
        mid.div(4);
        for (Vector3f v : c) {
            if (grow > 0) {
                float x = v.x - mid.x, y = v.y - mid.y, z = v.z - mid.z;
                v.add(Math.signum(Math.abs(x) < .01f ? 0 : x) * grow, Math.signum(Math.abs(y) < .01f ? 0 : y) * grow, Math.signum(Math.abs(z) < .01f ? 0 : z) * grow);
                v.add(q[k] * grow, q[k + 1] * grow, q[k + 2] * grow);
            }
            at.transformPosition(v);
            view.transformPosition(v);
        }
    }

    private static void normal(float[] q, int k, Quaternionf turn, Matrix4f view, Vector3f n) {
        view.transformDirection(n.set(q[k], q[k + 1], q[k + 2]).rotate(turn));
    }

    /** Below his fist it fades to a third. */
    private static float root(float y) {
        return .35f + .65f * Math.clamp((y + 3.5f) / 6, 0, 1);
    }

    private static float share(float y, boolean line, float glow, float band) {
        float h = y + LOW;
        return Math.clamp((glow * (line ? 1.5f : 1) + .3f * Math.clamp(1 - Math.abs(h - band) / 1.7f, 0, 1)) * root(y), 0, 1);
    }

    /** One face towards the eye, cut where the fine lines run so they stay sharp. */
    private static void front(float[] q, int k, Vector3f[] c, List<Face> to, float glow, float band, float climb, float strength) {
        float[] y = new float[4];
        for (int j = 0; j < 4; j++) y[j] = q[k + 3 + j * 5 + 1];
        boolean down = Math.abs(y[0] - y[2]) >= Math.abs(y[0] - y[1]);       // the lines cross it from top to bottom, or from side to side
        int a0 = 0, b0 = down ? 1 : 2, a1 = down ? 2 : 1, b1 = 3;            // a0-b0 one end, a1-b1 the other
        float h0 = (y[a0] + y[b0]) / 2 + LOW, h1 = (y[a1] + y[b1]) / 2 + LOW, from = 0, far = far(c);
        List<Float> cuts = new ArrayList<>();
        if (Math.abs(h1 - h0) > .05f) {
            float lo = Math.min(h0, h1), hi = Math.max(h0, h1);
            for (int i = (int) Math.floor((lo - climb) / STEP) - 1; ; i++) {
                float s = i * STEP + climb;
                if (s > hi) break;
                if (s > lo + .02f && s < hi - .02f) cuts.add((s - h0) / (h1 - h0));
                if (s + LINE > lo + .02f && s + LINE < hi - .02f) cuts.add((s + LINE - h0) / (h1 - h0));
            }
            cuts.sort(null);
        }
        cuts.add(1f);
        for (float till : cuts) {
            float mid = h0 + (h1 - h0) * (from + till) / 2 - climb, in = mid - (float) Math.floor(mid / STEP) * STEP;
            boolean line = in < LINE;
            float[] f = new float[24];
            corner(f, a0, q, k, c, y, a0, a1, from, line, glow, band, strength);
            corner(f, b0, q, k, c, y, b0, b1, from, line, glow, band, strength);
            corner(f, a1, q, k, c, y, a0, a1, till, line, glow, band, strength);
            corner(f, b1, q, k, c, y, b0, b1, till, line, glow, band, strength);
            to.add(new Face(f, far));
            from = till;
        }
    }

    private static void corner(float[] f, int j, float[] q, int k, Vector3f[] c, float[] y, int a, int b, float w, boolean line, float glow, float band, float strength) {
        int o = k + 3 + a * 5, p = k + 3 + b * 5;
        put(f, j, c[a].x + (c[b].x - c[a].x) * w, c[a].y + (c[b].y - c[a].y) * w, c[a].z + (c[b].z - c[a].z) * w,
                q[o + 3] + (q[p + 3] - q[o + 3]) * w, q[o + 4] + (q[p + 4] - q[o + 4]) * w, share(y[a] + (y[b] - y[a]) * w, line, glow, band) * strength);
    }

    private static void write(List<Face> faces, PoseStack.Pose pose, VertexConsumer out) {
        for (Face face : faces) {
            float[] f = face.v;
            for (int c : CORNERS) {
                int o = c * 6;
                out.addVertex(pose, f[o], f[o + 1], f[o + 2]).setColor(1f, 1f, 1f, Math.min(1, f[o + 5])).setUv(f[o + 3], f[o + 4])
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0, 1, 0);
            }
        }
    }
}
