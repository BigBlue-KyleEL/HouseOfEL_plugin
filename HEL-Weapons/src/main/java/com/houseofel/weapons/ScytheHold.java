package com.houseofel.weapons;

import com.houseofel.weapons.engine.Platform;
import com.houseofel.weapons.engine.PlayerWeaponState;
import com.houseofel.weapons.engine.WeaponSettings;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Consumable;
import io.papermc.paper.datacomponent.item.UseEffects;
import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.Optional;
import java.util.function.Function;

/**
 * Hold on empty air = keep attacking, for the scythe on Bedrock touch (Kyle 2026-11-08). Same mechanism as Narashi's
 * staff ({@link BubbleStream}): a Bedrock touch client sends ONE "use" for a finger held on empty sky and then nothing
 * (input trace 2026-11-07), but for a hold-to-use item it reports both the press and the release, so the server sees the
 * hand raised for as long as the finger is down. While it is, this feeds attack clicks through the normal swing gate,
 * so Reaping Arc keeps comboing at its usual pace.
 * <p>
 * The item: a never-finishing consumable (1 hour use, silent, no pose, no particles; the consume event is cancelled),
 * full walk speed and sprinting while held. Geyser builds the Bedrock side from the same components in the scythe's
 * custom-item mapping ({@code tools/weapons/port_spike_packs.py geyser_mapping}); {@link #HOLD_SECONDS} must match it.
 * <p>
 * Bedrock only for the hold loop: a Java player's attack is a left click that Better Combat animates on their own
 * screen, so a server-made attack from holding right click would land without their own swing. Sneaking skips it (sneak
 * + tap is the Pact menu). Old scythes pick up the components the next time they're held.
 */
public final class ScytheHold implements Listener {
    /** Must match consume_seconds in the scythe's Geyser mapping. */
    static final float HOLD_SECONDS = 3600f;

    private final WeaponSettings settings;
    private final WeaponItems items;
    private final PlatformService platforms;
    private final ReapingArc reapingArc;
    private final Function<Player, PlayerWeaponState> states;
    private final String weaponId;
    private long ticks;

    public ScytheHold(Plugin plugin, WeaponSettings settings, WeaponItems items, PlatformService platforms,
                      ReapingArc reapingArc, Function<Player, PlayerWeaponState> states, String weaponId) {
        this.settings = settings;
        this.items = items;
        this.platforms = platforms;
        this.reapingArc = reapingArc;
        this.states = states;
        this.weaponId = weaponId;
        items.customize(weaponId, ScytheHold::holdToUse);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    static void holdToUse(ItemStack stack) {
        stack.setData(DataComponentTypes.CONSUMABLE, Consumable.consumable()
                .consumeSeconds(HOLD_SECONDS)
                .animation(ItemUseAnimation.NONE)
                .sound(Key.key("minecraft", "intentionally_empty"))
                .hasConsumeParticles(false).build());
        // full speed while holding (using an item normally slows you to about 20% walk speed); sprinting allowed
        stack.setData(DataComponentTypes.USE_EFFECTS, UseEffects.useEffects().canSprint(true).speedMultiplier(1.0f).build());
        stack.setData(DataComponentTypes.MAX_STACK_SIZE, 1);
    }

    private Optional<WeaponItems.Held> scythe(Player p) {
        return items.held(p).filter(h -> h.weapon().id().equals(weaponId));
    }

    private void tick() {
        ticks++;
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (ticks % 20 == 0) scythe(p).ifPresent(h -> {
                // an older scythe. Check CONSUMABLE, not USE_EFFECTS: every item has a default USE_EFFECTS, so that
                // check never fired and old scythes stayed plain (diagnosed 2026-11-08)
                if (!h.stack().hasData(DataComponentTypes.CONSUMABLE)) items.refresh(h);
            });
            if (!settings.bedrockScytheHoldAttacks || !p.isHandRaised() || p.isSneaking() || !platforms.isBedrock(p)) continue;
            Optional<WeaponItems.Held> held = scythe(p);
            if (held.isEmpty()) continue;
            if (states.apply(p).input.acceptSwing(now, settings.dedupeMs(Platform.BEDROCK), settings.ignoreAfterUseMs)) {
                reapingArc.click(p, held.get(), now);
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        if (items.read(event.getItem()).map(h -> h.weapon().id().equals(weaponId)).orElse(false)) event.setCancelled(true);
    }
}
