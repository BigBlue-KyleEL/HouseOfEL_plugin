package com.houseofel.core.flymining;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.function.Predicate;
import java.util.logging.Logger;

/**
 * Bedrock survival-fly block breaking (live 2026-12-05): gives Bedrock players flying in survival/adventure a
 * transient x5 {@code block_break_speed} modifier, so the server's (and Geyser's) airborne /5 no longer makes their
 * breaks pop back. See {@link FlyMiningPolicy} for the verified mechanism. Java players never get it.
 *
 * <p>Kept in step on fly toggle, gamemode change, join, quit and world change, plus a light recheck every 10 ticks of
 * online Bedrock players (catches /fly from other plugins that skip the toggle event). The modifier is transient (not
 * saved with the player) and is removed on quit and on disable.
 */
public final class BedrockFlyMiningService implements Listener {

    public static final NamespacedKey KEY = new NamespacedKey("houseofel", "bedrock_fly_mining");
    private static final long RECHECK_TICKS = 10L;

    private final Plugin plugin;
    private final Logger logger;
    private final Predicate<Player> isBedrock;
    private boolean enabled;
    private double amount;
    private BukkitTask recheck;

    public BedrockFlyMiningService(Plugin plugin, Logger logger, Predicate<Player> isBedrock) {
        this.plugin = plugin;
        this.logger = logger;
        this.isBedrock = isBedrock;
    }

    public void load(ConfigurationSection section) {
        enabled = section == null || section.getBoolean("enabled", true);
        double multiplier = section == null ? FlyMiningPolicy.DEFAULT_MULTIPLIER
                : section.getDouble("multiplier", FlyMiningPolicy.DEFAULT_MULTIPLIER);
        amount = FlyMiningPolicy.amountFor(multiplier);
        logger.info("Bedrock fly-mining: " + (enabled
                ? "on (Bedrock players flying in survival/adventure break blocks x" + (amount + 1.0)
                        + ", cancelling the airborne /5 that Bedrock doesn't apply)"
                : "off") + ".");
    }

    public void start() {
        if (recheck != null) recheck.cancel();
        recheck = Bukkit.getScheduler().runTaskTimer(plugin, this::recheckOnline, RECHECK_TICKS, RECHECK_TICKS);
        recheckOnline();
    }

    /** On disable: never leave the modifier on anyone. */
    public void clearAll() {
        if (recheck != null) {
            recheck.cancel();
            recheck = null;
        }
        for (Player player : Bukkit.getOnlinePlayers()) apply(player, false);
    }

    private void recheckOnline() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (isBedrock.test(player)) update(player, player.getGameMode(), player.isFlying());
            // A Java player can only hold it if something went wrong; strip it on the same pass.
            else if (hasModifier(player)) apply(player, false);
        }
    }

    private void update(Player player, GameMode mode, boolean flying) {
        apply(player, FlyMiningPolicy.wants(enabled, isBedrock.test(player), mode, flying));
    }

    private void apply(Player player, boolean want) {
        AttributeInstance attribute = player.getAttribute(Attribute.BLOCK_BREAK_SPEED);
        if (attribute == null) return;
        FlyMiningPolicy.reconcile(new FlyMiningPolicy.Target() {
            @Override
            public Double currentAmount() {
                AttributeModifier modifier = attribute.getModifier(KEY);
                return modifier == null ? null : modifier.getAmount();
            }

            @Override
            public void add(double value) {
                attribute.addTransientModifier(
                        new AttributeModifier(KEY, value, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
            }

            @Override
            public void remove() {
                attribute.removeModifier(KEY);
            }
        }, want, amount);
    }

    private static boolean hasModifier(Player player) {
        AttributeInstance attribute = player.getAttribute(Attribute.BLOCK_BREAK_SPEED);
        return attribute != null && attribute.getModifier(KEY) != null;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onToggleFlight(PlayerToggleFlightEvent event) {
        // Fires before the change: the event's value is the new state.
        Player player = event.getPlayer();
        update(player, player.getGameMode(), event.isFlying());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGameModeChange(PlayerGameModeChangeEvent event) {
        Player player = event.getPlayer();
        update(player, event.getNewGameMode(), player.isFlying());
        // The switch itself can turn flight off (creative -> survival); settle once it has happened.
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) update(player, player.getGameMode(), player.isFlying());
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        update(player, player.getGameMode(), player.isFlying());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        apply(event.getPlayer(), false);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        Player player = event.getPlayer();
        update(player, player.getGameMode(), player.isFlying());
    }
}
