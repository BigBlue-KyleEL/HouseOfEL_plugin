package com.houseofel.weapons;

import com.houseofel.weapons.engine.KyutiRules;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Garden Breath (hidden): while she walks with the staff in hand, plants within ~3 blocks that grow in the ground by
 * themselves (saplings, sugar cane, bamboo, cactus, sweet berries, vines, kelp, ...) get a small extra chance each second
 * of one extra growth tick (the game's own random tick: they grow by the vanilla rules, just a little more often). NOT
 * farm crops (wheat, carrots, potatoes, beetroot, melon / pumpkin stems, nether wart, cocoa, torchflower, pitcher):
 * those are miriyoku's Gale Harvest. Potted plants can't grow in vanilla, so they only get a small leaf puff.
 */
public final class KyutiGarden implements Listener {
    public record Settings(boolean enabled, int radius, double chance, double pottedPuffChance, double minWalk) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true), c.getInt("radius", 3), c.getDouble("chance-per-second", 0.08),
                    c.getDouble("potted-puff-chance", 0.25), c.getDouble("min-walk-per-second", 0.6));
        }
    }

    private final Kyuti kit;
    private final Settings s;
    private final Map<UUID, Location> last = new HashMap<>();
    private long ticksGiven, grew, puffs;

    public KyutiGarden(Kyuti kit, Settings settings) {
        this.kit = kit;
        this.s = settings;
        Bukkit.getScheduler().runTaskTimer(kit.plugin(), this::second, 20L, 20L);
    }

    public Settings settings() {
        return s;
    }

    private void second() {
        if (!s.enabled()) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            Location now = p.getLocation();
            Location before = last.put(p.getUniqueId(), now);
            if (before == null || before.getWorld() != now.getWorld() || !kit.holdsStaff(p)) continue;
            double walked = Math.hypot(now.getX() - before.getX(), now.getZ() - before.getZ());
            if (walked < s.minWalk() || walked > 20) continue;   // standing still, or teleported
            breathe(now);
        }
    }

    /** One second of her breath around {@code at}. @return {growth ticks given, plants that changed, puffs} */
    public int[] breathe(Location at) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        int given = 0, changed = 0, puffed = 0, r = s.radius();
        Block c = at.getBlock();
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (dx * dx + dy * dy + dz * dz > r * r + 1) continue;
                    Block b = c.getRelative(dx, dy, dz);
                    KyutiRules.Garden g = KyutiRules.garden(b.getType().name());
                    if (g == KyutiRules.Garden.NONE) continue;
                    if (g == KyutiRules.Garden.PUFF) {
                        if (rnd.nextDouble() < s.pottedPuffChance()) {
                            kit.fx().leaves(b.getWorld(), b.getLocation().toVector().add(new Vector(0.5, 0.7, 0.5)));
                            puffed++;
                        }
                        continue;
                    }
                    if (rnd.nextDouble() >= s.chance()) continue;
                    String before = b.getBlockData().getAsString();
                    var type = b.getType();
                    b.randomTick();
                    given++;
                    if (b.getType() != type || !b.getBlockData().getAsString().equals(before)
                            || b.getRelative(0, 1, 0).getType() == type) {
                        changed++;
                        kit.fx().leaves(b.getWorld(), b.getLocation().toVector().add(new Vector(0.5, 0.6, 0.5)));
                    }
                }
            }
        }
        ticksGiven += given;
        grew += changed;
        puffs += puffed;
        return new int[]{given, changed, puffed};
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        last.remove(event.getPlayer().getUniqueId());
    }

    public String describe() {
        return ticksGiven + " growth ticks, " + grew + " grew, " + puffs + " potted puffs";
    }
}
