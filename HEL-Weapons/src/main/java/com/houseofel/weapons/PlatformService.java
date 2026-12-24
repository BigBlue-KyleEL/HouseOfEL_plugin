package com.houseofel.weapons;

import com.houseofel.weapons.engine.Platform;
import org.bukkit.entity.Player;
import org.geysermc.floodgate.api.FloodgateApi;

import java.util.UUID;

/** Java or Bedrock? Floodgate when installed; otherwise Floodgate's UUID shape (top 64 bits zero). */
public final class PlatformService {
    private boolean floodgate = true;
    /** Self-tests only: test players that are to be treated as Bedrock players. Always empty on live. */
    static final java.util.Set<UUID> PRETEND = java.util.concurrent.ConcurrentHashMap.newKeySet();

    public Platform of(Player p) {
        return isBedrock(p.getUniqueId()) ? Platform.BEDROCK : Platform.JAVA;
    }

    public boolean isBedrock(Player p) {
        return isBedrock(p.getUniqueId());
    }

    public boolean isBedrock(UUID id) {
        if (!PRETEND.isEmpty() && PRETEND.contains(id)) return true;
        if (floodgate) {
            try {
                return FloodgateApi.getInstance().isFloodgatePlayer(id);
            } catch (Throwable t) {   // Floodgate missing (NoClassDefFoundError) or not ready
                floodgate = false;
            }
        }
        return id.getMostSignificantBits() == 0;
    }
}
