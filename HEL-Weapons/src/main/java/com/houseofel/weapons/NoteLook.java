package com.houseofel.weapons;

import com.houseofel.weapons.engine.LeekClip;
import com.houseofel.weapons.engine.ScytheSkill;
import com.houseofel.weapons.fx.LeekFx;
import com.houseofel.weapons.fx.ScytheFx;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What Note Bullets look like (film 3): a tap is a conductor's flick, holding is a solo with the stage lit up round him,
 * firing down is the leek rocket, with the leaves as a parasol for the way back, firing at a wall throws him back on his
 * heels. Only looks: {@link NoteBullets} tells it about every shot. When another skill's clip starts, or the leek leaves
 * his hand, everything of it goes.
 */
public final class NoteLook {
    private enum Mode {NONE, SOLO, JET, OUT, FALL, LAND, PUSH}

    /** Ticks without a shot after which he has stopped firing (he fires every third). */
    private static final int QUIET = 5;
    private static final int KINDS = 5;

    private static final class State {
        Mode mode = Mode.NONE;
        int since, last, shots, still, chordAt = -1, behind = -100;
        boolean backhand, pushed, landed, tapped;
        Location was;
        final Skid skid = new Skid();
        double fall;
        final List<ScytheFx.Drawn> stage = new ArrayList<>();
        boolean bars;
        int pulseAt = -1, barsAt = -1, sparksAt = -1;
    }

    /** The two lines his heels leave, half a block at a time. */
    static final class Skid {
        private Location last;

        void reset() {
            last = null;
        }

        void step(LeekFx fx, Player p, Location l) {
            if (last == null || last.getWorld() != l.getWorld() || last.distanceSquared(l) >= 9) last = l;
            if (last.distanceSquared(l) < .25) return;
            Location m = l.clone();
            m.setX((l.getX() + last.getX()) / 2);
            m.setZ((l.getZ() + last.getZ()) / 2);
            m.setYaw((float) Math.toDegrees(Math.atan2(last.getX() - l.getX(), l.getZ() - last.getZ())));
            fx.at("leek_skid", m, 1, p);
            last = l;
        }
    }

    private final LeekFx fx;
    private final LeekPose pose;
    private final Map<UUID, State> states = new HashMap<>();
    private int now;

    NoteLook(Plugin plugin, LeekFx fx, LeekPose pose) {
        this.fx = fx;
        this.pose = pose;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    private static boolean ours(LeekClip c) {
        return c != null && c.name().startsWith("NOTE_");
    }

    /**
     * He has fired. {@code held}: he keeps firing; {@code jet}: it lifted him; {@code wall}: it threw him back.
     *
     * @return the note on its way: end it where it hits
     */
    List<ScytheFx.Drawn> shot(Player p, Location from, boolean held, boolean jet, boolean wall) {
        State st = states.computeIfAbsent(p.getUniqueId(), k -> new State());
        st.last = now;
        int kind = st.shots++ % KINDS;
        LeekClip on = pose.playing(p);
        if (on == null || ours(on)) {                             // a mode switch goes on; the notes fly anyway
            if (jet) {
                if (st.mode != Mode.JET) {
                    quiet(st, p);
                    enter(st, p, Mode.JET, LeekClip.NOTE_JET_IN);
                    if (p.isOnGround()) fx.at("leek_lift", p.getLocation(), 1, p);
                }
            } else if (held) {
                if (wall && !st.pushed && st.mode != Mode.PUSH) {
                    quiet(st, p);
                    enter(st, p, Mode.PUSH, LeekClip.NOTE_PUSH);
                    st.pushed = true;
                    st.skid.reset();
                    others(p, "leek_dig", true);
                } else if (st.mode != Mode.SOLO && st.mode != Mode.PUSH) {
                    enter(st, p, Mode.SOLO, LeekClip.NOTE_SOLO_IN);
                    st.barsAt = st.pulseAt = -1;
                    st.bars = false;
                }
                if (!wall) st.pushed = false;
            } else {
                quiet(st, p);
                st.mode = Mode.NONE;
                pose.play(p, st.backhand ? LeekClip.NOTE_TAP_B : LeekClip.NOTE_TAP_A);
                others(p, st.backhand ? "leek_tap_b" : "leek_tap_a", true);
                st.backhand = !st.backhand;
            }
        }
        Location at = from.clone();
        at.setYaw(p.getLocation().getYaw());
        double pitch = p.getLocation().getPitch();
        int where = jet ? 2 : 0;
        return List.of(fx.fx().draw("leek_note", at, 1, ScytheSkill.rig(1 + kind + 10 * where, pitch, 0), ScytheFx.except(p), 20, p),
                fx.fx().draw("leek_note", at, 1, ScytheSkill.rig(1 + kind + 10 * (where + 1), pitch, 0), ScytheFx.only(p), 20, p));
    }

    /** Ticks after a shot behind him in which he still holds the aimed pose: the next one only kicks. */
    private static final int AIMED = 8;

    /** He has fired behind him, out of the stance, along {@code dir}. @return the note on its way */
    List<ScytheFx.Drawn> behind(Player p, Location from, Vector dir, boolean ground) {
        State st = states.computeIfAbsent(p.getUniqueId(), k -> new State());
        int since = now - st.behind, kind = st.shots++ % KINDS;
        st.last = st.behind = now;
        LeekClip on = pose.playing(p);
        if (on == null || ours(on) || on.name().startsWith("BACK_")) {
            quiet(st, p);
            st.mode = Mode.NONE;
            if (LeekPose.free(p)) {
                boolean again = since <= AIMED && on != null && on.name().startsWith("BACK_");
                st.backhand = again && !st.backhand;
                pose.play(p, !again ? LeekClip.BACK_SHOT : st.backhand ? LeekClip.BACK_NEXT_A : LeekClip.BACK_NEXT_B);
            } else {
                pose.stop(p, null);
            }
        }
        if (ground) fx.at("leek_kick", ReturnLook.flat(p.getLocation()), 1, p);
        Location at = from.clone();
        at.setYaw(p.getLocation().getYaw() + 180);
        at.setPitch(0);
        return List.of(fx.fx().draw("leek_note", at, 1, ScytheSkill.rig(1 + kind + 10 * BEHIND, Math.toDegrees(-Math.asin(Math.clamp(dir.getY(), -1, 1))), 0), ScytheFx.ALL, 20, p));
    }

    /** Where such a note is born (fx_note.py, BORN). */
    private static final int BEHIND = 4;

    /** A note has ended at something. */
    void hit(Player p, World w, Vector at, Vector dir, RayTraceResult hit) {
        Location l = at.clone().subtract(dir.clone().multiply(.19)).toLocation(w, (float) (Math.random() * 360 - 180), 0);
        boolean floor = hit.getHitBlock() != null && hit.getHitBlockFace() == org.bukkit.block.BlockFace.UP;
        fx.at(floor ? "leek_pop_g" : "leek_pop", l, 1, p);
        State st = states.get(p.getUniqueId());
        if (st != null && st.mode == Mode.PUSH && !floor && hit.getHitBlock() != null) fx.at("leek_crush", l, 1, p);
    }

    private void enter(State st, Player p, Mode mode, LeekClip clip) {
        st.mode = mode;
        st.since = now;
        st.landed = false;
        if (clip != null) pose.play(p, clip);
    }

    private void others(Player p, String name, boolean turns) {
        float yaw = p.getLocation().getYaw();
        fx.follow(name, () -> {
            Location l = p.getLocation();
            if (!turns) l.setYaw(yaw);
            l.setPitch(0);
            return l;
        }, ScytheFx.except(p), fx.ticks(name), p);
    }

    /** One that goes along with him until it is ended. */
    private ScytheFx.Drawn stage(State st, Player p, String name) {
        float yaw = p.getLocation().getYaw();
        ScytheFx.Drawn d = fx.follow(name, () -> {
            Location l = p.getLocation();
            l.setYaw(yaw);
            l.setPitch(0);
            return l;
        }, ScytheFx.except(p), fx.ticks(name), p);
        st.stage.removeIf(ScytheFx.Drawn::gone);
        st.stage.add(d);
        return d;
    }

    /** The stage goes dark. */
    private void quiet(State st, Player p) {
        boolean lit = st.bars && st.stage.stream().anyMatch(d -> !d.gone());
        st.stage.forEach(ScytheFx.Drawn::end);
        st.stage.clear();
        st.bars = false;
        st.barsAt = st.pulseAt = st.sparksAt = -1;
        if (lit && p != null) others(p, "leek_bars_off", false);
    }

    private void tick() {
        now++;
        for (Iterator<Map.Entry<UUID, State>> it = states.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, State> e = it.next();
            State st = e.getValue();
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null || !pose.on(p) || st.mode != Mode.NONE && !ours(pose.playing(p))) {   // away, or another skill has begun
                quiet(st, null);
                if (p == null || !pose.on(p)) it.remove();
                else st.mode = Mode.NONE;
                continue;
            }
            Location l = p.getLocation();
            double moved = 0;
            st.fall = 0;
            if (st.was != null && st.was.getWorld() == l.getWorld()) {
                moved = Math.hypot(l.getX() - st.was.getX(), l.getZ() - st.was.getZ());
                st.fall = st.was.getY() - l.getY();
            }
            st.was = l;
            st.still = moved > .03 || !p.isOnGround() ? 0 : st.still + 1;
            if (st.chordAt == now) others(p, "leek_chord", false);
            int t = now - st.since;
            boolean firing = now - st.last < QUIET;
            switch (st.mode) {
                case SOLO -> solo(st, p, t, firing);
                case JET -> {
                    if (t == LeekClip.NOTE_JET_IN.ticks) pose.play(p, LeekClip.NOTE_JET);
                    if (!firing) enter(st, p, p.isOnGround() ? Mode.LAND : Mode.OUT, p.isOnGround() ? LeekClip.NOTE_JET_LAND : LeekClip.NOTE_JET_OUT);
                }
                case OUT, FALL -> {
                    if (LeekPose.flat(p) || p.isInsideVehicle() || p.isInWater() || p.isClimbing() || p.isFlying()) {
                        quiet(st, p);
                        pose.stop(p, null);
                        st.mode = Mode.NONE;
                    } else if (p.isOnGround() || nearGround(p, st.fall)) {
                        quiet(st, p);
                        enter(st, p, Mode.LAND, LeekClip.NOTE_JET_LAND);
                    } else if (st.mode == Mode.OUT && t >= 11) {
                        enter(st, p, Mode.FALL, LeekClip.NOTE_JET_FALL);
                        stage(st, p, "leek_parasol");
                    } else if (st.mode == Mode.FALL && t % 39 == 0) {
                        stage(st, p, "leek_parasol");
                    }
                }
                case LAND -> {
                    if (p.isOnGround() && !st.landed) {
                        st.landed = true;
                        fx.at("leek_land", l, 1, p);
                    }
                    if (t >= LeekClip.NOTE_JET_LAND.ticks) st.mode = Mode.NONE;
                }
                case PUSH -> {
                    if (p.isOnGround() && t < 20) {                // two lines where his heels have been
                        st.skid.step(fx, p, l);
                    }
                    if (t >= LeekClip.NOTE_PUSH.ticks) st.mode = Mode.NONE;    // still firing: the next shot begins the solo
                }
                default -> {
                    if (now - st.last > 60) it.remove();
                }
            }
        }
    }

    private void solo(State st, Player p, int t, boolean firing) {
        if (!firing) {
            quiet(st, p);
            pose.play(p, LeekClip.NOTE_SOLO_OUT);
            st.chordAt = now + 4;
            st.mode = Mode.NONE;
            return;
        }
        if (t == LeekClip.NOTE_SOLO_IN.ticks) pose.play(p, LeekClip.NOTE_SOLO);
        if (st.pulseAt < 0 || now - st.pulseAt >= 39) {
            stage(st, p, "leek_pulse");
            st.pulseAt = now;
        }
        if (st.still < 6) {                                       // the stage stands where he stands; walking he has only the rings
            if (st.bars && st.still == 0) {
                st.stage.stream().filter(d -> d.name().startsWith("leek_bars")).forEach(ScytheFx.Drawn::end);
                others(p, "leek_bars_off", false);
                st.bars = false;
            }
        } else if (!st.bars) {
            stage(st, p, "leek_bars_in");
            st.bars = true;
            st.barsAt = now;
        } else if (now - st.barsAt >= 39) {
            stage(st, p, "leek_bars");
            st.barsAt = now;
        }
    }

    /** He is on the ground in three ticks: time to put his feet down. */
    private static boolean nearGround(Player p, double fall) {
        if (fall <= 0) return false;
        double reach = 0, v = fall;
        for (int i = 0; i < 3; i++) reach += v = (v + .08) * .98;
        RayTraceResult r = p.getWorld().rayTraceBlocks(p.getLocation().add(0, .1, 0), new Vector(0, -1, 0), reach + .1, FluidCollisionMode.NEVER, true);
        return r != null;
    }

    /** He keeps the button down: a shot every third tick. */
    boolean holding(Player p) {
        State st = states.get(p.getUniqueId());
        return st != null && now - st.last < 4;
    }

    void clear() {
        states.values().forEach(st -> quiet(st, null));
        states.clear();
    }
}
