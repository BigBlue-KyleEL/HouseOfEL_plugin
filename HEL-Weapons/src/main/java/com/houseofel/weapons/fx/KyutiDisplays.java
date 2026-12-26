package com.houseofel.weapons.fx;

import com.houseofel.weapons.engine.KyutiFrames;
import com.houseofel.weapons.engine.ScytheFrames;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntFunction;

/**
 * The Java half of the Wind Staff V2's effects ({@link KyutiFx}): item displays, made as Narashi's ({@link NaraDisplays}). What
 * plays once flips through one model a tick; the limbs of the little post, the kite and the great wings glide along a path from the
 * pack's own list; what stays is made of parts that move by the formulas of the rigs in tools/weapons/kyuti_v2/kfx.py.
 */
public final class KyutiDisplays implements ScytheFxJava {
    /** Effects with limbs of their own, and what those are called. */
    static final Map<String, String> LIMBS = Map.of("post", "post_p_", "kite", "kite_k_", "wings", "wings_g_");
    /** The storm's wind crumbles away in six pictures (kfx.py, KEEP). */
    private static final int CRUMBLES = 6;

    private final Plugin plugin;
    private final KyutiFrames frames;
    private final Map<String, ItemStack> stacks = new HashMap<>();
    private final Set<String> missing = new HashSet<>();

    public KyutiDisplays(Plugin plugin, KyutiFrames frames) {
        this.plugin = plugin;
        this.frames = frames;
    }

    /** One moment of a part: which model, where (blocks), how it is turned and stretched. */
    private record Pose(String sheet, int frame, Vector3f at, Quaternionf turn, Vector3f size) {
        static Pose of(String sheet, int frame, Quaternionf turn, double x, double y, double z) {
            return new Pose(sheet, frame, new Vector3f(), turn, new Vector3f((float) Math.max(.001, x), (float) Math.max(.001, y), (float) Math.max(.001, z)));
        }
    }

    private static Quaternionf y(double degrees) {
        return new Quaternionf().rotationY((float) Math.toRadians(degrees % 360));
    }

    private static Quaternionf x(double degrees) {
        return new Quaternionf().rotationX((float) Math.toRadians(degrees));
    }

    private ItemStack stack(String sheet, int n) {
        return n < 0 ? new ItemStack(Material.AIR) : stacks.computeIfAbsent(sheet + "#" + n, k -> {
            ItemStack s = new ItemStack(Material.PAPER);
            ItemMeta meta = s.getItemMeta();
            meta.setItemModel(new NamespacedKey("hel_weapons", "fx/kyuti/" + sheet));
            var data = meta.getCustomModelDataComponent();
            data.setFloats(List.of((float) n));
            meta.setCustomModelDataComponent(data);
            s.setItemMeta(meta);
            return s;
        });
    }

    @Override
    public Shown draw(String name, Location at, double scale, int variant, int age) {
        All a = new All(at, scale, variant, age);
        if (!a.build(name)) {
            if (missing.add(name)) plugin.getLogger().warning("[kyuti fx] no Java models for " + name);
            return null;
        }
        a.parts.forEach(p -> p.show(true));
        return a;
    }

    /** One effect: its parts, and what its number says. */
    private final class All implements Shown {
        private final Location at;
        private final double scale;
        private final List<Part> parts = new ArrayList<>();
        private final Set<UUID> shown = new HashSet<>();
        private final int born;
        private int variant, age, ended = -1;

        All(Location at, double scale, int variant, int age) {
            this.at = at.clone();
            this.scale = scale;
            this.variant = variant;
            this.age = this.born = age;
        }

        private final class Part {
            final ItemDisplay d;
            final int every;
            final IntFunction<Pose> pose;
            String look;
            Pose last;

            Part(Display.Billboard way, int every, IntFunction<Pose> pose) {
                this.every = every;
                this.pose = pose;
                d = at.getWorld().spawn(at, ItemDisplay.class, e -> {
                    e.setPersistent(false);
                    e.setVisibleByDefault(false);
                    e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                    e.setShadowRadius(0);
                    e.setViewRange(2);
                    e.setTeleportDuration(1);
                    e.setBillboard(way);
                    e.addScoreboardTag(ScytheFx.TAG);
                    e.addScoreboardTag(ScytheFx.OWN);
                });
            }

            void show(boolean now) {
                Pose look = pose.apply(age);
                String k = look.sheet() + "#" + look.frame();
                if (!k.equals(this.look)) {
                    this.look = k;
                    d.setItemStack(stack(look.sheet(), look.frame()));
                }
                if (!now && (age - born) % every != 0) return;
                Pose p = now ? look : pose.apply(age + every);
                if (last != null && p.at().equals(last.at()) && p.turn().equals(last.turn()) && p.size().equals(last.size())) return;
                last = p;
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(now ? 0 : every);
                KyutiFrames.Sheet s = frames.of(p.sheet());
                float k2 = (float) ((s == null ? 1 : s.scale()) * scale);
                d.setTransformation(new Transformation(new Vector3f(p.at()).mul((float) scale), p.turn(), new Vector3f(p.size()).mul(k2), new Quaternionf()));
            }
        }

        private void part(int every, IntFunction<Pose> pose) {
            parts.add(new Part(Display.Billboard.FIXED, every, pose));
        }

        boolean build(String name) {
            switch (name) {
                case "storm", "stormown" -> storm(name, name.equals("stormown"));
                case "post_wind" -> postWind();
                case "breath" -> breath();
                case "digwind" -> digWind();
                case "kite_line" -> part(1, t -> new Pose("kite_line", 0, new Vector3f(), x(ScytheFrames.pitch(variant)), new Vector3f(1, 1, Math.max(1, variant % 1000) / 128f)));
                default -> {
                    return once(name);
                }
            }
            return true;
        }

        private boolean once(String name) {
            for (String kind : new String[]{"", "_soft", "_sign", "_soft_sign"}) {
                KyutiFrames.Sheet s = frames.of(name + kind);
                if (s == null) continue;
                parts.add(new Part(kind.endsWith("sign") ? Display.Billboard.VERTICAL : Display.Billboard.FIXED, 1,
                        t -> new Pose(name + kind, s.frame(t), new Vector3f(), s.aim() ? x(ScytheFrames.pitch(variant)) : new Quaternionf(), new Vector3f(1))));
            }
            String limbs = LIMBS.get(name);
            if (limbs != null) {
                for (String n : frames.names()) {
                    if (!n.startsWith(limbs)) continue;
                    KyutiFrames.Sheet s = frames.of(n);
                    part(s.every(), t -> {
                        double[] p = s.step(Math.round((float) t / s.every()));
                        // the art looks towards -z; a display shows its model turned round, so its places and turns are turned round too
                        return new Pose(n, p[7] < .01 ? -1 : 0, new Vector3f((float) -p[0], (float) p[1], (float) -p[2]),
                                new Quaternionf((float) -p[3], (float) p[4], (float) -p[5], (float) p[6]).normalize(), new Vector3f((float) Math.max(.001, p[7])));
                    });
                }
            }
            return !parts.isEmpty();
        }

        // ---------------------------------------------------------- the formulas of kfx.py

        private static double clamp(double x) {
            return Math.clamp(x, 0, 1);
        }

        private static int crumble(double keep) {
            return Math.clamp((int) Math.floor((100 - keep) / 18), 0, CRUMBLES - 1);
        }

        private record Storm(double o, double f, double a, double r, double k, double s) {
            static Storm at(int t) {
                double o = 1 - Math.pow(1 - Math.min(1, t / 14.0), 3), f = clamp((t - 138) / 20.0);
                f = f * f * (3 - 2 * f);
                double a = 9 * t + (t > 138 ? (t - 138) * (t - 138) * .35 : 0), k = 100 * clamp((162 - t) / 12.0);
                return new Storm(o, f, a, o * (1 - .55 * f), k, k * (1 - .6 * clamp((t - 136) / 16.0)));
            }
        }

        private void storm(String name, boolean own) {
            part(2, t -> {
                Storm s = Storm.at(t);
                return Pose.of("storm_wheel", crumble(s.k * Math.min(1, t / 6.0)), y(-s.a), s.r, 1, s.r);
            });
            part(2, t -> {
                Storm s = Storm.at(t);
                return Pose.of(name + "_sail", crumble(s.s), y(-s.a), s.r, s.o * (1 + .5 * s.f), s.r);
            });
            for (int b = 0; b < (own ? 3 : 5); b++) {
                int i = b;
                part(2, t -> {
                    Storm s = Storm.at(t);
                    return Pose.of(name + "_b" + i, crumble(s.k), y(-(s.a * (1.05 + .1 * i) + i * 137)), s.r, s.o, s.r);
                });
            }
            part(2, t -> {
                Storm s = Storm.at(t);
                return Pose.of("storm_ring", crumble(s.k), y(-.8 * s.a), s.r, s.o, s.r);
            });
            part(2, t -> {
                Storm s = Storm.at(t);
                return Pose.of(name + "_down", s.k > 1 ? 0 : -1, y(-.72 * s.a), s.r, s.o, s.r);
            });
            KyutiFrames.Sheet leaf = frames.of(name + "_leaf");
            part(2, t -> {
                Storm s = Storm.at(t);
                return Pose.of(name + "_leaf", s.k > 1 && leaf != null ? leaf.frames()[Math.max(0, t) % leaf.frames().length] : -1, y(-.9 * s.a), s.r, s.o, s.r);
            });
        }

        private void postWind() {
            IntFunction<Double> open = t -> clamp((t - 8) / 8.0) * clamp((300 - t) / 14.0);
            part(3, t -> even("post_wind_swirl", open.apply(t), -13 * t, false));
            part(6, t -> even("post_wind_floor", open.apply(t), 0, true));
            part(4, t -> even("post_wind_curl", open.apply(t), -2.1 * t, false));
            part(4, t -> even("post_wind_bits", open.apply(t), 3 * t, false));
        }

        private static Pose even(String sheet, double o, double turn, boolean flat) {
            return Pose.of(sheet, o > .02 ? 0 : -1, y(turn), o, flat ? 1 : o, o);
        }

        /** What fades when its number says so: the ticks since then, 0 = not yet. */
        private double fade(int t, double ticks) {
            return ended < 0 ? 1 : Math.max(0, 1 - (t - ended) / ticks);
        }

        private void breath() {
            IntFunction<Double> open = t -> Math.min(1, t / 8.0) * fade(t, 8);
            part(4, t -> {
                double o = open.apply(t);
                return Pose.of("breath_swirl", o > .02 ? 0 : -1, y(5 * t), .7 + .3 * o, o, .7 + .3 * o);
            });
            part(4, t -> even("breath_floor", open.apply(t), 0, true));
            part(4, t -> even("breath_bits", open.apply(t), 4.297 * t, false));
        }

        private void digWind() {
            IntFunction<Double> open = t -> Math.min(1, t / 6.0) * fade(t, 6);
            part(3, t -> even("digwind_swirl", open.apply(t), -10 * t, false));
            part(4, t -> even("digwind_floor", open.apply(t) * Math.min(1, t / 20.0), 0, true));
            part(4, t -> even("digwind_bits", open.apply(t), -5.157 * t, false));
        }

        // ---------------------------------------------------------- what the engine asks

        @Override
        public void viewers(List<Player> now) {
            for (Player v : now) if (shown.add(v.getUniqueId())) parts.forEach(p -> v.showEntity(plugin, p.d));
        }

        @Override
        public void move(Location to) {
            for (Part p : parts) p.d.teleport(to);
        }

        @Override
        public void variant(int value) {
            if (value > 0 && variant == 0) ended = age;
            variant = value;
        }

        @Override
        public void tick(int age) {
            this.age = age;
            for (Part p : parts) p.show(false);
        }

        @Override
        public void end() {
            parts.forEach(p -> p.d.remove());
        }

        @Override
        public int entities() {
            return parts.size();
        }
    }
}
