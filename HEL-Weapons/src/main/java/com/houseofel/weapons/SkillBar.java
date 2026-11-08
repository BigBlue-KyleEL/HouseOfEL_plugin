package com.houseofel.weapons;

import com.houseofel.weapons.engine.PlayerWeaponState;
import com.houseofel.weapons.engine.SkillSlot;
import com.houseofel.weapons.engine.WeaponSettings;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.plugin.Plugin;

import java.util.function.Function;

/**
 * Bedrock skill buttons, PREVIEW (Kyle 2026-11-06). The HEL-Weapons Bedrock pack draws a Veil Step button above the jump
 * button that selects reserved hotbar slot {@code skill-bar.veil-step-slot} (8). With the scythe in hand that switch is
 * cancelled, so the scythe stays in her hand, and it counts as a press. Tapping the real slot does the same. For now a
 * press only logs and shows a message: no dash, cooldown, invulnerability or effects yet.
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
    private final Function<Player, PlayerWeaponState> states;
    private long presses;
    /** What a counted press does (Veil Step); null = the preview's chat line. */
    private java.util.function.Consumer<Player> onPress;

    public void onPress(java.util.function.Consumer<Player> handler) {
        this.onPress = handler;
    }

    public SkillBar(Plugin plugin, WeaponSettings settings, WeaponItems items, PlatformService platforms, String weaponId,
                    Function<Player, PlayerWeaponState> states) {
        this.plugin = plugin;
        this.settings = settings;
        this.items = items;
        this.platforms = platforms;
        this.weaponId = weaponId;
        this.states = states;
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onSlot(PlayerItemHeldEvent event) {
        if (!settings.skillBarPreview) return;
        Player p = event.getPlayer();
        boolean scythe = items.read(p.getInventory().getItem(event.getPreviousSlot()))
                .map(h -> h.weapon().id().equals(weaponId)).orElse(false);
        if (!SkillSlot.isPress(true, platforms.isBedrock(p), scythe, event.getPreviousSlot(), event.getNewSlot(),
                settings.skillBarVeilStepSlot)) return;
        event.setCancelled(true);   // always: the scythe stays in her hand, even for a repeat report of the same tap
        long now = System.currentTimeMillis();
        Long since = states.apply(p).skillPress.accept(now, settings.skillBarDebounceMs);
        if (since == null) {
            plugin.getLogger().info("[skill-bar] " + p.getName() + " slot " + settings.skillBarVeilStepSlot
                    + ": repeat within " + settings.skillBarDebounceMs + " ms, same tap (switch cancelled, not counted)");
            return;
        }
        presses++;
        plugin.getLogger().info("[skill-bar] " + p.getName() + " Veil Step press #" + presses + " (slot "
                + settings.skillBarVeilStepSlot + ", " + (since < 0 ? "first press" : since + " ms since the last") + ")");
        if (onPress != null && settings.veilStepEnabled) onPress.accept(p);
        else p.sendMessage(Component.text(settings.skillBarVeilStepMessage + " (#" + presses + ")", COLOR));
    }
}
