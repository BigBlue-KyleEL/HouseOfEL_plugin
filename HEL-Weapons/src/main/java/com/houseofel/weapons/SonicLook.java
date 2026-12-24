package com.houseofel.weapons;

import com.houseofel.weapons.engine.LeekClip;
import com.houseofel.weapons.engine.ScytheSkill;
import com.houseofel.weapons.engine.SonicHop;
import com.houseofel.weapons.fx.LeekFx;
import com.houseofel.weapons.fx.ScytheFx;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * What Sonic Speed looks like (film 4): every sprint-jump is a hop, wilder the faster he is, with a front flip now and then
 * at the cap; every stacked landing goes off like a dropped cymbal; five stave lines and lightning trail behind him; the
 * landing that reaches the cap breaks the sound barrier; and when he stops he brakes with his heels. Only looks:
 * {@link SonicSpeed} says what happens.
 */
public final class SonicLook {
    /** A piece of the tail he will see himself, at tick {@code when}. */
    private record Piece(Location at, int number, int when, int ticks) {
    }

    private static final class State {
        final java.util.ArrayDeque<Piece> mine = new java.util.ArrayDeque<>();
        Location was, tail, landed;
        double step, landedStep;
        int age, hopAt = -99, landedAt = -99, brakeAt = -99, pieces;
        boolean left, stopping;
        final NoteLook.Skid skid = new NoteLook.Skid();
        ScytheFx.Drawn rush;
    }

    private final LeekFx fx;
    private final LeekPose pose;
    private final Map<UUID, State> states = new HashMap<>();

    private final java.util.Map<java.util.UUID, Integer> shows = new java.util.HashMap<>();

    SonicLook(LeekFx fx, LeekPose pose) {
        this.fx = fx;
        this.pose = pose;
    }

    private static boolean ours(LeekClip c) {
        return c == null || c.name().startsWith("SONIC_");
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), k -> new State());
    }

    /** He has jumped off, sprinting, with this many landings behind him. */
    void hop(Player p, int landings) {
        State st = state(p);
        st.stopping = false;
        if (!ours(pose.playing(p)) || LeekPose.flat(p) || p.isInsideVehicle()) return;
        LeekClip c = SonicHop.clip(landings, st.left);
        pose.play(p, c);
        String trail = "leek_" + (c == LeekClip.SONIC_FLIP ? "flip" : c.clip().substring("sonic_".length()));
        fx.follow(trail, () -> flat(p.getLocation()), ScytheFx.except(p), fx.ticks(trail), p);
        st.left = !st.left;
        st.hopAt = st.age;
    }

    private static Location flat(Location l) {
        l.setPitch(0);
        return l;
    }

    /** He has landed; {@code before} and {@code bonus} are how much faster he was and is. */
    void land(Player p, double before, double bonus, double cap, double radius) {
        State st = state(p);
        st.landedAt = st.age;
        st.landedStep = st.step;
        if (bonus <= 0) {
            fx.at("leek_step", p.getLocation(), 1, p);
            return;
        }
        burst(p.getLocation(), p, bonus / cap, radius);
        if (before < cap && bonus >= cap) fx.at("leek_barrier", run(p, st), 1, p);
    }

    /** Where he is, pointing the way he runs. */
    private static Location run(Player p, State st) {
        Location l = p.getLocation();
        if (st.was != null && st.was.getWorld() == l.getWorld()) {
            double dx = l.getX() - st.was.getX(), dz = l.getZ() - st.was.getZ();
            if (dx * dx + dz * dz > .01) l.setYaw((float) Math.toDegrees(Math.atan2(-dx, dz)));
        }
        return l;
    }

    /** The landing itself; {@code k} = 0..1 how fast, {@code radius} in blocks (that is what it hits). */
    void burst(Location at, Player owner, double k, double radius) {
        SonicHop.Burst b = SonicHop.burst(k, radius);
        String name = "leek_boom" + b.size();
        fx.fx().draw(name, at, b.scale(), 0, owner == null ? ScytheFx.ALL : ScytheFx.except(owner), fx.ticks(name), owner);
        if (owner != null) fx.fx().draw(name + "_me", at, b.scale(), 0, ScytheFx.only(owner), fx.ticks(name), owner);
    }

    /** Every tick while he is in Aura Mode. {@code k} = 0..1 how fast he is now. */
    void tick(Player p, double k) {
        State st = states.get(p.getUniqueId());
        if (st == null) return;
        Location l = p.getLocation();
        st.age++;
        double step = 0;
        if (st.was != null && st.was.getWorld() == l.getWorld()) step = Math.hypot(l.getX() - st.was.getX(), l.getZ() - st.was.getZ());
        else st.tail = null;
        LeekClip on = pose.playing(p);
        boolean ground = p.isOnGround();
        // a hop is twelve ticks; if the ground is still far (or he has just stayed down), his legs are the game's again
        if (on != null && on.name().startsWith("SONIC_") && on != LeekClip.SONIC_STOP
                && (st.age - st.hopAt > on.ticks + 2 || ground && st.age - st.landedAt >= 3)) pose.stop(p, on);
        if (k > 0 && ground && ours(on) && on != LeekClip.SONIC_STOP && !st.stopping && st.age - st.landedAt >= 2 && st.age - st.landedAt < 8
                && st.landedStep > .2 && step < st.landedStep * .62 && !LeekPose.flat(p)) {
            st.stopping = true;                                   // two ticks on the ground and slowing down: he has let go
            st.brakeAt = st.age;
            st.skid.reset();
            pose.play(p, LeekClip.SONIC_STOP);
            Location b = run(p, st);
            if (st.landed != null) b.setYaw(st.landed.getYaw());
            fx.at("leek_brake", b, 1, p);
        }
        if (on == LeekClip.SONIC_STOP) {
            if (st.age - st.brakeAt < 14 && ground) st.skid.step(fx, p, l);
            if (st.age - st.brakeAt > 8 && step > .1) pose.stop(p, on);      // he walks on
        }
        if (step > .05) st.landed = run(p, st);
        tail(p, st, l, k, step);
        while (!st.mine.isEmpty() && st.mine.peek().when() <= st.age) {
            Piece t = st.mine.poll();
            if (t.at().getWorld() == l.getWorld()) fx.fx().draw("leek_tail", t.at(), 1, t.number(), ScytheFx.only(p), t.ticks(), p);
        }
        boolean rush = k > .2 && step > .3;
        if (rush && (st.rush == null || st.rush.gone())) {
            st.rush = fx.follow("leek_rush", () -> flat(p.getLocation()), ScytheFx.only(p), 0, p);
        } else if (!rush && st.rush != null) {
            st.rush.end();
            st.rush = null;
        }
        if (st.rush != null) st.rush.variant(ScytheSkill.rig(k > .7 ? 2 : 1, 0, 0));
        st.step = step;
        st.was = l;
    }

    /** Every second tick a piece of stave from where he is back to where the last one ended. */
    private void tail(Player p, State st, Location l, double k, double step) {
        if (k <= 0 || step < .15) {
            st.tail = null;
            return;
        }
        Location now = l.clone().add(0, .94, 0);
        if (st.tail == null || st.tail.getWorld() != now.getWorld()) {
            st.tail = now;
            return;
        }
        if (st.age % 2 != 0) return;
        double dx = now.getX() - st.tail.getX(), dy = now.getY() - st.tail.getY(), dz = now.getZ() - st.tail.getZ(), flat = Math.hypot(dx, dz);
        double length = Math.sqrt(flat * flat + dy * dy);
        if (length < 6 && length > .2) {
            now.setYaw((float) Math.toDegrees(Math.atan2(-dx, dz)));
            int level = SonicHop.tail(k);
            int number = ScytheSkill.rig(1 + level + 3 * (st.pieces++ % 2), Math.toDegrees(-Math.atan2(dy, flat)), length);
            fx.fx().draw("leek_tail", now, 1, number, ScytheFx.except(p), SonicHop.TAIL_TICKS[level], p);
            st.mine.add(new Piece(now, number, st.age + 4, SonicHop.TAIL_TICKS[level] - 3));   // his eye must be past it first
        }
        st.tail = l.clone().add(0, .94, 0);
    }

    /** leek-show runs him for this long: his real speed (none) has no say. */
    void show(Player p, int ticks) {
        shows.put(p.getUniqueId(), org.bukkit.Bukkit.getCurrentTick() + ticks);
    }

    boolean shown(Player p) {
        Integer until = shows.get(p.getUniqueId());
        if (until == null || org.bukkit.Bukkit.getCurrentTick() < until) return until != null;
        shows.remove(p.getUniqueId());
        return false;
    }

    /** The speed is gone, or he has. */
    void end(Player p) {
        State st = states.remove(p.getUniqueId());
        if (st == null) return;
        if (st.rush != null) st.rush.end();
        LeekClip on = pose.playing(p);
        if (on != null && on.name().startsWith("SONIC_")) pose.stop(p, on);
    }

    void clear() {
        states.values().forEach(st -> {
            if (st.rush != null) st.rush.end();
        });
        states.clear();
    }
}
