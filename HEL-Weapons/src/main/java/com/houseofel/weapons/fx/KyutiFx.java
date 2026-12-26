package com.houseofel.weapons.fx;

import com.houseofel.weapons.PlatformService;
import com.houseofel.weapons.engine.KyutiRules;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * The effects of KyutiCorgi's Wind Staff V2 (approved by Kyle 2026-12-24; tools/weapons/kyuti_v2/kfx.py makes them): the pack
 * entities {@code hel_weapons:kyuti_*}, drawn by an engine like the scythe's ({@link ScytheFx}). One language: teal, mint and white
 * wind; peach hearts are healing and nothing else, and see-through. Looks only: nothing here decides anything, and nothing here may
 * throw into the skills.
 */
public final class KyutiFx {
    /** Every effect in the pack and how many ticks it plays; 0 = it stays until it is told to go. */
    static final Map<String, Integer> LIFE = life();
    /** These go round as they are until somebody ends them. */
    static final Set<String> LOOPS = Set.of("slow", "ride", "wake", "sheepwind");
    /** Her pinwheel in her own view, during the Breeze and with the kite: pixels from her eye. */
    private static final double[] BREEZE_WHEEL = {21, 1.5, -41.7}, KITE_WHEEL = {19.6, 8.1, -27.7};
    /** So many of one kind at once: a mob farm in the wind must not cost a phone its frames. */
    private static final int MANY = 8;

    private final Plugin plugin;
    private final ScytheFx fx;
    private final Set<Runner> runners = new HashSet<>();
    private final Map<UUID, Lasting> slowed = new HashMap<>();
    private long ticks;

    /** Something that is moved every tick until it says no. */
    private interface Runner {
        boolean tick();
    }

    /** Which hearts a healing shows; the healing itself is the same. */
    public enum Heal { SMALL, BIG, EYE, NONE }

    private static Map<String, Integer> life() {
        Map<String, Integer> m = new HashMap<>();
        for (String s : ("breath 0;breeze_0 32;breeze_1 32;breeze_2 32;breeze_3 32;clap 24;cleansed_poison 20;cleansed_wither 20;clear 26;clear_in 4;clearown 26;"
                + "digdirt 18;digwind 0;dizzy 26;doused 18;find 34;grow 15;gust_a 11;gust_b 11;gust_c 11;gust_hit 17;gustown_a 11;gustown_b 11;gustown_c 11;heal 26;heal_big 26;"
                + "heal_eye 20;healown 24;healown_big 24;heap 60;herd 50;idle_blow 43;idle_twirl 48;kite 203;kite_in 24;kite_line 0;poke 20;post 324;post_in 14;post_out 38;"
                + "post_pulse 13;post_wind 0;ride 21;shear 36;sheepwind 32;slow 18;storm 0;storm_in 12;stormown 0;tree 36;wake 20;whirl 0;whirl_in 11;whirl_out 32;"
                + "whirl_reach 15;whirlown_reach 15;wings 33;wingsown 13").split(";")) m.put(s.split(" ")[0], Integer.parseInt(s.split(" ")[1]));
        return Map.copyOf(m);
    }

    public static Map<String, Integer> lives() {
        return LIFE;
    }

    public static Set<String> names() {
        return LIFE.keySet();
    }

    private static final int HERS = 1_000_000;
    private final PlatformService platforms;

    public KyutiFx(Plugin plugin, PlatformService platforms, double viewRange, ScytheFxJava java) {
        this.plugin = plugin;
        this.platforms = platforms;
        fx = new ScytheFx(plugin, platforms, viewRange, "hel_weapons:kyuti_");
        fx.java(java);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    private void tick() {
        ticks++;
        for (Runner r : List.copyOf(runners)) {
            boolean on;
            try {
                on = r.tick();
            } catch (RuntimeException e) {
                plugin.getLogger().log(java.util.logging.Level.WARNING, "[kyuti fx] failed", e);
                on = false;
            }
            if (!on) runners.remove(r);
        }
    }

    // ------------------------------------------------------------------ small tools

    /** Draws {@code name} where {@code at} is and the way it looks (its pitch only matters to what is aimed). */
    private ScytheFx.Drawn draw(String name, Location at, Predicate<Player> who, Player owner) {
        int life = LOOPS.contains(name) ? 0 : LIFE.get(name);
        return fx.draw(name, at, 1, name.equals("breath") || name.equals("digwind") ? 0 : KyutiRules.aim(at.getPitch(), at.getYaw()), who, life, owner);
    }

    private ScytheFx.Drawn once(String name, Location at) {
        return draw(name, at, ScytheFx.ALL, null);
    }

    private void later(int delay, Runnable what) {
        if (delay <= 0) what.run();
        else Bukkit.getScheduler().runTaskLater(plugin, what, delay);
    }

    private static Location flat(Location l) {
        Location f = l.clone();
        f.setPitch(0);
        return f;
    }

    /** Stays with {@code e} while it plays; it keeps the way it was drawn. */
    private ScytheFx.Drawn follow(ScytheFx.Drawn d, Entity e, double up) {
        runners.add(() -> {
            if (d.gone() || !e.isValid() || e.getWorld() != d.at().getWorld()) {
                if (LOOPS.contains(d.name())) d.end();
                return false;
            }
            Location l = e.getLocation().add(0, up, 0);
            l.setYaw(d.at().getYaw());
            d.move(l);
            return true;
        });
        return d;
    }

    /** Stays in front of her eyes, wherever she looks. */
    private void withView(ScytheFx.Drawn d, Player p) {
        runners.add(() -> {
            if (d.gone() || !p.isValid() || p.getWorld() != d.at().getWorld()) return false;
            Location eye = p.getEyeLocation();
            d.move(eye);
            d.variant(KyutiRules.aim(eye.getPitch(), eye.getYaw()));
            return true;
        });
    }

    /** Her pinwheel as she sees it herself. */
    private static Location ownWheel(Player p, double[] at) {
        Location eye = p.getEyeLocation(), l = ScytheFx.view(eye, at[0], at[1], at[2]);
        l.setYaw(eye.getYaw());
        l.setPitch(eye.getPitch());
        return l;
    }

    /** The top of the ground under a point, at most {@code deep} blocks down; null = nothing there. */
    public static Location ground(Location from, double deep) {
        World w = from.getWorld();
        for (double y = from.getY(); y > from.getY() - deep; y -= 1) {
            Block b = w.getBlockAt((int) Math.floor(from.getX()), (int) Math.floor(y), (int) Math.floor(from.getZ()));
            if (b.isPassable()) continue;
            Location l = from.clone();
            l.setY(Math.min(b.getBoundingBox().getMaxY(), from.getY()) + 0.02);
            return l;
        }
        return null;
    }

    /** Something that stays until it is ended. */
    public static final class Lasting {
        private final ScytheFx.Drawn[] all;

        private Lasting(ScytheFx.Drawn... all) {
            this.all = all;
        }

        public void end() {
            for (ScytheFx.Drawn d : all) d.end();
        }

        public void move(Location to) {
            for (ScytheFx.Drawn d : all) d.move(to);
        }

        public boolean gone() {
            for (ScytheFx.Drawn d : all) if (!d.gone()) return false;
            return true;
        }
    }

    // ------------------------------------------------------------------ Gusts

    /** One gust on its way: 12 blocks straight ahead, by itself. {@code kind} = 0, 1, 2: it belongs to the clip. */
    public Lasting gust(Player her, Location start, Vector dir, int kind) {
        Location l = start.clone().setDirection(dir);
        String k = "_" + (char) ('a' + kind);
        if (her == null) return new Lasting(once("gust" + k, l));
        Location eye = her.getEyeLocation().setDirection(dir);
        return new Lasting(draw("gust" + k, l, ScytheFx.except(her), null), draw("gustown" + k, eye, ScytheFx.only(her), null));
    }

    public void gustHit(Location at) {
        once("gust_hit", flat(at));
    }

    // ------------------------------------------------------------------ healing

    /** Hearts over {@code e}, and small ones at the edges of the screen for whoever is healed. */
    public void heal(LivingEntity e, Heal look, int delay) {
        if (look == Heal.NONE) return;
        later(delay, () -> {
            if (!e.isValid() || e.isDead()) return;
            String others = look == Heal.BIG ? "heal_big" : look == Heal.EYE ? "heal_eye" : "heal";
            Player self = e instanceof Player p ? p : null;
            Location l = flat(e.getLocation());
            follow(draw(others, l, self == null ? ScytheFx.ALL : ScytheFx.except(self), null), e, 0.02);
            if (self != null) withView(draw(look == Heal.BIG ? "healown_big" : "healown", self.getEyeLocation(), ScytheFx.only(self), self), self);
        });
    }

    // ------------------------------------------------------------------ Breeze

    /** Two ribbons of the breeze leave the pinwheel; one shot every seven ticks makes the cone. */
    public void breeze(Player her, Location wheel, int shot) {
        Location eye = her.getEyeLocation(), l = wheel.clone();
        l.setYaw(eye.getYaw());
        l.setPitch(eye.getPitch());
        String n = "breeze_" + Math.floorMod(shot, 4);
        draw(n, l, ScytheFx.except(her), null);
        draw(n, ownWheel(her, BREEZE_WHEEL), ScytheFx.only(her), null);
    }

    /** Two curls drag at its ankles until {@code ticks} after the last call. */
    public void slow(LivingEntity e, int linger) {
        Lasting on = slowed.get(e.getUniqueId());
        if (on != null) {
            until.put(e.getUniqueId(), ticks + linger);
            return;
        }
        if (slowed.size() >= MANY) return;
        UUID id = e.getUniqueId();
        Lasting l = new Lasting(follow(draw("slow", flat(e.getLocation()), ScytheFx.ALL, null), e, 0.02));
        slowed.put(id, l);
        until.put(id, ticks + linger);
        runners.add(() -> {
            if (!l.gone() && ticks < until.getOrDefault(id, 0L)) return true;
            l.end();
            slowed.remove(id);
            until.remove(id);
            return false;
        });
    }

    private final Map<UUID, Long> until = new HashMap<>();

    // ------------------------------------------------------------------ Clearing Wind

    /** She breathes in: a small ring runs home to her feet, four ticks long. */
    public void clearIn(Player her) {
        follow(draw("clear_in", flat(her.getLocation()), ScytheFx.ALL, her), her, 0.02);
    }

    public void clear(Player her, Location feet) {
        Location l = flat(feet).add(0, 0.02, 0);
        draw("clear", l, her == null ? ScytheFx.ALL : ScytheFx.except(her), null);
        if (her != null) draw("clearown", l, ScytheFx.only(her), null);
    }

    /** What is torn off somebody ({@code what} = "cleansed_poison", "cleansed_wither", "doused") blows away from {@code from}. */
    public void tornOff(LivingEntity e, String what, Location from, int delay) {
        later(delay, () -> {
            if (!e.isValid()) return;
            Location l = e.getLocation();
            Vector away = l.toVector().subtract(from.toVector()).setY(0);
            if (away.lengthSquared() > 0.01) l.setDirection(away);
            once(what, flat(l));
        });
    }

    // ------------------------------------------------------------------ Whirl

    /** One light whirlwind; its foot stays at {@code foot}. {@code ticks} = how long it carries. */
    public final class Whirl {
        private final Location foot;
        private final Lasting all;
        private int riders;
        private boolean gone;

        private Whirl(Player her, Location foot) {
            this.foot = flat(foot);
            this.foot.setYaw(0);
            all = new Lasting(draw("whirl", this.foot, ScytheFx.ALL, null));
            once("whirl_in", this.foot);
            if (her == null) return;
            Location l = her.getLocation();
            draw("whirl_reach", flat(l), ScytheFx.except(her), null);
            draw("whirlown_reach", flat(l), ScytheFx.only(her), null);
        }

        /** A bit of wind behind an enemy that rides round. */
        public Lasting rider(LivingEntity mob, float yaw) {
            if (gone || riders >= MANY) return null;
            riders++;
            Location l = mob.getLocation();
            l.setYaw(yaw);
            return new Lasting(draw("ride", flat(l), ScytheFx.ALL, null));
        }

        /** It blows away: at the end of its time by itself (its last 12 ticks), {@code early} at once. */
        public void end(boolean early) {
            if (gone) return;
            gone = true;
            once("whirl_out", foot);
            if (early) all.end();
            else later(12, all::end);
        }
    }

    public Whirl whirl(Player her, Location foot) {
        return new Whirl(her, foot);
    }

    /** Curls run round a dizzy head. */
    public void dizzy(LivingEntity mob) {
        if (fx.playing(null).stream().filter(s -> s.startsWith("dizzy ")).count() >= MANY * 2) return;
        double h = mob.getHeight();
        follow(draw("dizzy", flat(mob.getLocation()).add(0, h, 0), ScytheFx.ALL, null), mob, h);
    }

    // ------------------------------------------------------------------ Pinwheel Post

    /** The little post, planted at {@code at}, looking back at who planted it ({@code yaw} = the way she looked). */
    public final class Post {
        private final Location at;
        private final Lasting all;
        private final ScytheFx.Drawn it;

        private Post(Location at, float yaw) {
            this.at = flat(at);
            this.at.setYaw(yaw);
            it = draw("post", this.at, ScytheFx.ALL, null);
            all = new Lasting(it, draw("post_wind", this.at, ScytheFx.ALL, null));
            once("post_in", this.at);
        }

        public void pulse() {
            once("post_pulse", at.clone().add(0, 0.02, 0));
        }

        /** Its time is up: it flies away by itself. {@code early}: replaced or its owner left. */
        public void end(boolean early) {
            once("post_out", at);
            if (early) all.end();
            else later(24, all::end);
        }
    }

    public Post post(Location at, float yaw) {
        return new Post(at, yaw);
    }

    // ------------------------------------------------------------------ Eye of the Storm

    /** The storm round her: she sees one with a clear view in the middle. */
    public final class Storm {
        private final UUID owner;
        private final Lasting all;

        private Storm(UUID owner, Location centre) {
            this.owner = owner;
            Predicate<Player> her = v -> v.getUniqueId().equals(owner);
            Location l = level(centre);
            all = new Lasting(draw("storm", l, her.negate(), null), draw("stormown", l, her, null));
            once("storm_in", l);
        }

        private Location level(Location centre) {
            Location l = flat(centre).add(0, 0.02, 0);
            l.setYaw(0);
            return l;
        }

        public void move(Location centre) {
            all.move(level(centre));
        }

        /** 22 ticks before it is over: it folds up into two great wings behind her. */
        public void wings(Entity her, Location centre) {
            Predicate<Player> self = v -> v.getUniqueId().equals(owner);
            ScytheFx.Drawn d = draw("wings", flat(centre), self.negate(), null);
            if (!(her instanceof Player p)) return;
            runners.add(() -> {
                if (d.gone() || !p.isValid() || p.getWorld() != d.at().getWorld()) return false;
                d.move(flat(p.getLocation()));
                return true;
            });
            later(13, () -> {
                if (p.isValid() && !p.isDead()) withView(draw("wingsown", p.getEyeLocation(), self, p), p);
            });
        }

        public void clap(Location centre) {
            once("clap", flat(centre));
        }

        public void end() {
            all.end();
        }
    }

    public Storm storm(UUID owner, Location centre) {
        return new Storm(owner, centre);
    }

    /** They land in one heap. */
    public void heap(Location at) {
        Location g = ground(at.clone().add(0, 0.5, 0), 6);
        once("heap", flat(g == null ? at : g));
    }

    // ------------------------------------------------------------------ what belongs to a clip or to a small thing

    /** An effect at a place, the way {@code at} looks. */
    public void at(String name, Location at) {
        once(name, flat(at));
    }

    /**
     * ... that comes out of her staff by itself. In her own view the staff in her hand has it; on her own Bedrock screen it is one of
     * its own ({@link #HERS} on top of its number), which the pack hides while she looks through her own eyes.
     */
    public void others(String name, Location at, Player her) {
        Location l = flat(at);
        draw(name, l, ScytheFx.except(her), her);
        if (platforms.isBedrock(her)) fx.draw(name, l, 1, HERS + KyutiRules.aim(0, l.getYaw()), ScytheFx.only(her), LIFE.get(name), her);
    }

    /** A loop that stays with {@code e} and turns with it, for as long as {@code on} says so. */
    public void with(String name, Entity e, Predicate<Player> who, java.util.function.BooleanSupplier on) {
        ScytheFx.Drawn d = draw(name, flat(e.getLocation()), who, null);
        runners.add(() -> {
            if (d.gone() || !e.isValid() || e.getWorld() != d.at().getWorld() || !on.getAsBoolean()) {
                d.end();
                return false;
            }
            Location l = e.getLocation();
            if (e instanceof LivingEntity b) l.setYaw(b.getBodyYaw());
            d.move(flat(l));
            return true;
        });
    }

    /** A wind that stays (breath, digwind) with {@code e} or at {@code at}, and fades when {@code on} says no. */
    public void wind(String name, Entity e, Location at, java.util.function.BooleanSupplier on) {
        ScytheFx.Drawn d = draw(name, flat(at), ScytheFx.ALL, null);
        runners.add(() -> {
            if (d.gone()) return false;
            if (e != null && (!e.isValid() || e.getWorld() != d.at().getWorld())) {
                d.end();
                return false;
            }
            if (e != null) {
                Location l = flat(e.getLocation());
                l.setYaw(0);
                d.move(l);
            }
            if (on.getAsBoolean()) return true;
            d.variant(1);
            d.endIn(9);
            return false;
        });
    }

    // ------------------------------------------------------------------ Sunset Kite

    /** The kite on its line. {@code yaw} = where she looked when it left. */
    public final class Kite {
        private final Player her;
        private final float yaw;
        private final ScytheFx.Drawn kite, line, own;
        private boolean gone;

        private Kite(Player her) {
            this.her = her;
            Location feet = flat(her.getLocation());
            yaw = feet.getYaw();
            kite = draw("kite", feet, ScytheFx.ALL, null);
            line = fx.draw("kite_line", feet, 1, 1, ScytheFx.except(her), 0, null);
            own = fx.draw("kite_line", feet, 1, 1, ScytheFx.only(her), 0, null);
            once("kite_in", place(0));
        }

        /** Where it is {@code u} ticks after it left. */
        private Location place(double u) {
            double[] k = KyutiRules.kite(u);
            Location feet = her.getLocation();
            feet.setYaw(yaw);
            return ScytheFx.place(feet, k[0] * 16, k[1] * 16, -k[2] * 16, 1, yaw);
        }

        public Location at(double u) {
            return place(u);
        }

        /** Every tick; {@code wheel} = where her pinwheel is for others. */
        public void tick(int u, Location wheel) {
            if (gone) return;
            Location feet = flat(her.getLocation());
            feet.setYaw(yaw);
            kite.move(feet);
            Location to = place(u + 1);
            string(line, wheel, to);
            string(own, ownWheel(her, KITE_WHEEL), to);
            if (u == 199) once("kite_in", place(u));
        }

        private void string(ScytheFx.Drawn d, Location from, Location to) {
            Vector v = to.toVector().subtract(from.toVector());
            double n = v.length();
            if (n < 0.05) return;
            Location l = from.clone().setDirection(v);
            d.move(l);
            d.variant(KyutiRules.line(l.getPitch(), n));
        }

        public void end(boolean early) {
            if (gone) return;
            gone = true;
            line.end();
            own.end();
            if (!early) return;
            if (her.isOnline() && her.getWorld() == kite.at().getWorld()) once("kite_in", place(kite.age()));
            kite.end();
        }
    }

    public Kite kite(Player her) {
        return new Kite(her);
    }

    // ------------------------------------------------------------------ the rest

    /** /hel weapon kyuti-show: any effect by its name, in front of whoever looks at it. */
    public void test(String name, Location at, int ticks) {
        ScytheFx.Drawn d = name.equals("kite_line") ? fx.draw(name, at, 1, KyutiRules.line(at.getPitch(), 5), ScytheFx.ALL, 0, null) : once(name, at);
        if (LIFE.get(name) == 0 || LOOPS.contains(name)) d.endIn(ticks);
    }

    /** What is on screen now (self-tests): "name age variant scale" each. */
    public List<String> playing(Player viewer) {
        return fx.playing(viewer);
    }

    public int count() {
        return fx.count();
    }

    /** Entities in the world for it. */
    public int entities() {
        return fx.entities();
    }

    public void clear() {
        runners.clear();
        slowed.clear();
        until.clear();
        fx.clear();
    }
}
