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

    public CombatListener(WeaponItems items, PlatformService platforms, WeaponSettings settings, Sweep sweep,
                          ReapingArc reapingArc, Function<Player, PlayerWeaponState> states) {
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
        var held = items.held(p);
        if (held.isEmpty()) return;
        long now = System.currentTimeMillis();
        Platform pf = platforms.of(p);
        if (!states.apply(p).input.acceptSwing(now, settings.dedupeMs(pf), settings.ignoreAfterUseMs)) {
            org.bukkit.Bukkit.getPluginManager().getPlugin("HEL-Weapons").getLogger()
                    .info("[swing-debug] " + p.getName() + " click IGNORED (double report or right-click swing)");
            return;
        }
        reapingArc.click(p, held.get(), now);
    }

    /** Right click / Bedrock long-press: remember it (its arm swing is not an attack) and stop the hoe from tilling. */
    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Action a = event.getAction();
        if (a != Action.RIGHT_CLICK_AIR && a != Action.RIGHT_CLICK_BLOCK) return;
        if (items.held(event.getPlayer()).isEmpty()) return;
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

    /**
     * Diagnostic (2026-11-05, Kyle: Helper NPCs get damaged when the cursor is on them): logs the FINAL outcome of every
     * damage event a weapon holder causes, plus any damage at all to a protected NPC, so the log shows what got through.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDamageOutcome(EntityDamageEvent event) {
        Player p = attacker(event);
        boolean weapon = p != null && items.held(p).isPresent();
        var kind = sweep.classify(event.getEntity());
        if (!weapon && kind != com.houseofel.weapons.engine.TargetKind.NPC) return;
        if (!weapon && event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;   // NPC fall damage etc.
        var source = event.getDamageSource();
        org.bukkit.Bukkit.getPluginManager().getPlugin("HEL-Weapons").getLogger().info("[hit-debug] "
                + (p == null ? "?" : p.getName()) + " -> " + event.getEntityType() + " (" + kind + ") cause=" + event.getCause()
                + " via=" + (source.getDirectEntity() == null ? "-" : source.getDirectEntity().getType())
                + " dmg=" + String.format("%.1f", event.getFinalDamage())
                + (sweep.dealing() ? " [weapon]" : " [vanilla]") + (event.isCancelled() ? " CANCELLED" : " APPLIED"));
    }

    /** Weapons, not tools: no breaking blocks while holding one. */
    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (items.held(event.getPlayer()).isPresent()) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamageBlock(BlockDamageEvent event) {
        if (items.held(event.getPlayer()).isPresent()) event.setCancelled(true);
    }
}
