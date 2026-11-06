package com.houseofel.weapons.engine;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Every tunable number of the weapon engine and Reaping Arc (config.yml; defaults here match the shipped file). */
public final class WeaponSettings {

    /** One hit of the Reaping Arc combo. Slash = which approved slash pose (1 forehand right->left, 2 backhand). */
    public record ComboHit(double damage, boolean knockback, String javaClip, String bedrockClip, int javaSlash,
                           int bedrockSlash) {
    }

    // Reaping Arc
    public final List<ComboHit> hits;
    /** False = Bedrock hit 2 goes back to Kyle's single right->left clip instead of the mirrored swing_left draft. */
    public final boolean bedrockLeftSwing;
    public final long comboResetMs;
    public final double reachNormal, reachEclipse, arcDegrees, below, above, hug;
    public final double eclipseDamageMultiplier;
    public final double knockbackHorizontal, knockbackVertical;
    /** Hit 2's wind-gust look and sound (Kyle 2026-11-05: "lessen the explosion effect"). */
    public final String gustParticle;
    public final int gustCount;
    public final double gustVolume;
    public final int umbraMax;
    /** Umbra per swing that hits anything + per mob it hits, for each form (Kyle 2026-11-05: Eclipse refills 0.5 per mob). */
    public final double umbraNormalPerSwing, umbraNormalPerMob, umbraEclipsePerSwing, umbraEclipsePerMob;
    /** At most this many mobs count toward Umbra per swing, in both forms; 0 or less = no cap. */
    public final int umbraMaxMobsPerSwing;
    public final boolean umbraActionBar, bedrockUmbraHud;
    public final long bedrockHudHiddenResendMs;
    public final boolean eclipseAuto;
    public final double eclipseDrainPerSecond;
    public final boolean includePassive;
    public final Set<String> neutralTypes;
    public final String protectedTag;

    // swings, input, timing
    public final long javaSwingMs, bedrockSwingMs;
    public final long javaDedupeMs, bedrockDedupeMs, ignoreAfterUseMs;
    public final HitTiming javaAttacker, bedrockAttacker;

    // effects
    public final int maxEffectsPerPlayer, maxEffectsServer;
    public final double viewRange, javaArcReach;
    public final long ribbonAfterSmearTicks;
    public final boolean hitSparks;
    /** Bedrock hit spark size: small (the first version), medium or large. Picks a particle from the Bedrock pack. */
    public final String bedrockSparkSize;

    // Eclipse transform (test command)
    public final double transformAoeDamage, transformAoeRadius;
    public final long transformReleaseTicks;

    // third-person animation state machine
    public final long tpDrawMs, tpSheatheMs, tpCalmMs, tpResendMs;

    // modpack check
    public final boolean modCheckEnabled;
    public final long modCheckDelayTicks;
    public final String modCheckMessage, modCheckUrl;

    public WeaponSettings(ConfigSource c) {
        bedrockLeftSwing = c.getBoolean("reaping-arc.bedrock-left-swing", true);
        List<ComboHit> h = new ArrayList<>();
        for (Map<String, Object> m : c.getMapList("reaping-arc.hits")) {
            ConfigSource e = ConfigSource.of(m);
            h.add(new ComboHit(e.getDouble("damage", 7), e.getBoolean("knockback", false),
                    e.getString("java-clip", "swing_right"), bedrockClip(e.getString("bedrock-clip", "swing")),
                    e.getInt("java-slash", 1), e.getInt("bedrock-slash", 1)));
        }
        if (h.isEmpty()) {
            h.add(new ComboHit(7, false, "swing_right", "swing", 1, 1));
            h.add(new ComboHit(9, true, "swing_left", bedrockClip("swing_left"), 2, 2));
        }
        hits = List.copyOf(h);
        comboResetMs = c.getLong("reaping-arc.combo-reset-ms", 1500);
        reachNormal = c.getDouble("reaping-arc.reach.normal", 3.5);
        reachEclipse = c.getDouble("reaping-arc.reach.eclipse", 3.5);
        arcDegrees = c.getDouble("reaping-arc.arc-degrees", 180);
        below = c.getDouble("reaping-arc.height-below-eye", 2.6);
        above = c.getDouble("reaping-arc.height-above-eye", 1.8);
        hug = c.getDouble("reaping-arc.hug-distance", 0.8);
        eclipseDamageMultiplier = c.getDouble("reaping-arc.eclipse-damage-multiplier", 1.0);
        knockbackHorizontal = c.getDouble("reaping-arc.knockback.horizontal", 0.52);
        knockbackVertical = c.getDouble("reaping-arc.knockback.vertical", 0.35);
        gustParticle = c.getString("reaping-arc.gust.particle", "SMALL_GUST");
        gustCount = c.getInt("reaping-arc.gust.count", 1);
        gustVolume = c.getDouble("reaping-arc.gust.volume", 0.4);
        umbraMax = c.getInt("umbra.max", 100);
        umbraNormalPerSwing = c.getDouble("umbra.normal.per-swing", 0);
        umbraNormalPerMob = c.getDouble("umbra.normal.per-mob", 4);
        umbraEclipsePerSwing = c.getDouble("umbra.eclipse.per-swing", 0);
        umbraEclipsePerMob = c.getDouble("umbra.eclipse.per-mob", 0.5);
        umbraMaxMobsPerSwing = c.getInt("umbra.max-mobs-per-swing", 3);
        umbraActionBar = c.getBoolean("umbra.action-bar", true);
        bedrockUmbraHud = c.getBoolean("umbra.bedrock-hud", true);
        bedrockHudHiddenResendMs = c.getLong("umbra.bedrock-hud-hidden-resend-seconds", 30) * 1000;
        eclipseAuto = c.getBoolean("eclipse-form.auto-at-max", true);
        eclipseDrainPerSecond = c.getDouble("eclipse-form.drain-per-second", 2);
        includePassive = c.getBoolean("targets.include-passive", false);
        neutralTypes = Set.copyOf(c.getStringList("targets.neutral-types", List.of(
                "BEE", "WOLF", "LLAMA", "TRADER_LLAMA", "PANDA", "POLAR_BEAR", "DOLPHIN", "GOAT", "ENDERMAN",
                "ZOMBIFIED_PIGLIN", "PIGLIN", "SPIDER", "CAVE_SPIDER")));
        protectedTag = c.getString("targets.protected-tag", "hel_weapons_protected");

        javaSwingMs = c.getLong("swing-length-ms.java", 1500);
        bedrockSwingMs = c.getLong("swing-length-ms.bedrock", 690);
        javaDedupeMs = c.getLong("input.swing-dedupe-ms.java", 150);
        bedrockDedupeMs = c.getLong("input.swing-dedupe-ms.bedrock", 250);
        ignoreAfterUseMs = c.getLong("input.ignore-swing-after-use-ms", 250);
        javaAttacker = timing(c, "timing.java-attacker", 500, 500, 500, 300);
        bedrockAttacker = timing(c, "timing.bedrock-attacker", 400, 300, 0, 300);

        maxEffectsPerPlayer = c.getInt("effects.max-per-player", 3);
        maxEffectsServer = c.getInt("effects.max-server", 24);
        viewRange = c.getDouble("effects.view-range", 48);
        javaArcReach = c.getDouble("effects.java-slash-reach-scale", 1.3);
        ribbonAfterSmearTicks = c.getLong("effects.ribbon-after-smear-ticks", 1);
        hitSparks = c.getBoolean("effects.hit-sparks", true);
        bedrockSparkSize = c.getString("effects.bedrock-hit-spark-size", "large");

        transformAoeDamage = c.getDouble("eclipse-transform.aoe-damage", 5);
        transformAoeRadius = c.getDouble("eclipse-transform.aoe-radius", 9.2);
        transformReleaseTicks = c.getLong("eclipse-transform.release-ticks", 41);

        tpDrawMs = c.getLong("third-person.draw-ms", 900);
        tpSheatheMs = c.getLong("third-person.sheathe-ms", 900);
        tpCalmMs = c.getLong("third-person.calm-ms", 6000);
        tpResendMs = c.getLong("third-person.resend-ms", 2000);

        modCheckEnabled = c.getBoolean("modpack-check.enabled", true);
        modCheckDelayTicks = Math.round(c.getDouble("modpack-check.delay-seconds", 8) * 20);
        modCheckMessage = c.getString("modpack-check.message",
                "Hi {player}! House of EL needs its Java client pack to show weapons and their animations. "
                        + "Get it here: {url} (open it in the Modrinth App, then play from that profile).");
        modCheckUrl = c.getString("modpack-check.download-url", "");
    }

    private String bedrockClip(String clip) {
        return !bedrockLeftSwing && clip.equals("swing_left") ? "swing" : clip;
    }

    /** The Bedrock pack particle for a hit spark at the configured size. */
    public String bedrockSparkId(boolean eclipse) {
        String suffix = switch (bedrockSparkSize.toLowerCase(java.util.Locale.ROOT)) {
            case "small" -> "";
            case "medium" -> "_m";
            default -> "_l";
        };
        return (eclipse ? "hel_weapons:hit_spark_e" : "hel_weapons:hit_spark") + suffix;
    }

    private static HitTiming timing(ConfigSource c, String base, long dmg, long sound, long javaSlash, long bedrockSlash) {
        return new HitTiming(c.getLong(base + ".damage-ms", dmg), c.getLong(base + ".sound-ms", sound),
                c.getLong(base + ".java-viewer-slash-ms", javaSlash), c.getLong(base + ".bedrock-viewer-slash-ms", bedrockSlash));
    }

    public HitTiming timing(Platform attacker) {
        return attacker == Platform.JAVA ? javaAttacker : bedrockAttacker;
    }

    public long swingMs(Platform attacker) {
        return attacker == Platform.JAVA ? javaSwingMs : bedrockSwingMs;
    }

    public long dedupeMs(Platform attacker) {
        return attacker == Platform.JAVA ? javaDedupeMs : bedrockDedupeMs;
    }

    /** Combo hit 1..n (clamped). */
    public ComboHit hit(int step) {
        return hits.get(Math.max(1, Math.min(hits.size(), step)) - 1);
    }

    public double damage(int step, boolean eclipse) {
        return hit(step).damage() * (eclipse ? eclipseDamageMultiplier : 1.0);
    }

    /** Umbra a swing that hit {@code mobsHit} mobs earns in this form. */
    public double umbraGain(int mobsHit, boolean eclipse) {
        return EclipseRules.swingGain(mobsHit, umbraMaxMobsPerSwing, eclipse ? umbraEclipsePerSwing : umbraNormalPerSwing,
                eclipse ? umbraEclipsePerMob : umbraNormalPerMob);
    }

    public double reach(boolean eclipse) {
        return eclipse ? reachEclipse : reachNormal;
    }
}
