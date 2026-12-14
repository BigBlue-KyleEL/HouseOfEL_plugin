package com.houseofel.weapons;

import com.houseofel.weapons.engine.KyutiRules;
import com.houseofel.weapons.fx.KyutiFx;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Sunset Kite (hidden, cosmetic only): once per in-game sunset, while she holds the staff (overworld), a small kite
 * floats above her for ~10 s, bobbing on the wind. No gameplay effect. Bedrock: the pack's kite sprite; Java: an
 * item_display that always faces the viewer.
 */
public final class KyutiKite implements Listener {
    public record Settings(boolean enabled, long fromTime, long toTime, int ticks, double height) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true), c.getLong("from-time", 12000), c.getLong("to-time", 13000),
                    (int) Math.round(c.getDouble("seconds", 10) * 20), c.getDouble("height", 2.6));
        }
    }

    private final class Kite {
        final KyutiFx.Piece java;
        int age;

        Kite(Location at) {
            java = kit.fx().piece(at, null, "kyuti_kite", 0.6, new Vector3f(0, 1, 0), 0).billboard();
        }
    }

    private final Kyuti kit;
    private final Settings s;
    private final Map<UUID, Long> flownOnDay = new HashMap<>();
    private final Map<UUID, Kite> kites = new HashMap<>();
    private long flown, ticks;

    public KyutiKite(Kyuti kit, Settings settings) {
        this.kit = kit;
        this.s = settings;
        Bukkit.getScheduler().runTaskTimer(kit.plugin(), this::tick, 1L, 1L);
    }

    public Settings settings() {
        return s;
    }

    private void tick() {
        ticks++;
        if (!s.enabled()) return;
        if (ticks % 20 == 0) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                World w = p.getWorld();
                if (kites.containsKey(p.getUniqueId()) || w.getEnvironment() != World.Environment.NORMAL || !kit.holdsStaff(p)) continue;
                if (!KyutiRules.sunset(w.getTime(), s.fromTime(), s.toTime())) continue;
                long day = KyutiRules.day(w.getFullTime());
                Long last = flownOnDay.get(p.getUniqueId());
                if (last != null && last == day) continue;   // once per sunset
                flownOnDay.put(p.getUniqueId(), day);
                fly(p);
            }
        }
        for (Iterator<Map.Entry<UUID, Kite>> it = kites.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Kite> e = it.next();
            Kite k = e.getValue();
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null || ++k.age > s.ticks()) {
                k.java.remove();
                it.remove();
                continue;
            }
            Location at = spot(p, k.age);
            k.java.move(at);
            if (k.age % 2 == 0) kit.fx().kiteSprite(at.getWorld(), at.toVector());
        }
    }

    /** Above and a little behind her, bobbing on the wind. */
    private Location spot(Player p, int age) {
        Location l = p.getLocation();
        org.bukkit.util.Vector back = l.getDirection().setY(0);
        if (back.lengthSquared() < 1e-6) back = new org.bukkit.util.Vector(0, 0, 1);
        back.normalize().multiply(-0.9);
        double bob = Math.sin(age * 0.18) * 0.25, sway = Math.sin(age * 0.07) * 0.35;
        return l.add(back).add(new org.bukkit.util.Vector(-back.getZ() * sway, s.height() + bob, back.getX() * sway));
    }

    /** Flies her kite now (also the self-test / a manual trigger). */
    public void fly(Player p) {
        Kite old = kites.remove(p.getUniqueId());
        if (old != null) old.java.remove();
        kites.put(p.getUniqueId(), new Kite(spot(p, 0)));
        flown++;
        p.getWorld().playSound(p.getLocation(), "entity.breeze.idle_air", 0.4f, 1.7f);
    }

    public boolean flying(Player p) {
        return kites.containsKey(p.getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Kite k = kites.remove(event.getPlayer().getUniqueId());
        if (k != null) k.java.remove();
    }

    public void clear() {
        kites.values().forEach(k -> k.java.remove());
        kites.clear();
    }

    public long flown() {
        return flown;
    }
}
