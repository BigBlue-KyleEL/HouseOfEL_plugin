package com.houseofel.weapons.engine;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class EngineTest {

    /** The settings exactly as the shipped config.yml defines them. */
    static WeaponSettings shipped() {
        var in = EngineTest.class.getResourceAsStream("/config.yml");
        assertNotNull(in, "config.yml on the test classpath");
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        return new WeaponSettings(path -> {
            Object v = cfg.get(path);
            return v instanceof ConfigurationSection s ? s.getValues(false) : v;
        });
    }

    // ------------------------------------------------------------------ combo stepping / reset (2 hits)

    @Test
    void comboAlternatesRightLeftAndResetsAfterIdle() {
        SwingClock c = new SwingClock();
        long len = 690, reset = 1500;
        assertEquals(1, c.click(0, len, reset, 2).step());
        assertEquals(2, c.click(1000, len, reset, 2).step());           // 310 ms after hit 1 ended
        assertEquals(1, c.click(2000, len, reset, 2).step());           // 2 hits only: wraps to 1 (no spin hit)
        assertEquals(1, c.click(2690 + 1501, len, reset, 2).step());    // idle > 1.5 s after the swing ended
        assertEquals(2, c.click(2690 + 1501 + 690 + 1500, len, reset, 2).step()); // exactly 1.5 s idle still continues
    }

    @Test
    void clickDuringSwingQueuesExactlyOne() {
        SwingClock c = new SwingClock();
        long len = 1500;
        SwingClock.Swing first = c.click(0, len, 1500, 2);
        SwingClock.Swing queued = c.click(300, len, 1500, 2);
        assertEquals(1500, queued.startMs(), "queued swing starts when the running one ends");
        assertEquals(2, queued.step(), "a queued swing continues the combo");
        assertEquals(24, queued.ticksUntilStart(300));
        assertNull(c.click(600, len, 1500, 2), "a second click while one is queued is dropped");
        assertTrue(c.busy(2999));
        assertFalse(c.busy(3000));
        assertEquals(0, first.ticksUntilStart(0));
    }

    // ------------------------------------------------------------------ debounce

    @Test
    void bedrockDoubleFireIsOneClick() {
        ClickDebouncer d = new ClickDebouncer();
        assertTrue(d.acceptSwing(1000, 250, 250));
        assertFalse(d.acceptSwing(1080, 250, 250), "same tap reported twice");
        assertFalse(d.acceptSwing(1249, 250, 250));
        assertTrue(d.acceptSwing(1250, 250, 250));
    }

    @Test
    void swingRightAfterUseIsNotAnAttack() {
        ClickDebouncer d = new ClickDebouncer();
        d.noteUse(5000);                                    // long-press / right click
        assertFalse(d.acceptSwing(5100, 150, 250));
        assertTrue(d.acceptSwing(5300, 150, 250));
    }

    // ------------------------------------------------------------------ per-platform hit delay

    @Test
    void perPlatformHitDelay() {
        WeaponSettings s = shipped();
        HitTiming java = s.timing(Platform.JAVA);
        HitTiming bedrock = s.timing(Platform.BEDROCK);
        assertEquals(10, java.damageTicks(), "Java attackers: damage 0.5 s after the click");
        assertEquals(10, java.soundTicks());
        assertEquals(10, java.slashTicks(Platform.JAVA));
        assertEquals(6, java.slashTicks(Platform.BEDROCK), "Bedrock viewers: the cut of Kyle's clip");
        assertEquals(8, bedrock.damageTicks(), "Bedrock attackers keep the spike timing");
        assertEquals(6, bedrock.slashTicks(Platform.JAVA), "the cut of our own cleave clip");
        assertTrue(bedrock.damageTicks() < java.damageTicks());
        assertEquals(1500, s.swingMs(Platform.JAVA));
        assertEquals(690, s.swingMs(Platform.BEDROCK));
        assertEquals(0, HitTiming.ticks(0));
        assertEquals(1, HitTiming.ticks(50));
    }

    // ------------------------------------------------------------------ damage / knockback / AOE values

    @Test
    void shippedComboValues() {
        WeaponSettings s = shipped();
        assertEquals(2, s.hits.size(), "Reaping Arc is 2 hits (spin removed 2026-11-04)");
        assertEquals(7, s.damage(1, false));
        assertEquals(9, s.damage(2, false));
        assertFalse(s.hit(1).knockback());
        assertTrue(s.hit(2).knockback(), "hit 2 releases the wind gust");
        assertEquals("swing_right", s.hit(1).javaClip());
        assertEquals("swing_left", s.hit(2).javaClip());
        assertEquals(1, s.hit(1).javaSlash());
        assertEquals(2, s.hit(2).javaSlash());
        assertEquals(3.5, s.reach(false));
        assertEquals(180, s.arcDegrees);
        assertEquals(1500, s.comboResetMs);
        assertEquals(5, s.transformAoeDamage, "Eclipse transform AOE: reduced damage");
        assertEquals(9.2, s.transformAoeRadius);
        assertEquals(3, s.maxEffectsPerPlayer);
    }

    @Test
    void codeDefaultsMatchShippedConfig() {
        WeaponSettings code = new WeaponSettings(ConfigSource.of(Map.of()));
        WeaponSettings file = shipped();
        assertEquals(file.hits, code.hits);
        assertEquals(file.javaAttacker, code.javaAttacker);
        assertEquals(file.bedrockAttacker, code.bedrockAttacker);
        assertEquals(file.neutralTypes, code.neutralTypes);
        assertEquals(file.reachNormal, code.reachNormal);
        assertEquals(file.knockbackHorizontal, code.knockbackHorizontal);
    }

    @Test
    void knockbackIsAboutFourBlocks() {
        WeaponSettings s = shipped();
        double d = ArcMath.knockbackDistance(s.knockbackHorizontal, s.knockbackVertical);
        assertTrue(d > 3.3 && d < 4.8, "hit 2 knockback distance " + d);
        double[] v = ArcMath.knockback(3, 4, 0, 1, 0.7, 0.35);
        assertEquals(0.42, v[0], 1e-9);
        assertEquals(0.35, v[1], 1e-9);
        assertEquals(0.56, v[2], 1e-9);
        double[] onTop = ArcMath.knockback(0, 0, 0, 1, 0.7, 0.35);
        assertEquals(0.7, onTop[2], 1e-9, "target inside the attacker: pushed along the facing");
    }

    @Test
    void arcHitsInFrontOnly() {
        // facing +Z, reach 3.5, 180 degrees, mob half-width 0.3
        assertTrue(ArcMath.inSweep(0, -0.6, 3, 0, 1, 3.5, 180, 0.3, 2.6, 1.8, 0.8), "straight ahead");
        assertTrue(ArcMath.inSweep(3, -0.6, 0.1, 0, 1, 3.5, 180, 0.3, 2.6, 1.8, 0.8), "to the side, just in front");
        assertFalse(ArcMath.inSweep(0, -0.6, -3, 0, 1, 3.5, 180, 0.3, 2.6, 1.8, 0.8), "behind");
        assertTrue(ArcMath.inSweep(0, -0.6, -0.5, 0, 1, 3.5, 180, 0.3, 2.6, 1.8, 0.8), "hugging the player");
        assertFalse(ArcMath.inSweep(0, -0.6, 4.2, 0, 1, 3.5, 180, 0.3, 2.6, 1.8, 0.8), "out of reach");
        assertFalse(ArcMath.inSweep(0, -3.5, 2, 0, 1, 3.5, 180, 0.3, 2.6, 1.8, 0.8), "far below");
    }

    @Test
    void mobsBelowAndLookingDown() {
        // Kyle 2026-11-05: a zombie in a hole one block down, 2 blocks ahead (eye 1.62 above the player's feet)
        double feet = -1 - 1.62, head = feet + 1.95;
        assertTrue(ArcMath.inSweep(0, feet, head, 2, 0, 1, 3.5, 180, 0.3, 2.6, 1.8, 0.8), "one block down in a hole");
        // three blocks down: out of the level band, in once the player looks down at it
        double deep = -3 - 1.62;
        assertFalse(ArcMath.inSweep(0, deep, deep + 1.95, 2, 0, 1, 3.5, 180, 0.3, 2.6, 1.8, 0.8));
        double[] down = ArcMath.verticalBand(45, 3.5, 2.6, 1.8);
        assertEquals(2.6 + Math.sin(Math.toRadians(45)) * 3.5, down[0], 1e-9);
        assertEquals(1.8, down[1], 1e-9);
        assertTrue(ArcMath.inSweep(0, deep, deep + 1.95, 2, 0, 1, 3.5, 180, 0.3, down[0], down[1], 0.8), "looking down at it");
        double[] up = ArcMath.verticalBand(-60, 3.5, 2.6, 1.8);
        assertEquals(2.6, up[0], 1e-9);
        assertTrue(up[1] > 4.8, "looking up reaches up");
        double[] level = ArcMath.verticalBand(0, 3.5, 2.6, 1.8);
        assertArrayEquals(new double[]{2.6, 1.8}, level, 1e-9);
        // something far above the player's head is still out when looking level
        assertFalse(ArcMath.inSweep(0, 2.5, 4.5, 2, 0, 1, 3.5, 180, 0.3, 2.6, 1.8, 0.8));
    }

    @Test
    void transformAoeHitsAllAround() {
        assertTrue(ArcMath.inSweep(0, -0.6, -8, 0, 1, 9.2, 360, 0.3, 2.6, 1.8, 0.8), "behind, inside 9.2");
        assertTrue(ArcMath.inSweep(-6, -0.6, 6, 0, 1, 9.2, 360, 0.3, 2.6, 1.8, 0.8));
        assertFalse(ArcMath.inSweep(0, -0.6, -9.8, 0, 1, 9.2, 360, 0.3, 2.6, 1.8, 0.8), "outside the radius");
    }

    // ------------------------------------------------------------------ target filter (swings AND the AOE use it)

    private static TargetKind kind(boolean npc, boolean player, boolean stand, boolean villager, boolean trader,
                                   boolean tamed, boolean tag, boolean enemy, boolean neutral, boolean mob) {
        return TargetKind.classify(npc, player, stand, villager, trader, tamed, tag, enemy, neutral, mob);
    }

    @Test
    void targetFilter() {
        assertTrue(kind(false, false, false, false, false, false, false, true, false, true).hittable(false), "zombie");
        assertTrue(kind(false, false, false, false, false, false, false, false, true, true).hittable(false), "wild wolf");
        assertFalse(kind(false, false, false, false, false, false, false, false, false, true).hittable(false), "cow: passive off");
        assertTrue(kind(false, false, false, false, false, false, false, false, false, true).hittable(true), "cow when passive on");

        assertEquals(TargetKind.PLAYER, kind(false, true, false, false, false, false, false, false, false, false));
        assertEquals(TargetKind.NPC, kind(true, true, false, false, false, false, false, false, false, false),
                "a Citizens/Helper NPC that is a player entity is an NPC");
        assertEquals(TargetKind.TAMED, kind(false, false, false, false, false, true, false, false, true, true),
                "a tamed wolf is never hit even though wolves are neutral");
        assertEquals(TargetKind.VILLAGER, kind(false, false, false, true, false, false, false, false, false, true));
        assertEquals(TargetKind.WANDERING_TRADER, kind(false, false, false, false, true, false, false, false, false, true));
        assertEquals(TargetKind.ARMOR_STAND, kind(false, false, true, false, false, false, false, false, false, false));
        assertEquals(TargetKind.NPC, kind(false, false, false, false, false, false, true, true, false, true),
                "protected tag beats hostile");
        for (TargetKind k : new TargetKind[]{TargetKind.PLAYER, TargetKind.NPC, TargetKind.TAMED, TargetKind.VILLAGER,
                TargetKind.WANDERING_TRADER, TargetKind.ARMOR_STAND, TargetKind.OTHER}) {
            assertFalse(k.hittable(true), k + " must never be hit, even with passive mobs on");
        }
    }

    // ------------------------------------------------------------------ Umbra

    @Test
    void umbraGainAndCap() {
        WeaponSettings s = shipped();
        UmbraMeter u = new UmbraMeter(0);
        assertEquals(4, u.gain(s.umbraGain(1, false), s.umbraMax), "Normal: +4 for a swing that hits one mob");
        assertEquals(8, s.umbraGain(2, false), "Normal: +4 per mob");
        assertEquals(20, s.umbraGain(5, false), "no cap by default: a swing through five mobs earns 20");
        assertEquals(160, s.umbraGain(40, false), "however big the crowd (the meter itself stops at max)");
        assertEquals(80, s.umbraGain(40, true), "Eclipse: no cap either");
        assertEquals(12, EclipseRules.swingGain(5, 3, 0, 4), "the optional cap still works when set");
        assertEquals(0, s.umbraGain(0, false), "a swing that hits nothing earns nothing");
        for (int i = 0; i < 30; i++) u.gain(s.umbraGain(1, false), s.umbraMax);
        assertEquals(100, u.value(), "capped at 100");
        assertEquals(0, u.gain(4, 100));
        u.set(250, 100);
        assertEquals(100, u.value());
        assertEquals(0, new UmbraMeter(-5).value());
        UmbraMeter d = new UmbraMeter(10);
        d.gain(0.5, 100);
        assertEquals(10.5, d.value(), 1e-9, "decimals add up exactly");
        assertEquals(10, d.shown(), "the display rounds down");
    }

    @Test
    void eclipseFormAtFullUmbraAndDrain() {
        WeaponSettings s = shipped();
        assertTrue(s.eclipseAuto);
        assertEquals(2, s.eclipseDrainPerSecond);
        assertEquals(2, s.umbraGain(1, true), "Eclipse: 2 per mob hit, half of Normal's 4");
        assertEquals(6, s.umbraGain(3, true), "Eclipse: a swing through three mobs refills 6");
        UmbraMeter u = new UmbraMeter(96);
        u.gain(s.umbraGain(1, false), s.umbraMax);
        assertEquals(EclipseRules.Change.ENTER_ECLIPSE, EclipseRules.afterUmbraChange(u.value(), s.umbraMax, false, true),
                "the hit that fills Umbra transforms the Normal scythe");
        assertEquals(EclipseRules.Change.NONE, EclipseRules.afterUmbraChange(u.value(), s.umbraMax, false, false), "auto off");
        assertEquals(EclipseRules.Change.NONE, EclipseRules.afterUmbraChange(u.value(), s.umbraMax, true, true),
                "already Eclipse: nothing");
        int seconds = 0;
        while (u.value() > 0) {
            u.gain(-s.eclipseDrainPerSecond, s.umbraMax);
            seconds++;
            if (u.value() > 0) {
                assertEquals(EclipseRules.Change.NONE, EclipseRules.afterUmbraChange(u.value(), s.umbraMax, true, true));
            }
        }
        assertEquals(50, seconds, "100 Umbra lasts 50 s at the default drain");
        assertEquals(EclipseRules.Change.EXIT_ECLIPSE, EclipseRules.afterUmbraChange(0, s.umbraMax, true, true));
        assertEquals(EclipseRules.Change.NONE, EclipseRules.afterUmbraChange(0, s.umbraMax, false, true), "Normal at 0: nothing");
    }

    @Test
    void bedrockUmbraCode() {
        assertEquals("veeeeeeeezeen", UmbraCode.encode(0, 100, false));
        assertEquals("vffffffffzffn", UmbraCode.encode(100, 100, false));
        assertEquals("vffffheeezeee", UmbraCode.encode(45, 100, true), "45: four full, a half, then empty; Eclipse");
        assertEquals("vffffffffzfhe", UmbraCode.encode(97.5, 100, true), "97.5: nine full and a half");
        assertEquals("vfeeeeeeezeen", UmbraCode.encode(14.9, 100, false), "14.9: one full, not quite a half");
        assertEquals(13, UmbraCode.encode(50, 100, false).length(), "visible flag + 8 shards + marker + 2 shards + form");
        assertEquals("helumbra:", UmbraCode.TIP_PREFIX);
    }

    // ------------------------------------------------------------------ mod check

    @Test
    void modCheck() {
        String ch = "houseofel:weapon";
        assertEquals(ModCheck.Verdict.BEDROCK, ModCheck.decide(true, Set.of(), ch), "Bedrock never gets the message");
        assertEquals(ModCheck.Verdict.HAS_MOD, ModCheck.decide(false, Set.of("houseofel:handshake", ch), ch));
        assertEquals(ModCheck.Verdict.MISSING, ModCheck.decide(false, Set.of("hel:tp"), ch),
                "the old spike mod alone does not count");
        assertEquals(ModCheck.Verdict.MISSING, ModCheck.decide(false, null, ch));
        assertEquals("Hi Bob, get it: ask Kyle for it", ModCheck.message("Hi {player}, get it: {url}", "Bob", ""));
        assertEquals("x https://a.b", ModCheck.message("x {url}", "Bob", "https://a.b"));
    }

    // ------------------------------------------------------------------ effect cap + registries

    @Test
    void effectCap() {
        EffectCap cap = new EffectCap();
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        assertTrue(cap.tryAcquire(a, 2, 3));
        assertTrue(cap.tryAcquire(a, 2, 3));
        assertFalse(cap.tryAcquire(a, 2, 3), "per player");
        assertTrue(cap.tryAcquire(b, 2, 3));
        assertFalse(cap.tryAcquire(b, 2, 3), "server-wide");
        cap.release(a);
        assertTrue(cap.tryAcquire(b, 2, 3));
        cap.release(UUID.randomUUID());   // unknown player: no effect
        assertEquals(3, cap.activeServer());
    }

    @Test
    void bedrockHit2UsesTheLeftSwingAndCanFallBack() {
        WeaponSettings s = shipped();
        assertEquals("swing", s.hit(1).bedrockClip());
        assertEquals("swing_left", s.hit(2).bedrockClip());
        assertEquals("swing_left", s.hit(2).javaClip());
        WeaponSettings off = withOverride("reaping-arc.bedrock-left-swing", false);
        assertEquals("swing", off.hit(2).bedrockClip(), "the switch goes back to the old single clip");
        assertEquals("swing_left", off.hit(2).javaClip(), "Java is not affected");
    }

    @Test
    void bedrockSparkSizePicksAPackParticle() {
        assertEquals("hel_weapons:hit_spark_l", shipped().bedrockSparkId(false));
        assertEquals("hel_weapons:hit_spark_e_l", shipped().bedrockSparkId(true));
        assertEquals("hel_weapons:hit_spark", withOverride("effects.bedrock-hit-spark-size", "small").bedrockSparkId(false));
        assertEquals("hel_weapons:hit_spark_e_m", withOverride("effects.bedrock-hit-spark-size", "MEDIUM").bedrockSparkId(true));
    }

    private static WeaponSettings withOverride(String key, Object value) {
        var in = EngineTest.class.getResourceAsStream("/config.yml");
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        cfg.set(key, value);
        return new WeaponSettings(path -> {
            Object v = cfg.get(path);
            return v instanceof ConfigurationSection s ? s.getValues(false) : v;
        });
    }

    @Test
    void registriesAndTags() {
        SkillRegistry skills = new SkillRegistry();
        skills.register(new SkillDefinition("reaping_arc", "Reaping Arc", Set.of(SkillTag.DAMAGE)));
        assertTrue(skills.get("reaping_arc").orElseThrow().has(SkillTag.DAMAGE));
        assertThrows(IllegalStateException.class,
                () -> skills.register(new SkillDefinition("reaping_arc", "x", Set.of())));
        WeaponRegistry weapons = new WeaponRegistry();
        WeaponDefinition w = weapons.register(new WeaponDefinition("miriyoku_scythe", "miriyoku", "Eclipse Scythe", "t",
                "NETHERITE_HOE", java.util.List.of(new WeaponForm("normal", "hel_weapons:miriyoku_scythe_normal"),
                new WeaponForm("eclipse", "hel_weapons:miriyoku_scythe_eclipse")), java.util.List.of("reaping_arc")));
        assertEquals("normal", w.defaultForm().id());
        assertTrue(w.form("eclipse").isPresent());
        assertTrue(w.form("spin").isEmpty());
        Cooldowns cd = new Cooldowns();
        assertTrue(cd.ready("x", 0));
        cd.start("x", 0, 1000);
        assertEquals(400, cd.remainingMs("x", 600));
        assertTrue(cd.ready("x", 1000));
    }
}
