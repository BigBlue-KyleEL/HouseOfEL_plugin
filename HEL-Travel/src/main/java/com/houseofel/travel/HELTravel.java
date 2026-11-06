package com.houseofel.travel;

import com.houseofel.travel.logic.GtpProtocol;
import com.houseofel.travel.logic.TravelSettings;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * HEL-Travel: a thin Paper-side bridge for the Grand Teleport (GTP) client mod. GTP plays a GTA-style swoop on the
 * client, but only for teleports its own (Fabric-only) server half wraps. This plugin wraps pkWaystones teleports
 * the same way: a Java player with GTP gets the swoop and lands on the client's ack; everyone else (no GTP,
 * Bedrock, groups with a vehicle or leashed companion) teleports instantly as before.
 * Commands: /heltravel always; also /hel travel when the installed HEL-Core has the sub-command registry
 * (looked up by reflection, see {@link CoreHook}; older HEL-Core builds lack it).
 */
public final class HELTravel extends JavaPlugin {
    private GtpBridge bridge;
    private Plugin core;
    private boolean coreRegistered;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        BedrockCheck bedrock = new BedrockCheck(getLogger());
        bridge = new GtpBridge(this, bedrock, readSettings());
        bridge.register();
        getServer().getPluginManager().registerEvents(new TravelListener(bridge), this);

        TravelCommand command = new TravelCommand(this, bridge);
        PluginCommand standalone = getCommand("heltravel");
        if (standalone != null) {
            standalone.setExecutor(command);
            standalone.setTabCompleter(command);
        }
        core = getServer().getPluginManager().getPlugin("HEL-Core");
        coreRegistered = CoreHook.register(core, "travel", command, getLogger());

        getServer().getScheduler().runTaskTimer(this, bridge::tick, 1L, 1L);
        TravelSettings s = bridge.settings();
        getLogger().info("HEL-Travel enabled: GTP bridge " + (s.enabled() ? "on" : "OFF") + ", ack timeout "
                + s.ackTimeoutTicks() + " ticks, Bedrock check via " + bedrock.sources() + ", channels "
                + GtpProtocol.START + " (out), " + GtpProtocol.ACK + " + " + GtpProtocol.BYPASS + " (in), commands: "
                + "/heltravel" + (coreRegistered ? " + /hel travel" : "") + ".");
    }

    @Override
    public void onDisable() {
        if (bridge != null) {
            bridge.deliverAll();
            bridge.unregister();
        }
        if (coreRegistered) CoreHook.unregister(core, "travel", getLogger());
        coreRegistered = false;
    }

    void reloadSettings() {
        reloadConfig();
        bridge.settings(readSettings());
    }

    private TravelSettings readSettings() {
        FileConfiguration cfg = getConfig();
        return TravelSettings.from(path -> {
            Object v = cfg.get(path);
            return v instanceof ConfigurationSection ? null : v;
        });
    }
}
