package com.houseofel.weapons;

import com.houseofel.weapons.fx.DuckyFx;
import org.bukkit.Bukkit;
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
import java.util.concurrent.ThreadLocalRandom;

/**
 * ducky round 2 (Kyle 2026-12-14: "when in that mode, he should have at least some aura effects" / "Aura Mode should
 * have aura effects based on our standard style catering to ducky's colour scheme"): while he is in Aura Mode, 3D
 * pixel notes and teal / pink cubes spin round him on two tilted rings (DuckyFx.Aura), teal sparks rise off him and now
 * and then a note floats up. While he channels a mode switch, the same rings start big and close in on him.
 */
public final class DuckyAura implements Listener {
    private final DuckyLeek leek;
    private final DuckyFx fx;
    private final Map<UUID, DuckyFx.Aura> auras = new HashMap<>();
    private long ticks;

    public DuckyAura(Plugin plugin, DuckyLeek leek, DuckyFx fx) {
        this.leek = leek;
        this.fx = fx;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    private void tick() {
        ticks++;
        for (Player p : Bukkit.getOnlinePlayers()) {
            double channel = leek.channelProgress(p.getUniqueId());
            boolean on = !p.isDead() && (channel >= 0 || leek.aura(p));
            DuckyFx.Aura a = auras.get(p.getUniqueId());
            if (!on) {
                if (a != null) auras.remove(p.getUniqueId()).remove();
                continue;
            }
            if (a == null) auras.put(p.getUniqueId(), a = fx.aura(p));
            double scale = channel >= 0 ? 2.6 - 1.6 * channel : 1.0;
            // round 3 (Kyle 2026-12-14: "foot to waist height only so it won't obstruct my view"): the rings sit low
            // (centre 0.5 above his feet, flattened rings) in Aura Mode; the channel still closes in round his chest
            Location at = p.getLocation().add(0, channel >= 0 ? 1.0 : 0.5, 0);
            at.setYaw(0);
            at.setPitch(0);
            a.follow(at, scale);
            if (channel >= 0) continue;
            Vector feet = p.getLocation().toVector();
            if (ticks % 4 == 0) fx.chunks(p.getWorld(), feet.clone().add(new Vector(0, 0.2, 0)), 3, 0.5, 0.6, 0.06, 0.7, 2.5);
            if (ticks % 14 == 0) {
                ThreadLocalRandom r = ThreadLocalRandom.current();
                Vector at2 = feet.clone().add(new Vector(r.nextDouble(-0.6, 0.6), r.nextDouble(0.4, 1.6), r.nextDouble(-0.6, 0.6)));
                fx.note(p.getWorld(), at2, new Vector(0, 1, 0), 0.04, 0.18, 0.8);
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        DuckyFx.Aura a = auras.remove(event.getPlayer().getUniqueId());
        if (a != null) a.remove();
    }

    public int showing() {
        return auras.size();
    }

    public void clear() {
        auras.values().forEach(DuckyFx.Aura::remove);
        auras.clear();
    }
}
