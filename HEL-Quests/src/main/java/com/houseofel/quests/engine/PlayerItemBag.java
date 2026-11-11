package com.houseofel.quests.engine;

import com.houseofel.quests.model.RewardItem;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.List;

/** {@link ItemBag} over a real player's inventory (main hand, hotbar, backpack; not armour). */
public final class PlayerItemBag implements ItemBag {

    private final Player player;

    public PlayerItemBag(Player player) {
        this.player = player;
    }

    @Override
    public int count(Material item) {
        int total = 0;
        for (ItemStack stack : player.getInventory().getStorageContents()) {
            if (stack != null && stack.getType() == item) total += stack.getAmount();
        }
        return total;
    }

    @Override
    public void take(Material item, int amount) {
        PlayerInventory inv = player.getInventory();
        ItemStack[] contents = inv.getStorageContents();
        int left = amount;
        for (int i = 0; i < contents.length && left > 0; i++) {
            ItemStack stack = contents[i];
            if (stack == null || stack.getType() != item) continue;
            int used = Math.min(left, stack.getAmount());
            left -= used;
            if (used == stack.getAmount()) contents[i] = null;
            else stack.setAmount(stack.getAmount() - used);
        }
        inv.setStorageContents(contents);
    }

    @Override
    public void give(List<RewardItem> rewards) {
        for (RewardItem r : rewards) {
            int left = r.amount();
            while (left > 0) {
                int n = Math.min(left, r.item().getMaxStackSize());
                left -= n;
                player.getInventory().addItem(new ItemStack(r.item(), n)).values()
                        .forEach(rest -> player.getWorld().dropItem(player.getLocation(), rest));
            }
        }
    }
}
