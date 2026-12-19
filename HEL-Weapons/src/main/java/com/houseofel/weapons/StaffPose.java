package com.houseofel.weapons;

import com.houseofel.weapons.fx.BedrockFx;
import com.houseofel.weapons.fx.ClientChannel;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.ToLongFunction;

/**
 * How Narashi holds the Sunset Bubbler (Kyle 2026-12-19, his two pictures): across her body with both hands, and thrust
 * forward while she shoots. Body clips made in tools/weapons/make_cleave.py: animation.hel_weapons.tp.staff_* for
 * Bedrock viewers, the client mod's player animations for Java viewers (mod 0.4.0+; older mods ignore them).
 */
public final class StaffPose implements Listener {
    /** She keeps pointing this long after her last shot, so tapping doesn't flicker. */
    private static final long POINT_MS = 600, RESEND_MS = 2000;

    private final Predicate<Player> holds, otherClips;
    private final ToLongFunction<UUID> lastShot;
    private final ClientChannel channel;
    private final Map<UUID, String> shown = new HashMap<>();
    private final Map<UUID, Long> sent = new HashMap<>();
    private final Map<UUID, Integer> held = new HashMap<>();

    /** {@code otherClips}: holds a weapon with body clips of its own (the scythe), which replace ours by themselves. */
    public StaffPose(Plugin plugin, Predicate<Player> holds, Predicate<Player> otherClips, ToLongFunction<UUID> lastShot, ClientChannel channel) {
        this.holds = holds;
        this.otherClips = otherClips;
        this.lastShot = lastShot;
        this.channel = channel;
        Bukkit.getScheduler().runTaskTimer(plugin, () -> Bukkit.getOnlinePlayers().forEach(p -> tick(p, System.currentTimeMillis())), 2L, 1L);
    }

    /** The clip for this moment; "off" = the game's own pose. */
    static String clip(boolean holds, boolean busyBody, long sinceShot) {
        return !holds || busyBody ? "off" : sinceShot < POINT_MS ? "staff_point" : "staff_idle";
    }

    private void tick(Player p, long now) {
        UUID id = p.getUniqueId();
        boolean has = holds.test(p);
        // a few ticks after she takes it out: the scythe's "off" (ThirdPerson, every 2 ticks) must not land on top
        if (has) has = held.merge(id, 1, Integer::sum) > 4;
        else held.remove(id);
        String was = shown.getOrDefault(id, "off"), clip = clip(has, p.isSwimming() || p.isGliding() || p.isSleeping() || p.isDead(),
                now - lastShot.applyAsLong(id));
        if (clip.equals(was) && (clip.equals("off") || now - sent.getOrDefault(id, 0L) < RESEND_MS)) return;
        if (clip.equals("off")) {
            shown.remove(id);
            sent.remove(id);
            if (otherClips.test(p)) return;
        } else {
            shown.put(id, clip);
            sent.put(id, now);
        }
        BedrockFx.tpClip(p, clip);
        channel.anim(p, clip);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        shown.remove(event.getPlayer().getUniqueId());
        sent.remove(event.getPlayer().getUniqueId());
        held.remove(event.getPlayer().getUniqueId());
    }
}
