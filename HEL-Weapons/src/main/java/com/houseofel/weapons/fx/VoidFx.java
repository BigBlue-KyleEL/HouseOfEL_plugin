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
import java.util.UUID;
import java.util.logging.Level;

/**
 * miriyoku round 2 (Kyle 2026-12-13 test notes): Veil Step and Twin Rifts in the standard style, as 3D pack art
 * (tools/weapons/make_void_fx.py) instead of particles only.
 * <ul>
 *   <li><b>Void bolts</b> (Veil Step): zigzag crimson lightning along the dash, at random spots around her, crumbling
 *       full, d1, d2, d3 (two ticks a stage).</li>
 *   <li><b>Rift tear</b> (Twin Rifts): a ragged diamond tear in three depth layers, jittering through 4 frames, for as
 *       long as the rift is open.</li>
 * </ul>
 * Bedrock: hidden text_display carriers HEL-WeaponsExt swaps for hel_weapons:void_streak[_e] / rift_tear[_e]. Java:
 * item_displays with hel_weapons:fx/void_streak_&lt;n|e&gt;_&lt;stage&gt; / rift_tear_&lt;n|e&gt;. Never throws into the skill code.
 */
public final class VoidFx {
    private static final String[] STAGES = {"full", "d1", "d2", "d3"};
    /** Ticks each crumble stage shows. */
    private static final int STAGE_TICKS = 4;   // round 4 (Kyle 2026-12-13): bolts stay twice as long
    /** The tear model is 2.5 blocks tall at scale 1. */
    public static final double TEAR_HALF_HEIGHT = 1.25;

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

    /** A rift's tear, open until {@link Tear#remove}; call {@link Tear#tick} now and then so newcomers see it. */
    public Tear tear(Location at, Vector facing, boolean eclipse, double scale) {
        Tear t = new Tear(at.clone(), yaw(facing), eclipse, scale);
        t.tick();
        return t;
    }

    public final class Tear {
        private final Location at;
        private final boolean eclipse;
        private final double scale;
        private TextDisplay bedrock;
        private ItemDisplay java;
        private final List<UUID> shown = new ArrayList<>();
        private boolean gone;

        private Tear(Location at, float yaw, boolean eclipse, double scale) {
            this.at = at;
            this.at.setYaw(yaw);
            this.at.setPitch(0);
            this.eclipse = eclipse;
            this.scale = scale;
        }

        public void tick() {
            if (gone) return;
            try {
                World w = at.getWorld();
                if ((bedrock == null || !bedrock.isValid()) && WeaponFxEvent.listened()) {
                    List<Player> b = viewers(at, true);
                    if (!b.isEmpty()) {
                        bedrock = carrier(w, at, "hel_weapons:rift_tear" + (eclipse ? "_e" : ""), scale, b);
                        b.forEach(v -> shown.add(v.getUniqueId()));
                    }
                }
                if (java == null || !java.isValid()) {
                    List<Player> j = viewers(at, false);
                    if (!j.isEmpty()) {
                        java = display(w, at, "hel_weapons:fx/rift_tear_" + (eclipse ? "e" : "n"), scale, j);
                        j.forEach(v -> shown.add(v.getUniqueId()));
                    }
                }
                for (Player v : w.getPlayers()) {   // anyone who walked into range since
                    if (shown.contains(v.getUniqueId()) || v.getLocation().distanceSquared(at) > viewRange * viewRange) continue;
                    Entity e = platforms.isBedrock(v) ? bedrock : java;
                    if (e != null && e.isValid()) {
                        v.showEntity(plugin, e);
                        shown.add(v.getUniqueId());
                    }
                }
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "[void fx] tear failed", e);
            }
        }

        public void remove() {
            if (gone) return;
            gone = true;
            if (bedrock != null) endCarrier(bedrock);
            if (java != null) java.remove();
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
