package com.houseofel.weapons;

import com.houseofel.weapons.engine.EclipseRules;
import com.houseofel.weapons.engine.PlayerWeaponState;
import com.houseofel.weapons.engine.WeaponForm;
import com.houseofel.weapons.engine.WeaponSettings;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.Optional;
import java.util.function.Function;

/**
 * Switches the held weapon between forms and plays the approved transform: used by the test command, by the automatic
 * Eclipse Form at full Umbra, and by the drain running out (Kyle 2026-11-05: "Auto at 100").
 */
public final class FormService {
    private final Plugin plugin;
    private final WeaponItems items;
    private final EclipseTransform transform;
    private final WeaponSettings settings;
    private final Function<Player, PlayerWeaponState> states;

    public FormService(Plugin plugin, WeaponItems items, EclipseTransform transform, WeaponSettings settings,
                       Function<Player, PlayerWeaponState> states) {
        this.plugin = plugin;
        this.items = items;
        this.transform = transform;
        this.settings = settings;
        this.states = states;
    }

    private final java.util.List<java.util.function.Consumer<Player>> onExitEclipse = new java.util.ArrayList<>();

    /** Called whenever a held weapon leaves Eclipse Form (Umbra ran out, or the test command). */
    public void onExitEclipse(java.util.function.Consumer<Player> listener) {
        onExitEclipse.add(listener);
    }

    /** @return false when the player holds no weapon, it has no such form, or it is already in it. */
    public boolean switchHeld(Player p, String formId, String why) {
        var held = items.held(p);
        if (held.isEmpty() || held.get().isForm(formId)) return false;
        Optional<WeaponForm> form = held.get().weapon().form(formId);
        if (form.isEmpty()) return false;
        ItemStack stack = p.getInventory().getItemInMainHand();
        items.setForm(stack, form.get());
        p.getInventory().setItemInMainHand(stack);
        if (formId.equals("eclipse")) transform.toEclipse(p);
        else {
            transform.toNormal(p);
            onExitEclipse.forEach(l -> l.accept(p));   // Exhale (Claude Duet 2026-12-11)
        }
        plugin.getLogger().info("[eclipse] " + p.getName() + " -> " + formId + " (" + why + "), Umbra "
                + states.apply(p).umbra.shown());
        return true;
    }

    /** Call after the holder's Umbra changed: enters Eclipse at full Umbra, leaves it when empty. */
    public void afterUmbraChange(Player p) {
        var held = items.held(p);
        if (held.isEmpty()) return;
        boolean eclipse = held.get().isForm("eclipse");
        switch (EclipseRules.afterUmbraChange(states.apply(p).umbra.value(), settings.umbraMax, eclipse, settings.eclipseAuto)) {
            case ENTER_ECLIPSE -> switchHeld(p, "eclipse", "Umbra full");
            case EXIT_ECLIPSE -> switchHeld(p, "normal", "Umbra ran out");
            case NONE -> { }
        }
    }

    /** Once a second for every holder: Eclipse Form drains Umbra. */
    public void drain(Player p) {
        var held = items.held(p);
        if (held.isEmpty() || !held.get().isForm("eclipse") || settings.eclipseDrainPerSecond <= 0) return;
        states.apply(p).umbra.gain(-settings.eclipseDrainPerSecond, settings.umbraMax);
        afterUmbraChange(p);
    }
}
