package com.houseofel.weapons;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Equippable;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/**
 * Hidden feature: <b>Glowing Elytra</b> (kit 2026-10-11, his "I hope my elytra glows blue~"): while Aura Mode is on, the
 * elytra he wears shows turquoise wings (Java: the weapons pack's equipment asset hel_weapons:glowing_elytra; crisp
 * teal bands, no actual glow). Back to normal wings when Aura Mode ends, he takes it off, or leaves. Bedrock viewers
 * still see normal wings (Geyser doesn't carry equipment assets).
 */
public final class GlowingElytra implements Listener {
    static final Key ASSET = Key.key("hel_weapons", "glowing_elytra");

    private final boolean enabled;
    private final DuckyLeek leek;

    public GlowingElytra(Plugin plugin, boolean enabled, DuckyLeek leek) {
        this.enabled = enabled;
        this.leek = leek;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 10L);
    }

    private void tick() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            boolean on = enabled && leek.aura(p);
            ItemStack chest = p.getInventory().getChestplate();
            if (chest == null || chest.getType() != Material.ELYTRA) continue;
            if (on != glowing(chest)) {
                set(chest, on);
                p.getInventory().setChestplate(chest);
            }
        }
        // glowing elytras that are no longer worn by someone in Aura Mode go back in the inventory scan below
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (enabled && leek.aura(p)) continue;
            for (ItemStack it : p.getInventory().getStorageContents()) if (it != null && glowing(it)) set(it, false);
        }
    }

    static boolean glowing(ItemStack stack) {
        Equippable e = stack.getData(DataComponentTypes.EQUIPPABLE);
        return e != null && ASSET.equals(e.assetId());
    }

    /** On: the turquoise wings asset. Off: the elytra's own default component back. */
    static void set(ItemStack stack, boolean on) {
        if (on) {
            Equippable e = stack.getData(DataComponentTypes.EQUIPPABLE);
            if (e == null) return;
            stack.setData(DataComponentTypes.EQUIPPABLE, e.toBuilder().assetId(ASSET).build());
        } else {
            stack.resetData(DataComponentTypes.EQUIPPABLE);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        ItemStack chest = event.getPlayer().getInventory().getChestplate();
        if (chest != null && glowing(chest)) {
            set(chest, false);
            event.getPlayer().getInventory().setChestplate(chest);
        }
    }
}
