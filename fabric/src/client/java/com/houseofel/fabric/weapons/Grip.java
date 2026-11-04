package com.houseofel.fabric.weapons;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.zigythebird.playeranimcore.animation.layered.modifier.AdjustmentModifier;
import com.zigythebird.playeranimcore.math.Vec3f;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.loader.api.FabricLoader;
import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Matrix4f;
import net.minecraft.network.chat.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Where the scythe sits in the hands during Better Combat's animations (Kyle 2026-11-04: "the scythe is not positioned
 * correctly", "we really need to pivot the scythe"). BC only animates the arms; the item keeps our one-handed hold.
 *
 * "aim" mode (default): every frame the shaft is pointed from the right fist through the left fist, measured from the
 * game's own hand positions right before the item is drawn (ItemInHandLayerMixin; v0.2.3 predicted them from the arm
 * angles and missed). The lower leather grip stays in the right fist (slide moves along the shaft), the blade keeps the
 * facing tuned with "turn" (roll spins it around the shaft).
 * "manual" mode: the fixed move/turn offsets only.
 *
 * Geometry (tools/export_approved_scythes.py + PAL ItemInHandLayerMixin, checked numerically 2026-11-04): in the frame
 * where PAL's right_item rotation applies (right arm frame, then Rx(-90) Ry(180) T(o)), the Eclipse's lower grip is at the
 * origin and the shaft (lower -> upper grip, 14.24 px) runs along A; model +x (blade side) is B. PAL turns the item by
 * Rz(-rot.y) Ry(-rot.z) Rx(-rot.x) and moves it by (pos.x, -pos.y, pos.z)/16 in the arm frame. Fist points in the arm
 * frame (vanilla item offset through Rx(-90) Ry(180)): right (-1, 10, -2) px, left (1, 10, -2) px.
 * Saved in config/houseofel_grip.json; tuned live with /hoel grip ...
 */
public final class Grip {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("houseofel_grip.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final double[] A = norm(new double[] {0.182372025, 0, 0.983229599});
    private static final double[] B = {-1, 0, 0};
    private static final double[][] RA = mul(rx(-Math.PI / 2), ry(Math.PI));
    private static final double DEG = Math.PI / 180;

    private static final class Values {
        String mode = "aim";
        // defaults = Kyle's in-game tuning, locked in 2026-11-04 (his config/houseofel_grip.json)
        float right = 0, up = 3, forward = 0, turnX = 60, turnY = -40, turnZ = -95, slide = 2, roll = 180;
        boolean flip = true;
        // Better Combat's two slashes are mirror images (hands swap sides): the second one (two_handed_slash_horizontal_left)
        // gets these on top of the main hold, while it plays
        boolean otherFlip = true;
        float otherRoll = 0;
        // Better Combat's held pose (idle) on top of the main hold. Kyle 2026-11-04: "for the idle can we flip the blade up"
        boolean idleFlip = false;
        float idleRoll = 210;
        // relaxed (sheathed) on the back, Kyle 2026-11-04: "move it further back like sheathed on the back". Body frame,
        // pixels: x = toward the left side, y = down from the neck, z = behind; tilt = shaft lean from vertical
        float backX = -3, backY = 11, backZ = 3.5f, backTilt = 35, backRoll;
    }

    private static Values v = new Values();

    private Grip() { }

    /** right-hand scythe placed by aimPose this frame (Better Combat mode, aim mode, BC animation playing) */
    public static boolean aiming(int entityId) {
        return "aim".equals(v.mode) && WeaponClient.betterCombatPosing(entityId);
    }

    public static int phase(int entityId) {
        return WeaponClient.bcPhase(entityId);
    }

    /** PAL right_item offset: only the fixed manual offsets (aim mode places the item itself, in ItemInHandLayerMixin) */
    static Optional<AdjustmentModifier.PartModifier> modifier() {
        if ("aim".equals(v.mode)) return Optional.empty();
        return Optional.of(new AdjustmentModifier.PartModifier(
                new Vec3f(v.turnX * (float) DEG, v.turnY * (float) DEG, v.turnZ * (float) DEG), new Vec3f(v.right, v.up, v.forward)));
    }

    /**
     * Replaces the item pose (just before the item is drawn) with: lower grip in the right fist, shaft (A) aimed at the
     * left fist, blade (B) facing as tuned with "turn" relative to the right hand, then roll / slide. right and left are
     * the game's own fist matrices this frame (same space as the pose stack).
     */
    /** relaxed: scythe worn diagonally across the back (lower grip at the right hip, blade over the left shoulder) */
    public static void backPose(PoseStack.Pose pose, Matrix4f body) {
        double[][] m = new double[3][3];
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) m[i][j] = body.get(j, i);
        double s = Math.sqrt(m[0][0] * m[0][0] + m[1][0] * m[1][0] + m[2][0] * m[2][0]);
        if (s < 1e-6) return;
        double[][] rot = new double[3][3];
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) rot[i][j] = m[i][j] / s;
        double t = v.backTilt * DEG;
        double[] local = {v.backX / 16.0, v.backY / 16.0, v.backZ / 16.0};
        double[] p = add(new double[] {body.m30(), body.m31(), body.m32()}, mulv(m, local));
        double[] dn = norm(mulv(rot, new double[] {Math.sin(t), -Math.cos(t), 0}));   // up and toward the left shoulder
        double[] bRef = mulv(rot, new double[] {Math.cos(t), Math.sin(t), 0});       // blade lying flat on the back
        double[][] r = mul(axisAngle(dn, v.backRoll * DEG), mul(frame(dn, bRef), transpose(frame(A, B))));
        setPose(pose, r, s, p);
    }

    private static void setPose(PoseStack.Pose pose, double[][] r, double s, double[] p) {
        pose.pose().set(
                (float) (r[0][0] * s), (float) (r[1][0] * s), (float) (r[2][0] * s), 0,
                (float) (r[0][1] * s), (float) (r[1][1] * s), (float) (r[2][1] * s), 0,
                (float) (r[0][2] * s), (float) (r[1][2] * s), (float) (r[2][2] * s), 0,
                (float) p[0], (float) p[1], (float) p[2], 1);
        pose.normal().set(
                (float) r[0][0], (float) r[1][0], (float) r[2][0],
                (float) r[0][1], (float) r[1][1], (float) r[2][1],
                (float) r[0][2], (float) r[1][2], (float) r[2][2]);
    }

    public static boolean onBack(int entityId) {
        return WeaponClient.onBack(entityId);
    }

    /** phase: 0 = first slash, 1 = second (mirrored) slash, 2 = held pose (idle) */
    public static void aimPose(PoseStack.Pose pose, Matrix4f right, Matrix4f left, int phase) {
        double[] fr = {right.m30(), right.m31(), right.m32()}, fl = {left.m30(), left.m31(), left.m32()};
        boolean flip = v.flip ^ (phase == 1 && v.otherFlip) ^ (phase == 2 && v.idleFlip);
        double roll = v.roll + (phase == 1 ? v.otherRoll : 0) + (phase == 2 ? v.idleRoll : 0);
        if (flip) {                                   // reversed hold: lower grip in the left fist, blade past the right
            double[] t = fr; fr = fl; fl = t;
        }
        double[] d = sub(fl, fr);
        if (len(d) < 1e-5) return;
        double[] dn = norm(d);
        double[][] m = new double[3][3];
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) m[i][j] = right.get(j, i);
        double s = Math.sqrt(m[0][0] * m[0][0] + m[1][0] * m[1][0] + m[2][0] * m[2][0]);
        if (s < 1e-6) return;
        double[][] rot = new double[3][3];
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) rot[i][j] = m[i][j] / s;
        double[] bRef = mulv(rot, mulv(palRotation(v.turnX * DEG, v.turnY * DEG, v.turnZ * DEG), B));
        double[][] r = mul(axisAngle(dn, roll * DEG), mul(frame(dn, bRef), transpose(frame(A, B))));
        double[] p = add(fr, scale(dn, v.slide / 16.0 * s));
        pose.pose().set(
                (float) (r[0][0] * s), (float) (r[1][0] * s), (float) (r[2][0] * s), 0,
                (float) (r[0][1] * s), (float) (r[1][1] * s), (float) (r[2][1] * s), 0,
                (float) (r[0][2] * s), (float) (r[1][2] * s), (float) (r[2][2] * s), 0,
                (float) p[0], (float) p[1], (float) p[2], 1);
        pose.normal().set(
                (float) r[0][0], (float) r[1][0], (float) r[2][0],
                (float) r[0][1], (float) r[1][1], (float) r[2][1],
                (float) r[0][2], (float) r[1][2], (float) r[2][2]);
    }

    /** PAL's item rotation for bone rot (x, y, z): Rz(-y) Ry(-z) Rx(-x) */
    private static double[][] palRotation(double x, double y, double z) {
        return mul(rz(-y), mul(ry(-z), rx(-x)));
    }

    // --- small 3x3 helpers (row-major) ---
    private static double[][] rx(double t) {
        double c = Math.cos(t), s = Math.sin(t);
        return new double[][] {{1, 0, 0}, {0, c, -s}, {0, s, c}};
    }

    private static double[][] ry(double t) {
        double c = Math.cos(t), s = Math.sin(t);
        return new double[][] {{c, 0, s}, {0, 1, 0}, {-s, 0, c}};
    }

    private static double[][] rz(double t) {
        double c = Math.cos(t), s = Math.sin(t);
        return new double[][] {{c, -s, 0}, {s, c, 0}, {0, 0, 1}};
    }

    /** ModelPart.translateAndRotate: rotationZYX(zRot, yRot, xRot) = Rz Ry Rx */
    private static double[][] rzyx(double z, double y, double x) {
        return mul(rz(z), mul(ry(y), rx(x)));
    }

    private static double[][] axisAngle(double[] k, double t) {
        double c = Math.cos(t), s = Math.sin(t), u = 1 - c, x = k[0], y = k[1], z = k[2];
        return new double[][] {
                {c + x * x * u, x * y * u - z * s, x * z * u + y * s},
                {y * x * u + z * s, c + y * y * u, y * z * u - x * s},
                {z * x * u - y * s, z * y * u + x * s, c + z * z * u}};
    }

    /** columns: e1 = u, e2 = v made perpendicular to u, e3 = e1 x e2 */
    private static double[][] frame(double[] u, double[] w) {
        double[] e1 = norm(u);
        double[] e2 = sub(w, scale(e1, dot(w, e1)));
        if (len(e2) < 1e-6) e2 = Math.abs(e1[1]) < 0.9 ? new double[] {0, 1, 0} : new double[] {1, 0, 0};
        e2 = norm(sub(e2, scale(e1, dot(e2, e1))));
        double[] e3 = {e1[1] * e2[2] - e1[2] * e2[1], e1[2] * e2[0] - e1[0] * e2[2], e1[0] * e2[1] - e1[1] * e2[0]};
        return new double[][] {{e1[0], e2[0], e3[0]}, {e1[1], e2[1], e3[1]}, {e1[2], e2[2], e3[2]}};
    }

    private static double[][] mul(double[][] p, double[][] q) {
        double[][] o = new double[3][3];
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) for (int k = 0; k < 3; k++) o[i][j] += p[i][k] * q[k][j];
        return o;
    }

    private static double[][] transpose(double[][] p) {
        double[][] o = new double[3][3];
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) o[i][j] = p[j][i];
        return o;
    }

    private static double[] mulv(double[][] p, double[] x) {
        return new double[] {dot(p[0], x), dot(p[1], x), dot(p[2], x)};
    }

    private static double dot(double[] p, double[] q) {
        return p[0] * q[0] + p[1] * q[1] + p[2] * q[2];
    }

    private static double[] add(double[] p, double[] q) {
        return new double[] {p[0] + q[0], p[1] + q[1], p[2] + q[2]};
    }

    private static double[] sub(double[] p, double[] q) {
        return new double[] {p[0] - q[0], p[1] - q[1], p[2] - q[2]};
    }

    private static double[] scale(double[] p, double s) {
        return new double[] {p[0] * s, p[1] * s, p[2] * s};
    }

    private static double len(double[] p) {
        return Math.sqrt(dot(p, p));
    }

    private static double[] norm(double[] p) {
        return scale(p, 1 / len(p));
    }

    // --- config + commands ---
    static void load() {
        try {
            if (Files.exists(FILE)) v = GSON.fromJson(Files.readString(FILE), Values.class);
            if (v.mode == null) v.mode = "aim";
        } catch (Exception ignored) {
            v = new Values();
        }
    }

    private static void save() {
        try {
            Files.writeString(FILE, GSON.toJson(v));
        } catch (Exception ignored) {
        }
    }

    private static int report(FabricClientCommandSource s) {
        s.sendFeedback(Component.literal(String.format("Grip (%s%s): slide %.1f | roll %.0f | other swing: %sroll %.0f | idle: %sroll %.0f | back: %.1f %.1f %.1f tilt %.0f roll %.0f | turn %.0f %.0f %.0f | move %.1f %.1f %.1f",
                v.mode, v.flip ? ", flipped" : "", v.slide, v.roll, v.otherFlip ? "flipped, " : "", v.otherRoll, v.idleFlip ? "flipped, " : "", v.idleRoll, v.backX, v.backY, v.backZ, v.backTilt, v.backRoll, v.turnX, v.turnY, v.turnZ, v.right, v.up, v.forward)));
        return 1;
    }

    private static int set(FabricClientCommandSource s, Runnable change) {
        change.run();
        save();
        return report(s);
    }

    static LiteralArgumentBuilder<FabricClientCommandSource> command() {
        return ClientCommands.literal("grip")
                .executes(c -> {
                    c.getSource().sendFeedback(Component.literal("/hoel grip slide <px> | roll <deg> | flip | other flip | other roll <deg> | idle flip | idle roll <deg> | back move <left> <down> <out> | back tilt <deg> | back roll <deg> | aim | manual | show | reset"
                            + "  (manual mode: move <right> <up> <forward>, turn <x> <y> <z>)"));
                    return report(c.getSource());
                })
                .then(ClientCommands.literal("slide").then(ClientCommands.argument("px", FloatArgumentType.floatArg())
                        .executes(c -> set(c.getSource(), () -> v.slide += FloatArgumentType.getFloat(c, "px")))))
                .then(ClientCommands.literal("roll").then(ClientCommands.argument("deg", FloatArgumentType.floatArg())
                        .executes(c -> set(c.getSource(), () -> v.roll += FloatArgumentType.getFloat(c, "deg")))))
                .then(ClientCommands.literal("back")
                        .then(ClientCommands.literal("move")
                                .then(ClientCommands.argument("left", FloatArgumentType.floatArg())
                                        .then(ClientCommands.argument("down", FloatArgumentType.floatArg())
                                                .then(ClientCommands.argument("out", FloatArgumentType.floatArg()).executes(c -> set(c.getSource(), () -> {
                                                    v.backX += FloatArgumentType.getFloat(c, "left");
                                                    v.backY += FloatArgumentType.getFloat(c, "down");
                                                    v.backZ += FloatArgumentType.getFloat(c, "out");
                                                }))))))
                        .then(ClientCommands.literal("tilt").then(ClientCommands.argument("deg", FloatArgumentType.floatArg())
                                .executes(c -> set(c.getSource(), () -> v.backTilt += FloatArgumentType.getFloat(c, "deg")))))
                        .then(ClientCommands.literal("roll").then(ClientCommands.argument("deg", FloatArgumentType.floatArg())
                                .executes(c -> set(c.getSource(), () -> v.backRoll += FloatArgumentType.getFloat(c, "deg"))))))
                .then(ClientCommands.literal("idle")
                        .then(ClientCommands.literal("flip").executes(c -> set(c.getSource(), () -> v.idleFlip = !v.idleFlip)))
                        .then(ClientCommands.literal("roll").then(ClientCommands.argument("deg", FloatArgumentType.floatArg())
                                .executes(c -> set(c.getSource(), () -> v.idleRoll += FloatArgumentType.getFloat(c, "deg"))))))
                .then(ClientCommands.literal("other")
                        .then(ClientCommands.literal("flip").executes(c -> set(c.getSource(), () -> v.otherFlip = !v.otherFlip)))
                        .then(ClientCommands.literal("roll").then(ClientCommands.argument("deg", FloatArgumentType.floatArg())
                                .executes(c -> set(c.getSource(), () -> v.otherRoll += FloatArgumentType.getFloat(c, "deg"))))))
                .then(ClientCommands.literal("flip").executes(c -> set(c.getSource(), () -> v.flip = !v.flip)))
                .then(ClientCommands.literal("aim").executes(c -> set(c.getSource(), () -> v.mode = "aim")))
                .then(ClientCommands.literal("manual").executes(c -> set(c.getSource(), () -> v.mode = "manual")))
                .then(ClientCommands.literal("move")
                        .then(ClientCommands.argument("right", FloatArgumentType.floatArg())
                                .then(ClientCommands.argument("up", FloatArgumentType.floatArg())
                                        .then(ClientCommands.argument("forward", FloatArgumentType.floatArg()).executes(c -> set(c.getSource(), () -> {
                                            v.right += FloatArgumentType.getFloat(c, "right");
                                            v.up += FloatArgumentType.getFloat(c, "up");
                                            v.forward += FloatArgumentType.getFloat(c, "forward");
                                        }))))))
                .then(ClientCommands.literal("turn")
                        .then(ClientCommands.argument("x", FloatArgumentType.floatArg())
                                .then(ClientCommands.argument("y", FloatArgumentType.floatArg())
                                        .then(ClientCommands.argument("z", FloatArgumentType.floatArg()).executes(c -> set(c.getSource(), () -> {
                                            v.turnX += FloatArgumentType.getFloat(c, "x");
                                            v.turnY += FloatArgumentType.getFloat(c, "y");
                                            v.turnZ += FloatArgumentType.getFloat(c, "z");
                                        }))))))
                .then(ClientCommands.literal("show").executes(c -> report(c.getSource())))
                .then(ClientCommands.literal("reset").executes(c -> set(c.getSource(), () -> v = new Values())));
    }
}
