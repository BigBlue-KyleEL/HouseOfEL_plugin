package com.houseofel.weapons.fx;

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
 * The Ship's Bell as a big see-through hologram of a wreck's rusted bell (Kyle 2026-12-19), swinging over the anchor and
 * tolling deep every two seconds; each toll sends a ring out over the ground. Art and the Bedrock entity's motion:
 * tools/weapons/make_bell3d.py (same numbers as here).
 */
public final class GhostBell {
    /** Ticks between tolls, how many, and the whole length. */
    public static final int TOLL = 40, RINGS = 8, TICKS = TOLL * RINGS;
    private static final float SCALE = 3, PX = SCALE / 16, HANG = 40 * PX, SWING = 24;
    private static final int STEP = 4;

    private final AnchorFx fx;
    private final Plugin plugin;
    private final Location at;
    private final List<ItemDisplay> java = new ArrayList<>();
    private TextDisplay bedrock;
    private int t;

    GhostBell(AnchorFx fx, Plugin plugin, Location at) {
        this.fx = fx;
        this.plugin = plugin;
        this.at = at.clone();
        this.at.setYaw(0);
        this.at.setPitch(0);
    }

    /** Every tick. @return false once it is over. */
    public boolean tick() {
        if (t > TICKS + 10) {
            remove();
            return false;
        }
        List<Player> j = fx.viewers(at, false), b = fx.viewers(at, true);
        if (bedrock == null && t < 10 && !b.isEmpty() && WeaponFxEvent.listened()) bedrock = fx.carrier(at, "hel_weapons:ship_bell", SCALE, b);
        if (java.isEmpty() && !j.isEmpty() && t < TICKS) {
            for (String m : List.of("ship_bell", "bell_yoke", "bell_clapper", "wave_bell")) {
                ItemDisplay d = fx.display(at, "hel_weapons:fx/" + m, 0);
                d.setViewRange(3);
                d.setBrightness(new Display.Brightness(13, 15));
                java.add(d);
            }
            pose(0, 0.05f, 0);
        } else if (!java.isEmpty()) {
            if (t % STEP == 0) pose(t + STEP, t >= TICKS ? 0.02f : 1, STEP);
            ring();
        }
        for (ItemDisplay d : java) for (Player v : j) if (!v.canSee(d)) v.showEntity(plugin, d);
        if (t < TICKS && t % TOLL == TOLL / 2) toll();
        t++;
        return true;
    }

    private void pose(int when, float size, int ticks) {
        double swing = when / 20.0 * 180 / (TOLL / 20.0);
        hang(java.get(0), (float) (SWING * Math.sin(Math.toRadians(swing))), -12 * PX, size, ticks);
        hang(java.get(1), 0, 2 * PX, size, ticks);
        hang(java.get(2), (float) (SWING * 1.5 * Math.sin(Math.toRadians(swing - 35))), -12 * PX, size, ticks);
        if (ticks == 0) set(java.get(3), new Vector3f(0, 0.2f, 0), new Quaternionf(), new Vector3f(0.01f, 0.01f, 0.01f), 0);
    }

    /** Hangs from the beam, {@code down} blocks from it, turned {@code deg} degrees about it. */
    private static void hang(ItemDisplay d, float deg, float down, float size, int ticks) {
        Quaternionf q = new Quaternionf().rotateX((float) Math.toRadians(deg));
        set(d, q.transform(new Vector3f(0, down * size, 0)).add(0, HANG, 0), q, new Vector3f(SCALE * size, SCALE * size, SCALE * size), ticks);
    }

    /** The ring on the ground: back to the middle at each toll, then out to about 25 blocks. */
    private void ring() {
        ItemDisplay w = java.get(3);
        if (t >= TICKS) return;
        if (t % TOLL == TOLL / 2) set(w, new Vector3f(0, 0.2f, 0), new Quaternionf(), new Vector3f(0.3f, SCALE, 0.3f), 0);
        else if (t > TOLL / 2 && t % TOLL == TOLL / 2 + 2) set(w, new Vector3f(0, 0.2f, 0), new Quaternionf(), new Vector3f(6 * SCALE, 0.2f * SCALE, 6 * SCALE), TOLL - 4);
    }

    private void toll() {
        at.getWorld().playSound(at, "block.bell.use", 6f, 0.5f);
        at.getWorld().playSound(at, "block.bell.resonate", 5f, 0.5f);
        at.getWorld().playSound(at, "block.beacon.ambient", 4f, 0.5f);
    }

    private static void set(ItemDisplay d, Vector3f to, Quaternionf turn, Vector3f size, int ticks) {
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(ticks);
        d.setTransformation(new Transformation(to, turn, size, new Quaternionf()));
    }

    public void remove() {
        java.forEach(ItemDisplay::remove);
        java.clear();
        if (bedrock != null) AnchorFx.endCarrier(bedrock);
        bedrock = null;
    }
}
