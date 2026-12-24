package com.houseofel.weapons.fx;

import com.houseofel.weapons.engine.ScytheSkill;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * One throw of Reaper's Hook as others and as she sees it (V2, tools/weapons/scythe_v2/fx_hook.py): the 3D claw and
 * chain. Both start at the scythe's orb, which is somewhere else in her own view, so each has its own copy.
 */
public final class HookFx {
    /** The orb while she throws / while she holds the chain, pixels: from her feet, and from her eye in her own view. */
    private static final double[][] OUT = {{-4.5, 43.8, -26}, {13, 8, -16}}, HELD = {{-2, 20, -36}, {10.5, -9.5, -32}},
            TUG = {{-1.5, 25.4, -21.3}, {12, -7, -27}};
    /** The claw sits this far in front of a caught mob's middle, and of a wall (blocks). */
    private static final double MOB = 12.5 / 16, WALL = 9.0 / 16;

    private final ScytheFx fx;
    private final Player p;
    private final boolean eclipse;
    private final String f;
    private final List<Predicate<Player>> who;
    private final ScytheFx.Drawn[] chain = new ScytheFx.Drawn[2];
    private final List<ScytheFx.Drawn> wraps = new ArrayList<>(), sides = new ArrayList<>();
    private final List<LivingEntity> caught = new ArrayList<>();
    private Vector goal, wall;
    private int age, phase;
    private boolean in;

    public HookFx(ScytheFx fx, Player p, boolean eclipse) {
        this.fx = fx;
        this.p = p;
        this.eclipse = eclipse;
        this.f = eclipse ? "_e" : "_n";
        this.who = List.of(ScytheFx.except(p), ScytheFx.only(p));
    }

    private Location source(int view) {
        double[] a = (!in ? age < 1 ? OUT : HELD : phase == 1 ? TUG : HELD)[view];
        return view == 0 ? ScytheFx.place(p.getLocation(), a[0], a[1], a[2], ScytheFx.BODY, 0) : ScytheFx.view(p.getEyeLocation(), a[0], a[1], a[2]);
    }

    /** {@code from} looking at {@code to}; its number says how steep and how long. */
    private static int aim(Location from, Vector to, int phase) {
        Vector d = to.clone().subtract(from.toVector());
        double flat = Math.hypot(d.getX(), d.getZ());
        if (flat > 1e-4) from.setYaw(VoidFx.yaw(d));
        return ScytheSkill.rig(phase, Math.toDegrees(Math.atan2(-d.getY(), flat)), d.length());
    }

    /** The claw leaves the scythe towards {@code goal} (a wall, or as far as it flies). */
    public void fly(Vector goal) {
        this.goal = goal;
        for (int v = 0; v < 2; v++) {
            Location at = source(v);
            int n = aim(at, goal, 0);
            chain[v] = fx.draw("hook_out" + f, at, 1, n, who.get(v), 0, p);
        }
    }

    /** Every tick: both ends follow what they are tied to. */
    public void tick() {
        age++;
        if (phase == 3 || phase == 4 || chain[0] == null) return;
        Vector mob = in && phase == 1 && !caught.isEmpty() ? middle(caught.getFirst()) : null;
        for (int v = 0; v < 2; v++) {
            Location src = source(v);
            if (!in) {
                int n = aim(src, goal, 0);
                chain[v].move(src);
                chain[v].variant(n);
            } else {
                Location hub = hub(mob, src.toVector());
                int n = aim(hub, src.toVector(), phase);
                chain[v].move(hub);
                chain[v].variant(n);
            }
        }
        if (mob == null) return;
        for (int i = 0; i < caught.size(); i++) {
            LivingEntity e = caught.get(i);
            if (!e.isValid()) continue;
            wraps.get(i).move(e.getLocation());
            if (i > 0) {
                Location at = mob.toLocation(e.getWorld());
                int n = aim(at, middle(e), 0);
                sides.get(i - 1).move(at);
                sides.get(i - 1).variant(n);
            }
        }
    }

    private Location hub(Vector mob, Vector src) {
        Vector at = mob == null ? wall : mob;
        Vector d = src.clone().subtract(at);
        if (d.lengthSquared() > 1e-6) d.normalize().multiply(mob == null ? 0 : Math.max(MOB, caught.getFirst().getWidth() / 2 + .45));
        return at.clone().add(d).toLocation(p.getWorld());
    }

    private static Vector middle(LivingEntity e) {
        return e.getLocation().add(0, e.getHeight() * .55, 0).toVector();
    }

    /** It bit {@code mobs} (the first one; the others come along in Eclipse Form), flying along {@code dir}. */
    public void mobs(List<LivingEntity> mobs, Vector dir) {
        caught.addAll(mobs);
        turnIn(1);
        for (int i = 0; i < mobs.size(); i++) {
            LivingEntity e = mobs.get(i);
            double k = Math.clamp(e.getWidth() / .6, .5, 3);
            wraps.add(fx.draw((i == 0 ? "hook_wrap" : "hook_wrap_small") + f, e.getLocation(), k, 0, ScytheFx.ALL, 0, p));
            if (i > 0) {
                Location at = middle(mobs.getFirst()).toLocation(e.getWorld());
                int n = aim(at, middle(e), 0);
                sides.add(fx.draw("hook_side_e", at, 1, n, ScytheFx.ALL, 0, p));
            }
        }
        Vector m = middle(mobs.getFirst());
        bite(m.subtract(dir.clone().multiply(mobs.getFirst().getWidth() / 2)), dir);
    }

    /** It bit a wall at {@code point}. */
    public void wall(Vector point, Vector dir) {
        wall = point.clone().subtract(dir.clone().multiply(WALL));
        turnIn(2);
        bite(point, dir);
    }

    private void turnIn(int phase) {
        this.phase = phase;
        in = true;
        Vector mob = caught.isEmpty() ? null : middle(caught.getFirst());
        for (int v = 0; v < 2; v++) {
            if (chain[v] != null) chain[v].end();
            Location src = source(v), hub = hub(mob, src.toVector());
            int n = aim(hub, src.toVector(), phase);
            chain[v] = fx.draw("hook_in" + f, hub, 1, n, who.get(v), 0, p);
        }
    }

    private void bite(Vector at, Vector dir) {
        Location l = at.toLocation(p.getWorld());
        l.setYaw(VoidFx.yaw(dir));
        fx.draw("hook_bite" + f, l, 1, 8);
    }

    /** Nothing there: the chain comes back and crumbles. */
    public void miss() {
        finish(3, 5);
    }

    public void letGo() {
        if (phase == 3 || phase == 4) return;
        finish(in ? 4 : 3, in ? 4 : 5);
        if (in && chain[0] != null) bite(chain[0].at().toVector(), p.getLocation().getDirection());
    }

    private void finish(int phase, int ticks) {
        this.phase = phase;
        for (int v = 0; v < 2; v++) {
            if (chain[v] == null) continue;
            Location at = chain[v].at();
            chain[v].variant(aim(at, in ? source(v).toVector() : goal, phase));
            chain[v].endIn(ticks);
        }
        wraps.forEach(ScytheFx.Drawn::end);
        sides.forEach(ScytheFx.Drawn::end);
    }

    public void end() {
        for (ScytheFx.Drawn d : chain) if (d != null) d.end();
        wraps.forEach(ScytheFx.Drawn::end);
        sides.forEach(ScytheFx.Drawn::end);
    }
}
