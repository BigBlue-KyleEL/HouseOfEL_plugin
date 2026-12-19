package com.houseofel.weapons.fx;

import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Eclipse Form's aura (Kyle 2026-12-19: "souls coming out of the ground going toward her", a void-like aura, "not block
 * too much of her pov"): torn void ribbons turn round her from foot to waist, and small souls climb out of the ground
 * 2.4 blocks away, drift in and fade at her waist. Nothing reaches her eyes. Art: tools/weapons/make_maw3d.py.
 */
public final class EclipseVeil {
    /** A soul's way in (= the Bedrock entity's 1.6 s). */
    static final int SOUL_TICKS = 32;
    private static final int EVERY = 6;
    private static final double OUT = 2.4;

    private static final class Soul {
        TextDisplay bedrock;
        ItemDisplay java;
        Vector3f in;
        int age;
    }

    private final AnchorFx fx;
    private final Plugin plugin;
    private final List<Soul> souls = new ArrayList<>();
    private TextDisplay ringB;
    private ItemDisplay ring;
    private int t;

    EclipseVeil(AnchorFx fx, Plugin plugin) {
        this.fx = fx;
        this.plugin = plugin;
    }

    /** Every tick while she is in Eclipse Form; {@code feet} = where she stands, {@code step} = how she moved this tick. */
    public void tick(Location feet, Vector step, boolean onGround) {
        List<Player> b = fx.viewers(feet, true), j = fx.viewers(feet, false);
        Location mid = feet.clone().add(0, 0.55, 0);
        mid.setYaw(0);
        mid.setPitch(0);
        if (WeaponFxEvent.listened() && !b.isEmpty()) {
            if (ringB == null || !ringB.isValid() || ringB.getWorld() != feet.getWorld()) {
                if (ringB != null) AnchorFx.endCarrier(ringB);
                ringB = fx.carrier(mid, "hel_weapons:eclipse_ring", 1, b);
            } else {
                ringB.teleport(mid);
                for (Player v : b) if (!v.canSee(ringB)) v.showEntity(plugin, ringB);
            }
        }
        if (!j.isEmpty()) {
            if (ring == null || !ring.isValid() || ring.getWorld() != feet.getWorld()) {
                if (ring != null) ring.remove();
                ring = fx.display(mid, "hel_weapons:fx/eclipse_ring", 1);
                ring.setBrightness(new Display.Brightness(12, 15));
            } else ring.teleport(mid);
            for (Player v : j) if (!v.canSee(ring)) v.showEntity(plugin, ring);
            if (t % 10 == 0) move(ring, new Vector3f(), new Quaternionf().rotateY((float) Math.toRadians(4.0 * (t + 10))), 1, 10);
        }
        if (t % EVERY == 0 && onGround) rise(feet, step, b, j);
        age();
        t++;
    }

    private void rise(Location feet, Vector step, List<Player> b, List<Player> j) {
        double a = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
        Vector lead = step.clone().setY(0).multiply(SOUL_TICKS * 0.6);   // toward where she will be, so it finds her at a run
        if (lead.length() > 5) lead.normalize().multiply(5);
        Location l = feet.clone().add(lead).add(Math.cos(a) * OUT, 0, Math.sin(a) * OUT);
        Vector in = new Vector(-Math.cos(a), 0, -Math.sin(a));
        l.setYaw(VoidFx.yaw(in));
        l.setPitch(0);
        Soul s = new Soul();
        s.in = new Vector3f((float) in.getX(), 0, (float) in.getZ());
        if (!b.isEmpty() && WeaponFxEvent.listened()) s.bedrock = fx.carrier(l, "hel_weapons:soul", 1, b);
        if (!j.isEmpty()) {
            s.java = fx.display(l, "hel_weapons:fx/soul", 0);
            s.java.setBrightness(new Display.Brightness(13, 15));
            s.java.setTransformation(new Transformation(new Vector3f(0, -0.5f, 0), turn(s), new Vector3f(0.05f, 0.05f, 0.05f), new Quaternionf()));
            for (Player v : j) v.showEntity(plugin, s.java);
        }
        souls.add(s);
    }

    private static Quaternionf turn(Soul s) {
        return new Quaternionf().rotateY((float) Math.atan2(-s.in.x, -s.in.z));
    }

    private void age() {
        for (Iterator<Soul> it = souls.iterator(); it.hasNext(); ) {
            Soul s = it.next();
            s.age++;
            if (s.java != null && s.age == 2) move(s.java, new Vector3f(s.in).mul(0.4f).add(0, 0.3f, 0), turn(s), 0.75f, 12);
            if (s.java != null && s.age == 14) move(s.java, new Vector3f(s.in).mul((float) OUT - 0.3f).add(0, 0.9f, 0), turn(s), 0.04f, SOUL_TICKS - 15);
            if (s.age < SOUL_TICKS) continue;
            end(s);
            it.remove();
        }
    }

    private static void end(Soul s) {
        if (s.java != null) s.java.remove();
        if (s.bedrock != null) AnchorFx.endCarrier(s.bedrock);
    }

    private static void move(ItemDisplay d, Vector3f to, Quaternionf turn, float size, int ticks) {
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(ticks);
        d.setTransformation(new Transformation(to, turn, new Vector3f(size, size, size), new Quaternionf()));
    }

    public int souls() {
        return souls.size();
    }

    public void remove() {
        souls.forEach(EclipseVeil::end);
        souls.clear();
        if (ring != null) ring.remove();
        if (ringB != null) AnchorFx.endCarrier(ringB);
        ring = null;
        ringB = null;
    }
}
