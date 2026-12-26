package com.houseofel.weapons;

import com.houseofel.weapons.engine.KyutiRules;
import com.houseofel.weapons.engine.SkillDefinition;
import com.houseofel.weapons.engine.SkillTag;
import com.houseofel.weapons.engine.TargetKind;
import com.houseofel.weapons.fx.KyutiFx;
import io.papermc.paper.datacomponent.DataComponentTypes;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * KyutiCorgi's wind healing staff, Kit 1 "Steady Breeze" (kit Kyle 2026-12-14; Wind Staff V2 with its clips and effects
 * 2026-12-24: {@link WindPose}, {@link KyutiFx}). All names are working names.
 * <p>
 * This class is the kit's core: the item (hold-to-use like Narashi's staff, so a Bedrock phone reports a finger held on
 * empty sky), her input (tap = Gusts, hold = Breeze, on blocks and on empty sky), the shared ally / enemy filter, healing
 * (which feeds her Wind Gauge) and the gauges themselves. Every skill plugs in through {@link Hooks}.
 * <ul>
 *   <li>tap: an arm swing (Java left click, Bedrock tap), or a "use" (Java right click, Bedrock tap on a block in reach)
 *       that ends before {@code controls.hold-ms};</li>
 *   <li>hold: the hand raised (hold-to-use item: Java holding right click, Bedrock long-press on sky) or repeated block
 *       hits (Bedrock long-press on a block) for {@code controls.hold-ms} or longer.</li>
 * </ul>
 */
public final class Kyuti implements Listener {
    public static final SkillDefinition DEFINITION = new SkillDefinition("kyuti_staff_input", "Gusts / Breeze",
            java.util.Set.of(SkillTag.DAMAGE, SkillTag.SUPPORT));
    private static final NamespacedKey GAUGE_KEY = new NamespacedKey(WeaponItems.NAMESPACE, "wind_gauge");

    /** Core numbers (config kyuti.controls / kyuti.targets / kyuti.wind-gauge). */
    public record Settings(long holdMs, long holdGapMs, boolean tapHurtsPassive, double passivePush, double gaugeMax,
                           double perHpHealed, double blocksPerPoint, double fightRange) {
        public static Settings from(ConfigurationSection k) {
            if (k == null) k = new MemoryConfiguration();
            return new Settings(k.getLong("controls.hold-ms", 250), k.getLong("controls.hold-gap-ms", 350),
                    k.getBoolean("tap-hurts-passive", false), k.getDouble("passive-push", 0.35),
                    k.getDouble("wind-gauge.max", 100), k.getDouble("wind-gauge.per-hp-healed", 1),
                    k.getDouble("wind-gauge.blocks-per-point", 5), k.getDouble("wind-gauge.fight-range", 16));
        }
    }

    /** What the rest of her kit plugs into. Every method has a do-nothing default. */
    public interface Hooks {
        /** A tap: one gust. */
        default void gust(Player p) {
        }

        /** The hold goes on (every tick while held past hold-ms). */
        default void breeze(Player p, long heldMs) {
        }

        /** The hold ended. */
        default void breezeEnd(Player p) {
        }

        /** Her tap / gust reached a passive mob or a pet (never hurt; Shepherd's Breeze, Sniffer Snack Wind). */
        default void touchedPassive(Player p, LivingEntity mob) {
        }
    }

    private final Plugin plugin;
    private final Settings s;
    private final WeaponItems items;
    private final Sweep sweep;
    private final KyutiFx fx;
    private final WindPose pose;
    private final WindCarry carry;
    private final String weaponId;
    private final List<Hooks> hooks = new ArrayList<>();
    private final Map<UUID, KyutiRules.Gauge> gauges = new HashMap<>();
    /** Per player: {press start, last hold evidence, breezing 0/1, held on a block 0/1}. */
    private final Map<UUID, long[]> presses = new HashMap<>();
    private long ticks, gusts, breezeTicks;

    public Kyuti(Plugin plugin, Settings settings, WeaponItems items, Sweep sweep, KyutiFx fx, WindPose pose, WindCarry carry, String weaponId) {
        this.plugin = plugin;
        this.s = settings;
        this.items = items;
        this.sweep = sweep;
        this.fx = fx;
        this.pose = pose;
        this.carry = carry;
        this.weaponId = weaponId;
        items.customize(weaponId, BubbleStream::holdToUse);   // the same never-finishing consumable as Narashi's staff
        CombatListener.ROUTES.put(DEFINITION.id(), this::input);
        Bukkit.getOnlinePlayers().forEach(this::load);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    public Settings settings() {
        return s;
    }

    public KyutiFx fx() {
        return fx;
    }

    /** Her clips. */
    WindPose pose() {
        return pose;
    }

    /** The enemies her wind carries. */
    WindCarry carry() {
        return carry;
    }

    public Plugin plugin() {
        return plugin;
    }

    public String weaponId() {
        return weaponId;
    }

    public void addHooks(Hooks h) {
        hooks.add(h);
    }

    // ------------------------------------------------------------------ the item

    public Optional<WeaponItems.Held> staff(Player p) {
        return items.held(p).filter(h -> h.weapon().id().equals(weaponId));
    }

    public boolean holdsStaff(Player p) {
        return staff(p).isPresent();
    }

    public boolean isStaff(org.bukkit.inventory.ItemStack stack) {
        return items.read(stack).map(h -> h.weapon().id().equals(weaponId)).orElse(false);
    }

    @EventHandler(ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        if (isStaff(event.getItem())) event.setCancelled(true);   // never actually used up
    }

    // ------------------------------------------------------------------ input

    /** From CombatListener.ROUTES: "swing" (tap) or "use" (right click / Bedrock tap on a block / long-press start). */
    void input(Player p, String kind) {
        if (!holdsStaff(p)) return;
        long now = System.currentTimeMillis();
        if (kind.equals("swing")) {
            long[] press = presses.get(p.getUniqueId());
            if (press == null || press[2] == 0) fireGust(p);   // a swing during the Breeze is not a gust
            return;
        }
        presses.computeIfAbsent(p.getUniqueId(), k -> new long[]{now, now, 0, 0})[1] = now;
    }

    /** Bedrock long-press on a block arrives as block hits (mining is cancelled by CombatListener); keep the hold going. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onBlockHit(BlockDamageEvent event) {
        Player p = event.getPlayer();
        if (!holdsStaff(p)) return;
        long now = System.currentTimeMillis();
        long[] press = presses.computeIfAbsent(p.getUniqueId(), k -> new long[]{now, now, 0, 0});
        press[1] = now;
        press[3] = 1;
    }

    /** A gust reached a passive mob / pet (it was only pushed). */
    void passiveTouched(Player p, LivingEntity mob) {
        for (Hooks h : hooks) h.touchedPassive(p, mob);
    }

    private void fireGust(Player p) {
        gusts++;
        for (Hooks h : hooks) h.gust(p);
    }

    private void tick() {
        ticks++;
        long now = System.currentTimeMillis();
        for (Iterator<Map.Entry<UUID, long[]>> it = presses.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, long[]> e = it.next();
            long[] press = e.getValue();
            Player p = Bukkit.getPlayer(e.getKey());
            boolean held = p != null && holdsStaff(p);
            if (held && p.isHandRaised()) press[1] = now;
            // block hits repeat with gaps, so they get hold-gap-ms of grace; a plain "use" ends as soon as the hand drops
            boolean holding = held && now - press[1] <= (press[3] == 1 ? s.holdGapMs() : 0) + 60;
            long heldMs = (holding ? now : press[1]) - press[0];
            KyutiRules.Press what = KyutiRules.press(heldMs, s.holdMs(), !holding);
            if (what == KyutiRules.Press.HOLD) {
                press[2] = 1;
                breezeTicks++;
                for (Hooks h : hooks) h.breeze(p, heldMs);
            } else if (!holding) {
                it.remove();
                if (p == null) continue;
                if (what == KyutiRules.Press.TAP && held) fireGust(p);
                if (press[2] == 1) for (Hooks h : hooks) h.breezeEnd(p);
            }
        }
        if (ticks % 20 == 0) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                staff(p).ifPresent(h -> {   // an older staff: pick up the hold-to-use component
                    if (!h.stack().hasData(DataComponentTypes.CONSUMABLE)) items.refresh(h);
                });
            }
        }
    }

    /** True while her hold (Breeze) is on. */
    public boolean breezing(Player p) {
        long[] press = presses.get(p.getUniqueId());
        return press != null && press[2] == 1;
    }

    public long gustCount() {
        return gusts;
    }

    // ------------------------------------------------------------------ who is who

    /** An enemy for her SKILLS (Breeze slow, Whirl, the Eye): the shared weapon filter, never passive mobs. */
    public boolean enemy(Entity e) {
        return sweep.hittable(e) && sweep.classify(e) != TargetKind.PASSIVE;
    }

    /** An enemy for her TAP (Gusts): as {@link #enemy}, plus passive mobs only when tap-hurts-passive is on. */
    public boolean tapEnemy(Entity e) {
        if (e instanceof LivingEntity l && !l.isDead() && s.tapHurtsPassive() && sweep.classify(e) == TargetKind.PASSIVE) return true;
        return enemy(e);
    }

    /** Passive mobs and pets: her taps only push them (and wake the hidden features). */
    public boolean gentle(Entity e) {
        if (!(e instanceof LivingEntity l) || l.isDead() || tapEnemy(e)) return false;
        TargetKind k = sweep.classify(e);
        return k == TargetKind.PASSIVE || k == TargetKind.TAMED;
    }

    /** Self-test only: a test mob with this tag stands in for an ally player (no player needed headless). */
    public static final String TEST_ALLY = "hel_kyuti_test_ally";

    /** Players are her allies (never NPCs, spectators or the dead). */
    public static boolean ally(Entity e) {
        if (e instanceof LivingEntity l && !l.isDead() && e.getScoreboardTags().contains(TEST_ALLY)) return true;
        return e instanceof Player p && !p.hasMetadata("NPC") && !p.isDead() && p.getGameMode() != GameMode.SPECTATOR;
    }

    public Sweep sweep() {
        return sweep;
    }

    /** Her own damage (the shared weapon path, so region protection still applies); no player = the self-test. */
    public boolean damage(LivingEntity target, Player attacker, double amount) {
        if (attacker != null) return sweep.damage(target, attacker, amount);
        double before = target.getHealth();
        target.setNoDamageTicks(0);
        target.damage(amount);
        return target.isDead() || target.getHealth() < before;
    }

    /** Is a fight on around her: an enemy within the fight range targeting a player (Eye of the Storm's trigger). */
    public boolean fightOn(Player p) {
        double r = s.fightRange();
        for (Entity e : p.getNearbyEntities(r, r, r)) {
            if (e instanceof Mob m && enemy(m) && m.getTarget() instanceof Player t && !t.hasMetadata("NPC")) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ healing + the gauge

    public double heal(Player healer, LivingEntity target, double amount) {
        return heal(healer, target, amount, KyutiFx.Heal.SMALL, 0);
    }

    /**
     * Heals {@code target} by {@code amount} HP (a real regain event, so other plugins see it) and shows its hearts ({@code look},
     * {@code delay} ticks later: only the hearts wait).
     * HP she restores on OTHERS fills her Wind Gauge (+per-hp-healed a point); her own heals don't.
     * @return HP actually restored
     */
    public double heal(Player healer, LivingEntity target, double amount, KyutiFx.Heal look, int delay) {
        if (target.isDead() || amount <= 0) return 0;
        var maxAttr = target.getAttribute(Attribute.MAX_HEALTH);
        double max = maxAttr == null ? 20 : maxAttr.getValue();
        double before = target.getHealth();
        if (KyutiRules.healed(before, max, amount) <= 0) return 0;
        target.heal(amount, EntityRegainHealthEvent.RegainReason.CUSTOM);
        double healed = Math.max(0, target.getHealth() - before);
        if (healed <= 0) return 0;
        fx.heal(target, look, delay);
        if (healer != null && !target.getUniqueId().equals(healer.getUniqueId()) && !gaugeLocked(healer)) {
            gauge(healer).add(healed * s.perHpHealed());
        }
        return healed;
    }

    private java.util.function.Predicate<Player> gaugeLock = p -> false;

    /** Nothing fills the gauge while this says so (Eye of the Storm running). */
    public void gaugeLock(java.util.function.Predicate<Player> lock) {
        this.gaugeLock = lock;
    }

    public boolean gaugeLocked(Player p) {
        return gaugeLock.test(p);
    }

    public KyutiRules.Gauge gauge(Player p) {
        return gauges.computeIfAbsent(p.getUniqueId(), k -> new KyutiRules.Gauge(s.gaugeMax()));
    }

    private void load(Player p) {
        Double v = p.getPersistentDataContainer().get(GAUGE_KEY, PersistentDataType.DOUBLE);
        gauge(p).set(v == null ? 0 : v);
    }

    private void save(Player p) {
        KyutiRules.Gauge g = gauges.get(p.getUniqueId());
        if (g != null) p.getPersistentDataContainer().set(GAUGE_KEY, PersistentDataType.DOUBLE, g.value());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        load(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        save(event.getPlayer());
        gauges.remove(event.getPlayer().getUniqueId());
        presses.remove(event.getPlayer().getUniqueId());
    }

    /** Plugin disable: saves every gauge. */
    public void saveAll() {
        Bukkit.getOnlinePlayers().forEach(this::save);
    }

    /** A spot on the ground at most {@code reach} blocks along her look (else 2.8 blocks in front of her). */
    public Location aimedGround(Player p, double reach) {
        Location eye = p.getEyeLocation();
        var hit = p.getWorld().rayTraceBlocks(eye, eye.getDirection(), reach, org.bukkit.FluidCollisionMode.NEVER, true);
        Location at;
        if (hit == null || hit.getHitBlock() == null) return groundAhead(p.getLocation(), p.getEyeHeight(), 2.8);   // not on her feet: it would fill her view
        at = hit.getHitPosition().toLocation(p.getWorld());
        if (hit.getHitBlockFace() != null) at.add(hit.getHitBlockFace().getDirection().multiply(0.3));
        // settle onto the ground below (at most 4 blocks down)
        for (int i = 0; i < 5; i++) {
            if (!at.clone().subtract(0, 0.05, 0).getBlock().isPassable()) break;
            at.subtract(0, 1, 0);
        }
        at.setY(Math.floor(at.getY() + 0.05));
        if (!at.getBlock().isPassable()) at.add(0, 1, 0);
        return at;
    }

    /**
     * The ground {@code reach} blocks in front of her, whichever way she looks up or down (Whirl); where there is none, or a wall is
     * in between, the nearest free spot before it, at last her own feet.
     */
    public static Location groundAhead(Location feet, double eyes, double reach) {
        double a = Math.toRadians(feet.getYaw());
        org.bukkit.util.Vector way = new org.bukkit.util.Vector(-Math.sin(a), 0, Math.cos(a));
        var wall = feet.getWorld().rayTraceBlocks(feet.clone().add(0, eyes, 0), way, reach, org.bukkit.FluidCollisionMode.NEVER, true);
        double far = wall == null ? reach : Math.max(0, wall.getHitPosition().distance(feet.toVector().add(new org.bukkit.util.Vector(0, eyes, 0))) - 0.6);
        for (double d = far; d >= 0.9; d -= 0.5) {
            Location at = floor(feet.clone().add(way.clone().multiply(d)));
            if (at != null) return at;
        }
        Location own = feet.clone();
        own.setPitch(0);
        return own;
    }

    /** The top of the ground (or of water) from two blocks above to four below; null = none, or no room on it. */
    private static Location floor(Location at) {
        org.bukkit.block.Block b = at.clone().add(0, 2, 0).getBlock();
        if (!open(b)) return null;
        for (int i = 0; i < 6; i++, b = b.getRelative(0, -1, 0)) {
            org.bukkit.block.Block under = b.getRelative(0, -1, 0);
            if (open(under)) continue;
            Location l = at.clone();
            l.setPitch(0);
            l.setY(under.isLiquid() ? under.getY() + 0.9 : under.getBoundingBox().getMaxY());
            return l;
        }
        return null;
    }

    private static boolean open(org.bukkit.block.Block b) {
        return b.isPassable() && !b.isLiquid();
    }

    public long breezeTicks() {
        return breezeTicks;
    }
}
