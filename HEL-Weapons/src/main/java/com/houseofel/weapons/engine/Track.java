package com.houseofel.weapons.engine;

import com.houseofel.weapons.engine.Rocket.Medium;
import org.bukkit.util.Vector;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * What speed a player has who is told "this is your speed now" (Bedrock), pure. The ping alone does not say which of the speeds sent
 * to him his last step already shows: one tick wrong and a whole shot is missing from the sum, for as long as he fires (found
 * 2027-01-02: the same ping gave 47 blocks a second in one flight and 35 in the next). So this keeps the speed he should have had in
 * every tick, finds the tick his step fits best, and takes only the difference - a wall, his own legs - over to now.
 */
public final class Track {
    private static final int KEPT = 20;
    /** So many ticks later than his ping says a step may still come. */
    private static final int LATE = 3;

    private static final class At {
        final int tick;
        Vector v;
        /** What was learned from his steps in this tick and is already in {@link #v}. */
        final Vector learned = new Vector();

        At(int tick, Vector v) {
            this.tick = tick;
            this.v = v;
        }
    }

    private final Deque<At> past = new ArrayDeque<>();

    public void clear() {
        past.clear();
    }

    public boolean empty() {
        return past.isEmpty();
    }

    /** From here on he has speed {@code v}. */
    public void start(int now, Vector v) {
        past.clear();
        past.add(new At(now, v.clone()));
    }

    /** One or more ticks have gone by. */
    public void pass(int now, Medium m, double slippery) {
        if (past.isEmpty()) return;
        if (now - past.getLast().tick > KEPT) {
            past.clear();
            return;
        }
        while (past.getLast().tick < now) past.add(new At(past.getLast().tick + 1, Rocket.coast(past.getLast().v, m, slippery)));
        while (past.size() > KEPT) past.removeFirst();
    }

    /** In this tick he was told to have speed {@code v}. */
    public void told(Vector v) {
        past.getLast().v = v.clone();
    }

    /** His speed when something sent now reaches him. {@code step}: the last he reported, in tick {@code stepped}; {@code age}: his ping in ticks. */
    public Vector has(Vector step, int stepped, int age) {
        List<At> all = new ArrayList<>(past);
        At now = all.getLast(), fits = null;
        double best = Double.MAX_VALUE;
        for (At a : all) {
            int late = stepped - a.tick;
            if (late < Math.max(1, age) || late > age + LATE) continue;
            double off = a.v.distanceSquared(step);
            if (off < best) {
                best = off;
                fits = a;
            }
        }
        if (fits == null) return now.v.clone();               // none of his steps can show yet what he was told
        Vector more = step.clone().subtract(fits.v);
        for (At a : all) {
            if (a.tick <= fits.tick) continue;
            more.setX(more.getX() * Medium.AIR.flat).setY(more.getY() * Medium.AIR.up).setZ(more.getZ() * Medium.AIR.flat).subtract(a.learned);
        }
        now.v.add(more);
        now.learned.add(more);
        return now.v.clone();
    }
}
