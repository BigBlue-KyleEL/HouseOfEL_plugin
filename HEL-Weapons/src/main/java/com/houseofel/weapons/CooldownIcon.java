package com.houseofel.weapons;

import com.houseofel.weapons.fx.BedrockFx;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * miriyoku's cooldowns as potion effects (Kyle 2026-12-19: "treat the cooldown like an actual potion effect", then "the
 * same for all her skills with cooldowns"): the skill's icon top right, counting down, gone when it is ready. Only her own
 * client is told of the effect, so it does nothing. The packs give these four effects the skills' icons and names.
 */
public final class CooldownIcon implements Listener {
    public enum Skill {
        VEIL_STEP(PotionEffectType.OOZING, "OOZING"), REAPERS_HOOK(PotionEffectType.WEAVING, "WEAVING"),
        CLEAVING_CRESCENT(PotionEffectType.INFESTED, "INFESTED"), TWIN_RIFTS(PotionEffectType.WIND_CHARGED, "WIND_CHARGED");

        final PotionEffectType java;
        /** Geyser's name for it. */
        final String bedrock;

        Skill(PotionEffectType java, String bedrock) {
            this.java = java;
            this.bedrock = bedrock;
        }
    }

    private final Plugin plugin;
    private final PlatformService platforms;
    /** When each shown cooldown ends (ms). */
    private final Map<UUID, EnumMap<Skill, Long>> until = new HashMap<>();

    public CooldownIcon(Plugin plugin, PlatformService platforms) {
        this.plugin = plugin;
        this.platforms = platforms;
    }

    /** {@code skill} cools down for {@code ms} from now (replaces what was shown for it). */
    public void show(Player p, Skill skill, long ms) {
        long end = System.currentTimeMillis() + ms;
        until.computeIfAbsent(p.getUniqueId(), k -> new EnumMap<>(Skill.class)).put(skill, end);
        send(p, skill, (int) (ms / 50));
        UUID id = p.getUniqueId();
        // a Java client never takes an effect away by itself
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            EnumMap<Skill, Long> mine = until.get(id);
            if (mine == null || !Long.valueOf(end).equals(mine.get(skill))) return;   // started again since
            mine.remove(skill);
            if (mine.isEmpty()) until.remove(id);
            Player now = Bukkit.getPlayer(id);
            if (now != null) send(now, skill, 0);
        }, Math.max(1, ms / 50));
    }

    private void send(Player p, Skill skill, int ticks) {
        if (platforms.isBedrock(p)) BedrockFx.cooldownEffect(p, skill.bedrock, ticks);
        else if (ticks > 0) p.sendPotionEffectChange(p, new PotionEffect(skill.java, ticks, 0, false, false, true));
        else p.sendPotionEffectChangeRemove(p, skill.java);
    }

    /** The client forgets effects the server doesn't know when it joins, respawns or changes world: show them again. */
    private void again(Player p) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            EnumMap<Skill, Long> mine = until.get(p.getUniqueId());
            if (mine == null || !p.isOnline()) return;
            long now = System.currentTimeMillis();
            mine.forEach((skill, end) -> {
                if (end - now > 500) send(p, skill, (int) ((end - now) / 50));
            });
        }, 20);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        again(event.getPlayer());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        again(event.getPlayer());
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent event) {
        again(event.getPlayer());
    }
}
