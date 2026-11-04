package com.houseofel.weapons.engine;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Limits how many swing effects are alive at once, per player and server-wide (extra swings just skip the effect). */
public final class EffectCap {
    private final Map<UUID, Integer> perPlayer = new HashMap<>();
    private int server;

    public synchronized boolean tryAcquire(UUID player, int maxPerPlayer, int maxServer) {
        if (server >= maxServer || perPlayer.getOrDefault(player, 0) >= maxPerPlayer) return false;
        perPlayer.merge(player, 1, Integer::sum);
        server++;
        return true;
    }

    public synchronized void release(UUID player) {
        Integer n = perPlayer.get(player);
        if (n == null) return;
        if (n <= 1) perPlayer.remove(player);
        else perPlayer.put(player, n - 1);
        server = Math.max(0, server - 1);
    }

    public synchronized int active(UUID player) {
        return perPlayer.getOrDefault(player, 0);
    }

    public synchronized int activeServer() {
        return server;
    }
}
