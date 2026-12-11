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

    // Pact (Kyle 2026-11-06)
    public final double pactSingleShare, pactEclipsePool, pactRange, pactDamageTakenShare, pactMinHealth;
    public final double pactUmbraPerHp, pactEclipseRefillFraction;
    public final boolean pactRequireHeld;
    public final Set<String> pactExcludedCauses;
    public final long pactMenuCooldownMs, pactPulseMinMs;
    public final String pactAllyBoundMessage, pactAllyRemovedMessage, pactHolderBoundMessage, pactHolderRemovedMessage;
    /** Link marker (void cubes orbiting each covered ally). */
    public final boolean pactMarkerEnabled;
    public final int pactMarkerCubes, pactMarkerMaxPlayers;
    public final double pactMarkerHeight;
    public final boolean pactMarkerShowToSelf;
    /** Absorb pulse (pixels from the ally to her). */
    public final boolean pactPulseEnabled;
    public final long pactPulseTravelTicks;
    public final double pactPulseSpacing;
    public final int pactPulseMaxPoints;

    // Bedrock skill bar (PREVIEW, Kyle 2026-11-06): a drawn button selects a reserved hotbar slot
    public final boolean skillBarPreview;
    public final int skillBarVeilStepSlot;
    public final int skillBarReapersHookSlot, skillBarCrescentSlot;
    public final long skillBarDebounceMs;
    public final String skillBarVeilStepMessage;
    public final boolean bedrockScytheNoMining;
    public final boolean bedrockScytheHoldAttacks;

    // Veil Step (miriyoku's dash; Kyle 2026-11-06 starting values)
    public final boolean veilStepEnabled;
    public final double veilStepDistance, veilStepEclipseDistance;
    public final int veilStepDashTicks;
    public final long veilStepInvulnerableMs, veilStepCooldownMs;
    public final double veilStepMinMoved, veilStepEndCarry;
    public final double veilStepEclipseDamage, veilStepEclipseHitRadius;
    public final Set<String> veilStepExcludedCauses;
    public final boolean veilStepDenySound, veilStepBedrockHud;
    public final double veilStepTrailSpacing;
    /** First person (Kyle 2026-11-09: the dasher should see something too): pixel streaks around her view + a kick. */
    public final boolean veilStepFirstPersonStreaks;
    public final double veilStepShakeIntensity, veilStepShakeSeconds;

    // Reaper's Hook (miriyoku's grapple; Kyle 2026-11-21 starting values)
    public final boolean hookEnabled, hookAllies, hookDenySound, hookBedrockHud;
    public final double hookRange, hookEclipseRange, hookSpeed;
    public final long hookCooldownMs, hookMissCooldownMs;
    public final double hookPullSpeed, hookPullArrive, hookLedgeBoost;
    public final int hookPullMaxTicks, hookDragMaxTicks, hookEclipseClusterMax;
    public final double hookDragSpeed, hookDragHoldDistance, hookEclipseClusterRadius;
    public final double hookChainSpacing, hookLedgeForward;

    // Cleaving Crescent (miriyoku's thrown crescent; Kyle 2026-12-09 "Balanced" starting values)
    public final boolean crescentEnabled, crescentDenySound, crescentBedrockHud;
    public final double crescentRange, crescentSpeed, crescentHitSize, crescentDamage, crescentEclipseMultiplier;
    public final long crescentCooldownMs;
    public final int crescentShardCount, crescentShardWindowTicks, crescentShardFallTicks, crescentGroundMaxDown;
    public final double crescentShardRadius, crescentShardJitter, crescentShardDamage, crescentShardHitRadius,
            crescentShardDropHeight;
    public final double crescentCoilRadius, crescentCoilMaxSpeed, crescentCoilArrive;
    public final int crescentCoilTicks, crescentCoilCliffDrop;
    public final Set<String> crescentCoilBosses;
    /** Size of the flying slash ribbon (1 = a normal attack's slash) and of each shard's landing slash. */
    public final double crescentRibbonScale, crescentMarkScale;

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
        umbraEclipsePerMob = c.getDouble("umbra.eclipse.per-mob", 2);
        umbraMaxMobsPerSwing = c.getInt("umbra.max-mobs-per-swing", 0);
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

        pactSingleShare = c.getDouble("pact.single-share", 0.25);
        pactEclipsePool = c.getDouble("pact.eclipse-pool", 0.50);
        pactRange = c.getDouble("pact.range", 32);
        pactDamageTakenShare = c.getDouble("pact.damage-taken-share", 0.5);
        pactMinHealth = c.getDouble("pact.min-health", 4.0);
        pactUmbraPerHp = c.getDouble("pact.umbra-per-hp", 4);
        pactEclipseRefillFraction = fraction(c.get("pact.eclipse-refill-fraction"), 1.0 / 3);
        pactRequireHeld = c.getBoolean("pact.require-held", false);
        pactExcludedCauses = Set.copyOf(c.getStringList("pact.excluded-causes",
                List.of("VOID", "KILL", "SUICIDE", "STARVATION", "WORLD_BORDER")).stream()
                .map(s -> s.toUpperCase(java.util.Locale.ROOT)).toList());
        pactMenuCooldownMs = c.getLong("pact.menu-cooldown-ms", 1000);
        pactPulseMinMs = c.getLong("pact.pulse-min-ms", 250);
        pactAllyBoundMessage = c.getString("pact.messages.ally-bound", "{holder}'s Pact shields you.");
        pactAllyRemovedMessage = c.getString("pact.messages.ally-removed", "{holder}'s Pact no longer shields you.");
        pactHolderBoundMessage = c.getString("pact.messages.holder-bound", "Pact bound to {ally}.");
        pactHolderRemovedMessage = c.getString("pact.messages.holder-removed", "Pact removed.");
        pactMarkerEnabled = c.getBoolean("effects.pact-marker.enabled", true);
        pactMarkerCubes = Math.max(1, Math.min(6, c.getInt("effects.pact-marker.cubes", 6)));
        pactMarkerMaxPlayers = c.getInt("effects.pact-marker.max-players", 6);
        pactMarkerHeight = c.getDouble("effects.pact-marker.height", 1.0);
        pactMarkerShowToSelf = c.getBoolean("effects.pact-marker.show-to-self", true);
        pactPulseEnabled = c.getBoolean("effects.pact-pulse.enabled", true);
        pactPulseTravelTicks = Math.max(1, c.getLong("effects.pact-pulse.travel-ticks", 4));
        pactPulseSpacing = Math.max(0.25, c.getDouble("effects.pact-pulse.spacing", 1.0));
        pactPulseMaxPoints = Math.max(2, c.getInt("effects.pact-pulse.max-points", 24));

        skillBarPreview = c.getBoolean("skill-bar.preview", true);
        skillBarVeilStepSlot = c.getInt("skill-bar.veil-step-slot", 8);
        skillBarReapersHookSlot = c.getInt("skill-bar.reapers-hook-slot", 7);
        skillBarCrescentSlot = c.getInt("skill-bar.cleaving-crescent-slot", 9);
        skillBarDebounceMs = c.getLong("skill-bar.press-debounce-ms", 250);
        skillBarVeilStepMessage = c.getString("skill-bar.veil-step-message", "Veil Step button pressed");
        bedrockScytheNoMining = c.getBoolean("bedrock.scythe-no-mining", true);
        bedrockScytheHoldAttacks = c.getBoolean("bedrock.scythe-hold-attacks", true);

        veilStepEnabled = c.getBoolean("veil-step.enabled", true);
        veilStepDistance = c.getDouble("veil-step.distance", 7);
        veilStepEclipseDistance = c.getDouble("veil-step.eclipse-distance", 10);
        veilStepDashTicks = Math.max(1, c.getInt("veil-step.dash-ticks", 4));
        veilStepInvulnerableMs = c.getLong("veil-step.invulnerable-ms", 500);
        veilStepCooldownMs = c.getLong("veil-step.cooldown-ms", 5000);
        veilStepMinMoved = c.getDouble("veil-step.min-moved", 0.25);
        veilStepEndCarry = c.getDouble("veil-step.end-carry", 0.25);
        veilStepEclipseDamage = c.getDouble("veil-step.eclipse-damage", 6);
        veilStepEclipseHitRadius = c.getDouble("veil-step.eclipse-hit-radius", 0.8);
        veilStepExcludedCauses = Set.copyOf(c.getStringList("veil-step.invulnerable-except",
                List.of("VOID", "KILL", "SUICIDE", "WORLD_BORDER")).stream()
                .map(s -> s.toUpperCase(java.util.Locale.ROOT)).toList());
        veilStepDenySound = c.getBoolean("veil-step.deny-sound", true);
        veilStepBedrockHud = c.getBoolean("veil-step.bedrock-cooldown-on-button", true);
        veilStepTrailSpacing = Math.max(0.25, c.getDouble("veil-step.trail-spacing", 0.5));
        veilStepFirstPersonStreaks = c.getBoolean("veil-step.first-person.streaks", true);
        veilStepShakeIntensity = c.getDouble("veil-step.first-person.shake", 0.06);
        veilStepShakeSeconds = c.getDouble("veil-step.first-person.shake-seconds", 0.2);

        hookEnabled = c.getBoolean("reapers-hook.enabled", true);
        hookRange = c.getDouble("reapers-hook.range", 25);
        hookEclipseRange = c.getDouble("reapers-hook.eclipse-range", 25);
        hookSpeed = Math.max(0.5, c.getDouble("reapers-hook.chain-speed", 3.0));
        hookCooldownMs = c.getLong("reapers-hook.cooldown-ms", 8000);
        hookMissCooldownMs = c.getLong("reapers-hook.miss-cooldown-ms", 2000);
        hookAllies = c.getBoolean("reapers-hook.hook-allies", true);
        hookPullSpeed = c.getDouble("reapers-hook.pull-speed", 1.3);
        hookPullArrive = c.getDouble("reapers-hook.pull-arrive", 1.3);
        hookPullMaxTicks = Math.max(1, c.getInt("reapers-hook.pull-max-ticks", 40));
        hookLedgeBoost = c.getDouble("reapers-hook.ledge-boost", 0.62);
        hookDragSpeed = c.getDouble("reapers-hook.drag-speed", 1.2);
        hookDragHoldDistance = c.getDouble("reapers-hook.drag-hold-distance", 1.8);
        hookDragMaxTicks = Math.max(1, c.getInt("reapers-hook.drag-max-ticks", 40));
        hookEclipseClusterRadius = c.getDouble("reapers-hook.eclipse-cluster-radius", 4.0);
        hookEclipseClusterMax = Math.max(0, c.getInt("reapers-hook.eclipse-cluster-max", 6));
        hookChainSpacing = Math.max(0.5, Math.min(2.0, c.getDouble("reapers-hook.chain-segment", 2.0)));   // the chain art tiles 2 blocks
        hookLedgeForward = c.getDouble("reapers-hook.ledge-forward", 0.3);

        crescentEnabled = c.getBoolean("cleaving-crescent.enabled", true);
        crescentRange = c.getDouble("cleaving-crescent.range", 20);
        crescentSpeed = Math.max(0.2, c.getDouble("cleaving-crescent.speed", 1.2));
        crescentHitSize = Math.max(0, c.getDouble("cleaving-crescent.hit-size", 0.4));
        crescentDamage = c.getDouble("cleaving-crescent.damage", 8);
        crescentCooldownMs = c.getLong("cleaving-crescent.cooldown-ms", 7000);
        crescentEclipseMultiplier = c.getDouble("cleaving-crescent.eclipse-damage-multiplier", 1.0);
        crescentShardCount = Math.max(0, c.getInt("cleaving-crescent.shards.count", 5));
        crescentShardRadius = c.getDouble("cleaving-crescent.shards.radius", 3);
        crescentShardJitter = c.getDouble("cleaving-crescent.shards.jitter", 0.3);
        crescentShardWindowTicks = Math.max(0, c.getInt("cleaving-crescent.shards.window-ticks", 6));
        crescentShardFallTicks = Math.max(1, c.getInt("cleaving-crescent.shards.fall-ticks", 3));
        crescentShardDropHeight = c.getDouble("cleaving-crescent.shards.drop-height", 2.0);
        crescentShardDamage = c.getDouble("cleaving-crescent.shards.damage", 3);
        crescentShardHitRadius = c.getDouble("cleaving-crescent.shards.hit-radius", 1.0);
        crescentGroundMaxDown = Math.max(0, c.getInt("cleaving-crescent.shards.ground-max-down", 6));
        crescentCoilRadius = c.getDouble("cleaving-crescent.void-coil.radius", 5);
        crescentCoilTicks = Math.max(1, c.getInt("cleaving-crescent.void-coil.ticks", 10));
        crescentCoilMaxSpeed = c.getDouble("cleaving-crescent.void-coil.max-speed", 0.8);
        crescentCoilArrive = c.getDouble("cleaving-crescent.void-coil.arrive", 0.8);
        crescentCoilCliffDrop = Math.max(1, c.getInt("cleaving-crescent.void-coil.cliff-drop", 3));
        crescentCoilBosses = Set.copyOf(c.getStringList("cleaving-crescent.void-coil.not-pulled",
                List.of("WITHER", "ENDER_DRAGON", "WARDEN", "ELDER_GUARDIAN")).stream()
                .map(s -> s.toUpperCase(java.util.Locale.ROOT)).toList());
        crescentRibbonScale = Math.max(0.1, Math.min(2.0, c.getDouble("cleaving-crescent.effects.ribbon-scale", 0.85)));
        crescentMarkScale = Math.max(0.1, Math.min(2.0, c.getDouble("cleaving-crescent.effects.shard-mark-scale", 0.35)));
        crescentDenySound = c.getBoolean("cleaving-crescent.deny-sound", true);
        crescentBedrockHud = c.getBoolean("cleaving-crescent.bedrock-cooldown-on-button", true);
        hookDenySound = c.getBoolean("reapers-hook.deny-sound", true);
        hookBedrockHud = c.getBoolean("reapers-hook.bedrock-cooldown-on-button", true);

        modCheckEnabled = c.getBoolean("modpack-check.enabled", true);
        modCheckDelayTicks = Math.round(c.getDouble("modpack-check.delay-seconds", 8) * 20);
        modCheckMessage = c.getString("modpack-check.message",
                "Hi {player}! House of EL needs its Java client pack to show weapons and their animations. "
                        + "Get it here: {url} (open it in the Modrinth App, then play from that profile).");
        modCheckUrl = c.getString("modpack-check.download-url", "");
    }

    /** A number, or a fraction written as text ("1/3"). */
    static double fraction(Object v, double def) {
        if (v instanceof Number n) return n.doubleValue();
        if (v instanceof String s) {
            try {
                String[] parts = s.trim().split("/");
                if (parts.length == 2) return Double.parseDouble(parts[0].trim()) / Double.parseDouble(parts[1].trim());
                return Double.parseDouble(s.trim());
            } catch (NumberFormatException e) {
                return def;
            }
        }
        return def;
    }

    /** Pact share for one covered ally (Normal: the single share; Eclipse: the pool split evenly). */
    public double pactShare(boolean eclipse, int covered) {
        return PactRules.share(eclipse, covered, pactSingleShare, pactEclipsePool);
    }

    public PactRules.Split pactSplit(double finalDamage, double share, double holderHealth, double holderAbsorption) {
        return PactRules.split(finalDamage, share, holderHealth, holderAbsorption, pactMinHealth, pactDamageTakenShare);
    }

    public double pactUmbra(double spared, boolean eclipse) {
        return PactRules.umbraGain(spared, pactUmbraPerHp, eclipse, pactEclipseRefillFraction);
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
