package com.houseofel.weapons.fx;

import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Black sticky goo with a will (Kyle 2026-12-22): a boiling heap round the anchor, and thick wet arms arching out of it,
 * each wrapped round a mob, sagging, writhing, drops hanging off them. Art, numbers and Bedrock's version (one entity an
 * arm, {@code goo_arm_<blocks>}, that hauls by itself): tools/weapons/make_maw3d.py.
 */
public final class GooFx {
    /** An arm shoots out in SHOOT s, begins to haul after HAUL_AFTER s at HAUL blocks a second in heaves of BEAT s. */
    private static final double SHOOT = 0.4, HAUL_AFTER = 0.6, HAUL = 0.9375, BEAT = 1.4;
    /** This close to the anchor they are held. */
    public static final double NEAR = 1.8;
    private static final int LONGEST = 20;
    /** Pieces of all arms together that are still cheap: each is a message to every Java player whenever it moves. */
    private static final int LIGHT = 90, BUDGET = 220;

    /** Blocks an arm has pulled {@code age} seconds after it was thrown. */
    public static double pulled(double age) {
        double t = Math.max(0, age - HAUL_AFTER);
        return HAUL * (t - 0.7 * BEAT / (2 * Math.PI) * Math.sin(2 * Math.PI * t / BEAT));
    }

    private final AnchorFx fx;
    private final BubbleFx chunks;
    private final Plugin plugin;
    private final Location at;
    private final List<Arm> arms = new ArrayList<>();
    private ItemDisplay heart;
    private TextDisplay heartB;
    private int t, drawn;

    GooFx(AnchorFx fx, BubbleFx chunks, Plugin plugin, Location at) {
        this.fx = fx;
        this.chunks = chunks;
        this.plugin = plugin;
        this.at = at.clone();
        this.at.setYaw(0);
        this.at.setPitch(0);
    }

    public void tick() {
        List<Player> j = fx.viewers(at, false), b = fx.viewers(at, true);
        if (heartB == null && t < 5 && !b.isEmpty() && WeaponFxEvent.listened()) heartB = fx.carrier(at, "hel_weapons:goo_heart", 1.7, b);
        if (heart == null && !j.isEmpty()) {
            heart = piece("goo_heart");
            set(heart, new Vector3f(), new Quaternionf(), new Vector3f(0.1f, 0.05f, 0.1f), 0);
        } else if (heart != null && t % 8 == 2) {   // it boils
            float k = 1.7f * Math.min(1, (t + 8) / 16f), up = t % 16 == 2 ? 1.15f : 0.9f;
            set(heart, new Vector3f(), new Quaternionf().rotateY(t * 0.01f), new Vector3f(k * (2 - up), k * up, k * (2 - up)), 8);
        }
        if (heart != null) show(heart, j);
        if (t % 10 == 0) chunks.chunks(at.getWorld(), at.toVector().add(new Vector(0, 0.9, 0)), "goo", 4, 0.8, 2.5, 0.12, 0.7, -8);
        if (t % 24 == 12) at.getWorld().playSound(at, "block.honey_block.slide", 1.4f, 0.5f);   // a heave
        t++;
    }

    /** A new arm to {@code mob}. */
    public Arm arm(LivingEntity mob) {
        Arm a = new Arm(mob, arms.size());
        arms.add(a);
        return a;
    }

    public void remove() {
        new ArrayList<>(arms).forEach(Arm::remove);
        if (heart != null) heart.remove();
        if (heartB != null) AnchorFx.endCarrier(heartB);
        heart = null;
        heartB = null;
    }

    public final class Arm {
        private final List<ItemDisplay> pieces = new ArrayList<>();
        private final int phase, count;
        private ItemDisplay grip;
        private TextDisplay bedrock;
        private int age, since, next, every = 5;
        private double caught;
        private Vector was;

        private Arm(LivingEntity mob, int number) {
            phase = number * 37;
            // a piece about every 1.7 blocks, so a long arm isn't a short one pulled out; fewer once there are very many
            int need = Math.max(3, Math.min(12, (int) Math.round(mob.getLocation().distance(at) / 1.7)));
            count = drawn + need <= BUDGET ? need : 3;
            drawn += count + 1;
            throwOut(mob);
        }

        /** Bedrock: the entity for the distance it is caught at; it runs from here by itself. */
        private void throwOut(LivingEntity mob) {
            Location m = mob.getLocation();
            Vector d = m.toVector().subtract(at.toVector()).setY(0);
            caught = Math.max(2, Math.min(LONGEST, Math.round(d.length())));
            since = age;
            List<Player> b = fx.viewers(at, true);
            if (b.isEmpty() || !WeaponFxEvent.listened()) return;
            Location l = at.clone();
            l.setY((at.getY() + m.getY()) / 2);
            l.setYaw(VoidFx.yaw(d));
            TextDisplay old = bedrock;
            bedrock = fx.carrier(l, "hel_weapons:goo_arm_" + (int) caught, 1, b);
            if (old != null) AnchorFx.endCarrier(old);
        }

        public void tick(LivingEntity mob) {
            Vector m = mob.getLocation().toVector();
            if (age > 0 && age % 20 == 0 && bedrock != null) {
                double drawn = Math.max(NEAR, caught - pulled((age - since) / 20.0)), real = m.clone().subtract(at.toVector()).setY(0).length();
                if (Math.abs(drawn - real) > 1.6) throwOut(mob);   // held up by a wall: a new arm from where it is
            }
            if (age >= next) {
                every = drawn <= LIGHT ? 4 : drawn <= BUDGET ? 7 : 10;   // the more there are, the longer each glides
                draw(mob, m);
                next = age == 0 ? 1 + phase % every : age + every;
            }
            if (age % 14 == phase % 14) {
                chunks.chunks(at.getWorld(), at.toVector().add(m).multiply(0.5).add(new Vector(0, 1.2, 0)), "goo", 2, 0.4, 0.2, 0.09, 0.8, -9);
            }
            was = m;
            age++;
        }

        private void draw(LivingEntity mob, Vector m) {
            List<Player> j = fx.viewers(at, false);
            if (j.isEmpty()) return;
            boolean fresh = grip == null;
            if (fresh) {
                for (int i = 0; i < count; i++) pieces.add(piece("goo_piece_" + i % 2));
                grip = piece("goo_grip");
            }
            int glide = fresh ? 0 : every;
            // where it will be when the picture has glided there
            Vector end = was == null ? m.clone() : m.clone().add(m.clone().subtract(was).multiply(every));
            end.subtract(at.toVector()).add(new Vector(0, mob.getHeight() * 0.5, 0));
            float out = (float) Math.max(0.05, Math.min(1, (age + every) / 20.0 / SHOOT));
            Vector3f to = new Vector3f((float) end.getX(), (float) end.getY(), (float) end.getZ()), prev = null;
            float flat = (float) Math.hypot(to.x, to.z) * out, time = (age + every) / 20f;
            float rise = 0.45f + 0.1f * flat + 0.12f * (float) Math.sin(time * 3.5 + phase);
            for (int i = 0; i <= count; i++) {
                float u = i / (float) count, wave = (float) Math.sin(Math.PI * u);
                Vector3f p = new Vector3f(to.x * out * u, 0.8f + (to.y - 0.8f) * u * out + 4 * u * (1 - u) * rise, to.z * out * u);
                float sway = 0.16f * wave * (float) Math.sin(time * 2.6 + u * 5 + phase);
                if (flat > 0.1f) p.add(-to.z * out / flat * sway, 0.1f * wave * (float) Math.sin(time * 5.8 + u * 8.7 + phase), to.x * out / flat * sway);
                if (prev != null) {
                    Vector3f d = new Vector3f(p).sub(prev);
                    float len = Math.max(0.05f, d.length()), mid = (i - 0.5f) / count, thick = 1.45f - 1.1f * mid + 0.95f * mid * mid;
                    // along z, its hanging drops down
                    Quaternionf q = new Quaternionf().rotateY((float) Math.atan2(d.x, d.z)).rotateX((float) -Math.asin(Math.max(-1, Math.min(1, d.y / len))));
                    set(pieces.get(i - 1), new Vector3f(prev).add(p).mul(0.5f), q, new Vector3f(thick, thick, len * 1.12f), glide);
                }
                prev = p;
            }
            float w = out < 1 ? 0.05f : (float) Math.max(0.7, mob.getWidth() / 0.95), h = out < 1 ? 0.05f : (float) Math.max(0.6, mob.getHeight() / 1.9);
            set(grip, new Vector3f(to).mul(out), new Quaternionf().rotateY((float) (Math.atan2(-to.x, -to.z) + 0.1 * Math.sin(time * 4.5 + phase))).mul(MawFx.FRONT),
                    new Vector3f(w, h, w), glide);
            for (ItemDisplay d : pieces) show(d, j);
            show(grip, j);
        }

        public void remove() {
            if (arms.remove(this)) drawn -= count + 1;
            if (was != null) {   // it snaps
                chunks.chunks(at.getWorld(), at.toVector().add(was).multiply(0.5).add(new Vector(0, 1.2, 0)), "goo", 8, 0.8, 3, 0.12, 0.6, -10);
            }
            pieces.forEach(ItemDisplay::remove);
            pieces.clear();
            if (grip != null) grip.remove();
            if (bedrock != null) AnchorFx.endCarrier(bedrock);
            grip = null;
            bedrock = null;
        }
    }

    private ItemDisplay piece(String model) {
        ItemDisplay d = fx.display(at, "hel_weapons:fx/" + model, 0);
        d.setViewRange(3);
        d.setBrightness(new Display.Brightness(11, 15));
        return d;
    }

    private void show(ItemDisplay d, List<Player> viewers) {
        for (Player v : viewers) if (!v.canSee(d)) v.showEntity(plugin, d);
    }

    private static void set(ItemDisplay d, Vector3f to, Quaternionf turn, Vector3f size, int ticks) {
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(ticks);
        d.setTransformation(new Transformation(to, turn, size, new Quaternionf()));
    }
}
