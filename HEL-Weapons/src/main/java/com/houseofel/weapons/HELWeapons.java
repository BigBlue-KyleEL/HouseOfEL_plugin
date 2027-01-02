package com.houseofel.weapons;

import com.houseofel.core.HELCore;
import com.houseofel.weapons.engine.PlayerWeaponState;
import com.houseofel.weapons.engine.SkillRegistry;
import com.houseofel.weapons.engine.WeaponDefinition;
import com.houseofel.weapons.engine.WeaponForm;
import com.houseofel.weapons.engine.WeaponRegistry;
import com.houseofel.weapons.engine.WeaponSettings;
import com.houseofel.weapons.fx.ClientChannel;
import com.houseofel.weapons.fx.PactFx;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * HEL-Weapons: the weapon engine (registries, items, per-player state, shared target filter, timing, caps) and
 * miriyoku's Eclipse Scythe with its normal attack, Reaping Arc. All weapon logic lives here, in Java.
 */
public final class HELWeapons extends JavaPlugin implements Listener {
    public static final String MIRIYOKU_SCYTHE = "miriyoku_scythe";
    public static final String NARASHI_STAFF = "narashi_staff";
    public static final String DUCKY_LEEK = "ducky_leek";
    public static final String HADAL_KNELL = "hadal_knell";
    public static final String KYUTI_STAFF = "kyuti_staff";
    private static final NamespacedKey UMBRA_KEY = new NamespacedKey(WeaponItems.NAMESPACE, "umbra");

    private final Map<UUID, PlayerWeaponState> states = new ConcurrentHashMap<>();
    private WeaponSettings settings;
    private WeaponItems items;
    private ThirdPerson thirdPerson;
    private ClientChannel channel;
    private JavaPackService pack;
    private FormService forms;
    private PactService pact;
    private ScytheNoMining noMining;
    private VeilStep veilStep;
    private EclipseShroud eclipseShroud;
    private ReapersHook reapersHook;
    private CleavingCrescent crescent;
    private PactFx pactFx;
    private PactMenu pactMenu;
    /** Who held a weapon on the last tick (a full Umbra bar earned off-hand transforms once she takes it out). */
    private final java.util.Set<UUID> heldLastTick = ConcurrentHashMap.newKeySet();
    private PlatformService platforms;
    private BubbleStream bubbleStream;
    private ThreatService threat;
    private com.houseofel.weapons.fx.BubbleFx bubbleFx;
    private BigBubble bigBubble;
    private BubbleFeeding bubbleFeeding;
    private BubbleShield bubbleShield;
    private BubbleLift bubbleLift;
    private DuckyAura duckyAura;
    private LeekPose leekPose;
    private LeekGuard leekGuard;
    private NoteLook noteLook;
    private SonicLook sonicLook;
    private LeekPlain leekPlain;
    private com.houseofel.weapons.fx.LeekFx leekFx;
    private BubbleCarry bubbleCarry;
    private BubbleRide bubbleRide;

    /** Called by HEL-WeaponsExt (reflection): a Bedrock player pressed "leave" on what they sit on. */
    public void bedrockLeave(java.util.UUID player) {
        if (bubbleRide != null) bubbleRide.leave(player);
        if (anchorBoat != null) anchorBoat.leave(player);
    }
    private TwinRifts twinRifts;
    private com.houseofel.weapons.fx.ScytheFx scytheFx;
    private com.houseofel.weapons.fx.ScytheHand scytheHand;
    private StandStill standStill;
    private EclipseTransform transform;
    private DuckyLeek duckyLeek;
    private HadalKnell hadal;
    private HadalShield hadalShield;
    private KrakensMaw krakensMaw;
    private AnchorBoat anchorBoat;
    private NoteBullets noteBullets;
    private SonicSpeed sonicSpeed;
    private AllMightChop allMightChop;
    private ChopLook chopLook;
    private ReturnLook returnLook;
    private PearlLook pearlLook;
    private EncoreLook encoreLook;
    /** What Java's effect pictures are called; null = the list is missing. */
    private com.houseofel.weapons.engine.ScytheFrames javaFrames;
    private Kyuti kyuti;
    private KyutiWhirl kyutiWhirl;
    private KyutiPost kyutiPost;
    private KyutiEye kyutiEye;
    private KyutiKite kyutiKite;
    private com.houseofel.weapons.fx.KyutiFx kyutiFx;
    private WindCarry windCarry;

    /** Narashi's Big Bubble feeding; ducky's weapon calls {@link BubbleFeeding#feedFromNotes} on it (Notes x Big Bubble). */
    public BubbleFeeding narashiFeeding() {
        return bubbleFeeding;
    }
    private HELCore core;
    private long ticks;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        FileConfiguration cfg = getConfig();
        settings = new WeaponSettings(path -> {
            Object v = cfg.get(path);
            // Bukkit hands back sections for maps; the engine only needs plain values and lists
            return v instanceof org.bukkit.configuration.ConfigurationSection s ? s.getValues(false) : v;
        });

        SkillRegistry skills = new SkillRegistry();
        skills.register(ReapingArc.DEFINITION);
        skills.register(PactService.DEFINITION);
        skills.register(BubbleStream.DEFINITION);
        skills.register(VeilStep.DEFINITION);
        skills.register(ReapersHook.DEFINITION);
        skills.register(CleavingCrescent.DEFINITION);
        skills.register(DuckyLeek.DEFINITION);
        skills.register(HadalKnell.DEFINITION);
        skills.register(Kyuti.DEFINITION);
        WeaponRegistry weapons = new WeaponRegistry();
        String w = "weapons." + MIRIYOKU_SCYTHE + ".";
        weapons.register(new WeaponDefinition(MIRIYOKU_SCYTHE, cfg.getString(w + "owner", "miriyoku"),
                cfg.getString(w + "display-name", "Eclipse Scythe"),
                cfg.getString(w + "tagline", "Darkness that shelters."), cfg.getString(w + "base-item", "NETHERITE_HOE"),
                List.of(new WeaponForm("normal", "hel_weapons:miriyoku_scythe_normal"),
                        new WeaponForm("eclipse", "hel_weapons:miriyoku_scythe_eclipse")),
                List.of(ReapingArc.DEFINITION.id(), PactService.DEFINITION.id(), VeilStep.DEFINITION.id(),
                        ReapersHook.DEFINITION.id(), CleavingCrescent.DEFINITION.id())));
        scytheStyle(cfg.getString(w + "style", "voxel"));
        // Narashi's Sunset Bubbler (2026-11-07): Bubble Stream first; placeholder look until the staff model is in
        String n = "weapons." + NARASHI_STAFF + ".";
        weapons.register(new WeaponDefinition(NARASHI_STAFF, cfg.getString(n + "owner", "Narashi"),
                cfg.getString(n + "display-name", "Sunset Bubbler"),
                cfg.getString(n + "tagline", "Bubbles that never run dry."), cfg.getString(n + "base-item", "BLAZE_ROD"),
                List.of(new WeaponForm("normal", cfg.getString(n + "item-model", "hel_weapons:narashi_staff"))),
                List.of(BubbleStream.DEFINITION.id())));
        // ducky's Electric Angel's Blessing (Claude Duet 2026-12-11): placeholder pixel leek, Leek / Aura Mode as forms
        String d = "weapons." + DUCKY_LEEK + ".";
        weapons.register(new WeaponDefinition(DUCKY_LEEK, cfg.getString(d + "owner", "ducky"),
                cfg.getString(d + "display-name", "Electric Angel's Blessing"),
                cfg.getString(d + "tagline", "Leek-shaped. Brimming with turquoise-tinted energy."),
                // not STICK (Kyle 2026-12-13): a stick is Litematica's tool item, its overlay took every click
                cfg.getString(d + "base-item", "AMETHYST_SHARD"),
                List.of(new WeaponForm(DuckyLeek.LEEK, "hel_weapons:ducky_leek_v2"), new WeaponForm(DuckyLeek.AURA, "hel_weapons:ducky_aura_v2")),
                List.of(DuckyLeek.DEFINITION.id())));
        // Kyle's Hadal Knell (Claude Duet 2026-12-12): placeholder pixel anchor
        String h = "weapons." + HADAL_KNELL + ".";
        weapons.register(new WeaponDefinition(HADAL_KNELL, cfg.getString(h + "owner", "Kyle"),
                cfg.getString(h + "display-name", "Hadal Knell"),
                cfg.getString(h + "tagline", "The funeral bell of the deepest sea."),
                cfg.getString(h + "base-item", "PRISMARINE_SHARD"),   // not STICK: Litematica's tool item
                List.of(new WeaponForm(HadalKnell.FORM_HAND, "hel_weapons:hadal_knell"), new WeaponForm(HadalKnell.FORM_OUT, "hel_weapons:hadal_chain")),
                List.of(HadalKnell.DEFINITION.id())));
        // KyutiCorgi's wind healing staff, Kit 1 "Steady Breeze" (Claude Code 2026-12-14): placeholder breeze rod / pinwheel
        String ky = "weapons." + KYUTI_STAFF + ".";
        weapons.register(new WeaponDefinition(KYUTI_STAFF, cfg.getString(ky + "owner", "KyutiCorgi"),
                cfg.getString(ky + "display-name", "Wind Healing Staff"),
                cfg.getString(ky + "tagline", "A steady breeze."), cfg.getString(ky + "base-item", "BREEZE_ROD"),
                List.of(new WeaponForm("normal", cfg.getString(ky + "item-model", "hel_weapons:kyuti_staff"))),
                List.of(Kyuti.DEFINITION.id())));

        platforms = new PlatformService();
        items = new WeaponItems(weapons);
        channel = new ClientChannel(this);
        channel.register();
        thirdPerson = new ThirdPerson(settings, channel, this::state, getLogger());
        Sweep sweep = new Sweep(settings);
        scytheFx = new com.houseofel.weapons.fx.ScytheFx(this, platforms, settings.viewRange);
        leekFx = new com.houseofel.weapons.fx.LeekFx(this, scytheFx, platforms);
        javaScythe();
        java.util.function.Predicate<Player> holdsScythe = p -> scythe(p).isPresent();
        StandStill still = standStill = new StandStill(this, platforms, holdsScythe);
        com.houseofel.weapons.engine.EffectCap effectCap = new com.houseofel.weapons.engine.EffectCap();   // swings + Pact pulses
        ReapingArc reapingArc = new ReapingArc(this, settings, platforms, sweep, scytheFx, channel, thirdPerson, this::state, effectCap);
        transform = new EclipseTransform(this, settings, items, platforms, sweep, scytheFx, reapingArc, thirdPerson, still, holdsScythe);
        forms = new FormService(this, items, transform, settings, this::state);
        reapingArc.onUmbraChange(forms::afterUmbraChange);
        pactFx = new PactFx(this, platforms, settings, channel, effectCap);
        pact = new PactService(this, settings, items, MIRIYOKU_SCYTHE, this::state, pactFx);
        pact.onUmbraChange(forms::afterUmbraChange);
        pactMenu = new PactMenu(this, settings, pact);

        var pm = getServer().getPluginManager();
        pm.registerEvents(this, this);
        pm.registerEvents(standStill, this);
        pm.registerEvents(transform, this);
        pact.immune(standStill::immune);
        // shared threat / aggro (Masterfile 3.A; Claude Duet 2026-12-12): skills call ThreatService.record
        threat = new ThreatService(this, ThreatService.Settings.from(cfg.getConfigurationSection("threat")));
        pm.registerEvents(threat, this);
        bubbleFx = new com.houseofel.weapons.fx.BubbleFx(this, platforms, cfg.getDouble("narashi.effects.view-range", 64));
        bubbleFx.nara(new com.houseofel.weapons.fx.NaraFx(this, platforms, cfg.getDouble("narashi.effects.view-range", 64), javaBubbles()));
        bubbleStream = new BubbleStream(this, cfg.getConfigurationSection("bubble-stream"), sweep, items, NARASHI_STAFF, bubbleFx);
        pm.registerEvents(bubbleStream, this);
        // Narashi's kit around the stream (2026-12-11, Claude Duet): soap (Lather + Slippery), ...
        var nar = cfg.getConfigurationSection("narashi");
        Soap soap = new Soap(this, Soap.Settings.from(section(nar, "lather"), section(nar, "slippery"),
                bubbleStream.settings().soapMs()), bubbleFx);
        pm.registerEvents(soap, this);
        bubbleStream.soap(soap);
        NarashiTest narashiTest = new NarashiTest(this);
        // the self-tests spawn mobs and place blocks above spawn: dev only (debug.self-tests: false on live)
        if (cfg.getBoolean("debug.self-tests", true)) WeaponCommand.narashiTest = narashiTest;
        narashiTest.add("lather", ctx -> NarashiChecks.lather(ctx, soap, sweep));
        bubbleStream.controls(BubbleStream.Controls.from(nar == null || nar.getConfigurationSection("controls") == null
                ? new org.bukkit.configuration.MemoryConfiguration() : nar.getConfigurationSection("controls")));
        bigBubble = new BigBubble(this, BigBubble.Settings.from(section(nar, "big-bubble")), sweep, soap, bubbleStream,
                bubbleFx, items, NARASHI_STAFF);
        pm.registerEvents(bigBubble, this);
        bubbleStream.addHooks(bigBubble);
        narashiTest.add("big-bubble", ctx -> NarashiChecks.bigBubble(ctx, bigBubble, soap));
        bubbleFeeding = new BubbleFeeding(this, BubbleFeeding.Settings.from(section(nar, "feeding"), section(nar, "purple"),
                section(nar, "barrage")), bigBubble, bubbleStream, sweep, bubbleFx);
        bubbleStream.addHooks(bubbleFeeding);
        narashiTest.add("feeding", ctx -> NarashiChecks.feeding(ctx, bigBubble, bubbleFeeding, bubbleStream));
        narashiTest.add("barrage", ctx -> NarashiChecks.barrage(ctx, bigBubble, bubbleFeeding));
        BloomPop bloomPop = new BloomPop(this, BloomPop.Settings.from(section(nar, "bloom-pop")), bubbleFx);
        bubbleFeeding.onFeed((bubble, at) -> bloomPop.onFeed(bubble));
        narashiTest.add("bloom-pop", ctx -> NarashiChecks.bloomPop(ctx, bloomPop));
        bubbleShield = new BubbleShield(this, BubbleShield.Settings.from(section(nar, "shield")), bubbleFx, bubbleStream);
        pm.registerEvents(bubbleShield, this);
        bubbleStream.addHooks(bubbleShield);
        narashiTest.add("shield", ctx -> NarashiChecks.shield(ctx, bubbleShield));
        bubbleLift = new BubbleLift(this, BubbleLift.Settings.from(section(nar, "lift")), bubbleFx);
        var flow = new com.houseofel.weapons.fx.FlowFx(this, new com.houseofel.weapons.fx.AnchorFx(this, platforms,
                cfg.getDouble("narashi.effects.view-range", 64)), cfg.getDouble("narashi.effects.view-range", 64));
        bubbleStream.addHooks(bubbleLift);
        bubbleRide = new BubbleRide(this, BubbleRide.Settings.from(section(nar, "lift.ride")), bubbleFx,
                new com.houseofel.weapons.fx.AnchorFx(this, platforms, cfg.getDouble("narashi.effects.view-range", 64)), platforms, bubbleLift);
        pm.registerEvents(bubbleRide, this);
        bubbleLift.ride(bubbleRide);
        narashiTest.add("ride", ctx -> NarashiChecks.ride(ctx, bubbleRide));
        narashiTest.add("ride-bedrock", ctx -> NarashiChecks.rideBedrock(ctx, bubbleRide));
        narashiTest.add("lift", ctx -> NarashiChecks.lift(ctx, bubbleLift));
        DeepBreath deepBreath = new DeepBreath(this, DeepBreath.Settings.from(section(nar, "deep-breath")), bubbleFx, items,
                NARASHI_STAFF);
        narashiTest.add("deep-breath", ctx -> NarashiChecks.deepBreath(ctx, deepBreath));
        // hidden features (kit 2026-10-12)
        bubbleCarry = new BubbleCarry(this, BubbleCarry.Settings.from(section(nar, "carry")), bubbleFx, bubbleStream);
        pm.registerEvents(bubbleCarry, this);
        bubbleStream.addHooks(bubbleCarry);
        narashiTest.add("carry", ctx -> NarashiChecks.carry(ctx, bubbleCarry, bubbleStream, bigBubble));
        CreeperScare creeperScare = new CreeperScare(this, CreeperScare.Settings.from(section(nar, "creeper-scare")), items,
                NARASHI_STAFF);
        pm.registerEvents(creeperScare, this);
        narashiTest.add("creeper-scare", ctx -> NarashiChecks.creeperScare(ctx, creeperScare));
        FireFizz fireFizz = new FireFizz(FireFizz.Settings.from(section(nar, "fire-fizz")), bubbleFx);
        bubbleStream.addHooks(fireFizz);
        narashiTest.add("fire-fizz", ctx -> NarashiChecks.fireFizz(ctx, fireFizz));
        SunsetShimmer shimmer = new SunsetShimmer(SunsetShimmer.Settings.from(section(nar, "sunset-shimmer")), bubbleFx);
        bubbleStream.addHooks(shimmer);
        narashiTest.add("sunset-shimmer", ctx -> NarashiChecks.sunsetShimmer(ctx, shimmer, bubbleStream));
        // miriyoku's remaining kit (Claude Duet 2026-12-11; docs/MIRIYOKU-DUET-BUILD.md)
        var miri = cfg.getConfigurationSection("miriyoku");
        twinRifts = new TwinRifts(this, TwinRifts.Settings.from(section(miri, "twin-rifts")), items,
                MIRIYOKU_SCYTHE, scytheFx, thirdPerson);
        pm.registerEvents(twinRifts, this);
        narashiTest.add("twin-rifts", ctx -> MiriyokuChecks.twinRifts(ctx, twinRifts));
        Exhale exhale = new Exhale(this, Exhale.Settings.from(section(miri, "exhale")), sweep);
        transform.wire(exhale, this::thump, p -> {
            if (reapersHook != null) reapersHook.release(p, "changing form");
        });
        narashiTest.add("exhale", ctx -> MiriyokuChecks.exhale(ctx, exhale));
        GaleHarvest galeHarvest = new GaleHarvest(GaleHarvest.Settings.from(section(miri, "gale-harvest")), items, platforms,
                MIRIYOKU_SCYTHE, settings.viewRange);
        pm.registerEvents(galeHarvest, this);
        narashiTest.add("gale-harvest", ctx -> MiriyokuChecks.galeHarvest(ctx, galeHarvest));
        ShadowStroll shadowStroll = new ShadowStroll(this, ShadowStroll.Settings.from(section(miri, "shadow-stroll")), items,
                MIRIYOKU_SCYTHE);
        pm.registerEvents(shadowStroll, this);
        narashiTest.add("shadow-stroll", ctx -> MiriyokuChecks.shadowStroll(ctx, shadowStroll));
        ReapersTally reapersTally = new ReapersTally(ReapersTally.Settings.from(section(miri, "reapers-tally")), items,
                MIRIYOKU_SCYTHE, settings.viewRange);
        pm.registerEvents(reapersTally, this);
        narashiTest.add("reapers-tally", ctx -> MiriyokuChecks.reapersTally(ctx, reapersTally));
        AxolotlFriend axolotlFriend = new AxolotlFriend(this, AxolotlFriend.Settings.from(section(miri, "axolotl-friend")),
                items, sweep, MIRIYOKU_SCYTHE);
        pm.registerEvents(axolotlFriend, this);
        narashiTest.add("axolotl-friend", ctx -> MiriyokuChecks.axolotlFriend(ctx, axolotlFriend));
        // [miriyoku hidden features end]
        // ducky's kit (Claude Duet 2026-12-11; docs/DUCKY-DUET-BUILD.md)
        var duc = cfg.getConfigurationSection("ducky");
        java.util.function.Function<Player, Boolean> leekForm = p -> items.held(p).filter(it -> it.weapon().id().equals(DUCKY_LEEK))
                .map(it -> it.isForm(DuckyLeek.AURA)).orElse(null);
        leekPose = new LeekPose(this, leekForm, p -> items.held(p).filter(it -> java.util.Set.of(MIRIYOKU_SCYTHE, NARASHI_STAFF, KYUTI_STAFF).contains(it.weapon().id())).isPresent(), channel);
        pm.registerEvents(leekPose, this);
        duckyLeek = new DuckyLeek(this, DuckyLeek.Settings.from(section(duc, "modes")), items, leekFx, leekPose, DUCKY_LEEK);
        duckyAura = new DuckyAura(this, duckyLeek, leekFx);
        leekPlain = new LeekPlain(this, platforms, p -> ChopLook.rides(leekPose, p) || ReturnLook.alone(leekPose, p) || leekPose.playing(p) != null && leekPose.playing(p).thrown() ? null : leekForm.apply(p), settings.viewRange);
        WeaponCommand.leekShow = new LeekShow(this, items, duckyLeek);
        pm.registerEvents(duckyLeek, this);
        narashiTest.add("ducky-item", ctx -> DuckyChecks.item(ctx, weapons, items));
        LeekFlight leekFlight = new LeekFlight(this, LeekFlight.Settings.from(section(duc, "note-bullets")), platforms::isBedrock, p -> Boolean.FALSE.equals(leekForm.apply(p)));
        pm.registerEvents(leekFlight, this);
        LeekFlight.PING = platforms::ping;
        noteBullets = new NoteBullets(this, NoteBullets.Settings.from(section(duc, "note-bullets")), sweep, noteLook = new NoteLook(this, leekFx, leekPose), duckyLeek, leekFlight,
                () -> bubbleFeeding);
        narashiTest.add("note-bullets", ctx -> DuckyChecks.noteFeed(ctx, bigBubble, bubbleFeeding));
        WeaponCommand.leekShow.notes(noteBullets);
        ReturnTo39 return39 = new ReturnTo39(this, ReturnTo39.Settings.from(section(duc, "return-39")), duckyLeek,
                returnLook = new ReturnLook(this, leekFx, leekPose));
        pm.registerEvents(return39, this);
        narashiTest.add("return-39", ctx -> DuckyChecks.return39(ctx));
        sonicSpeed = new SonicSpeed(this, SonicSpeed.Settings.from(section(duc, "sonic-speed")), duckyLeek, sweep, sonicLook = new SonicLook(leekFx, leekPose));
        pm.registerEvents(sonicSpeed, this);
        WeaponCommand.leekShow.sonic(sonicLook, sonicSpeed.settings());
        narashiTest.add("sonic-speed", ctx -> DuckyChecks.molotov(ctx, sonicSpeed));
        allMightChop = new AllMightChop(this, AllMightChop.Settings.from(section(duc, "chop")), duckyLeek, sweep,
                chopLook = new ChopLook(this, leekFx, leekPose, settings.viewRange));
        pm.registerEvents(allMightChop, this);
        chopLook.frames(javaFrames);
        return39.before = allMightChop::cancel;
        leekGuard = new LeekGuard(this, LeekGuard.Settings.from(section(duc, "guard")), duckyLeek, leekPose, leekFx, allMightChop::in);
        pm.registerEvents(leekGuard, this);
        pm.registerEvents(new org.bukkit.event.Listener() {        // while his mod can still be told: camera back, giant leek gone
            @org.bukkit.event.EventHandler
            public void onDisable(org.bukkit.event.server.PluginDisableEvent event) {
                if (event.getPlugin() == HELWeapons.this) allMightChop.clear();
            }
        }, this);
        WeaponCommand.leekShow.chop(chopLook, allMightChop.settings().fixed());
        allMightChop.thump = this::thump;
        allMightChop.outside = ClientChannel::hasMod;
        allMightChop.camera = (p, third) -> channel.send(p, ClientChannel.cameraBytes(third));
        narashiTest.add("chop", ctx -> DuckyChecks.chop(ctx, allMightChop));
        narashiTest.addAlone("chop-return", ctx -> DuckyChecks.chopReturn(ctx, allMightChop, return39, weapons, items, chopLook));
        narashiTest.addAlone("leek-return", ctx -> DuckyChecks.leekReturn(ctx, duckyLeek, return39, weapons, items, leekPose));
        narashiTest.addAlone("chop-boom", ctx -> DuckyChecks.chopBoom(ctx, allMightChop, weapons, items, settings.viewRange));
        narashiTest.addAlone("leek-flight", ctx -> DuckyChecks.flight(ctx, leekFlight, weapons, items));
        narashiTest.addAlone("aura-spot", ctx -> DuckyChecks.auraSpot(ctx, duckyLeek, return39, weapons, items));
        narashiTest.addAlone("leek-guard", ctx -> DuckyChecks.guard(ctx, leekGuard, leekPose, return39, weapons, items));
        narashiTest.add("leek-words", ctx -> DuckyChecks.words(ctx, weapons, items));
        pearlLook = new PearlLook(this, leekFx, leekPose);
        pm.registerEvents(pearlLook, this);
        LeekPearl leekPearl = new LeekPearl(LeekPearl.Settings.from(section(duc, "leek-pearl")), duckyLeek, pearlLook);
        leekPearl.slide = leekFlight::slide;
        Concert concert = new Concert(duc == null || duc.getBoolean("concert.enabled", true));
        noteBullets.listen(concert);
        narashiTest.add("concert", ctx -> DuckyChecks.concert(ctx, concert));
        Encore encore = new Encore(this, Encore.Settings.from(section(duc, "encore")), sweep, encoreLook = new EncoreLook(this, leekFx, leekPose, noteLook));
        noteBullets.listen(encore);
        narashiTest.addAlone("leek-stance", ctx -> DuckyChecks.stance(ctx, leekPose, noteBullets, leekFlight, leekPearl, pearlLook, bigBubble, weapons, items));
        narashiTest.addAlone("leek-looks", ctx -> DuckyChecks.looks(ctx, weapons, items, leekPose, returnLook, leekPearl, pearlLook, encoreLook, scytheFx));
        WeaponCommand.leekShow.hidden(returnLook, leekPearl, encoreLook);
        WeaponCommand.leekShow.low(noteBullets, leekPearl, leekGuard);
        narashiTest.add("encore", ctx -> DuckyChecks.encore(ctx, encore));
        pm.registerEvents(new GlowingElytra(this, duc == null || duc.getBoolean("glowing-elytra.enabled", true), duckyLeek), this);
        narashiTest.add("glowing-elytra", ctx -> DuckyChecks.elytra(ctx));
        // [ducky end]
        // Kyle's Hadal Knell (Claude Duet 2026-12-12; docs/HADAL-DUET-BUILD.md)
        var had = cfg.getConfigurationSection("hadal");
        hadal = new HadalKnell(this, HadalKnell.Settings.from(section(had, "anchor")), items, sweep, platforms, bubbleFx,
                HADAL_KNELL, settings.viewRange);
        hadal.thump = this::thump;
        pm.registerEvents(hadal, this);
        narashiTest.add("hadal-snare", ctx -> HadalChecks.snare(ctx, hadal));
        narashiTest.add("hadal-heavy", ctx -> HadalChecks.heavy(ctx, items, weapons.get(HADAL_KNELL).orElseThrow()));
        HadalTeam hadalTeam = new HadalTeam(this, HadalTeam.Settings.from(section(had, "team")), hadal);
        pm.registerEvents(hadalTeam, this);
        leekFlight.holdsOn = hadalTeam::holdsOn;
        leekPose.holdsOn = hadalTeam::holdsOn;
        // Bell Brawl (Kyle 2026-12-24): ducky's Chop with Kyle's anchor in his arms
        hadalTeam.tolls = kyle -> hadalShield != null && hadalShield.tolls(kyle);
        hadalTeam.auraLeek = p -> Boolean.TRUE.equals(leekForm.apply(p));
        hadalTeam.chopping = allMightChop::in;
        hadal.chopping = allMightChop::in;
        allMightChop.taken = hadalTeam::takes;
        allMightChop.landed = (p, at) -> hadalShield.chopLanded(p, at);
        return39.before = p -> {
            allMightChop.cancel(p);
            hadalTeam.letGo(p);
        };
        HadalMelee hadalMelee = new HadalMelee(this, HadalMelee.Settings.from(section(had, "melee")), hadal, sweep, bubbleFx);
        pm.registerEvents(hadalMelee, this);
        HadalClip hadalClip = new HadalClip(this, hadal::holdsWeapon, hadal::inHand, p -> items.held(p).filter(it -> java.util.Set.of(MIRIYOKU_SCYTHE, DUCKY_LEEK, KYUTI_STAFF).contains(it.weapon().id())).isPresent(), channel);
        hadalClip.skill = p -> leekPose != null && leekPose.playing(p) != null;
        hadal.clips = hadalClip;
        thirdPerson.replaced = p -> hadalClip.on(p) || leekPose.on(p);
        pm.registerEvents(hadalClip, this);
        narashiTest.add("hadal-clip", ctx -> HadalSim.clip(ctx, hadal, hadalMelee, hadalClip, items, weapons.get(HADAL_KNELL).orElseThrow()));
        narashiTest.add("hadal-pull", ctx -> HadalSim.pull(ctx, hadal));
        // what the client mod tells us (0.3.7+): one byte, 1 = left click is down, 0 = up
        getServer().getMessenger().registerIncomingPluginChannel(this, ClientChannel.INPUT,
                (channelName, player, data) -> {
                    if (data.length == 0) return;
                    hadal.attackHeld(player.getUniqueId(), data[0] == 1);
                    leekGuard.held(player, data[0] == 1);
                });
        narashiTest.addAlone("hadal-land", ctx -> HadalSim.land(ctx, hadal));
        narashiTest.add("hadal-beside", ctx -> HadalSim.beside(ctx, hadal));
        narashiTest.add("hadal-tow", ctx -> HadalSim.tow(ctx, hadal, hadalMelee));
        narashiTest.add("hadal-climb", ctx -> HadalSim.climb(ctx, hadal));
        narashiTest.add("hadal-mountain", ctx -> HadalSim.mountain(ctx, hadal, hadalMelee));
        narashiTest.add("hadal-wrap", ctx -> HadalSim.wrap(ctx, hadal));
        narashiTest.add("hadal-many", ctx -> HadalSim.many(ctx, hadal));
        narashiTest.add("hadal-hold", ctx -> HadalSim.hold(ctx, hadal));
        narashiTest.add("hadal-perch", ctx -> HadalSim.perch(ctx, hadal));
        narashiTest.add("hadal-far", ctx -> HadalSim.far(ctx, hadal));
        narashiTest.add("hadal-swing", ctx -> HadalSim.swing(ctx, hadal, hadalMelee));
        hadalShield = new HadalShield(this, HadalShield.Settings.from(section(had, "f-key")), hadal, bubbleFx, platforms,
                settings.viewRange);
        pm.registerEvents(hadalShield, this);
        narashiTest.add("hadal-shield", ctx -> HadalChecks.shield(ctx));
        narashiTest.addAlone("leek-chain", ctx -> HadalSim.chainFlight(ctx, hadal, hadalTeam, leekFlight, items, weapons.get(DUCKY_LEEK).orElseThrow()));
        narashiTest.addAlone("hadal-brawl", ctx -> HadalSim.brawl(ctx, hadal, hadalShield, hadalTeam, allMightChop, items, weapons.get(DUCKY_LEEK).orElseThrow()));
        narashiTest.addAlone("hadal-bell", ctx -> HadalSim.bell(ctx, hadal, hadalShield));
        krakensMaw = new KrakensMaw(this, KrakensMaw.Settings.from(section(had, "krakens-maw")), hadal, hadalShield, sweep,
                bubbleFx, platforms, settings.viewRange);
        krakensMaw.slam = this::slam;
        narashiTest.addAlone("hadal-moves", ctx -> HadalSim.moves(ctx, hadal, hadalMelee, hadalShield, krakensMaw, hadalClip, items, weapons.get(HADAL_KNELL).orElseThrow()));
        narashiTest.addAlone("hadal-maw-recall", ctx -> HadalSim.mawRecall(ctx, hadal, krakensMaw));
        pm.registerEvents(krakensMaw, this);
        narashiTest.addAlone("krakens-maw", ctx -> HadalChecks.maw(ctx, krakensMaw, hadal));
        DrownedFear drownedFear = new DrownedFear(this, had == null || had.getBoolean("drowned-fear.enabled", true),
                had == null ? 10 : had.getDouble("drowned-fear.radius", 10), items, HADAL_KNELL);
        pm.registerEvents(drownedFear, this);
        narashiTest.add("drowned-fear", ctx -> HadalChecks.drowned(ctx, drownedFear));
        new TideCall(this, had == null || had.getBoolean("tide-call.enabled", true),
                had == null ? 0.03 : had.getDouble("tide-call.held-strike-chance-per-second", 0.03),
                hadal);
        SkippingStone skippingStone = new SkippingStone(had == null || had.getBoolean("skipping-stone.enabled", true),
                had == null ? 4 : had.getInt("skipping-stone.max-skips", 4), had == null ? 0.5 : had.getDouble("skipping-stone.min-speed", 0.5),
                had == null ? 20 : had.getDouble("skipping-stone.max-pitch", 20), hadal, bubbleFx);
        narashiTest.add("skipping-stone", ctx -> HadalChecks.skip(ctx, hadal, skippingStone));
        anchorBoat = new AnchorBoat(this, had == null || had.getBoolean("anchor-boat.enabled", true),
                had == null ? 0.25 : had.getDouble("anchor-boat.speed", 0.25), hadal);
        pm.registerEvents(anchorBoat, this);
        narashiTest.add("anchor-boat", ctx -> HadalChecks.boat(ctx, hadal, anchorBoat));
        // [hadal end]
        CombatListener.traceBedrockInput = getConfig().getBoolean("debug.trace-bedrock-input", false);
        CombatListener.log = getLogger();
        // KyutiCorgi's wind healing staff (Claude Code 2026-12-14; docs/KYUTI-DUET-BUILD.md)
        var kyu = cfg.getConfigurationSection("kyuti");
        kyutiFx = new com.houseofel.weapons.fx.KyutiFx(this, platforms, kyu == null ? 64 : kyu.getDouble("effects.view-range", 64), javaWind());
        WindPose windPose = new WindPose(this, p -> items.held(p).filter(it -> it.weapon().id().equals(KYUTI_STAFF)).isPresent(),
                p -> hadalClip.on(p) || items.held(p).filter(it -> java.util.Set.of(MIRIYOKU_SCYTHE, NARASHI_STAFF, DUCKY_LEEK).contains(it.weapon().id())).isPresent(),
                channel, kyutiFx, staffRings("kyuti_wheels.txt"));
        pm.registerEvents(windPose, this);
        windCarry = new WindCarry(this);
        windCarry.locked = m -> m instanceof org.bukkit.entity.Mob mob && hadal.pinned(mob);
        kyuti = new Kyuti(this, Kyuti.Settings.from(kyu), items, sweep, kyutiFx, windPose, windCarry, KYUTI_STAFF);
        pm.registerEvents(kyuti, this);
        narashiTest.add("kyuti-item", ctx -> KyutiChecks.item(ctx, weapons, items, kyuti));
        KyutiGusts kyutiGusts = new KyutiGusts(kyuti, KyutiGusts.Settings.from(section(kyu, "gusts")));
        kyuti.addHooks(kyutiGusts);
        narashiTest.add("kyuti-gusts", ctx -> KyutiChecks.gusts(ctx, kyuti, kyutiGusts));
        KyutiBreeze kyutiBreeze = new KyutiBreeze(kyuti, KyutiBreeze.Settings.from(section(kyu, "breeze")));
        kyuti.addHooks(kyutiBreeze);
        narashiTest.add("kyuti-breeze", ctx -> KyutiChecks.breeze(ctx, kyutiBreeze));
        KyutiSkillBar kyutiBar = new KyutiSkillBar(kyuti, KyutiSkillBar.Settings.from(section(kyu, "skill-bar")));
        pm.registerEvents(kyutiBar, this);
        KyutiHud kyutiHud = new KyutiHud(kyuti, KyutiHud.Settings.from(section(kyu, "hud")), platforms, channel);
        pm.registerEvents(kyutiHud, this);
        kyutiHud.skillBar(kyutiBar);
        KyutiClearingWind clearingWind = new KyutiClearingWind(kyuti, KyutiClearingWind.Settings.from(section(kyu, "clearing-wind")));
        kyutiBar.bind(0, "Clearing Wind", clearingWind.settings().cooldownMs(), clearingWind::press);
        narashiTest.add("kyuti-clearing-wind", ctx -> KyutiChecks.clearingWind(ctx, clearingWind));
        kyutiWhirl = new KyutiWhirl(kyuti, KyutiWhirl.Settings.from(section(kyu, "whirl")));
        pm.registerEvents(kyutiWhirl, this);
        kyutiBar.bind(1, "Whirl", kyutiWhirl.settings().cooldownMs(), kyutiWhirl::press);
        narashiTest.add("kyuti-whirl", ctx -> KyutiChecks.whirl(ctx, kyutiWhirl));
        kyutiPost = new KyutiPost(kyuti, KyutiPost.Settings.from(section(kyu, "pinwheel-post")));
        pm.registerEvents(kyutiPost, this);
        kyutiBar.bind(2, "Pinwheel Post", kyutiPost.settings().cooldownMs(), kyutiPost::press);
        narashiTest.add("kyuti-pinwheel-post", ctx -> KyutiChecks.post(ctx, kyutiPost));
        pm.registerEvents(new KyutiGauge(kyuti), this);
        narashiTest.add("kyuti-gauge", ctx -> KyutiChecks.gauge(ctx));
        kyutiEye = new KyutiEye(kyuti, KyutiEye.Settings.from(section(kyu, "eye-of-the-storm")));
        pm.registerEvents(kyutiEye, this);
        kyutiHud.eyeRunning(kyutiEye::running);
        narashiTest.add("kyuti-eye", ctx -> KyutiChecks.eye(ctx, kyutiEye));
        // her hidden features (Kyle 2026-12-14)
        KyutiShepherd shepherd = new KyutiShepherd(kyuti, KyutiShepherd.Settings.from(section(kyu, "shepherds-breeze")));
        kyuti.addHooks(shepherd);
        narashiTest.add("kyuti-shepherd", ctx -> KyutiChecks.shepherd(ctx, shepherd));
        KyutiSniffer sniffer = new KyutiSniffer(kyuti, KyutiSniffer.Settings.from(section(kyu, "sniffer-snack-wind")));
        kyuti.addHooks(sniffer);
        narashiTest.add("kyuti-sniffer", ctx -> KyutiChecks.sniffer(ctx, sniffer));
        KyutiGarden garden = new KyutiGarden(kyuti, KyutiGarden.Settings.from(section(kyu, "garden-breath")));
        pm.registerEvents(garden, this);
        narashiTest.add("kyuti-garden", ctx -> KyutiChecks.garden(ctx, garden));
        kyutiKite = new KyutiKite(kyuti, KyutiKite.Settings.from(section(kyu, "sunset-kite")));
        pm.registerEvents(kyutiKite, this);
        narashiTest.add("kyuti-kite", ctx -> KyutiChecks.kite(ctx, kyutiKite));
        narashiTest.addAlone("wind-bell", ctx -> HadalSim.windAndBell(ctx, hadal, hadalShield, kyutiWhirl, kyutiEye, windCarry));
        WeaponCommand.kyutiShow = new KyutiShow(kyuti, kyutiGusts, kyutiBreeze, clearingWind, kyutiWhirl, kyutiPost, kyutiEye, shepherd, sniffer, kyutiKite);
        // [kyuti end]
        pm.registerEvents(new CombatListener(items, platforms, settings, sweep, reapingArc, this::state, pactMenu, bubbleStream), this);
        pm.registerEvents(pact, this);
        SkillBar skillBar = new SkillBar(this, settings, items, platforms, MIRIYOKU_SCYTHE);
        pm.registerEvents(skillBar, this);
        veilStep = new VeilStep(this, settings, items, platforms, sweep, reapingArc, this::state, MIRIYOKU_SCYTHE, scytheFx, thirdPerson);
        pm.registerEvents(veilStep, this);
        reapersHook = new ReapersHook(this, settings, items, platforms, sweep, this::state, MIRIYOKU_SCYTHE, scytheFx, thirdPerson);
        pm.registerEvents(reapersHook, this);
        veilStep.onDash(p -> reapersHook.release(p, "Veil Step"));   // a dash lets go of the hook (both would steer her)
        skillBar.bind("Reaper's Hook", settings.skillBarReapersHookSlot, () -> settings.hookEnabled, reapersHook::press);
        crescent = new CleavingCrescent(this, settings, items, platforms, sweep, reapingArc, channel, this::state, effectCap,
                MIRIYOKU_SCYTHE, scytheFx, thirdPerson);
        crescent.thump(this::thump);
        crescent.onUmbraChange(forms::afterUmbraChange);
        pm.registerEvents(crescent, this);
        skillBar.bind("Cleaving Crescent", settings.skillBarCrescentSlot, () -> settings.crescentEnabled, crescent::press);
        eclipseShroud = new EclipseShroud(this, new com.houseofel.weapons.fx.AnchorFx(this, platforms, settings.viewRange),
                p -> !transform.changing(p) && items.held(p).filter(it -> it.weapon().id().equals(MIRIYOKU_SCYTHE) && it.isForm("eclipse")).isPresent());
        pm.registerEvents(eclipseShroud, this);
        StaffPose staffPose = new StaffPose(this, p -> items.held(p).filter(it -> it.weapon().id().equals(NARASHI_STAFF)).isPresent(),
                p -> hadalClip.on(p) || items.held(p).filter(it -> java.util.Set.of(MIRIYOKU_SCYTHE, DUCKY_LEEK, KYUTI_STAFF).contains(it.weapon().id())).isPresent(), channel);
        pm.registerEvents(staffPose, this);
        staffPose.sunset(shimmer::active);
        staffPose.effects(bubbleFx.nara());
        WeaponCommand.naraShow = staffPose::show;
        bubbleStream.pose(staffPose);
        bigBubble.pose(staffPose);
        bubbleFeeding.pose(staffPose);
        bubbleShield.pose(staffPose);
        bubbleRide.pose(staffPose);
        bubbleCarry.pose(staffPose);
        deepBreath.pose(staffPose);
        creeperScare.pose(staffPose);
        fireFizz.pose(staffPose);
        StaffShow staffShow = new StaffShow(bubbleFx.nara(), staffRings("nara_rings.txt"), staffPose);
        creeperScare.onBoo(staffShow::boo);
        new SunsetChecks(new SunsetChecks.Kit(this, items, weapons.get(NARASHI_STAFF).orElseThrow(), bubbleStream, bigBubble, bubbleFeeding,
                bubbleShield, bubbleLift, bubbleRide, bubbleCarry, soap, staffPose, bubbleFx.nara(),
                weapons.get(DUCKY_LEEK).orElseThrow(), leekPose)).addTo(narashiTest);
        CooldownIcon icons = new CooldownIcon(this, platforms);
        pm.registerEvents(icons, this);
        veilStep.icons(icons);
        reapersHook.icons(icons);
        crescent.icons(icons);
        twinRifts.icons(icons);
        noMining = new ScytheNoMining(this, settings, items, platforms, java.util.Set.of(MIRIYOKU_SCYTHE, NARASHI_STAFF, KYUTI_STAFF));
        pm.registerEvents(noMining, this);
        pm.registerEvents(new ScytheHold(this, settings, items, platforms, reapingArc, this::state, MIRIYOKU_SCYTHE), this);
        pm.registerEvents(new ModpackCheck(this, settings, platforms), this);
        pack = new JavaPackService(this, platforms, cfg.getConfigurationSection("java-pack"));
        pm.registerEvents(pack, this);

        WeaponCommand.scytheShow = new ScytheShow(this, items, MIRIYOKU_SCYTHE, reapingArc, veilStep, reapersHook, crescent, twinRifts, transform);
        getServer().getWorlds().forEach(ScytheShow::sweepDummies);
        ScytheChecks scytheChecks = new ScytheChecks(this, items, weapons.get(MIRIYOKU_SCYTHE).orElseThrow(), settings, scytheFx, standStill,
                transform, forms, thirdPerson, crescent, reapersHook, exhale, pact, this::state);
        scytheChecks.addTo(narashiTest);

        core = (HELCore) pm.getPlugin("HEL-Core");
        WeaponCommand.threat = threat;
        WeaponCommand.kyuti = kyuti;
        core.registerSubcommand("weapon", new WeaponCommand(weapons, items, forms, settings, this::state, pact));

        getServer().getOnlinePlayers().forEach(this::load);
        getServer().getScheduler().runTaskTimer(this, this::tick, 2L, 2L);
        getServer().getScheduler().runTaskTimer(this, pactFx::follow, 1L, 1L);   // Bedrock Pact cubes follow their player
        // stray Pact carriers from a crash (they are not saved, but a chunk could have kept one)
        getServer().getWorlds().forEach(world -> world.getEntitiesByClass(org.bukkit.entity.TextDisplay.class).forEach(e -> {
            if (e.getScoreboardTags().contains(PactFx.CARRIER_TAG)) e.remove();
        }));
        int strays = getServer().getWorlds().stream().mapToInt(com.houseofel.weapons.fx.ScytheFx::sweepStrays).sum();
        if (strays > 0) getLogger().info("[scythe fx] removed " + strays + " effect entities a crash left behind");
        getLogger().info("HEL-Weapons enabled: " + weapons.all().size() + " weapon(s), " + skills.all().size()
                + " skill(s), " + settings.hits.size() + "-hit Reaping Arc, Pact " + Math.round(settings.pactSingleShare * 100)
                + "% / Eclipse pool " + Math.round(settings.pactEclipsePool * 100) + "% within "
                + (settings.pactRange > 0 ? (int) settings.pactRange + " blocks" : "any distance") + ".");
    }

    /** Something very heavy hit the ground at {@code at}: a short camera kick for players nearby, weaker with distance. */
    /** Kraken's Maw lands: the whole screen shakes, felt up to 40 blocks away, with a second, softer jolt. */
    private void slam(org.bukkit.Location at) {
        for (int jolt = 0; jolt < 2; jolt++) {
            double strength = jolt == 0 ? 1 : 0.45;
            org.bukkit.Bukkit.getScheduler().runTaskLater(this, () -> {
                for (var p : at.getWorld().getPlayers()) {
                    double d = p.getLocation().distance(at);
                    if (d > 40) continue;
                    double k = strength * Math.min(1, 1.25 - d / 40);
                    if (platforms.isBedrock(p)) {
                        com.houseofel.weapons.fx.BedrockFx.shake(p, 1.1 * k, 0.7, false);
                        com.houseofel.weapons.fx.BedrockFx.shake(p, 0.7 * k, 0.6, true);
                    } else channel.send(p, ClientChannel.thumpBytes(1.27 * k));   // over 100%: the mod's long shake (0.4.1+)
                }
            }, 8L * jolt);
        }
    }

    private void thump(org.bukkit.Location at, double strength) {
        for (var p : at.getWorld().getPlayers()) {
            double d = p.getLocation().distance(at);
            if (d > 14) continue;
            double k = strength * (1 - d / 18);
            if (platforms.isBedrock(p)) com.houseofel.weapons.fx.BedrockFx.shake(p, 0.35 * k, 0.3, false);
            else channel.send(p, ClientChannel.thumpBytes(k));
        }
    }

    @Override
    public void onDisable() {
        if (core != null) core.unregisterSubcommand("weapon");
        if (pactFx != null) pactFx.clear();
        if (noMining != null) noMining.clearAll();
        if (transform != null) transform.clear();
        if (standStill != null) standStill.clear();
        if (veilStep != null) veilStep.clear();
        if (eclipseShroud != null) eclipseShroud.clear();
        if (reapersHook != null) reapersHook.clear();
        if (crescent != null) crescent.clear();
        if (bigBubble != null) bigBubble.clear();
        if (bubbleFx != null) bubbleFx.clear();
        if (bubbleShield != null) bubbleShield.clear();
        if (bubbleLift != null) bubbleLift.clear();
        if (bubbleCarry != null) bubbleCarry.clear();
        if (bubbleRide != null) bubbleRide.clear();
        if (bubbleFx != null && bubbleFx.nara() != null) bubbleFx.nara().clear();   // last: the skills' own endings draw too
        if (twinRifts != null) twinRifts.clear();
        if (scytheFx != null) scytheFx.clear();
        if (scytheHand != null) scytheHand.clear();
        if (hadal != null) hadal.clear();
        if (hadalShield != null) hadalShield.clear();
        if (threat != null) threat.clear();
        if (krakensMaw != null) krakensMaw.clear();
        if (anchorBoat != null) anchorBoat.clear();
        if (sonicSpeed != null) sonicSpeed.clear();
        if (allMightChop != null) allMightChop.clear();
        if (duckyAura != null) duckyAura.clear();
        if (pearlLook != null) pearlLook.clear();
        if (leekPlain != null) leekPlain.clear();
        if (noteLook != null) noteLook.clear();
        if (leekGuard != null) leekGuard.clear();
        if (leekPose != null) leekPose.clear();
        if (kyuti != null) kyuti.saveAll();
        if (kyutiWhirl != null) kyutiWhirl.clear();
        if (kyutiPost != null) kyutiPost.clear();
        if (kyutiEye != null) kyutiEye.clear();
        if (kyutiKite != null) kyutiKite.clear();
        if (windCarry != null) windCarry.clear();      // whatever happens, nobody stays hanging in the air
        if (kyutiFx != null) kyutiFx.clear();
        getServer().getOnlinePlayers().forEach(this::save);
        if (pack != null) pack.stop();
        if (channel != null) channel.unregister();
        getServer().getMessenger().unregisterIncomingPluginChannel(this);
    }

    private static org.bukkit.configuration.ConfigurationSection section(org.bukkit.configuration.ConfigurationSection parent,
                                                                     String path) {
        return parent == null ? null : parent.getConfigurationSection(path);
    }

    private java.util.Optional<WeaponItems.Held> scythe(Player p) {
        return items.held(p).filter(h -> h.weapon().id().equals(MIRIYOKU_SCYTHE));
    }

    public PlayerWeaponState state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), k -> new PlayerWeaponState(0));
    }

    private void load(Player p) {
        var pdc = p.getPersistentDataContainer();
        Double umbra = pdc.has(UMBRA_KEY, PersistentDataType.DOUBLE) ? pdc.get(UMBRA_KEY, PersistentDataType.DOUBLE)
                : pdc.has(UMBRA_KEY, PersistentDataType.INTEGER) ? (double) pdc.get(UMBRA_KEY, PersistentDataType.INTEGER) : null;
        states.put(p.getUniqueId(), new PlayerWeaponState(umbra == null ? 0 : Math.min(umbra, settings.umbraMax)));
    }

    private void save(Player p) {
        PlayerWeaponState s = states.get(p.getUniqueId());
        if (s != null) p.getPersistentDataContainer().set(UMBRA_KEY, PersistentDataType.DOUBLE, s.umbra.value());
    }

    /** miriyoku's scythe: "voxel" (chunky, Kyle 2026-12-16) or "classic" (the approved model of 2026-11-04). */
    static void scytheStyle(String style) {
        for (String form : new String[]{"normal", "eclipse"}) {
            String id = "hel_weapons:miriyoku_scythe_" + form;
            if ("classic".equalsIgnoreCase(style)) WeaponItems.LOOKS.remove(id);
            else WeaponItems.LOOKS.put(id, id + "_v");
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        load(event.getPlayer());
        items.refreshLooks(event.getPlayer().getInventory());
        items.refreshLooks(event.getPlayer().getEnderChest());
        int moved = items.migrateBase(event.getPlayer().getInventory()) + items.migrateBase(event.getPlayer().getEnderChest());
        if (moved > 0) getLogger().info("[items] " + event.getPlayer().getName() + ": " + moved + " weapon(s) moved to their new base item");
    }

    /** Narashi's effects for Java viewers; its list of models missing or broken = they see none of them, never an error. */
    private com.houseofel.weapons.fx.ScytheFxJava javaBubbles() {
        try (var in = new java.io.InputStreamReader(java.util.Objects.requireNonNull(getResource("nara_java.json")), java.nio.charset.StandardCharsets.UTF_8)) {
            return new com.houseofel.weapons.fx.NaraDisplays(this, new com.houseofel.weapons.engine.NaraFrames(in));
        } catch (java.io.IOException | RuntimeException e) {
            getLogger().log(java.util.logging.Level.WARNING, "[narashi fx] no effects for Java", e);
            return null;
        }
    }

    /** KyutiCorgi's effects for Java viewers, in the same way. */
    private com.houseofel.weapons.fx.ScytheFxJava javaWind() {
        try (var in = new java.io.InputStreamReader(java.util.Objects.requireNonNull(getResource("kyuti_java.json")), java.nio.charset.StandardCharsets.UTF_8)) {
            return new com.houseofel.weapons.fx.KyutiDisplays(this, new com.houseofel.weapons.engine.KyutiFrames(in));
        } catch (java.io.IOException | RuntimeException e) {
            getLogger().log(java.util.logging.Level.WARNING, "[kyuti fx] no effects for Java", e);
            return null;
        }
    }

    private com.houseofel.weapons.engine.StaffRings staffRings(String file) {
        return new com.houseofel.weapons.engine.StaffRings(new java.io.InputStreamReader(
                java.util.Objects.requireNonNull(getResource(file)), java.nio.charset.StandardCharsets.UTF_8));
    }

    /** miriyoku's skills for Java viewers. Its list of pictures missing or broken = they see the poses only, never an error. */
    private void javaScythe() {
        try (var in = new java.io.InputStreamReader(java.util.Objects.requireNonNull(getResource("scythe_java.json")), java.nio.charset.StandardCharsets.UTF_8)) {
            var frames = new com.houseofel.weapons.engine.ScytheFrames(in);
            try (var leek = new java.io.InputStreamReader(java.util.Objects.requireNonNull(getResource("leek_java.json")), java.nio.charset.StandardCharsets.UTF_8)) {
                frames.add(leek);
            }
            leekFx.frames(frames);
            javaFrames = frames;
            scytheFx.java(new com.houseofel.weapons.fx.ScytheDisplays(this, frames));
            scytheHand = new com.houseofel.weapons.fx.ScytheHand(platforms, frames, channel, settings.viewRange);
            thirdPerson.onItemShown(scytheHand::again);
            getServer().getScheduler().runTaskTimer(this, () -> {
                for (Player p : getServer().getOnlinePlayers()) {
                    var held = scythe(p);
                    scytheHand.tick(p, held.isEmpty() ? null : thirdPerson.playing(p), thirdPerson.skillTicks(p), held.isPresent() && held.get().isForm("eclipse"));
                }
            }, 1L, 1L);
        } catch (java.io.IOException | RuntimeException e) {
            getLogger().log(java.util.logging.Level.WARNING, "[scythe fx] no Java pictures", e);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        save(event.getPlayer());
        states.remove(event.getPlayer().getUniqueId());
        umbraSent.remove(event.getPlayer().getUniqueId());
        bedrockHiddenAt.remove(event.getPlayer().getUniqueId());
        thirdPerson.forget(event.getPlayer().getUniqueId());
        if (duckyLeek != null) duckyLeek.forget(event.getPlayer().getUniqueId());
        if (duckyAura != null) duckyAura.forget(event.getPlayer().getUniqueId());
        if (leekPlain != null) leekPlain.forget(event.getPlayer().getUniqueId());
        if (scytheHand != null) scytheHand.forget(event.getPlayer().getUniqueId());
        heldLastTick.remove(event.getPlayer().getUniqueId());
        pactMenu.forget(event.getPlayer().getUniqueId());
        bubbleStream.forget(event.getPlayer().getUniqueId());
    }

    /** Last Umbra bar state sent to each modded client ("value|form"), so changes go out at once and nothing else does. */
    private final Map<UUID, String> umbraSent = new ConcurrentHashMap<>();
    /** When each Bedrock player's bar was last hidden (weapon put away), for the hidden-state resends. */
    private final Map<UUID, Long> bedrockHiddenAt = new ConcurrentHashMap<>();

    /**
     * Every 2 ticks: third-person animation states and the Umbra display. Once a second: the Eclipse drain.
     * Umbra display (Kyle 2026-11-05: a bar of void shards above the hunger bar):
     * <ul>
     *   <li>Java with the client mod: houseofel:weapon op 3, drawn by the mod;</li>
     *   <li>Bedrock: a hidden tip message with the bar's code (UmbraCode), sent by HEL-WeaponsExt and drawn by the
     *       HEL-Weapons Bedrock pack's HUD; sent when it changes ("x" hides it when the weapon is put away);</li>
     *   <li>anyone else (Java without the mod, or Bedrock with umbra.bedrock-hud off): "Umbra x / 100" text.</li>
     * </ul>
     */
    private void tick() {
        ticks += 2;
        long now = System.currentTimeMillis();
        if (ticks % 10 == 0) pact.tick();   // Pact link markers
        for (Player p : getServer().getOnlinePlayers()) {
            var held = scythe(p);   // these systems are the scythe's (Narashi's staff has none of them)
            boolean holds = held.isPresent();
            thirdPerson.tick(p, holds, now);
            // Umbra earned while the scythe was put away (Pact) counts; the form change waits until she holds it
            if (holds && heldLastTick.add(p.getUniqueId())) forms.afterUmbraChange(p);
            else if (!holds) heldLastTick.remove(p.getUniqueId());
            if (holds && ticks % 20 == 0) forms.drain(p);   // Eclipse Form drains Umbra once a second
            held = scythe(p);                                // the drain may have switched the form
            holds = held.isPresent();
            if (ClientChannel.hasMod(p)) {
                boolean eclipse = holds && held.get().isForm("eclipse");
                double value = state(p).umbra.value();
                String key = holds ? value + "|" + eclipse : "hidden";
                if (!key.equals(umbraSent.put(p.getUniqueId(), key)) || (holds && ticks % 20 == 0)) {
                    channel.umbra(p, value, holds ? settings.umbraMax : 0, eclipse);
                }
            } else if (settings.bedrockUmbraHud && platforms.isBedrock(p)) {
                boolean eclipse = holds && held.get().isForm("eclipse");
                String code = holds ? com.houseofel.weapons.engine.UmbraCode.encode(state(p).umbra.value(),
                        settings.umbraMax, eclipse) : com.houseofel.weapons.engine.UmbraCode.HIDDEN;
                String before = umbraSent.put(p.getUniqueId(), code);
                if (!holds && before != null && !before.equals(code)) bedrockHiddenAt.put(p.getUniqueId(), now);
                // Bedrock brings back OLDER tips once the latest one times out (Kyle 2026-11-05: the bar "increased"
                // after switching items), so the current state is re-sent every second - the hidden state too, for a
                // while after the weapon is put away - and a stale tip is overwritten at once.
                Long hiddenAt = bedrockHiddenAt.get(p.getUniqueId());
                boolean heartbeat = ticks % 20 == 0
                        && (holds || (hiddenAt != null && now - hiddenAt < settings.bedrockHudHiddenResendMs));
                if ((!code.equals(before) && (holds || before != null)) || heartbeat) {
                    com.houseofel.weapons.fx.BedrockFx.hudText(p, com.houseofel.weapons.engine.UmbraCode.TIP_PREFIX + code);
                }
            } else if (holds && settings.umbraActionBar && ticks % 20 == 0) {
                p.sendActionBar(Component.text("Umbra " + state(p).umbra.shown() + " / " + settings.umbraMax,
                        TextColor.color(0xB07CC6)));
            }
        }
    }
}
