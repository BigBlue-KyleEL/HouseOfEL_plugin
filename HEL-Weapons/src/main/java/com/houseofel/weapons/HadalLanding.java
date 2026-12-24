package com.houseofel.weapons;

import com.houseofel.weapons.engine.HadalRules;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

/**
 * The end of a great throw that lifted him off the ground (Kyle 2026-12-24: he landed inside his own anchor): over the
 * last ten ticks or so he is led to a free spot {@link #BESIDE} blocks to the left of it, seen the way he flies; to the
 * right when the left is blocked. Neither free = no landing, and the tow ends as it always did.
 * <p>
 * The whole curve is checked against blocks before it starts and is flown by velocity, never by teleport.
 */
final class HadalLanding {
    static final double BESIDE = 1.5;
    /** A tow counts as flown once his feet were this far above the ground for {@link #LIFTED_TICKS} ticks. */
    static final double LIFTED = 2;
    static final int LIFTED_TICKS = 6;
    /** Self-test only: who lands the way it was before (to compare). */
    static final java.util.Set<java.util.UUID> BEFORE = new java.util.HashSet<>();

    /** From, speed at the start, to: feet positions; {@code lift} arches the middle of the curve over an edge. */
    private final Vector from, speed, to;
    private final double lift;
    final int ticks;
    final boolean left;
    int t;

    private HadalLanding(Vector from, Vector speed, Vector to, double lift, int ticks, boolean left) {
        this.from = from;
        this.speed = speed;
        this.to = to;
        this.lift = lift;
        this.ticks = ticks;
        this.left = left;
    }

    /** Where his feet should be after {@code tick} ticks. */
    private Vector at(double tick) {
        double k = Math.max(0, Math.min(1, tick / ticks));
        return new Vector(HadalRules.glide(from.getX(), speed.getX() * ticks, to.getX(), k),
                HadalRules.glide(from.getY(), speed.getY() * ticks, to.getY(), k) + lift * 4 * k * (1 - k),
                HadalRules.glide(from.getZ(), speed.getZ() * ticks, to.getZ(), k));
    }

    Vector spot() {
        return to.clone();
    }

    /** Is he close enough to begin? {@code speed} in blocks a tick. */
    static boolean near(double left, double speed) {
        return left < 1.5 + Math.min(1.6, speed) * 4.5;
    }

    /**
     * The next tick's velocity, or null when he is there. His real position comes back a ping late, so it is compared
     * with where the curve had him then, and only a part of the difference is made up each tick.
     */
    Vector next(Player p) {
        if (t >= ticks) return null;
        Vector v = at(t + 1).subtract(at(t));
        int late = Math.min(6, 1 + (int) Math.ceil(p.getPing() / 50.0));
        if (t >= late) {
            Vector off = at(t - late + 1).subtract(p.getLocation().toVector());
            if (off.lengthSquared() < 9) v.add(off.multiply(0.25));
        }
        t++;
        return v;
    }

    /** @return the way to a free spot beside the anchor at {@code anchor}, or null */
    static HadalLanding plan(Player p, Vector anchor, Vector flight, Vector speed) {
        if (BEFORE.contains(p.getUniqueId())) return null;
        Vector ahead = flight.clone().setY(0);
        if (ahead.lengthSquared() < 0.01) ahead = anchor.clone().subtract(p.getLocation().toVector()).setY(0);   // thrown straight up or down
        if (ahead.lengthSquared() < 1e-4) return null;
        ahead.normalize();
        Vector leftward = new Vector(ahead.getZ(), 0, -ahead.getX()), feet = p.getLocation().toVector();
        double run = speed.length();
        boolean grounded = ground(p.getWorld(), anchor.clone().add(new Vector(0, 0.6, 0)), 3) != null;
        for (int side = 1; side >= -1; side -= 2) {
            for (double back = 0; back <= 0.9; back += 0.45) {   // it bit into a wall: a little out from it
                Vector at = anchor.clone().add(leftward.clone().multiply(side * BESIDE)).subtract(ahead.clone().multiply(back));
                Vector spot = stand(p, at, grounded);
                if (spot == null) continue;
                int n = (int) Math.max(7, Math.min(13, Math.round(spot.distance(feet) * 2 / Math.max(0.5, run))));
                for (double lift = 0; lift <= 1.5; lift += 0.5) {
                    HadalLanding l = new HadalLanding(feet, speed.clone(), spot, lift, n, side > 0);
                    if (l.clear(p)) return l;
                }
            }
        }
        return null;
    }

    /** Where he can stand near {@code at}; in the air beside an anchor that hangs high in a wall. Null = no room or not safe. */
    private static Vector stand(Player p, Vector at, boolean grounded) {
        World w = p.getWorld();
        Vector spot = null;
        for (double up = 0.6; up <= 1.7 && spot == null; up += 1) {   // level or a step down, else a step up
            Vector top = at.clone().add(new Vector(0, up, 0));
            if (!top.toLocation(w).getBlock().isPassable()) continue;
            Double y = ground(w, top, up + 1.8);
            if (y != null) spot = at.clone().setY(y + 0.02);
        }
        if (spot == null) {
            if (grounded) return null;                       // beside it is a drop: not there
            spot = at.clone().add(new Vector(0, -1, 0));
        }
        return room(p, spot) && safeBelow(w, spot) ? spot : null;
    }

    private static Double ground(World w, Vector from, double depth) {
        var hit = w.rayTraceBlocks(from.toLocation(w), new Vector(0, -1, 0), depth, FluidCollisionMode.NEVER, true);
        return hit == null ? null : hit.getHitPosition().getY();
    }

    private static BoundingBox body(Player p, Vector feet) {
        double half = p.getWidth() / 2 - 0.02;
        return new BoundingBox(feet.getX() - half, feet.getY() + 0.01, feet.getZ() - half, feet.getX() + half, feet.getY() + 1.78, feet.getZ() + half);
    }

    /** Nothing solid and nothing that burns where he would be. */
    private static boolean room(Player p, Vector feet) {
        BoundingBox b = body(p, feet);
        if (p.wouldCollideUsing(b)) return false;
        World w = p.getWorld();
        for (int x = (int) Math.floor(b.getMinX()); x <= Math.floor(b.getMaxX()); x++) {
            for (int y = (int) Math.floor(b.getMinY()); y <= Math.floor(b.getMaxY()); y++) {
                for (int z = (int) Math.floor(b.getMinZ()); z <= Math.floor(b.getMaxZ()); z++) if (burns(w.getBlockAt(x, y, z).getType())) return false;
            }
        }
        return true;
    }

    private static boolean burns(Material m) {
        return m == Material.LAVA || m == Material.FIRE || m == Material.SOUL_FIRE;
    }

    /** What he would stand on, or fall to, is not lava or a fire, and not the void. */
    private static boolean safeBelow(World w, Vector feet) {
        Block b = new Location(w, feet.getX(), feet.getY() + 0.1, feet.getZ()).getBlock();
        for (int i = 0; i < 100 && b.getY() > w.getMinHeight(); i++, b = b.getRelative(0, -1, 0)) {
            Material m = b.getType();
            if (burns(m) || m == Material.MAGMA_BLOCK || m == Material.CAMPFIRE || m == Material.SOUL_CAMPFIRE) return false;
            if (m == Material.WATER || !b.isPassable()) return true;
        }
        return false;
    }

    /** His body fits everywhere along the curve, sampled four times a tick. */
    private boolean clear(Player p) {
        for (int i = 1; i <= ticks * 4; i++) if (!room(p, at(i / 4.0))) return false;
        return true;
    }
}
