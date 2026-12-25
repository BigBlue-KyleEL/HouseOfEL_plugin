package com.houseofel.fabric.base;

import com.houseofel.fabric.weapons.FinishedPose;
import com.houseofel.fabric.weapons.Grip;
import com.houseofel.fabric.weapons.HadalAnim;
import com.houseofel.fabric.weapons.HadalHold;
import com.zigythebird.playeranim.api.PlayerAnimationAccess;
import com.zigythebird.playeranimcore.animation.layered.IAnimation;
import com.zigythebird.playeranimcore.bones.PlayerAnimBone;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.monster.Strider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import org.joml.Matrix4f;

import static com.houseofel.fabric.base.Body.*;

/**
 * {@link Mover} on one player: feeds it with what he does each tick and puts its pose on the skin, below every weapon clip
 * (their layers are 1500 and up). Everything it writes is absolute: Entity Model Features hands the finished pose back
 * when the skin is posed a second time in a frame.
 */
public final class BaseLayer implements IAnimation {
    static final Identifier LAYER = Identifier.fromNamespaceAndPath("houseofel", "base");
    /** The game draws a sneaking player this much lower; the tables stand on the real ground. */
    private static final double SNEAKING = 2 / .9375;
    /** Our sneak's bend at the hips, for what a weapon clip poses above it. */
    private static final double SNEAK_LEAN = 37;
    private static final String[] BONES = {"torso", "head", "right_arm", "left_arm", "right_leg", "left_leg"};

    private final Avatar avatar;
    private final Mover mover = new Mover();
    private final Mover.Env env = new Mover.Env();
    private int ticked = -1, hovering, usedTicks, usedFor, usedKind;
    private int usedItem;
    /** Off while he glides on an elytra, sleeps or spins with a riptide trident. */
    private double weight = 1, was = 1;
    private boolean lefty;

    // ---- this frame
    private double[] shown;
    private double partial, seen = -1, lift, away;
    private final double[] game = new double[2];
    /** The game's own pose of the six parts: offsets 3, turn 9. */
    private final double[][] vanilla = new double[6][];
    private double lookYaw, lookPitch, swimShift;

    BaseLayer(Avatar avatar) {
        this.avatar = avatar;
    }

    public static BaseLayer of(Avatar a) {
        return PlayerAnimationAccess.getPlayerAnimationLayer(a, LAYER) instanceof BaseLayer l ? l : null;
    }

    /** The base movement of this player if it is on him now, else null. */
    public static BaseLayer on(int entityId) {
        if (!BaseMovement.on()) return null;
        var level = Minecraft.getInstance().level;
        BaseLayer l = level != null && level.getEntity(entityId) instanceof Avatar a ? of(a) : null;
        return l != null && l.isActive() ? l : null;
    }

    public static BaseLayer on(Avatar a) {
        BaseLayer l = BaseMovement.on() ? of(a) : null;
        return l != null && l.isActive() ? l : null;
    }

    // ------------------------------------------------------------------------------------------ once a tick

    void tick() {
        if (avatar.tickCount == ticked) return;              // the game is paused, or this one stands still in time
        ticked = avatar.tickCount;
        double dx = avatar.getX() - avatar.xo, dy = avatar.getY() - avatar.yo, dz = avatar.getZ() - avatar.zo;
        if (dx * dx + dy * dy + dz * dz > 36) dx = dy = dz = 0;       // sent somewhere else
        boolean ground = grounded(dy), flying = avatar instanceof Player p && p.getAbilities().flying;
        // others do not tell that they fly: hanging in the air without falling is flying
        hovering = !ground && !avatar.isPassenger() && Math.abs(dy) < .03 ? hovering + 1 : 0;
        lefty = avatar.getMainArm() == HumanoidArm.LEFT;
        double side = lefty ? -1 : 1;                        // a left-handed player is the same man in the mirror
        env.sneak = avatar.isCrouching();
        env.swim = avatar.isVisuallySwimming();
        env.climb = avatar.onClimbable() && !ground && !flying && !avatar.isPassenger() && !avatar.isSpectator();
        env.water = (avatar.isInWater() || hovering > 8) && !env.climb;
        env.y = avatar.getY();
        ride();
        use();
        mover.hold = !avatar.getMainHandItem().isEmpty() && !Grip.onBack(avatar.getId());
        mover.heavy = HadalAnim.carries(avatar);
        mover.tick(dx * side, dz, dy, ground, avatar.isSprinting(), (180 - avatar.yBodyRot) * side, env);
        was = weight;
        weight += Math.clamp((leftToGame() ? 0 : 1) - weight, -.25, .25);
    }

    private boolean leftToGame() {
        return avatar.isFallFlying() || avatar.isSleeping() || avatar.isAutoSpinAttack();
    }

    /** The client is only told that other players stand on something, late and not always: look for the ground itself. */
    private boolean grounded(double dy) {
        if (avatar instanceof LocalPlayer) return avatar.onGround();
        if (dy > .02 && !avatar.onGround()) return false;
        return avatar.onGround() && Math.abs(dy) < .02 || !avatar.level().noCollision(avatar, avatar.getBoundingBox().move(0, -.08, 0));
    }

    private void ride() {
        Entity v = avatar.getVehicle();
        env.ride = Mover.NO_RIDE;
        if (v == null) return;
        env.ride = Mover.SIT;
        if (v instanceof AbstractBoat boat && boat.getControllingPassenger() == avatar) {
            env.ride = Mover.BOAT;
            double[] o = BoatOars.row(boat);
            env.oarL = o[lefty ? 1 : 0];
            env.oarR = o[lefty ? 0 : 1];
        } else if (v instanceof AbstractHorse || v instanceof Pig || v instanceof Strider) {
            env.ride = Mover.HORSE;
            env.gait = ((LivingEntity) v).walkAnimation.position() * .6662 / (2 * Math.PI);       // the animal's own legs
            env.go = Math.min(1, Math.hypot(v.getX() - v.xo, v.getZ() - v.zo) / .36);
        }
    }

    private void use() {
        ItemStack item = avatar.getUseItem();
        ItemUseAnimation how = avatar.isUsingItem() ? item.getUseAnimation() : ItemUseAnimation.NONE;
        env.use = how == ItemUseAnimation.EAT ? Mover.EAT : how == ItemUseAnimation.DRINK ? Mover.DRINK : how == ItemUseAnimation.BOW ? Mover.DRAW : Mover.NOTHING;
        env.ate = env.shot = env.burp = false;
        if (env.use != Mover.NOTHING) {
            env.other = (avatar.getUsedItemHand() == InteractionHand.OFF_HAND);
            usedFor = item.getUseDuration(avatar);
            usedTicks = avatar.getTicksUsingItem();
            usedItem = BuiltInRegistries.ITEM.getKey(item.getItem()).hashCode() * 31 + item.getCount();
            env.used = Math.max(1, usedTicks);
            // the crunches: remaining ticks a multiple of 4, after 21.875% of the time
            int first = (int) Math.ceil(usedFor * .21875);
            env.firstBite = first + Math.floorMod(usedFor - first, 4);
        } else if (usedKind == Mover.EAT || usedKind == Mover.DRINK) {
            env.ate = usedTicks >= usedFor - 3;              // otherwise he stopped in the middle
            env.burp = usedKind == Mover.DRINK || burps();
        } else if (usedKind == Mover.DRAW) {
            env.shot = usedTicks >= 3 && avatar.getItemInHand(env.other ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND).getUseAnimation() == ItemUseAnimation.BOW;
        }
        usedKind = env.use;
    }

    /**
     * Three meals in ten end with the burp, and every player has to see the same one. The tick itself differs a little from
     * client to client, so: who he is, what he ate, how many he had of it, and the time to ten seconds.
     */
    private boolean burps() {
        long h = avatar.getUUID().getMostSignificantBits() ^ avatar.getUUID().getLeastSignificantBits() * 31 ^ usedItem * 0x9E3779B97F4A7C15L ^ (avatar.level().getGameTime() / 200) * 0xC2B2AE3D27D4EB4FL;
        h = (h ^ h >>> 33) * 0xFF51AFD7ED558CCDL;
        h = (h ^ h >>> 33) * 0xC4CEB9FE1A85EC53L;
        return ((h ^ h >>> 33) >>> 11) * 0x1p-53 < BaseTables.burpChance;
    }

    // ------------------------------------------------------------------------------------------ once a frame

    /** After the game has posed him, before any animation: our pose for this frame. */
    public static void prepare(AvatarRenderState s, HumanoidModel<?> m) {
        if (!BaseMovement.on()) return;
        var level = Minecraft.getInstance().level;
        if (level == null || !(level.getEntity(s.id) instanceof Avatar a)) return;
        BaseLayer l = of(a);
        if (l != null && l.ticked >= 0) l.pose(s, m);
    }

    private void pose(AvatarRenderState s, HumanoidModel<?> m) {
        ModelPart[] parts = {m.body, m.head, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg};
        for (int i = 0; i < 6; i++) vanilla[i] = read(parts[i]);
        double t = s.ageInTicks;
        partial = Math.clamp(t - ticked, 0, 1);
        double dt = seen < 0 || t < seen || t - seen > 10 ? 10 : t - seen;
        seen = t;
        lookYaw = -s.yRot;
        lookPitch = -s.xRot * (1 - s.swimAmount);
        double[] o = lefty ? Mover.mirror(mover.pose(partial, -lookYaw, lookPitch)) : mover.pose(partial, lookYaw, lookPitch);
        arms(o, s, dt);
        // the game's own offsets: lower while sneaking, and lying flat a whole block at once where the look eases it
        swimShift = s.swimAmount - (s.isVisuallySwimming && s.swimAmount > 0 ? 1 : 0);
        lift = -swimShift * Mover.PXB + (s.isCrouching ? SNEAKING : 0);
        away = swimShift * .3 * Mover.PXB;
        for (int i = 0; i < 42; i += 7) {
            o[i + 1] += lift;
            o[i + 2] += away;
        }
        double w = was + (weight - was) * partial;
        if (w < 1) {
            double[] g = new double[42];
            for (int i = 0; i < 6; i++) set(g, i, vanilla[i], turnOf(vanilla[i]), 0);
            blend(g, o, w, 0, 6);
            o = g;
        }
        shown = o;
    }

    /** What the game does with his arms goes on top: a swing, a shield, a crossbow ... Those arms are left to it, on our torso. */
    private void arms(double[] o, AvatarRenderState s, double dt) {
        HumanoidArm swings = s.swingAnimation > 0 && s.currentSwing != null ? s.currentSwing.hand().asArm(s.mainArm) : null;
        if (swings != null) {                                // the shoulders turn with the blow
            double[] t = turned(o, TORSO), neck = add(PIV[TORSO], pos(o, TORSO));
            if (Math.abs(vanilla[TORSO][5]) > 1e-4) {        // (only the turn to the side, not the game's own bend of a sneaking back)
                double[] r = mul(t, ry(Math.toDegrees(Math.atan2(vanilla[TORSO][5], vanilla[TORSO][11]))), flip(t));
                for (int n : new int[]{TORSO, ARM_R, ARM_L}) {
                    double[] at = sub(add(Body.on(r, sub(add(PIV[n], pos(o, n)), neck)), neck), PIV[n]);
                    set(o, n, at, mul(r, turned(o, n)), o[n * 7 + 6]);
                }
            }
        }
        boolean both = twoHands(s.rightArmPose) || twoHands(s.leftArmPose), anchor = HadalHold.holds(s);
        for (int side = 0; side < 2; side++) {
            HumanoidArm arm = side == 0 ? HumanoidArm.RIGHT : HumanoidArm.LEFT;
            HumanoidModel.ArmPose pose = side == 0 ? s.rightArmPose : s.leftArmPose;
            boolean aims = both || theGames(pose) || anchor && side == 0, strikes = swings == arm;
            game[side] = Math.clamp(game[side] + (aims || strikes ? dt : -dt / 4), 0, 1);
            if (game[side] <= 0) continue;
            int n = side == 0 ? ARM_R : ARM_L;
            double[] body = turnOf(vanilla[TORSO]), back = flip(body), v = vanilla[n], a = turnOf(v);
            double[] shoulder = Body.on(back, sub(add(PIV[n], v), add(PIV[TORSO], vanilla[TORSO])));
            double[] t = turned(o, TORSO), at = sub(add(add(PIV[TORSO], pos(o, TORSO)), Body.on(t, shoulder)), PIV[n]);
            if (!aims) {                                     // the blow itself, without the game's own swinging along with his steps
                double step = Math.cos(s.walkAnimationPos * .6662 + (side == 0 ? Math.PI : 0)) * s.walkAnimationSpeed / Math.max(1, s.speedValue) * (pose == HumanoidModel.ArmPose.ITEM ? .5 : 1);
                a = mul(t, mul(back, a, rx(Math.toDegrees(step))));
            }
            double[] q = o.clone();
            set(q, n, at, a, 0);
            blend(o, q, game[side], n, n + 1);
        }
    }

    private static boolean twoHands(HumanoidModel.ArmPose p) {
        return p != null && p != HumanoidModel.ArmPose.BOW_AND_ARROW && p.isTwoHanded();
    }

    private static boolean theGames(HumanoidModel.ArmPose p) {
        return p != null && switch (p) {
            case EMPTY, ITEM, BOW_AND_ARROW -> false;
            default -> true;
        };
    }

    /** A part as the game has it, in the tables' space: offset 3, turn 9. */
    private static double[] read(ModelPart p) {
        PartPose i = p.getInitialPose();
        double[] m = rot(-Math.toDegrees(p.xRot), -Math.toDegrees(p.yRot), Math.toDegrees(p.zRot)), o = new double[12];
        o[0] = i.x() - p.x;
        o[1] = i.y() - p.y;
        o[2] = p.z - i.z();
        System.arraycopy(m, 0, o, 3, 9);
        return o;
    }

    private static double[] turnOf(double[] part) {
        return java.util.Arrays.copyOfRange(part, 3, 12);
    }

    @Override
    public boolean isActive() {
        return BaseMovement.on() && shown != null && Math.max(weight, was) > 0;
    }

    @Override
    @SuppressWarnings("removal")
    public void get3DTransform(PlayerAnimBone bone) {
        double[] o = shown;
        for (int n = 0; n < 6; n++) {
            if (!BONES[n].equals(bone.name)) continue;
            int i = n * 7;
            bone.position.set((float) -o[i], (float) o[i + 1], (float) o[i + 2]);
            bone.rotation.set((float) Math.toRadians(-o[i + 3]), (float) Math.toRadians(-o[i + 4]), (float) Math.toRadians(o[i + 5]));
            bone.bend = (float) Math.toRadians(-o[i + 6]);
            return;
        }
    }

    // ------------------------------------------------------------------------------------------ for the weapon clips above

    public Mover mover() {
        return mover;
    }

    public double partial() {
        return partial;
    }

    /** The middle between his hip joints: there the upper body of a clip without legs sits. */
    public double[] hips() {
        return Body.hips(shown);
    }

    /** The lower end of our own body: there a walking or running clip sits. */
    public double[] waist() {
        return Body.waist(shown);
    }

    /** What the game's own offsets are off by: up, back. Everything he is drawn with has to move by it. */
    public double lift() {
        return lift;
    }

    public double away() {
        return away;
    }

    public double[] torsoAt() {
        return pos(shown, TORSO);
    }

    public double[] torso() {
        return turned(shown, TORSO);
    }

    /** How far a sneaking player bends over, degrees. */
    public double lean() {
        return SNEAK_LEAN * mover.weight(Mover.SNEAK, partial);
    }

    /** Where he looks, on top of a clip's own head. */
    public double[] look() {
        return mul(ry(lookYaw), rx(lookPitch));
    }

    // ------------------------------------------------------------------------------------------ the bow in his hand

    /** The bow as it is drawn lies differently in the fist than a carried one. Null: nothing to change. */
    public static Matrix4f bow(AvatarRenderState s, HumanoidArm arm) {
        BaseLayer l = on(s.id);
        if (l == null || l.mover.bow == null || Math.min(l.was, l.weight) < 1) return null;
        boolean left = l.mover.other() != l.lefty;
        if (left != (arm == HumanoidArm.LEFT)) return null;
        ItemStack held = left ? s.leftHandItemStack : s.rightHandItemStack;
        if (held == null || held.getUseAnimation() != ItemUseAnimation.BOW) return null;
        double w = l.mover.bowWeight, f = 1 / .9;
        double[] a = scaled(BOW.m(), f), r = turn(a, scaled(l.mover.bow.m(), f), w), at = mad(mad(new double[3], BOW.o(), 1 - w), l.mover.bow.o(), w);
        double[] m = mul(r, flip(a)), move = sub(add(Body.on(m, PIV[ARM_R]), sub(at, Body.on(m, BOW.o()))), PIV[ARM_R]);
        if (left) {
            for (int i : new int[]{1, 2, 3, 6}) m[i] = -m[i];
            move[0] = -move[0];
        }
        // into the arm part's space: half a turn about z; then around the way the game holds an item
        Matrix4f g = new Matrix4f((float) m[0], (float) m[3], (float) -m[6], 0, (float) m[1], (float) m[4], (float) -m[7], 0,
                (float) -m[2], (float) -m[5], (float) m[8], 0, (float) (-move[0] / 16), (float) (-move[1] / 16), (float) (move[2] / 16), 1);
        Matrix4f hold = new Matrix4f().rotateX((float) (-Math.PI / 2)).rotateY((float) Math.PI).translate((left ? -1 : 1) / 16f, 2 / 16f, -10 / 16f);
        return new Matrix4f(hold).invert().mul(g).mul(hold);
    }

    private static double[] scaled(double[] m, double k) {
        double[] o = new double[9];
        for (int i = 0; i < 9; i++) o[i] = m[i] * k;
        return o;
    }
}
