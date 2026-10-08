package com.houseofel.builder.stakeout;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Owns every open {@link StakeOutPreview}: one shared tick task while any are open (none
 * otherwise), viewer bookkeeping when players leave, and closing them all on shutdown so
 * no ghost blocks outlive the plugin. Jobs open a preview here and close it when done.
 */
public final class StakeOutPreviews implements Listener {

    private final Plugin plugin;
    private final Set<StakeOutPreview> open = new LinkedHashSet<>();
    private BukkitTask task;
    private long tick;

    public StakeOutPreviews(Plugin plugin) {
        this.plugin = plugin;
    }

    public StakeOutPreview open(World world, List<StakeOutPreview.Stake> line,
                                List<StakeOutPreview.Stake> outline, StakeOutPreview.Look look) {
        StakeOutPreview preview = new StakeOutPreview(this, world, line, outline, look, tick);
        open.add(preview);
        if (task == null) task = Bukkit.getScheduler().runTaskTimer(plugin, this::tickAll, 0L, 1L);
        preview.tick(tick); // show it straight away rather than on the next period
        return preview;
    }

    public void closeAll() {
        for (StakeOutPreview preview : new ArrayList<>(open)) preview.close();
    }

    void closed(StakeOutPreview preview) {
        open.remove(preview);
        if (open.isEmpty() && task != null) {
            task.cancel();
            task = null;
        }
    }

    private void tickAll() {
        tick++;
        for (StakeOutPreview preview : new ArrayList<>(open)) preview.tick(tick);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        for (StakeOutPreview preview : open) preview.forget(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        for (StakeOutPreview preview : open) preview.forget(event.getPlayer().getUniqueId());
    }
}
