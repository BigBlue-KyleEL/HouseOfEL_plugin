package com.houseofel.weapons;

import com.houseofel.weapons.engine.ModCheck;
import com.houseofel.weapons.engine.WeaponSettings;
import com.houseofel.weapons.fx.ClientChannel;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;

/**
 * Java players must have the House of EL client pack. A few seconds after a non-Floodgate player joins, if their client
 * has not registered the House of EL weapon channel, they get a friendly message saying where to get it. Never kicks.
 */
public final class ModpackCheck implements Listener {
    private final Plugin plugin;
    private final WeaponSettings settings;
    private final PlatformService platforms;

    public ModpackCheck(Plugin plugin, WeaponSettings settings, PlatformService platforms) {
        this.plugin = plugin;
        this.settings = settings;
        this.platforms = platforms;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (!settings.modCheckEnabled) return;
        Player p = event.getPlayer();
        if (platforms.isBedrock(p)) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            ModCheck.Verdict v = ModCheck.decide(platforms.isBedrock(p), p.getListeningPluginChannels(), ClientChannel.CHANNEL);
            plugin.getLogger().info("[modcheck] " + p.getName() + ": " + v);
            if (v != ModCheck.Verdict.MISSING) return;
            Component msg = Component.text(ModCheck.message(settings.modCheckMessage, p.getName(), settings.modCheckUrl),
                    NamedTextColor.GOLD);
            if (!settings.modCheckUrl.isBlank()) msg = msg.clickEvent(ClickEvent.openUrl(settings.modCheckUrl));
            p.sendMessage(msg);
        }, settings.modCheckDelayTicks);
    }
}
