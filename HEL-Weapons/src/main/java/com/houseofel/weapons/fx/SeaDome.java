package com.houseofel.weapons.fx;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Breakwater's dome (Kyle 2026-12-15: "watery, depth, gloomy ... surprise me"; art: tools/weapons/make_dome3d.py): a wall
 * of dark water with light crawling over it rises out of the ground, something huge swims round inside it, water drips
 * from the top, and it sinks back at the end. Java: two item displays; Bedrock: breakwater3d + leviathan3d carriers.
 */
public final class SeaDome {
    /** The model is 1.25 blocks in radius. */
    private static final double MODEL = 1.25;
    private static final int RISE = 10, TURN = 5;

    private final AnchorFx fx;
    private final Plugin plugin;
    private final Location at;
    private final double radius;
    private ItemDisplay wall, beast;
    private TextDisplay wallB, beastB;
    private int t, shownAt;
    private boolean sinking;

    SeaDome(AnchorFx fx, Plugin plugin, Location at, double radius) {
        this.fx = fx;
        this.plugin = plugin;
        this.at = at.clone();
        this.at.setYaw(0);
        this.at.setPitch(0);
        this.radius = radius;
    }

    /** Every tick; {@code left} = ticks until it ends. */
    public void tick(int left) {
        t++;
        List<Player> j = fx.viewers(at, false), b = fx.viewers(at, true);
        float k = (float) (radius / MODEL);
        if (!j.isEmpty() && wall == null && left > RISE) {
            wall = big("hel_weapons:fx/breakwater", new Vector3f(k, 0.05f * k, k), 0);
            beast = big("hel_weapons:fx/leviathan", new Vector3f(0.3f * k, 0.05f * k, 0.3f * k), angle());
            shownAt = t;
        }
        if (wall != null) {
            for (ItemDisplay d : List.of(wall, beast)) for (Player v : j) if (!v.canSee(d)) v.showEntity(plugin, d);
            if (t == shownAt + 2) move(wall, new Vector3f(k, k, k), 0, 0, RISE);
            if (left <= RISE && !sinking) {
                sinking = true;
                move(wall, new Vector3f(k, 0.02f * k, k), 0, 0, RISE);
                move(beast, new Vector3f(0.8f * k, 0.02f * k, 0.8f * k), angle(), 0, RISE);
            }
            if (!sinking && t > shownAt + 1 && t % TURN == 0) {
                move(beast, new Vector3f(0.8f * k, 0.8f * k, 0.8f * k), angle(), (float) (0.9 + 0.8 * Math.sin(t * 0.06)), TURN);
            }
        }
        if (wallB == null && !b.isEmpty() && WeaponFxEvent.listened()) {
            wallB = fx.carrier(at, "hel_weapons:breakwater3d", k / 2, b);
            beastB = fx.carrier(at, "hel_weapons:leviathan3d", k / 2 * 0.8, b);
        } else if (wallB != null) {
            for (Player v : b) {
                if (!v.canSee(wallB)) v.showEntity(plugin, wallB);
                if (!v.canSee(beastB)) v.showEntity(plugin, beastB);
            }
        }
        ambience(j);
    }

    /** It swims the way its head points: 40 degrees a second. */
    private float angle() {
        return (float) -Math.toRadians(2 * (t + TURN));
    }

    private void ambience(List<Player> java) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        if (t % 4 == 0) {
            for (int i = 0; i < 5; i++) {
                double a = r.nextDouble(Math.PI * 2), q = radius * 0.85 * Math.sqrt(r.nextDouble()), y = Math.sqrt(radius * radius - q * q) - 0.4;
                Location drip = at.clone().add(Math.cos(a) * q, y, Math.sin(a) * q);
                for (Player v : java) v.spawnParticle(Particle.FALLING_WATER, drip, 1, 0, 0, 0, 0);
            }
            for (Player v : java) v.spawnParticle(Particle.NAUTILUS, at.clone().add(0, 1.6, 0), 3, radius * 0.4, 1, radius * 0.4, 0.6);
        }
        if (t == 1) at.getWorld().playSound(at, "ambient.underwater.enter", 2f, 0.6f);
        if (t % 40 == 5) at.getWorld().playSound(at, "ambient.underwater.loop.additions", 1.6f, 0.6f);
        if (t == 50 || t == 125) at.getWorld().playSound(at, "entity.elder_guardian.ambient", 1.2f, 0.5f);
    }

    private ItemDisplay big(String model, Vector3f scale, float angle) {
        ItemDisplay d = fx.display(at, model, 0);
        d.setTransformation(new Transformation(new Vector3f(), new Quaternionf().rotateY(angle), scale, new Quaternionf()));
        d.setDisplayWidth((float) radius * 2.2f);
        d.setDisplayHeight((float) radius * 2.2f);
        d.setViewRange(3);
        d.setBrightness(new Display.Brightness(7, 15));   // night must not black out the light in the water
        return d;
    }

    private static void move(ItemDisplay d, Vector3f scale, float angle, float up, int ticks) {
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(ticks);
        d.setTransformation(new Transformation(new Vector3f(0, up, 0), new Quaternionf().rotateY(angle), scale, new Quaternionf()));
    }

    public void remove() {
        if (wall != null) wall.remove();
        if (beast != null) beast.remove();
        if (wallB != null) AnchorFx.endCarrier(wallB);
        if (beastB != null) AnchorFx.endCarrier(beastB);
        wall = beast = null;
        wallB = beastB = null;
    }
}
