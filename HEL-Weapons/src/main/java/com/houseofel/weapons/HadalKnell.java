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
 *       taut, snap, strain, tears loose, shoots back (<b>Return Strike</b>). Stepping aside at the last moment makes it
 *       shoot past him (<b>slingshot</b>). <b>Sneak-pull</b> hauls him to it, and he can stand on it.</li>
 *   <li>Heavy mobs (named list) act like a moving stuck anchor.</li>
 *   <li>16-block chain (throws take more). <b>Momentum + chain out = drag</b> (slingshots, fleeing heavies drag him and
 *       anyone holding the chain); holding pull overrides. Damage: Impact grows with charge and fall height, Return
 *       Strike with speed, both capped below Narashi's top burst.</li>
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
            Set.of(SkillTag.DAMAGE, SkillTag.CONTROL, SkillTag.UTILITY));
    public static final List<String> HEAVY_DEFAULT = List.of("RAVAGER", "IRON_GOLEM", "WARDEN", "ELDER_GUARDIAN", "WITHER", "ENDER_DRAGON");

    public enum State { HAND, FLYING, STUCK, LYING, HOOKED, CARRIED }

    public record Settings(long mediumMs, long farMs, double[] throwSpeeds, double gravity, double chain, double throwChain,
                           int rampTicks, double pullMin, double pullMax, double ripSpeed, double catchRadius,
                           double impactBase, double impactPerCharge,
                           double impactPerBlock, double damageCap, double strikeBase, double snareDamage, int tautTicks,
                           int ripTicks, double crushDamage, double snareRadius, int maxLoops, double hitRadius,
                           List<String> heavy, int maxBends, double teleportSnap, long recoverMs, double chargeSlow,
                           int swingTicks, double handSpeed, double outSpeed, double[] feeds) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            List<String> heavy = c.getStringList("heavy");
            return new Settings(c.getLong("stages.medium-ms", 700), c.getLong("stages.far-ms", 1800),
                    new double[]{c.getDouble("stages.light-speed", 0.65), c.getDouble("stages.medium-speed", 1.3), c.getDouble("stages.far-speed", 2.1)},
                    c.getDouble("gravity", 0.07), c.getDouble("chain-length", 16), c.getDouble("throw-chain-length", 64),
                    c.getInt("pull.ramp-ticks", 50), c.getDouble("pull.min-speed", 0.12), c.getDouble("pull.max-speed", 1.15),
                    c.getDouble("pull.rip-speed", 1.5), c.getDouble("pull.catch-radius", 1.3),
                    c.getDouble("impact.base", 3), c.getDouble("impact.per-charge", 4), c.getDouble("impact.per-block-fallen", 0.4),
                    c.getDouble("damage-cap", 9), c.getDouble("return-strike.base", 2), c.getDouble("snare.damage", 4),
                    (int) Math.round(c.getDouble("snare.taut-seconds", 1.3) * 20), (int) Math.round(c.getDouble("snare.rip-seconds", 1.0) * 20),
                    c.getDouble("snare.crush-damage", 1.5), c.getDouble("snare.radius", 0.9), c.getInt("snare.max-loops", 8),
                    c.getDouble("hit-radius", 0.5), heavy.isEmpty() ? HEAVY_DEFAULT : heavy,
                    c.getInt("max-bends", 12), c.getDouble("teleport-snap-distance", 24), c.getLong("weight.recover-ms", 700),
                    c.getDouble("weight.charge-slowdown", 0.45), c.getInt("weight.swing-ticks", 26),
                    c.getDouble("weight.attack-speed-hand", 0.6), c.getDouble("weight.attack-speed-out", 0.29),
                    new double[]{c.getDouble("pressure.impact", 4), c.getDouble("pressure.return-strike", 4), c.getDouble("pressure.snare", 10)});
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
        /** Ticks he has been pulling it while it is stuck; snapped = the line went taut and bit. */
        int tense;
        boolean snapped;
        /** ripped = it tore loose and comes back on its own; slung = it shot past him (pulls again on a fresh press). */
        boolean ripped, slung;
        /** Wrecking Swing moves it. */
        boolean swinging;
        boolean testPull;
        /** Mobs the line has caught: it runs round them. */
        final List<LivingEntity> loops = new ArrayList<>();
        /** The last line from its last bend to him that nothing cut. */
        Vector clearLast, clearMe;
        final List<LivingEntity> snared = new ArrayList<>();
        final Map<UUID, Long> struck = new HashMap<>();
        UUID carrier;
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

        public Vector position() {
            return pos.clone();
        }

        public World world() {
            return world;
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
    private final PlatformService platforms;
    private final BubbleFx chunks;
    private final String weaponId;
    private final double viewRange;
    private final AnchorFx fx;
    /** A heavy thud near players: (where, strength 0..1) - camera kick on both platforms; set by HELWeapons. */
    java.util.function.BiConsumer<Location, Double> thump = (at, strength) -> { };
    /** Last right click: a press on a block in reach may never count as "using" the item, so pulls read this too. */
    private final Map<UUID, Long> clicked = new HashMap<>();
    private final Map<UUID, Integer> stageShown = new HashMap<>();
    final HadalPerch perch;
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
    private long throwsCount, snares, strikes;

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
        this.perch = new HadalPerch(plugin);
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
                if (holds && anchor(p).state == State.HAND) {   // let go = it flies, at once (Kyle 2026-12-15)
                    throwAnchor(p, anchor(p), now - start);
                    clicked.remove(id);
                    p.swingMainHand();
                }
            } else if (start != null) {
                stage(p, HadalRules.stage(now - start, s.mediumMs(), s.farMs()));
                if (ticks % 12 == 0 && now - start < s.farMs()) {
                    p.getWorld().playSound(p.getLocation(), "block.chain.step", 0.5f, 0.5f);   // it creaks up
                    chunks.chunks(p.getWorld(), p.getEyeLocation().add(0, 0.6, 0).toVector(), "rust", 3, 0.5, 0.4, 0.06, 0.6, -5);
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
                tickAnchor(a, p, pull, p.isSneaking(), now);
                if (a.state != State.HAND) draw(a, p);
            } catch (RuntimeException e) {
                plugin.getLogger().log(java.util.logging.Level.WARNING, "[hadal] tick failed; anchor home", e);
                home(a, p, "error");
            }
        }
    }

    /** One tick of an anchor that is out (also driven by duet-test with a stand-in player). */
    void tickAnchor(Anchor a, Player p, boolean pull, boolean sneaking, long now) {
        if (pull && !a.pulling) a.sneakPull = sneaking;
        if (!pull) a.slung = false;
        a.pulling = pull;
        a.pullTicks = pull ? a.pullTicks + 1 : 0;
        if (!a.world.isChunkLoaded(a.pos.getBlockX() >> 4, a.pos.getBlockZ() >> 4)) {
            home(a, p, "its chunk unloaded");
            return;
        }
        wrap(a, p);
        if (a.state == State.STUCK || a.state == State.HOOKED && a.heavy) catchLoops(a, p);
        else if (!a.loops.isEmpty()) a.loops.clear();
        step(a, p, now);
        perch.tick(a, p);
    }

    private static final String[] STAGES = {"Light", "Medium", "Far"};

    /** How far it will go, while he holds it up: a click, a note and three marks. */
    private void stage(Player p, int stage) {
        Integer shown = stageShown.put(p.getUniqueId(), stage);
        if (shown != null && shown == stage && ticks % 20 != 0) return;
        if (shown == null || shown != stage) {
            if (stage > 1) {
                p.getWorld().playSound(p.getLocation(), "block.chain.place", 1f, 0.5f + 0.25f * stage);
                p.playSound(p.getLocation(), "block.note_block.bass", 0.8f, 0.7f + 0.25f * stage);
            }
            if (stage == 3) fx.groundDust(p.getLocation(), 14, 0.4, 0.1);
        }
        p.sendActionBar(net.kyori.adventure.text.Component.text("\u25A0 ".repeat(stage) + "\u25A1 ".repeat(3 - stage) + " " + STAGES[stage - 1],
                net.kyori.adventure.text.format.TextColor.color(stage == 3 ? 0xD6F0EC : 0x4696DC)));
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

    private void throwAnchor(Player p, Anchor a, long heldMs) {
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
        a.ripped = a.slung = a.swinging = false;
        unline(a);
        a.struck.clear();
        throwsCount++;
        a.face = a.vel.clone().normalize();
        p.getWorld().playSound(eye, "entity.player.attack.sweep", 1f, 0.4f);
        p.getWorld().playSound(eye, "block.chain.fall", 1f, 0.6f);
        p.getWorld().playSound(eye, "entity.iron_golem.hurt", 0.4f, 0.5f);
        throwHooks.forEach(h -> h.accept(p, a));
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
        switch (a.state) {
            case FLYING, LYING -> {
                if (a.swinging) return;
                if (a.ripped || a.pulling && !a.slung) {
                    homing(a, p, speed, now);
                    return;
                }
                if (a.state == State.LYING) return;
                if (!a.returning) for (var h : flightHooks) if (h.test(p, a)) return;
                a.vel.setY(a.vel.getY() - s.gravity());
                a.vel.multiply(0.99);
                fly(a, p, now);
            }
            case STUCK -> stuck(a, p, speed, now);
            case HOOKED -> hooked(a, p, speed, now);
            default -> { }
        }
        chainOut(a, p);
    }

    /**
     * Coming back along the chain: round its bends, then to him. Nothing stops it on the way (it used to drop or stick
     * again at the first block it brushed). A fast one close to him can't turn any more: step aside and it shoots past
     * (<b>slingshot</b>), and drags him along when the chain runs out.
     */
    private void homing(Anchor a, Player p, double speed, long now) {
        a.state = State.FLYING;
        a.returning = true;
        Vector dir;
        if (!a.bends.isEmpty()) {
            Vector to = a.bends.get(0).clone().subtract(a.pos);
            double d = to.length();
            if (d <= speed + 0.05) {
                if (d > 0.05) returnStrike(a, p, a.pos, to.clone().multiply(1 / d), d, speed, now);
                a.pos = a.bends.remove(0);
                a.vel = new Vector();   // the next leg starts straight
                return;
            }
            dir = to.multiply(1 / d);
        } else {
            Vector to = chest(p).subtract(a.pos);
            double d = to.length(), sp = a.vel.length();
            if (d < s.catchRadius() || d < speed + 0.6 && (sp < 0.8 || a.vel.dot(to) > 0.94 * d * sp)) {
                home(a, p, null);   // caught
                return;
            }
            to.multiply(1 / d);
            if (sp >= 0.8 && a.vel.dot(to) < 0) {
                a.ripped = false;
                a.slung = true;
                a.fallFrom = a.pos.getY();
                a.world.playSound(a.pos.toLocation(a.world), "entity.player.attack.sweep", 1f, 0.5f);
                plugin.getLogger().info("[hadal] slingshot past " + p.getName());
                return;
            }
            dir = sp < 1e-3 ? to : turn(a.vel.clone().multiply(1 / sp), to, HadalRules.steer(speed, d));
        }
        a.vel = dir.clone().multiply(speed);
        returnStrike(a, p, a.pos, dir, speed, speed, now);
        a.pos = a.pos.clone().add(a.vel);
    }

    /** {@code from} turned toward {@code to} (unit vectors) by at most {@code degrees}. */
    static Vector turn(Vector from, Vector to, double degrees) {
        double ang = Math.acos(Math.max(-1, Math.min(1, from.dot(to)))), max = Math.toRadians(degrees);
        if (ang <= max || ang < 1e-4) return to.clone();
        Vector side = to.clone().subtract(from.clone().multiply(from.dot(to)));
        if (side.lengthSquared() < 1e-8) return to.clone();
        return from.clone().multiply(Math.cos(max)).add(side.normalize().multiply(Math.sin(max)));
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
                            && (sweep.hittable(e) || e instanceof Boat));
            if (hit == null || a.charge <= 0 || !(hit.getHitEntity() instanceof LivingEntity le) || s.heavy().contains(le.getType().name())) break;
            // a medium or far throw goes straight through normal mobs, so it can bite the wall behind a group
            a.struck.put(le.getUniqueId(), now);
            sweep.damage(le, p, HadalRules.impact(a.charge, 0, s.impactBase(), s.impactPerCharge(), 0, s.damageCap()));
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
            a.slung = false;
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

    /** Landing / hitting: Impact damage around the spot, grows with charge and fall height. */
    private void impact(Anchor a, Player p, Vector at, LivingEntity direct) {
        double fall = Math.max(0, a.fallFrom - at.getY());
        double dmg = HadalRules.impact(a.charge, fall, s.impactBase(), s.impactPerCharge(), s.impactPerBlock(), s.damageCap());
        Location l = at.toLocation(a.world);
        int n = 0;
        for (Entity e : a.world.getNearbyEntities(l, 1.5, 1.5, 1.5)) {
            if (!sweep.hittable(e)) continue;
            sweep.damage((LivingEntity) e, p, dmg);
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
        if (n > 0) plugin.getLogger().info("[hadal] impact " + Math.round(dmg) + " on " + n);
        landHooks.forEach(h -> h.accept(p, a));
    }

    /** A pulled / slingshot anchor hits everything along its path, once per pass per mob. */
    private void returnStrike(Anchor a, Player p, Vector from, Vector dir, double len, double speed, long now) {
        if (speed <= 0.5) return;
        double dmg = HadalRules.returnStrike(speed, s.ripSpeed(), s.strikeBase(), s.damageCap());
        Location c = from.clone().add(dir.clone().multiply(len / 2)).toLocation(a.world);
        double r = len / 2 + 1;
        for (Entity e : a.world.getNearbyEntities(c, r, r, r)) {
            if (!sweep.hittable(e)) continue;
            Vector m = ((LivingEntity) e).getLocation().add(0, e.getHeight() / 2, 0).toVector();
            if (HadalRules.toSegment(xyz(m), xyz(from), xyz(from.clone().add(dir.clone().multiply(len)))) > 1.0 + e.getWidth() / 2) continue;
            Long last = a.struck.get(e.getUniqueId());
            if (last != null && now - last < 600) continue;
            a.struck.put(e.getUniqueId(), now);
            sweep.damage((LivingEntity) e, p, dmg);
            e.setVelocity(e.getVelocity().add(dir.clone().multiply(0.4).setY(0.25)));
            strikes++;
            feedPressure(a.owner, s.feeds()[1]);
            chunks.chunks(a.world, m, "abyss", 6, 0.3, 2.5, 0.09, 0.3, -7);
        }
    }

    /**
     * Stuck (Kyle 2026-12-15): he holds right click, the chain pulls taut (taut-seconds), snaps tight - damage and root
     * for every mob it loops - strains a little longer (rip-seconds, crushing them), then the anchor tears loose and
     * shoots back to him on its own. Sneak-pull = it stays and hauls him to it.
     */
    private void stuck(Anchor a, Player p, double speed, long now) {
        if (!a.pulling) {
            if (a.tense > 0) release(a);
        } else if (a.sneakPull) {
            if (perch.on(a.owner)) return;
            Vector to = a.bends.isEmpty() ? AnchorFx.perch(a.pos, a.face).add(new Vector(0, 1.1, 0)) : a.bends.get(a.bends.size() - 1);
            if (a.bends.isEmpty() && to.distance(chest(p)) < 1.5 && perch.stand(a, p)) {
                safe(p);
                a.world.playSound(a.pos.toLocation(a.world), "block.chain.place", 1f, 0.6f);
                return;
            }
            haul(a, p, to, speed);
        } else tension(a, p, now);
    }

    private void tension(Anchor a, Player p, long now) {
        a.tense++;
        Location l = a.pos.toLocation(a.world);
        if (a.tense < s.tautTicks()) {
            if (a.tense % 7 == 1) {
                float k = a.tense / (float) s.tautTicks();
                a.world.playSound(p.getLocation(), "block.chain.step", 1f, 0.5f + 0.7f * k);
                a.world.playSound(l, "block.chain.step", 1f, 0.5f + 0.7f * k);
                a.world.playSound(p.getLocation(), "item.crossbow.loading_middle", 0.6f, 0.5f + 0.4f * k);
            }
            return;
        }
        if (a.tense == s.tautTicks()) {
            a.snapped = true;
            snare(a, p, now);
            thump.accept(p.getLocation(), 0.45);
            return;
        }
        int strain = a.tense - s.tautTicks();
        if (strain < s.ripTicks()) {
            if (strain % 10 == 0) crush(a, p);
            if (strain % 4 == 0) {
                a.world.playSound(l, "block.heavy_core.hit", 0.9f, 0.5f + strain * 0.02f);
                fx.groundDust(l, 6, 0.35, 0.1);
                chunks.chunks(a.world, a.pos, "rust", 3, 0.3, 2, 0.08, 0.35, -8);
            }
            return;
        }
        rip(a, p);
    }

    /** It tears loose and comes back along the whole line, through everything the chain held. */
    private void rip(Anchor a, Player p) {
        List<Vector> path = points(a, p);
        int held = a.snared.size();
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

    /** Any mob the line touches is caught: from then on the chain runs round it, until it gets 4.5 blocks off the line. */
    void catchLoops(Anchor a, Player p) {
        List<Vector> base = line(a, p);
        a.loops.removeIf(m -> !m.isValid() || m.isDead() || m.getWorld() != a.world || off(base, middle(m)) > 4.5);
        List<Vector> pts = points(a, p);
        for (int i = 1; i < pts.size() && a.loops.size() < s.maxLoops(); i++) {
            Vector A = pts.get(i - 1), B = pts.get(i);
            double r = A.distance(B) / 2 + 1.5;
            for (Entity e : a.world.getNearbyEntities(A.clone().add(B).multiply(0.5).toLocation(a.world), r, r, r)) {
                if (a.loops.size() >= s.maxLoops()) break;
                if (!sweep.hittable(e) || a.loops.contains(e) || e.equals(a.hooked)) continue;
                if (HadalRules.toSegment(xyz(middle(e)), xyz(A), xyz(B)) > s.snareRadius() + e.getWidth() / 2) continue;
                a.loops.add((LivingEntity) e);
                a.world.playSound(e.getLocation(), "block.chain.place", 0.9f, 0.8f);
            }
        }
        if (ticks % 10 == 0) a.loops.forEach(m -> m.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 15, 1, true, false, false)));
    }

    /** Distance from {@code m} to the line through {@code pts}. */
    private static double off(List<Vector> pts, Vector m) {
        double best = Double.MAX_VALUE;
        for (int i = 1; i < pts.size(); i++) best = Math.min(best, HadalRules.toSegment(xyz(m), xyz(pts.get(i - 1)), xyz(pts.get(i))));
        return best;
    }

    /** The chain snaps tight: everything it loops is rooted + takes the initial damage. */
    void snare(Anchor a, Player p, long now) {
        catchLoops(a, p);
        a.snared.clear();
        a.snared.addAll(a.loops);
        for (LivingEntity le : a.snared) {
            le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, s.ripTicks() + 6, 9, true, false, false));
            if (p != null) sweep.damage(le, p, s.snareDamage());
            else {
                le.setNoDamageTicks(0);
                le.damage(s.snareDamage());
            }
            chunks.chunks(a.world, middle(le), "rust", 8, 0.4, 3, 0.09, 0.35, -8);
        }
        snares += a.snared.size();
        if (!a.snared.isEmpty()) {
            feedPressure(a.owner, s.feeds()[2] * a.snared.size());
            ThreatService.record(p, com.houseofel.weapons.engine.SkillTag.CONTROL, "snare");
        }
        Location l = p == null ? a.pos.toLocation(a.world) : p.getLocation();
        a.world.playSound(l, "block.chain.hit", 1.4f, 0.5f);
        a.world.playSound(l, "item.crossbow.shoot", 1f, 0.5f);
        a.world.playSound(a.pos.toLocation(a.world), "block.anvil.place", 0.7f, 1.2f);
    }

    private void crush(Anchor a, Player p) {
        for (LivingEntity le : a.snared) {
            if (!le.isValid() || le.isDead()) continue;
            if (p != null) sweep.damage(le, p, s.crushDamage());
            else {
                le.setNoDamageTicks(0);
                le.damage(s.crushDamage());
            }
            Vector in = a.pos.clone().subtract(le.getLocation().toVector()).setY(0);
            if (in.lengthSquared() > 1) le.setVelocity(in.normalize().multiply(0.15));
            chunks.chunks(a.world, le.getLocation().add(0, 1, 0).toVector(), "abyss", 3, 0.3, 1.2, 0.08, 0.25, -5);
        }
        if (!a.snared.isEmpty()) feedPressure(a.owner, 2);
    }

    void release(Anchor a) {
        for (LivingEntity le : a.snared) if (le.isValid()) le.removePotionEffect(PotionEffectType.SLOWNESS);
        a.snared.clear();
        a.tense = 0;
        a.snapped = false;
    }

    /** Forgets the line: bends, loops, the last clear view. */
    void unline(Anchor a) {
        a.bends.clear();
        a.loops.clear();
        a.clearLast = a.clearMe = null;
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
            if (!a.pulling) {
                if (a.tense > 0) release(a);
                return;
            }
            if (a.sneakPull) haul(a, p, a.pos, speed);
            else {
                if (!a.loops.contains(a.hooked)) a.loops.add(a.hooked);   // the one it is in takes the snap too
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
            Vector v = to.normalize().multiply(Math.min(speed, 1.0));
            if (e instanceof Boat) v.setY(0);
            e.setVelocity(v.setY(Math.max(v.getY(), 0.05)));
            e.setFallDistance(0);
        }
    }

    /** Sneak-pull: haul him toward {@code to}; no fall damage after. */
    private void haul(Anchor a, Player p, Vector to, double speed) {
        Vector d = to.clone().subtract(chest(p));
        if (d.length() < 1.6) {
            p.setVelocity(p.getVelocity().multiply(0.3));
            return;
        }
        Vector v = d.normalize().multiply(Math.min(speed, 1.2));
        if (!safeAhead(p, v)) {
            home(a, p, "lava / void ahead");
            return;
        }
        p.setVelocity(v);
        safe(p);
        moved.forEach(m -> m.accept(p, v));
    }

    /** Momentum + chain out = drag (unless he is pulling). */
    private void chainOut(Anchor a, Player p) {
        if (a.state == State.HAND || a.state == State.CARRIED) return;
        double len = HadalRules.length(points(a, p).stream().map(HadalKnell::xyz).toList());
        if (a.state == State.FLYING && !a.returning) {   // a throw takes all the chain it needs: it never drags him (Kyle 2026-12-15)
            if (len > s.throwChain()) a.vel.setX(0).setZ(0);
            return;
        }
        if (len <= s.chain()) return;
        boolean momentum = a.state == State.FLYING && Math.hypot(a.vel.getX(), a.vel.getZ()) > 0.3
                || a.state == State.HOOKED && a.heavy && !a.pulling;
        if (!momentum) return;
        Vector toward = (a.bends.isEmpty() ? a.pos : a.bends.get(a.bends.size() - 1)).clone().subtract(chest(p));
        double sp = a.state == State.HOOKED ? 0.5 : a.vel.length() * 0.8;
        Vector v = toward.normalize().multiply(sp);
        if (!safeAhead(p, v)) {
            home(a, p, "lava / void ahead");
            return;
        }
        Location ahead = p.getLocation().add(v.clone().normalize());
        if (ahead.getBlock().getType().isSolid() || ahead.clone().add(0, 1, 0).getBlock().getType().isSolid()) {
            // wall hit mid-drag: he stops, the anchor drops where the chain went taut
            p.setVelocity(new Vector());
            if (a.state == State.FLYING) {
                drop(a);
            }
            return;
        }
        p.setVelocity(v);
        safe(p);
        if (a.state == State.FLYING) a.vel.multiply(0.85);
        moved.forEach(m -> m.accept(p, v));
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
        if (!a.bends.isEmpty()) {
            Vector before = a.bends.size() > 1 ? a.bends.get(a.bends.size() - 2) : a.pos;
            if (clear(a.world, before, me)) {
                a.bends.remove(a.bends.size() - 1);
                a.clearLast = before.clone();
                a.clearMe = me;
                return;
            }
        }
        for (int guard = 0; guard < 3; guard++) {   // a fast corner can need two
            Vector last = a.bends.isEmpty() ? a.pos : a.bends.get(a.bends.size() - 1);
            if (clear(a.world, last, me)) {
                a.clearLast = last.clone();
                a.clearMe = me;
                return;
            }
            if (a.bends.size() >= s.maxBends() || a.clearLast == null) return;
            Vector okA = a.clearLast, okB = a.clearMe, badA = last, badB = me;
            for (int i = 0; i < 10; i++) {
                Vector mA = okA.clone().add(badA).multiply(0.5), mB = okB.clone().add(badB).multiply(0.5);
                if (clear(a.world, mA, mB)) {
                    okA = mA;
                    okB = mB;
                } else {
                    badA = mA;
                    badB = mB;
                }
            }
            RayTraceResult hit = cut(a.world, badA, badB);
            if (hit == null || hit.getHitBlock() == null) return;
            Vector d = okB.clone().subtract(okA).normalize(), h = hit.getHitPosition();
            Vector corner = okA.clone().add(d.clone().multiply(h.clone().subtract(okA).dot(d)));   // on the last clear line
            Vector out = corner.clone().subtract(hit.getHitBlock().getLocation().add(0.5, 0.5, 0.5).toVector());
            out.subtract(d.clone().multiply(out.dot(d)));
            if (out.lengthSquared() > 1e-6) corner.add(out.normalize().multiply(0.15));
            if (corner.distanceSquared(last) < 0.04) return;
            a.bends.add(corner);
            a.clearLast = corner.clone();
            a.clearMe = okB;
        }
    }

    private static RayTraceResult cut(World w, Vector a, Vector b) {
        Vector d = b.clone().subtract(a);
        double len = d.length();
        return len < 0.5 ? null : w.rayTraceBlocks(a.toLocation(w), d.multiply(1 / len), len - 0.3, FluidCollisionMode.NEVER, true);
    }

    private static boolean clear(World w, Vector a, Vector b) {
        return cut(w, a, b) == null;
    }

    /** Anchor, bends, him. */
    private List<Vector> line(Anchor a, Player p) {
        List<Vector> pts = new ArrayList<>();
        pts.add(a.pos.clone());
        a.bends.forEach(b -> pts.add(b.clone()));
        if (p != null) pts.add(chest(p));
        return pts;
    }

    private record At(double along, Vector v) {
    }

    /** The whole chain: anchor, bends and looped mobs in order along it, him. */
    List<Vector> points(Anchor a, Player p) {
        List<Vector> base = line(a, p);
        if (a.loops.isEmpty() || base.size() < 2) return base;
        List<At> all = new ArrayList<>();
        for (int i = 0; i < base.size(); i++) all.add(new At(i, base.get(i)));
        for (LivingEntity m : a.loops) {
            if (m.equals(a.hooked)) continue;
            Vector c = middle(m);
            double best = Double.MAX_VALUE, along = 0;
            for (int i = 1; i < base.size(); i++) {
                Vector A = base.get(i - 1), d = base.get(i).clone().subtract(A);
                double t = Math.max(0.001, Math.min(0.999, c.clone().subtract(A).dot(d) / Math.max(1e-6, d.lengthSquared())));
                double q = A.clone().add(d.multiply(t)).distanceSquared(c);
                if (q < best) {
                    best = q;
                    along = i - 1 + t;
                }
            }
            all.add(new At(along, c));
        }
        all.sort(java.util.Comparator.comparingDouble(At::along));
        return new ArrayList<>(all.stream().map(At::v).toList());
    }

    static double[] xyz(Vector v) {
        return new double[]{v.getX(), v.getY(), v.getZ()};
    }

    // ------------------------------------------------------------------ home + snap-back

    /** Back to his hand (caught, or snapped back). */
    void home(Anchor a, Player p, String why) {
        release(a);
        a.state = State.HAND;
        a.vel = new Vector();
        a.ripped = a.slung = a.swinging = a.returning = false;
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
        if (a.snapped) {   // it strains in its hole
            var r = java.util.concurrent.ThreadLocalRandom.current();
            at = at.clone().add(new Vector(r.nextDouble(-0.05, 0.05), r.nextDouble(-0.03, 0.05), r.nextDouble(-0.05, 0.05)));
        }
        Vector ring = a.drawn.draw(a.world, at, face, pose);
        a.age++;
        if (a.state == State.CARRIED) return;
        List<Vector> pts = points(a, p);
        pts.set(0, ring);
        if (p != null) pts.set(pts.size() - 1, fist(p));
        double slack = a.state == State.FLYING ? a.returning ? 0 : 0.4
                : a.tense > 0 ? Math.max(0, 1 - a.tense / (double) s.tautTicks()) : a.pulling || a.swinging ? 0 : 1;
        List<AnchorFx.Loop> loops = new ArrayList<>();
        for (LivingEntity m : a.loops) {
            loops.add(new AnchorFx.Loop(middle(m), (m.getWidth() / 2 + 0.22) * (1 + 0.35 * slack)));   // it bites in as it tightens
        }
        a.drawn.chain(a.world, pts, slack, loops);
        if (a.returning && sp > 0.5 && a.age % 3 == 0) fx.groundDust(a.pos.toLocation(a.world), 6, 0.3, 0.1);
    }

    /** His right fist, where the chain ends. */
    private static Vector fist(Player p) {
        double y = Math.toRadians(p.getBodyYaw());
        return p.getLocation().toVector().add(new Vector(-Math.cos(y) * 0.38 - Math.sin(y) * 0.2, 0.85, -Math.sin(y) * 0.38 + Math.cos(y) * 0.2));
    }

    // ------------------------------------------------------------------ test helpers

    /** duet-test: an anchor of {@code owner} stuck at {@code at} (owner offline: snares use plain damage). */
    Anchor testStuck(UUID owner, World w, Vector at) {
        Anchor a = new Anchor(owner);
        a.world = w;
        a.pos = at.clone();
        a.state = State.STUCK;
        return a;
    }

    void crushTest(Anchor a) {
        crush(a, null);
    }

    long snares() {
        return snares;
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
