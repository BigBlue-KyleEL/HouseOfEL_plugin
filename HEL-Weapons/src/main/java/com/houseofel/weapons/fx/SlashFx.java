package com.houseofel.weapons.fx;

import com.houseofel.weapons.PlatformService;
import com.houseofel.weapons.engine.Platform;
import com.houseofel.weapons.engine.WeaponSettings;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

/**
 * The approved blood-style slash ribbon + blade smear (spike 2026-10-30, "single" style), drawn per viewer platform.
 * <ul>
 *   <li>Java viewers: an item_display holding the ribbon model (Java pack, hel_weapons:fx/...), turned in from the right
 *       over 2 ticks, one texture stage per tick, removed after the last stage. Hidden from everyone else.</li>
 *   <li>Bedrock viewers: a hidden text_display carrier that HEL-WeaponsExt swaps for the pack's custom entity
 *       hel_weapons:slash_N[e] / smear_N[e]; the client plays the sweep and stages itself.</li>
 * </ul>
 * Pose 1 = forehand (right -> left), 2 = backhand (left -> right), 3 = the wide slash (Eclipse transform release).
 */
public final class SlashFx {
    public enum Kind { SLASH, SMEAR }

    private static final String[] SLASH_STAGES = {"r1", "r2", "full", "d1", "d2", "d3"};
    private static final String[] SMEAR_STAGES = {"s1", "s2", "s3"};
    private static final float SLASH_TURN_IN = 30, SMEAR_TURN_IN = 55;
    /** {roll, lean, height, ribbon scale, smear scale} for pose 1n,1e,2n,2e,3n,3e (spike tools/add_slash_fx.py). */
    private static final float[][] POSE = {
            {18.0f, 6.0f, 1.25f, 2.08f, 1.52f},
            {18.0f, 6.0f, 1.438f, 3.52f, 2.32f},
            {198.0f, 6.0f, 1.35f, 2.288f, 1.672f},
            {198.0f, 6.0f, 1.552f, 3.872f, 2.552f},
            {-4.0f, 8.0f, 1.15f, 2.496f, 1.824f},
            {-4.0f, 8.0f, 1.322f, 4.224f, 2.784f}};

    private final Plugin plugin;
    private final PlatformService platforms;
    private final WeaponSettings settings;

    public SlashFx(Plugin plugin, PlatformService platforms, WeaponSettings settings) {
        this.plugin = plugin;
        this.platforms = platforms;
        this.settings = settings;
    }

    static String[] stages(Kind kind) {
        return kind == Kind.SLASH ? SLASH_STAGES : SMEAR_STAGES;
    }

    /** Ticks a full slash (smear, then ribbon a tick later) stays on screen. */
    public long lifetimeTicks() {
        return settings.ribbonAfterSmearTicks + SLASH_STAGES.length + 1;
    }

    /** Smear now, ribbon {@code ribbonAfterSmearTicks} later, for one viewer platform. */
    public void fire(Player p, int pose, boolean eclipse, Platform viewers, float yawOffset) {
        draw(p, pose, eclipse, Kind.SMEAR, viewers, yawOffset);
        later(settings.ribbonAfterSmearTicks, () -> draw(p, pose, eclipse, Kind.SLASH, viewers, yawOffset));
    }

    private void draw(Player p, int pose, boolean eclipse, Kind kind, Platform viewers, float yawOffset) {
        try {   // a broken effect must never take the swing (damage, animation) down with it
            if (!p.isOnline()) return;
            if (viewers == Platform.JAVA) javaSlash(p, pose, eclipse, kind, yawOffset);
            else bedrockSlash(p, pose, eclipse, kind, yawOffset);
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "[fx] " + viewers + " " + kind + " failed", e);
        }
    }

    private void later(long ticks, Runnable r) {
        if (ticks <= 0) r.run();
        else Bukkit.getScheduler().runTaskLater(plugin, r, ticks);
    }

    private static Location origin(Player p, float yawOffset) {
        Location l = p.getLocation();
        l.setPitch(0);
        l.setYaw(l.getYaw() + yawOffset);
        return l;
    }

    private List<Player> viewers(Location at, boolean bedrock) {
        List<Player> out = new ArrayList<>();
        double r2 = settings.viewRange * settings.viewRange;
        for (Player v : at.getWorld().getPlayers()) {
            if (platforms.isBedrock(v) == bedrock && v.getLocation().distanceSquared(at) <= r2) out.add(v);
        }
        return out;
    }

    // ------------------------------------------------------------------ Bedrock

    public static String bedrockEntity(int pose, boolean eclipse, Kind kind) {
        return "hel_weapons:" + (kind == Kind.SLASH ? "slash_" : "smear_") + pose + (eclipse ? "e" : "");
    }

    private void bedrockSlash(Player p, int pose, boolean eclipse, Kind kind, float yawOffset) {
        if (!WeaponFxEvent.listened()) return;
        Location at = origin(p, yawOffset);
        List<Player> viewers = viewers(at, true);
        if (viewers.isEmpty()) return;
        String entity = bedrockEntity(pose, eclipse, kind);
        TextDisplay carrier = at.getWorld().spawn(at, TextDisplay.class, e -> {
            e.setPersistent(false);
            e.setVisibleByDefault(false);   // Java viewers never get it
            e.setText("");
            e.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            e.addScoreboardTag("hel_weapons_carrier");
            // before the entity exists for anyone: the extension must know what it is when its spawn packet goes out
            WeaponFxEvent.fire(Map.of("type", "carrier", "uuid", e.getUniqueId(), "entity", entity));
        });
        for (Player v : viewers) v.showEntity(plugin, carrier);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            carrier.remove();
            WeaponFxEvent.fire(Map.of("type", "carrier_end", "uuid", carrier.getUniqueId()));
        }, stages(kind).length);   // the client draws one stage per tick
    }

    // ------------------------------------------------------------------ Java

    public static String javaModel(int pose, boolean eclipse, Kind kind, int stage) {
        String shape = pose == 3 ? "wide" : "arc";
        return "hel_weapons:fx/" + (kind == Kind.SLASH ? "slash_" : "smear_") + shape + "_" + (eclipse ? "e" : "n")
                + "_" + stages(kind)[stage];
    }

    private static ItemStack item(int pose, boolean eclipse, Kind kind, int stage) {
        ItemStack stack = new ItemStack(org.bukkit.Material.PAPER);
        ItemMeta meta = stack.getItemMeta();
        meta.setItemModel(NamespacedKey.fromString(javaModel(pose, eclipse, kind, stage)));
        stack.setItemMeta(meta);
        return stack;
    }

    private Transformation transform(int pose, boolean eclipse, Kind kind, float sweepDeg) {
        float[] s = POSE[(pose - 1) * 2 + (eclipse ? 1 : 0)];
        float scale = (kind == Kind.SMEAR ? s[4] : s[3]) * (float) settings.javaArcReach;
        // display-local frame: +Z forward, +X the player's LEFT. Sweep (rotateY -) turns it towards the player's right,
        // lean (rotateX +) tips its top away, roll (rotateZ +) turns it counter-clockwise as the player sees it.
        Quaternionf rot = new Quaternionf().rotateZ((float) Math.toRadians(s[0]))
                .rotateX((float) Math.toRadians(s[1])).rotateY((float) Math.toRadians(-sweepDeg));
        return new Transformation(new Vector3f(0, s[2], 0), rot, new Vector3f(scale, scale, scale), new Quaternionf());
    }

    private void javaSlash(Player p, int pose, boolean eclipse, Kind kind, float yawOffset) {
        Location at = origin(p, yawOffset);
        List<Player> viewers = viewers(at, false);
        if (viewers.isEmpty()) return;
        float turnIn = kind == Kind.SLASH ? SLASH_TURN_IN : SMEAR_TURN_IN;
        ItemDisplay d = at.getWorld().spawn(at, ItemDisplay.class, e -> {
            e.setPersistent(false);
            e.setVisibleByDefault(false);   // Bedrock viewers never get it (Geyser would drop it anyway)
            e.setItemStack(item(pose, eclipse, kind, 0));
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            e.setBrightness(new Display.Brightness(15, 15));
            e.setShadowRadius(0);
            e.setTransformation(transform(pose, eclipse, kind, turnIn));   // starts turned to the right
        });
        for (Player v : viewers) v.showEntity(plugin, d);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {   // follows the swing into place, client-interpolated
            if (d.isValid()) {
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(2);
                d.setTransformation(transform(pose, eclipse, kind, 0));
            }
        }, 1);
        String[] stages = stages(kind);
        for (int k = 1; k < stages.length; k++) {
            int stage = k;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (d.isValid()) d.setItemStack(item(pose, eclipse, kind, stage));
            }, k);
        }
        Bukkit.getScheduler().runTaskLater(plugin, d::remove, stages.length);
    }
}
