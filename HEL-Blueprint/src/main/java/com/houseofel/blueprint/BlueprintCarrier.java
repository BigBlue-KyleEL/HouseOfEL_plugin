package com.houseofel.blueprint;

import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.Plugin;

import java.util.UUID;

/**
 * The single Java-side entity that Bedrock players see as houseofel:blueprint.
 *
 * A text_display, because Geyser drops item_display/block_display before its Entity API sees them
 * (weapon-visuals spike, 2026-10-11). Empty text and a transparent background, hidden by default and
 * shown only to Bedrock players, so Java players never get it at all. Non-persistent, so a crash or
 * removed plugin never leaves one behind; a plugin chunk ticket keeps its chunk loaded so it isn't
 * discarded while the tile is active.
 */
final class BlueprintCarrier {

    static final String TAG = "hel_blueprint_carrier";

    private final Plugin plugin;
    private TextDisplay entity;
    private World ticketWorld;
    private int ticketX;
    private int ticketZ;

    BlueprintCarrier(Plugin plugin) {
        this.plugin = plugin;
    }

    TextDisplay entity() {
        return entity;
    }

    boolean isAliveIn(World world) {
        return entity != null && entity.isValid() && entity.getWorld().equals(world);
    }

    /** Spawns hidden from everyone; call {@link #showTo} for Bedrock players once active.json names it. */
    TextDisplay spawn(Tile tile, World world) {
        remove();
        Location at = new Location(world, tile.centreX(), tile.centreY(), tile.centreZ());
        ticketWorld = world;
        ticketX = at.getBlockX() >> 4;
        ticketZ = at.getBlockZ() >> 4;
        world.addPluginChunkTicket(ticketX, ticketZ, plugin);
        world.getChunkAt(ticketX, ticketZ);
        entity = world.spawn(at, TextDisplay.class, d -> {
            d.setVisibleByDefault(false);
            d.setPersistent(false);
            d.addScoreboardTag(TAG);
            d.text(Component.empty());
            d.setDefaultBackground(false);
            d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            d.setShadowed(false);
            d.setSilent(true);
            d.setInvulnerable(true);
        });
        return entity;
    }

    void showTo(Player player) {
        if (entity != null && entity.isValid()) {
            player.showEntity(plugin, entity);
        }
    }

    UUID uuid() {
        return entity == null ? null : entity.getUniqueId();
    }

    void remove() {
        if (entity != null) {
            entity.remove();
            entity = null;
        }
        if (ticketWorld != null) {
            ticketWorld.removePluginChunkTicket(ticketX, ticketZ, plugin);
            ticketWorld = null;
        }
    }
}
