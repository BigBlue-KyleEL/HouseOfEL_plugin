package com.houseofel.travel;

import com.houseofel.travel.logic.RestorePolicy;
import com.houseofel.travel.logic.TravelSettings;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * HEL-Travel: the Waystone Travel Cinematic (vault: "Waystone Travel Cinematic (decided 2026-11-05)").
 * Every pkWaystones teleport becomes a GTA-style sky swoop for the traveller: lift above the origin, glide to the
 * destination (fading to black mid-flight for other dimensions / very long trips), dive, hand back. No client mods,
 * no skip. Commands: /heltravel always; also /hel travel when the installed HEL-Core has the sub-command registry
 * (looked up by reflection, see {@link CoreHook}; older HEL-Core builds lack it).
 */
public final class HELTravel extends JavaPlugin {
    private TravelService service;
    private Plugin core;
    private boolean coreRegistered;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        InFlightStore store = new InFlightStore(getDataFolder().toPath(), getLogger());
        service = new TravelService(this, store, readSettings());

        // stray cameras can only exist if a previous instance died without disabling (they are non-persistent)
        getServer().getWorlds().forEach(w -> w.getEntities().stream()
                .filter(e -> e.getScoreboardTags().contains(JavaCamera.CAMERA_TAG)).forEach(Entity::remove));

        getServer().getPluginManager().registerEvents(new TravelListener(this, service), this);
        TravelCommand command = new TravelCommand(this, service);
        PluginCommand standalone = getCommand("heltravel");
        if (standalone != null) {
            standalone.setExecutor(command);
            standalone.setTabCompleter(command);
        }
        core = getServer().getPluginManager().getPlugin("HEL-Core");
        coreRegistered = CoreHook.register(core, "travel", command, getLogger());

        // a /reload or a crash while someone was mid-swoop: put them back now
        for (Player p : getServer().getOnlinePlayers()) if (store.has(p.getUniqueId())) service.recover(p);

        getServer().getScheduler().runTaskTimer(this, service::tick, 1L, 1L);
        getLogger().info("HEL-Travel enabled (" + (service.settings().enabled() ? "swoop on" : "swoop OFF")
                + ", Geyser camera " + (getServer().getPluginManager().isPluginEnabled("Geyser-Spigot")
                ? "available" : "not loaded") + ", commands: /heltravel" + (coreRegistered ? " + /hel travel" : "")
                + "). Pending in-flight markers: " + store.all().size() + ".");
    }

    @Override
    public void onDisable() {
        if (service != null) service.finishAll(RestorePolicy.Reason.DISABLE);
        if (coreRegistered) CoreHook.unregister(core, "travel", getLogger());
        coreRegistered = false;
    }

    void reloadSettings() {
        reloadConfig();
        service.settings(readSettings());
    }

    private TravelSettings readSettings() {
        FileConfiguration cfg = getConfig();
        return TravelSettings.from(path -> {
            Object v = cfg.get(path);
            return v instanceof ConfigurationSection ? null : v;
        });
    }
}
