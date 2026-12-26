package com.houseofel.weapons;

import com.houseofel.weapons.fx.AnchorFx;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Consumable;
import io.papermc.paper.datacomponent.item.ItemAttributeModifiers;
import io.papermc.paper.datacomponent.item.SwingAnimation;
import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.inventory.EquipmentSlotGroup;
import com.houseofel.weapons.engine.HadalRules;
import com.houseofel.weapons.engine.SkillDefinition;
import com.houseofel.weapons.engine.SkillTag;
import com.houseofel.weapons.fx.BubbleFx;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * Kyle's <b>Hadal Knell</b> (chained anchor; kit 2026-10-12/13; built by Claude Duet 2026-12-12; round 2 from his test
 * notes 2026-12-15). The core loop, <b>Throw &amp; Pull</b>, everything on right click:
 * <ul>
 *   <li>Anchor in hand: hold + release throws it at once, in three stages: light, medium, far. A light throw hooks the
 *       first mob it meets; medium and far go through normal mobs.</li>
 *   <li>Anchor loose: holding right click pulls it in, faster the longer it's held.</li>
 *   <li>It bites into any solid block (<b>stuck</b>; visual only) the way it flew in. Pulling it then (see stuck()):
 *       everything on the chain is locked for 5 s, then it tears loose, shoots back and yanks along what it hits. <b>Sneak-pull</b> hauls him to it, and he can stand on it.</li>
 *   <li>Heavy mobs (named list) act like a moving stuck anchor.</li>
 *   <li>The <b>great throw</b> (2026-12-16): a held Wrecking Swing lets the anchor go toward the cursor, up to 100 blocks;
 *       after 20 it drags him and whoever crouches by the chain along. A fleeing heavy mob past 16 blocks drags him and
 *       anyone holding the chain); holding pull overrides.</li>
 *   <li><b>No damage</b>, none of his weapon (Kyle 2026-12-19: "fully control only"): it slows, locks, drags and throws.</li>
 *   <li>The chain <b>wraps</b> around blocks: bend points where a block cuts the line, removed when it's clear again;
 *       pulled anchors come back along the bends; snares check every segment.</li>
 *   <li>Safety: no fall damage after any drag / haul / launch; the chain snaps and the anchor recalls before dragging
 *       anyone toward lava or the void; he stops at a wall mid-drag; logout / death / world change / long teleport /
 *       the anchor's chunk unloading = it snaps back to his hand.</li>
 * </ul>
 * <b>Weight</b> (Kyle 2026-12-14: "it is heavy ... for now, it feels so light"): he drags it along his side (item model);
 * holding right click heaves it overhead slowly and slows him; it flies slower and drops faster, pulls get going slowly, and after a catch
 * he needs recover-ms before the next throw. His arm swings slowly (swing-ticks, attack speed). Walking with it is not
 * slowed (Ballast, his call 2026-10-13).
 * <p>Look: a rusted 3D anchor as big as he is ({@link AnchorFx}, tools/weapons/make_anchor3d.py), rusted chain links; a
 * loop of chain in his hand while it is out (weapon form "out").
 */
public final class HadalKnell implements Listener {
    public static final SkillDefinition DEFINITION = new SkillDefinition("throw_pull", "Throw & Pull",
            Set.of(SkillTag.CONTROL, SkillTag.UTILITY));
    public static final List<String> HEAVY_DEFAULT = List.of("RAVAGER", "IRON_GOLEM", "WARDEN", "ELDER_GUARDIAN", "WITHER", "ENDER_DRAGON");

    public enum State { HAND, FLYING, STUCK, LYING, HOOKED, CARRIED }

    public record Settings(long mediumMs, long farMs, double[] throwSpeeds, double gravity, double chain, double throwChain,
                           int rampTicks, double pullMin, double pullMax, double ripSpeed, double catchRadius,
                           int tautTicks, int lockTicks, double chainedSlow, double pullIn, double snareRadius, double hitRadius,
                           List<String> heavy, int maxBends, double teleportSnap, long recoverMs, double chargeSlow,
                           int swingTicks, double handSpeed, double outSpeed, double[] feeds, double towRange, double towFree,
                           double towStart, double towSpeed) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            List<String> heavy = c.getStringList("heavy");
            return new Settings(c.getLong("stages.medium-ms", 700), c.getLong("stages.far-ms", 1800),
                    new double[]{c.getDouble("stages.light-speed", 0.65), c.getDouble("stages.medium-speed", 1.3), c.getDouble("stages.far-speed", 2.1)},
                    c.getDouble("gravity", 0.07), c.getDouble("chain-length", 16), c.getDouble("throw-chain-length", 50),
                    c.getInt("pull.ramp-ticks", 50), c.getDouble("pull.min-speed", 0.12), c.getDouble("pull.max-speed", 1.15),
                    c.getDouble("pull.rip-speed", 1.5), c.getDouble("pull.catch-radius", 1.3),
                    (int) Math.round(c.getDouble("snare.empty-seconds", 2.3) * 20), (int) Math.round(c.getDouble("snare.lock-seconds", 5) * 20),
                    c.getDouble("snare.chained-slow", 0.5), c.getDouble("snare.pull-in", 3), c.getDouble("snare.radius", 0.9),
                    c.getDouble("hit-radius", 0.5), heavy.isEmpty() ? HEAVY_DEFAULT : heavy,
                    c.getInt("max-bends", 12), c.getDouble("teleport-snap-distance", 24), c.getLong("weight.recover-ms", 700),
                    c.getDouble("weight.charge-slowdown", 0.45), c.getInt("weight.swing-ticks", 26),
                    c.getDouble("weight.attack-speed-hand", 0.6), c.getDouble("weight.attack-speed-out", 0.29),
                    new double[]{c.getDouble("pressure.impact", 4), c.getDouble("pressure.return-strike", 4), c.getDouble("pressure.snare", 10)},
                    c.getDouble("tow.range", 100), c.getDouble("tow.free-blocks", 20), c.getDouble("tow.start-speed", 0.95),
                    c.getDouble("tow.speed", 1.9));
        }
    }

    public final class Anchor {
        final UUID owner;
        World world;
        Vector pos = new Vector(), vel = new Vector();
        State state = State.HAND;
        double charge, fallFrom;
        boolean returning, heavy, maxCharge;
        LivingEntity hooked;
        final List<Vector> bends = new ArrayList<>();   // from the anchor's side toward Kyle
        int pullTicks;
        boolean pulling, sneakPull;
        /** Ticks since he began to pull it while it is stuck; snapped = the line is taut round mobs, which are locked. */
        int tense;
        boolean snapped;
        /** It tore loose and comes back on its own. */
        boolean ripped;
        /** The great throw out of a held Wrecking Swing: flies straight, then drags him (towPull) until he reaches it. */
        boolean tow, towPull;
        Vector towDir;
        double towFlown, towBest;
        int towStuck;
        /** Ticks the tow has had him well off the ground, and then his way down beside the anchor. */
        int towAir;
        HadalLanding landing;
        /** What his body does on that ride. */
        final HadalRide ride = new HadalRide();
        /** He walked while he hauled at it: from then on only his arms do. */
        boolean strolled;
        /** Rammed in beside him for the bell: shown there (its game place is under him). null = where it is. */
        Planted planted;
        /** The bend he has already gone round while being pulled. */
        Vector passed;
        /** Wrecking Swing moves it. */
        boolean swinging;
        boolean testPull, testSneak;
        /** Mobs the line has caught, in order along it from the anchor: it runs round them wherever they or he go. */
        final List<Held> loops = new ArrayList<>();
        /** Ship's Bell: until then (ms) everything it holds cannot move. */
        long lockedUntil;

        boolean holds(Entity e) {
            for (Held h : loops) if (h.mob.equals(e)) return true;
            return false;
        }
        /** The last line from its last bend to him that nothing cut. */
        Vector clearLast, clearMe;
        final Map<UUID, Long> struck = new HashMap<>();
        UUID carrier;
        /** Set down beside the friend who carries it, while his hands are full of leek (the Chop). */
        Vector stood;
        double stoodYaw;
        /** Where the crown points (unit), kept while it isn't moving. */
        Vector face = new Vector(0, -1, 0);
        long homeAt;
        AnchorFx.Drawn drawn;
        int age;

        Anchor(UUID owner) {
            this.owner = owner;
        }

        public State state() {
            return state;
        }

        /** Where it is seen stuck ... */
        Vector seen() {
            return planted == null ? pos : planted.pos;
        }

        /** ... and which way its crown points there. */
        Vector seenFace() {
            return planted == null ? face : planted.face;
        }

        public Vector position() {
            return pos.clone();
        }

        public World world() {
            return world;
        }
    }

    /** The bell's anchor: where he stood and faced, where it is seen. */
    static final class Planted {
        final Vector feet, real;
        final double yaw;
        Vector pos, face;

        Planted(Vector feet, double yaw, Vector real) {
            this.feet = feet;
            this.yaw = yaw;
            this.real = real;
        }

        /** As {@code clip} has it at tick {@code t}. */
        Planted at(HadalMoves.Clip clip, int t) {
            double[] k = clip.anchor()[clip.frame(t)];
            face = HadalMoves.out(k[3], k[4], k[5], yaw).normalize();
            pos = AnchorFx.bite(feet.clone().add(HadalMoves.out(k[0], k[1], k[2], yaw)), face);
            return this;
        }
    }

    /** A mob on the chain; {@code slot} = how many bends lie between the anchor and it. */
    static final class Held {
        final LivingEntity mob;
        int slot;
        /** Where the Ship's Bell pinned it (null = free to struggle). */
        Location pin;
        boolean slowed;

        Held(LivingEntity mob, int slot) {
            this.mob = mob;
            this.slot = slot;
        }
    }

    /** A corner the chain runs round; {@code out} points away from the block (where there is room for him). */
    static final class Bend extends Vector {
        final Vector out;

        Bend(Vector at, Vector out) {
            super(at.getX(), at.getY(), at.getZ());
            this.out = out.lengthSquared() < 1e-6 ? new Vector(0, 1, 0) : out.clone().normalize();
        }
    }

    /** Weapon forms: the anchor in hand / only the chain (the anchor is out). */
    public static final String FORM_HAND = "normal", FORM_OUT = "out";
    private static final NamespacedKey HEFT = new NamespacedKey(WeaponItems.NAMESPACE, "hadal_heft"),
            SLOW_ARM = new NamespacedKey(WeaponItems.NAMESPACE, "hadal_attack_speed");

    private final Plugin plugin;
    private final Settings s;
    private final WeaponItems items;
    private final Sweep sweep;
    final PlatformService platforms;
    private final BubbleFx chunks;
    private final String weaponId;
    private final double viewRange;
    private final AnchorFx fx;
    /** A heavy thud near players: (where, strength 0..1) - camera kick on both platforms; set by HELWeapons. */
    java.util.function.BiConsumer<Location, Double> thump = (at, strength) -> { };
    /** Last right click: a press on a block in reach may never count as "using" the item, so pulls read this too. */
    private final Map<UUID, Long> clicked = new HashMap<>();
    private final Map<UUID, Integer> stageShown = new HashMap<>();
    /** Left click held down, as the client mod reports it (0.3.7+): until when that is believed. */
    private final Map<UUID, Long> attackHeld = new HashMap<>();
    /** The last push of {@link #tug} on someone, and when. */
    private final Map<UUID, Vector> tugged = new HashMap<>();
    private final Map<UUID, Long> tuggedAt = new HashMap<>();
    final HadalCharge marks;
    final HadalPerch perch;
    final HadalForce force;
    /** Held by something else (Kraken's Maw's goo): neither chained nor hooked nor dragged by the anchor. */
    java.util.function.Predicate<Entity> taken = e -> false;
    /** Set by HadalMelee: is a Wrecking Swing running for this owner? (a swing flag left behind froze the anchor) */
    java.util.function.Predicate<UUID> swingRunning = id -> false;
    /** What his body does (set by HELWeapons). */
    HadalClip clips;
    /** A friend who carries the anchor needs both hands (ducky's Chop); set by HELWeapons. */
    java.util.function.Predicate<Player> chopping = p -> false;
    /** This throw is going to skip over water (Skipping Stone). */
    java.util.function.Predicate<Player> skips = p -> false;
    private final Map<UUID, Location> lastSpot = new HashMap<>();
    private long ticks;
    /** duet-test stand-ins (HadalSim): players Bukkit doesn't list. */
    final Map<UUID, Player> standIns = new HashMap<>();
    final Map<UUID, Anchor> anchors = new HashMap<>();
    private final Map<UUID, Long> chargeStart = new HashMap<>(), safeUntil = new HashMap<>();
    /** Left click handlers by "hand" / "out" (Heavy Bash / Wrecking Swing). */
    private final Map<String, java.util.function.Consumer<Player>> swing = new HashMap<>();
    /** Pressure meter feed (role actions): (owner, amount). */
    private final List<BiConsumer<UUID, Double>> pressure = new ArrayList<>();
    /** Kyle was moved by his own chain (drag / haul): Mooring Line holders move with him. */
    private final List<BiConsumer<Player, Vector>> moved = new ArrayList<>();
    private long throwsCount, strikes;

    public HadalKnell(Plugin plugin, Settings settings, WeaponItems items, Sweep sweep, PlatformService platforms,
                      BubbleFx chunks, String weaponId, double viewRange) {
        this.plugin = plugin;
        this.s = settings;
        this.items = items;
        this.sweep = sweep;
        this.platforms = platforms;
        this.chunks = chunks;
        this.weaponId = weaponId;
        this.viewRange = viewRange;
        this.force = new HadalForce(plugin);
        this.perch = new HadalPerch(plugin);
        this.marks = new HadalCharge(platforms);
        this.fx = new AnchorFx(plugin, platforms, viewRange);
        items.customize(weaponId, this::heavyItem);
        CombatListener.ROUTES.put(DEFINITION.id(), this::input);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    public Settings settings() {
        return s;
    }

    AnchorFx fx() {
        return fx;
    }

    /**
     * The arm swing's item components, by name: we build against Paper 26.1.2, where it is minecraft:swing_animation;
     * 26.3 (the dev server) split it into attack_animation and interact_animation.
     */
    static final List<io.papermc.paper.datacomponent.DataComponentType.Valued<SwingAnimation>> ARM_SWING = armSwing();

    @SuppressWarnings("unchecked")
    private static List<io.papermc.paper.datacomponent.DataComponentType.Valued<SwingAnimation>> armSwing() {
        List<io.papermc.paper.datacomponent.DataComponentType.Valued<SwingAnimation>> out = new ArrayList<>();
        for (String name : new String[]{"swing_animation", "attack_animation", "interact_animation"}) {
            var t = org.bukkit.Registry.DATA_COMPONENT_TYPE.get(NamespacedKey.minecraft(name));
            if (t instanceof io.papermc.paper.datacomponent.DataComponentType.Valued<?> v) {
                out.add((io.papermc.paper.datacomponent.DataComponentType.Valued<SwingAnimation>) v);
            }
        }
        return List.copyOf(out);
    }

    /** The item itself feels heavy on any Java client: a slow arm swing, a long dip after each hit, a heaving hold. */
    private void heavyItem(ItemStack stack) {
        BubbleStream.holdToUse(stack);
        boolean out = FORM_OUT.equals(stack.getPersistentDataContainer().get(WeaponItems.FORM, org.bukkit.persistence.PersistentDataType.STRING));
        stack.setData(DataComponentTypes.CONSUMABLE, Consumable.consumable().consumeSeconds(BubbleStream.HOLD_SECONDS)
                // in hand: the trident's raised arm (heaved overhead); out: both arms on the chain
                .animation(out ? ItemUseAnimation.BOW : ItemUseAnimation.TRIDENT)
                .sound(net.kyori.adventure.key.Key.key("minecraft", "intentionally_empty")).hasConsumeParticles(false).build());
        for (var type : ARM_SWING) {
            stack.setData(type, SwingAnimation.swingAnimation().type(SwingAnimation.Animation.WHACK).duration(s.swingTicks()).build());
        }
        // one click = one swing = one hit: the client may not start the next swing until this one's cooldown is over
        stack.setData(DataComponentTypes.MINIMUM_ATTACK_CHARGE, 1f);
        stack.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.itemAttributes().addModifier(Attribute.ATTACK_SPEED,
                new AttributeModifier(SLOW_ARM, (out ? s.outSpeed() : s.handSpeed()) - 4, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND)).build());
    }

    /** The item in his hand shows the anchor, or only its chain while it is out (and older copies get the heavy setup). */
    private void syncItem(Player p) {
        var held = items.held(p).filter(h -> h.weapon().id().equals(weaponId));
        if (held.isEmpty()) return;
        Anchor a = anchors.get(p.getUniqueId());
        String want = a == null || a.state == State.HAND ? FORM_HAND : FORM_OUT;
        ItemStack stack = p.getInventory().getItemInMainHand();
        if (held.get().isForm(want) && ARM_SWING.stream().allMatch(stack::hasData) && stack.hasData(DataComponentTypes.MINIMUM_ATTACK_CHARGE)) return;
        held.get().weapon().form(want).ifPresent(f -> {
            items.refresh(new WeaponItems.Held(held.get().weapon(), f, stack));
            p.getInventory().setItemInMainHand(stack);
        });
    }

    /** Slower while he heaves it up and throws. */
    private void heft(Player p, boolean on) {
        AttributeInstance at = p.getAttribute(Attribute.MOVEMENT_SPEED);
        if (at == null || (at.getModifier(HEFT) != null) == on) return;
        if (on) at.addModifier(new AttributeModifier(HEFT, -s.chargeSlow(), AttributeModifier.Operation.ADD_SCALAR));
        else at.removeModifier(HEFT);
    }

    public void onSwing(String context, java.util.function.Consumer<Player> h) {
        swing.put(context, h);
    }

    public void onPressure(BiConsumer<UUID, Double> l) {
        pressure.add(l);
    }

    public void onMoved(BiConsumer<Player, Vector> l) {
        moved.add(l);
    }

    /** houseofel:weapon_input from the client mod: left click went down (or still is) / up. */
    void attackHeld(UUID id, boolean down) {
        if (down) attackHeld.put(id, System.currentTimeMillis() + 900);
        else attackHeld.remove(id);
    }

    boolean attackHeld(UUID id) {
        Long until = attackHeld.get(id);
        return until != null && System.currentTimeMillis() < until;
    }

    Player player(UUID id) {
        Player p = Bukkit.getPlayer(id);
        return p != null ? p : standIns.get(id);
    }

    public Anchor anchor(Player p) {
        return anchors.computeIfAbsent(p.getUniqueId(), Anchor::new);
    }

    public boolean holdsWeapon(Player p) {
        return items.held(p).map(h -> h.weapon().id().equals(weaponId)).orElse(false);
    }

    /** "In hand" = holding the weapon with the anchor home. */
    public boolean inHand(Player p) {
        Anchor a = anchors.get(p.getUniqueId());
        return holdsWeapon(p) && (a == null || a.state == State.HAND);
    }

    void feedPressure(UUID owner, double amount) {
        pressure.forEach(l -> l.accept(owner, amount));
    }

    // ------------------------------------------------------------------ input

    private void input(Player p, String kind) {
        Anchor a = anchor(p);
        if (kind.equals("swing")) {
            var h = swing.get(a.state == State.HAND ? "hand" : "out");
            if (h != null) h.accept(p);
            return;
        }
        clicked.put(p.getUniqueId(), System.currentTimeMillis());
        if (a.state == State.HAND && !chargeStart.containsKey(p.getUniqueId())
                && System.currentTimeMillis() - a.homeAt >= s.recoverMs()) {
            chargeStart.put(p.getUniqueId(), System.currentTimeMillis());
            clips.off(p);
            p.getWorld().playSound(p.getLocation(), "block.chain.step", 0.8f, 0.5f);
            p.getWorld().playSound(p.getLocation(), "block.heavy_core.place", 0.7f, 0.5f);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        if (items.read(event.getItem()).map(h -> h.weapon().id().equals(weaponId)).orElse(false)) event.setCancelled(true);
    }

    // ------------------------------------------------------------------ every tick

    private void tick() {
        long now = System.currentTimeMillis();
        ticks++;
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            boolean holds = holdsWeapon(p);
            Long start = chargeStart.get(id);
            if (start != null && (!p.isHandRaised() || !holds)) {
                chargeStart.remove(id);
                stageShown.remove(id);
                marks.hide(p);
                if (holds && anchor(p).state == State.HAND) {   // let go = it flies, at once (Kyle 2026-12-15)
                    throwAnchor(p, anchor(p), now - start);
                    clicked.remove(id);
                    p.swingMainHand();
                }
            } else if (start != null) {
                clips.keep(p, "heave");
                stage(p, HadalRules.stage(now - start, s.mediumMs(), s.farMs()));
                marks.show(p, HadalRules.marks(now - start, s.mediumMs(), s.farMs()));
                if (ticks % 12 == 0 && now - start < s.farMs()) {
                    p.getWorld().playSound(p.getLocation(), "block.chain.step", 0.5f, 0.5f);   // it creaks up
                    Location eye = p.getEyeLocation();   // from the anchor over his shoulder: above his eyes a flake fell right through his own view
                    Vector back = new Vector(0, 0, 1).rotateAroundY(-Math.toRadians(eye.getYaw())).multiply(-0.8);
                    chunks.chunks(p.getWorld(), eye.add(back).add(0, 0.6, 0).toVector(), "rust", 3, 0.4, 0.4, 0.06, 0.6, -5);
                }
            }
            heft(p, holds && chargeStart.containsKey(id));
            if (holds) syncItem(p);
            dragging(p, holds && inHand(p) && !chargeStart.containsKey(id));
        }
        for (Anchor a : List.copyOf(anchors.values())) {
            if (a.state == State.HAND) continue;
            Player p = player(a.owner);
            if (p == null) {
                home(a, null, "owner gone");
                continue;
            }
            try {
                Long click = clicked.get(a.owner);
                boolean pull = (p.isHandRaised() || click != null && now - click < 280) && holdsWeapon(p) && a.state != State.CARRIED
                        || a.testPull;
                tickAnchor(a, p, pull, p.isSneaking() || a.testSneak, now);
                if (a.state != State.HAND) draw(a, p);
            } catch (RuntimeException e) {
                plugin.getLogger().log(java.util.logging.Level.WARNING, "[hadal] tick failed; anchor home", e);
                home(a, p, "error");
            }
        }
    }

    /** One tick of an anchor that is out (also driven by duet-test with a stand-in player). */
    void tickAnchor(Anchor a, Player p, boolean pull, boolean sneaking, long now) {
        if (a.swinging && !swingRunning.test(a.owner)) a.swinging = false;   // never stuck "swinging" with no swing
        if (pull && !a.pulling) a.sneakPull = sneaking;
        a.pulling = pull;
        a.pullTicks = pull ? a.pullTicks + 1 : 0;
        if (!a.world.isChunkLoaded(a.pos.getBlockX() >> 4, a.pos.getBlockZ() >> 4)) {
            home(a, p, "its chunk unloaded");
            return;
        }
        wrap(a, p);
        if (a.state == State.STUCK || a.state == State.HOOKED && a.heavy) catchLoops(a, p);
        else if (!a.loops.isEmpty()) letGo(a);
        lock(a, now);
        step(a, p, now);
        perch.tick(a, p);
        if (perch.on(a.owner)) clips.rest(p, "perch_idle", Double.NaN);
    }

    /** The next throw stage is reached: a click and a note (the marks are HadalCharge's). */
    private void stage(Player p, int stage) {
        Integer shown = stageShown.put(p.getUniqueId(), stage);
        if (stage == 1 || shown != null && shown == stage) return;
        p.getWorld().playSound(p.getLocation(), "block.chain.place", 1f, 0.5f + 0.25f * stage);
        p.playSound(p.getLocation(), "block.note_block.bass", 0.8f, 0.7f + 0.25f * stage);
        if (stage == 3) fx.groundDust(p.getLocation(), 14, 0.4, 0.1);
    }

    /** It scrapes along the ground behind him: rust flakes, dirt, a low grind, while he walks with it. */
    private void dragging(Player p, boolean on) {
        if (!on || ticks % 4 != 0) return;
        Location l = p.getLocation(), last = lastSpot.put(p.getUniqueId(), l);
        if (last == null || last.getWorld() != l.getWorld() || !p.isOnGround()) return;
        double moved = last.distance(l);
        if (moved < 0.25 || moved > 6) return;
        Vector back = l.getDirection().setY(0);
        if (back.lengthSquared() < 1e-6) return;
        back.normalize().multiply(-1);
        Location fluke = l.clone().add(back.clone().multiply(1.1)).add(new Vector(back.getZ(), 0, -back.getX()).multiply(0.5)).add(0, 0.1, 0);
        fx.groundDust(fluke, 4, 0.12, 0.05);
        if (ticks % 8 == 0) {
            chunks.chunks(p.getWorld(), fluke.toVector(), "rust", 2, 0.12, 0.8, 0.05, 0.4, -6);
            p.getWorld().playSound(fluke, "block.heavy_core.step", 0.5f, 0.5f);
            p.getWorld().playSound(fluke, "block.chain.step", 0.25f, 0.6f);
        }
    }

    void throwAnchor(Player p, Anchor a, long heldMs) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        a.world = p.getWorld();
        a.pos = eye.toVector().add(dir.clone().multiply(0.9));
        int stage = HadalRules.stage(heldMs, s.mediumMs(), s.farMs());
        a.charge = (stage - 1) / 2.0;
        a.maxCharge = stage == 3;
        a.vel = dir.multiply(s.throwSpeeds()[stage - 1]);
        a.state = State.FLYING;
        a.returning = false;
        a.fallFrom = a.pos.getY();
        a.ripped = a.swinging = a.tow = false;
        unline(a);
        a.struck.clear();
        throwsCount++;
        a.face = a.vel.clone().normalize();
        p.getWorld().playSound(eye, "entity.player.attack.sweep", 1f, 0.4f);
        p.getWorld().playSound(eye, "block.chain.fall", 1f, 0.6f);
        p.getWorld().playSound(eye, "entity.iron_golem.hurt", 0.4f, 0.5f);
        throwHooks.forEach(h -> h.accept(p, a));
        clips.play(p, stage == 1 ? skips.test(p) ? "throw_skip" : "throw_light" : stage == 2 ? "throw_medium" : "throw_far");
    }

    /** Things that want to know about a throw (Skipping Stone, Tide Call). */
    final List<BiConsumer<Player, Anchor>> throwHooks = new ArrayList<>();
    /** Things that want to know about a landing / impact (Tide Call). */
    final List<BiConsumer<Player, Anchor>> landHooks = new ArrayList<>();
    /** Things that want a turn in flight before the normal physics (Skipping Stone). @return true = handled. */
    final List<java.util.function.BiPredicate<Player, Anchor>> flightHooks = new ArrayList<>();

    private Vector chest(Player p) {
        return p.getLocation().add(0, 1.1, 0).toVector();
    }

    private void step(Anchor a, Player p, long now) {
        double speed = a.ripped ? s.ripSpeed() : HadalRules.pullSpeed(a.pullTicks, s.rampTicks(), s.pullMin(), s.pullMax());
        if (a.tow && (a.pulling || a.towPull && p.isSneaking())) endTow(a, p);   // he reels it in / lets go of the ride
        switch (a.state) {
            case FLYING, LYING -> {
                if (a.swinging) return;
                if (a.ripped || a.pulling) {
                    homing(a, p, speed, now);
                    return;
                }
                if (a.state == State.FLYING) {
                    if (a.tow && a.towFlown < s.towRange()) {   // dead straight, easing off the mark so others can grab on
                        double v = a.towFlown < s.towFree() ? s.towStart() : s.towSpeed();
                        a.vel = a.towDir.clone().multiply(v);
                        Vector next = a.pos.clone().add(a.vel);
                        if (!a.world.isChunkLoaded(next.getBlockX() >> 4, next.getBlockZ() >> 4)) {   // it waits for the world to load
                            towing(a, p);
                            return;
                        }
                        a.towFlown += v;
                    } else {
                        if (!a.returning) for (var h : flightHooks) if (h.test(p, a)) return;
                        a.vel.setY(a.vel.getY() - s.gravity());
                        a.vel.multiply(0.99);
                    }
                    fly(a, p, now);
                }
            }
            case STUCK -> stuck(a, p, speed, now);
            case HOOKED -> hooked(a, p, speed, now);
            default -> { }
        }
        if (a.tow) towing(a, p);
        else chainOut(a, p);
    }

    /**
     * Coming back along the chain: round its bends, then to him, wherever he goes. Nothing stops it on the way. (The
     * slingshot past him went 2026-12-16: the held Wrecking Swing's great throw is what drags him now.)
     */
    private void homing(Anchor a, Player p, double speed, long now) {
        a.state = State.FLYING;
        a.returning = true;
        boolean last = a.bends.isEmpty();
        if (!a.ripped) clips.keep(p, "strain_walk");         // hand over hand
        Vector to = (last ? chest(p) : a.bends.get(0).clone()).subtract(a.pos);
        double d = to.length();
        if (last && d < Math.max(s.catchRadius(), speed + 0.6)) {
            home(a, p, null);   // caught
            return;
        }
        if (!last && d <= speed + 0.05) {
            if (d > 0.05) returnStrike(a, p, a.pos, to.clone().multiply(1 / d), d, speed, now);
            Vector at = a.bends.remove(0);
            a.pos = new Vector(at.getX(), at.getY(), at.getZ());
            return;
        }
        Vector dir = to.multiply(1 / d);
        a.vel = dir.clone().multiply(speed);
        returnStrike(a, p, a.pos, dir, speed, speed, now);
        a.pos = a.pos.clone().add(a.vel);
    }

    // ------------------------------------------------------------------ the great throw (held Wrecking Swing)

    /** The spinning anchor is let go toward {@code target}; it drags him there once it has flown free-blocks. */
    void startTow(Anchor a, Player p, Vector target) {
        a.swinging = a.ripped = a.returning = false;
        unline(a);
        a.struck.clear();
        a.state = State.FLYING;
        a.towDir = target.clone().subtract(a.pos).normalize();
        a.vel = a.towDir.clone().multiply(s.towStart());
        a.face = a.towDir.clone();
        a.charge = 1;
        a.maxCharge = false;
        a.fallFrom = a.pos.getY();
        a.tow = true;
        a.towPull = false;
        a.towFlown = a.towStuck = a.towAir = 0;
        a.landing = null;
        a.towBest = Double.MAX_VALUE;
        a.ride.clear();
        clips.keep(p, "great_throw");
        throwsCount++;
        Location l = p.getLocation();
        a.world.playSound(l, "entity.player.attack.sweep", 1.2f, 0.4f);
        a.world.playSound(l, "entity.iron_golem.attack", 1f, 0.5f);
        a.world.playSound(l, "item.trident.riptide_2", 0.8f, 0.6f);
        thump.accept(l, 0.4);
        for (Player o : a.world.getPlayers()) {
            if (!o.equals(p) && o.getLocation().distanceSquared(l) < 400) {
                o.sendActionBar(net.kyori.adventure.text.Component.text("Crouch by the chain to hold on!", net.kyori.adventure.text.format.TextColor.color(0xD6F0EC)));
            }
        }
        plugin.getLogger().info("[hadal] great throw by " + p.getName());
    }

    private void towing(Anchor a, Player p) {
        if (a.state == State.HAND || a.state == State.CARRIED) {
            a.tow = a.towPull = false;
            return;
        }
        boolean flying = a.state == State.FLYING;
        if (!a.towPull) {
            if (flying && a.towFlown < s.towFree()) {
                clips.keep(p, "great_throw");
                return;
            }
            a.towPull = true;   // the chain is out: it takes him
            p.getWorld().playSound(p.getLocation(), "block.chain.break", 1.2f, 0.5f);
            p.getWorld().playSound(p.getLocation(), "item.trident.riptide_3", 0.9f, 0.7f);
            thump.accept(p.getLocation(), 0.7);
            fx.groundDust(p.getLocation(), 40, 0.6, 0.2);
        }
        if (a.landing != null) {
            land(a, p);
            return;
        }
        if (a.towAir < HadalLanding.LIFTED_TICKS) a.towAir = high(p) ? a.towAir + 1 : 0;
        double left = HadalRules.length(points(a, p).stream().map(HadalKnell::xyz).toList());
        if (a.towAir >= HadalLanding.LIFTED_TICKS && (a.state == State.STUCK || a.state == State.LYING)) {
            Vector going = tugged.getOrDefault(p.getUniqueId(), p.getVelocity());
            if (HadalLanding.near(left, going.length()) && onward(a, p, a.pos) == a.pos
                    && (a.landing = HadalLanding.plan(p, a.pos, a.towDir, going)) != null) {
                land(a, p);
                return;
            }
        }
        if (!flying && left < 3.5) {
            endTow(a, p);
            return;
        }
        if (flying || left < a.towBest - 0.2) {   // getting there
            a.towBest = left;
            a.towStuck = 0;
        } else if (++a.towStuck > 30) {
            endTow(a, p);
            return;
        }
        // never faster than the anchor flies (he overtook it on live): a little slower while he is closer than free-blocks
        double flies = a.towFlown < s.towFree() ? s.towStart() : s.towSpeed();
        double speed = flying ? flies * (left < s.towFree() - 3 ? 0.85 : 1) : Math.min(s.towSpeed(), 0.45 + left * 0.1);
        Vector to = onward(a, p, a.pos);
        if (!tug(p, to, speed)) {
            home(a, p, "lava / void ahead");
            return;
        }
        a.ride.show(clips, p, to.clone().subtract(chest(p)), tugged.get(p.getUniqueId()));
        if (p.getTicksLived() % 3 == 0) {
            fx.groundDust(p.getLocation(), 8, 0.4, 0.1);
            p.getWorld().playSound(p.getLocation(), "block.chain.step", 0.7f, 1.2f);
        }
    }

    /** Nothing to stand on within {@link HadalLanding#LIFTED} blocks under his feet. */
    private static boolean high(Player p) {
        return !p.isOnGround() && p.getWorld().rayTraceBlocks(p.getLocation().add(0, 0.1, 0), new Vector(0, -1, 0), HadalLanding.LIFTED + 0.1,
                FluidCollisionMode.ALWAYS, true) == null;
    }

    /** One tick of the landing beside the anchor; friends on the chain are drawn along like in the tow. */
    private void land(Anchor a, Player p) {
        Vector v = a.landing.next(p);
        if (v == null || a.state != State.STUCK && a.state != State.LYING) {
            boolean there = v == null;
            endTow(a, p);
            if (there) p.setVelocity(new Vector(0, Math.min(0, p.getVelocity().getY()), 0));
            return;
        }
        tugged.put(p.getUniqueId(), v.clone());
        tuggedAt.put(p.getUniqueId(), ticks);
        p.setVelocity(v);
        safe(p);
        a.ride.show(clips, p, v, v);
        moved.forEach(m -> m.accept(p, v));
    }

    private void endTow(Anchor a, Player p) {
        boolean pulled = a.towPull;
        a.landing = null;
        a.tow = a.towPull = false;
        if (pulled) {
            p.setVelocity(p.getVelocity().multiply(0.4));
            safe(p);
            if (!a.pulling && a.ride.clip != null) {
                if (a.ride.flew() || HadalRide.under(p) > 2) clips.fall(p);
                else clips.play(p, "tow_end", clips.yaw(p));
            }
        }
        a.ride.clear();
    }

    // ------------------------------------------------------------------ being pulled

    /**
     * Where he is pulled next: round each bend with room for his body, then {@code end}. A bend he has reached counts as
     * done (he used to be pulled into the very corner and hang there).
     */
    private Vector onward(Anchor a, Player p, Vector end) {
        Vector me = chest(p);
        int from = a.bends.size() - 1;
        if (a.passed != null) {
            for (int i = 0; i < a.bends.size(); i++) if (a.bends.get(i) == a.passed) from = i - 1;
        }
        for (int i = from; i >= 0; i--) {
            Vector b = a.bends.get(i), out = b instanceof Bend k ? k.out : new Vector(0, 1, 0), at = b.clone();
            if (out.getY() > 0.5) at.add(new Vector(0, 1.45, 0));          // over the top: his feet clear the edge
            else if (out.getY() < -0.5) at.add(new Vector(0, -0.9, 0));
            else at.add(out.clone().setY(0).normalize().multiply(0.6));
            if (me.distance(at) > 1.4) return at;
            a.passed = b;
        }
        return end;
    }

    /**
     * Pulls {@code who} toward {@code to}, finding a way past blocks: straight if there is room, else along the ground,
     * up and over, or round the side; turns are smoothed. @return false when lava or the void is ahead.
     */
    boolean tug(Player who, Vector to, double speed) {
        Vector d = to.clone().subtract(chest(who));
        double len = d.length();
        if (len < 0.05) return true;
        Vector dir = d.multiply(1 / len);
        speed = Math.min(speed, Math.max(0.25, len));
        Vector flat = dir.clone().setY(0);
        flat = flat.lengthSquared() < 1e-4 ? who.getLocation().getDirection().setY(0) : flat;
        flat = flat.lengthSquared() < 1e-6 ? new Vector(1, 0, 0) : flat.normalize();
        Vector side = new Vector(-flat.getZ(), 0, flat.getX()), up = new Vector(0, 1, 0);
        Vector[] ways = {dir, dir.clone().setY(Math.max(0, dir.getY())), flat.clone().add(up), flat.clone().multiply(0.3).add(up), up,
                flat.clone().add(side), flat.clone().subtract(side), side, side.clone().multiply(-1), side.clone().add(up), up.clone().subtract(side)};
        var box = who.getBoundingBox().expand(-0.04);
        Vector pick = null;
        for (Vector w : ways) {
            if (w.lengthSquared() < 1e-4) continue;
            Vector v = w.clone().normalize();
            if (!who.wouldCollideUsing(box.clone().shift(v.clone().multiply(0.45))) && !who.wouldCollideUsing(box.clone().shift(v.clone().multiply(Math.max(0.9, speed))))) {
                pick = v;
                break;
            }
        }
        if (pick == null) pick = up;
        Vector v = pick.clone().multiply(pick == up || pick.getY() > 0.9 ? Math.min(speed, 0.8) : speed);
        Long at = tuggedAt.get(who.getUniqueId());
        Vector was = tugged.get(who.getUniqueId());
        if (was != null && at != null && ticks - at <= 2) {
            Vector eased = was.clone().multiply(0.45).add(v.clone().multiply(0.55));
            if (!who.wouldCollideUsing(box.clone().shift(eased))) v = eased;
        }
        if (!safeAhead(who, v)) return false;
        tugged.put(who.getUniqueId(), v.clone());
        tuggedAt.put(who.getUniqueId(), ticks);
        double lift = v.getY() + (who.isOnGround() && v.getY() < 0.1 ? 0 : 0.06);   // gravity takes that back
        // a small dip now and then: the server kicks a player who hasn't gone down for 4 s ("flying is not enabled")
        if (ticks % 30 < 2 && lift > -0.12 && lift < 0.35) lift = -0.12;
        who.setVelocity(v.clone().setY(lift));
        safe(who);
        Vector moving = v;
        moved.forEach(m -> m.accept(who, moving));
        return true;
    }

    /** One tick of free flight (thrown, or shot past him): blocks and mobs. */
    private void fly(Anchor a, Player p, long now) {
        double len = a.vel.length();
        if (len < 1e-4) return;
        Vector dir = a.vel.clone().multiply(1 / len);
        Location from = a.pos.toLocation(a.world);
        if (a.returning && len > 0.5) returnStrike(a, p, a.pos, dir, len, len, now);
        RayTraceResult hit;
        while (true) {
            hit = a.world.rayTrace(from, dir, len, FluidCollisionMode.NEVER, true, s.hitRadius(),
                    e -> !e.getUniqueId().equals(a.owner) && !a.returning && !a.struck.containsKey(e.getUniqueId())
                            && (sweep.hittable(e) && !taken.test(e) || e instanceof Boat));
            if (hit == null || a.charge <= 0 || !(hit.getHitEntity() instanceof LivingEntity le) || s.heavy().contains(le.getType().name())) break;
            // a medium or far throw goes straight through normal mobs, so it can bite the wall behind a group
            a.struck.put(le.getUniqueId(), now);
            feedPressure(a.owner, s.feeds()[0]);
            a.world.playSound(le.getLocation(), "block.chain.hit", 1f, 0.6f);
            chunks.chunks(a.world, middle(le), "abyss", 6, 0.3, 2.5, 0.09, 0.3, -7);
        }
        if (hit != null && hit.getHitEntity() != null) {
            Entity e = hit.getHitEntity();
            a.pos = hit.getHitPosition();
            if (e instanceof LivingEntity le) impact(a, p, le.getLocation().toVector(), le);
            a.hooked = e instanceof LivingEntity le ? le : null;
            a.heavy = s.heavy().contains(e.getType().name());
            if (e instanceof Boat) {   // Anchor Boat hidden feature: a boat is towed like a hooked mob
                boatHooked = (Boat) e;
                a.hooked = null;
            }
            a.state = State.HOOKED;
            a.vel = new Vector();
            feedPressure(a.owner, 5);
            ThreatService.record(p, com.houseofel.weapons.engine.SkillTag.CONTROL, "hook");
            p.getWorld().playSound(e.getLocation(), "block.chain.place", 1f, 0.7f);
            return;
        }
        if (hit != null && hit.getHitBlock() != null) {
            a.pos = hit.getHitPosition().subtract(dir.clone().multiply(0.15));
            a.face = dir.clone();   // it stays the way it flew in
            a.vel = new Vector();
            if (a.returning && len < 0.55) {
                a.state = State.LYING;
                a.world.playSound(a.pos.toLocation(a.world), "block.heavy_core.fall", 0.8f, 0.6f);
                return;
            }
            a.returning = false;
            a.state = State.STUCK;
            impact(a, p, a.pos, null);
            return;
        }
        a.pos = a.pos.clone().add(a.vel);
        if (a.pos.getY() < a.world.getMinHeight() + 2) home(a, p, "the void");
    }

    /** Nothing holds it any more: it drops where it is. */
    void drop(Anchor a) {
        a.state = State.FLYING;
        a.returning = true;
        a.ripped = false;
        a.vel = new Vector();
        a.fallFrom = a.pos.getY();
    }

    private Boat boatHooked;

    Boat towedBoat() {
        return boatHooked;
    }

    /** Landing / hitting: the thud of it. */
    private void impact(Anchor a, Player p, Vector at, LivingEntity direct) {
        Location l = at.toLocation(a.world);
        int n = 0;
        for (Entity e : a.world.getNearbyEntities(l, 1.5, 1.5, 1.5)) {
            if (!sweep.hittable(e)) continue;
            n++;
        }
        chunks.chunks(a.world, at, "abyss", 8 + (int) (a.charge * 8), 0.4, 3 + a.charge * 3, 0.1, 0.35, -9);
        chunks.chunks(a.world, at, "rust", 14 + (int) (a.charge * 14), 0.5, 4 + a.charge * 3, 0.12, 0.5, -12);
        fx.groundDust(l, 30 + (int) (a.charge * 40), 0.7, 0.15);
        a.world.playSound(l, "block.anvil.land", 0.8f + (float) a.charge * 0.4f, 0.5f);
        a.world.playSound(l, "block.heavy_core.fall", 1.2f, 0.5f);
        a.world.playSound(l, "entity.generic.explode", 0.25f + (float) a.charge * 0.25f, 0.6f);
        thump.accept(l, 0.4 + 0.6 * a.charge);
        feedPressure(a.owner, s.feeds()[0] * Math.min(n, 5));
        landHooks.forEach(h -> h.accept(p, a));
    }

    /** The anchor on its way back drags everything it hits about 3 blocks toward him, once per pass per mob (Kyle 2026-12-19). */
    private void returnStrike(Anchor a, Player p, Vector from, Vector dir, double len, double speed, long now) {
        if (speed <= 0.5) return;
        Location c = from.clone().add(dir.clone().multiply(len / 2)).toLocation(a.world);
        double r = len / 2 + 1;
        for (Entity e : a.world.getNearbyEntities(c, r, r, r)) {
            if (!sweep.hittable(e)) continue;
            Vector m = ((LivingEntity) e).getLocation().add(0, e.getHeight() / 2, 0).toVector();
            if (HadalRules.toSegment(xyz(m), xyz(from), xyz(from.clone().add(dir.clone().multiply(len)))) > 1.0 + e.getWidth() / 2) continue;
            Long last = a.struck.get(e.getUniqueId());
            if (last != null && now - last < 600) continue;
            a.struck.put(e.getUniqueId(), now);
            if (!taken.test(e)) force.drag((LivingEntity) e, p.getLocation().toVector(), s.pullIn(), 8);
            a.world.playSound(e.getLocation(), "block.chain.hit", 1f, 0.6f);
            strikes++;
            feedPressure(a.owner, s.feeds()[1]);
            chunks.chunks(a.world, m, "abyss", 6, 0.3, 2.5, 0.09, 0.3, -7);
        }
    }

    /**
     * Stuck (Kyle 2026-12-19): the moment he holds right click, everything on the chain is locked where it stands for
     * lock-seconds, whether he keeps holding or not; then the anchor tears loose and shoots back to him through them. With
     * nothing on the chain it only takes empty-seconds of holding. Sneak-pull = it stays and hauls him to it.
     */
    private void stuck(Anchor a, Player p, double speed, long now) {
        if (a.snapped) tension(a, p, now);
        else if (!a.pulling) {
            if (a.tense > 0) release(a);
        } else if (a.sneakPull) {
            if (perch.on(a.owner)) return;
            Vector top = AnchorFx.perch(a.seen(), a.seenFace()).add(new Vector(0, 1.1, 0)), to = onward(a, p, top);
            if (to == top && to.distance(chest(p)) < 1.5 && perch.stand(a, p)) {
                safe(p);
                clips.play(p, "perch_land");
                a.world.playSound(a.pos.toLocation(a.world), "block.chain.place", 1f, 0.6f);
                return;
            }
            haul(a, p, to, speed);
        } else tension(a, p, now);
    }

    /** He hauls at the taut chain: planted, turned round, over his shoulder; walking, only his arms. */
    private void strain(Anchor a, Player p) {
        a.strolled |= clips.walks(p) || !clips.idle(p) && clips.idle(p, HadalClip.FIRST);   // the bell first
        if (a.strolled) clips.keep(p, "strain_walk");
        else clips.keep(p, a.snapped ? "strain" : "strain_short", toChain(a, p), 0);
    }

    /** The yaw from him to where his end of the chain runs. */
    private double toChain(Anchor a, Player p) {
        List<Vector> pts = points(a, p);
        return HadalMoves.yaw(pts.get(pts.size() - 2).clone().subtract(chest(p)));
    }

    private void tension(Anchor a, Player p, long now) {
        if (a.tense++ == 0 && !a.loops.isEmpty()) grip(a, p, now);
        Location l = a.pos.toLocation(a.world);
        int left = (a.snapped ? s.lockTicks() : s.tautTicks()) - a.tense;
        if (left <= 0) {
            boolean braced = !clips.idle(p) && clips.idle(p, "strain", "strain_short");
            double way = toChain(a, p);
            rip(a, p);
            if (braced) clips.play(p, "tear_loose", way);
            return;
        }
        strain(a, p);
        if (left > 20) {
            if (a.tense % 14 == 1) {
                float k = 1 - left / (float) s.lockTicks();
                a.world.playSound(p.getLocation(), "block.chain.step", 0.8f, 0.5f + 0.7f * k);
                a.world.playSound(l, "block.chain.step", 1f, 0.5f + 0.7f * k);
            }
        } else if (left % 4 == 0) {   // about to give
            a.world.playSound(l, "block.heavy_core.hit", 0.9f, 1f - left * 0.02f);
            fx.groundDust(l, 6, 0.35, 0.1);
            chunks.chunks(a.world, a.pos, "rust", 3, 0.3, 2, 0.08, 0.35, -8);
        }
    }

    /** Back to him at once, whatever it was doing (Kraken's Maw has opened where it was). */
    void recall(Anchor a, Player p) {
        if (a.state == State.HAND || a.state == State.CARRIED) return;
        endTow(a, p);
        a.swinging = false;
        rip(a, p);
    }

    /** It tears loose and comes back along the whole line, through everything the chain held. */
    private void rip(Anchor a, Player p) {
        List<Vector> path = points(a, p);
        int held = a.loops.size();
        release(a);
        unline(a);
        a.bends.addAll(path.subList(1, path.size() - 1));
        a.hooked = null;
        a.state = State.FLYING;
        a.returning = a.ripped = true;
        a.vel = new Vector();
        a.struck.clear();
        Location l = a.pos.toLocation(a.world);
        a.world.playSound(l, "block.chain.break", 1.2f, 0.5f);
        a.world.playSound(l, "block.anvil.land", 0.8f, 0.7f);
        a.world.playSound(l, "item.trident.riptide_1", 0.7f, 0.6f);
        fx.groundDust(l, 40, 0.6, 0.2);
        chunks.chunks(a.world, a.pos, "rust", 18, 0.4, 5, 0.12, 0.5, -11);
        thump.accept(l, 0.6);
        plugin.getLogger().info("[hadal] ripped loose, " + held + " looped, " + a.bends.size() + " points on the way back");
    }

    private static Vector middle(Entity e) {
        return e.getLocation().add(0, e.getHeight() / 2, 0).toVector();
    }

    /**
     * Any mob the line touches is caught: from then on the chain runs round it and never lets go, wherever he walks
     * (Kyle 2026-12-19: it used to drop a mob 4.5 blocks off the straight line). Only its death, the anchor coming out,
     * the rip or Kraken's Maw (its goo takes over) frees it.
     */
    void catchLoops(Anchor a, Player p) {
        if (a.loops.removeIf(h -> {
            boolean gone = !h.mob.isValid() || h.mob.isDead() || h.mob.getWorld() != a.world || taken.test(h.mob);
            if (gone) free(h);
            return gone;
        })) a.clearLast = null;
        for (int i = 1; ; i++) {   // as many as it touches (Kyle 2026-12-19: no maximum)
            List<Vector> pts = points(a, p);
            if (i >= pts.size()) break;
            Vector A = pts.get(i - 1), B = pts.get(i), d = B.clone().subtract(A);
            double r = A.distance(B) / 2 + 1.5, first = Double.MAX_VALUE;
            LivingEntity next = null;
            for (Entity e : a.world.getNearbyEntities(A.clone().add(B).multiply(0.5).toLocation(a.world), r, r, r)) {
                if (!sweep.hittable(e) || a.holds(e) || e.equals(a.hooked) || taken.test(e)) continue;
                Vector m = middle(e);
                if (HadalRules.toSegment(xyz(m), xyz(A), xyz(B)) > s.snareRadius() + e.getWidth() / 2) continue;
                double along = m.subtract(A).dot(d);
                if (along < first) {
                    first = along;
                    next = (LivingEntity) e;
                }
            }
            if (next == null) continue;
            insert(a, next, i);   // the next round looks from this mob on
            a.world.playSound(next.getLocation(), "block.chain.place", 0.9f, 0.8f);
        }
        a.loops.forEach(this::slow);
    }

    /** Puts {@code m} on the chain between its points {@code i - 1} and {@code i} (see {@link #points}). */
    private void insert(Anchor a, LivingEntity m, int i) {
        int slot = 0, index = 0;
        for (Object o : nodes(a)) {
            if (--i <= 0) break;
            if (o instanceof Held h) index = a.loops.indexOf(h) + 1;
            else slot++;
        }
        if (index == 0 && !a.loops.isEmpty() && a.loops.get(0).mob.equals(a.hooked)) index = 1;
        a.loops.add(index, new Held(m, slot));
        a.clearLast = null;
    }

    /** Bends and held mobs in order from the anchor (without the mob the anchor itself is in). */
    private List<Object> nodes(Anchor a) {
        List<Object> out = new ArrayList<>();
        int k = 0;
        for (int i = 0; i <= a.bends.size(); i++) {
            for (; k < a.loops.size() && a.loops.get(k).slot <= i; k++) if (!a.loops.get(k).mob.equals(a.hooked)) out.add(a.loops.get(k));
            if (i < a.bends.size()) out.add(a.bends.get(i));
        }
        return out;
    }

    private static Vector at(Object node) {
        return node instanceof Held h ? middle(h.mob) : ((Vector) node).clone();
    }

    /** Every mob on the chain is free again. */
    private void letGo(Anchor a) {
        a.loops.forEach(HadalKnell::free);
        a.loops.clear();
        a.clearLast = null;
    }

    // ------------------------------------------------------------------ the Ship's Bell lock

    private static final NamespacedKey PINNED = new NamespacedKey(WeaponItems.NAMESPACE, "hadal_pinned");
    private static final List<org.bukkit.attribute.Attribute> PIN = List.of(org.bukkit.attribute.Attribute.MOVEMENT_SPEED,
            org.bukkit.attribute.Attribute.FLYING_SPEED, org.bukkit.attribute.Attribute.JUMP_STRENGTH);

    /** Whether the lock holds this one right now. */
    boolean pinned(org.bukkit.entity.Mob m) {
        for (Anchor a : anchors.values()) for (Held h : a.loops) if (h.pin != null && h.mob.equals(m)) return true;
        return false;
    }

    /** F with the anchor out (Kyle 2026-12-19): everything on the chain cannot move for {@code ms}. @return how many. */
    int lockAll(Anchor a, long now, long ms) {
        a.lockedUntil = Math.max(a.lockedUntil, now + ms);
        lock(a, now);
        return a.loops.size();
    }

    /** Holds every chained mob on its spot while the lock lasts (one caught meanwhile too); it may still fall. */
    private void lock(Anchor a, long now) {
        boolean on = now < a.lockedUntil;
        for (Held h : a.loops) {
            if (!on) {
                unpin(h);
                continue;
            }
            Location l = h.mob.getLocation();
            if (h.pin == null) {
                h.pin = l.clone();
                for (var attribute : PIN) {
                    var inst = h.mob.getAttribute(attribute);
                    if (inst == null) continue;
                    inst.removeModifier(PINNED);
                    inst.addTransientModifier(new org.bukkit.attribute.AttributeModifier(PINNED, -1,
                            org.bukkit.attribute.AttributeModifier.Operation.MULTIPLY_SCALAR_1));
                }
                a.world.playSound(l, "block.chain.hit", 1.2f, 0.5f);
                a.world.playSound(l, "block.heavy_core.place", 1f, 0.6f);
                chunks.chunks(a.world, middle(h.mob), "rust", 8, 0.4, 2.5, 0.09, 0.35, -8);
            }
            h.pin.setY(Math.min(h.pin.getY(), l.getY()));
            h.mob.setVelocity(new Vector(0, Math.min(0, h.mob.getVelocity().getY()), 0));
            if (l.distanceSquared(h.pin) > 0.01) {
                Location back = h.pin.clone();
                back.setYaw(l.getYaw());
                back.setPitch(l.getPitch());
                h.mob.teleport(back);
            }
        }
    }

    private static final NamespacedKey CHAINED = new NamespacedKey(WeaponItems.NAMESPACE, "hadal_chained");

    /** On the chain: half as fast (chained-slow). */
    private void slow(Held h) {
        if (h.slowed) return;
        h.slowed = true;
        for (var attribute : PIN.subList(0, 2)) {
            var inst = h.mob.getAttribute(attribute);
            if (inst == null) continue;
            inst.removeModifier(CHAINED);
            inst.addTransientModifier(new org.bukkit.attribute.AttributeModifier(CHAINED, -s.chainedSlow(),
                    org.bukkit.attribute.AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        }
    }

    /** Off the chain: moves as before. */
    private static void free(Held h) {
        unpin(h);
        if (!h.slowed) return;
        h.slowed = false;
        for (var attribute : PIN.subList(0, 2)) {
            var inst = h.mob.getAttribute(attribute);
            if (inst != null) inst.removeModifier(CHAINED);
        }
    }

    private static void unpin(Held h) {
        if (h.pin == null) return;
        h.pin = null;
        for (var attribute : PIN) {
            var inst = h.mob.getAttribute(attribute);
            if (inst != null) inst.removeModifier(PINNED);
        }
    }

    /** A pinned enderman / shulker doesn't blink away. */
    @EventHandler(ignoreCancelled = true)
    public void onPinnedTeleport(org.bukkit.event.entity.EntityTeleportEvent event) {
        for (Anchor a : anchors.values()) {
            for (Held h : a.loops) {
                if (h.pin != null && h.mob.equals(event.getEntity()) && event.getTo() != null
                        && (event.getTo().getWorld() != h.pin.getWorld() || event.getTo().distanceSquared(h.pin) > 1)) event.setCancelled(true);
            }
        }
    }

    /** The chain goes taut: everything on it is locked. */
    void grip(Anchor a, Player p, long now) {
        a.snapped = true;
        lockAll(a, now, s.lockTicks() * 50L);
        feedPressure(a.owner, s.feeds()[2] * Math.min(8, a.loops.size()));
        ThreatService.record(p, com.houseofel.weapons.engine.SkillTag.CONTROL, "taut");
        Location l = p == null ? a.pos.toLocation(a.world) : p.getLocation();
        a.world.playSound(l, "block.chain.hit", 1.4f, 0.5f);
        a.world.playSound(l, "item.crossbow.shoot", 1f, 0.5f);
        a.world.playSound(a.pos.toLocation(a.world), "block.anvil.place", 0.7f, 1.2f);
        thump.accept(l, 0.45);
        plugin.getLogger().info("[hadal] taut: " + a.loops.size() + " locked");
    }

    void release(Anchor a) {
        a.strolled = false;
        a.tense = 0;
        a.snapped = false;
    }

    /** Forgets the line: bends, loops, the last clear view. */
    void unline(Anchor a) {
        a.bends.clear();
        letGo(a);
        a.lockedUntil = 0;
        a.clearLast = a.clearMe = a.passed = null;
    }

    /** Hooked: normal mobs are dragged to him; heavy ones act like a moving stuck anchor. */
    private void hooked(Anchor a, Player p, double speed, long now) {
        Entity e = a.hooked != null ? a.hooked : boatHooked;
        if (e == null || !e.isValid() || (e instanceof LivingEntity le && le.isDead())) {
            boatHooked = null;
            a.hooked = null;
            release(a);
            drop(a);
            return;
        }
        a.pos = e.getLocation().add(0, e.getHeight() / 2, 0).toVector();
        if (a.heavy) {
            if (!a.pulling && !a.snapped) {
                if (a.tense > 0) release(a);
                return;
            }
            if (a.sneakPull && !a.snapped) haul(a, p, a.pos, speed);
            else {
                if (!a.holds(a.hooked)) a.loops.add(0, new Held(a.hooked, 0));   // the one it is in takes the snap too
                tension(a, p, now);
            }
            return;
        }
        if (a.pulling) {
            Vector to = chest(p).subtract(a.pos);
            if (to.length() < 2.5) {
                if (e instanceof Boat) e.setVelocity(new Vector());
                boatHooked = null;
                home(a, p, null);
                return;
            }
            clips.keep(p, "strain_walk");
            Vector v = to.normalize().multiply(Math.min(speed, 1.0));
            if (e instanceof Boat) v.setY(0);
            e.setVelocity(v.setY(Math.max(v.getY(), 0.05)));
            e.setFallDistance(0);
        }
    }

    /** Sneak-pull: haul him toward {@code to}; no fall damage after. */
    private void haul(Anchor a, Player p, Vector to, double speed) {
        if (to.distance(chest(p)) < 1.2) {
            p.setVelocity(p.getVelocity().multiply(0.3));
            return;
        }
        if (!tug(p, to, Math.min(speed, 1.2))) home(a, p, "lava / void ahead");
        else clips.keep(p, "haul_start", HadalMoves.yaw(to.clone().subtract(chest(p))), 0);
    }

    /** Out of chain: a throw stops there, a heavy mob running off with the anchor drags him along. */
    private void chainOut(Anchor a, Player p) {
        if (a.state == State.HAND || a.state == State.CARRIED) return;
        double len = HadalRules.length(points(a, p).stream().map(HadalKnell::xyz).toList());
        if (a.state == State.FLYING) {
            if (!a.returning && len + Math.hypot(a.vel.getX(), a.vel.getZ()) > s.throwChain()) a.vel.setX(0).setZ(0);
            return;
        }
        if (len > s.chain() && a.state == State.HOOKED && a.heavy && !a.pulling && !tug(p, onward(a, p, a.pos), 0.5)) home(a, p, "lava / void ahead");
    }

    /** Lava or the void in the way: the chain snaps first. */
    private boolean safeAhead(Player p, Vector v) {
        Location l = p.getLocation().add(v.clone().multiply(5));
        if (l.getY() < l.getWorld().getMinHeight() + 4) return false;
        for (int dy = 0; dy <= 4; dy++) {
            Material m = l.clone().subtract(0, dy, 0).getBlock().getType();
            if (m == Material.LAVA) return false;
            if (m.isSolid()) return true;
        }
        Block below = l.getBlock();
        for (int dy = 0; dy < 64; dy++) {
            if (below.getY() <= l.getWorld().getMinHeight()) return false;
            if (!below.getType().isAir()) return below.getType() != Material.LAVA;
            below = below.getRelative(0, -1, 0);
        }
        return true;
    }

    void safe(Player p) {
        p.setFallDistance(0);
        safeUntil.put(p.getUniqueId(), System.currentTimeMillis() + 3000);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL) return;
        Long until = safeUntil.get(event.getEntity().getUniqueId());
        if (until != null && System.currentTimeMillis() < until) event.setCancelled(true);
    }

    // ------------------------------------------------------------------ chain wrapping

    /**
     * Bend points: when a block comes between the last point and him, the corner that cut the line becomes a bend; a clear
     * view past it removes it again. The corner is found between the last clear line and the cut one.
     */
    void wrap(Anchor a, Player p) {
        if (a.state == State.CARRIED || a.ripped || a.swinging) return;
        Vector me = chest(p);
        // pulled tight: a bend whose neighbours (corners or held mobs) see each other, with nothing in between, is let go
        for (int i = a.bends.size() - 1; i >= 0; i--) {
            Vector b = a.bends.get(i);
            List<Object> nodes = nodes(a);
            int n = 0;
            while (nodes.get(n) != b) n++;
            Vector before = n == 0 ? a.pos : at(nodes.get(n - 1)), after = n == nodes.size() - 1 ? me : at(nodes.get(n + 1));
            if (clear(a.world, before, after) && clear(a.world, middle(before, b), middle(b, after))) {
                a.bends.remove(i);
                for (Held h : a.loops) if (h.slot > i) h.slot--;
                a.clearLast = null;
            }
        }
        // the anchor's own end got behind something (it moved, or a block was placed)
        if (!a.bends.isEmpty() && a.bends.size() < s.maxBends() && (a.age % 5 == 0)) {
            Vector first = at(nodes(a).get(0));
            Bend way = clear(a.world, a.pos, first) ? null : detour(a.world, a.pos, first);
            if (way != null) {
                a.bends.add(0, way);
                for (Held h : a.loops) if (!h.mob.equals(a.hooked)) h.slot++;
            }
        }
        for (int guard = 0; guard < 3; guard++) {   // a fast corner can need two
            List<Object> nodes = nodes(a);
            Vector last = nodes.isEmpty() ? a.pos : at(nodes.get(nodes.size() - 1));
            if (clear(a.world, last, me)) {
                a.clearLast = last.clone();
                a.clearMe = me;
                return;
            }
            if (a.bends.size() >= s.maxBends()) return;
            Bend bend = a.clearLast == null ? null : corner(a, last, me);
            if (bend == null) {
                bend = detour(a.world, last, me);
                if (bend == null) return;
                a.clearMe = me;
            }
            a.bends.add(bend);
            a.clearLast = bend.clone();
        }
    }

    private static Vector middle(Vector a, Vector b) {
        return a.clone().add(b).multiply(0.5);
    }

    /** The corner that came between the last clear line and now. */
    private Bend corner(Anchor a, Vector last, Vector me) {
        Vector okA = a.clearLast, okB = a.clearMe, badA = last, badB = me;
        for (int i = 0; i < 10; i++) {
            Vector mA = middle(okA, badA), mB = middle(okB, badB);
            if (clear(a.world, mA, mB)) {
                okA = mA;
                okB = mB;
            } else {
                badA = mA;
                badB = mB;
            }
        }
        RayTraceResult hit = cut(a.world, badA, badB);
        if (hit == null || hit.getHitBlock() == null) return null;
        Vector d = okB.clone().subtract(okA).normalize(), h = hit.getHitPosition();
        Vector at = okA.clone().add(d.clone().multiply(h.clone().subtract(okA).dot(d)));   // on the last clear line
        Vector out = at.clone().subtract(hit.getHitBlock().getLocation().add(0.5, 0.5, 0.5).toVector());
        out.subtract(d.clone().multiply(out.dot(d)));
        if (out.lengthSquared() > 1e-6) at.add(out.clone().normalize().multiply(0.15));
        if (at.distanceSquared(last) < 0.04 || !clear(a.world, last, at)) return null;
        a.clearMe = okB;
        return new Bend(at, out);
    }

    /** No clear line to go from: the shortest way over, under or round what is in between, with one bend. */
    private static Bend detour(World w, Vector A, Vector B) {
        RayTraceResult hit = cut(w, A, B);
        if (hit == null) return null;
        Vector d = B.clone().subtract(A).normalize(), side = new Vector(-d.getZ(), 0, d.getX());
        side = side.lengthSquared() < 1e-4 ? new Vector(1, 0, 0) : side.normalize();
        Vector[] outs = {new Vector(0, 1, 0), side, side.clone().multiply(-1), new Vector(0, -1, 0)};
        Bend best = null;
        double shortest = Double.MAX_VALUE;
        for (double in : new double[]{0.3, 1.2}) {
            Vector h = hit.getHitPosition().add(d.clone().multiply(in));
            for (Vector out : outs) {
                for (double k = 0.5; k <= 9; k += 0.5) {
                    Vector c = h.clone().add(out.clone().multiply(k));
                    double len = A.distance(c) + c.distance(B);
                    if (len >= shortest) break;
                    if (!c.toLocation(w).getBlock().isPassable() || !clear(w, A, c) || !clear(w, c, B)) continue;
                    best = new Bend(c, out);
                    shortest = len;
                    break;
                }
            }
        }
        return best;
    }

    private static RayTraceResult cut(World w, Vector a, Vector b) {
        Vector d = b.clone().subtract(a);
        double len = d.length();
        return len < 0.5 ? null : w.rayTraceBlocks(a.toLocation(w), d.multiply(1 / len), len - 0.3, FluidCollisionMode.NEVER, true);
    }

    private static boolean clear(World w, Vector a, Vector b) {
        return cut(w, a, b) == null;
    }

    /** The whole chain: anchor, bends and held mobs in order along it, him. */
    List<Vector> points(Anchor a, Player p) {
        List<Vector> pts = new ArrayList<>();
        pts.add(a.pos.clone());
        for (Object o : nodes(a)) pts.add(at(o));
        if (p != null) pts.add(chest(p));
        return pts;
    }

    static double[] xyz(Vector v) {
        return new double[]{v.getX(), v.getY(), v.getZ()};
    }

    // ------------------------------------------------------------------ home + snap-back

    /** Back to his hand (caught, or snapped back). */
    void home(Anchor a, Player p, String why) {
        release(a);
        boolean caught = p != null && why == null && a.state != State.HAND;
        a.state = State.HAND;
        a.planted = null;
        a.ride.clear();
        a.vel = new Vector();
        a.ripped = a.swinging = a.returning = a.tow = a.towPull = false;
        unline(a);
        perch.remove(a.owner);
        a.hooked = null;
        a.carrier = null;
        boatHooked = null;
        a.homeAt = System.currentTimeMillis();
        if (a.drawn != null) a.drawn.remove();
        a.drawn = null;
        if (p != null) {
            p.getWorld().playSound(p.getLocation(), "block.chain.place", 0.8f, 0.8f);
            p.getWorld().playSound(p.getLocation(), "block.heavy_core.place", 1f, 0.6f);   // he catches a lot of iron
        }
        if (caught) syncItem(p);   // into his hand in the tick it stops being drawn, or nobody sees it for one
        if (caught && (clips.current(p) == null || !clips.current(p).startsWith("maw_"))) clips.play(p, "catch");
        if (why != null) plugin.getLogger().info("[hadal] anchor snapped back (" + why + ")");
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        Anchor a = anchors.remove(id);
        if (a != null) home(a, null, "logout");
        syncItem(event.getPlayer());
        heft(event.getPlayer(), false);
        chargeStart.remove(id);
        clicked.remove(id);
        stageShown.remove(id);
        attackHeld.remove(id);
        tugged.remove(id);
        tuggedAt.remove(id);
        lastSpot.remove(id);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Anchor a = anchors.get(event.getEntity().getUniqueId());
        if (a != null && a.state != State.HAND) home(a, null, "death");
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent event) {
        Anchor a = anchors.get(event.getPlayer().getUniqueId());
        if (a != null && a.state != State.HAND) home(a, null, "world change");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        Anchor a = anchors.get(event.getPlayer().getUniqueId());
        if (a == null || a.state == State.HAND || event.getTo().getWorld() != event.getFrom().getWorld()) return;
        if (event.getFrom().distanceSquared(event.getTo()) > s.teleportSnap() * s.teleportSnap()) home(a, null, "teleport");
    }

    // ------------------------------------------------------------------ look

    private void draw(Anchor a, Player p) {
        double sp = a.vel.length();
        if (a.state == State.FLYING && sp > 0.05) {   // thrown: crown first; pulled: the chain has it by the ring
            a.face = a.vel.clone().multiply((a.returning ? -1 : 1) / sp);
        }
        AnchorFx.Pose pose = a.state == State.STUCK ? AnchorFx.Pose.STUCK : a.state == State.LYING ? AnchorFx.Pose.LIE : AnchorFx.Pose.FLY;
        Vector face = a.face;
        if (pose == AnchorFx.Pose.LIE) {
            face = a.face.clone().setY(0);
            face = face.lengthSquared() < 1e-3 ? new Vector(0, 0, 1) : face.normalize();
        }
        if (a.drawn == null) a.drawn = fx.drawn();
        Vector at = a.pos;
        if (a.planted != null && (a.state != State.STUCK || a.planted.real.distanceSquared(a.pos) > 1e-4)) a.planted = null;
        if (a.planted != null) {
            if (p != null && clips.current(p) != null && clips.current(p).startsWith("bell_") && !clips.current(p).equals("bell_call")) {
                a.planted.at(HadalMoves.get(clips.current(p)), clips.time(p));
            }
            at = a.planted.pos;
            face = a.planted.face;
        }
        Player carrier = a.state == State.CARRIED && a.carrier != null ? player(a.carrier) : null;
        if (carrier != null && !clips.idle(carrier) && HadalMoves.get(clips.current(carrier)).anchor() != null) {   // in the friend's arms
            Planted arms = new Planted(carrier.getLocation().toVector(), carrier.getBodyYaw(), a.pos)
                    .at(HadalMoves.get(clips.current(carrier)), clips.time(carrier));
            face = arms.face;
            at = AnchorFx.middle(arms.pos, face);
            a.stood = null;
        } else if (carrier != null && (chopping.test(carrier) || a.stood != null)) {   // crown down by his left foot until his arms have it again
            if (a.stood == null) {
                double yaw = Math.toRadians(carrier.getBodyYaw());
                a.stood = carrier.getLocation().toVector().add(new Vector(Math.cos(yaw), 0, Math.sin(yaw)).multiply(0.8))
                        .add(new Vector(-Math.sin(yaw), 0, Math.cos(yaw)).multiply(-0.15));
                carrier.getWorld().playSound(carrier.getLocation(), "block.anvil.land", 0.5f, 0.6f);
            }
            if (chopping.test(carrier) || a.stood.distanceSquared(carrier.getLocation().toVector()) < 2.25) {
                at = a.stood;
                face = new Vector(0, -1, 0);
                pose = AnchorFx.Pose.STUCK;
            } else a.stood = null;
        } else a.stood = null;
        if (a.snapped) {   // it strains in its hole
            var r = java.util.concurrent.ThreadLocalRandom.current();
            at = at.clone().add(new Vector(r.nextDouble(-0.05, 0.05), r.nextDouble(-0.03, 0.05), r.nextDouble(-0.05, 0.05)));
        }
        if (a.state == State.FLYING && sp > 0.8) at = at.clone().add(a.vel.clone().multiply(1.5));   // drawn where it will be when the picture arrives
        a.drawn.swung(a.swinging);
        Vector ring = a.drawn.draw(a.world, at, face, pose);
        a.age++;   // carried by a teammate too: the chain runs from their hands to his (Kyle 2026-12-17: it vanished)
        List<Vector> pts = points(a, p);
        pts.set(0, ring);
        if (p != null) pts.set(pts.size() - 1, clips.fist(p));
        double slack = a.snapped ? 0 : a.tow ? a.towPull ? 0 : 0.25 : a.state == State.FLYING ? a.returning ? 0 : 0.4
                : a.tense > 0 ? tight(a.tense) : a.pulling || a.swinging ? 0 : 1;
        List<AnchorFx.Loop> loops = new ArrayList<>();
        for (Held h : a.loops) {
            loops.add(new AnchorFx.Loop(middle(h.mob), (h.mob.getWidth() / 2 + 0.22) * (1 + 0.35 * (h.pin != null ? 0 : slack))));   // it bites in as it tightens
        }
        a.drawn.chain(a.world, pts, slack, loops, s.chain());
        if (a.returning && sp > 0.5 && a.age % 3 == 0) fx.groundDust(a.pos.toLocation(a.world), 6, 0.3, 0.1);
    }

    /** How loose the chain hangs {@code t} ticks into the pull: his first heave takes up most of it, the last bit goes as it bites. */
    private double tight(int t) {
        double left = Math.max(0, 1 - t / (double) s.tautTicks());
        return left * Math.max(0.3, 1 - 0.7 * t / 8);
    }

    // ------------------------------------------------------------------ test helpers

    /** duet-test: an anchor of {@code owner} stuck at {@code at} (owner offline). */
    Anchor testStuck(UUID owner, World w, Vector at) {
        Anchor a = new Anchor(owner);
        a.world = w;
        a.pos = at.clone();
        a.state = State.STUCK;
        return a;
    }

    public void clear() {
        anchors.values().forEach(a -> home(a, null, null));
        anchors.clear();
        Bukkit.getOnlinePlayers().forEach(p -> {
            heft(p, false);
            syncItem(p);
        });
    }
}
