package com.houseofel.weapons;

import com.houseofel.weapons.engine.SkillSlot;
import com.houseofel.weapons.engine.WeaponSettings;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Bedrock skill buttons (Kyle 2026-11-06). The HEL-Weapons Bedrock pack draws one button per skill on the right of the
 * HUD, each selecting a reserved hotbar slot: Veil Step slot 8 ({@code skill-bar.veil-step-slot}), Reaper's Hook slot 7
 * ({@code skill-bar.reapers-hook-slot}, the button above it, 2026-11-21). With the scythe in hand that switch is
 * cancelled, so the scythe stays in her hand, and it counts as a press of that skill. Tapping the real slot does the
 * same. A skill that is switched off in its config shows a "pressed" chat line instead.
 * <p>
 * Untouched: other items, Java players, and a scythe that itself sits in the reserved slot.
 */
public final class SkillBar implements Listener {
    private static final TextColor COLOR = TextColor.color(0xC8102E);

    private final Plugin plugin;
    private final WeaponSettings settings;
    private final WeaponItems items;
    private final PlatformService platforms;
    private final String weaponId;
    private final List<Binding> bindings = new ArrayList<>();

    private static final class Binding {
        final String name;
        final int slot;
        final BooleanSupplier enabled;
        final Consumer<Player> handler;
        final Map<UUID, SkillSlot.Debounce> debounce = new HashMap<>();
        long presses;

        Binding(String name, int slot, BooleanSupplier enabled, Consumer<Player> handler) {
            this.name = name;
            this.slot = slot;
            this.enabled = enabled;
            this.handler = handler;
        }
    }

    public SkillBar(Plugin plugin, WeaponSettings settings, WeaponItems items, PlatformService platforms, String weaponId) {
        this.plugin = plugin;
        this.settings = settings;
        this.items = items;
        this.platforms = platforms;
        this.weaponId = weaponId;
    }

    /** A skill on reserved hotbar slot {@code slot} (1-9, as the player sees it). One tap = one call (debounced). */
    public void bind(String name, int slot, BooleanSupplier enabled, Consumer<Player> handler) {
        bindings.add(new Binding(name, slot, enabled, handler));
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onSlot(PlayerItemHeldEvent event) {
        if (!settings.skillBarPreview) return;
        Player p = event.getPlayer();
        boolean scythe = items.read(p.getInventory().getItem(event.getPreviousSlot()))
                .map(h -> h.weapon().id().equals(weaponId)).orElse(false);
        boolean bedrock = platforms.isBedrock(p);
        for (Binding b : bindings) {
            if (!SkillSlot.isPress(true, bedrock, scythe, event.getPreviousSlot(), event.getNewSlot(), b.slot)) continue;
            event.setCancelled(true);   // always: the scythe stays in her hand, even for a repeat report of the same tap
            long now = System.currentTimeMillis();
            Long since = b.debounce.computeIfAbsent(p.getUniqueId(), k -> new SkillSlot.Debounce())
                    .accept(now, settings.skillBarDebounceMs);
            if (since == null) {
                plugin.getLogger().info("[skill-bar] " + p.getName() + " slot " + b.slot + ": repeat within "
                        + settings.skillBarDebounceMs + " ms, same tap (switch cancelled, not counted)");
                return;
            }
            b.presses++;
            plugin.getLogger().info("[skill-bar] " + p.getName() + " " + b.name + " press #" + b.presses + " (slot "
                    + b.slot + ", " + (since < 0 ? "first press" : since + " ms since the last") + ")");
            if (b.enabled.getAsBoolean()) b.handler.accept(p);
            else p.sendMessage(Component.text(b.name + " button pressed (#" + b.presses + ")", COLOR));
            return;
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        for (Binding b : bindings) b.debounce.remove(event.getPlayer().getUniqueId());
    }
}
