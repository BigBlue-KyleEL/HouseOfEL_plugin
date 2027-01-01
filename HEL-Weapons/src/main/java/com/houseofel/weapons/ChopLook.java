package com.houseofel.weapons;

import com.houseofel.weapons.engine.ChopPath;
import com.houseofel.weapons.engine.ChopSwing;
import com.houseofel.weapons.engine.LeekClip;
import com.houseofel.weapons.engine.ScytheFrames;
import com.houseofel.weapons.engine.ScytheSkill;
import com.houseofel.weapons.fx.ClientChannel;
import com.houseofel.weapons.fx.LeekFx;
import com.houseofel.weapons.fx.ScytheDisplays;
import com.houseofel.weapons.fx.ScytheFx;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * What the All Might Chop looks like (film 5, tools/weapons/leek_v2/fx_chop.py). Bedrock: one entity each for the giant leek,
 * Quaver on its tip and what a hit feeds into it; they know the way through his hands themselves and hear only numbers.
 * Java: one display each, moved along {@link ChopPath}. Around them the stage, the swing's trail, the slam. Everything of one
 * Chop hangs on one {@link Show}: {@link Show#end} takes all of it away, the slam's last pieces run out by themselves.
 */
public final class ChopLook {
    /** Pictures in the pack are drawn at the art's size; a giant's parts are not on his body, so not at its scale. */
    private static final double RIGHT_SIZE = 1;
    private static final int FED = 3, FED_TICKS = 10;

    private final Plugin plugin;
    private final LeekFx fx;
    private final LeekPose pose;
    private final double viewRange;
    private final ChopBlocks blocks;
    private ScytheFrames frames;

    ChopLook(Plugin plugin, LeekFx fx, LeekPose pose, double viewRange) {
        this.plugin = plugin;
        this.fx = fx;
        this.pose = pose;
        this.viewRange = viewRange;
        this.blocks = new ChopBlocks(plugin, fx.java(), viewRange);
    }

    void frames(ScytheFrames frames) {
        this.frames = frames;
    }

    /** Quaver is on the giant leek's tip, or on his way down from it: he is drawn here, for everyone. */
    static boolean rides(LeekPose pose, Player p) {
        LeekClip c = pose.playing(p);
        return c == LeekClip.CHOP_STANCE || c == LeekClip.CHOP_SWING && pose.ticks(p) < ChopPath.LANDED;
    }

    void clear() {
        blocks.clear();
    }

    int count() {
        return blocks.count();
    }

    /** He takes the stance. {@code fixed}: the leek stays at today's point instead of following his hands. */
    Show start(Player p, boolean fixed) {
        return new Show(p, fixed);
    }

    /** Close enough to see a Chop at {@code at}: the giant leek is shown to him, and he hears its boom. */
    boolean sees(Player v, Location at) {
        return v.getWorld() == at.getWorld() && v.getLocation().distanceSquared(at) <= viewRange * viewRange;
    }

    boolean bedrock(Player v) {
        return fx.bedrock().test(v);
    }

    private static ItemStack picture(String sheet, int n) {
        return ScytheDisplays.picture(new ItemStack(Material.PAPER), sheet, n);
    }

    /** One Java display that stands at his feet; its model goes where the path says. */
    private final class Moved {
        private final String sheet;
        private final double size;
        private final Map<String, Integer> pictures;
        private final ItemDisplay d;
        private final Set<UUID> shown = new HashSet<>();
        private int now = -1;

        Moved(String sheet, Location at) {
            this.sheet = sheet;
            this.size = frames.of(sheet).scale();
            this.pictures = frames.of(sheet).frames();
            this.d = at.getWorld().spawn(at, ItemDisplay.class, e -> {
                e.setPersistent(false);
                e.setVisibleByDefault(false);
                e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                e.setShadowRadius(0);
                e.setViewRange(3);
                e.setTeleportDuration(1);
                e.setBrightness(new Display.Brightness(15, 15));
                e.addScoreboardTag(ScytheFx.TAG);
                e.addScoreboardTag(ScytheFx.OWN);
            });
        }

        void show(Location at, String picture, Vector3d place, Quaternionf turn, double scale, boolean first) {
            int n = pictures.get(picture);
            if (n != now) d.setItemStack(picture(sheet, now = n));
            d.teleport(at);
            float k = (float) (size * scale);
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(first ? 0 : 1);
            d.setTransformation(new Transformation(new Vector3f(place), new Quaternionf(turn), new Vector3f(k, k, k), new Quaternionf()));
        }

        void viewers(Location at) {
            for (Player v : at.getWorld().getPlayers()) {
                if (fx.java().test(v) && sees(v, at) && shown.add(v.getUniqueId())) v.showEntity(plugin, d);
            }
        }
    }

    final class Show {
        private final Player p;
        private final boolean fixed;
        private final List<ScytheFx.Drawn> bedrock = new ArrayList<>();
        private final List<ScytheFx.Drawn> stage = new ArrayList<>();
        private final Moved[] fed = new Moved[FED];
        private final int[] fedAt = new int[FED];
        private Moved leek, rider;
        /** age: ticks since it began; hit: how many so far, and at which age the last came. */
        private int age, hit, hitAt;
        /** Where the stance is (of the pack's 78 ticks) and where it was when he let go; swing: ticks since, -1 = not yet. */
        private double tick, let = -1;
        private int swing = -1;
        private float yaw;
        private boolean ended;

        private Show(Player p, boolean fixed) {
            this.p = p;
            this.fixed = fixed;
            Location at = feet();
            pose.play(p, LeekClip.CHOP_STANCE);
            for (String n : new String[]{"leek_giant", "leek_rider"}) bedrock.add(fx.fx().draw(n, at, RIGHT_SIZE, number(0), fx.bedrock(), 0, p));
            if (frames != null) {
                leek = new Moved("leek_giant", at);
                rider = new Moved("leek_rider", at);
                draw(true);
            }
            stage("leek_stage", at, 1);
        }

        private Location feet() {
            Location l = p.getLocation();
            if (swing >= 0) l.setYaw(yaw);
            l.setPitch(0);
            return l;
        }

        /** The entities' number: phase, the stance's tick they appeared in, how big the leek was when he let go. */
        private int number(double from) {
            int kind = hit == 0 ? 0 : hit <= 3 ? hit : 3 + (hit - 3) % 2;           // two numbers for "the third or a later one", so each starts its wobble anew
            int size = (int) Math.round(600 * (swing < 0 ? 1 : ChopPath.grown(let) / ChopPath.FULL));
            return ScytheSkill.rig((swing < 0 ? 1 : 6) + kind, (from + (fixed ? 500 : 0)) / 5 - 90, size);
        }

        /** Others see all of it; whoever stands in it without our mod's camera from behind sees it without what is in his face. */
        private void stage(String name, Location at, double scale) {
            boolean back = fx.java().test(p) && ClientChannel.hasMod(p);
            float yaw = at.getYaw();
            java.util.function.Supplier<Location> place = () -> {
                Location l = p.getLocation();
                l.setYaw(yaw);
                l.setPitch(0);
                return l;
            };
            Predicate<Player> others = back ? ScytheFx.ALL : ScytheFx.except(p);
            stage.add(fx.follow(name, place, others, fx.ticks(name), p, scale));
            if (!back) stage.add(fx.follow(name + "_me", place, ScytheFx.only(p), fx.ticks(name + "_me"), p, scale));
        }

        /** One tick of the stance. {@code done}: 0 to 1, how much of the longest stance is over. */
        void stance(double done) {
            age++;
            tick = done * ChopPath.STANCE;
            Location at = feet();
            for (ScytheFx.Drawn d : bedrock) d.move(at);
            draw(false);
        }

        /** A hit goes up into the leek: burst, pink notes, the leek and he himself knocked about. */
        void hurt() {
            if (ended || swing >= 0 || hit > 0 && age == hitAt) return;
            hit++;
            hitAt = age;
            Location at = feet();
            pose.layer(p, hit == 1 ? LeekClip.CHOP_HURT_1 : hit == 2 ? LeekClip.CHOP_HURT_2 : LeekClip.CHOP_HURT_3);
            fx.fx().draw("leek_hit", at, ScytheFx.BODY, fx.ticks("leek_hit"));
            for (ScytheFx.Drawn d : bedrock) d.variant(number(0));
            if (hit > FED) return;
            int j = hit - 1;
            fedAt[j] = age;
            fedNumber[j] = tick;
            bedrock.add(fx.fx().draw("leek_fed" + hit, at, RIGHT_SIZE, number(tick), fx.bedrock(), 0, p));
            if (frames != null) {
                fed[j] = new Moved("leek_fed" + hit, at);
                draw(false);
            }
        }

        private final double[] fedNumber = new double[FED];

        /** He lets go. */
        void swing(float yaw) {
            this.yaw = yaw;
            let = tick;
            swing = 0;
            numbers();
            pose.play(p, LeekClip.CHOP_SWING);
            stage.forEach(ScytheFx.Drawn::end);
            stage.clear();
            stage("leek_stage2", feet(), size());
        }

        private void numbers() {
            for (ScytheFx.Drawn d : bedrock) d.variant(number(d.name().startsWith("leek_fed") ? fedNumber[d.name().charAt(8) - '1'] : 0));
        }

        /** How big the leek is of its full size. */
        private double size() {
            return ChopPath.grown(let < 0 ? tick : let) / ChopPath.FULL;
        }

        /** One tick of the swing. {@code width}: the slam's size, 1 = the film's. */
        void swing(int t, double width) {
            age++;
            swing = t;
            Location at = feet();
            for (ScytheFx.Drawn d : bedrock) d.move(at);
            draw(false);
            if (t == ChopSwing.IMPACT) {
                stage.forEach(ScytheFx.Drawn::end);
                stage.clear();
                double k = width * (.55 + .45 * size());
                stage("leek_slam", at, k);
                blocks.wave(at, k, p.getUniqueId());
            }
            if (t == ChopSwing.IMPACT + 22) after(at, width);
            if (t == ChopPath.LANDED) gone(false);
        }

        private void after(Location at, double width) {
            Location l = at.clone();
            stage.add(fx.follow("leek_after", () -> l, ScytheFx.ALL, fx.ticks("leek_after"), p, width * (.55 + .45 * size())));
        }

        private void draw(boolean first) {
            if (leek == null) return;
            Location at = feet();
            if (leek.d.getWorld() != at.getWorld()) return;             // the skill ends this very tick
            // a display takes a tick to glide to where it is told: told a tick ahead, it is in his hands when his clip is there
            int on = first ? 0 : 1, sw = swing < 0 ? -1 : swing + on;
            double at0 = swing < 0 ? Math.min(ChopPath.STANCE, tick + on) : let, since = age - hitAt + on;
            String s = "s" + (int) Math.min(76, at0) / 2 * 2;
            ChopPath.Pose q = ChopPath.at(at0, sw, fixed, hit, since);
            boolean there = sw < ChopSwing.END;
            if (there) leek.show(at, sw < 0 ? s : "w" + sw, q.at(), q.turn(), q.size(), first);
            else leek.d.setItemStack(null);
            rider.show(at, sw < 0 ? s : "w" + Math.min(ChopPath.LANDED - 1, sw), ChopPath.rider(at0, sw, fixed, hit, since), new Quaternionf(), 1, first);
            for (int j = 0; j < FED; j++) {
                if (fed[j] == null) continue;
                int t = age - fedAt[j] + on;
                if (there) fed[j].show(at, "r" + Math.min(FED_TICKS - 1, t), q.at(), new Quaternionf(q.turn()).rotateY(-.13f * t), q.size(), age == fedAt[j]);
                else fed[j].d.setItemStack(null);
            }
            if (first || age % 10 == 0 || age == hitAt) {
                leek.viewers(at);
                rider.viewers(at);
                for (Moved m : fed) if (m != null) m.viewers(at);
            }
        }

        /** The giant leek, Quaver and the notes are away; {@code all}: the rest too. */
        private void gone(boolean all) {
            for (Moved m : new Moved[]{leek, rider, fed[0], fed[1], fed[2]}) if (m != null) m.d.remove();
            leek = rider = fed[0] = fed[1] = fed[2] = null;
            bedrock.forEach(ScytheFx.Drawn::end);
            bedrock.clear();
            if (all) stage.forEach(ScytheFx.Drawn::end);
        }

        /** Over: {@code cut} = broken off (he returned, died, left ...), nothing of it stays; else what still runs out may. */
        void end(boolean cut) {
            if (ended) return;
            ended = true;
            gone(cut);
            if (!cut) return;
            blocks.end(p.getUniqueId());
            pose.stop(p, LeekClip.CHOP_STANCE);
            pose.stop(p, LeekClip.CHOP_SWING);
            pose.layer(p, null);
        }
    }
}
