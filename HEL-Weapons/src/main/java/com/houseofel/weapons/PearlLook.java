package com.houseofel.weapons;

import com.houseofel.weapons.engine.LeekClip;
import com.houseofel.weapons.engine.ScytheSkill;
import com.houseofel.weapons.engine.SonicHop;
import com.houseofel.weapons.fx.LeekFx;
import com.houseofel.weapons.fx.ScytheFx;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What the Leek Pearl looks like (film 7): the leek flies as a javelin with Quaver on its back and a stave behind it; he
 * lands where it stuck and pulls it out like a carrot. The pearl itself is never shown. Only looks: {@link LeekPearl} throws it.
 */
final class PearlLook implements Listener {
    /** He sees it himself only once it is this far from his eye (blocks), and the lightning beside it only a good way off. */
    private static final double CLEAR = 2.2;
    private static final double TAIL = 6;
    private static final int LEVEL = 1;

    private static final class Flight {
        final Player p;
        final EnderPearl pearl;
        final List<ScytheFx.Drawn> leek = new ArrayList<>();
        final Location from;
        Location was;
        boolean mine, there, slash;
        int age, pieces;

        Flight(Player p, EnderPearl pearl) {
            this.p = p;
            this.pearl = pearl;
            this.from = this.was = pearl.getLocation();
        }
    }

    private final Plugin plugin;
    private final LeekFx fx;
    private final LeekPose pose;
    private final Map<UUID, Flight> flights = new HashMap<>();

    PearlLook(Plugin plugin, LeekFx fx, LeekPose pose) {
        this.plugin = plugin;
        this.fx = fx;
        this.pose = pose;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    /** Out of the stance the leek still is in his hand for so long (the slash), and leaves it this much lower than his eye, blocks. */
    private static final int CUT = 2, LEVELS = 8;
    private static final double LOWER = .55;

    /** He throws it. @return with a slash, out of the Shift stance */
    boolean thrown(Player p, EnderPearl pearl) {
        pearl.setVisibleByDefault(false);
        end(flights.remove(p.getUniqueId()));
        Flight f = new Flight(p, pearl);
        flights.put(p.getUniqueId(), f);
        if (pose.low(p)) {
            f.slash = true;
            pose.play(p, LeekClip.SLASH_THROW);
            Location at = ReturnLook.flat(p.getLocation());
            fx.fx().draw("leek_slash", at, ScytheFx.BODY, 0, ScytheFx.except(p), fx.ticks("leek_slash"), p);
            fx.fx().draw("leek_slash_me", at, ScytheFx.BODY, 0, ScytheFx.only(p), fx.ticks("leek_slash_me"), p);
            return true;
        }
        if (!LeekPose.flat(p)) pose.play(p, LeekClip.PEARL_THROW);
        fx.follow("leek_toss", () -> ReturnLook.flat(p.getLocation()), ScytheFx.except(p), fx.ticks("leek_toss"), p);
        f.leek.add(leek(f, ScytheFx.except(p), pearl.getLocation(), pearl.getVelocity()));
        return false;
    }

    /** Where it is seen: a slashed one comes from his hip and is on the pearl's own way after a few ticks. */
    private static Location seen(Flight f, Location at) {
        return f.slash && f.age < LEVELS ? at.clone().subtract(0, LOWER * (1 - f.age / (double) LEVELS), 0) : at;
    }

    private ScytheFx.Drawn leek(Flight f, java.util.function.Predicate<Player> who, Location at, Vector way) {
        return fx.fx().draw("leek_pearl", turned(at, way), ScytheFx.BODY, number(way), who, 0, f.p);
    }

    private static Location turned(Location l, Vector way) {
        Location t = l.clone();
        t.setYaw((float) Math.toDegrees(Math.atan2(-way.getX(), way.getZ())));
        t.setPitch(0);
        return t;
    }

    private static int number(Vector way) {
        return ScytheSkill.rig(1, Math.toDegrees(-Math.atan2(way.getY(), Math.hypot(way.getX(), way.getZ()))), 0);
    }

    private void tick() {
        for (Flight f : List.copyOf(flights.values())) {
            f.age++;
            if (!f.p.isOnline() || !f.pearl.isValid()) {
                flights.remove(f.p.getUniqueId(), f);
                end(f);
                if (f.there && f.p.isOnline() && !f.p.isDead()) landed(f.p);
                continue;
            }
            Location now = f.pearl.getLocation();
            Vector way = f.pearl.getVelocity();
            if (now.getWorld() != f.was.getWorld()) {               // through a portal: seen again on the other side
                f.leek.forEach(ScytheFx.Drawn::end);
                f.leek.clear();
                f.mine = true;
                f.leek.add(leek(f, ScytheFx.ALL, now, way));
                f.was = now;
                continue;
            }
            if (f.slash && f.age == CUT) f.leek.add(leek(f, ScytheFx.except(f.p), seen(f, now), way));
            if (!f.mine && now.distanceSquared(f.from) > CLEAR * CLEAR) {
                f.mine = true;
                f.leek.add(leek(f, ScytheFx.only(f.p), seen(f, now), way));
            }
            for (ScytheFx.Drawn d : f.leek) {
                d.move(turned(seen(f, now), way));
                d.variant(number(way));
            }
            if (f.age % 2 == 0) tail(f, now);
        }
    }

    /** A piece of stave from here back to where it was two ticks ago. */
    private void tail(Flight f, Location now) {
        Vector d = now.toVector().subtract(f.was.toVector());
        double length = d.length();
        if (length > .2 && length < 12) {
            int number = ScytheSkill.rig(1 + LEVEL + 3 * (f.pieces++ % 2), Math.toDegrees(-Math.atan2(d.getY(), Math.hypot(d.getX(), d.getZ()))), length);
            boolean first = f.was.distanceSquared(f.from) < TAIL * TAIL;
            fx.fx().draw("leek_tail", turned(now, d), 1, number, first ? ScytheFx.except(f.p) : ScytheFx.ALL, SonicHop.TAIL_TICKS[LEVEL], f.p);
        }
        f.was = now;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (event.getCause() != PlayerTeleportEvent.TeleportCause.ENDER_PEARL) return;
        Flight f = flights.get(event.getPlayer().getUniqueId());
        if (f != null && f.pearl.getWorld() == event.getTo().getWorld() && f.pearl.getLocation().distanceSquared(event.getTo()) < 25) f.there = true;
    }

    /** He is where it stuck. */
    void landed(Player p) {
        Location at = ReturnLook.flat(p.getLocation());
        fx.follow("leek_landed", () -> at, ScytheFx.except(p), fx.ticks("leek_landed"), p);
        fx.follow("leek_landed_me", () -> at, ScytheFx.only(p), fx.ticks("leek_landed_me"), p);
        LeekClip on = pose.playing(p);
        if (on != null && !on.thrown()) return;       // he is at something else already
        if (LeekPose.flat(p)) pose.stop(p, null);
        else if (pose.on(p)) pose.play(p, LeekClip.PEARL_LAND);
    }

    /** Nothing flies any more; wherever it went, the leek is in his hand again. */
    private void end(Flight f) {
        if (f == null) return;
        f.leek.forEach(ScytheFx.Drawn::end);
        LeekClip on = pose.playing(f.p);
        if (!f.there && on != null && on.thrown()) pose.stop(f.p, on);
    }

    int count() {
        return flights.size();
    }

    void clear() {
        for (Flight f : List.copyOf(flights.values())) {
            f.there = false;
            end(f);
        }
        flights.clear();
    }
}
