package com.houseofel.weapons.fx;

import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.Map;

/** Bedrock-only animations and pack particles, drawn by HEL-WeaponsExt (see {@link WeaponFxEvent}). */
public final class BedrockFx {
    public static final String RUNTIME_CONTROLLER = "__runtime_controller";

    private BedrockFx() {
    }

    /** Kyle's third-person clip animation.hel_weapons.tp.&lt;clip&gt; on {@code target}, for every Bedrock viewer. */
    public static void tpClip(Player target, String clip) {
        boolean off = clip.equals("off");
        // stop "0": the once-clips hold their last frame until the next clip replaces them
        WeaponFxEvent.fire(Map.of("type", "animate", "target", target.getUniqueId(),
                "animation", "animation.hel_weapons.tp." + clip, "controller", RUNTIME_CONTROLLER,
                "stop", off ? "query.any_animation_finished" : "0", "blend", 0.15f));
    }

    /** A hidden tip message the Bedrock pack's HUD reads (Geyser's integrated pack keeps tips off the screen). */
    public static void hudText(Player target, String text) {
        WeaponFxEvent.fire(Map.of("type", "hud", "target", target.getUniqueId(), "text", text));
    }

    public static void particle(Location at, String id, double range) {
        WeaponFxEvent.fire(Map.of("type", "particle", "world", at.getWorld().getUID(),
                "x", at.getX(), "y", at.getY(), "z", at.getZ(), "id", id, "range", range));
    }
}
