package com.houseofel.fabric.weapons;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * miriyoku's Pact on Java (server: HEL-Weapons PactFx, houseofel:weapon ops 4 and 5).
 * <ul>
 *   <li><b>Link marker</b> (op 4): chunky 3D void cubes orbiting every player her Pact covers, drawn in the EclipseAura
 *       cube style and with the same layout as the Bedrock pack's hel_weapons:pact_link (two counter-turning tilted rings,
 *       radius 0.75 blocks, 1/4-block cubes that tumble). Follows the player every frame. The server re-sends it every
 *       second; a link not refreshed for 3 s is dropped (so a missed "remove" never leaves cubes behind).</li>
 *   <li><b>Absorb pulse</b> (op 5): crisp pixels streak from the ally to her along the live path, a white-hot head with
 *       a crimson trail crumbling to near-black in hard steps (EclipseTransform's pixels), gone in about 1/3 s.</li>
 * </ul>
 * Normal = white-hot edge, crimson body, near-black depths (textures/fx/pact.png); Eclipse = near-black crimson with
 * violet flecks (pact_e.png). Same files as the Bedrock pack (tools/weapons/make_pact_textures.py).
 */
final class PactLinks {
    private static final RenderType NORMAL = RenderTypes.entityCutout(Identifier.fromNamespaceAndPath("houseofel", "textures/fx/pact.png"));
    private static final RenderType ECLIPSE = RenderTypes.entityCutout(Identifier.fromNamespaceAndPath("houseofel", "textures/fx/pact_e.png"));
    private static final long STALE_MS = 3000;
    /** Bedrock geometry px -> blocks */
    private static final float PX = 1 / 16f;
    /** {angle deg, height px}, as the Bedrock pack (port_spike_packs.py PACT_CUBES) */
    private static final float[][] CUBES = {{0, 2}, {60, -3}, {120, 4}, {180, -2}, {240, 1}, {300, -4}};
    private static final float RADIUS = 12 * PX, HALF = 2 * PX, TILT_A = 10, TILT_B = -14, SPIN_A = 95, SPIN_B = -70;

    private record Link(int cubes, boolean eclipse, long seen) { }

    private record Pulse(int from, int to, boolean eclipse, long startNanos, float seconds, int[] done) { }

    private static final Map<Integer, Link> LINKS = new ConcurrentHashMap<>();
    private static final List<Pulse> PULSES = new ArrayList<>();

    private PactLinks() { }

    static void init() {
        LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> render(ctx.poseStack(), ctx.submitNodeCollector()));
    }

    static void clear() {
        LINKS.clear();
        synchronized (PULSES) {
            PULSES.clear();
        }
    }

    /** op 4: cubes 0 = remove */
    static void link(int entityId, int cubes, boolean eclipse) {
        if (cubes <= 0) LINKS.remove(entityId);
        else LINKS.put(entityId, new Link(Math.min(6, cubes), eclipse, System.currentTimeMillis()));
    }

    /** op 5 */
    static void pulse(int from, int to, boolean eclipse, int travelTicks) {
        synchronized (PULSES) {
            PULSES.add(new Pulse(from, to, eclipse, System.nanoTime(), Math.max(1, travelTicks) / 20f, new int[1]));
        }
    }

    private static Vec3 chest(Entity e, float partial) {
        return e.getPosition(partial).add(0, e.getBbHeight() * 0.6, 0);
    }

    private static void render(PoseStack poseStack, SubmitNodeCollector collector) {
        Minecraft mc = Minecraft.getInstance();
        var level = mc.level;
        if (level == null) {
            clear();
            return;
        }
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 cam = mc.gameRenderer.getMainCamera().position();
        long nowMs = System.currentTimeMillis();
        float t = (System.nanoTime() / 1_000_000L % 3_600_000L) / 1000f;
        LINKS.entrySet().removeIf(e -> nowMs - e.getValue().seen() > STALE_MS);
        for (Map.Entry<Integer, Link> e : LINKS.entrySet()) {
            Entity entity = level.getEntity(e.getKey());
            if (entity == null || entity.isRemoved()) continue;
            if (entity == mc.player && mc.options.getCameraType().isFirstPerson()) continue;   // not around your own camera
            Link link = e.getValue();
            Vec3 c = chest(entity, partial).subtract(cam);
            drawRing(poseStack, collector, link, c, t, 0, TILT_A, SPIN_A);
            drawRing(poseStack, collector, link, c, t, 1, TILT_B, SPIN_B);
        }
        stepPulses(level, partial);
    }

    /** one of the two rings (cubes 0,2,4 or 1,3,5), tilted and turning, every cube tumbling and bobbing */
    private static void drawRing(PoseStack base, SubmitNodeCollector collector, Link link, Vec3 c, float t, int parity,
                                 float tilt, float spin) {
        PoseStack stack = new PoseStack();
        stack.last().set(base.last());
        stack.translate(c.x, c.y, c.z);
        stack.mulPose(Axis.XP.rotationDegrees(tilt));
        stack.mulPose(Axis.YP.rotationDegrees(spin * t));
        int light = LightCoordsUtil.FULL_BRIGHT;   // same as the Bedrock entity (ignore_lighting): readable at night
        for (int k = parity; k < link.cubes(); k += 2) {
            float a = (float) Math.toRadians(CUBES[k][0]);
            float bob = (float) Math.sin(Math.toRadians(t * 140 + k * 60)) * PX;
            stack.pushPose();
            stack.translate(RADIUS * Math.cos(a), CUBES[k][1] * PX + bob, RADIUS * Math.sin(a));
            stack.mulPose(Axis.XP.rotationDegrees(t * 80 + k * 40));
            stack.mulPose(Axis.YP.rotationDegrees(t * 120 + k * 25));
            int swatch = k % 4;
            collector.submitCustomGeometry(stack, link.eclipse() ? ECLIPSE : NORMAL,
                    (pose, vc) -> EclipseAura.cube(pose, vc, 0, 0, 0, HALF, swatch, false, light));
            stack.popPose();
        }
    }

    /** spawns each pulse's pixels along the part of the path its head has covered since the last frame */
    private static void stepPulses(net.minecraft.client.multiplayer.ClientLevel level, float partial) {
        long now = System.nanoTime();
        synchronized (PULSES) {
            for (Iterator<Pulse> it = PULSES.iterator(); it.hasNext(); ) {
                Pulse p = it.next();
                Entity from = level.getEntity(p.from()), to = level.getEntity(p.to());
                if (from == null || to == null) { it.remove(); continue; }
                float f = Math.min(1f, (now - p.startNanos()) / 1e9f / p.seconds());
                Vec3 a = chest(from, partial), b = chest(to, partial);
                int points = (int) Math.max(4, Math.min(48, Math.ceil(a.distanceTo(b) / 0.5)));
                int upTo = Math.round(points * f);
                for (int i = p.done()[0] + 1; i <= upTo; i++) {
                    Vec3 at = a.lerp(b, (double) i / points);
                    EclipseTransform.pactBurst(at.x, at.y, at.z, p.eclipse(), i == upTo);
                }
                p.done()[0] = Math.max(p.done()[0], upTo);
                if (f >= 1f) it.remove();
            }
        }
    }
}
