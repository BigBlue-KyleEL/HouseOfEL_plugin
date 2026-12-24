package com.houseofel.weapons;

import com.houseofel.weapons.fx.BubbleFx;
import org.bukkit.Material;
import org.bukkit.block.Block;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Hadal Knell hidden feature: <b>Skipping Stone</b> (2026-10-13): a low tap throw across water skips the anchor along the
 * surface (up to a few hops), each skip a splash; then it sinks like any throw.
 */
public final class SkippingStone {
    private final boolean enabled;
    private final int maxSkips;
    private final double minSpeed, maxPitch;
    private final BubbleFx fx;
    private final double speed, gravity;
    private final Map<UUID, Integer> skips = new HashMap<>();

    public SkippingStone(boolean enabled, int maxSkips, double minSpeed, double maxPitch, HadalKnell hadal, BubbleFx fx) {
        this.enabled = enabled;
        this.maxSkips = maxSkips;
        this.minSpeed = minSpeed;
        this.maxPitch = maxPitch;
        this.fx = fx;
        this.speed = hadal.settings().throwSpeeds()[0];
        this.gravity = hadal.settings().gravity();
        hadal.throwHooks.add((p, a) -> skips.put(a.owner,
                a.charge == 0 && Math.abs(p.getLocation().getPitch()) <= this.maxPitch ? 0 : -1));   // only low taps skip
        hadal.skips = this::willSkip;
        hadal.flightHooks.add((p, a) -> {
            skip(a);
            return false;   // normal flight goes on with the bounced velocity
        });
    }

    /** A light throw from here is going to touch water flat enough to skip. */
    private boolean willSkip(org.bukkit.entity.Player p) {
        if (!enabled || Math.abs(p.getLocation().getPitch()) > maxPitch) return false;
        var at = p.getEyeLocation();
        var v = at.getDirection().multiply(speed);
        for (int t = 0; t < 40 && Math.hypot(v.getX(), v.getZ()) >= minSpeed; t++) {
            v.setY(v.getY() - gravity).multiply(0.99);
            Block b = at.add(v).getBlock();
            if (b.getType() == Material.WATER) return true;
            if (!b.isPassable()) return false;
        }
        return false;
    }

    /** duet-test: treat the next flight of {@code owner} as a low tap throw. */
    void armForTest(UUID owner) {
        skips.put(owner, 0);
    }

    /** If the anchor is about to go into water from above as a low tap throw: bounce it. @return true when it skipped. */
    boolean skip(HadalKnell.Anchor a) {
        int done = skips.getOrDefault(a.owner, -1);
        if (!enabled || done < 0 || done >= maxSkips || a.returning || a.vel.getY() >= 0) return false;
        double horiz = Math.hypot(a.vel.getX(), a.vel.getZ());
        if (horiz < minSpeed) return false;
        Block next = a.pos.clone().add(a.vel).toLocation(a.world).getBlock();
        if (next.getType() != Material.WATER) return false;
        a.pos.setY(next.getY() + 1.05);
        a.vel.setY(0.22 + 0.05 * (maxSkips - done)).setX(a.vel.getX() * 0.8).setZ(a.vel.getZ() * 0.8);
        skips.put(a.owner, done + 1);
        fx.chunks(a.world, a.pos, "foam", 8, 0.3, 2, 0.08, 0.3, -8);
        a.world.playSound(a.pos.toLocation(a.world), "entity.player.splash", 0.6f, 1.6f);
        return true;
    }
}
