package com.houseofel.travel.logic;

import java.util.function.Function;

/**
 * Everything config.yml can tune. Built from a plain path lookup so tests (and the plugin) share one reader;
 * a missing or wrong-typed value falls back to the default.
 *
 * @param ackTimeoutTicks how long a held waystone teleport waits for the client's ack before it runs anyway
 *                        (default = GTP's own ACK_TIMEOUT_TICKS)
 */
public record TravelSettings(boolean enabled, int ackTimeoutTicks, boolean debugLogging) {

    public static TravelSettings defaults() {
        return from(path -> null);
    }

    public static TravelSettings from(Function<String, Object> cfg) {
        Object enabled = cfg.apply("enabled");
        Object timeout = cfg.apply("ack-timeout-ticks");
        Object debug = cfg.apply("debug-logging");
        int t = timeout instanceof Number n && n.doubleValue() >= 1 && n.doubleValue() <= 20 * 60 * 5
                ? n.intValue() : GtpProtocol.ACK_TIMEOUT_TICKS;
        return new TravelSettings(enabled instanceof Boolean b ? b : true, t,
                debug instanceof Boolean b ? b : false);
    }
}
