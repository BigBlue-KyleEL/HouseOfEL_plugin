package com.houseofel.blueprint;

import org.geysermc.floodgate.api.FloodgateApi;
import org.geysermc.floodgate.api.player.FloodgatePlayer;
import org.geysermc.floodgate.util.DeviceOs;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** Kept in its own class so FloodgateApi is only loaded when the floodgate plugin is present. */
final class FloodgateCheck {

    private FloodgateCheck() {
    }

    static boolean isBedrock(UUID player) {
        return FloodgateApi.getInstance().isFloodgatePlayer(player);
    }

    /** Whether this is a Bedrock player the rule doesn't skip. */
    static boolean seesBlueprints(UUID player, SkipRule skip) {
        FloodgatePlayer fp = FloodgateApi.getInstance().getPlayer(player);
        return fp != null && !skip.skips(names(fp.getDeviceOs()), fp.getUsername());
    }

    static List<String> names(DeviceOs device) {
        return List.of(device.name(), device.toString());
    }

    static List<String> allDeviceNames() {
        return Arrays.stream(DeviceOs.values()).flatMap(d -> names(d).stream()).toList();
    }
}
