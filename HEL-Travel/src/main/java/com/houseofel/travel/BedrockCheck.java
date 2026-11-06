package com.houseofel.travel;

import java.lang.reflect.Method;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * "Is this a Bedrock (Floodgate/Geyser) player?", asked by reflection so HEL-Travel needs neither API at compile
 * time and loads without either plugin. Floodgate first (live's auth path), Geyser second. Bedrock clients never
 * register GTP's channel anyway, so this is a second guard, not the only one.
 */
final class BedrockCheck {
    private final Logger log;
    private Object floodgate;
    private Method isFloodgatePlayer;
    private Object geyser;
    private Method isBedrockPlayer;
    private boolean warned;

    BedrockCheck(Logger log) {
        this.log = log;
        try {
            Class<?> api = Class.forName("org.geysermc.floodgate.api.FloodgateApi");
            floodgate = api.getMethod("getInstance").invoke(null);
            isFloodgatePlayer = api.getMethod("isFloodgatePlayer", UUID.class);
        } catch (Throwable ignored) {
            floodgate = null;
        }
        try {
            Class<?> api = Class.forName("org.geysermc.geyser.api.GeyserApi");
            geyser = api.getMethod("api").invoke(null);
            isBedrockPlayer = api.getMethod("isBedrockPlayer", UUID.class);
        } catch (Throwable ignored) {
            geyser = null;
        }
    }

    String sources() {
        if (floodgate != null && geyser != null) return "Floodgate + Geyser";
        if (floodgate != null) return "Floodgate";
        if (geyser != null) return "Geyser";
        return "none";
    }

    boolean isBedrock(UUID id) {
        return ask(floodgate, isFloodgatePlayer, id) || ask(geyser, isBedrockPlayer, id);
    }

    private boolean ask(Object api, Method m, UUID id) {
        if (api == null || m == null) return false;
        try {
            return Boolean.TRUE.equals(m.invoke(api, id));
        } catch (Throwable t) {
            if (!warned) {
                warned = true;
                log.log(Level.WARNING, "Bedrock check failed (treating as Java): " + t, t);
            }
            return false;
        }
    }
}
