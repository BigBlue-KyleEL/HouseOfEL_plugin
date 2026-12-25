package com.houseofel.fabric.base;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;

import java.util.Iterator;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The game lets a boat's oars jump to rest the moment he stops rowing. His hands are on them now, so they glide on to the
 * end of the stroke instead ({@code AbstractBoatMixin} shows the oars from here).
 */
public final class BoatOars {
    private static final double STEP = Math.PI / 8, ROUND = 2 * Math.PI;

    /** Left before, left, right before, right; still in use this tick. */
    private static final class Oars {
        final double[] at = new double[4];
        boolean rowed;
    }

    private static final Map<AbstractBoat, Oars> ALL = new WeakHashMap<>();

    private BoatOars() {
    }

    /** Once a tick from the rower: where the oars are, left and right. */
    static double[] row(AbstractBoat boat) {
        Oars o = ALL.computeIfAbsent(boat, b -> new Oars());
        if (!o.rowed) move(boat, o);
        o.rowed = true;
        return new double[]{o.at[1], o.at[3]};
    }

    private static void move(AbstractBoat boat, Oars o) {
        for (int side = 0; side < 2; side++) {
            double x = o.at[side * 2] = o.at[side * 2 + 1], left = Mth.positiveModulo(-x, ROUND);
            o.at[side * 2 + 1] = boat.getPaddleState(side) ? x + STEP : left > 1e-6 && left < ROUND - 1e-6 ? x + Math.min(STEP, left) : x;
        }
    }

    static void tick() {
        for (Iterator<Map.Entry<AbstractBoat, Oars>> i = ALL.entrySet().iterator(); i.hasNext(); ) {
            Map.Entry<AbstractBoat, Oars> e = i.next();
            if (!e.getValue().rowed) i.remove();
            else e.getValue().rowed = false;
        }
    }

    /** The oar as it is drawn; NaN: the game's own. */
    public static float time(AbstractBoat boat, int side, float partial) {
        Oars o = ALL.isEmpty() || !BaseMovement.on() ? null : ALL.get(boat);
        return o == null ? Float.NaN : (float) (o.at[side * 2] + (o.at[side * 2 + 1] - o.at[side * 2]) * partial);
    }
}
