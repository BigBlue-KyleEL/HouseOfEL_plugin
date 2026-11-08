package com.houseofel.weapons;

import com.houseofel.weapons.engine.WeaponSettings;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.plugin.Plugin;

/**
 * No block breaking while a Bedrock player holds the scythe (Kyle 2026-11-07) or Narashi's staff (same day). On touch, tap + hold on a block mines it
 * while the arm keeps swinging; the swinging (attacks) is fine, the mining isn't.
 * <p>
 * How: a transient {@code block_break_speed} x0 modifier on the player while the scythe is in the main hand. Geyser works
 * out Bedrock mining progress from that attribute, so the block never cracks through. A cancelled
 * {@link BlockBreakEvent} backs it up (creative breaks instantly and ignores the speed). Attacks are untouched.
 * Java players are unaffected. Kept in sync on slot change, hand swap and join, and by a light check every
 * {@link #SYNC_TICKS} ticks for anything else that changes the main hand (picking up, inventory moves, death).
 */
public final class ScytheNoMining implements Listener {
    private static final long SYNC_TICKS = 5;

    private final Plugin plugin;
    private final WeaponSettings settings;
    private final WeaponItems items;
    private final PlatformService platforms;
    private final java.util.Set<String> weaponIds;
    private final NamespacedKey key;

    public ScytheNoMining(Plugin plugin, WeaponSettings settings, WeaponItems items, PlatformService platforms,
                          java.util.Set<String> weaponIds) {
        this.plugin = plugin;
        this.settings = settings;
        this.items = items;
        this.platforms = platforms;
        this.weaponIds = java.util.Set.copyOf(weaponIds);
        this.key = new NamespacedKey(plugin, "scythe_no_mining");
        Bukkit.getScheduler().runTaskTimer(plugin, () -> Bukkit.getOnlinePlayers().forEach(this::sync), SYNC_TICKS, SYNC_TICKS);
    }

    private boolean applies(Player p) {
        return settings.bedrockScytheNoMining && platforms.isBedrock(p)
                && items.read(p.getInventory().getItemInMainHand()).map(h -> weaponIds.contains(h.weapon().id())).orElse(false);
    }

    /** Adds or removes the x0 break-speed modifier to match what the player holds now. */
    void sync(Player p) {
        AttributeInstance speed = p.getAttribute(Attribute.BLOCK_BREAK_SPEED);
        if (speed == null) return;
        boolean has = speed.getModifier(key) != null;
        boolean want = applies(p);
        if (want && !has) {
            speed.addTransientModifier(new AttributeModifier(key, -1, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        } else if (!want && has) {
            speed.removeModifier(key);
        }
    }

    /** Removes the modifier from everyone (plugin disable). */
    public void clearAll() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            AttributeInstance speed = p.getAttribute(Attribute.BLOCK_BREAK_SPEED);
            if (speed != null && speed.getModifier(key) != null) speed.removeModifier(key);
        }
    }

    private void syncNextTick(Player p) {
        Bukkit.getScheduler().runTask(plugin, () -> { if (p.isOnline()) sync(p); });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onHeld(PlayerItemHeldEvent event) { syncNextTick(event.getPlayer()); }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onSwap(PlayerSwapHandItemsEvent event) { syncNextTick(event.getPlayer()); }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) { syncNextTick(event.getPlayer()); }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        AttributeInstance speed = event.getPlayer().getAttribute(Attribute.BLOCK_BREAK_SPEED);
        if (speed != null && speed.getModifier(key) != null) speed.removeModifier(key);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (applies(event.getPlayer())) event.setCancelled(true);
    }
}
