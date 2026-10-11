package com.houseofel.builder.gui;

import com.houseofel.builder.job.JobManager;
import com.houseofel.builder.job.PathfinderJobTask;
import com.houseofel.builder.npc.BuilderNpcService;
import com.houseofel.common.net.ChestPanelPayload;
import com.houseofel.common.net.GuiConstants;
import com.houseofel.core.gui.GuiCapabilityService;
import com.houseofel.core.gui.ScreenService;
import com.houseofel.core.gui.UiPath;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.block.DoubleChest;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The material checklist beside a road job's chest (Kyle, 2026-10-11): open one of the
 * chests a road is built from and a small House of EL panel shows each part —
 * [checkbox] [icon] in chest / still needed — kept live while the chest is open, gone when
 * it closes or the job ends. Players without the client mod (Bedrock, plain Java) get the
 * same list as a message when they open the chest.
 */
public final class ChestChecklist implements Listener {

    private static final long REFRESH_TICKS = 10;

    private final JobManager jobs;
    private final ScreenService screens;
    private final GuiCapabilityService capabilities;
    private final Map<UUID, PathfinderJobTask> viewing = new ConcurrentHashMap<>();

    public ChestChecklist(Plugin plugin, JobManager jobs, ScreenService screens, GuiCapabilityService capabilities) {
        this.jobs = jobs;
        this.screens = screens;
        this.capabilities = capabilities;
        Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, REFRESH_TICKS, REFRESH_TICKS);
    }

    @EventHandler(ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        PathfinderJobTask road = roadUsing(event.getInventory().getHolder());
        if (road == null) return;
        if (drawsPanel(player)) {
            viewing.put(player.getUniqueId(), road);
            screens.sendChestPanel(player, payload(road));
        } else {
            message(player, road);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (viewing.remove(event.getPlayer().getUniqueId()) != null && event.getPlayer() instanceof Player player) {
            screens.sendChestPanel(player, ChestPanelPayload.close());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        viewing.remove(event.getPlayer().getUniqueId());
    }

    /** Keeps open panels live (the player moves items, the Helper takes them) and closes them when the road ends. */
    private void refresh() {
        for (Map.Entry<UUID, PathfinderJobTask> e : viewing.entrySet()) {
            Player player = Bukkit.getPlayer(e.getKey());
            if (player == null) {
                viewing.remove(e.getKey());
                continue;
            }
            PathfinderJobTask road = e.getValue();
            if (jobs.find(road.npc().getId()) != road) {
                viewing.remove(e.getKey());
                screens.sendChestPanel(player, ChestPanelPayload.close());
                continue;
            }
            screens.sendChestPanel(player, payload(road));
        }
    }

    private boolean drawsPanel(Player player) {
        if (capabilities.getUiPath(player) != UiPath.MOD) return false;
        var mod = capabilities.getModCapability(player);
        return mod != null && mod.schemaVersion() >= GuiConstants.CHEST_PANEL_SCHEMA;
    }

    private PathfinderJobTask roadUsing(InventoryHolder holder) {
        List<Block> blocks = new ArrayList<>();
        if (holder instanceof Chest chest) blocks.add(chest.getBlock());
        if (holder instanceof DoubleChest pair) {
            if (pair.getLeftSide() instanceof Chest left) blocks.add(left.getBlock());
            if (pair.getRightSide() instanceof Chest right) blocks.add(right.getBlock());
        }
        if (blocks.isEmpty()) return null;
        for (PathfinderJobTask road : jobs.roadJobs()) {
            if (!road.usesRealMaterials()) continue;
            for (Block block : blocks) if (road.usesChest(block)) return road;
        }
        return null;
    }

    static ChestPanelPayload payload(PathfinderJobTask road) {
        List<ChestPanelPayload.Row> rows = new ArrayList<>();
        for (PathfinderJobTask.MaterialLine line : road.checklist()) {
            rows.add(new ChestPanelPayload.Row(line.icon().getKey().toString(), line.part().label(), line.have(), line.need()));
        }
        return new ChestPanelPayload(true, BuilderNpcService.baseNameOf(road.npc()) + "'s road", rows);
    }

    private static void message(Player player, PathfinderJobTask road) {
        player.sendMessage(Component.text(BuilderNpcService.baseNameOf(road.npc()) + "'s road — materials (in chest / still needed):",
                NamedTextColor.GOLD));
        for (PathfinderJobTask.MaterialLine line : road.checklist()) {
            player.sendMessage(Component.text(line.done() ? "  ✔ " : "  ✘ ", line.done() ? NamedTextColor.GREEN : NamedTextColor.RED)
                    .append(Component.text(line.part().label() + ": ", NamedTextColor.WHITE))
                    .append(Component.text(line.have() + " / " + line.need(), NamedTextColor.GRAY)));
        }
    }
}
