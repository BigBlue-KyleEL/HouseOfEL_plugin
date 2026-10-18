package com.houseofel.blueprint;

import org.geysermc.floodgate.api.FloodgateApi;

import java.util.UUID;

/** Kept in its own class so FloodgateApi is only loaded when the floodgate plugin is present. */
final class FloodgateCheck {

    private FloodgateCheck() {
    }

    static boolean isBedrock(UUID player) {
        return FloodgateApi.getInstance().isFloodgatePlayer(player);
    }
}
