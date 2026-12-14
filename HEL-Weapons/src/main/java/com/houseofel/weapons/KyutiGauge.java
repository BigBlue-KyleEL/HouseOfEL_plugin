package com.houseofel.weapons;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Wind Gauge (passive, 0-100): fills from HP she heals on others (+1 per HP, counted in {@link Kyuti#heal}) and from
 * moving (+1 per ~5 blocks walked, flown or swum with the staff in her hand; steps over 8 blocks in half a second, e.g.
 * teleports, don't count). Nothing fills it while Eye of the Storm runs. Shown by {@link KyutiHud}; full = Eye of the
 * Storm ({@link KyutiEye}). Saved on the player between sessions.
 */
public final class KyutiGauge implements Listener {
    private static final double MAX_STEP = 8;

    private final Kyuti kit;
    private final Map<UUID, Location> last = new HashMap<>();
    private long points;

    public KyutiGauge(Kyuti kit) {
        this.kit = kit;
        Bukkit.getScheduler().runTaskTimer(kit.plugin(), this::tick, 10L, 10L);
    }

    private void tick() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            Location now = p.getLocation();
            Location before = last.put(p.getUniqueId(), now);
            if (before == null || !kit.holdsStaff(p) || kit.gaugeLocked(p) || before.getWorld() != now.getWorld()) continue;
            double dx = now.getX() - before.getX(), dz = now.getZ() - before.getZ(), dy = now.getY() - before.getY();
            double moved = Math.sqrt(dx * dx + dz * dz + dy * dy * 0.25);   // climbing counts a little
            points += Math.round(kit.gauge(p).move(moved, kit.settings().blocksPerPoint(), MAX_STEP));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        last.remove(event.getPlayer().getUniqueId());
    }

    public long points() {
        return points;
    }
}
