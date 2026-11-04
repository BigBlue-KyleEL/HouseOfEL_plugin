package com.houseofel.fabric.weapons;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The Eclipse's aura on Java (Kyle 2026-11-04: "add the particle effects on the scythe"), drawn with the held scythe so
 * it follows the blade exactly (in the hands, during swings, on the back). Same design as the approved Bedrock aura
 * (tools/add_eclipse_fx.py): three rings of small 3D void cubes around the orb (a disk across the shaft and two rings
 * along it, spinning about the shaft at 90 / -45 / 135 deg/s) and three shells of tiny cubes streaming into the orb
 * (0.6 s loop, phases 0 / 0.2 / 0.4 s), using the same four void swatches (assets/houseofel/textures/fx/aura.png).
 *
 * Frame: the item frame right before the scythe is drawn (lower grip at the origin, shaft along +z, model X = -x,
 * model Z = +y). Ring centre = the shaft axis at the orb's height, 1.731 blocks up the shaft (as Bedrock's RC).
 * Sizes: Bedrock geometry px * (1.4286 / 16) blocks.
 */
final class EclipseAura {
    static final Identifier TEX = Identifier.fromNamespaceAndPath("houseofel", "textures/fx/aura.png");
    private static final RenderType TYPE = RenderTypes.entityCutout(TEX);
    private static final float GEO = 1.4286f / 16f;
    private static final Vector3f CENTRE = new Vector3f(0, 0, 1.73112f);
    private static final float[] SPIN = {90, -45, 135};
    private static final float MOTE_PERIOD = 0.6f, MOTE_SPIN = 45;

    /** a cube: position relative to the centre, half size, swatch (0..3) */
    private record Cube(float x, float y, float z, float h, int swatch) { }

    private static final List<List<Cube>> RINGS = new ArrayList<>();
    private static final List<List<Cube>> MOTES = new ArrayList<>();
    /** last world position of each Eclipse holder's orb (for the transform burst), with the time it was seen */
    static final Map<Integer, double[]> ORB = new ConcurrentHashMap<>();

    static {
        // plane: 0 = across the shaft (Bedrock 'xz'), 1 = shaft + blade side ('xy'), 2 = shaft + model Z ('zy')
        float[][] spec = {{0, 4.6f, 56, 0.55f}, {1, 4.0f, 50, 0.42f}, {2, 5.0f, 56, 0.4f}};
        for (int i = 0; i < spec.length; i++) RINGS.add(ring((int) spec[i][0], spec[i][1], (int) spec[i][2], spec[i][3], 40 + i));
        Random r = new Random(1030);
        for (int k = 0; k < 3; k++) {
            List<Cube> shell = new ArrayList<>();
            for (int m = 0; m < 14; m++) {
                Vector3f v = new Vector3f((float) r.nextGaussian(), (float) r.nextGaussian(), (float) r.nextGaussian()).normalize();
                float rad = (5.0f + r.nextFloat() * 2.5f) * GEO, size = (0.25f + r.nextFloat() * 0.2f) * GEO;
                shell.add(new Cube(v.x * rad, v.y * rad, v.z * rad, size / 2, r.nextInt(4)));
            }
            MOTES.add(shell);
        }
    }

    private EclipseAura() { }

    private static List<Cube> ring(int plane, float radius, int n, float size, long seed) {
        Random r = new Random(seed);
        List<Cube> out = new ArrayList<>();
        float rr0 = radius * GEO, s0 = size * GEO;
        for (int k = 0; k < n; k++) {
            double a = 2 * Math.PI * k / n + (r.nextDouble() * 0.08 - 0.04);
            int parts = r.nextDouble() < 0.6 ? 1 : 2;
            for (int j = 0; j < parts; j++) {
                float sz = s0 * (float) (j == 0 ? 0.75 + r.nextDouble() * 0.4 : 0.4 + r.nextDouble() * 0.2);
                float rr = rr0 + (float) (r.nextDouble() * 0.7 - 0.35) * s0 * 1.6f;
                float off = (float) (r.nextDouble() * 1.2 - 0.6) * s0 * 1.4f;
                float c = rr * (float) Math.cos(a), s = rr * (float) Math.sin(a);
                double p = r.nextDouble();
                int swatch = p < 0.45 ? 0 : p < 0.75 ? 1 : p < 0.92 ? 2 : 3;
                // model frame (X blade side, Y shaft, Z) -> item frame (-X, Z, Y)
                float mx, my, mz;
                if (plane == 0) { mx = c; my = off; mz = s; } else if (plane == 1) { mx = c; my = s; mz = off; } else { mx = off; my = c; mz = s; }
                out.add(new Cube(-mx, mz, my, sz / 2, swatch));
            }
        }
        return out;
    }

    /** Draws the aura around the scythe whose item frame is {@code itemPose}; remembers the orb's world position. */
    static void render(int entityId, PoseStack.Pose itemPose, SubmitNodeCollector collector, int light) {
        float t = (System.nanoTime() / 1_000_000L % 3_600_000L) / 1000f;
        PoseStack stack = new PoseStack();
        stack.last().set(itemPose);
        stack.translate(CENTRE.x, CENTRE.y, CENTRE.z);
        Vector3f orbView = stack.last().pose().transformPosition(new Vector3f());
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().position();
        ORB.put(entityId, new double[] {cam.x + orbView.x, cam.y + orbView.y, cam.z + orbView.z, System.currentTimeMillis()});
        for (int i = 0; i < RINGS.size(); i++) {
            stack.pushPose();
            stack.mulPose(Axis.ZP.rotationDegrees(SPIN[i] * t));      // spin about the shaft (item +z)
            List<Cube> cubes = RINGS.get(i);
            collector.submitCustomGeometry(stack, TYPE, (pose, vc) -> {
                for (Cube c : cubes) cube(pose, vc, c.x, c.y, c.z, c.h, c.swatch, false, light);
            });
            stack.popPose();
        }
        stack.pushPose();
        stack.mulPose(Axis.ZP.rotationDegrees(MOTE_SPIN * t));
        for (int k = 0; k < MOTES.size(); k++) {
            float scale = 1 - ((t + k * MOTE_PERIOD / 3) % MOTE_PERIOD) / MOTE_PERIOD;   // 1 -> 0: pulled into the orb
            List<Cube> shell = MOTES.get(k);
            collector.submitCustomGeometry(stack, TYPE, (pose, vc) -> {
                for (Cube c : shell) cube(pose, vc, c.x * scale, c.y * scale, c.z * scale, c.h * scale, c.swatch, true, light);
            });
        }
        stack.popPose();
    }

    /** axis-aligned cube; swatch = one 16x16 tile of the 64x16 texture (solid = its plain 4x4 centre, for motes) */
    static void cube(PoseStack.Pose pose, VertexConsumer vc, float x, float y, float z, float h, int swatch, boolean solid, int light) {
        if (h <= 0) return;
        float u0 = swatch / 4f, u1 = (swatch + 1) / 4f, v0 = 0, v1 = 1;
        if (solid) {
            u0 = (swatch * 16 + 6) / 64f; u1 = (swatch * 16 + 10) / 64f; v0 = 6 / 16f; v1 = 10 / 16f;
        }
        float a = x - h, b = x + h, c = y - h, d = y + h, e = z - h, f = z + h;
        quad(pose, vc, light, u0, v0, u1, v1, 0, 0, -1, b, c, e, a, c, e, a, d, e, b, d, e);
        quad(pose, vc, light, u0, v0, u1, v1, 0, 0, 1, a, c, f, b, c, f, b, d, f, a, d, f);
        quad(pose, vc, light, u0, v0, u1, v1, -1, 0, 0, a, c, e, a, c, f, a, d, f, a, d, e);
        quad(pose, vc, light, u0, v0, u1, v1, 1, 0, 0, b, c, f, b, c, e, b, d, e, b, d, f);
        quad(pose, vc, light, u0, v0, u1, v1, 0, 1, 0, a, d, f, b, d, f, b, d, e, a, d, e);
        quad(pose, vc, light, u0, v0, u1, v1, 0, -1, 0, a, c, e, b, c, e, b, c, f, a, c, f);
    }

    static void quad(PoseStack.Pose pose, VertexConsumer vc, int light, float u0, float v0, float u1, float v1,
                     float nx, float ny, float nz, float... p) {
        float[][] uv = {{u0, v1}, {u1, v1}, {u1, v0}, {u0, v0}};
        for (int i = 0; i < 4; i++) {
            vc.addVertex(pose, p[i * 3], p[i * 3 + 1], p[i * 3 + 2]).setColor(-1).setUv(uv[i][0], uv[i][1])
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        }
    }
}
