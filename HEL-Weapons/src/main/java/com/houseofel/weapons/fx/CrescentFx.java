package com.houseofel.weapons.fx;

import com.houseofel.weapons.PlatformService;
import com.houseofel.weapons.engine.WeaponSettings;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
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
 * Cleaving Crescent drawn in the standard weapon style: its own blood-pixel wave (tools/weapons/make_blood_fx.py: a
 * ragged crescent, horns up, torn underside; Kyle 2026-12-11 "same style not the exact one ... bigger and messier")
 * wrapped on the slash ribbon's geometry (pose 1, forehand tilt), travelling along the throw, leaving a crumbling trail
 * of afterimages (one a tick, gone in 3 ticks).
 * <ul>
 *   <li>Bedrock viewers: a hidden text_display carrier HEL-WeaponsExt swaps for the pack's hel_weapons:crescent[_e]
 *       (forms from the middle out, then holds the full wave) at the given size; it is moved every tick, and each tick
 *       a hel_weapons:crescent_trail[_e] afterimage is left where it was. At the stop, hel_weapons:crescent_fade[_e]
 *       crumbles it (full, d1, d2, d3).</li>
 *   <li>Java viewers: item_displays holding the wave models (hel_weapons:fx/crescent_wave_*: r1, r2, full, d1..d3, and
 *       t1..t3 for the trail), the flying one teleported every tick with a one-tick client glide.</li>
 * </ul>
 * The ribbon is a band curved around a point behind it (the slash's own centre, where the player stands for a normal
 * slash), so each entity sits that radius behind the crescent's centre, facing along the throw.
 */
public final class CrescentFx {
    /** slash_1 / slash_1e geometry in blocks at size 1: ribbon radius and band-centre height (pack port_spike_packs). */
    static final double RADIUS_N = 2.6, RADIUS_E = 4.4, HEIGHT_N = 1.25, HEIGHT_E = 1.4375;
    /** Java ribbon model: elements 20 px from the model centre; SlashFx pose 1 roll / lean / scale (n, e). */
    private static final double JAVA_MODEL_RADIUS = 20.0 / 16.0;
    private static final float ROLL = 18.0f, LEAN = 6.0f, JAVA_SCALE_N = 2.08f, JAVA_SCALE_E = 3.52f;
    private static final String[] FLY = {"r1", "r2", "full"}, CRUMBLE = {"full", "d1", "d2", "d3"},
            TRAIL = {"t1", "t2", "t3"};

    private final Plugin plugin;
    private final PlatformService platforms;
    private final WeaponSettings settings;

    public CrescentFx(Plugin plugin, PlatformService platforms, WeaponSettings settings) {
        this.plugin = plugin;
        this.platforms = platforms;
        this.settings = settings;
    }

    /** Where a ribbon entity of radius r stands so the middle of its band is at {@code centre}. */
    static Vector origin(Vector centre, float yaw, double radius, double height) {
        double a = Math.toRadians(yaw);
        return new Vector(centre.getX() + Math.sin(a) * radius, centre.getY() - height, centre.getZ() - Math.cos(a) * radius);
    }

    static double bedrockRadius(boolean eclipse, double size) {
        return (eclipse ? RADIUS_E : RADIUS_N) * size;
    }

    static double bedrockHeight(boolean eclipse, double size) {
        return (eclipse ? HEIGHT_E : HEIGHT_N) * size;
    }

    static float javaScale(boolean eclipse, double size) {
        return (float) ((eclipse ? JAVA_SCALE_E : JAVA_SCALE_N) * size);
    }

    static double javaRadius(boolean eclipse, double size) {
        return JAVA_MODEL_RADIUS * javaScale(eclipse, size);
    }

    /** The flying crescent, its band centred on {@code centre}; null when nobody is near enough to see it. */
    public Ribbon launch(World world, Vector centre, float yaw, boolean eclipse) {
        Ribbon r = new Ribbon(world, yaw, eclipse, settings.crescentRibbonScale);
        try {
            r.spawn(centre);
        } catch (RuntimeException e) {   // a broken effect must never take the throw down with it
            plugin.getLogger().log(Level.WARNING, "[fx] crescent ribbon failed", e);
            r.remove();
            return null;
        }
        return r;
    }

    /** A shard's landing: a small copy of the wave crumbling where it hit (full, d1, d2, d3). */
    public void mark(World world, Vector centre, float yaw, boolean eclipse) {
        try {
            double size = settings.crescentMarkScale;
            Location at = centre.toLocation(world);
            List<Player> bedrock = viewers(at, true), java = viewers(at, false);
            if (!bedrock.isEmpty() && WeaponFxEvent.listened()) {
                Vector o = origin(centre, yaw, bedrockRadius(eclipse, size), bedrockHeight(eclipse, size));
                TextDisplay c = carrier(world, o, yaw, "hel_weapons:crescent_fade" + (eclipse ? "_e" : ""), size, bedrock);
                later(CRUMBLE.length, () -> endCarrier(c));
            }
            if (!java.isEmpty()) {
                Vector o = origin(centre, yaw, javaRadius(eclipse, size), 0);
                ItemDisplay d = javaDisplay(world, o, yaw, eclipse, size, CRUMBLE[0], java);
                stages(d, eclipse, CRUMBLE, 1);
            }
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "[fx] crescent shard mark failed", e);
        }
    }

    /** One flying crescent: moved every tick, then crumbled (or just removed). */
    public final class Ribbon {
        private final World world;
        private final float yaw;
        private final boolean eclipse;
        private final double size;
        private TextDisplay bedrock;
        private ItemDisplay java;
        private int age;
        private boolean over;

        private Ribbon(World world, float yaw, boolean eclipse, double size) {
            this.world = world;
            this.yaw = yaw;
            this.eclipse = eclipse;
            this.size = size;
        }

        private void spawn(Vector centre) {
            Location at = centre.toLocation(world);
            List<Player> b = viewers(at, true), j = viewers(at, false);
            if (!b.isEmpty() && WeaponFxEvent.listened()) {
                bedrock = carrier(world, origin(centre, yaw, bedrockRadius(eclipse, size), bedrockHeight(eclipse, size)),
                        yaw, "hel_weapons:crescent" + (eclipse ? "_e" : ""), size, b);
            }
            if (!j.isEmpty()) {
                java = javaDisplay(world, origin(centre, yaw, javaRadius(eclipse, size), 0), yaw, eclipse, size, FLY[0], j);
                java.setTeleportDuration(1);
            }
        }

        /** Next tick of the flight: the band's middle is now at {@code centre}; an afterimage stays where it was. */
        public void move(Vector centre) {
            if (over) return;
            age++;
            try {
                trail();
                if (bedrock != null && bedrock.isValid()) {
                    bedrock.teleport(origin(centre, yaw, bedrockRadius(eclipse, size), bedrockHeight(eclipse, size))
                            .toLocation(world, yaw, 0));
                }
                if (java != null && java.isValid()) {
                    java.teleport(origin(centre, yaw, javaRadius(eclipse, size), 0).toLocation(world, yaw, 0));
                    if (age < FLY.length) java.setItemStack(item(eclipse, FLY[age]));
                }
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "[fx] crescent ribbon move failed", e);
                remove();
            }
        }

        /** An afterimage of the wave where it is now: already eroded and darker, crumbling away in 3 ticks. */
        private void trail() {
            if (bedrock != null && bedrock.isValid()) {
                Location at = bedrock.getLocation();
                List<Player> b = viewers(at, true);
                if (!b.isEmpty()) {
                    TextDisplay ghost = carrier(world, at.toVector(), yaw, "hel_weapons:crescent_trail" + (eclipse ? "_e" : ""), size, b);
                    later(TRAIL.length, () -> endCarrier(ghost));
                }
            }
            if (java != null && java.isValid()) {
                Location at = java.getLocation();
                List<Player> j = viewers(at, false);
                if (!j.isEmpty()) stages(javaDisplay(world, at.toVector(), yaw, eclipse, size, TRAIL[0], j), eclipse, TRAIL, 1);
            }
        }

        /** The crescent splits: the wave crumbles where it is, in the slash's own decay (one stage a tick). */
        public void crumble() {
            if (over) return;
            over = true;
            try {
                if (bedrock != null) {
                    Location at = bedrock.getLocation();
                    endCarrier(bedrock);
                    bedrock = null;
                    List<Player> b = viewers(at, true);
                    if (!b.isEmpty()) {
                        TextDisplay fade = carrier(world, at.toVector(), yaw, "hel_weapons:crescent_fade" + (eclipse ? "_e" : ""), size, b);
                        later(CRUMBLE.length, () -> endCarrier(fade));
                    }
                }
                if (java != null) {
                    ItemDisplay d = java;
                    java = null;
                    stages(d, eclipse, CRUMBLE, 0);
                }
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "[fx] crescent ribbon crumble failed", e);
                remove();
            }
        }

        /** Gone at once (throw cancelled, plugin disabled). */
        public void remove() {
            over = true;
            if (bedrock != null) endCarrier(bedrock);
            if (java != null) java.remove();
            bedrock = null;
            java = null;
        }
    }

    // ------------------------------------------------------------------ shared

    private TextDisplay carrier(World world, Vector origin, float yaw, String entity, double size, List<Player> viewers) {
        TextDisplay carrier = world.spawn(origin.toLocation(world, yaw, 0), TextDisplay.class, e -> {
            e.setPersistent(false);
            e.setVisibleByDefault(false);   // Java viewers never get it
            e.setText("");
            e.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            e.addScoreboardTag("hel_weapons_carrier");
            // before the entity exists for anyone: the extension must know what (and how big) it is
            WeaponFxEvent.fire(Map.of("type", "carrier", "uuid", e.getUniqueId(), "entity", entity, "scale", size));
        });
        for (Player v : viewers) v.showEntity(plugin, carrier);
        return carrier;
    }

    /** Shows {@code stages[from..]} on a display one a tick, then removes it. */
    private void stages(ItemDisplay d, boolean eclipse, String[] stages, int from) {
        for (int k = from; k < stages.length; k++) {
            String stage = stages[k];
            later(k - from + (from > 0 ? 1 : 0), () -> {
                if (d.isValid()) d.setItemStack(item(eclipse, stage));
            });
        }
        later(stages.length - from + (from > 0 ? 1 : 0), d::remove);
    }

    private static void endCarrier(Entity carrier) {
        carrier.remove();
        WeaponFxEvent.fire(Map.of("type", "carrier_end", "uuid", carrier.getUniqueId()));
    }

    private ItemDisplay javaDisplay(World world, Vector origin, float yaw, boolean eclipse, double size, String stage,
                                    List<Player> viewers) {
        float scale = javaScale(eclipse, size);
        Quaternionf rot = new Quaternionf().rotateZ((float) Math.toRadians(ROLL)).rotateX((float) Math.toRadians(LEAN));
        ItemDisplay d = world.spawn(origin.toLocation(world, yaw, 0), ItemDisplay.class, e -> {
            e.setPersistent(false);
            e.setVisibleByDefault(false);   // Bedrock viewers never get it
            e.setItemStack(item(eclipse, stage));
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            e.setBrightness(new Display.Brightness(15, 15));
            e.setShadowRadius(0);
            e.setTransformation(new Transformation(new Vector3f(), rot, new Vector3f(scale, scale, scale), new Quaternionf()));
        });
        for (Player v : viewers) v.showEntity(plugin, d);
        return d;
    }

    private static ItemStack item(boolean eclipse, String stage) {
        ItemStack stack = new ItemStack(org.bukkit.Material.PAPER);
        ItemMeta meta = stack.getItemMeta();
        meta.setItemModel(NamespacedKey.fromString("hel_weapons:fx/crescent_wave_" + (eclipse ? "e" : "n") + "_" + stage));
        stack.setItemMeta(meta);
        return stack;
    }

    private List<Player> viewers(Location at, boolean bedrock) {
        List<Player> out = new ArrayList<>();
        double r2 = settings.viewRange * settings.viewRange;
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
