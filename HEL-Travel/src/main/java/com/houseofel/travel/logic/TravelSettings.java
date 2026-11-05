package com.houseofel.travel.logic;

import java.util.function.Function;

/**
 * Everything config.yml can tune. Built from a plain path lookup so tests (and the plugin) share one reader;
 * a missing or wrong-typed value falls back to the default.
 */
public record TravelSettings(
        boolean enabled,
        // detection
        String waystoneTag, double minDistance, boolean skipInVehicle,
        // heights
        double liftAboveTerrain, int terrainRadius, double minRiseAboveEyes, double liftBackBlocks,
        double diveBackBlocks, double ceilingWorldLift, double cruisePitch,
        // durations
        double liftSeconds, double diveSeconds, double travelMinSeconds, double travelMaxSeconds,
        double travelBlocksPerSecond, double preloadTimeoutSeconds, int preloadRadiusChunks,
        // fade (long trips and other dimensions)
        double maxDirectDistance, double glideOutSeconds, double glideOutBlocks, double approachSeconds,
        double approachBlocks, double fadeInSeconds, double holdSeconds, double crossDimensionHoldSeconds,
        double fadeOutSeconds,
        // platform
        int javaInterpolationTicks, int javaHandbackBlindTicks, String bedrockEaseType, double bedrockBodyOffset,
        boolean bedrockHandbackFade,
        // arrival
        boolean particles, boolean sounds, boolean title) {

    public static TravelSettings defaults() {
        return from(path -> null);
    }

    public static TravelSettings from(Function<String, Object> cfg) {
        Reader r = new Reader(cfg);
        return new TravelSettings(
                r.bool("enabled", true),
                r.str("detection.waystone-tag", "pk.current.player"),
                r.num("detection.min-distance", 0),
                r.bool("detection.skip-when-in-vehicle", true),
                r.num("heights.lift-above-terrain", 40),
                (int) r.num("heights.terrain-radius", 6),
                r.num("heights.min-rise-above-eyes", 12),
                r.num("heights.lift-back-blocks", 8),
                r.num("heights.dive-back-blocks", 14),
                r.num("heights.ceiling-world-lift", 10),
                r.num("heights.cruise-pitch", 30),
                r.num("durations.lift-seconds", 1.75),
                r.num("durations.dive-seconds", 1.75),
                r.num("durations.travel-min-seconds", 2.5),
                r.num("durations.travel-max-seconds", 6.0),
                r.num("durations.travel-blocks-per-second", 80),
                r.num("durations.preload-timeout-seconds", 4),
                (int) r.num("durations.preload-radius-chunks", 3),
                r.num("fade.max-direct-distance", 600),
                r.num("fade.glide-out-seconds", 1.5),
                r.num("fade.glide-out-blocks", 40),
                r.num("fade.approach-seconds", 2.0),
                r.num("fade.approach-blocks", 50),
                r.num("fade.fade-in-seconds", 0.5),
                r.num("fade.hold-seconds", 0.75),
                r.num("fade.cross-dimension-hold-seconds", 2.0),
                r.num("fade.fade-out-seconds", 0.6),
                (int) r.num("java.camera-interpolation-ticks", 2),
                (int) r.num("java.handback-blind-ticks", 0),
                r.str("bedrock.ease-type", "EASE_IN_OUT_SINE"),
                r.num("bedrock.body-offset-above-camera", 6),
                r.bool("bedrock.handback-fade", true),
                r.bool("arrival.particles", true),
                r.bool("arrival.sounds", true),
                r.bool("arrival.title", true));
    }

    public static int ticks(double seconds) {
        return Math.max(1, (int) Math.round(seconds * 20.0));
    }

    private record Reader(Function<String, Object> cfg) {
        double num(String path, double def) {
            Object v = cfg.apply(path);
            return v instanceof Number n && Double.isFinite(n.doubleValue()) ? n.doubleValue() : def;
        }

        boolean bool(String path, boolean def) {
            Object v = cfg.apply(path);
            return v instanceof Boolean b ? b : def;
        }

        String str(String path, String def) {
            Object v = cfg.apply(path);
            return v instanceof String s && !s.isBlank() ? s : def;
        }
    }
}
