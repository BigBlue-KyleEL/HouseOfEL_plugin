package com.houseofel.weapons;

import com.houseofel.weapons.engine.Platform;
import com.houseofel.weapons.engine.PlayerWeaponState;
import com.houseofel.weapons.engine.WeaponSettings;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.function.Function;

/** Weapon input: arm swings become (debounced) attacks; vanilla hoe damage, tilling and block breaking are off. */
public final class CombatListener implements Listener {
    private final WeaponItems items;
    private final PlatformService platforms;
    private final WeaponSettings settings;
    private final Sweep sweep;
    private final ReapingArc reapingArc;
    private final Function<Player, PlayerWeaponState> states;
    private final PactMenu pactMenu;
    private final BubbleStream bubbleStream;

    /**
     * Other weapons' own inputs (Claude Duet 2026-12-11, ducky's leek): skill id -> handler(player, kind), kind "swing"
     * (left click / tap) or "use" (right click / long-press). A held weapon with that skill sends its inputs there
     * instead of Reaping Arc, and keeps its item use (hold-to-use items).
     */
    public static final java.util.Map<String, java.util.function.BiConsumer<Player, String>> ROUTES =
            new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * debug.trace-bedrock-input (Kyle 2026-12-13: underwater, a tap on open water never attacks): logs every input a
     * Bedrock player holding a weapon sends, with whether they are in water, so the next try shows what arrives.
     */
    static volatile boolean traceBedrockInput;
    static java.util.logging.Logger log = java.util.logging.Logger.getLogger("HEL-Weapons");

    private void trace(Player p, String what) {
        if (!traceBedrockInput || !platforms.isBedrock(p) || items.held(p).isEmpty()) return;
        log.info("[input-trace] " + p.getName() + " " + what + (inWater(p) ? " (in water)" : "") + " sneak=" + p.isSneaking()
                + " swim=" + p.isSwimming());
    }

    private static boolean inWater(Player p) {
        return p.isInWater() || p.getEyeLocation().getBlock().getType() == org.bukkit.Material.WATER;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void traceSwing(PlayerAnimationEvent event) {
        trace(event.getPlayer(), "animation " + event.getAnimationType() + (event.isCancelled() ? " (cancelled)" : ""));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void traceInteract(PlayerInteractEvent event) {
        trace(event.getPlayer(), "interact " + event.getAction() + " hand=" + event.getHand()
                + (event.getClickedBlock() != null ? " block=" + event.getClickedBlock().getType() : ""));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void traceBlockDamage(BlockDamageEvent event) {
        trace(event.getPlayer(), "block-damage " + event.getBlock().getType());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void traceEntity(PlayerInteractEntityEvent event) {
        trace(event.getPlayer(), "interact-entity " + event.getRightClicked().getType());
    }

    /**
     * Underwater fallback (Kyle 2026-12-13): a Bedrock scythe holder in water whose tap on open water arrives as a
     * left-click on a block / air (or a block-damage) rather than a swing still attacks. Same dedupe gate as a swing,
     * so a swing that also arrives never doubles it.
     */
    private void waterClick(Player p) {
        if (!scytheHoldOnBedrock(p) || !inWater(p)) return;
        long asked = System.currentTimeMillis();
        // wait a tick: if a real swing for this tap arrives, it attacks and this does nothing (never a double hit)
        org.bukkit.plugin.Plugin plugin = org.bukkit.Bukkit.getPluginManager().getPlugin("HEL-Weapons");
        if (plugin == null) return;
        org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Long swung = lastSwing.get(p.getUniqueId());
            if (!p.isOnline() || (swung != null && swung >= asked - 60)) return;
            var held = items.held(p);
            if (held.isEmpty()) return;
            long now = System.currentTimeMillis();
            if (states.apply(p).input.acceptSwing(now, settings.dedupeMs(Platform.BEDROCK), settings.ignoreAfterUseMs)) {
                if (traceBedrockInput) log.info("[input-trace] " + p.getName() + " underwater fallback attack");
                reapingArc.click(p, held.get(), now);
            }
        }, 1L);
    }

    private final java.util.Map<java.util.UUID, Long> lastSwing = new java.util.concurrent.ConcurrentHashMap<>();

    private static java.util.function.BiConsumer<Player, String> route(WeaponItems.Held held) {
        for (String skill : held.weapon().skillIds()) {
            var r = ROUTES.get(skill);
            if (r != null) return r;
        }
        return null;
    }

    public CombatListener(WeaponItems items, PlatformService platforms, WeaponSettings settings, Sweep sweep,
                          ReapingArc reapingArc, Function<Player, PlayerWeaponState> states, PactMenu pactMenu,
                          BubbleStream bubbleStream) {
        this.pactMenu = pactMenu;
        this.bubbleStream = bubbleStream;
        this.items = items;
        this.platforms = platforms;
        this.settings = settings;
        this.sweep = sweep;
        this.reapingArc = reapingArc;
        this.states = states;
    }

    @EventHandler
    public void onSwing(PlayerAnimationEvent event) {
        if (event.getAnimationType() != PlayerAnimationType.ARM_SWING) return;
        Player p = event.getPlayer();
        lastSwing.put(p.getUniqueId(), System.currentTimeMillis());
        var held = items.held(p);
        if (held.isEmpty()) return;
        long now = System.currentTimeMillis();
        Platform pf = platforms.of(p);
        if (!states.apply(p).input.acceptSwing(now, settings.dedupeMs(pf), settings.ignoreAfterUseMs)) return;
        // Bedrock: sneak + tap opens the Pact ally menu instead of swinging (Java's sneak + click is unchanged)
        if (pf == Platform.BEDROCK && p.isSneaking() && held.get().weapon().skillIds().contains(PactService.DEFINITION.id())) {
            pactMenu.tap(p, now);
            return;
        }
        if (held.get().weapon().skillIds().contains(BubbleStream.DEFINITION.id())) {
            bubbleStream.input(p, "swing");   // Narashi: tap = Bubble Stream
            return;
        }
        var routed = route(held.get());
        if (routed != null) {
            routed.accept(p, "swing");
            return;
        }
        reapingArc.click(p, held.get(), now);
    }

    /** Right click / Bedrock long-press: remember it (its arm swing is not an attack) and stop the hoe from tilling. */
    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Action a = event.getAction();
        if (a == Action.LEFT_CLICK_AIR || a == Action.LEFT_CLICK_BLOCK) {
            waterClick(event.getPlayer());
            return;
        }
        if (a != Action.RIGHT_CLICK_AIR && a != Action.RIGHT_CLICK_BLOCK) return;
        var held = items.held(event.getPlayer());
        if (held.isEmpty()) return;
        if (staffOnBedrock(event.getPlayer(), held.get()) || isStaff(held.get())) {
            // Bedrock touch: a tap on a block in reach arrives as a "use" (so taps near blocks did nothing), and a
            // long-press on empty air as ONE use (input trace 2026-11-07). Each fires a burst; continuous fire while
            // held comes from the hold-to-use item (BubbleStream#holdToUse + its hold loop).
            event.setUseInteractedBlock(Event.Result.DENY);   // no doors/chests; the item use itself is allowed:
            // the staff is a hold-to-use item, and holding it fires continuously (BubbleStream#holdToUse)
            bubbleStream.input(event.getPlayer(), a == Action.RIGHT_CLICK_BLOCK ? "use-block" : "use-air");
            return;
        }
        var routed = route(held.get());
        if (routed != null) {
            event.setUseInteractedBlock(Event.Result.DENY);
            routed.accept(event.getPlayer(), "use");
            return;
        }
        if (scytheHoldOnBedrock(event.getPlayer())) {
            // Bedrock touch: a long-press on air arrives as repeated uses, and a tap on a block in reach as a use, so
            // neither swung the scythe. Treat both as attack clicks (Kyle 2026-11-07: hold out of range = keep attacking).
            // Same gate as a swing: one click per dedupe window, and a swing already mid-way queues at most one more.
            // On air the item use is allowed: the scythe is a hold-to-use item and holding it keeps attacking
            // (ScytheHold). On a block it stays denied (a netherite hoe would till dirt); holding on a block already
            // repeats attack signals.
            if (a == Action.RIGHT_CLICK_BLOCK) event.setUseItemInHand(Event.Result.DENY);
            event.setUseInteractedBlock(Event.Result.DENY);
            Player p = event.getPlayer();
            long now = System.currentTimeMillis();
            if (states.apply(p).input.acceptSwing(now, settings.dedupeMs(Platform.BEDROCK), settings.ignoreAfterUseMs)) {
                reapingArc.click(p, held.get(), now);
            }
            return;
        }
        states.apply(event.getPlayer()).input.noteUse(System.currentTimeMillis());
        event.setUseItemInHand(Event.Result.DENY);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (event.getHand() == EquipmentSlot.HAND && items.held(event.getPlayer()).isPresent()) {
            states.apply(event.getPlayer()).input.noteUse(System.currentTimeMillis());
        }
    }

    /** Only the weapon's own damage counts: the vanilla (hoe) melee hit is cancelled. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onMelee(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player p) || sweep.dealing()) return;
        EntityDamageEvent.DamageCause cause = event.getCause();
        if (cause != EntityDamageEvent.DamageCause.ENTITY_ATTACK && cause != EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK) return;
        if (items.held(p).isPresent()) event.setCancelled(true);
    }

    /**
     * The player behind a damage event, however it arrived: the direct attacker, or the "causing entity" of the damage
     * source. The second matters for Helper NPCs: they wear BetterModel models, so a click hits the model's hitbox and
     * BetterModel forwards the hurt to the NPC itself, without the player as the event's damager (Kyle 2026-11-05).
     */
    private static Player attacker(EntityDamageEvent event) {
        if (event instanceof EntityDamageByEntityEvent ed && ed.getDamager() instanceof Player p) return p;
        var source = event.getDamageSource();
        if (source.getCausingEntity() instanceof Player p) return p;
        if (source.getDirectEntity() instanceof Player p) return p;
        return null;
    }

    /** Anything the weapon filter protects (Helper NPCs, villagers, pets, players...) takes no damage from a weapon holder. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onProtectedDamage(EntityDamageEvent event) {
        if (sweep.dealing() || sweep.hittable(event.getEntity())) return;
        Player p = attacker(event);
        if (p != null && items.held(p).isPresent()) event.setCancelled(true);
    }

    /** Weapons, not tools: no breaking blocks while holding one. */
    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (items.held(event.getPlayer()).isPresent()) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamageBlock(BlockDamageEvent event) {
        var held = items.held(event.getPlayer());
        if (held.isEmpty()) return;
        event.setCancelled(true);
        if (!isStaff(held.get())) waterClick(event.getPlayer());   // underwater tap that started "mining"
        // Bedrock touch: tap + hold on a block starts mining; for the staff that is a (continuous) shot instead
        if (staffOnBedrock(event.getPlayer(), held.get())) bubbleStream.input(event.getPlayer(), "block-hit");
    }

    /** Bedrock, not sneaking (sneak stays the Pact menu's), holding a weapon that swings Reaping Arc. */
    private boolean scytheHoldOnBedrock(Player p) {
        if (!settings.bedrockScytheHoldAttacks || !platforms.isBedrock(p) || p.isSneaking()) return false;
        return items.held(p).map(h -> h.weapon().skillIds().contains(ReapingArc.DEFINITION.id())).orElse(false);
    }

    private static boolean isStaff(WeaponItems.Held held) {
        return held.weapon().skillIds().contains(BubbleStream.DEFINITION.id());
    }

    private boolean staffOnBedrock(Player p, WeaponItems.Held held) {
        return platforms.isBedrock(p) && held.weapon().skillIds().contains(BubbleStream.DEFINITION.id());
    }
}
