package com.houseofel.weapons;

import org.bukkit.FluidCollisionMode;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/**
 * The great throw drags him along: which body clip fits, tick by tick. Along the ground he tumbles, then skis on his boots;
 * pulled up he is torn off his feet, flies, hangs weightless over the top, dives, and braces for the ground.
 */
final class HadalRide {
    /** The way up and the way down the flying loops were made for, degrees; for others the whole man is tilted. */
    private static final double UP = 24, DOWN = -58;
    /** Blocks a tick: clearly rising / falling. */
    private static final double FAST = 0.35;

    String clip;
    private int since, air;
    private boolean crested, rose;
    private double way = Double.NaN;

    void clear() {
        clip = null;
        since = air = 0;
        crested = rose = false;
        way = Double.NaN;
    }

    /** He was off the ground when last asked. */
    boolean flew() {
        return clip != null && !clip.equals("tow_tumble") && !clip.equals("tow_ski");
    }

    /**
     * @param pull where the chain pulls him (unit vector), {@code vy} how fast he rises, {@code ground} blocks of air under him
     */
    String next(double elevation, double vy, double ground) {
        String was = clip;
        since++;
        air = ground > 1 ? air + 1 : 0;
        rose |= vy >= FAST && ground > 2;
        if (was == null) clip = elevation > 5 ? "tow_liftoff" : "tow_tumble";
        else if (air == 0 && vy <= 0.05 && (!was.equals("tow_liftoff") || since > 8)) {
            if (flew()) clip = "tow_ski";
        } else if (flew() || air >= 4) {
            if (was.equals("tow_liftoff") && since < 28 && vy > -0.1) return clip;
            if (was.equals("tow_brace") && vy < FAST && ground / Math.max(0.05, -vy) < 20) return clip;
            if (vy < -0.1 && ground / -vy <= 13) clip = "tow_brace";
            else if (since < 6 && (was.equals("tow_fly") || was.equals("tow_dive"))) return clip;   // no flashes
            else if (vy < -FAST && ground / -vy > 19) clip = "tow_dive";
            else if (was.equals("tow_crest") && since < 26) return clip;
            else if (was.equals("tow_dive") && vy < -0.1) return clip;
            else if (vy < FAST && !crested && rose) {
                clip = "tow_crest";
                crested = true;
            } else clip = "tow_fly";
        }
        if (!clip.equals(was)) since = 0;
        return clip;
    }

    /** One tick on the chain: {@code to} = from him to where he is pulled, {@code v} = how he moves. */
    void show(HadalClip clips, Player p, Vector to, Vector v) {
        double flat = Math.hypot(to.getX(), to.getZ()), e = Math.toDegrees(Math.atan2(to.getY(), flat));
        next(e, v.getY(), under(p));
        if (Double.isNaN(way) || flat > 0.6) way = HadalMoves.yaw(to);
        double tilt = clip.equals("tow_fly") ? UP - e : clip.equals("tow_dive") ? DOWN - e : 0;
        clips.keep(p, clip, way, Math.clamp(tilt, -60, 60));
    }

    /** Blocks of air under his boots, at most 40. */
    static double under(Player p) {
        if (((org.bukkit.entity.Entity) p).isOnGround()) return 0;
        var hit = p.getWorld().rayTraceBlocks(p.getLocation().add(0, 0.1, 0), new Vector(0, -1, 0), 40, FluidCollisionMode.ALWAYS, true);
        return hit == null ? 40 : Math.max(0, p.getLocation().getY() - hit.getHitPosition().getY());
    }
}
