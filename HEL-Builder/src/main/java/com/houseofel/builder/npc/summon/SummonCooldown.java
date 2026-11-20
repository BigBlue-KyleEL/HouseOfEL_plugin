package com.houseofel.builder.npc.summon;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/** Per-player cooldown between summons. The clock is injectable so tests don't sleep. */
public final class SummonCooldown {

    private final Map<UUID, Long> lastUse = new ConcurrentHashMap<>();
    private final LongSupplier clockMillis;

    public SummonCooldown() {
        this(System::currentTimeMillis);
    }

    public SummonCooldown(LongSupplier clockMillis) {
        this.clockMillis = clockMillis;
    }

    /** True (and the cooldown restarts) if the player may summon now; false while still cooling down. */
    public boolean tryUse(UUID player, long cooldownMillis) {
        long now = clockMillis.getAsLong();
        Long last = lastUse.get(player);
        if (last != null && now - last < cooldownMillis) return false;
        lastUse.put(player, now);
        return true;
    }

    public void forget(UUID player) {
        lastUse.remove(player);
    }
}
