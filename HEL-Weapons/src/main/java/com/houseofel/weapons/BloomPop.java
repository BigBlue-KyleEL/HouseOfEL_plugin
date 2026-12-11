package com.houseofel.weapons;

import com.houseofel.weapons.fx.BubbleFx;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Bloom Pop (kit 2026-10-12, a normal Big Bubble feature): as the Big Bubble rises (each feed), real, permanent vanilla
 * flowers grow on the ground beneath it. Placement rules (Personal Weapons, Missed Considerations): ONLY on grass /
 * dirt with AIR above, NEVER replacing a block. Each flower goes through a BlockPlaceEvent as Narashi, so a protection
 * plugin can refuse it and CoreProtect logs it as hers (rollback-able). Capped per bubble.
 */
public final class BloomPop {
    public record Settings(boolean enabled, int perFeed, int maxPerBubble, double radius, int maxDepth,
                           List<Material> flowers, Set<Material> ground) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            List<Material> flowers = new ArrayList<>();
            for (String n : c.getStringList("flowers").isEmpty()
                    ? List.of("POPPY", "DANDELION", "ORANGE_TULIP", "PINK_TULIP", "RED_TULIP", "ALLIUM", "OXEYE_DAISY", "CORNFLOWER")
                    : c.getStringList("flowers")) {
                Material m = Material.matchMaterial(n);
                if (m != null && m.isBlock()) flowers.add(m);
            }
            Set<Material> ground = EnumSet.noneOf(Material.class);
            for (String n : c.getStringList("ground").isEmpty()
                    ? List.of("GRASS_BLOCK", "DIRT", "COARSE_DIRT", "PODZOL", "ROOTED_DIRT")
                    : c.getStringList("ground")) {
                Material m = Material.matchMaterial(n);
                if (m != null) ground.add(m);
            }
            return new Settings(c.getBoolean("enabled", true), c.getInt("per-feed", 1), c.getInt("max-per-bubble", 12),
                    c.getDouble("radius", 1.5), c.getInt("max-depth", 12), flowers, ground);
        }
    }

    private final Plugin plugin;
    private final Settings s;
    private final BubbleFx fx;
    private long placed, refused;

    public BloomPop(Plugin plugin, Settings settings, BubbleFx fx) {
        this.plugin = plugin;
        this.s = settings;
        this.fx = fx;
    }

    public Settings settings() {
        return s;
    }

    /** A feed made the bubble rise: try to grow per-feed flowers on the ground below it. */
    void onFeed(BigBubble.Bubble b) {
        if (!s.enabled() || s.flowers().isEmpty()) return;
        for (int i = 0; i < s.perFeed() && b.blooms < s.maxPerBubble(); i++) {
            if (bloom(b.world, b.pos, Bukkit.getPlayer(b.owner))) b.blooms++;
        }
    }

    /** One flower somewhere within radius under {@code above}. @return true when one grew. */
    boolean bloom(World w, Vector above, Player as) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double a = r.nextDouble(Math.PI * 2), d = Math.sqrt(r.nextDouble()) * s.radius();
        int x = (int) Math.floor(above.getX() + Math.cos(a) * d), z = (int) Math.floor(above.getZ() + Math.sin(a) * d);
        int top = (int) Math.floor(above.getY());
        for (int y = top; y >= top - s.maxDepth() && y > w.getMinHeight(); y--) {
            Block ground = w.getBlockAt(x, y, z);
            if (ground.getType().isAir()) continue;
            Block spot = ground.getRelative(BlockFace.UP);
            // the first non-air block under the bubble decides: grass / dirt with air above, or nothing
            if (!s.ground().contains(ground.getType()) || spot.getType() != Material.AIR) return false;
            Material flower = s.flowers().get(r.nextInt(s.flowers().size()));
            BlockState before = spot.getState();   // air
            spot.setType(flower, true);             // like a real placement: set first, then ask
            if (as != null && !allowed(spot, before, ground, flower, as)) {
                spot.setType(Material.AIR, false);  // refused (protection): undone at once
                refused++;
                return false;
            }
            placed++;
            fx.chunks(w, spot.getLocation().add(0.5, 0.3, 0.5).toVector(), "foam", 3, 0.15, 1.2, 0.07, 0.3, 1.5);
            w.playSound(spot.getLocation(), "block.azalea.place", 0.6f, 1.4f);
            return true;
        }
        return false;
    }

    /** Ask the server (protection plugins, CoreProtect) as if she placed it herself. */
    private boolean allowed(Block spot, BlockState replaced, Block against, Material flower, Player as) {
        BlockPlaceEvent event = new BlockPlaceEvent(spot, replaced, against, new ItemStack(flower), as, true, EquipmentSlot.HAND);
        Bukkit.getPluginManager().callEvent(event);
        return !event.isCancelled() && event.canBuild();
    }

    long placed() {
        return placed;
    }

    String counts() {
        return placed + " flowers grown, " + refused + " refused by protection";
    }
}
