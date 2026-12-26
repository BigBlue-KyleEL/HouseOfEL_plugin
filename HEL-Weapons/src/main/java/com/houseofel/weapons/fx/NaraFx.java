package com.houseofel.weapons.fx;

import com.houseofel.weapons.PlatformService;
import com.houseofel.weapons.engine.NaraNumbers;
import com.houseofel.weapons.fx.BubbleFx.Pal;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * The effects of Narashi's Sunset Bubbler V2 (approved by Kyle 2026-12-25; tools/weapons/narashi_v2/fx.py makes them): the pack
 * entities {@code hel_weapons:nara_*}, drawn by an engine like the scythe's ({@link ScytheFx}). Her small flying bubbles stay with
 * {@link BubbleFx}. One language: sunset bands = her soap, white foam = lift, ride, air, steam; hearts = healing and nothing else;
 * the coral star = damage. Looks only: nothing here decides anything, and nothing here may throw into the skills.
 */
public final class NaraFx {
    /** What {@code tools/weapons/narashi_v2/fx.py} drew the Big Bubble, a shield and a caught animal at, in blocks across. */
    private static final double BIG = 2.8, SHELL = 2.1;
    private static final double ZOMBIE_WIDE = 0.6, ZOMBIE_TALL = 1.95;

    private final Plugin plugin;
    private final PlatformService platforms;
    private final ScytheFx fx;
    private final Set<Runner> runners = new HashSet<>();
    private final Map<UUID, Helmet> helmets = new HashMap<>();
    private long ticks;

    /** Something that is moved every tick until it says no. */
    private interface Runner {
        boolean tick();
    }

    public NaraFx(Plugin plugin, PlatformService platforms, double viewRange, ScytheFxJava java) {
        this.plugin = plugin;
        this.platforms = platforms;
        fx = new ScytheFx(plugin, platforms, viewRange, "hel_weapons:nara_");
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
                plugin.getLogger().log(java.util.logging.Level.WARNING, "[narashi fx] failed", e);
                on = false;
            }
            if (!on) runners.remove(r);
        }
    }

    // ------------------------------------------------------------------ small tools

    private static Location at(World w, Vector pos, Vector dir) {
        Location l = pos.toLocation(w);
        if (dir != null && dir.lengthSquared() > 1e-9) l.setDirection(dir);
        return l;
    }

    /** She has two colours by day and at sunset; what was only made in one uses that. */
    private static String soft(Pal p) {
        return p == Pal.S ? "s" : "n";
    }

    private ScytheFx.Drawn once(String name, Location at, double scale, int life) {
        return fx.draw(name, at, scale, 0, ScytheFx.ALL, life, null);
    }

    private ScytheFx.Drawn aimed(String name, Location at, double scale, int life, Predicate<Player> who) {
        return fx.draw(name, at, scale, NaraNumbers.aim(at.getPitch()), who, life, null);
    }

    /** Stays with {@code e} while it plays. */
    private void follow(ScytheFx.Drawn d, Entity e, double up) {
        runners.add(() -> {
            if (d.gone() || !e.isValid() || e.getWorld() != d.at().getWorld()) return false;
            Location l = e.getLocation().add(0, up, 0);
            l.setYaw(d.at().getYaw());
            d.move(l);
            return true;
        });
    }

    /** The top of the ground under a point, at most {@code deep} blocks down; null = nothing there. */
    private static Location ground(World w, Vector from, double deep) {
        for (double y = from.getY(); y > from.getY() - deep; y -= 1) {
            Block b = w.getBlockAt((int) Math.floor(from.getX()), (int) Math.floor(y), (int) Math.floor(from.getZ()));
            if (b.isPassable()) continue;
            return new Location(w, from.getX(), Math.min(b.getBoundingBox().getMaxY(), from.getY()) + 0.02, from.getZ());
        }
        return null;
    }

    // ------------------------------------------------------------------ the stream

    /** A burst leaves the ring of her staff: a hoop of soap and drops. In her own view the ring is elsewhere and this would sit in the way. */
    public void shot(Player her, Vector dir, Pal pal) {
        Vector right = new Vector(-dir.getZ(), 0, dir.getX());
        right = right.lengthSquared() < 1e-6 ? new Vector(1, 0, 0) : right.normalize();
        Vector ring = her.getEyeLocation().toVector().add(dir.clone().multiply(1.9)).add(right.multiply(0.35)).add(new Vector(0, -0.25, 0));
        aimed("shot_" + soft(pal), at(her.getWorld(), ring, dir), 1, 8, ScytheFx.except(her));
    }

    /** A small bubble bursts. */
    public void pop(World w, Vector at, Pal pal) {
        once("pop_" + pal.code, at.toLocation(w), 1, 10);
    }

    /** It hurt an enemy: the coral star. */
    public void hit(World w, Vector at) {
        once("hit", at.toLocation(w), 1, 10);
    }

    // ------------------------------------------------------------------ Big Bubble

    /** One Big Bubble. She sees a copy with a window in it while she holds it, so she can aim. */
    public final class Big {
        private final World world;
        private final UUID owner;
        private ScytheFx.Drawn all, own, turn, sun, rain;
        private Pal pal;
        private Vector pos;
        private double radius;
        private int inside, feeds, launched = -1, age, gold = -1;
        private boolean raining, gone;

        private Big(World world, UUID owner, Vector pos, double radius, Pal pal) {
            this.world = world;
            this.owner = owner;
            this.pos = pos.clone();
            this.radius = radius;
            this.pal = pal;
            draw();
        }

        private int number() {
            return NaraNumbers.big(radius * 2, inside, feeds, launched >= 0);
        }

        private boolean held() {
            return launched < 0 || age - launched < 6;
        }

        private void draw() {
            if (all != null) all.end();
            all = fx.draw("big_" + pal.code, pos.toLocation(world), 1, number(), v -> !held() || !v.getUniqueId().equals(owner), 0, null);
            if (own != null) own.end();
            own = held() && pal != Pal.G ? fx.draw("bigown_" + pal.code, pos.toLocation(world), 1, number(), v -> v.getUniqueId().equals(owner), 0, null) : null;
        }

        public Vector position() {
            return pos.clone();
        }

        /** Next tick. {@code full}: how full it is fed, 0 to 1. */
        public void move(Vector to, double r, Pal p, double full) {
            if (gone) return;
            age++;
            pos = to.clone();
            radius = r;
            inside = (int) Math.min(8, Math.ceil(full * 8 - 1e-6));
            Location l = to.toLocation(world);
            if (p == Pal.G && gold < 0) turnGold(l);
            else if (p != pal && gold < 0) {
                pal = p;
                draw();
            }
            if (gold >= 0 && age - gold == 10) sun = fx.draw("sun", l, r * 2 / BIG, 0, ScytheFx.ALL, 0, null);
            if (gold >= 0 && age - gold == 17) {
                pal = Pal.G;
                draw();
            }
            if (own != null && !held()) {
                own.end();
                own = null;
                all.refresh();
            }
            for (ScytheFx.Drawn d : new ScytheFx.Drawn[]{all, own, turn, sun}) if (d != null && !d.gone()) d.move(l);
            if (all != null && !all.gone()) all.variant(number());
            if (own != null) own.variant(number());
            if (raining && rain != null) rain.variant(height());
        }

        private void turnGold(Location l) {
            gold = age;
            if (own != null) own.end();
            own = null;
            all.end();
            turn = once("gold", l, radius * 2 / BIG, 18);
        }

        public void launch() {
            if (launched < 0) launched = age;
        }

        /** One of her bubbles (or a note) went in at {@code at}. */
        public void feed(Vector at) {
            feeds++;
            Vector out = at.clone().subtract(pos);
            if (out.lengthSquared() < 1e-6) out = new Vector(0, 1, 0);
            aimed("feed", at(world, pos.clone().add(out.clone().normalize().multiply(radius)), out), radius * 2 / BIG, 7, ScytheFx.ALL);
        }

        private int height() {
            return (int) Math.round(Math.max(2, pos.getY() - rain.at().getY()) * 16);
        }

        /** Bubble Rain begins: the crescent starts its round, the circle opens on the ground, light falls. */
        public void rain() {
            if (gone || raining) return;
            raining = true;
            if (sun != null) sun.variant(1);
            Location g = ground(world, pos, 24);
            if (g == null) return;
            g.setYaw(0);
            rain = fx.draw("rain", g, 1, (int) Math.round((pos.getY() - g.getY()) * 16), ScytheFx.ALL, 0, null);
        }

        /** The rain is over. */
        public void finale() {
            once("finale", pos.toLocation(world), radius * 2 / BIG, 30);
        }

        public void remove() {
            if (gone) return;
            gone = true;
            for (ScytheFx.Drawn d : new ScytheFx.Drawn[]{all, own, turn, sun, rain}) if (d != null) d.end();
        }

        public boolean removed() {
            return gone;
        }
    }

    public Big big(World w, UUID owner, Vector pos, double radius, Pal pal) {
        return new Big(w, owner, pos, radius, pal);
    }

    /** She blows it up: drops are pulled in out of the air, rings run out under her. */
    public void gather(Big b) {
        ScytheFx.Drawn d = fx.draw("gather", b.pos.toLocation(b.world), 1, 0, v -> !v.getUniqueId().equals(b.owner), 38, null);
        runners.add(() -> {
            if (d.gone()) return false;
            if (b.gone || b.launched >= 0) d.end();
            else d.move(b.pos.toLocation(b.world));
            return !d.gone();
        });
    }

    public void ripple(Location feet) {
        Location l = feet.clone().add(0, 0.02, 0);
        once("ripple", l, 1, 14);
    }

    /** The burst, and the foam that rolls out over the ground under it. */
    public void boom(World w, Vector pos, double radius, Pal pal, double reach) {
        once("boom_" + soft(pal), pos.toLocation(w), Math.max(0.5, radius * 2 / BIG), 26);
        Location g = ground(w, pos, 7);
        if (g != null) once("boomfloor", g, Math.max(0.3, reach / 5.9), 14);
    }

    /** A soaped enemy goes: the more soap, the bigger. */
    public void chain(LivingEntity m, int stacks) {
        double k = Math.clamp(Math.max(m.getWidth() / ZOMBIE_WIDE, m.getHeight() / ZOMBIE_TALL), 0.6, 2.5);
        once("chain_" + Math.clamp(stacks, 1, 3), m.getLocation().add(0, m.getHeight() * 0.55, 0), k, 16);
    }

    /** Hearts, and only healing has them. */
    public void heal(Player p) {
        Location l = p.getLocation();
        ScytheFx.Drawn d = fx.draw("heal", l, 1, 0, ScytheFx.except(p), 24, null);
        follow(d, p, 0.02);
        Location eye = p.getEyeLocation();
        ScytheFx.Drawn own = fx.draw("healown", eye, 1, 0, ScytheFx.only(p), 24, p);
        runners.add(() -> {
            if (own.gone() || !p.isValid() || p.getWorld() != own.at().getWorld()) return false;
            own.move(p.getEyeLocation());
            return true;
        });
    }

    /** A drop of gold rain on the ground. */
    public void splash(World w, Vector at) {
        once("splash", at.toLocation(w), 1, 9);
    }

    // ------------------------------------------------------------------ Bubble Shield

    /** The bubble round a friend; whoever is in it does not see it (as before). */
    public final class Shield {
        private final UUID who;
        private final double radius;
        private ScytheFx.Drawn d;
        private Pal pal;
        private int pieces = 1, events, what, from;

        private Shield(LivingEntity e, Vector centre, double radius, Pal pal) {
            this.who = e.getUniqueId();
            this.radius = radius;
            this.pal = pal;
            start(centre.toLocation(e.getWorld()));
        }

        private void start(Location l) {
            if (d != null) d.end();
            d = fx.draw("shield_" + soft(pal), l, radius * 2, number(), v -> !v.getUniqueId().equals(who), 0, null);
        }

        private int number() {
            return NaraNumbers.shield(pieces, events, what, from);
        }

        public Vector position() {
            return d.at().toVector();
        }

        public void move(Vector to, World w, Pal p, double part) {
            pieces = Math.clamp((int) Math.ceil(part * 14 - 1e-6), 1, 14);
            Location l = to.toLocation(w);
            if (p != pal || d.at().getWorld() != w) {
                pal = p;
                start(l);
            }
            d.move(l);
            d.variant(number());
        }

        private void event(int kind, Vector way) {
            events = events % 99 + 1;
            what = kind;
            from = way == null || way.lengthSquared() < 1e-6 ? 0 : (int) Math.round(((Math.toDegrees(Math.atan2(-way.getX(), way.getZ())) + 360) % 360) / 10) % 36;
            d.variant(number());
        }

        public void fed(Vector way) {
            event(1, way);
        }

        /** Struck from {@code way} (null = from nowhere): it dents, whoever is in it does not. */
        public void hit(Vector way) {
            event(2, way);
            if (way == null || way.lengthSquared() < 1e-6) return;
            Vector out = way.clone().normalize();
            Location l = d.at().add(out.clone().multiply(radius));
            l.setDirection(out);
            aimed("shieldhit", l, 1, 11, v -> !v.getUniqueId().equals(who));
        }

        /** It caught a fall. */
        public void landed(Location feet) {
            event(3, null);
            once("soften", feet.clone().add(0, 0.02, 0), 1, 14);
        }

        public void burst() {
            if (d.gone()) return;
            once("burst_" + soft(pal), d.at(), radius * 2 / SHELL, 15);
            d.end();
        }

        public void remove() {
            d.end();
        }
    }

    public Shield shield(LivingEntity e, Vector centre, double radius, Pal pal) {
        return new Shield(e, centre, radius, pal);
    }

    // ------------------------------------------------------------------ Bubble Carry, Bubble Trap

    /** The bubble round a caught mob. */
    public final class Hold {
        private final UUID owner;
        private final boolean trap;
        private ScytheFx.Drawn all, own;
        private Pal pal;
        private double size;

        private Hold(World w, UUID owner, Vector centre, double radius, Pal pal, boolean trap) {
            this.owner = owner;
            this.trap = trap;
            this.pal = pal;
            this.size = radius * 2;
            start(centre.toLocation(w));
            once("snap", centre.toLocation(w), size, 8);
        }

        private void start(Location l) {
            if (all != null) all.end();
            if (own != null) own.end();
            // what circles her passes right in front of her eyes: her copy has a window. A trapped enemy is seen by all alike
            all = fx.draw("hold_" + soft(pal), l, size, trap ? 1 : 0, trap ? ScytheFx.ALL : v -> !v.getUniqueId().equals(owner), 0, null);
            own = trap ? null : fx.draw("holdown_" + soft(pal), l, size, 0, v -> v.getUniqueId().equals(owner), 0, null);
        }

        public void move(Vector to, World w, Pal p) {
            Location l = to.toLocation(w);
            if (p != pal || all.at().getWorld() != w) {
                pal = p;
                start(l);
            }
            all.move(l);
            if (own != null) own.move(l);
        }

        public void burst() {
            if (all.gone()) return;
            once("burst_" + soft(pal), all.at(), size / SHELL, 15);
            remove();
        }

        public void remove() {
            all.end();
            if (own != null) own.end();
        }
    }

    public Hold hold(World w, UUID owner, Vector centre, double radius, Pal pal, boolean trap) {
        return new Hold(w, owner, centre, radius, pal, trap);
    }

    // ------------------------------------------------------------------ Bubble Lift, the ride

    /** The column of the lift and the cloud on top. */
    public final class Lift {
        private final Location base;
        private final double height;
        private final ScytheFx.Drawn column;
        private ScytheFx.Drawn cloud;

        private Lift(Location base, double radius, double height) {
            this.base = base.clone();
            this.base.setYaw(0);
            this.height = height;
            column = fx.draw("lift", this.base, radius / 2.1, (int) Math.round(height * 16), ScytheFx.ALL, 0, null);
        }

        public void cloud(double radius) {
            if (cloud == null) cloud = fx.draw("raft", base.clone().add(0, height, 0), radius / 3.5, 0, ScytheFx.ALL, 0, null);
        }

        public void end(boolean quick) {
            if (cloud != null) {
                cloud.end();
                if (!quick) once("cloudend", base.clone().add(0, height, 0), 1, 14);
            }
            if (quick) column.end();
            else {
                column.variant((int) Math.round(height * 16) + 10000);
                column.endIn(15);
            }
        }
    }

    public Lift lift(Location base, double radius, double height) {
        return new Lift(base, radius, height);
    }

    public void risefoam(Location middle) {
        once("risefoam", middle, 1, 14);
    }

    public void ridepop(World w, Vector middle) {
        once("ridepop", middle.toLocation(w), 1, 22);
    }

    public void wake(World w, Vector at, int n) {
        once("wake_" + n % 2, at.toLocation(w), 1, 20);
    }

    // ------------------------------------------------------------------ soap on an enemy

    /** The foam on one soaped mob: feet, then a ring round the waist, then hat and beard. */
    public final class Suds {
        private final LivingEntity mob;
        private final ScytheFx.Drawn d;
        private int level;

        private Suds(LivingEntity mob, int level) {
            this.mob = mob;
            this.level = level;
            d = fx.draw("soap", place(), Math.clamp(mob.getWidth() / ZOMBIE_WIDE, 0.4, 5), number(), ScytheFx.ALL, 0, null);
        }

        private Location place() {
            Location l = mob.getLocation();
            l.setYaw(mob.getBodyYaw());
            return l;
        }

        private int number() {
            return NaraNumbers.soap(level, false, mob.getHeight() / ZOMBIE_TALL / Math.clamp(mob.getWidth() / ZOMBIE_WIDE, 0.4, 5));
        }

        public void level(int n) {
            level = n;
            d.variant(number());
        }

        public boolean tick() {
            if (!mob.isValid() || mob.isDead() || mob.getWorld() != d.at().getWorld()) return false;
            d.move(place());
            return !d.gone();
        }

        public void end() {
            d.end();
        }
    }

    public Suds suds(LivingEntity mob, int level) {
        return new Suds(mob, level);
    }

    // ------------------------------------------------------------------ the small ones

    private static final class Helmet {
        ScytheFx.Drawn d;
        long until;
    }

    /** Whoever can breathe under water because of her wears a bubble on the head (not in their own view). */
    public void helmet(LivingEntity e, int linger) {
        Helmet h = helmets.get(e.getUniqueId());
        if (h != null) {
            h.until = ticks + linger;
            return;
        }
        Helmet n = new Helmet();
        n.until = ticks + linger;
        n.d = fx.draw("helmet", head(e), 1, 0, v -> !v.getUniqueId().equals(e.getUniqueId()), 0, null);
        helmets.put(e.getUniqueId(), n);
        runners.add(() -> {
            if (ticks <= n.until && e.isValid() && !e.isDead() && e.getWorld() == n.d.at().getWorld()) {
                n.d.move(head(e));
                return true;
            }
            helmets.remove(e.getUniqueId());
            if (e.isValid() && !e.isDead()) once("pop_w", n.d.at(), 1.6, 10);
            n.d.end();
            return false;
        });
    }

    private static Location head(LivingEntity e) {
        Location l = e.getEyeLocation().add(0, 0.03, 0);
        l.setPitch(0);
        return l;
    }

    /** A bubble of air flies from her staff to a friend's head. */
    public void air(Location from, LivingEntity to) {
        ScytheFx.Drawn d = fx.draw("air", from, 6.6 / 16, 0, ScytheFx.ALL, 0, null);
        int[] t = {0};
        runners.add(() -> {
            if (++t[0] > 10 || !to.isValid() || to.getWorld() != from.getWorld()) {
                d.end();
                return false;
            }
            double q = t[0] / 10.0;
            d.move(from.clone().add(head(to).subtract(from).toVector().multiply(q)).add(0, Math.sin(Math.PI * q), 0));
            return true;
        });
    }

    /** A fire goes out in white steam; {@code small}: one flame. */
    public void steam(World w, Vector at, boolean small) {
        once(small ? "puff" : "steam", at.toLocation(w), 1, 26);
    }

    public void bloom(Location at) {
        once("bloom", at, 1, 10);
    }

    /** BOO. {@code ring}: the lantern of her staff; {@code yaw}: where the creeper stands. */
    public void cat(Location ring, float yaw, Player her) {
        Location l = ring.clone();
        l.setYaw(yaw);
        fx.draw("cat", l, 1, 0, ScytheFx.ALL, 29, her);
    }

    /**
     * Draws an effect that belongs to one of her clips; it ends when {@code on} says so. On her own Bedrock screen it is one of its
     * own (variant 1), which the pack hides while she looks through her own eyes: there her staff draws it.
     */
    public void clip(String name, Location at, int life, Player her, java.util.function.BooleanSupplier on) {
        clip(name, at, life, her, 0, ScytheFx.except(her), on);
        if (platforms.isBedrock(her)) clip(name, at, life, her, 1, ScytheFx.only(her), on);
    }

    private void clip(String name, Location at, int life, Player her, int variant, Predicate<Player> who, java.util.function.BooleanSupplier on) {
        ScytheFx.Drawn d = fx.draw(name, at, 1, variant, who, life, her);
        runners.add(() -> {
            if (!d.gone() && !on.getAsBoolean()) d.end();
            return !d.gone();
        });
    }

    // ------------------------------------------------------------------ housekeeping

    public int count() {
        return fx.count();
    }

    /** See {@link ScytheFx#playing}. */
    public List<String> playing(Player viewer) {
        return fx.playing(viewer);
    }

    /** Entities in the world for what is on screen now. */
    public int entities() {
        return fx.entities();
    }

    public void endAll(UUID owner) {
        fx.endAll(owner);
    }

    public void clear() {
        runners.clear();
        helmets.clear();
        fx.clear();
    }

    /** For the self-test: draws any effect by name. */
    public ScytheFx.Drawn test(String name, Location at, double scale, int number, int life) {
        return fx.draw(name, at, scale, number, ScytheFx.ALL, life, null);
    }

    /** Every effect the pack has, for the self-test. */
    public static List<String> names() {
        List<String> n = new ArrayList<>();
        for (String s : new String[]{"shot", "burst", "boom", "bigown", "shield", "hold", "holdown"}) n.addAll(List.of(s + "_n", s + "_s"));
        for (String s : new String[]{"pop_n", "pop_s", "pop_g", "pop_w", "big_n", "big_s", "big_g", "bigown_g", "boomfloor", "chain_1", "chain_2", "chain_3", "heal",
                "healown", "hit", "feed", "gather", "ripple", "gold", "finale", "splash", "shieldhit", "soften", "snap", "risefoam", "ridepop", "cloudend",
                "wake_0", "wake_1", "trail_0", "trail_1", "cat", "steam", "puff", "bloom", "slam", "hiccup", "blown", "helmet", "sun", "rain", "lift", "raft",
                "soap", "air"}) n.add(s);
        return n;
    }
}
