package com.houseofel.weapons.fx;

import com.houseofel.weapons.engine.KrakenPose;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Kraken's Maw (Kyle 2026-12-19, in this order): water circles in toward the anchor while black goo creeps out of it and
 * its strands stick to every enemy ({@link #stick}); tentacles dripping with black goo
 * rise round the edge at their own times and heights; at the end they all lash into the middle as the damage lands. Art:
 * tools/weapons/make_maw3d.py. Java: item displays posed by {@link KrakenPose}; Bedrock: entities that run the same
 * motion by themselves, so they only need spawning at the start.
 */
public final class MawFx {
    private static final int POSE_TICKS = 5, TURN_TICKS = 10;

    private final AnchorFx fx;
    private final BubbleFx chunks;
    private final Plugin plugin;
    private final Location at;
    private final Location[] foot = new Location[KrakenPose.TENTACLES];
    private final float scale;
    private final List<Entity> java = new ArrayList<>(), bedrock = new ArrayList<>();
    private final ItemDisplay[][] pieces = new ItemDisplay[KrakenPose.TENTACLES][];
    private final ItemDisplay[] goo = new ItemDisplay[KrakenPose.TENTACLES];
    private final int[] gooAge = new int[KrakenPose.TENTACLES];
    private ItemDisplay swirl, core, web;
    private final AnchorFx.Drawn strands;
    /** Since when (tick) each enemy is stuck: the strand shoots out to it first. */
    private final java.util.Map<java.util.UUID, Integer> stuck = new java.util.HashMap<>();
    private static final int MAX_STRANDS = 14, SHOOT = 8;
    private int t;

    MawFx(AnchorFx fx, BubbleFx chunks, Plugin plugin, Location at, double radius) {
        this.fx = fx;
        this.chunks = chunks;
        this.plugin = plugin;
        this.at = ground(at, 8);
        this.strands = fx.drawn();
        this.scale = (float) (radius / (23 / 16.0));   // the swirl model is 23 px in radius
        for (int n = 0; n < foot.length; n++) {
            double a = KrakenPose.angle(n), r = KrakenPose.reach(n);
            foot[n] = ground(this.at.clone().add(Math.cos(a) * r, 2, Math.sin(a) * r), 6);
        }
    }

    /** The top of the ground at or under {@code from}, at most {@code down} blocks lower (else {@code from} itself). */
    private static Location ground(Location from, int down) {
        Location l = from.clone();
        l.setYaw(0);
        l.setPitch(0);
        for (int i = 0; i <= down; i++) {
            var b = from.clone().subtract(0, i, 0).getBlock();
            if (b.isPassable()) continue;
            l.setY(b.getBoundingBox().getMaxY());
            return l;
        }
        return l;
    }

    /** The goo holds these: a strand from the anchor to each of the nearest ones. */
    public void stick(List<org.bukkit.entity.LivingEntity> held) {
        Vector from = at.toVector().add(new Vector(0, 0.7, 0));
        held.sort(Comparator.comparingDouble((org.bukkit.entity.LivingEntity e) -> e.getLocation().distanceSquared(at)));
        List<Vector> to = new ArrayList<>();
        for (var e : held.subList(0, Math.min(MAX_STRANDS, held.size()))) {
            int since = stuck.computeIfAbsent(e.getUniqueId(), k -> {
                at.getWorld().playSound(e.getLocation(), "entity.slime.attack", 1f, 0.5f);
                return t;
            });
            Vector end = e.getLocation().toVector().add(new Vector(0, e.getHeight() * 0.45, 0));
            to.add(from.clone().add(end.subtract(from).multiply(Math.min(1, (t - since + 2) / (double) SHOOT))));
        }
        strands.strands(at.getWorld(), from, to);
    }

    /** Every tick. @return false once it is over. */
    public boolean tick() {
        double now = t / 20.0;
        if (now > KrakenPose.END) {
            remove();
            return false;
        }
        List<Player> j = fx.viewers(at, false), b = fx.viewers(at, true);
        if (t == 0 && !b.isEmpty() && WeaponFxEvent.listened()) {
            bedrock.add(fx.carrier(at.clone().add(0, 0.02, 0), "hel_weapons:maw_swirl", scale, b));
            bedrock.add(fx.carrier(at.clone().add(0, 0.05, 0), "hel_weapons:maw_goo", scale * 0.8, b));
            for (int n = 0; n < foot.length; n++) {
                Location l = foot[n].clone();
                l.setYaw(VoidFx.yaw(at.toVector().subtract(l.toVector())));
                bedrock.add(fx.carrier(l, "hel_weapons:kraken_" + n, KrakenPose.size(n), b));
            }
        }
        if (!j.isEmpty()) java(now);
        for (Entity e : java) for (Player v : j) if (!v.canSee(e)) v.showEntity(plugin, e);
        ooze(now);
        t++;
        return true;
    }

    private void java(double now) {
        boolean over = now >= KrakenPose.SECONDS;
        if (swirl == null) {
            if (over) return;
            swirl = spawn(at.clone().add(0, 0.02, 0), "maw_swirl", new Vector3f(0.1f, 0.1f, 0.1f));
            core = spawn(at.clone().add(0, 0.12, 0), "maw_swirl", new Vector3f(0.1f, 0.1f, 0.1f));
            web = spawn(at.clone().add(0, 0.05, 0), "maw_goo", new Vector3f(0.1f, 0.1f, 0.1f));
        } else if (t % TURN_TICKS == 1) {
            float k = over ? 0.02f : 1, a = (float) Math.toRadians(3.5 * (t + TURN_TICKS));
            move(swirl, new Vector3f(), new Quaternionf().rotateY(a), new Vector3f(scale * k, scale * 0.2f * k, scale * k), TURN_TICKS);
            move(core, new Vector3f(), new Quaternionf().rotateY(a * 1.86f), new Vector3f(scale * 0.45f * k, scale * 0.2f * k, scale * 0.45f * k), TURN_TICKS);
        }
        if (web != null && t % TURN_TICKS == 1) {   // it creeps out for 2 s, then heaves
            float k = over ? 0.02f : 0.8f * scale * (float) Math.min(1, (t + TURN_TICKS) / 40.0) * (t / TURN_TICKS % 2 == 0 ? 1.05f : 0.95f);
            move(web, new Vector3f(), new Quaternionf(), new Vector3f(k, 0.35f * scale * (over ? 0.02f : 1), k), TURN_TICKS);
        }
        boolean lash = now > 6.65 && now < 8.1;
        int every = lash ? 2 : POSE_TICKS;   // few packets while they only sway
        for (int n = 0; n < foot.length; n++) {
            if (now < KrakenPose.start(n) - 0.4) continue;
            float s = (float) KrakenPose.size(n);
            Vector3f size = new Vector3f(s, s, s);
            double dx = at.getX() - foot[n].getX(), dz = at.getZ() - foot[n].getZ();
            if (pieces[n] == null) {
                if (over) continue;
                goo[n] = spawn(foot[n], "kraken_goo", new Vector3f(0.05f, s, 0.05f));
                KrakenPose.Piece[] pose = KrakenPose.at(n, now, dx, dz);
                pieces[n] = new ItemDisplay[pose.length];
                for (int i = 0; i < pose.length; i++) {
                    pieces[n][i] = spawn(foot[n], "kraken_" + i, size);
                    pieces[n][i].setTransformation(new Transformation(pose[i].at(), pose[i].turn(), size, new Quaternionf()));
                }
                continue;
            }
            if (++gooAge[n] == 2) move(goo[n], new Vector3f(), new Quaternionf(), size, 12);
            if (t == (int) Math.round((KrakenPose.SECONDS + 0.6) * 20)) move(goo[n], new Vector3f(), new Quaternionf(), new Vector3f(0.02f, s * 0.2f, 0.02f), 14);
            if ((t + (lash ? 0 : n)) % every != 0) continue;
            KrakenPose.Piece[] pose = KrakenPose.at(n, now + every / 20.0, dx, dz);
            for (int i = 0; i < pose.length; i++) move(pieces[n][i], pose[i].at(), pose[i].turn(), size, every);
        }
    }

    /** Goo drips off them, the ground bubbles, sounds. */
    private void ooze(double now) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int n = 0; n < foot.length; n++) {
            double up = now - KrakenPose.start(n);
            if (Math.abs(up) < 0.02) {
                chunks.chunks(at.getWorld(), foot[n].toVector(), "goo", 22, 0.8, 6, 0.13, 0.6, -10);
                at.getWorld().playSound(foot[n], "block.honey_block.break", 1.6f, 0.5f);
                at.getWorld().playSound(foot[n], "entity.squid.squirt", 1.2f, 0.5f);
            }
            if (up > 1 && now < 7 && (t + n * 3) % 18 == 0) {
                var pose = KrakenPose.at(n, now, at.getX() - foot[n].getX(), at.getZ() - foot[n].getZ());
                Vector3f p = pose[r.nextInt(2, KrakenPose.SEGMENTS)].at();
                chunks.chunks(at.getWorld(), foot[n].toVector().add(new Vector(p.x, p.y - 0.4, p.z)), "goo", 3, 0.3, 0.2, 0.09, 0.8, -9);
            }
        }
        if (t % 30 == 4 && now < 7) at.getWorld().playSound(at, "block.bubble_column.whirlpool_ambient", 1.6f, 0.6f);
        if (t == 135) at.getWorld().playSound(at, "entity.ravager.roar", 1.2f, 0.5f);       // they rear back
        if (t == 155) at.getWorld().playSound(at, "entity.player.attack.sweep", 2f, 0.5f);  // and lash
        if (t == 159) {
            chunks.chunks(at.getWorld(), at.toVector().add(new Vector(0, 0.5, 0)), "goo", 40, 1.6, 9, 0.16, 0.7, -11);
            at.getWorld().playSound(at, "block.slime_block.break", 2f, 0.5f);
        }
        if (t == 160) slam();
        if (t == 165) at.getWorld().playSound(at, "entity.warden.sonic_boom", 1.6f, 0.5f);   // the echo
    }

    /**
     * Six tons of tentacle (Kyle 2026-12-19; he found flying ground blocks too much): water bursts up and the ground cracks
     * along every one of them, a big wave breaks outward, deep sounds.
     */
    private void slam() {
        strands.remove();
        var w = at.getWorld();
        w.playSound(at, "item.mace.smash_ground_heavy", 4f, 0.5f);
        w.playSound(at, "entity.generic.explode", 3f, 0.5f);
        w.playSound(at, "entity.player.splash.high_speed", 3f, 0.5f);
        w.playSound(at, "entity.iron_golem.death", 2f, 0.5f);
        WaveFx.run(fx, plugin, at, 1.25f, WaveFx.SLAM);
        List<Player> viewers = fx.viewers(at, false);
        ThreadLocalRandom r = ThreadLocalRandom.current();
        java.util.Set<Location> cracks = new java.util.HashSet<>();
        for (Location f : foot) {
            Vector along = at.toVector().subtract(f.toVector());
            for (int i = 1; i <= 4; i++) {
                Location spot = ground(f.clone().add(along.clone().multiply(i / 5.0)).add(0, 2, 0), 5);
                chunks.chunks(w, spot.toVector().add(new Vector(0, 0.2, 0)), i % 2 == 0 ? "foam" : "abyss", 9, 0.5, 7, 0.13, 0.9, -13);
                for (Player v : viewers) v.spawnParticle(org.bukkit.Particle.SPLASH, spot.clone().add(0, 0.3, 0), 30, 0.7, 0.3, 0.7, 0.4);
                for (int n = 0; n < 3; n++) {
                    var block = spot.clone().add(r.nextInt(-1, 2), -0.5, r.nextInt(-1, 2)).getBlock();
                    if (block.getType().isOccluding()) cracks.add(block.getLocation());
                }
            }
        }
        crack(cracks, true);
        org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> crack(cracks, false), 60);
    }

    /** The game's own breaking cracks on these blocks, only drawn (nothing breaks). */
    private void crack(java.util.Set<Location> blocks, boolean on) {
        List<Player> all = new ArrayList<>(fx.viewers(at, false));
        all.addAll(fx.viewers(at, true));
        int id = -770000;
        for (Location l : blocks) {
            id--;
            for (Player v : all) v.sendBlockDamage(l, on ? 0.45f + 0.15f * (-id % 4) : 0, id);
        }
    }

    private ItemDisplay spawn(Location l, String model, Vector3f size) {
        ItemDisplay d = fx.display(l, "hel_weapons:fx/" + model, 0);
        d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), size, new Quaternionf()));
        d.setViewRange(3);
        d.setBrightness(new Display.Brightness(8, 15));
        java.add(d);
        return d;
    }

    private static void move(ItemDisplay d, Vector3f to, Quaternionf turn, Vector3f size, int ticks) {
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(ticks);
        d.setTransformation(new Transformation(to, turn, size, new Quaternionf()));
    }

    public void remove() {
        strands.remove();
        java.forEach(Entity::remove);
        java.clear();
        bedrock.forEach(AnchorFx::endCarrier);
        bedrock.clear();
    }
}
