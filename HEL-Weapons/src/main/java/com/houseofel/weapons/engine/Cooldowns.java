package com.houseofel.weapons.engine;

import java.util.HashMap;
import java.util.Map;

/** Per-player skill cooldowns, keyed by skill id. The normal attack has none; later skills use this. */
public final class Cooldowns {
    private final Map<String, Long> until = new HashMap<>();

    public boolean ready(String key, long now) {
        return remainingMs(key, now) == 0;
    }

    public long remainingMs(String key, long now) {
        Long u = until.get(key);
        return u == null ? 0 : Math.max(0, u - now);
    }

    public void start(String key, long now, long ms) {
        until.put(key, now + ms);
    }

    public void clear() {
        until.clear();
    }
}
