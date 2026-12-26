package com.houseofel.weapons.fx;

import org.bukkit.Location;
import org.bukkit.World;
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
import java.util.concurrent.ThreadLocalRandom;
import java.util.Map;

/**
 * Narashi's ride bubble (her note 2026-12-22), art and Bedrock's motion: tools/weapons/make_ride3d.py. Its seat is an
 * empty text display everyone gets, because she has to sit on something both games know (Bedrock knows no item displays);
 * for Bedrock the seat itself is drawn as the bubble. On Java the bubble is three displays that glide exactly like the
 * seat: film, foam nest and the small bubbles round it, swelling, breathing, turning, and leaning into the flight.
 */
public final class RideFx {
    /** Clients glide it over this many ticks (as the Anchor Boat: no stutter). */
    private static final int GLIDE = 3, STEP = 5;
    /** The ball's middle, blocks under the seat; its radius. */
    public static final double RADIUS = 13 / 16.0, DOWN = (13 - 2.5) / 16.0;
    private static final String[] PARTS = {"ride_film", "ride_foam", "ride_beads"};

    private final AnchorFx fx;
    private final BubbleFx bubbles;
    private final Plugin plugin;
    private final TextDisplay seat;
    private final ItemDisplay[] parts = new ItemDisplay[PARTS.length];
    /** Her own screen is Bedrock's: see {@link com.houseofel.weapons.AnchorBoat#slide}. */
    private final boolean bedrock;
    private int age;

    public RideFx(AnchorFx fx, BubbleFx bubbles, Plugin plugin, Location at, boolean bedrock) {
        this.bedrock = bedrock;
        this.fx = fx;
        this.bubbles = bubbles;
        this.plugin = plugin;
        seat = at.getWorld().spawn(flat(at), TextDisplay.class, e -> {
            e.setPersistent(false);
            e.setText("");
            e.setBackgroundColor(org.bukkit.Color.fromARGB(0, 0, 0, 0));
            e.setTeleportDuration(GLIDE);
            e.addScoreboardTag("hel_weapons_carrier");
            WeaponFxEvent.fire(Map.of("type", "carrier", "uuid", e.getUniqueId(), "entity", "hel_weapons:ride_bubble", "scale", 1.0));
        });
        World w = at.getWorld();
        w.playSound(at, "block.bubble_column.whirlpool_inside", 0.8f, 1.5f);
    }

    public TextDisplay seat() {
        return seat;
    }

    private static Location flat(Location at) {
        Location l = at.clone();
        l.setYaw(0);
        l.setPitch(0);
        return l;
    }

    /** Next tick: she sits at {@code at}, moving {@code move} a tick. */
    public void tick(Location at, Vector move) {
        Location l = flat(at);
        if (l.distanceSquared(seat.getLocation()) > 1e-7 && !(bedrock && com.houseofel.weapons.AnchorBoat.slide(seat, l))) {
            seat.teleport(l, io.papermc.paper.entity.TeleportFlag.EntityState.RETAIN_PASSENGERS);
        }
        List<Player> java = fx.viewers(l, false);
        for (int i = 0; i < parts.length; i++) {
            if (parts[i] != null && !parts[i].isValid()) parts[i] = null;
            if (parts[i] == null) {
                if (java.isEmpty()) continue;
                parts[i] = fx.display(l, "hel_weapons:fx/" + PARTS[i], GLIDE);
                parts[i].setBrightness(new Display.Brightness(13, 15));
                parts[i].setViewRange(3);
                shape(i, move, 0);
            } else if (l.distanceSquared(parts[i].getLocation()) > 1e-7) {
                parts[i].teleport(l);
            }
            if (age % STEP == 1) shape(i, move, STEP);
            if (age % 10 < 2) for (Player v : java) if (!v.canSee(parts[i])) v.showEntity(plugin, parts[i]);
        }
        Vector mid = l.toVector().subtract(new Vector(0, DOWN, 0));
        double speed = move.length();
        if (age % 3 == 0 && speed > 0.15) {   // small bubbles left behind on the way
            var rnd = ThreadLocalRandom.current();
            bubbles.nara().wake(l.getWorld(), mid.clone().subtract(move.clone().multiply(3)).add(new Vector(rnd.nextDouble(-0.4, 0.4), rnd.nextDouble(-0.5, 0.2), rnd.nextDouble(-0.4, 0.4))), age / 3);
        }
        if (age == 1) bubbles.nara().risefoam(mid.clone().subtract(new Vector(0, RADIUS * 0.6, 0)).toLocation(l.getWorld()));
        if (age % 50 == 25) l.getWorld().playSound(l, "block.bubble_column.upwards_ambient", 0.35f, 1.5f);
        age++;
    }

    /** Where part {@code i} will be in {@code ticks}: everything hangs from her seat, so she never bobs off it. */
    private void shape(int i, Vector move, int ticks) {
        double t = (age + ticks) / 20.0;
        float grow = (float) Math.min(1, 0.15 + t / 0.45);
        float b = (float) (0.035 * Math.sin(Math.toRadians(t * 210)) + 0.015 * Math.sin(Math.toRadians(t * 470)));
        Vector3f size = new Vector3f(grow * (1 + b), grow * (1 - b), grow * (1 + b));
        // the ball swings back under her while she speeds along, a jelly wobble when she hovers
        Quaternionf lean = new Quaternionf()
                .rotateX((float) (Math.max(-0.3, Math.min(0.3, move.getZ() * 0.45)) + 0.044 * Math.sin(Math.toRadians(t * 120))))
                .rotateZ((float) (Math.max(-0.3, Math.min(0.3, -move.getX() * 0.45)) + 0.044 * Math.cos(Math.toRadians(t * 95))));
        float turn = (float) Math.toRadians(i == 2 ? -40 * t : 14 * t);
        float lift = i == 2 ? (float) (0.09 * Math.sin(Math.toRadians(t * 160))) : 0;
        Vector3f to = new Vector3f(0, (float) -DOWN * size.y + lift, 0).rotate(lean);
        parts[i].setInterpolationDelay(0);
        parts[i].setInterpolationDuration(ticks);
        parts[i].setTransformation(new Transformation(to, new Quaternionf(lean).rotateY(turn), size, new Quaternionf()));
    }

    /** It pops. */
    public void pop() {
        Location l = seat.getLocation();
        Vector mid = l.toVector().subtract(new Vector(0, DOWN, 0));
        bubbles.nara().ridepop(l.getWorld(), mid);
        l.getWorld().playSound(l, "block.bubble_column.bubble_pop", 1.2f, 0.7f);
        l.getWorld().playSound(l, "entity.player.splash", 0.4f, 1.7f);
        remove();
    }

    public void remove() {
        seat.eject();
        AnchorFx.endCarrier(seat);
        for (ItemDisplay p : parts) if (p != null) p.remove();
    }
}
