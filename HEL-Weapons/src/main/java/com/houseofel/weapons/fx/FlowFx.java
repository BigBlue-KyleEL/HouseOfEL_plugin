package com.houseofel.weapons.fx;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Narashi's flowing extras (Kyle 2026-12-19): light purple lines rising out of the Bubble Lift, water drawn into a
 * growing Big Bubble, and gentle waves over the ground round her feet meanwhile. Art: tools/weapons/make_bell3d.py.
 */
public final class FlowFx {
    private static final int LINE_TICKS = 48, WAVE_TICKS = 22;
    private static final Color[] DROPS = {Color.fromRGB(140, 200, 255), Color.fromRGB(200, 230, 255), Color.fromRGB(190, 160, 250)};

    private final Plugin plugin;
    private final AnchorFx fx;
    private final double viewRange;

    public FlowFx(Plugin plugin, AnchorFx fx, double viewRange) {
        this.plugin = plugin;
        this.fx = fx;
        this.viewRange = viewRange;
    }

    /** One line of light rising from {@code foot}, {@code height} blocks and a little above. */
    public void line(Location foot, double height) {
        Location l = foot.clone();
        l.setYaw(ThreadLocalRandom.current().nextInt(360));
        bedrock(l, "hel_weapons:lift_line", LINE_TICKS);
        ItemDisplay d = java(foot, "lift_line", new Vector3f(0, 1, 0), new Vector3f(0.1f, 0.1f, 0.1f), LINE_TICKS);
        if (d == null) return;
        float yaw = (float) Math.toRadians(l.getYaw()), h = (float) height;
        later(2, () -> move(d, new Vector3f(0, 1 + h * 0.8f, 0), yaw + 1.6f, new Vector3f(1, 1, 1), 34));
        later(37, () -> move(d, new Vector3f(0, 2 + h, 0), yaw + 2.2f, new Vector3f(0.05f, 0.4f, 0.05f), 10));
    }

    /** A gentle ring of water running out over the ground from {@code feet}, about 2.5 blocks. */
    public void wave(Location feet) {
        Location l = feet.clone().add(0, 0.04, 0);
        l.setYaw(0);
        l.setPitch(0);
        bedrock(l, "hel_weapons:ground_wave", WAVE_TICKS);
        ItemDisplay d = java(l, "wave_water", new Vector3f(), new Vector3f(0.15f, 0.8f, 0.15f), WAVE_TICKS);
        if (d != null) later(2, () -> move(d, new Vector3f(), 0.2f, new Vector3f(1.9f, 0.1f, 1.9f), WAVE_TICKS - 3));
    }

    /** Small drops drawn from all round into {@code centre}, from {@code out} blocks away. */
    public void gather(Location centre, double out) {
        BedrockFx.particleVars(centre, "hel_weapons:gather_drop", viewRange, Map.of("r", out));
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (Player v : fx.viewers(centre, false)) {
            for (int i = 0; i < 4; i++) {
                Vector d = new Vector(r.nextGaussian(), r.nextGaussian(), r.nextGaussian());
                if (d.lengthSquared() < 1e-4) continue;
                v.spawnParticle(Particle.TRAIL, centre.clone().add(d.normalize().multiply(out)), 1, 0, 0, 0, 0,
                        new Particle.Trail(centre, DROPS[r.nextInt(DROPS.length)], r.nextInt(9, 15)), true);
            }
        }
    }

    private void bedrock(Location at, String entity, int ticks) {
        List<Player> b = fx.viewers(at, true);
        if (b.isEmpty() || !WeaponFxEvent.listened()) return;
        TextDisplay c = fx.carrier(at, entity, 1, b);
        later(ticks, () -> AnchorFx.endCarrier(c));
    }

    private ItemDisplay java(Location at, String model, Vector3f offset, Vector3f size, int ticks) {
        List<Player> j = fx.viewers(at, false);
        if (j.isEmpty()) return null;
        ItemDisplay d = fx.display(at, "hel_weapons:fx/" + model, 0);
        d.setBrightness(new Display.Brightness(14, 15));
        d.setTransformation(new Transformation(offset, new Quaternionf(), size, new Quaternionf()));
        for (Player v : j) v.showEntity(plugin, d);
        later(ticks, d::remove);
        return d;
    }

    static void move(ItemDisplay d, Vector3f to, float yaw, Vector3f size, int ticks) {
        if (!d.isValid()) return;
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(ticks);
        d.setTransformation(new Transformation(to, new Quaternionf().rotateY(yaw), size, new Quaternionf()));
    }

    private void later(int ticks, Runnable r) {
        Bukkit.getScheduler().runTaskLater(plugin, r, ticks);
    }
}
