package com.houseofel.quests.engine;

import com.houseofel.quests.model.RewardItem;
import org.bukkit.Material;

import java.util.List;

/** The player's inventory as the engine sees it, so the engine can be tested without a server. */
public interface ItemBag {

    int count(Material item);

    /** Removes exactly {@code amount}; only called after {@link #count} said there are enough. */
    void take(Material item, int amount);

    /** Hands over rewards; anything that doesn't fit must still reach the player (e.g. dropped at their feet). */
    void give(List<RewardItem> rewards);
}
