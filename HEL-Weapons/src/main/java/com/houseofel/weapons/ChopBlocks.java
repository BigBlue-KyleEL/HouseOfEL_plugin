package com.houseofel.weapons;

import com.houseofel.weapons.fx.ScytheFx;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * The ground jumps when the giant leek lands (film 5): the blocks that really lie there, thrown up in a ring that rolls out
 * to nine blocks, and along both sides of the leek. Java viewers only, and only a picture: no block is touched.
 */
final class ChopBlocks {
    /** One block in three: the ring reads as a wave, and it stays a small number of displays. */
    private static final int ONE_IN = 3, MOST = 96;

    private static final class Jump {
        final Location at;
        final float height;
        final int when;
        final UUID owner;
        final List<Player> viewers;
        BlockDisplay d;
        int age;

        Jump(Location at, float height, int when, UUID owner, List<Player> viewers) {
            this.at = at;
            this.height = height;
            this.when = when;
            this.owner = owner;
            this.viewers = viewers;
        }
    }

    private final Plugin plugin;
    private final Predicate<Player> java;
    private final double range;
    private final List<Jump> jumps = new ArrayList<>();

    ChopBlocks(Plugin plugin, Predicate<Player> java, double range) {
        this.plugin = plugin;
        this.java = java;
        this.range = range;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    /** {@code feet}: where he stands, looking along its yaw; {@code k} = the slam's size, 1 = the film's. */
    void wave(Location feet, double k, UUID owner) {
        World w = feet.getWorld();
        List<Player> near = w.getPlayers().stream().filter(java).filter(v -> v.getLocation().distanceSquared(feet) <= range * range).toList();
        if (near.isEmpty()) return;
        double a = Math.toRadians(feet.getYaw()), fx = -Math.sin(a), fz = Math.cos(a), cx = feet.getX() + fx * 3 * k, cz = feet.getZ() + fz * 3 * k;
        int r = (int) Math.ceil(9 * k), n = 0;
        for (int x = (int) Math.floor(cx) - r; x <= cx + r; x++) {
            for (int z = (int) Math.floor(cz) - r; z <= cz + r; z++) {
                double dx = x + .5 - cx, dz = z + .5 - cz, d = Math.hypot(dx, dz) / k;
                double ahead = ((x + .5 - feet.getX()) * fx + (z + .5 - feet.getZ()) * fz) / k, side = Math.abs((x + .5 - feet.getX()) * fz - (z + .5 - feet.getZ()) * fx) / k;
                boolean along = ahead > .4 && ahead < 9.4 && side > 1.2 && side < 2.6;
                if (d > 9 || Math.floorMod(x * 7 + z * 13 + x * z, along ? 2 : ONE_IN) != 0 || n >= MOST) continue;
                double q = along ? 0 : Math.max(0, (d * 16 - 24) / 13.3), h = along ? .8 : .8 * Math.max(0, 1 - Math.max(0, q - 4) / 12) * Math.min(1, .4 + q / 3);
                Location top = top(w, x, feet.getBlockY(), z);
                if (top == null || h < .1) continue;
                jumps.add(new Jump(top, (float) (h * k), (int) q, owner, near));
                n++;
            }
        }
    }

    /** The uppermost whole block there, at most three below his feet or one above. */
    private static Location top(World w, int x, int y, int z) {
        if (!w.isChunkLoaded(x >> 4, z >> 4)) return null;
        for (int i = 1; i >= -3; i--) {
            Block b = w.getBlockAt(x, y + i, z);
            if (!b.getType().isOccluding()) continue;
            return b.getRelative(0, 1, 0).getType().isOccluding() ? null : b.getLocation();
        }
        return null;
    }

    private void tick() {
        for (var it = jumps.iterator(); it.hasNext(); ) {
            Jump j = it.next();
            int t = j.age++ - j.when;
            if (t < 0) continue;
            if (t == 0) j.d = spawn(j);
            else if (t == 1) move(j, j.height, 2);
            else if (t == 4) move(j, 0, 4);
            else if (t >= 8) {
                j.d.remove();
                it.remove();
            }
        }
    }

    private BlockDisplay spawn(Jump j) {
        BlockDisplay d = j.at.getWorld().spawn(j.at, BlockDisplay.class, e -> {
            e.setPersistent(false);
            e.setVisibleByDefault(false);
            e.setBlock(j.at.getBlock().getBlockData());
            e.setTransformation(place(0));
            Block above = j.at.getBlock().getRelative(0, 1, 0);   // inside the ground it is dark
            e.setBrightness(new org.bukkit.entity.Display.Brightness(above.getLightFromBlocks(), above.getLightFromSky()));
            e.setShadowRadius(0);
            e.addScoreboardTag(ScytheFx.TAG);
            e.addScoreboardTag(ScytheFx.OWN);
        });
        for (Player v : j.viewers) if (v.isOnline() && v.getWorld() == d.getWorld()) v.showEntity(plugin, d);
        return d;
    }

    private static void move(Jump j, float up, int ticks) {
        j.d.setInterpolationDelay(0);
        j.d.setInterpolationDuration(ticks);
        j.d.setTransformation(place(up));
    }

    /** A hair smaller than the real one, so that the two never flicker into each other. */
    private static Transformation place(float up) {
        return new Transformation(new Vector3f(.005f, up - .005f, .005f), new Quaternionf(), new Vector3f(.99f, .99f, .99f), new Quaternionf());
    }

    void end(UUID owner) {
        jumps.removeIf(j -> {
            if (!j.owner.equals(owner)) return false;
            if (j.d != null) j.d.remove();
            return true;
        });
    }

    int count() {
        return jumps.size();
    }

    void clear() {
        for (Jump j : jumps) if (j.d != null) j.d.remove();
        jumps.clear();
    }
}
