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

    /** A cooldown as a potion effect's icon on the player's own Bedrock screen ({@code effect} = Geyser's name); 0 = take it away. */
    public static void cooldownEffect(Player target, String effect, int ticks) {
        WeaponFxEvent.fire(Map.of("type", "effect", "target", target.getUniqueId(), "effect", effect, "ticks", ticks));
    }

    /** A hidden tip message the Bedrock pack's HUD reads (Geyser's integrated pack keeps tips off the screen). */
    public static void hudText(Player target, String text) {
        WeaponFxEvent.fire(Map.of("type", "hud", "target", target.getUniqueId(), "text", text));
    }

    /**
     * The hurt flash on {@code target} for every Bedrock client that sees them (their own screen included). Paper's
     * playHurtAnimation sends a Java-only packet that Geyser does not translate, so Pact's direct health loss needs this
     * (Kyle 2026-11-06, test 3: the scythe holder lost health without the hurt effect).
     */
    public static void hurt(Player target) {
        WeaponFxEvent.fire(Map.of("type", "hurt", "target", target.getUniqueId()));
    }

    /** A pack particle only {@code viewer} sees (if they are on Bedrock), e.g. first-person dash streaks. */
    public static void particleFor(Player viewer, Location at, String id, double range) {
        WeaponFxEvent.fire(Map.of("type", "particle", "world", at.getWorld().getUID(),
                "x", at.getX(), "y", at.getY(), "z", at.getZ(), "id", id, "range", range, "viewer", viewer.getUniqueId()));
    }

    /** A camera shake on {@code target}'s own screen (Bedrock). */
    public static void shake(Player target, double intensity, double seconds, boolean rotational) {
        WeaponFxEvent.fire(Map.of("type", "shake", "target", target.getUniqueId(), "intensity", intensity,
                "seconds", seconds, "rotational", rotational));
    }

    /**
     * A particle whose emitter gets Molang variables ({@code variable.<name>}), e.g. a chain segment's direction and
     * length so the pack fills the whole segment with streaks (Reaper's Hook, 2026-11-22).
     */
    public static void particleVars(Location at, String id, double range, Map<String, Double> vars) {
        WeaponFxEvent.fire(Map.of("type", "particle", "world", at.getWorld().getUID(),
                "x", at.getX(), "y", at.getY(), "z", at.getZ(), "id", id, "range", range, "vars", vars));
    }

    /**
     * {@link #particleVars} for every Bedrock player in range except {@code except} (Narashi's shield bubble around a
     * player: that player's own camera sits inside it, 2026-12-11). Needs HEL-WeaponsExt with the "except" field.
     */
    public static void particleVarsExcept(Location at, String id, double range, Map<String, Double> vars,
                                          java.util.UUID except) {
        if (except == null) {
            particleVars(at, id, range, vars);
            return;
        }
        WeaponFxEvent.fire(Map.of("type", "particle", "world", at.getWorld().getUID(),
                "x", at.getX(), "y", at.getY(), "z", at.getZ(), "id", id, "range", range, "vars", vars, "except", except));
    }

    public static void particle(Location at, String id, double range) {
        WeaponFxEvent.fire(Map.of("type", "particle", "world", at.getWorld().getUID(),
                "x", at.getX(), "y", at.getY(), "z", at.getZ(), "id", id, "range", range));
    }
}
