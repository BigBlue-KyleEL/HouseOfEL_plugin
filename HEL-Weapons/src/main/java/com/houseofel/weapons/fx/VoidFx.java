package com.houseofel.weapons.fx;

import com.houseofel.weapons.PlatformService;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

/**
 * miriyoku round 2 (Kyle 2026-12-13 test notes): Veil Step and Twin Rifts in the standard style, as 3D pack art
 * (tools/weapons/make_void_fx.py) instead of particles only.
 * Void bolts (Veil Step): zigzag crimson lightning along the dash, at random spots around her, crumbling full, d1, d2, d3.
 * Bedrock: hidden text_display carriers HEL-WeaponsExt swaps for hel_weapons:void_bolt_*. Java: item_displays with
 * hel_weapons:fx/void_bolt_*. Never throws into the skill code. (Twin Rifts' tear moved to {@link ScytheFx}.)
 */
public final class VoidFx {
    private static final String[] STAGES = {"full", "d1", "d2", "d3"};
    /** Ticks each crumble stage shows. */
    private static final int STAGE_TICKS = 2;   // V2 (2026-12-24): half as many bolts, half as long; the shadow copies carry the dash now

    private final Plugin plugin;
    private final PlatformService platforms;
    private final double viewRange;

    public VoidFx(Plugin plugin, PlatformService platforms, double viewRange) {
        this.plugin = plugin;
        this.platforms = platforms;
        this.viewRange = viewRange;
    }

    /** Yaw (Minecraft degrees) that faces along {@code dir}. */
    public static float yaw(Vector dir) {
        return (float) Math.toDegrees(Math.atan2(-dir.getX(), dir.getZ()));
    }

    /** How many zigzag bolt shapes the pack has (hel_weapons:void_bolt_0..5, make_void_fx.BOLT_VARIANTS). */
    public static final int BOLT_VARIANTS = 6;

    /**
     * One zigzag void bolt (round 3, Kyle 2026-12-13: "like random thunders, not just straight lines") centred on
     * {@code at}, lying along {@code yaw}, shape {@code variant}; Java also turns it {@code roll} degrees round its
     * length. Crumbles away on its own (ends first).
     */
    public void bolt(World w, Vector at, float yaw, boolean eclipse, int variant, float roll) {
        int v = Math.floorMod(variant, BOLT_VARIANTS);
        bolt(w, at, yaw, "hel_weapons:void_bolt_" + v + (eclipse ? "_e" : ""),
                "hel_weapons:fx/void_bolt_" + v + "_" + (eclipse ? "e" : "n") + "_", STAGE_TICKS, roll, 1);
    }

    /**
     * Any bolt-shaped effect (miriyoku's void bolts, ducky's electric bolts): Bedrock entity {@code bedrockEntity},
     * Java models {@code javaModelPrefix + stage}; crumbles one stage every {@code stageTicks}.
     */
    public void bolt(World w, Vector at, float yaw, String bedrockEntity, String javaModelPrefix, int stageTicks, float roll,
                     double scale) {
        try {
            Location l = at.toLocation(w, yaw, 0);
            List<Player> b = viewers(l, true), j = viewers(l, false);
            if (!b.isEmpty() && WeaponFxEvent.listened()) {
                TextDisplay c = carrier(w, l, bedrockEntity, scale, b);
                later((long) STAGES.length * stageTicks, () -> endCarrier(c));
            }
            if (!j.isEmpty()) {
                ItemDisplay d = display(w, l, javaModelPrefix + STAGES[0], scale, j);
                float sc = (float) scale;
                d.setTransformation(new Transformation(new Vector3f(), new Quaternionf().rotateZ((float) Math.toRadians(roll)),
                        new Vector3f(sc, sc, sc), new Quaternionf()));
                for (int k = 1; k < STAGES.length; k++) {
                    String st = STAGES[k];
                    later((long) k * stageTicks, () -> {
                        if (d.isValid()) d.setItemStack(stack(javaModelPrefix + st));
                    });
                }
                later((long) STAGES.length * stageTicks, d::remove);
            }
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "[void fx] bolt failed", e);
        }
    }

    // ------------------------------------------------------------------ shared

    private TextDisplay carrier(World w, Location at, String entity, double scale, List<Player> viewers) {
        TextDisplay c = w.spawn(at, TextDisplay.class, e -> {
            e.setPersistent(false);
            e.setVisibleByDefault(false);
            e.setText("");
            e.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            e.addScoreboardTag("hel_weapons_carrier");
            WeaponFxEvent.fire(Map.of("type", "carrier", "uuid", e.getUniqueId(), "entity", entity, "scale", scale));
        });
        for (Player v : viewers) v.showEntity(plugin, c);
        return c;
    }

    private ItemDisplay display(World w, Location at, String model, double scale, List<Player> viewers) {
        float s = (float) scale;
        ItemDisplay d = w.spawn(at, ItemDisplay.class, e -> {
            e.setPersistent(false);
            e.setVisibleByDefault(false);
            e.setItemStack(stack(model));
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            e.setBrightness(new Display.Brightness(15, 15));
            e.setShadowRadius(0);
            e.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(s, s, s), new Quaternionf()));
            e.addScoreboardTag("hel_weapons_carrier");
        });
        for (Player v : viewers) v.showEntity(plugin, d);
        return d;
    }

    private static void endCarrier(Entity carrier) {
        carrier.remove();
        WeaponFxEvent.fire(Map.of("type", "carrier_end", "uuid", carrier.getUniqueId()));
    }

    private static ItemStack stack(String model) {
        ItemStack s = new ItemStack(Material.PAPER);
        ItemMeta meta = s.getItemMeta();
        meta.setItemModel(NamespacedKey.fromString(model));
        s.setItemMeta(meta);
        return s;
    }

    private List<Player> viewers(Location at, boolean bedrock) {
        List<Player> out = new ArrayList<>();
        double r2 = viewRange * viewRange;
        for (Player v : at.getWorld().getPlayers()) {
            if (platforms.isBedrock(v) == bedrock && v.getLocation().distanceSquared(at) <= r2) out.add(v);
        }
        return out;
    }

    private void later(long ticks, Runnable r) {
        if (ticks <= 0) r.run();
        else Bukkit.getScheduler().runTaskLater(plugin, r, ticks);
    }
}
