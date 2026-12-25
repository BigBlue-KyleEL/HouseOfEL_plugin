package com.houseofel.weapons.fx;

import com.houseofel.weapons.engine.NaraFrames;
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
 * The Java half of Narashi's effects ({@link NaraFx}): item displays. What plays once flips through one model a tick; what stays is
 * made of parts that move by the same formulas as the Bedrock pack's (tools/weapons/narashi_v2/fx.py; numbers: NaraNumbers).
 * Parts that only glide are told where to be a few ticks ahead, and the game glides them there: smooth, and little to send.
 */
public final class NaraDisplays implements ScytheFxJava {
    private static final Set<String> AIMED = Set.of("shot_n", "shot_s", "feed", "shieldhit");

    private final Plugin plugin;
    private final NaraFrames frames;
    private final Map<String, ItemStack> stacks = new HashMap<>();
    private final Set<String> missing = new HashSet<>();

    public NaraDisplays(Plugin plugin, NaraFrames frames) {
        this.plugin = plugin;
        this.frames = frames;
    }

    /** One moment of a part: which model, where (blocks), how it is turned, stretched and turned before that. */
    private record Pose(String sheet, int frame, Vector3f at, Quaternionf turn, Vector3f size, Quaternionf first) {
        static Pose of(String sheet, int frame, double size) {
            return new Pose(sheet, frame, new Vector3f(), new Quaternionf(), new Vector3f((float) size), new Quaternionf());
        }
    }

    private static Quaternionf y(double degrees) {
        return new Quaternionf().rotationY((float) Math.toRadians(degrees % 360));
    }

    private static Quaternionf x(double degrees) {
        return new Quaternionf().rotationX((float) Math.toRadians(degrees));
    }

    private static Vector3f v(double x, double y, double z) {
        return new Vector3f((float) x, (float) y, (float) z);
    }

    private ItemStack stack(String sheet, int n) {
        return n < 0 ? new ItemStack(Material.AIR) : stacks.computeIfAbsent(sheet + "#" + n, k -> {
            ItemStack s = new ItemStack(Material.PAPER);
            ItemMeta meta = s.getItemMeta();
            meta.setItemModel(new NamespacedKey("hel_weapons", "fx/nara/" + sheet));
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
            if (missing.add(name)) plugin.getLogger().warning("[narashi fx] no Java models for " + name);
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
        private int variant, age;
        private Runnable changed = () -> { };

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
                if (last != null && p.at().equals(last.at()) && p.turn().equals(last.turn()) && p.size().equals(last.size()) && p.first().equals(last.first())) return;
                last = p;
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(now ? 0 : every);
                NaraFrames.Sheet s = frames.of(p.sheet());
                float k2 = (float) ((s == null ? 1 : s.scale()) * scale);
                d.setTransformation(new Transformation(new Vector3f(p.at()).mul((float) scale), p.turn(), new Vector3f(p.size()).mul(k2), p.first()));
            }
        }

        private void part(Display.Billboard way, int every, IntFunction<Pose> pose) {
            parts.add(new Part(way, every, pose));
        }

        private void part(int every, IntFunction<Pose> pose) {
            part(Display.Billboard.FIXED, every, pose);
        }

        // ---------------------------------------------------------- the formulas of fx.py

        private double[] wob(int t, double k) {
            return new double[]{1 + k * (.035 * Math.sin(t * .55) + .018 * Math.sin(t * 1.27)), 1 - k * (.035 * Math.sin(t * .55) + .012 * Math.sin(t * 1.1)),
                    1 + k * .03 * Math.sin(t * .55 + .8)};
        }

        private static double snap(int t, double k) {
            return t < 14 ? 1 + k * Math.exp(-t / 1.5) * Math.cos(t * 1.2) : 1;
        }

        boolean build(String name) {
            if (name.startsWith("big_") || name.startsWith("bigown_")) return big(name);
            if (name.startsWith("shield_")) return shield(name);
            if (name.startsWith("hold")) return hold(name);
            switch (name) {
                case "helmet" -> part(2, t -> {
                    double[] w = wob(t, 1.6);
                    double k = 1.0625 * snap(t, .6);
                    return new Pose("helmet", 0, new Vector3f(), new Quaternionf(), v(k * w[0], k * w[1], k * w[2]), new Quaternionf());
                });
                case "air" -> part(2, t -> Pose.of("air", 0, Math.min(1, .42 + t * .24)));
                case "sun" -> sun();
                case "rain" -> rain();
                case "lift" -> lift();
                case "raft" -> part(4, t -> {
                    double o = Math.min(1, t / 6.0), k = o * o * (3 - 2 * o) * (1 + .12 * Math.sin(Math.PI * Math.clamp((t - 2) / 8.0, 0, 1))), b = 1 + .012 * Math.sin(t * .11);
                    return new Pose("raft", 0, new Vector3f(), new Quaternionf(), v(k * b, Math.min(1, k * 1.3) / b, k * b), new Quaternionf());
                });
                case "soap" -> soap();
                default -> {
                    return once(name);
                }
            }
            return true;
        }

        private boolean once(String name) {
            NaraFrames.Sheet s = frames.of(name), signs = frames.of(name + "_sign");
            if (s == null && signs == null) return false;
            Quaternionf aim = AIMED.contains(name) ? x(com.houseofel.weapons.engine.ScytheFrames.pitch(variant)) : new Quaternionf();
            if (s != null) part(1, t -> new Pose(name, frame(s, t), new Vector3f(), aim, new Vector3f(1), new Quaternionf()));
            if (signs != null) part(Display.Billboard.VERTICAL, 1, t -> Pose.of(name + "_sign", frame(signs, t), 1));
            return true;
        }

        private static int frame(NaraFrames.Sheet s, int t) {
            return t < s.frames().length ? s.frames()[Math.max(0, t)] : -1;
        }

        private boolean big(String name) {
            boolean own = name.startsWith("bigown");
            double[] size = {variant % 1000 / 100.0};
            int[] st = {-99, -99, variant / 10000 % 10, variant / 100000, age};      // fed at, let go at, feed counter, let go?, last tick
            changed = () -> {
                if (variant / 10000 % 10 != st[2]) st[0] = age;
                if (variant / 100000 != st[3]) st[1] = age;
                st[2] = variant / 10000 % 10;
                st[3] = variant / 100000;
            };
            part(own ? Display.Billboard.CENTER : Display.Billboard.FIXED, 2, t -> {
                for (; st[4] < Math.min(t, age); st[4]++) size[0] += (Math.max(1, variant % 1000) / 100.0 - size[0]) * .7;
                double u = t - st[0], w = t - st[1], b = u < 12 ? 1 + .1 * Math.exp(-u / 3) * Math.sin(u * 1.3 + .6) : 1, c = w < 40 ? Math.exp(-w / 5) * Math.cos(w * .8) : 0;
                double[] q = wob(t, 1.2);
                double k = size[0] * b;
                return new Pose(own ? name : name + "_" + Math.min(8, variant / 1000 % 10), 0, new Vector3f(), own ? new Quaternionf() : y(t * 1.4),
                        v(k * q[0] * (1 - .22 * c), k * q[1] * (1 + .1 * c), k * q[2] * (1 + .26 * c)), new Quaternionf());
            });
            return true;
        }

        private boolean shield(String name) {
            int[] st = {variant / 100 % 100, -99};
            changed = () -> {
                if (variant / 100 % 100 != st[0]) st[1] = age;
                st[0] = variant / 100 % 100;
            };
            part(1, t -> {
                int what = variant / 10000 % 10;
                double d = variant / 100000 * 10, u = t - st[1];
                double a = u < 14 && what < 3 ? (what == 2 ? .3 : .055) * Math.exp(-u / 3.2) * Math.cos(u * 1.15) : 0;
                double l = u < 24 && what == 3 ? .46 * Math.exp(-u / 4.6) * Math.cos(u * .72) : 0;
                double[] q = wob(t, 1.1);
                return new Pose(name + "_" + Math.clamp(variant % 100, 1, 14), 0, v(0, -l / 2, 0), y(-d),
                        v(q[0] * (1 + .62 * l) * (1 + .45 * a), q[1] * (1 - l) * (1 + .45 * a), q[2] * (1 + .62 * l) * (1 - a)), y(d));
            });
            return true;
        }

        private boolean hold(String name) {
            boolean own = name.startsWith("holdown");
            part(own ? Display.Billboard.CENTER : Display.Billboard.FIXED, 2, t -> {
                double u = t % 22, a = variant > 0 && u < 10 ? .17 * Math.pow(Math.sin(Math.toRadians(u * 18)), 2) : 0, k = snap(t, .5), d = own ? 0 : t * 1.6;
                double[] q = wob(t, 1.3);
                return new Pose(name, 0, new Vector3f(), y(-d), v(k * q[0] * (1 - .4 * a), k * q[1] * (1 - .4 * a), k * q[2] * (1 + a)), y(d));
            });
            return true;
        }

        private static double line(double x, double[] xs, double[] ys) {
            if (x <= xs[0]) return ys[0];
            for (int i = 1; i < xs.length; i++) if (x < xs[i]) return ys[i - 1] + (ys[i] - ys[i - 1]) * (x - xs[i - 1]) / (xs[i] - xs[i - 1]);
            return ys[ys.length - 1];
        }

        private void sun() {
            int[] rains = {variant > 0 ? age : -1};
            changed = () -> {
                if (variant > 0 && rains[0] < 0) rains[0] = age;
            };
            for (String part : new String[]{"ring", "rays", "moon"}) {
                part(2, t -> {
                    double r = rains[0] < 0 ? -1 : Math.max(0, t - rains[0]), p = t * 1.2;
                    double k = line(t, new double[]{0, 2.5, 5, 7.5}, new double[]{.45, 1.24, .95, 1}) * (r > 0 ? 1 + .035 * Math.sin(Math.toRadians(r * 36)) : 1);
                    double ray = part.equals("rays") ? line(t, new double[]{0, 3.5, 6.5, 8.5}, new double[]{.62, .7, 1.12, 1}) : 1;
                    return new Pose("sun_" + part, 0, new Vector3f(), y(p).mul(x(30)).mul(y(-p)), v(k * ray, .62 * k, k * ray),
                            y(part.equals("moon") ? -(20 + 360 * Math.clamp(r / 100, 0, 1)) : t * 3.5));
                });
            }
        }

        private void rain() {
            part(4, t -> {
                double o = Math.min(1, t / 8.0);
                return new Pose("rain_floor", 0, v(0, 0, 0), y(t * -.6), v(o, 1, o), new Quaternionf());
            });
            part(4, t -> new Pose("rain_beam", t > 2 ? 0 : -1, new Vector3f(), y(t * -1.6), v(1, Math.max(32, variant) / 160.0, 1), new Quaternionf()));
            NaraFrames.Sheet s = frames.of("rain_thread");
            part(1, t -> new Pose("rain_thread", t > 3 && s != null ? s.frames()[t % 14] : -1, new Vector3f(), new Quaternionf(), v(1, Math.max(32, variant) / 160.0, 1), new Quaternionf()));
        }

        private void lift() {
            int[] closed = {-1};
            changed = () -> {
                if (variant > 9999 && closed[0] < 0) closed[0] = age;
            };
            double g = variant % 10000 < 16 ? 192 : variant % 10000;
            IntFunction<Double> open = t -> {
                double o = Math.min(1, t / 9.0);
                return o * o * (3 - 2 * o) * (closed[0] < 0 ? 1 : Math.max(0, 1 - (t - closed[0]) / 14.0));
            };
            part(4, t -> new Pose("lift_rib", 0, new Vector3f(), y(t * -5.2), v(1, Math.max(.001, g * open.apply(t) / 192), 1), new Quaternionf()));
            part(4, t -> {
                double o = Math.max(.001, open.apply(t));
                return new Pose("lift_base", 0, new Vector3f(), y(t * -1.5), v(o, Math.min(1, o * 3), o), new Quaternionf());
            });
            for (int i = 0; i < 4; i++) {
                int j = i;
                part(3, t -> {
                    double h = (t * 3.6 + 48 * j) % g, k = h < g * open.apply(t) ? Math.min(1, h / 16) * Math.clamp((g - h) / 20, 0, 1) : 0;
                    return new Pose("lift_hoop", 0, v(0, h / 16, 0), y(t * -3 - 30 * j), v(1, Math.max(.001, k), 1), new Quaternionf());
                });
            }
            for (int i = 0; i < 8; i++) {
                double sp = 4.2 + 1.6 * (i * .618 % 1), off = i * 24 + i * 13 % 20, r = 33.6 * (.35 + .6 * (i * .618 % 1)), turn = .09 * (1 + .3 * (i % 3)), size = new double[]{6.4, 9, 7.4}[i % 3] / 16;
                int j = i;
                part(3, t -> {
                    double h = (t * sp + off) % g, a = t * turn + j * 2.4, k = h < g * open.apply(t) ? size * Math.min(1, h / 20 + .4) * Math.min(1, (g - h) / 16 + .3) : 0;
                    return new Pose("air", 0, v(r * Math.sin(a) / 16, (h + 2) / 16, -r * Math.cos(a) / 16), new Quaternionf(), new Vector3f((float) Math.max(.001, k)), new Quaternionf());
                });
            }
        }

        private void soap() {
            int[] st = {age, variant % 10};
            changed = () -> {
                if (variant % 10 != st[1]) st[0] = age;
                st[1] = variant % 10;
            };
            part(1, t -> {
                double u = t - st[0], k = u >= 6 ? 1 : (st[1] > 1 ? .9 + .1 * u / 5 : Math.min(1, u / 5 + .05)) * (1 + .16 * Math.sin(Math.PI * u / 6));
                return Pose.of("soap", NaraFrames.soap(variant % 10, variant < 100 ? 100 : variant / 100), k);
            });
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
            variant = value;
            changed.run();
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
