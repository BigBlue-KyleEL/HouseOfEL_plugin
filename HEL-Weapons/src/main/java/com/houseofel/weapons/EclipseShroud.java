package com.houseofel.weapons;

import com.houseofel.weapons.fx.AnchorFx;
import com.houseofel.weapons.fx.EclipseVeil;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/** Shows {@link EclipseVeil} round everyone who holds the scythe in Eclipse Form (Kyle 2026-12-19). */
public final class EclipseShroud implements Listener {
    private final Predicate<Player> eclipse;
    private final AnchorFx fx;
    private final Map<UUID, EclipseVeil> veils = new HashMap<>();
    private final Map<UUID, Location> last = new HashMap<>();

    public EclipseShroud(Plugin plugin, AnchorFx fx, Predicate<Player> eclipse) {
        this.fx = fx;
        this.eclipse = eclipse;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    private void tick() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            if (p.isDead() || p.isInvisible() || p.getGameMode() == GameMode.SPECTATOR || !eclipse.test(p)) {
                drop(id);
                continue;
            }
            Location now = p.getLocation(), before = last.put(id, now);
            Vector step = before == null || before.getWorld() != now.getWorld() || before.distanceSquared(now) > 4 ? new Vector()
                    : now.toVector().subtract(before.toVector());
            veils.computeIfAbsent(id, k -> fx.veil()).tick(now, step, p.isOnGround());
        }
    }

    private void drop(UUID id) {
        last.remove(id);
        EclipseVeil v = veils.remove(id);
        if (v != null) v.remove();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        drop(event.getPlayer().getUniqueId());
    }

    public void clear() {
        veils.values().forEach(EclipseVeil::remove);
        veils.clear();
        last.clear();
    }
}
