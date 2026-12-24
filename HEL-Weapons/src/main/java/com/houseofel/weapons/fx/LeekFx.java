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
