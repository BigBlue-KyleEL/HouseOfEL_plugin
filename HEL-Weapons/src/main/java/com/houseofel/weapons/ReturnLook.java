package com.houseofel.weapons;

import com.houseofel.weapons.engine.EchoPath;
import com.houseofel.weapons.engine.LeekClip;
import com.houseofel.weapons.engine.ScytheSkill;
import com.houseofel.weapons.fx.LeekFx;
import com.houseofel.weapons.fx.ScytheFx;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What Return to 39 s Ago looks like (film 6). Where he is put back he un-falls: a clock runs backwards, 39 notes fly home,
 * and Quaver, who was left behind, comes in late. Where the hit landed, an echo of him runs back the way he really came.
 * Only looks: {@link ReturnTo39} says what happens.
 */
final class ReturnLook {
    /** The tick on which Quaver comes flying in. */
    static final int BIRD_BACK = 30;
    private static final int EVERY = 2;

    /** One echo on its way: it belongs to the place, not to him (he may be in another world by now). */
    private final class Echo {
        final Location at;
        final EchoPath path;
        final List<ScytheFx.Drawn> copies = new ArrayList<>();
        Location tail;
        int age;

        Echo(Location at, EchoPath path) {
            this.at = at;
            this.path = path;
            boolean stood = path.stood();
            fx.number("leek_39", () -> at.clone(), ScytheFx.ALL, null);
            fx.follow("leek_died", () -> at, ScytheFx.ALL, fx.ticks("leek_died"), null);
            for (int i = 0; i < (stood ? 1 : EchoPath.COPIES); i++)
                copies.add(fx.fx().draw("leek_echo", place(0, i), ScytheFx.BODY, ScytheSkill.rig(1 + i + (stood ? 5 : 0), 0, 0), ScytheFx.ALL, EchoPath.TICKS, null));
        }

        Location place(int k, int i) {
            EchoPath.Spot s = path.at(EchoPath.ago(k, i));
            return s == null ? at.clone() : new Location(at.getWorld(), s.x(), s.y(), s.z(), s.yaw(), 0);
        }

        boolean tick() {
            age++;
            if (age >= EchoPath.TICKS) return false;
            for (int i = 0; i < copies.size(); i++) if (!copies.get(i).gone()) copies.get(i).move(place(age, i));
            if (age % EVERY == 0) tail();
            return true;
        }

        /** The stave it runs along, a piece at a time. */
        void tail() {
            Location now = place(age, 0).add(0, .94, 0), was = tail;
            tail = now;
            if (was == null) return;
            double dx = was.getX() - now.getX(), dy = was.getY() - now.getY(), dz = was.getZ() - now.getZ(), flat = Math.hypot(dx, dz), length = Math.sqrt(flat * flat + dy * dy);
            if (length < .2 || length > 12) return;
            Location l = now.clone();
            l.setYaw((float) Math.toDegrees(Math.atan2(dx, -dz)));             // a piece hangs behind where it points: back to the hit
            fx.fx().draw("leek_tail", l, 1, ScytheSkill.rig(1 + 2 + 3 * (age / EVERY % 2), Math.toDegrees(Math.atan2(dy, flat)), length), ScytheFx.ALL,
                    com.houseofel.weapons.engine.SonicHop.TAIL_TICKS[2], null);
        }
    }

    private final LeekFx fx;
    private final LeekPose pose;
    private final Map<UUID, EchoPath> paths = new HashMap<>();
    private final Map<UUID, UUID> worlds = new HashMap<>();
    private final List<Echo> echoes = new ArrayList<>();

    ReturnLook(Plugin plugin, LeekFx fx, LeekPose pose) {
        this.fx = fx;
        this.pose = pose;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    private void tick() {
        paths.keySet().removeIf(id -> {
            Player p = Bukkit.getPlayer(id);
            return p == null || !pose.on(p);
        });
        worlds.keySet().retainAll(paths.keySet());
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!pose.on(p)) continue;
            EchoPath path = paths.computeIfAbsent(p.getUniqueId(), k -> new EchoPath());
            if (!p.getWorld().getUID().equals(worlds.put(p.getUniqueId(), p.getWorld().getUID()))) path.clear();
            Location l = p.getLocation();
            path.add(l.getX(), l.getY(), l.getZ(), l.getYaw());
        }
        echoes.removeIf(e -> !e.tick());
    }

    /** The hit has just landed at {@code from}; he stands where he was 39 seconds ago. */
    void back(Player p, Location from) {
        EchoPath path = paths.get(p.getUniqueId());
        Location there = flat(from);
        echoes.add(new Echo(there, path == null ? new EchoPath() : path.copy()));
        if (path != null) path.clear();
        Location home = flat(p.getLocation());
        fx.follow("leek_return", () -> home, ScytheFx.except(p), fx.ticks("leek_return"), p);
        fx.follow("leek_return_me", () -> home, ScytheFx.only(p), fx.ticks("leek_return_me"), p);
        fx.sign(p, "leek_sign");
        if (!LeekPose.flat(p)) pose.play(p, LeekClip.RETURN_39);
    }

    /** leek-show: as if he had come running and been hit seven blocks to his right. */
    void show(Player p) {
        Location from = ScytheFx.place(flat(p.getLocation()), 112, 0, 0, 1, p.getLocation().getYaw());
        org.bukkit.util.Vector way = from.getDirection().multiply(.28);
        EchoPath path = new EchoPath();
        for (int i = 79; i >= 0; i--) path.add(from.getX() - way.getX() * i, from.getY(), from.getZ() - way.getZ() * i, from.getYaw());
        paths.put(p.getUniqueId(), path);
        back(p, from);
    }

    static Location flat(Location l) {
        Location f = l.clone();
        f.setPitch(0);
        return f;
    }

    /** Quaver is not with him yet. */
    static boolean alone(LeekPose pose, Player p) {
        return pose.playing(p) == LeekClip.RETURN_39 && pose.ticks(p) < BIRD_BACK;
    }

    int count() {
        return echoes.size();
    }
}
