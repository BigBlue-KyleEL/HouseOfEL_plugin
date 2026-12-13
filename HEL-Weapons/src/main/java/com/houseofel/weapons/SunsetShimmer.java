package com.houseofel.weapons;

import com.houseofel.weapons.engine.BubbleRules;
import com.houseofel.weapons.fx.BubbleFx;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.util.Vector;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Hidden feature: <b>Sunset Shimmer</b> (kit 2026-10-12; Style Guide 2026-11-05: no glow or emissive). At in-game
 * sunset every bubble of hers - stream, Big Bubble, shields, carries - switches to the warmer band ramp (the "s" sheets
 * in make_bubble_fx.py), and a few small sparks blink on / off around them. The purple full-feed bubble stays purple.
 */
public final class SunsetShimmer implements BubbleStream.Hooks {
    public record Settings(boolean enabled, long from, long to, double sparkChance) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true), c.getLong("from-time", 11800), c.getLong("to-time", 13800),
                    c.getDouble("spark-chance", 0.35));
        }
    }

    private final Settings s;
    private final BubbleFx fx;
    /** narashi-test: force sunset on / off (null = use the world's time). */
    Boolean forced;

    public SunsetShimmer(Settings settings, BubbleFx fx) {
        this.s = settings;
        this.fx = fx;
    }

    boolean active(World w) {
        if (!s.enabled()) return false;
        if (forced != null) return forced;
        return w.getEnvironment() == World.Environment.NORMAL && BubbleRules.sunset(w.getTime(), s.from(), s.to());
    }

    @Override
    public BubbleFx.Pal palette(World w) {
        return active(w) ? BubbleFx.Pal.S : BubbleFx.Pal.N;
    }

    @Override
    public void decorate(World w, Vector at) {
        // round 3 (Kyle 2026-12-13: "not noticeable ... add golden glitters"): every bubble trails gold glitter
        if (active(w) && ThreadLocalRandom.current().nextDouble() < s.sparkChance()) fx.sparks(w, at, 2, 0.35);
    }

    @Override
    public void decorateBig(World w, Vector at, double radius) {
        if (active(w)) fx.sparks(w, at, 8, radius * 1.1);
    }
}
