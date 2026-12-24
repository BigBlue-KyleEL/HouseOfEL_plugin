package com.houseofel.fabric.weapons;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The Normal <-> Eclipse switch on Java (Kyle 2026-11-04: "add the particle effects ... on normal to eclipse switch").
 * Same as the approved Bedrock effect (tools/add_eclipse_fx.py srv_tf_*; HelSpikeExtension.transformToEclipse): crisp
 * pixels converge on the player in waves for ~2 s, then a burst from the orb and a shockwave ring on the ground
 * (Normal -> Eclipse); a short drift of pixels off the orb (Eclipse -> Normal). The server still fires the big slash.
 * Detected on the client from each player's held item model, drawn in the world (visible in first person too).
 * Pixels: camera-facing squares that shrink in steps, colour ramps from the Bedrock particles, Bedrock-style drag.
 * Kyle 2026-11-04: pull from twice as far (r 4.8, so twice the speed to arrive in the same time), add void streaks in
 * the slash style being pulled in with the pixels, and double the ground shockwave's reach.
 */
final class EclipseTransform {
    private static final Identifier WHITE = Identifier.fromNamespaceAndPath("houseofel", "textures/fx/white.png");
    private static final RenderType TYPE = RenderTypes.entityCutout(WHITE);

    // colour ramps {position, r, g, b}
    private static final float[][] IMPLODE = {{0, .55f, .24f, .78f}, {.35f, .52f, .02f, .2f}, {.7f, .26f, 0, .16f}, {1, .1f, 0, .09f}};
    private static final float[][] BURST = {{0, 1, .9f, .95f}, {.2f, .8f, .09f, .29f}, {.6f, .52f, .02f, .2f}, {1, .26f, 0, .16f}};
    private static final float[][] RING = {{0, .8f, .09f, .29f}, {.4f, .52f, .02f, .2f}, {.75f, .26f, 0, .16f}, {1, .1f, 0, .09f}};
    private static final float[][] FADE = {{0, .55f, .24f, .78f}, {.5f, .26f, 0, .16f}, {1, .1f, 0, .09f}};
    // hit sparks (same ramps as the Bedrock pack's hel_weapons:hit_spark / hit_spark_e, tools/weapons/port_spike_packs.py)
    private static final float[][] SPARK = {{0, 1, .93f, .9f}, {.25f, .86f, .1f, .16f}, {.6f, .5f, .02f, .08f}, {1, .16f, 0, .03f}};
    private static final float[][] SPARK_E = {{0, .93f, .85f, 1}, {.25f, .55f, .06f, .22f}, {.6f, .32f, .05f, .36f}, {1, .07f, 0, .07f}};
    // slash palette (tools/add_slash_fx.py): white-hot head, crimson body, near-black tail
    private static final int STREAK_HEAD = 0xFFFFE8F0, STREAK_BODY = 0xFFCC1749, STREAK_TAIL = 0xFF1A0010;
    private static final double IMPLODE_R = 4.8, IMPLODE_SPEED = 13.6, RING_SPEED = 28;

    private static final class Pixel {
        double x, y, z, vx, vy, vz;
        float drag, gravity, age, life, size;
        int steps;
        float[][] ramp;
        float length;     // > 0: a streak (line along its motion) instead of a square
    }

    private static final List<Pixel> PIXELS = new ArrayList<>();
    private static final Map<Integer, Identifier> HELD = new HashMap<>();
    /** pending transforms: entity id -> ticks since the switch */
    private static final Map<Integer, Integer> CHARGING = new HashMap<>();
    private static long lastNanos;

    private EclipseTransform() { }

    static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(EclipseTransform::tick);
        LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> render(ctx.poseStack(), ctx.submitNodeCollector()));
    }

    private static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level == null) {
            HELD.clear(); CHARGING.clear(); PIXELS.clear();
            return;
        }
        for (Player p : level.players()) {
            Identifier model = p.getMainHandItem().get(DataComponents.ITEM_MODEL);
            Identifier before = HELD.put(p.getId(), model);
            if (ScytheV2.active()) continue;                 // the V2 transformation comes from the server
            if (WeaponModels.isNormal(before) && WeaponModels.isEclipse(model)) CHARGING.put(p.getId(), 0);
            else if (WeaponModels.isEclipse(before) && WeaponModels.isNormal(model)) {
                CHARGING.remove(p.getId());
                double[] o = orb(p);
                spawn(40, o[0], o[1], o[2], 0.7, false, 0.6, 1.6, 0.6f, 1.5f, 0.8f, 1.3f, 0.12f, 3, FADE);
            }
        }
        for (Iterator<Map.Entry<Integer, Integer>> it = CHARGING.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Integer> e = it.next();
            int t = e.getValue();
            if (!(level.getEntity(e.getKey()) instanceof Player p)) { it.remove(); continue; }
            Vec3 at = p.position();
            if (t < 40 && t % 2 == 0) {      // waves converging on where the player is now
                spawnImplode(at.x, at.y + 1.2, at.z);
            }
            if (t == 41) {
                double[] o = orb(p);
                spawn(60, o[0], o[1], o[2], 0.25, true, 5, 9, 0, 4.5f, 0.5f, 0.9f, 0.13f, 4, BURST);
                spawnRing(at.x, at.y + 0.1, at.z);
                it.remove();
                continue;
            }
            e.setValue(t + 1);
        }
    }

    /** Crisp hit sparks where a weapon hit landed (server: houseofel:weapon SPARK). Falls, shrinks in 3 steps, ~0.3 s. */
    static void spark(double x, double y, double z, boolean eclipse) {
        spawn(eclipse ? 20 : 16, x, y, z, 0.15, true, 3.5, 6.5, -6f, 6f, 0.18f, 0.32f, 0.09f, 3, eclipse ? SPARK_E : SPARK);
    }

    // Pact absorb pulse (same ramps as the Bedrock pack's hel_weapons:pact_head / pact_trail [_e])
    private static final float[][] PACT_HEAD = {{0, 1, .93f, .9f}, {.35f, .86f, .1f, .16f}, {.7f, .5f, .02f, .08f}, {1, .16f, 0, .03f}};
    private static final float[][] PACT_TRAIL = {{0, .8f, .09f, .2f}, {.5f, .45f, .02f, .08f}, {1, .1f, 0, .03f}};
    private static final float[][] PACT_HEAD_E = {{0, .55f, .24f, .78f}, {.35f, .45f, .04f, .2f}, {.7f, .25f, .02f, .2f}, {1, .07f, 0, .07f}};
    private static final float[][] PACT_TRAIL_E = {{0, .4f, .04f, .16f}, {.5f, .22f, .03f, .25f}, {1, .06f, 0, .05f}};

    /** A few crisp Pact pulse pixels at one point of the path (PactLinks drives the path); ~0.1-0.16 s, 3 hard steps. */
    static void pactBurst(double x, double y, double z, boolean eclipse, boolean head) {
        float[][] ramp = head ? (eclipse ? PACT_HEAD_E : PACT_HEAD) : (eclipse ? PACT_TRAIL_E : PACT_TRAIL);
        spawn(head ? 5 : 4, x, y, z, 0.12, false, 0.3, 0.9, -2f, 4f, 0.10f, 0.16f, head ? 0.15f : 0.12f, 3, ramp);
    }

    /** the orb's last drawn world position (EclipseAura), or a spot by the right shoulder if it was not drawn lately */
    private static double[] orb(Player p) {
        double[] o = EclipseAura.ORB.get(p.getId());
        if (o != null && System.currentTimeMillis() - o[3] < 1000) return o;
        double yaw = Math.toRadians(p.getYRot());
        return new double[] {p.getX() - Math.cos(yaw) * 0.4, p.getY() + 2.2, p.getZ() - Math.sin(yaw) * 0.4};
    }

    private static void spawnImplode(double cx, double cy, double cz) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int i = 0; i < 45; i++) {
            Vector3f d = randomDir(r);
            PIXELS.add(pixel(cx + d.x * IMPLODE_R, cy + d.y * IMPLODE_R, cz + d.z * IMPLODE_R,
                    -d.x * IMPLODE_SPEED, -d.y * IMPLODE_SPEED, -d.z * IMPLODE_SPEED, 0, 0, 0.35f, 0.11f, 3, IMPLODE));
        }
        for (int i = 0; i < 7; i++) {            // void streaks pulled in with each wave
            Vector3f d = randomDir(r);
            double start = IMPLODE_R * (0.85 + r.nextDouble() * 0.3);
            Pixel s = pixel(cx + d.x * start, cy + d.y * start, cz + d.z * start,
                    -d.x * IMPLODE_SPEED, -d.y * IMPLODE_SPEED, -d.z * IMPLODE_SPEED, 0, 0, 0.32f, 0.07f, 3, null);
            s.length = (float) (0.9 + r.nextDouble() * 0.9);
            PIXELS.add(s);
        }
    }

    private static void spawnRing(double cx, double cy, double cz) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int i = 0; i < 130; i++) {
            double a = r.nextDouble() * Math.PI * 2, dx = Math.cos(a), dz = Math.sin(a);
            PIXELS.add(pixel(cx + dx * 0.3, cy, cz + dz * 0.3, dx * RING_SPEED, 0, dz * RING_SPEED, 0, 3.5f, 0.8f, 0.18f, 4, RING));
        }
    }

    /** sphere emitter (surface or volume), outward speed in [s0, s1], lifetime in [l0, l1] */
    private static void spawn(int n, double cx, double cy, double cz, double radius, boolean surface, double s0, double s1,
                              float gravityUp, float drag, float l0, float l1, float size, int steps, float[][] ramp) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int i = 0; i < n; i++) {
            Vector3f d = randomDir(r);
            double rad = surface ? radius : radius * Math.cbrt(r.nextDouble()), sp = s0 + r.nextDouble() * (s1 - s0);
            Pixel px = pixel(cx + d.x * rad, cy + d.y * rad, cz + d.z * rad, d.x * sp, d.y * sp, d.z * sp,
                    -gravityUp, drag, (float) (l0 + r.nextDouble() * (l1 - l0)), size, steps, ramp);
            PIXELS.add(px);
        }
    }

    private static Vector3f randomDir(ThreadLocalRandom r) {
        return new Vector3f((float) r.nextGaussian(), (float) r.nextGaussian(), (float) r.nextGaussian()).normalize();
    }

    private static Pixel pixel(double x, double y, double z, double vx, double vy, double vz, float gravity, float drag,
                               float life, float size, int steps, float[][] ramp) {
        Pixel p = new Pixel();
        p.x = x; p.y = y; p.z = z; p.vx = vx; p.vy = vy; p.vz = vz;
        p.gravity = gravity; p.drag = drag; p.life = life; p.size = size; p.steps = steps; p.ramp = ramp;
        return p;
    }

    private static void render(PoseStack poseStack, net.minecraft.client.renderer.SubmitNodeCollector collector) {
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0 : Math.min(0.1f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        if (PIXELS.isEmpty()) return;
        for (Iterator<Pixel> it = PIXELS.iterator(); it.hasNext(); ) {
            Pixel p = it.next();
            p.age += dt;
            if (p.age >= p.life) { it.remove(); continue; }
            float k = (float) Math.exp(-p.drag * dt);
            p.vx *= k; p.vy = p.vy * k - p.gravity * dt; p.vz *= k;
            p.x += p.vx * dt; p.y += p.vy * dt; p.z += p.vz * dt;
        }
        Camera camera = Minecraft.getInstance().gameRenderer.mainCamera();
        Vec3 cam = camera.position();
        Quaternionf rot = camera.rotation();
        Vector3f right = rot.transform(new Vector3f(1, 0, 0)), up = rot.transform(new Vector3f(0, 1, 0)),
                back = rot.transform(new Vector3f(0, 0, 1));
        List<Pixel> snapshot = new ArrayList<>(PIXELS);
        collector.submitCustomGeometry(poseStack, TYPE, (pose, vc) -> {
            for (Pixel p : snapshot) {
                float a = p.age / p.life;
                float h = p.size * (1 - (float) Math.floor(a * p.steps) / p.steps) / 2;   // shrinks in steps, no soft fade
                if (h <= 0) continue;
                float x = (float) (p.x - cam.x), y = (float) (p.y - cam.y), z = (float) (p.z - cam.z);
                if (p.length > 0) {
                    streak(pose, vc, p, a, h, x, y, z, back);
                    continue;
                }
                int color = ramp(p.ramp, a);
                float[] c = new float[12];
                for (int i = 0; i < 4; i++) {
                    float sx = (i == 0 || i == 3) ? -h : h, sy = i < 2 ? -h : h;
                    c[i * 3] = x + right.x * sx + up.x * sy;
                    c[i * 3 + 1] = y + right.y * sx + up.y * sy;
                    c[i * 3 + 2] = z + right.z * sx + up.z * sy;
                }
                for (int i = 0; i < 4; i++) {
                    vc.addVertex(pose, c[i * 3], c[i * 3 + 1], c[i * 3 + 2]).setColor(color).setUv(i == 0 || i == 3 ? 0 : 1, i < 2 ? 1 : 0)
                            .setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
                            .setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose, back.x, back.y, back.z);
                }
            }
        });
    }

    /** a line from the head (x, y, z) back along its motion, turned to face the camera; it shortens in steps */
    private static void streak(PoseStack.Pose pose, com.mojang.blaze3d.vertex.VertexConsumer vc, Pixel p, float a, float h,
                               float x, float y, float z, Vector3f back) {
        Vector3f dir = new Vector3f((float) p.vx, (float) p.vy, (float) p.vz);
        if (dir.lengthSquared() < 1e-6f) return;
        dir.normalize();
        Vector3f toCam = new Vector3f(-x, -y, -z);
        if (toCam.lengthSquared() < 1e-6f) toCam.set(back);
        Vector3f side = dir.cross(toCam.normalize(), new Vector3f());
        if (side.lengthSquared() < 1e-6f) return;
        side.normalize().mul(h);
        float len = p.length * (1 - (float) Math.floor(a * p.steps) / p.steps);
        float tx = x - dir.x * len, ty = y - dir.y * len, tz = z - dir.z * len;
        int head = a < 0.34f ? STREAK_HEAD : STREAK_BODY;
        float[][] v = {{x - side.x, y - side.y, z - side.z}, {x + side.x, y + side.y, z + side.z},
                {tx + side.x, ty + side.y, tz + side.z}, {tx - side.x, ty - side.y, tz - side.z}};
        int[] col = {head, head, STREAK_TAIL, STREAK_TAIL};
        for (int i = 0; i < 4; i++) {
            vc.addVertex(pose, v[i][0], v[i][1], v[i][2]).setColor(col[i])
                    .setUv(i == 0 || i == 3 ? 0 : 1, i < 2 ? 1 : 0)
                    .setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
                    .setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose, back.x, back.y, back.z);
        }
    }

    private static int ramp(float[][] stops, float a) {
        float[] lo = stops[0], hi = stops[stops.length - 1];
        for (int i = 0; i < stops.length - 1; i++) {
            if (a >= stops[i][0] && a <= stops[i + 1][0]) { lo = stops[i]; hi = stops[i + 1]; break; }
        }
        float u = hi[0] == lo[0] ? 0 : (a - lo[0]) / (hi[0] - lo[0]);
        int r = (int) (255 * (lo[1] + (hi[1] - lo[1]) * u)), g = (int) (255 * (lo[2] + (hi[2] - lo[2]) * u)),
                b = (int) (255 * (lo[3] + (hi[3] - lo[3]) * u));
        return 0xFF000000 | r << 16 | g << 8 | b;
    }
}
