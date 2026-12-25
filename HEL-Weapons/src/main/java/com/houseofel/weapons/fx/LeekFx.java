package com.houseofel.weapons.fx;

import com.houseofel.weapons.PlatformService;
import com.houseofel.weapons.engine.ScytheFrames;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * ducky's V2 effects (tools/weapons/leek_v2), drawn by {@link ScytheFx}: one entity on Bedrock, one display on Java. An
 * effect "&lt;name&gt;_me" is the same as he sees it himself, without what would be in front of his eyes.
 */
public final class LeekFx {
    private final ScytheFx fx;
    private final PlatformService platforms;
    /** Effect -> ticks, as the pack builder made them. */
    private final Map<String, Integer> life = new HashMap<>();
    private final List<Following> following = new ArrayList<>();

    private record Following(ScytheFx.Drawn drawn, Supplier<Location> at) {
    }

    public LeekFx(Plugin plugin, ScytheFx fx, PlatformService platforms) {
        this.fx = fx;
        this.platforms = platforms;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    public void frames(ScytheFrames frames) {
        for (String n : frames.names()) {
            if (n.startsWith("leek_") && !frames.of(n).byTick().isEmpty()) life.put(n, frames.of(n).byTick().lastKey() + 1);
        }
    }

    public int ticks(String name) {
        return life.getOrDefault(name, 40);
    }

    public ScytheFx fx() {
        return fx;
    }

    /** An effect that stays where it is, for everyone. */
    public ScytheFx.Drawn at(String name, Location at, double scale, Player owner) {
        return fx.draw(name, at, scale, 0, ScytheFx.ALL, ticks(name), owner);
    }

    /** An effect that goes along with {@code p}: {@code turns} = turning with him too, otherwise it keeps pointing the way it began. */
    public List<ScytheFx.Drawn> on(Player p, String name, boolean turns) {
        List<ScytheFx.Drawn> made = new ArrayList<>(2);
        float yaw = p.getLocation().getYaw();
        Supplier<Location> at = () -> {
            Location l = p.getLocation();
            if (!turns) l.setYaw(yaw);                        // else where he looks: skills turn his body there (the server only guesses the body)
            l.setPitch(0);
            return l;
        };
        if (life.containsKey(name + "_me")) {
            made.add(follow(name, at, ScytheFx.except(p), ticks(name), p));
            made.add(follow(name + "_me", at, ScytheFx.only(p), ticks(name + "_me"), p));
        } else {
            made.add(follow(name, at, ScytheFx.ALL, ticks(name), p));
        }
        return made;
    }

    /** One effect that goes where {@code at} says, {@code ticks} long (0 = until it is ended). */
    public ScytheFx.Drawn follow(String name, Supplier<Location> at, Predicate<Player> who, int ticks, Player owner) {
        return follow(name, at, who, ticks, owner, ScytheFx.BODY);
    }

    public ScytheFx.Drawn follow(String name, Supplier<Location> at, Predicate<Player> who, int ticks, Player owner, double scale) {
        ScytheFx.Drawn d = fx.draw(name, at.get(), scale, 0, who, ticks, owner);
        following.add(new Following(d, at));
        return d;
    }

    /** Drawn round his eye, not his feet: it has to stay in the corner of his view. */
    static boolean sign(String name) {
        return name.equals("leek_sign") || name.equals("leek_score");
    }

    /**
     * A sign in the corners of his own view. Java's display turns with his camera by itself; Bedrock's entity only knows yaw,
     * so there it is moved up and down in front of him instead.
     */
    public void sign(Player p, String name) {
        follow(name, () -> {
            Location l = p.getEyeLocation();
            l.setYaw(0);
            l.setPitch(0);
            return l;
        }, java().and(ScytheFx.only(p)), ticks(name), p, 1);
        follow(name, () -> {
            Location l = p.getEyeLocation();
            org.bukkit.util.Vector to = l.getDirection();
            l.setPitch(0);
            return l.add(to.subtract(l.getDirection()).multiply(SIGN));
        }, bedrock().and(ScytheFx.only(p)), ticks(name), p, 1);
    }

    /** A number over {@code at}, facing everyone who sees it: one effect a viewer (from behind it would read backwards). */
    public void number(String name, Supplier<Location> at, Predicate<Player> who, Player owner) {
        Location here = at.get();
        for (Player v : here.getWorld().getPlayers()) {
            if (!who.test(v) || v.getLocation().distanceSquared(here) > NEAR * NEAR) continue;
            follow(name, () -> {
                Location l = at.get(), eye = v.getLocation();
                if (eye.getWorld() == l.getWorld()) l.setYaw((float) Math.toDegrees(Math.atan2(l.getX() - eye.getX(), eye.getZ() - l.getZ())));
                l.setPitch(0);
                return l;
            }, ScytheFx.only(v), ticks(name), owner);
        }
    }

    /** Further away nobody reads a number. */
    private static final double NEAR = 48;

    /** How far in front of him signs are, blocks (fx_return.py: 40 pixels). */
    private static final double SIGN = 2.5;

    public Predicate<Player> java() {
        return v -> !platforms.isBedrock(v);
    }

    public Predicate<Player> bedrock() {
        return platforms::isBedrock;
    }

    private void tick() {
        following.removeIf(f -> f.drawn.gone());
        for (Following f : List.copyOf(following)) {
            Location to = f.at.get(), was = f.drawn.at();
            if (to.getWorld() != was.getWorld()) f.drawn.end();
            else if (!to.equals(was)) f.drawn.move(to);
        }
    }
}
