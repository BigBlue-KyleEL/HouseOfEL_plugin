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
 * tolling deep every two seconds; each toll sends a breaking wave out over the ground ({@link WaveFx}). Art and the Bedrock entity's motion:
 * tools/weapons/make_bell3d.py (same numbers as here).
 */
public final class GhostBell {
    /** Ticks between tolls, how many, and the whole length. */
    public static final int TOLL = 40, RINGS = 8, TICKS = TOLL * RINGS;
    private static final float SCALE = 3, PX = SCALE / 16, HANG = 40 * PX, SWING = 24;
    private static final int STEP = 4;
    /**
     * Where each part's display stands over the ground. Three see-through things in the very same place have no order for
     * the game to draw them in: it changed its mind all the time and the beam flickered on Java (Kyle 2026-12-19).
     */
    private static final float[] STANDS = {HANG - 12 * PX, HANG + 3 * PX, HANG - 24 * PX};

    private final AnchorFx fx;
    private final Plugin plugin;
    private final Location at;
    private final List<ItemDisplay> java = new ArrayList<>();
    private TextDisplay bedrock;
    private int t, shown, moved;

    GhostBell(AnchorFx fx, Plugin plugin, Location at) {
        this.fx = fx;
        this.plugin = plugin;
        this.at = at.clone();
        this.at.setYaw(0);
        this.at.setPitch(0);
    }

    /** It hangs over whoever carries the anchor (Bell Brawl, Kyle 2026-12-24) and glides along. */
    public void moveTo(Location to) {
        if (to.getWorld() != at.getWorld() || to.distanceSquared(at) < 1e-3 || t - moved < 2 && to.distanceSquared(at) < 16) return;
        moved = t;
        at.set(to.getX(), to.getY(), to.getZ());
        for (int i = 0; i < java.size(); i++) if (java.get(i).isValid()) java.get(i).teleport(at.clone().add(0, STANDS[i], 0));
        if (bedrock != null && bedrock.isValid()) bedrock.teleport(at);
    }

    /** ducky's Chop has landed under it: one last deep toll and a great ring of water from there. */
    public void crash(Location impact) {
        WaveFx.run(fx, plugin, impact, 1, WaveFx.SLAM);
        impact.getWorld().playSound(at, "block.bell.use", 8f, 0.5f);
        impact.getWorld().playSound(at, "block.bell.resonate", 6f, 0.5f);
        impact.getWorld().playSound(impact, "entity.generic.splash", 2f, 0.5f);
        impact.getWorld().playSound(impact, "ambient.underwater.enter", 2f, 0.5f);
    }

    /** Every tick. @return false once it is over. */
    public boolean tick() {
        if (t > TICKS + 10) {
            remove();
            return false;
        }
        List<Player> j = fx.viewers(at, false), b = fx.viewers(at, true);
        if (bedrock == null && t < 10 && !b.isEmpty() && WeaponFxEvent.listened()) bedrock = fx.carrier(at, "hel_weapons:ship_bell", SCALE, b);
        if (bedrock != null && t < 12) bedrock.setTeleportDuration(3);
        if (java.isEmpty() && !j.isEmpty() && t < TICKS) {
            for (String m : List.of("ship_bell", "bell_yoke", "bell_clapper")) {
                ItemDisplay d = fx.display(at.clone().add(0, STANDS[java.size()], 0), "hel_weapons:fx/" + m, 3);
                d.setViewRange(3);
                d.setBrightness(new Display.Brightness(13, 15));
                java.add(d);
            }
            pose(t, 0.05f, 0);
            shown = t;
        } else if (!java.isEmpty()) {
            if (t % STEP == 0) pose(t + STEP, t >= TICKS ? 0.02f : 1, STEP);
        }
        for (ItemDisplay d : java) for (Player v : j) if (!v.canSee(d)) v.showEntity(plugin, d);
        if (t < TICKS && t % TOLL == TOLL / 2) toll();
        t++;
        return true;
    }

    private void pose(int when, float size, int ticks) {
        double swing = when / 20.0 * 180 / (TOLL / 20.0);
        hang(0, (float) (SWING * Math.sin(Math.toRadians(swing))), -12 * PX, size, ticks);
        if (ticks == 0 || size < 1) hang(1, 0, 3 * PX, size, ticks);   // the beam stays where it is
        else if (when <= shown + 2 * STEP) hang(1, 0, 3 * PX, 1, ticks);
        hang(2, (float) (SWING * 1.5 * Math.sin(Math.toRadians(swing - 35))), -12 * PX, size, ticks);
    }

    /** Hangs from the beam, {@code down} blocks from it, turned {@code deg} degrees about it. */
    private void hang(int part, float deg, float down, float size, int ticks) {
        Quaternionf q = new Quaternionf().rotateX((float) Math.toRadians(deg));
        set(java.get(part), q.transform(new Vector3f(0, down * size, 0)).add(0, HANG - STANDS[part], 0), q, new Vector3f(SCALE * size, SCALE * size, SCALE * size), ticks);
    }

    private void toll() {
        WaveFx.run(fx, plugin, at, 1, WaveFx.BELL);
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
