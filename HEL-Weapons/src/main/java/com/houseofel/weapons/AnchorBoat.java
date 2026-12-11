package com.houseofel.weapons;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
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
 * The seat is an invisible, invulnerable armor stand under him; the anchor is drawn on it (both platforms).
 */
public final class AnchorBoat implements Listener {
    static final String TAG = "hel_anchor_boat";

    private final boolean enabled;
    private final double speed;
    private final HadalKnell hadal;
    private final Map<UUID, ArmorStand> seats = new HashMap<>();
    private final Map<UUID, Boolean> floating = new HashMap<>();

    public AnchorBoat(Plugin plugin, boolean enabled, double speed, HadalKnell hadal) {
        this.enabled = enabled;
        this.speed = speed;
        this.hadal = hadal;
        hadal.flightHooks.add((p, a) -> floatOn(a));
        hadal.throwHooks.add((p, a) -> floating.remove(a.owner));
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
        Bukkit.getWorlds().forEach(w -> w.getEntitiesByClass(ArmorStand.class).forEach(s -> {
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
            ArmorStand seat = seats.get(p.getUniqueId());
            if (seat != null) {
                if (a == null || a.state != HadalKnell.State.LYING || !seat.getPassengers().contains(p)) {
                    dismount(p);
                    continue;
                }
                ride(p, seat, a);
                continue;
            }
            if (!enabled || a == null || a.state != HadalKnell.State.LYING || !floating.getOrDefault(p.getUniqueId(), false)) continue;
            Location feet = p.getLocation();
            double dx = feet.getX() - a.pos.getX(), dz = feet.getZ() - a.pos.getZ(), dy = feet.getY() - a.pos.getY();
            if (dx * dx + dz * dz <= 1.2 && dy > -0.3 && dy < 1.6 && p.getVelocity().getY() < 0 && !p.isSneaking()) mount(p, a);
        }
    }

    private void mount(Player p, HadalKnell.Anchor a) {
        Location at = a.pos.toLocation(a.world).subtract(0, 0.9, 0);
        ArmorStand seat = a.world.spawn(at, ArmorStand.class, s -> {
            s.setInvisible(true);
            s.setInvulnerable(true);
            s.setGravity(false);
            s.setSmall(true);
            s.setPersistent(false);
            s.addScoreboardTag(TAG);
        });
        seat.addPassenger(p);
        seats.put(p.getUniqueId(), seat);
        p.sendActionBar(net.kyori.adventure.text.Component.text("Anchor Boat - W / S to sail, sneak to get off",
                net.kyori.adventure.text.format.TextColor.color(0x4696DC)));
        p.getWorld().playSound(at, "entity.boat.paddle_water", 1f, 1f);
    }

    private void ride(Player p, ArmorStand seat, HadalKnell.Anchor a) {
        var input = p.getCurrentInput();
        double fwd = (input.isForward() ? 1 : 0) - (input.isBackward() ? 1 : 0);
        if (fwd == 0) return;
        Vector dir = p.getLocation().getDirection().setY(0);
        if (dir.lengthSquared() < 1e-4) return;
        Location next = seat.getLocation().add(dir.normalize().multiply(speed * fwd));
        Block water = next.clone().add(0, 0.9 - 1.05, 0).getBlock();   // the block the anchor floats on
        if (water.getType() != Material.WATER || next.clone().add(0, 1.9, 0).getBlock().getType().isSolid()) return;
        next.setYaw(p.getLocation().getYaw());
        seat.teleport(next, io.papermc.paper.entity.TeleportFlag.EntityState.RETAIN_PASSENGERS);
        a.pos = next.toVector().add(new Vector(0, 0.9, 0));
        if (p.getTicksLived() % 8 == 0) p.getWorld().playSound(next, "entity.boat.paddle_water", 0.4f, 1.1f);
    }

    private void dismount(Player p) {
        ArmorStand seat = seats.remove(p.getUniqueId());
        if (seat != null) {
            seat.eject();
            seat.remove();
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        dismount(event.getPlayer());
    }

    public void clear() {
        seats.values().forEach(s -> {
            s.eject();
            s.remove();
        });
        seats.clear();
    }
}
