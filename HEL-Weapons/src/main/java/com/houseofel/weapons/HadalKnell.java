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
import com.houseofel.weapons.fx.BedrockFx;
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
 * Kyle's <b>Hadal Knell</b> (chained anchor; kit 2026-10-12/13; built by Claude Duet 2026-12-12 on a PLACEHOLDER pixel
 * anchor). The core loop, <b>Throw &amp; Pull</b>, everything on right click:
 * <ul>
 *   <li>Anchor in hand: tap = short throw, hold + release = charged throw (pearl-style arc along his aim).</li>
 *   <li>Anchor out: holding right click pulls; pull speed ramps up the longer it's held. It always pulls toward where he
 *       is now, so pulling to top speed and stepping aside is a <b>slingshot</b> past him.</li>
 *   <li>It bites into any solid block (<b>stuck</b>; visual only, no block damage) and stays where it lands. Pulling a
 *       stuck anchor: <b>normal pull</b> = the line snaps taut, whatever is on it is snared (rooted) + initial damage, a
 *       1.5 s tension phase crushes them, then it rips free and plows back (<b>Return Strike</b>); <b>sneak-pull</b> =
 *       it stays and hauls him to it (grapple).</li>
 *   <li>A mob it hits: normal mobs are <b>hooked</b> (a pull drags them to him); heavy ones (named list) act like a
 *       moving stuck anchor (snare / tension / tear, or sneak-pull to haul him to them).</li>
 *   <li>16-block chain. <b>Momentum + chain out = drag</b> (charged throws, slingshots, fleeing heavies drag him and
 *       anyone holding the chain); holding pull overrides. Damage: Impact grows with charge and fall height, Return
 *       Strike with speed, both capped below Narashi's top burst.</li>
 *   <li>The chain <b>wraps</b> around blocks: bend points where a block cuts the line, removed when it's clear again;
 *       pulled anchors come back along the bends; snares check every segment.</li>
 *   <li>Safety: no fall damage after any drag / haul / launch; the chain snaps and the anchor recalls before dragging
 *       anyone toward lava or the void; he stops at a wall mid-drag; logout / death / world change / long teleport /
 *       the anchor's chunk unloading = it snaps back to his hand.</li>
 * </ul>
 * <b>Weight</b> (Kyle 2026-12-14: "it is heavy ... for now, it feels so light"): he drags it along his side (item model);
 * holding right click heaves it overhead slowly and slows him; letting go starts a wind-up (windup-ticks) before it
 * leaves his hand, aimed where he looks then; it flies slower and drops faster, pulls get going slowly, and after a catch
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

    public record Settings(long tapMs, long chargeMs, double throwMin, double throwMax, double gravity, double chain,
                           int rampTicks, double pullMin, double pullMax, double impactBase, double impactPerCharge,
                           double impactPerBlock, double damageCap, double strikeBase, double snareDamage, long tensionMs,
                           double crushDamage, double snareRadius, double hitRadius, List<String> heavy, int maxBends,
                           double teleportSnap, int windupTicks, long recoverMs, double chargeSlow, int swingTicks,
                           double attackSpeed) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            List<String> heavy = c.getStringList("heavy");
            return new Settings(c.getLong("tap-ms", 250), c.getLong("charge-ms", 1800), c.getDouble("throw.min-speed", 0.65),
                    c.getDouble("throw.max-speed", 1.3), c.getDouble("gravity", 0.07), c.getDouble("chain-length", 16),
                    c.getInt("pull.ramp-ticks", 50), c.getDouble("pull.min-speed", 0.12), c.getDouble("pull.max-speed", 1.15),
                    c.getDouble("impact.base", 3), c.getDouble("impact.per-charge", 4), c.getDouble("impact.per-block-fallen", 0.4),
                    c.getDouble("damage-cap", 9), c.getDouble("return-strike.base", 2), c.getDouble("snare.damage", 4),
                    Math.round(c.getDouble("snare.tension-seconds", 1.5) * 1000), c.getDouble("snare.crush-damage", 1.5),
                    c.getDouble("snare.radius", 0.9), c.getDouble("hit-radius", 0.5), heavy.isEmpty() ? HEAVY_DEFAULT : heavy,
                    c.getInt("max-bends", 6), c.getDouble("teleport-snap-distance", 24),
                    c.getInt("weight.windup-ticks", 8), c.getLong("weight.recover-ms", 700),
                    c.getDouble("weight.charge-slowdown", 0.45), c.getInt("weight.swing-ticks", 26),
                    c.getDouble("weight.attack-speed", 0.5));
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
        long tensionStart;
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

    /** He let go: the anchor leaves his hand when this runs out. */
    private record Windup(long heldMs, int[] left) {
    }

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
    private final Map<UUID, Windup> windups = new HashMap<>();
    private final Map<UUID, Location> lastSpot = new HashMap<>();
    private long ticks;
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
        stack.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.itemAttributes().addModifier(Attribute.ATTACK_SPEED,
                new AttributeModifier(SLOW_ARM, s.attackSpeed() - 4, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND)).build());
    }

    /** The item in his hand shows the anchor, or only its chain while it is out (and older copies get the heavy setup). */
    private void syncItem(Player p) {
        var held = items.held(p).filter(h -> h.weapon().id().equals(weaponId));
        if (held.isEmpty()) return;
        Anchor a = anchors.get(p.getUniqueId());
        String want = a == null || a.state == State.HAND ? FORM_HAND : FORM_OUT;
        ItemStack stack = p.getInventory().getItemInMainHand();
        if (held.get().isForm(want) && ARM_SWING.stream().allMatch(stack::hasData)) return;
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
        if (a.state == State.HAND && !chargeStart.containsKey(p.getUniqueId()) && !windups.containsKey(p.getUniqueId())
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
            Windup w = windups.get(id);
            if (start != null && (!p.isHandRaised() || !holds)) {
                chargeStart.remove(id);
                if (holds) {   // let go: one more heave before it leaves his hand
                    windups.put(id, w = new Windup(now - start, new int[]{s.windupTicks()}));
                    p.getWorld().playSound(p.getLocation(), "entity.iron_golem.attack", 0.7f, 0.5f);
                }
            } else if (start != null && ticks % 12 == 0 && now - start < s.chargeMs()) {
                p.getWorld().playSound(p.getLocation(), "block.chain.step", 0.5f, 0.5f);   // it creaks up
                chunks.chunks(p.getWorld(), p.getEyeLocation().add(0, 0.6, 0).toVector(), "rust", 3, 0.5, 0.4, 0.06, 0.6, -5);
            }
            if (w != null && (!holds || anchor(p).state != State.HAND)) windups.remove(id);
            else if (w != null && --w.left()[0] <= 0) {
                windups.remove(id);
                p.swingMainHand();
                throwAnchor(p, anchor(p), w.heldMs());
            }
            heft(p, holds && (chargeStart.containsKey(id) || windups.containsKey(id)));
            if (holds) syncItem(p);
            dragging(p, holds && inHand(p) && !chargeStart.containsKey(id));
        }
        for (Anchor a : List.copyOf(anchors.values())) {
            if (a.state == State.HAND) continue;
            Player p = Bukkit.getPlayer(a.owner);
            if (p == null) {
                home(a, null, "owner gone");
                continue;
            }
            try {
                boolean pull = p.isHandRaised() && holdsWeapon(p) && a.state != State.CARRIED;
                if (pull && !a.pulling) a.sneakPull = p.isSneaking();
                a.pulling = pull;
                a.pullTicks = pull ? a.pullTicks + 1 : 0;
                if (!a.world.isChunkLoaded(a.pos.getBlockX() >> 4, a.pos.getBlockZ() >> 4)) {
                    home(a, p, "its chunk unloaded");
                    continue;
                }
                wrap(a, p);
                step(a, p, now);
                if (a.state != State.HAND) draw(a, p);
            } catch (RuntimeException e) {
                plugin.getLogger().log(java.util.logging.Level.WARNING, "[hadal] tick failed; anchor home", e);
                home(a, p, "error");
            }
        }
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
        a.charge = heldMs < s.tapMs() ? 0 : HadalRules.charge(heldMs, s.chargeMs());
        a.maxCharge = heldMs >= s.chargeMs();
        a.vel = dir.multiply(HadalRules.throwSpeed(heldMs, s.tapMs(), s.chargeMs(), s.throwMin(), s.throwMax()));
        a.state = State.FLYING;
        a.returning = false;
        a.fallFrom = a.pos.getY();
        a.bends.clear();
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

    /** Next point the anchor travels toward when pulled: its nearest bend, else Kyle. */
    private Vector waypoint(Anchor a, Player p) {
        return a.bends.isEmpty() ? chest(p) : a.bends.get(0);
    }

    private void step(Anchor a, Player p, long now) {
        double speed = HadalRules.pullSpeed(a.pullTicks, s.rampTicks(), s.pullMin(), s.pullMax());
        switch (a.state) {
            case FLYING, LYING -> {
                if (a.pulling) {
                    a.state = State.FLYING;
                    a.returning = true;
                    Vector to = waypoint(a, p).subtract(a.pos);
                    if (to.length() < speed + 0.6) {
                        if (!a.bends.isEmpty()) a.bends.remove(0);
                        else {
                            home(a, p, null);   // caught
                            return;
                        }
                    }
                    a.vel = to.normalize().multiply(speed);
                } else if (a.state == State.LYING) {
                    return;
                } else {
                    for (var h : flightHooks) if (h.test(p, a)) return;
                    a.vel.setY(a.vel.getY() - s.gravity());
                    a.vel.multiply(0.99);
                }
                fly(a, p, now);
            }
            case STUCK -> stuck(a, p, speed, now);
            case HOOKED -> hooked(a, p, speed, now);
            case CARRIED -> { }
            default -> { }
        }
        chainOut(a, p);
    }

    /** One tick of flight: blocks, mobs, Return Strike. */
    private void fly(Anchor a, Player p, long now) {
        double len = a.vel.length();
        if (len < 1e-4) return;
        Vector dir = a.vel.clone().multiply(1 / len);
        Location from = a.pos.toLocation(a.world);
        if (a.returning && len > 0.5) returnStrike(a, p, a.pos, dir, len, now);
        RayTraceResult hit = a.world.rayTrace(from, dir, len, FluidCollisionMode.NEVER, true, s.hitRadius(),
                e -> !e.getUniqueId().equals(a.owner) && !a.returning && (sweep.hittable(e) || e instanceof Boat));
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
            Vector at = hit.getHitPosition();
            if (a.returning) {   // a pulled anchor meeting a wall drops there
                a.pos = at.subtract(dir.clone().multiply(0.3));
                a.state = State.LYING;
                a.vel = new Vector();
                return;
            }
            a.pos = at.subtract(dir.clone().multiply(0.15));
            a.state = State.STUCK;
            a.vel = new Vector();
            impact(a, p, a.pos, null);
            return;
        }
        a.pos = a.pos.clone().add(a.vel);
        if (a.pos.getY() < a.world.getMinHeight() + 2) home(a, p, "the void");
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
        if (n > 0) plugin.getLogger().info("[hadal] impact " + Math.round(dmg) + " on " + n);
        landHooks.forEach(h -> h.accept(p, a));
    }

    /** A pulled / slingshot anchor hits everything along its path, once per pass per mob. */
    private void returnStrike(Anchor a, Player p, Vector from, Vector dir, double len, long now) {
        double dmg = HadalRules.returnStrike(len, s.pullMax(), s.strikeBase(), s.damageCap());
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
            chunks.chunks(a.world, m, "abyss", 6, 0.3, 2.5, 0.09, 0.3, -7);
        }
    }

    /** Stuck: normal pull = snare -> tension (crush) -> rip free; sneak-pull = haul him to it. */
    private void stuck(Anchor a, Player p, double speed, long now) {
        if (!a.pulling) {
            if (a.tensionStart != 0) release(a);
            return;
        }
        if (a.sneakPull) {
            haul(a, p, a.bends.isEmpty() ? a.pos : a.bends.get(a.bends.size() - 1), speed);
            return;
        }
        if (a.tensionStart == 0) snare(a, p, now);
        else if (now - a.tensionStart >= s.tensionMs()) {   // rips free and plows back (Return Strike)
            release(a);
            a.state = State.FLYING;
            a.returning = true;
            a.world.playSound(a.pos.toLocation(a.world), "block.chain.break", 1f, 0.6f);
        } else if (((now - a.tensionStart) / 50) % 10 == 0) crush(a, p);
    }

    /** The line snaps taut: everything along every segment is rooted + takes initial damage. */
    void snare(Anchor a, Player p, long now) {
        a.tensionStart = now;
        a.snared.clear();
        List<Vector> pts = points(a, p);
        for (int i = 1; i < pts.size(); i++) {
            Vector A = pts.get(i - 1), B = pts.get(i);
            Location mid = A.clone().add(B).multiply(0.5).toLocation(a.world);
            double r = A.distance(B) / 2 + 1;
            for (Entity e : a.world.getNearbyEntities(mid, r, r, r)) {
                if (!sweep.hittable(e) || a.snared.contains(e)) continue;
                Vector m = e.getLocation().add(0, e.getHeight() / 2, 0).toVector();
                if (HadalRules.toSegment(xyz(m), xyz(A), xyz(B)) > s.snareRadius() + e.getWidth() / 2) continue;
                LivingEntity le = (LivingEntity) e;
                a.snared.add(le);
                le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, (int) (s.tensionMs() / 50) + 4, 9, true, false, false));
                if (p != null) sweep.damage(le, p, s.snareDamage());
                else {
                    le.setNoDamageTicks(0);
                    le.damage(s.snareDamage());
                }
            }
        }
        snares += a.snared.size();
        if (!a.snared.isEmpty()) feedPressure(a.owner, 10.0 * a.snared.size());
        if (!a.snared.isEmpty()) ThreatService.record(p, com.houseofel.weapons.engine.SkillTag.CONTROL, "snare");
        a.world.playSound(a.pos.toLocation(a.world), "block.chain.hit", 1f, 0.5f);
        drawTaut(a, p);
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

    private void release(Anchor a) {
        for (LivingEntity le : a.snared) if (le.isValid()) le.removePotionEffect(PotionEffectType.SLOWNESS);
        a.snared.clear();
        a.tensionStart = 0;
    }

    /** Hooked: normal mobs are dragged to him; heavy ones act like a moving stuck anchor. */
    private void hooked(Anchor a, Player p, double speed, long now) {
        Entity e = a.hooked != null ? a.hooked : boatHooked;
        if (e == null || !e.isValid() || (e instanceof LivingEntity le && le.isDead())) {
            boatHooked = null;
            a.hooked = null;
            a.state = State.LYING;
            return;
        }
        a.pos = e.getLocation().add(0, e.getHeight() / 2, 0).toVector();
        if (a.heavy) {
            if (!a.pulling) {
                if (a.tensionStart != 0) release(a);
                return;
            }
            if (a.sneakPull) haul(a, p, a.pos, speed);
            else if (a.tensionStart == 0) snare(a, p, now);
            else if (now - a.tensionStart >= s.tensionMs()) {   // tears free
                release(a);
                a.state = State.FLYING;
                a.returning = true;
                a.hooked = null;
            } else if (((now - a.tensionStart) / 50) % 10 == 0) crush(a, p);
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
        if (len <= s.chain()) return;
        boolean momentum = (a.state == State.FLYING && a.vel.length() > 0.2) || (a.state == State.HOOKED && a.heavy && !a.pulling);
        if (a.pulling || !momentum) {
            if (a.state == State.FLYING && !a.returning) {   // out of chain while pulling: it just stops and comes back
                a.vel = new Vector();
            }
            return;
        }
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
                a.state = State.LYING;
                a.vel = new Vector();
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

    /** Bend points: a block cutting the line from the last point to him adds one; a clear line removes it. */
    private void wrap(Anchor a, Player p) {
        if (a.state == State.CARRIED) return;
        Vector me = chest(p);
        Vector last = a.bends.isEmpty() ? a.pos : a.bends.get(a.bends.size() - 1);
        if (!a.bends.isEmpty()) {
            Vector before = a.bends.size() > 1 ? a.bends.get(a.bends.size() - 2) : a.pos;
            if (clear(a.world, before, me)) {
                a.bends.remove(a.bends.size() - 1);
                return;
            }
        }
        if (a.bends.size() >= s.maxBends()) return;
        Vector d = me.clone().subtract(last);
        double len = d.length();
        if (len < 1.5) return;
        RayTraceResult hit = a.world.rayTraceBlocks(last.toLocation(a.world), d.clone().multiply(1 / len), len - 0.8,
                FluidCollisionMode.NEVER, true);
        if (hit == null || hit.getHitBlockFace() == null) return;
        Vector bend = hit.getHitPosition().add(hit.getHitBlockFace().getDirection().multiply(0.35));
        if (bend.distanceSquared(last) > 0.5) a.bends.add(bend);
    }

    private static boolean clear(World w, Vector a, Vector b) {
        Vector d = b.clone().subtract(a);
        double len = d.length();
        if (len < 0.5) return true;
        return w.rayTraceBlocks(a.toLocation(w), d.multiply(1 / len), len - 0.5, FluidCollisionMode.NEVER, true) == null;
    }

    List<Vector> points(Anchor a, Player p) {
        List<Vector> pts = new ArrayList<>();
        pts.add(a.pos.clone());
        a.bends.forEach(b -> pts.add(b.clone()));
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
        a.state = State.HAND;
        a.vel = new Vector();
        a.bends.clear();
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
        windups.remove(id);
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
        Vector ring = a.drawn.draw(a.world, a.pos, face, pose);
        a.age++;
        if (a.state == State.CARRIED) return;
        List<Vector> pts = points(a, p);
        pts.set(0, ring);
        if (p != null) pts.set(pts.size() - 1, fist(p));
        a.drawn.chain(a.world, pts);
        if (a.age % 2 == 0) bedrockChain(a.world, pts);
        if (a.returning && sp > 0.5 && a.age % 3 == 0) fx.groundDust(a.pos.toLocation(a.world), 6, 0.3, 0.1);
    }

    private void drawTaut(Anchor a, Player p) {
        bedrockChain(a.world, points(a, p));
    }

    /** His right fist, where the chain ends. */
    private static Vector fist(Player p) {
        double y = Math.toRadians(p.getBodyYaw());
        return p.getLocation().toVector().add(new Vector(-Math.cos(y) * 0.38 - Math.sin(y) * 0.2, 0.85, -Math.sin(y) * 0.38 + Math.cos(y) * 0.2));
    }

    private void bedrockChain(World w, List<Vector> pts) {
        if (!anyBedrock(pts.get(0).toLocation(w))) return;
        for (int i = 1; i < pts.size(); i++) {
            Vector A = pts.get(i - 1), d = pts.get(i).clone().subtract(A);
            double len = d.length();
            if (len < 1e-3) continue;
            d.multiply(1 / len);
            for (double t = 0; t < len; t += 2) {   // the art tiles 2 blocks
                BedrockFx.particleVars(A.clone().add(d.clone().multiply(t)).toLocation(w), "hel_weapons:anchor_chain", viewRange,
                        Map.of("dx", d.getX(), "dy", d.getY(), "dz", d.getZ(), "len", Math.min(2, len - t)));
            }
        }
    }

    private boolean anyBedrock(Location at) {
        for (Player v : at.getWorld().getPlayers()) {
            if (platforms.isBedrock(v) && v.getLocation().distanceSquared(at) <= viewRange * viewRange) return true;
        }
        return false;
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
