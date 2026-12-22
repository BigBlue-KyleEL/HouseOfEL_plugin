package com.houseofel.weapons.fx;

import org.bukkit.Bukkit;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

import java.util.Map;
import java.util.function.Supplier;

/**
 * The whole contract between HEL-Weapons and the HEL-WeaponsExt Geyser extension (Bedrock-only drawing).
 * <p>
 * The two jars share no code: the extension looks this class up by name, listens to it, and reads it only through
 * {@link Supplier#get()} as a map of plain JDK values. Fired synchronously on the main thread, so a Bedrock effect
 * goes out in the same tick as the swing logic decides it.
 * <ul>
 *   <li>{@code type=carrier}: uuid (UUID), entity (String, Bedrock custom entity id) - the hidden text_display with
 *       this UUID must be drawn as that entity for Bedrock viewers. Fired BEFORE the carrier is shown to anyone.</li>
 *   <li>{@code type=carrier_end}: uuid</li>
 *   <li>{@code type=animate}: target (UUID), animation, controller, stop (String), blend (Float)</li>
 *   <li>{@code type=particle}: world (UUID), x, y, z (Double), id (String), range (Double)</li>
 *   <li>{@code type=hud}: target (UUID), text (String) - a hidden tip message to that Bedrock player (HUD data)</li>
 *   <li>{@code type=unsneak}: target (UUID), lock (boolean) - takes that player out of crouching; lock: crouching and leaving a seat stay off until sent again without it (25 s at most)</li>
 *   <li>{@code type=hurt}: target (UUID) - the hurt flash on that player for every Bedrock client</li>
 * </ul>
 */
public final class WeaponFxEvent extends Event implements Supplier<Map<String, Object>> {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Map<String, Object> data;

    private WeaponFxEvent(Map<String, Object> data) {
        this.data = Map.copyOf(data);
    }

    @Override
    public Map<String, Object> get() {
        return data;
    }

    /** True when the Geyser extension is listening (no point preparing Bedrock effects otherwise). */
    public static boolean listened() {
        return HANDLERS.getRegisteredListeners().length > 0;
    }

    public static void fire(Map<String, Object> data) {
        if (listened()) Bukkit.getPluginManager().callEvent(new WeaponFxEvent(data));
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
