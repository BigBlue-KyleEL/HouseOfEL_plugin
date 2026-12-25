package com.houseofel.weapons;

import com.houseofel.weapons.fx.AnchorFx;
import com.houseofel.weapons.fx.WeaponFxEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Hadal Knell hidden feature: <b>Anchor Boat</b> (Kyle's idea, 2026-10-13): throw the anchor into water and it floats;
 * jump onto it and ride it like a boat: steered by the server from his movement keys (W / S forward and back, facing
 * where he looks), staying on the water surface. Sneak to get off (it keeps floating); pulling it ends the ride.
 * The seat is an empty text display under him: clients glide a display from one tick's place to the next, which an armor stand
 * didn't (Kyle 2026-12-19: "it stutters"), and Bedrock knows no item displays: until 2026-12-24 nobody sat on anything there. For
 * Bedrock it is the entity of Narashi's ride bubble, drawn as nothing (variant 1). The anchor is drawn on it (both platforms), its crown where he looks.
 */
public final class AnchorBoat implements Listener {
    static final String TAG = "hel_anchor_boat";

    private final boolean enabled;
    private final double speed;
    private final HadalKnell hadal;
    private final Map<UUID, TextDisplay> seats = new HashMap<>();
    private final Map<UUID, Boolean> floating = new HashMap<>();
    /** How fast he goes now (blocks a tick, + = where he looks): it gathers way and runs out. */
    private final Map<UUID, Double> way = new HashMap<>();
    /** Got off and still right beside it: no getting back on until he has been 2 blocks away (it took him straight back). */
    private final java.util.Set<UUID> left = new java.util.HashSet<>();
    private static final int GLIDE = 3;
    /** How he sits (Kyle 2026-12-24, film "Anchor Boat ride V2"). */
    private final Map<UUID, Sitting> sitting = new HashMap<>();
    /** Blocks a tick at which he starts to lean into it, and below which he sits back. */
    static final double SAILS = 0.05, RESTS = 0.025;

    /** Lands, then rests, sails or looks back over his shoulder, as the boat really goes. */
    static final class Sitting {
        private static final int LAND = HadalMoves.get("boat_land").ticks(), SURE = 3;
        private int ticks, other;
        private String now = "boat_rest";

        /** @param way blocks a tick, + = ahead. @return his clip for this tick. */
        String next(double way) {
            boolean moves = Math.abs(way) > (now.equals("boat_rest") ? SAILS : RESTS);
            String want = !moves ? "boat_rest" : way > 0 ? "boat_sail" : "boat_back";
            other = want.equals(now) ? 0 : other + 1;
            if (other >= SURE) {                             // not for a moment at the shore or while it turns round
                now = want;
                other = 0;
            }
            return ticks++ < LAND ? "boat_land" : now;
        }
    }

    public AnchorBoat(Plugin plugin, boolean enabled, double speed, HadalKnell hadal) {
        this.enabled = enabled;
        this.speed = speed;
        this.hadal = hadal;
        hadal.flightHooks.add((p, a) -> floatOn(a));
        hadal.throwHooks.add((p, a) -> {
            floating.remove(a.owner);
            left.remove(a.owner);
        });
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
        Bukkit.getWorlds().forEach(w -> w.getEntitiesByClass(TextDisplay.class).forEach(s -> {
            if (s.getScoreboardTags().contains(TAG)) s.remove();   // a seat left by a crash
        }));
    }

    /** A thrown anchor coming down into water floats on its surface. @return true when it started floating. */
    boolean floatOn(HadalKnell.Anchor a) {
        if (!enabled || a.returning || a.vel.getY() >= 0) return false;
        Block next = a.pos.clone().add(a.vel).toLocation(a.world).getBlock();
        if (next.getType() != Material.WATER) return false;
        Block top = next;
        while (top.getRelative(0, 1, 0).getType() == Material.WATER) top = top.getRelative(0, 1, 0);
        a.pos = top.getLocation().add(0.5, 1.05, 0.5).toVector();
        a.vel = new Vector();
        a.state = HadalKnell.State.LYING;
        floating.put(a.owner, true);
        a.world.playSound(a.pos.toLocation(a.world), "entity.boat.paddle_water", 1f, 0.6f);
        return true;
    }

    private void tick() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            HadalKnell.Anchor a = hadal.anchors.get(p.getUniqueId());
            TextDisplay seat = seats.get(p.getUniqueId());
            if (seat != null) {
                if (a == null || a.state != HadalKnell.State.LYING || !seat.getPassengers().contains(p)) {
                    dismount(p);
                    continue;
                }
                ride(p, seat, a);
                hadal.clips.keep(p, sitting.computeIfAbsent(p.getUniqueId(), k -> new Sitting()).next(way.getOrDefault(p.getUniqueId(), 0.0)),
                        HadalMoves.yaw(a.face), 0);
                continue;
            }
            if (!enabled || a == null || a.state != HadalKnell.State.LYING || !floating.getOrDefault(p.getUniqueId(), false)) continue;
            Location feet = p.getLocation();
            double dx = feet.getX() - a.pos.getX(), dz = feet.getZ() - a.pos.getZ(), dy = feet.getY() - a.pos.getY();
            if (left.contains(p.getUniqueId())) {
                if (dx * dx + dz * dz > 4) left.remove(p.getUniqueId());
                continue;
            }
            if (dx * dx + dz * dz <= 9 && dy > -0.5 && HadalRide.under(p) > 0.3 && !p.isSneaking() && hadal.clips.idle(p, "boat_jump")) {
                hadal.clips.keep(p, "boat_jump");            // he jumps for it
            }
            if (dx * dx + dz * dz <= 1.2 && dy > -0.3 && dy < 1.6 && p.getVelocity().getY() < 0 && !p.isSneaking()) mount(p, a);
        }
    }

    private void mount(Player p, HadalKnell.Anchor a) {
        Location at = a.pos.toLocation(a.world).add(0, SEAT, 0);
        TextDisplay seat = a.world.spawn(at, TextDisplay.class, s -> {
            s.setText("");
            s.setBackgroundColor(org.bukkit.Color.fromARGB(0, 0, 0, 0));
            s.setTeleportDuration(GLIDE);
            s.setPersistent(false);
            s.addScoreboardTag(TAG);
            WeaponFxEvent.fire(Map.of("type", "carrier", "uuid", s.getUniqueId(), "entity", "hel_weapons:ride_bubble", "scale", 1.0, "variant", 1));
        });
        seat.addPassenger(p);
        seats.put(p.getUniqueId(), seat);
        p.sendActionBar(net.kyori.adventure.text.Component.text("Anchor Boat - W / S to sail, sneak to get off",
                net.kyori.adventure.text.format.TextColor.color(0x4696DC)));
        p.getWorld().playSound(at, "entity.boat.paddle_water", 1f, 1f);
    }

    /** The seat over the anchor: he sits on it, not in it. */
    private static final double SEAT = 0.1;

    private void ride(Player p, TextDisplay seat, HadalKnell.Anchor a) {
        // where the anchor was drawn this tick (HadalKnell ticks first): moved ahead of it, he sat a quarter block in front at full speed
        Location sits = a.pos.toLocation(a.world).add(0, SEAT, 0);
        if (seat.getLocation().distanceSquared(sits) > 1e-8 && !(hadal.platforms.isBedrock(p) && slide(seat, sits)))
            seat.teleport(sits, io.papermc.paper.entity.TeleportFlag.EntityState.RETAIN_PASSENGERS);
        Vector dir = p.getLocation().getDirection().setY(0);
        if (dir.lengthSquared() < 1e-4) return;
        dir.normalize();
        a.face = dir.clone();   // the crown points where he looks, sailing or not
        if (a.drawn != null) a.drawn.glide(GLIDE);
        var input = p.getCurrentInput();
        double want = speed * ((input.isForward() ? 1 : 0) - (input.isBackward() ? 0.6 : 0)), now = way.getOrDefault(p.getUniqueId(), 0.0);
        now += (want - now) * 0.18;
        if (Math.abs(now) < 0.005) {
            way.remove(p.getUniqueId());
            return;
        }
        Vector next = a.pos.clone().add(dir.multiply(now));
        Block water = next.toLocation(a.world).subtract(0, 1.05, 0).getBlock();   // the block the anchor floats on
        if (water.getType() != Material.WATER || next.toLocation(a.world).add(0, 1, 0).getBlock().getType().isSolid()) {
            way.remove(p.getUniqueId());
            return;
        }
        way.put(p.getUniqueId(), now);
        a.pos = next;
        if (p.getTicksLived() % 8 == 0) p.getWorld().playSound(seat.getLocation(), "entity.boat.paddle_water", 0.4f, 1.1f);
    }

    /**
     * Moves the seat like anything that moves by itself. A teleport tells its rider the new place at once and again with the next
     * update; Geyser adds the two up, and on his own screen a Bedrock rider sat a step (0.25 blocks at full speed) before the anchor.
     */
    private static boolean slide(TextDisplay seat, Location to) {
        try {
            Object e = seat.getClass().getMethod("getHandle").invoke(seat);
            e.getClass().getMethod("setPos", double.class, double.class, double.class).invoke(e, to.getX(), to.getY(), to.getZ());
            return true;
        } catch (ReflectiveOperationException | RuntimeException x) {
            return false;                                    // another server version: the teleport does it
        }
    }

    private void dismount(Player p) {
        TextDisplay seat = seats.remove(p.getUniqueId());
        if (seat == null) return;
        way.remove(p.getUniqueId());
        sitting.remove(p.getUniqueId());
        left.add(p.getUniqueId());
        seat.eject();
        AnchorFx.endCarrier(seat);
        HadalKnell.Anchor a = hadal.anchors.get(p.getUniqueId());
        if (a != null && a.drawn != null) a.drawn.glide(1);
    }

    /** A Bedrock client asks to leave its seat (it stands beside it on its own screen already). */
    void leave(UUID id) {
        Player p = Bukkit.getPlayer(id);
        if (p != null) dismount(p);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        dismount(event.getPlayer());
        left.remove(event.getPlayer().getUniqueId());
    }

    public void clear() {
        seats.values().forEach(s -> {
            s.eject();
            AnchorFx.endCarrier(s);
        });
        seats.clear();
        sitting.clear();
    }
}
