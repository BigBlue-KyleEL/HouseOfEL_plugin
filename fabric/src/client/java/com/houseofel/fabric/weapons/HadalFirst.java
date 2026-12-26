package com.houseofel.fabric.weapons;

import com.houseofel.fabric.weapons.HadalClips.Clip;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Kyle's Hadal Knell in his own eyes (0.5.3): his two arms, the anchor or its chain, in every move.
 * <ul>
 *   <li>assets/houseofel/hadal_first.bin (tools/weapons/hadal_clips/build_first.py) has a clip for each one of
 *       {@link HadalClips}, with the same name and ticks: whatever {@link HadalAnim} shows from outside, this shows from
 *       inside, at the same moment.</li>
 *   <li>On top of that the thing has weight: it lags behind when he looks round, floats up when he falls and drags his
 *       arms down when he lands, swings on when he stops.</li>
 *   <li>The chain on the ground is led up into his fist: its last links in the world are left out for him and drawn again
 *       from his hand to where they were.</li>
 * </ul>
 */
public final class HadalFirst {
    private static final int NONE = 0, OWN = 1, WORLD = 2;
    /** The anchor in front of his eye: 0.72 of the one in the world (AnchorFx.SCALE). */
    private static final float ANCHOR = 0.9f * 0.72f, LINK = 0.5f;
    /** Ticks to pull it up into view when he takes it in his hand. */
    private static final float RAISE = 8;
    private static final Identifier LINKS = Identifier.fromNamespaceAndPath("hel_weapons", "fx/hadal_chain"),
            MODEL = Identifier.fromNamespaceAndPath("hel_weapons", "fx/hadal_anchor");

    /** One moment: fists, the anchor's middle (blocks from the eye: x right, y up, z towards him), small kicks of the view. */
    static final class Pose {
        final Vector3f right = new Vector3f(), left = new Vector3f(), anchor = new Vector3f();
        final Quaternionf rightTurn = new Quaternionf(), leftTurn = new Quaternionf(), turn = new Quaternionf();
        int show;
        float pitch, roll;

        Pose set(Pose o) {
            right.set(o.right);
            left.set(o.left);
            anchor.set(o.anchor);
            rightTurn.set(o.rightTurn);
            leftTurn.set(o.leftTurn);
            turn.set(o.turn);
            show = o.show;
            pitch = o.pitch;
            roll = o.roll;
            return this;
        }

        Pose toward(Pose to, float k) {
            if (k <= 0) return this;
            right.lerp(to.right, k);
            left.lerp(to.left, k);
            rightTurn.slerp(to.rightTurn, k);
            leftTurn.slerp(to.leftTurn, k);
            if (to.show == OWN && show != OWN) {             // it was not there: it has no way to come from
                anchor.set(to.anchor);
                turn.set(to.turn);
            } else {
                anchor.lerp(to.anchor, k);
                turn.slerp(to.turn, k);
            }
            show = to.show;
            pitch += (to.pitch - pitch) * k;
            roll += (to.roll - roll) * k;
            return this;
        }
    }

    private record Track(int ticks, boolean loop, Pose[] poses) {
        void at(float t, Pose out) {
            float x = loop ? ((t % ticks) + ticks) % ticks : Math.clamp(t, 0, ticks);
            int i = Math.min((int) x, ticks - 1);
            out.set(poses[i]).toward(poses[i + 1], x - i);
            if (x - i < 0.5f) out.show = poses[i].show;
        }
    }

    private static final Map<String, Track> TRACKS = new HashMap<>();

    static void load() {
        try (InputStream in = HadalFirst.class.getResourceAsStream("/assets/houseofel/hadal_first.bin")) {
            DataInputStream d = new DataInputStream(new BufferedInputStream(in));
            if (d.readInt() != 0x484B4631) throw new IOException("not a first-person file");   // HKF1
            for (int k = d.readUnsignedShort(); k > 0; k--) {
                byte[] name = new byte[d.readUnsignedByte()];
                d.readFully(name);
                int ticks = d.readUnsignedShort();
                boolean loop = d.readByte() != 0;
                Pose[] p = new Pose[ticks + 1];
                for (int t = 0; t <= ticks; t++) {
                    Pose o = p[t] = new Pose();
                    place(d, o.right);
                    quat(d, o.rightTurn);
                    place(d, o.left);
                    quat(d, o.leftTurn);
                    o.show = d.readUnsignedByte();
                    place(d, o.anchor);
                    quat(d, o.turn);
                    o.pitch = d.readFloat();
                    o.roll = d.readFloat();
                }
                TRACKS.put(new String(name, java.nio.charset.StandardCharsets.UTF_8), new Track(ticks, loop, p));
            }
        } catch (IOException | RuntimeException e) {         // then the game's own first person stays
            TRACKS.clear();
            org.slf4j.LoggerFactory.getLogger("houseofel").error("Hadal Knell first person not loaded", e);
        }
    }

    private static void place(DataInputStream d, Vector3f v) throws IOException {
        v.set(d.readShort() / 8192f, d.readShort() / 8192f, d.readShort() / 8192f);
    }

    private static void quat(DataInputStream d, Quaternionf q) throws IOException {
        q.set(d.readShort() / 32767f, d.readShort() / 32767f, d.readShort() / 32767f, d.readShort() / 32767f).normalize();
    }

    // ------------------------------------------------------------------------------------------ what he sees now (HadalAnim tells)

    private final Pose now = new Pose(), from = new Pose(), aim = new Pose(), tmp = new Pose(), tmp2 = new Pose();
    private float raised = -1;
    /** 1 = a move has both his hands, 0 = he only carries it and the left one is free. */
    private float busy;
    // its weight
    private float drop, dropping, on, going, last = -1, fell, pace;

    void change() {
        from.set(now);
    }

    void clip(Clip c, float x) {
        track(c).at(x, aim);
    }

    /** @param tip ticks since his first step, or negative */
    void carry(boolean anchor, float rest, float leaning, float settled, float gait, float step, float running, float stride, float tip) {
        track(HadalClips.get(anchor ? "ready" : "chain_idle")).at(rest, aim);
        if (anchor && leaning > 0) {
            track(HadalClips.get("idle")).at(settled, tmp);
            aim.toward(tmp, leaning * leaning * (3 - 2 * leaning));
        }
        if (gait > 0) {
            track(HadalClips.get(anchor ? "walk" : "chain_walk")).at(step, tmp);
            if (anchor && running > 0) {
                track(HadalClips.get("run")).at(stride, tmp2);
                tmp.toward(tmp2, running);
            }
            aim.toward(tmp, gait);
        }
        if (anchor && tip >= 0 && tip < 24) {
            track(HadalClips.get("tip")).at(tip, tmp);
            aim.toward(tmp, Math.min(1, (24 - tip) / 6));
        }
    }

    private static Track track(Clip c) {
        Track t = c == null ? null : TRACKS.get(c.name);
        return t != null ? t : TRACKS.get("chain_idle");
    }

    static boolean ready() {
        return !TRACKS.isEmpty();
    }

    /** @param k how far from what was shown before to the clip (0..1), {@code shown} false = he had not been drawn for a while */
    void finish(LocalPlayer p, float t, float dt, float k, boolean shown, boolean own) {
        if (k < 1 && shown) now.set(from).toward(aim, k);
        else now.set(aim);
        if (!shown || raised < 0) {
            raised = t;
            drop = dropping = on = going = 0;
            busy = own ? 0 : 1;
        }
        busy = Math.clamp(busy + (own ? -dt : dt) / 4, 0, 1);
        if (last < 0 || t < last || t - last > 10) last = t;
        weight(p, Math.min(t - last, 3));
        last = t;
    }

    /** Two dampened springs: up and down with his falls and landings, to and fro with his pace. */
    private void weight(LocalPlayer p, float dt) {
        float vy = (float) (p.getY() - p.yo), ahead = (float) Math.hypot(p.getX() - p.xo, p.getZ() - p.zo);
        if (Math.abs(vy) > 3 || ahead > 3 || p.isPassenger()) vy = ahead = 0;
        boolean ground = p.onGround();
        if (ground && fell < -0.25f) dropping -= Math.min(0.11f, -fell * 0.13f);     // the landing: it wants on down
        fell = ground ? 0 : Math.min(fell, vy);
        if (dt <= 0) return;
        float up = ground ? 0 : Math.clamp(-vy * 0.16f, -0.07f, 0.10f);
        pace += (ahead - pace) * Math.min(1, dt * 0.5f);
        float slowed = Math.clamp((pace - ahead) * 1.1f, -0.06f, 0.10f);             // he stops, it does not
        for (float left = dt; left > 0; left -= 0.25f) {
            float s = Math.min(0.25f, left);
            dropping += ((up - drop) * 0.30f - dropping * 0.42f) * s;
            drop += dropping * s;
            going += ((slowed - on) * 0.26f - going * 0.30f) * s;
            on += going * s;
        }
    }

    // ------------------------------------------------------------------------------------------ drawing

    private static final Matrix4f STILL = new Matrix4f();
    private static final ItemStackRenderState ITEM = new ItemStackRenderState();
    private static ItemStack anchorStack, linkStack;
    private static long drawn;
    private static float kickPitch, kickRoll;

    /** Before the game lets the hands lag behind his look: what stands in the world must not. */
    public static void begin(PoseStack stack) {
        STILL.set(stack.last().pose());
    }

    /** Called for each hand. @return true = drawn here, the game draws nothing */
    public static boolean hand(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands, InteractionHand hand, ItemStack held, float partial,
                               PoseStack stack, SubmitNodeCollector collector, int light) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || hands.isScoping || player.avatarRenderState == null || !ready()) return false;
        // he has just put it away: the game would let the bare model sink past his eye once more
        if (hand == InteractionHand.MAIN_HAND && his(held) && !his(p.getMainHandItem())) return true;
        HadalAnim h = HadalAnim.own(p);
        if (h == null || !h.see(partial)) return false;
        HadalFirst f = h.first;
        boolean free = !p.getOffhandItem().isEmpty();
        if (hand == InteractionHand.OFF_HAND) {              // his bread, his shield: there while he only carries, down for a move
            if (!free || p.isUsingItem() && p.getUsedItemHand() == InteractionHand.OFF_HAND) return false;
            if (f.busy >= 1) return true;
            stack.translate(0, -1.1f * f.busy * f.busy, 0);  // (the game's own push and pop are round this)
            return false;
        }
        f.draw(h, p, player.avatarRenderState, hands, partial, stack, collector, light, free ? f.busy : 1);
        return true;
    }

    private static boolean his(ItemStack s) {
        Identifier m = s.get(DataComponents.ITEM_MODEL);
        return m != null && m.getNamespace().equals("hel_weapons") && m.getPath().startsWith("hadal_");
    }

    private void draw(HadalAnim h, LocalPlayer p, AvatarRenderState s, FirstPersonHandsAndItemsRenderState hands, float partial, PoseStack stack,
                      SubmitNodeCollector collector, int light, float leftArm) {
        boolean anchor = h.anchor(), chain = h.chain();
        drawn = System.nanoTime();
        float tilt = Minecraft.getInstance().options.damageTiltStrength().get().floatValue();
        kickPitch = now.pitch * tilt;
        kickRoll = now.roll * tilt;
        float low = 1 - Math.clamp((last - raised) / RAISE, 0, 1), heavy = anchor && now.show == OWN ? 1 : 0.5f;
        float lagX = Math.clamp((hands.viewXRot - hands.xBob) * 0.30f, -12, 12), lagY = Math.clamp(Mth.wrapDegrees(hands.viewYRot - hands.yBob) * 0.30f, -14, 14);
        stack.pushPose();
        stack.translate(0, drop * heavy - 1.1f * low * low, -on * heavy);
        Matrix4f eye = new Matrix4f(stack.last().pose());
        if (anchor && now.show == OWN) {
            // about his fist: behind his look, and behind his body's ups and downs
            Quaternionf late = new Quaternionf().rotationYXZ((float) Math.toRadians(lagY), (float) Math.toRadians(lagX - drop * 90 - on * 60), (float) Math.toRadians(lagY * 0.35f));
            Vector3f at = late.transform(new Vector3f(now.anchor).sub(now.right)).add(now.right);
            model(anchorStack = anchorStack != null ? anchorStack : of(MODEL), new Matrix4f(eye).translate(at).rotate(late.mul(now.turn)).scale(ANCHOR), p, stack, collector, light);
        } else if (anchor && now.show == WORLD) {
            float side = Mth.wrapDegrees(p.getViewYRot(partial) - Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot));
            Matrix4f m = world().rotateX((float) Math.toRadians(p.getViewXRot(partial))).rotateY((float) Math.toRadians(side)).translate(0, -p.getEyeHeight(), 0);
            model(anchorStack = anchorStack != null ? anchorStack : of(MODEL), m.mul(h.standing()), p, stack, collector, light);
        }
        Vector3f right = new Vector3f(now.right), left = new Vector3f(now.left).add(0, -0.7f * (1 - leftArm), 0);
        if (chain) {
            links(new Matrix4f(eye), right, left, p, stack, collector, light, partial, leftArm > 0.5f);
        }
        if (!s.isInvisible) {
            boolean slim = s.skin.model() == PlayerModelType.SLIM;
            AvatarRenderer<?> body = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(s);
            Identifier skin = s.skin.body().texturePath();
            stack.pushPose();
            put(stack.last(), arm(eye, right, now.rightTurn, true, slim));
            body.renderRightHand(stack, collector, light, skin, s.showRightSleeve);
            stack.popPose();
            if (leftArm > 0) {
                stack.pushPose();
                put(stack.last(), arm(eye, left, now.leftTurn, false, slim));
                body.renderLeftHand(stack, collector, light, skin, s.showLeftSleeve);
                stack.popPose();
            }
        }
        stack.popPose();
    }

    /** The game's arm (y down, hung at its shoulder and turned 0.1) with its fist at {@code hand}. */
    private static Matrix4f arm(Matrix4f eye, Vector3f hand, Quaternionf turn, boolean right, boolean slim) {
        float side = right ? -1 : 1, middle = side * (slim ? 0.5f : 1);
        return new Matrix4f(eye).translate(hand).rotate(turn).rotateZ((float) Math.PI).translate(-middle / 16, -8.8f / 16, 0)
                .rotateZ(0.1f * side).translate(-side * 5 / 16f, -2 / 16f, 0);
    }

    /** From blocks round his eye as the world is drawn (with his field of view) to the hands' own 70 degrees. */
    private static Matrix4f world() {
        float k = zoom();
        return new Matrix4f(STILL).scale(k, k, 1);
    }

    private static float zoom() {
        float fov = Minecraft.getInstance().gameRenderer.mainCamera().getFov();
        return (float) (Math.tan(Math.toRadians(35)) / Math.tan(Math.toRadians(Math.clamp(fov, 10, 160) / 2)));
    }

    private static ItemStack of(Identifier model) {
        ItemStack s = new ItemStack(Items.PAPER);
        s.set(DataComponents.ITEM_MODEL, model);
        return s;
    }

    private static void model(ItemStack what, Matrix4f at, LocalPlayer p, PoseStack stack, SubmitNodeCollector collector, int light) {
        Minecraft.getInstance().getItemModelResolver().updateForLiving(ITEM, what, ItemDisplayContext.NONE, p);
        stack.pushPose();
        put(stack.last(), at);
        ITEM.submit(stack, collector, light, OverlayTexture.NO_OVERLAY, 0);
        stack.popPose();
    }

    private static void put(PoseStack.Pose pose, Matrix4f m) {
        pose.pose().set(m);
        Matrix3f n = m.get3x3(new Matrix3f()).invert().transpose();
        n.scale(1 / (float) Math.cbrt(Math.abs(n.determinant())));
        pose.normal().set(n);
    }

    // ------------------------------------------------------------------------------------------ the chain

    /** The chain is his up to this far from his eye, further out it is the world's. */
    private static final float HANDED = 2.7f;

    private void links(Matrix4f eye, Vector3f right, Vector3f left, LocalPlayer p, PoseStack stack, SubmitNodeCollector collector, int light, float partial, boolean both) {
        if (linkStack == null) linkStack = of(LINKS);
        if (both) {                                          // from fist to fist, hanging
            List<Vector3f> pts = new ArrayList<>();
            for (int i = 0; i <= 6; i++) {
                float u = i / 6f;
                pts.add(new Vector3f(right).lerp(left, u).add(0, -0.16f * Mth.sin((float) Math.PI * u) - 0.02f, 0));
            }
            along(eye, pts, LINK, LINK, p, stack, collector, light);
        }
        // the world's chain, from the end he holds
        Camera camera = Minecraft.getInstance().gameRenderer.mainCamera();
        Quaternionf back = camera.rotation().conjugate(new Quaternionf());
        Vec3 from = camera.position();
        Vector3f end = null, way = null, rest = null;
        float nearest = 5, farthest = 0;
        for (Entity e : p.level().getEntities(p, p.getBoundingBox().inflate(8), e -> e instanceof Display.ItemDisplay)) {
            Vector3f[] l = ends((Display.ItemDisplay) e, from, partial);
            if (l == null) continue;
            Vector3f near = l[0].length() < l[1].length() ? l[0] : l[1], far = near == l[0] ? l[1] : l[0];
            float dn = near.length(), df = far.length();
            if (dn < HANDED && df >= HANDED) {               // the link that leaves his reach: his part ends exactly there, its rest goes on as it was
                float lo = 0, hi = 1;
                for (int i = 0; i < 12; i++) {
                    float mid = (lo + hi) / 2;
                    if (new Vector3f(near).lerp(far, mid).length() < HANDED) lo = mid;
                    else hi = mid;
                }
                if (rest != null && df > rest.length()) continue;
                end = new Vector3f(near).lerp(far, lo);
                rest = far;
                way = new Vector3f(far).sub(near).normalize();
            } else if (rest == null && df < HANDED) {        // the anchor lies at his feet: up to there
                if (nearest == 5 && df > farthest) {
                    farthest = df;
                    end = far;
                    way = new Vector3f(far).sub(near).normalize();
                }
            } else if (rest == null && dn < nearest) {       // a gap in the world's chain: on to its next link
                nearest = dn;
                end = near;
                way = new Vector3f(far).sub(near).normalize();
            }
        }
        if (end == null) return;
        // into the hands' picture: he holds it in one, the ground has it in the other
        float k = zoom();
        back.transform(end);
        back.transform(way);
        Matrix4f local = new Matrix4f(eye).invert().mul(STILL);
        Vector3f to = local.transformPosition(new Vector3f(end.x * k, end.y * k, end.z)), w = local.transformDirection(new Vector3f(way.x * k, way.y * k, way.z)).normalize();
        float len = right.distance(to);
        Vector3f m0 = new Vector3f(to).sub(right), m1 = w.mul(len);
        int n = Math.clamp(Math.round(len / 0.34f), 2, 16);
        List<Vector3f> pts = new ArrayList<>();
        for (int i = 0; i <= n; i++) {
            float u = i / (float) n, u2 = u * u, u3 = u2 * u;
            pts.add(new Vector3f(right).mul(2 * u3 - 3 * u2 + 1).add(new Vector3f(m0).mul(u3 - 2 * u2 + u)).add(new Vector3f(to).mul(3 * u2 - 2 * u3)).add(new Vector3f(m1).mul(u3 - u2)));
        }
        along(eye, pts, LINK, 0.9f * k, p, stack, collector, light);
        if (rest != null) {
            back.transform(rest);
            along(eye, List.of(to, local.transformPosition(new Vector3f(rest.x * k, rest.y * k, rest.z))), 0.9f * k, 0.9f * k, p, stack, collector, light);
        }
    }

    /** Pieces of chain from point to point, {@code first} thick at the beginning and {@code last} at the end. */
    private static void along(Matrix4f eye, List<Vector3f> pts, float first, float last, LocalPlayer p, PoseStack stack, SubmitNodeCollector collector, int light) {
        for (int i = 1; i < pts.size(); i++) {
            Vector3f a = pts.get(i - 1), b = pts.get(i), d = new Vector3f(b).sub(a);
            float len = d.length(), thick = first + (last - first) * (i - 0.5f) / (pts.size() - 1);
            Vector3f mid = new Vector3f(a).add(b).mul(0.5f);
            if (len < 0.01f || Math.max(a.z, b.z) > -0.3f) continue;                 // beside or behind his eye
            thick *= Math.min(1, -mid.z / 0.75f);                                    // passing close by it never fills his view
            Quaternionf q = new Quaternionf().rotationTo(new Vector3f(0, 1, 0), d.div(len)).rotateY((float) Math.toRadians(45));
            model(linkStack, new Matrix4f(eye).translate(mid).rotate(q).scale(thick, len * 1.04f, thick), p, stack, collector, light);
        }
    }

    /** Where one of the world's links begins and ends, from his eye; null = that is something else. */
    private static Vector3f[] ends(Display.ItemDisplay d, Vec3 eye, float partial) {
        var item = d.itemRenderState();
        var state = d.renderState();
        if (item == null || state == null || !LINKS.equals(item.itemStack().get(DataComponents.ITEM_MODEL))) return null;
        Matrix4f t = new Matrix4f(state.transformation().get(d.calculateInterpolationProgress(partial)).getMatrix());
        Vec3 at = d.getPosition(partial).subtract(eye);
        Vector3f half = t.transformDirection(new Vector3f(0, 0.5f, 0)), mid = t.transformPosition(new Vector3f()).add((float) at.x, (float) at.y, (float) at.z);
        return new Vector3f[]{new Vector3f(mid).sub(half), mid.add(half)};
    }

    /** These links of the world's chain are in his hand now: not drawn there for him. */
    public static boolean hides(Entity e) {
        if (!(e instanceof Display.ItemDisplay d) || !looking()) return false;
        if (inside(d)) return true;
        LocalPlayer p = Minecraft.getInstance().player;
        HadalAnim h = p == null ? null : HadalAnim.own(p);
        if (h == null || !h.chain()) return false;
        Vector3f[] l = ends(d, Minecraft.getInstance().gameRenderer.mainCamera().position(), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
        return l != null && Math.min(l[0].length(), l[1].length()) < HANDED;
    }

    /** His eye is in the middle of the world's anchor (he drops through it when he leaves the boat): not a look at its insides. */
    private static boolean inside(Display.ItemDisplay d) {
        var item = d.itemRenderState();
        var state = d.renderState();
        if (item == null || state == null || !MODEL.equals(item.itemStack().get(DataComponents.ITEM_MODEL))) return false;
        float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 at = d.getPosition(partial).subtract(Minecraft.getInstance().gameRenderer.mainCamera().position());
        Vector3f mid = new Matrix4f(state.transformation().get(d.calculateInterpolationProgress(partial)).getMatrix()).transformPosition(new Vector3f());
        return mid.add((float) at.x, (float) at.y, (float) at.z).length() < 0.7f;   // riding it, his eye is 0.97 above the middle
    }

    private static boolean looking() {
        return System.nanoTime() - drawn < 200_000_000L && Minecraft.getInstance().options.getCameraType().isFirstPerson();
    }

    /** Degrees his view is knocked {up, round} right now, or null. */
    public static float[] kick() {
        return (kickPitch != 0 || kickRoll != 0) && looking() ? new float[]{kickPitch, kickRoll} : null;
    }
}
