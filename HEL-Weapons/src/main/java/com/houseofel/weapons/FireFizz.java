package com.houseofel.weapons;

import com.houseofel.weapons.fx.BubbleFx;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/**
 * Hidden feature: <b>Fire Fizz</b> (kit 2026-10-12): her bubbles put out burning allies and fire. A stream bubble that
 * reaches a burning ally puts them out; one that flies through a fire block (or just above one) puts that fire out and
 * pops. Only FIRE / SOUL_FIRE blocks: campfires, candles and the like are builds and are left alone. The fizz is steam
 * drawn as pixel chunks that rise and crumble (Style Guide: "Fire Fizz steam = pixel chunks that crumble, not fog").
 */
public final class FireFizz implements BubbleStream.Hooks {
    public record Settings(boolean enabled) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true));
        }
    }

    private final Settings s;
    private final BubbleFx fx;
    private long allies, fires;

    public FireFizz(Settings settings, BubbleFx fx) {
        this.s = settings;
        this.fx = fx;
    }

    private StaffPose pose;

    void pose(StaffPose pose) {
        this.pose = pose;
    }

    @Override
    public void hitAlly(Player shooter, Player ally) {
        if (s.enabled() && fizz(ally) && pose != null) pose.fireOut(shooter);
    }

    /** Puts a burning ally out. @return true when it was burning. */
    boolean fizz(LivingEntity ally) {
        if (ally.getFireTicks() <= 0) return false;
        ally.setFireTicks(0);
        steam(ally.getWorld(), ally.getLocation().add(0, ally.getHeight() * 0.6, 0).toVector(), 10);
        allies++;
        return true;
    }

    @Override
    public boolean touch(Player shooter, World w, Vector at) {
        if (!s.enabled()) return false;
        Block b = w.getBlockAt(at.getBlockX(), at.getBlockY(), at.getBlockZ());
        if (!isFire(b)) b = b.getRelative(BlockFace.DOWN);
        if (!isFire(b)) return false;
        b.setType(Material.AIR);
        steam(w, b.getLocation().add(0.5, 0.4, 0.5).toVector(), 8);
        fires++;
        if (pose != null) pose.fireOut(shooter);
        return true;
    }

    private static boolean isFire(Block b) {
        return b.getType() == Material.FIRE || b.getType() == Material.SOUL_FIRE;
    }

    private void steam(World w, Vector at, int n) {
        fx.chunks(w, at, "steam", n, 0.3, 1.2, 0.1, 0.35, 3.5);   // rises (positive gravity) and crumbles
        w.playSound(at.toLocation(w), "block.fire.extinguish", 0.7f, 1.4f);
    }
}
