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

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Garden Breath (hidden): while she walks with the staff in hand, saplings and planted crops within ~3 blocks get a small extra
 * chance each second of one extra growth tick (the game's own random tick: they grow by the vanilla rules, just a little more
 * often). Nothing else grows by it (Kyle 2026-12-24): no flowers (Narashi's), no torchflower or pitcher crops, nothing in a pot.
 * CutieCorgi makes crops grow, miriyoku harvests the ripe ones (Gale Harvest).
 */
public final class KyutiGarden implements Listener {
    public record Settings(boolean enabled, int radius, double chance, double minWalk) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true), c.getInt("radius", 3), c.getDouble("chance-per-second", 0.08),
                    c.getDouble("min-walk-per-second", 0.6));
        }
    }

    private final Kyuti kit;
    private final Settings s;
    private final Map<UUID, Location> last = new HashMap<>();
    /** Until which server tick her breeze is seen. */
    private final Map<UUID, Integer> until = new HashMap<>();
    private long ticksGiven, grew;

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
            boolean plants = breathe(now)[2] > 0;
            if (!plants) continue;
            // her low breeze, for as long as she walks among things that grow
            kit.pose().keep(p, "garden", 24);
            if (until.put(p.getUniqueId(), Bukkit.getCurrentTick() + 24) != null) continue;
            kit.fx().wind("breath", p, now, () -> {
                boolean on = until.getOrDefault(p.getUniqueId(), 0) >= Bukkit.getCurrentTick() && kit.holdsStaff(p) && !p.isDead();
                if (!on) until.remove(p.getUniqueId());
                return on;
            });
        }
    }

    /** One second of her breath around {@code at}. @return {growth ticks given, plants that changed, plants that can grow} */
    public int[] breathe(Location at) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        int given = 0, changed = 0, found = 0, r = s.radius();
        Block c = at.getBlock();
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (dx * dx + dy * dy + dz * dz > r * r + 1) continue;
                    Block b = c.getRelative(dx, dy, dz);
                    if (!KyutiRules.garden(b.getType().name())) continue;
                    found++;
                    if (rnd.nextDouble() >= s.chance()) continue;
                    String before = b.getBlockData().getAsString();
                    var type = b.getType();
                    b.randomTick();
                    given++;
                    if (b.getType() != type || !b.getBlockData().getAsString().equals(before)) {
                        changed++;
                        // a sapling that became a tree, or a plant that grew a little
                        kit.fx().at(b.getType() == type ? "grow" : "tree", b.getLocation().add(0.5, 0, 0.5));
                    }
                }
            }
        }
        ticksGiven += given;
        grew += changed;
        return new int[]{given, changed, found};
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        last.remove(event.getPlayer().getUniqueId());
    }

    public String describe() {
        return ticksGiven + " growth ticks, " + grew + " grew";
    }
}
