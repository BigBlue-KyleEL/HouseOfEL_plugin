package com.houseofel.weapons;

import com.houseofel.weapons.engine.SkillSlot;
import com.houseofel.weapons.engine.WeaponSettings;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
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
 * ({@code skill-bar.reapers-hook-slot}, the button above it, 2026-11-21), Cleaving Crescent slot 9
 * ({@code skill-bar.cleaving-crescent-slot}, 2026-12-09). With the scythe in hand that switch is
 * cancelled, so the scythe stays in her hand, and it counts as a press of that skill. Tapping the real slot does the
 * same. A skill that is switched off in its config shows a "pressed" chat line instead.
 * <p>
 * Untouched: other items and Java players.
 * <p>
 * The scythe is kept OUT of the reserved slots (Kyle 2026-11-21: the hook button did nothing): a button that selects the
 * slot she is already on sends nothing, so with the scythe in slot 7 Reaper's Hook could never fire. When a Bedrock
 * player holds the scythe in a reserved slot, it is moved to an empty slot (else swapped with slot 9) and selected.
 * The pack also covers the real hotbar slots 7 and 8 while the scythe is held, so only the drawn buttons trigger skills.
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
        Bukkit.getScheduler().runTaskTimer(plugin, this::keepOutOfReserved, 20L, 10L);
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

    /** Bukkit slot indices (0-8) the skills use. */
    private java.util.Set<Integer> reserved() {
        java.util.Set<Integer> out = new java.util.HashSet<>();
        for (Binding b : bindings) {
            int i = SkillSlot.toIndex(b.slot);
            if (i >= 0) out.add(i);
        }
        return out;
    }

    private boolean isScythe(ItemStack stack) {
        return items.read(stack).map(h -> h.weapon().id().equals(weaponId)).orElse(false);
    }

    private void keepOutOfReserved() {
        if (!settings.skillBarPreview || bindings.isEmpty()) return;
        java.util.Set<Integer> reserved = reserved();
        for (Player p : Bukkit.getOnlinePlayers()) {
            PlayerInventory inv = p.getInventory();
            int held = inv.getHeldItemSlot();
            if (!reserved.contains(held) || !platforms.isBedrock(p) || !isScythe(inv.getItem(held))) continue;
            boolean[] empty = new boolean[9];
            for (int i = 0; i < 9; i++) {
                ItemStack it = inv.getItem(i);
                empty[i] = it == null || it.getType().isAir();
            }
            // first empty slot outside 7-9; with slots 1-6 all full, a swap with slot 6 (its item goes into the
            // reserved slot), so nothing is dropped or lost (SkillSlot.relocateTarget)
            int target = SkillSlot.relocateTarget(empty, reserved);
            if (target < 0) continue;
            ItemStack scythe = inv.getItem(held), other = inv.getItem(target);
            inv.setItem(target, scythe);
            inv.setItem(held, other);
            inv.setHeldItemSlot(target);
            plugin.getLogger().info("[skill-bar] " + p.getName() + ": scythe moved from slot " + (held + 1) + " to slot "
                    + (target + 1) + (empty[target] ? "" : ", swapped with its item") + " (slots 7-9 are the skill buttons')");
            p.sendMessage(Component.text("Slots 7, 8 and 9 belong to the skill buttons, so your scythe moved to slot "
                    + (target + 1) + ".", COLOR));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        for (Binding b : bindings) b.debounce.remove(event.getPlayer().getUniqueId());
    }
}
