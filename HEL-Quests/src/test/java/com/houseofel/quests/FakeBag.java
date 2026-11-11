package com.houseofel.quests;

import com.houseofel.quests.engine.ItemBag;
import com.houseofel.quests.model.RewardItem;
import org.bukkit.Material;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** In-memory inventory for engine tests. */
final class FakeBag implements ItemBag {

    final Map<Material, Integer> items = new EnumMap<>(Material.class);
    final List<RewardItem> received = new ArrayList<>();
    int giveCalls;

    FakeBag with(Material m, int n) {
        items.merge(m, n, Integer::sum);
        return this;
    }

    @Override
    public int count(Material item) {
        return items.getOrDefault(item, 0);
    }

    @Override
    public void take(Material item, int amount) {
        int left = count(item) - amount;
        if (left < 0) throw new AssertionError("took more " + item + " than the player had");
        items.put(item, left);
    }

    @Override
    public void give(List<RewardItem> rewards) {
        giveCalls++;
        received.addAll(rewards);
        for (RewardItem r : rewards) with(r.item(), r.amount());
    }
}
