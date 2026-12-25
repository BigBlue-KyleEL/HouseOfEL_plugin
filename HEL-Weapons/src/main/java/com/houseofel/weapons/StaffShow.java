package com.houseofel.weapons;

import com.houseofel.weapons.engine.StaffRings;
import com.houseofel.weapons.fx.NaraFx;
import com.houseofel.weapons.fx.ScytheFx;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/**
 * The effects that belong to a clip of Narashi's and not to a skill: bubbles that slip out of the lantern while she runs, the slam
 * and the hiccup of her twirl, the bubble she blows for herself, the smoke after a long burst. For everyone else; what she sees
 * of them herself is part of the staff in her hand (tools/weapons/narashi_v2/own.py).
 */
final class StaffShow {
    private final NaraFx fx;
    private final StaffRings rings;
    private final StaffPose pose;

    StaffShow(NaraFx fx, StaffRings rings, StaffPose pose) {
        this.fx = fx;
        this.rings = rings;
        this.pose = pose;
        pose.everyTick(this::tick);
    }

    /** The lantern of her staff in this tick of this clip, in the world. */
    Location lantern(Player p, String clip, int tick) {
        int[] r = rings.at(clip, tick);
        return ScytheFx.place(body(p), r[0], r[1], r[2], ScytheFx.BODY, p.getBodyYaw());
    }

    private static Location body(Player p) {
        Location l = p.getLocation();
        l.setYaw(p.getBodyYaw());
        l.setPitch(0);
        return l;
    }

    private void tick(Player p, String clip, int t) {
        switch (clip) {
            case "run" -> {
                if (t % 5 == 0) fx.clip("trail_" + t / 5 % 2, lantern(p, clip, t), 24, p, ScytheFx.except(p), () -> true);
            }
            case "idle_twirl" -> {
                if (t != 53) return;
                fx.clip("slam", body(p), 12, p, ScytheFx.except(p), () -> true);
                fx.clip("hiccup", lantern(p, clip, t), 40, p, ScytheFx.except(p), () -> true);
            }
            case "idle_blow" -> {
                if (t == 51) fx.clip("blown", body(p), 81, p, ScytheFx.except(p), () -> clip.equals(pose.current(p)));
            }
            case "gun_end" -> {
                if (t == 7) fx.clip("trail_0", lantern(p, clip, t), 24, p, ScytheFx.except(p), () -> true);
            }
            case "blow_tip" -> {
                if (t == 11) fx.clip("puff", lantern(p, clip, t), 26, p, ScytheFx.except(p), () -> true);
            }
            default -> {
            }
        }
    }

    /** She says boo: the soap cat jumps out of the lantern at the creeper. */
    void boo(Player p, Location creeper) {
        float yaw = creeper == null || creeper.getWorld() != p.getWorld() ? p.getBodyYaw()
                : p.getLocation().setDirection(creeper.toVector().subtract(p.getLocation().toVector())).getYaw();
        org.bukkit.Bukkit.getScheduler().runTaskLater(org.bukkit.plugin.java.JavaPlugin.getPlugin(HELWeapons.class), () -> {
            if (p.isOnline() && !p.isDead() && "boo".equals(pose.current(p))) fx.cat(lantern(p, "boo", 8), yaw, p);
        }, 8L);
    }
}
