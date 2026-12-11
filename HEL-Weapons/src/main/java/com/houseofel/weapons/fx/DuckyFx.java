package com.houseofel.weapons.fx;

import com.houseofel.weapons.PlatformService;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.Map;

/**
 * ducky's effects (Claude Duet 2026-12-11), Miku teal on the Style Guide structure (white-hot highlight, turquoise body,
 * deep teal depths), crisp pixels. Bedrock viewers: pack particles hel_weapons:note / chop_ring / pop_teal (shared chunk
 * particle); Java viewers (ducky himself is on Java): the vanilla note particle in turquoise + crisp dust, sent only to
 * Java players. Chunks go through {@link BubbleFx#chunks} (sheet "teal").
 */
public final class DuckyFx {
    /** Vanilla note colour: 9 / 24 (turquoise; and a 9 for the Mi-Ku joke). */
    private static final double NOTE_COLOUR = 9 / 24.0;
    public static final Color TEAL = Color.fromRGB(57, 197, 187), TEAL_HI = Color.fromRGB(134, 238, 226),
            WHITE = Color.fromRGB(250, 255, 254), TEAL_DK = Color.fromRGB(18, 120, 120);

    private final PlatformService platforms;
    private final BubbleFx chunks;
    private final double viewRange;

    public DuckyFx(PlatformService platforms, BubbleFx chunks, double viewRange) {
        this.platforms = platforms;
        this.chunks = chunks;
        this.viewRange = viewRange;
    }

    /** A flying note at {@code pos} moving {@code perTick} blocks along unit {@code dir}; size = half size in blocks. */
    public void note(World w, Vector pos, Vector dir, double perTick, double size, double life) {
        Location at = pos.toLocation(w);
        BedrockFx.particleVars(at, "hel_weapons:note", viewRange, Map.of("dx", dir.getX(), "dy", dir.getY(),
                "dz", dir.getZ(), "spd", perTick * 20, "size", size, "life", life));
        for (Player v : java(at)) {
            v.spawnParticle(Particle.NOTE, at, 0, NOTE_COLOUR, 0, 0, 1, null, true);
            v.spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, new Particle.DustOptions(TEAL_HI, 0.7f), true);
        }
    }

    /** A burst of notes (Encore). */
    public void noteBurst(World w, Vector pos, int n, double r) {
        Location at = pos.toLocation(w);
        for (int i = 0; i < Math.min(n, 12); i++) {
            double a = i * Math.PI * 2 / Math.min(n, 12);
            Vector d = new Vector(Math.cos(a), 0.35, Math.sin(a)).normalize();
            note(w, pos, d, r / 8, 0.45, 0.4);
        }
        for (Player v : java(at)) v.spawnParticle(Particle.NOTE, at, n, r * 0.5, r * 0.4, r * 0.5, 1, null, true);
    }

    public void chunks(World w, Vector pos, int n, double r, double spd, double px, double life, double g) {
        chunks.chunks(w, pos, "teal", n, r, spd, px, life, g);
    }

    /** The Chop's shockwave: teal pixels racing out over the ground to radius r. */
    public void ring(World w, Vector pos, double r) {
        Location at = pos.toLocation(w);
        BedrockFx.particleVars(at, "hel_weapons:chop_ring", viewRange, Map.of("r", r));
        for (Player v : java(at)) {
            for (int i = 0; i < 32; i++) {
                double a = i * Math.PI / 16;
                v.spawnParticle(Particle.DUST, at.clone().add(Math.cos(a) * r, 0.1, Math.sin(a) * r), 1, 0, 0, 0, 0,
                        new Particle.DustOptions(i % 2 == 0 ? TEAL_HI : TEAL, 1.4f), true);
            }
        }
    }

    /** Crisp teal dust around a point (channel glow build-up, stance), Java viewers; Bedrock gets chunks instead. */
    public void dust(World w, Vector pos, int n, double r, Color c, float size) {
        Location at = pos.toLocation(w);
        for (Player v : java(at)) v.spawnParticle(Particle.DUST, at, n, r, r, r, 0, new Particle.DustOptions(c, size), true);
    }

    private java.util.List<Player> java(Location at) {
        java.util.List<Player> out = new java.util.ArrayList<>(2);
        for (Player v : at.getWorld().getPlayers()) {
            if (!platforms.isBedrock(v) && v.getLocation().distanceSquared(at) <= viewRange * viewRange) out.add(v);
        }
        return out;
    }
}
