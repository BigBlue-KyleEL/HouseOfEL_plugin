package com.houseofel.weapons.fx;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * A real breaking wave running out in a ring (Kyle 2026-12-19: "an actual wave? not just expanding the object"): 24
 * crests with curling lips start small in the middle, rise on the way and fall flat at the end; only their width follows
 * the growing circle. Same numbers as tools/weapons/make_bell3d.py (wave_ring), which bakes it into one Bedrock entity.
 */
public final class WaveFx {
    private static final int CRESTS = 24, HALF = 17;
    private static final float HALF_OUT = 6.5f, OUT = 12, MODEL_WIDTH = 18 / 16f;

    /** The bell's low wave (Kyle 2026-12-19: "a bit lower"), and the Maw slam's high one. */
    static final float BELL = 1.15f, SLAM = 2.5f;

    private WaveFx() {
    }

    /** {@code size} 1 = 12 blocks far; {@code high} = {@link #BELL} or {@link #SLAM}, 1 = 0.6 blocks. */
    static void run(AnchorFx fx, Plugin plugin, Location at, float size, float high) {
        Location l = at.clone();
        l.setYaw(0);
        l.setPitch(0);
        List<Player> b = fx.viewers(l, true), j = fx.viewers(l, false);
        if (!b.isEmpty() && WeaponFxEvent.listened()) {
            TextDisplay c = fx.carrier(l, high == SLAM ? "hel_weapons:wave_ring_big" : "hel_weapons:wave_ring", size, b);
            later(plugin, 2 * HALF, () -> AnchorFx.endCarrier(c));
        }
        if (j.isEmpty()) return;
        List<ItemDisplay> crests = new ArrayList<>();
        for (int i = 0; i < CRESTS; i++) {
            double a = Math.PI * 2 * i / CRESTS;
            // each stands half way out, so the game can tell which is nearer and draws the see-through water in order
            ItemDisplay d = fx.display(l.clone().add(Math.sin(a) * HALF_OUT * size, 0, Math.cos(a) * HALF_OUT * size), "hel_weapons:fx/wave_crest", 0);
            d.setBrightness(new Display.Brightness(12, 15));
            d.setViewRange(2);
            pose(d, i, 1, 0.3f, 1, size, 0);
            for (Player v : j) v.showEntity(plugin, d);
            crests.add(d);
        }
        later(plugin, 2, () -> {
            for (int i = 0; i < CRESTS; i++) pose(crests.get(i), i, HALF_OUT, high * (i % 2 == 1 ? 1.1f : 0.9f), 2.3f, size, HALF - 2);
        });
        later(plugin, HALF, () -> {
            for (int i = 0; i < CRESTS; i++) pose(crests.get(i), i, OUT, 0.05f, 2.6f, size, HALF);
        });
        later(plugin, 2 * HALF, () -> crests.forEach(ItemDisplay::remove));
    }

    /** Crest {@code i} at {@code r} blocks from the middle, its front (-z) outward. */
    private static void pose(ItemDisplay d, int i, float r, float tall, float deep, float size, int ticks) {
        if (!d.isValid()) return;
        double a = Math.PI * 2 * i / CRESTS;
        float wide = (float) (Math.PI * 2 * r / CRESTS * 1.18 / MODEL_WIDTH), along = (r - HALF_OUT) * size;
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(ticks);
        d.setTransformation(new Transformation(new Vector3f((float) Math.sin(a) * along, 0.02f, (float) Math.cos(a) * along),
                new Quaternionf().rotateY((float) (a + Math.PI)).mul(MawFx.FRONT), new Vector3f(wide * size, tall * size, deep * size), new Quaternionf()));
    }

    private static void later(Plugin plugin, int ticks, Runnable r) {
        Bukkit.getScheduler().runTaskLater(plugin, r, ticks);
    }
}
