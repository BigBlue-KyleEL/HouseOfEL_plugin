package com.houseofel.weapons;

import com.houseofel.weapons.engine.LeekClip;
import com.houseofel.weapons.fx.LeekFx;
import com.houseofel.weapons.fx.ScytheFx;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * What the Encore looks like (film 7): a stage with five spotlights, seven poses on seven bells, a bow; whoever has to
 * listen gets a pause sign. Only looks: {@link Encore} counts, plays the bells and holds them still.
 */
final class EncoreLook {
    /** So many of the frozen get a sign: more would be a wall of notes on a phone. */
    private static final int SIGNS = 12;

    private record Frozen(LivingEntity mob, List<ScytheFx.Drawn> drawn) {
    }

    private final LeekFx fx;
    private final LeekPose pose;
    private final NoteLook notes;
    /** The 39th note is still in the air when he lets go: he has this long to stop firing, then the moment is over. */
    private static final int WAIT = 10;
    private final Map<UUID, Integer> waiting = new HashMap<>();
    private final List<Frozen> frozen = new ArrayList<>();

    EncoreLook(Plugin plugin, LeekFx fx, LeekPose pose, NoteLook notes) {
        this.fx = fx;
        this.pose = pose;
        this.notes = notes;
        Bukkit.getScheduler().runTaskTimer(plugin, () -> frozen.removeIf(f -> {
            if (f.mob.isValid() && !f.mob.isDead()) return f.drawn.stream().allMatch(ScytheFx.Drawn::gone);
            f.drawn.forEach(ScytheFx.Drawn::end);
            return true;
        }), 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> waiting.entrySet().removeIf(w -> {
            Player p = Bukkit.getPlayer(w.getKey());
            w.setValue(w.getValue() - 1);
            return p == null || w.getValue() < 0 || pose(p);
        }), 1L, 1L);
    }

    /** One of the last hits before it: the number over his head. */
    void near(Player p, int n) {
        String name = "leek_" + n;
        if (!pose.on(p)) return;
        fx.number(name, p::getLocation, ScytheFx.except(p), p);
    }

    void stage(Player p) {
        Location at = ReturnLook.flat(p.getLocation());
        fx.follow("leek_encore", () -> at, ScytheFx.except(p), fx.ticks("leek_encore"), p);
        fx.follow("leek_encore_me", () -> at, ScytheFx.only(p), fx.ticks("leek_encore_me"), p);
        fx.number("leek_big", at::clone, ScytheFx.except(p), p);
        fx.sign(p, "leek_score");
        if (!pose(p)) waiting.put(p.getUniqueId(), WAIT);
    }

    /** He poses, unless he is still firing: the next shot would cut that off after a tick. @return false = not yet. */
    private boolean pose(Player p) {
        if (!pose.on(p) || LeekPose.flat(p)) return true;
        if (notes.holding(p)) return false;
        pose.play(p, LeekClip.ENCORE);
        return true;
    }

    void freeze(LivingEntity mob, int ticks) {
        if (frozen.size() >= SIGNS) return;
        double wide = Math.clamp(mob.getWidth() / .6, .7, 2.5);
        Supplier<Location> feet = () -> ReturnLook.flat(mob.getLocation());
        float yaw = mob.getLocation().getYaw();
        frozen.add(new Frozen(mob, List.of(
                fx.follow("leek_pause", () -> {
                    Location l = feet.get().add(0, mob.getHeight(), 0);
                    l.setYaw(yaw);
                    return l;
                }, ScytheFx.ALL, ticks, null, Math.min(1.6, wide)),
                fx.follow("leek_hold", feet, ScytheFx.ALL, ticks, null, wide))));
    }

    int count() {
        return frozen.size();
    }
}
