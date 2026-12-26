package com.houseofel.weapons;

import com.houseofel.weapons.engine.KyutiRules;
import com.houseofel.weapons.fx.KyutiFx;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Sunset Kite (hidden, cosmetic only): once per in-game sunset, while she holds the staff (overworld), a small kite flies for
 * ~10 s high up and in front of her (7.4 blocks up, 3.9 ahead of where she looked when it left, 2.1 to her left; Kyle 2026-12-24)
 * on a line to the staff. No gameplay effect. The path is {@link KyutiRules#kite}. Put the staff away and it comes down.
 */
public final class KyutiKite implements Listener {
    public record Settings(boolean enabled, long fromTime, long toTime, int ticks) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true), c.getLong("from-time", 12000), c.getLong("to-time", 13000),
                    (int) Math.round(c.getDouble("seconds", 10) * 20));
        }
    }

    /** Her clip begins; the kite leaves her hand on its 11th tick. The clip in which it comes home begins this long after that. */
    private static final int LEAVES = 11, HOME = 169;

    private static final class Kite {
        final Player her;
        final World world;
        /** -LEAVES .. 0: she winds up. */
        int age = -LEAVES;
        KyutiFx.Kite look;

        Kite(Player her) {
            this.her = her;
            world = her.getWorld();
        }

        void end(boolean early) {
            if (look != null) look.end(early);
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
            boolean here = p == k.her && p != null && !p.isDead() && p.getWorld() == k.world && kit.holdsStaff(p);
            if (!here || ++k.age > s.ticks() + 3) {
                k.end(!here);
                kit.pose().drop(k.her, "kite");
                it.remove();
                continue;
            }
            if (k.age < 0) continue;
            if (k.age == 0) k.look = kit.fx().kite(p);
            if (k.age < HOME) kit.pose().keep(p, "kite", 3);
            else if (k.age == HOME) {
                kit.pose().drop(p, "kite");
                if ("kite".equals(kit.pose().current(p))) kit.pose().play(p, "kite_end");
            }
            k.look.tick(k.age, kit.pose().wheel(p));
        }
    }

    /** Flies her kite now (also a manual trigger). */
    public void fly(Player p) {
        Kite old = kites.remove(p.getUniqueId());
        if (old != null) old.end(true);
        kites.put(p.getUniqueId(), new Kite(p));
        flown++;
        kit.pose().play(p, "kite_launch");
        p.getWorld().playSound(p.getLocation(), "entity.breeze.idle_air", 0.4f, 1.7f);
    }

    public boolean flying(Player p) {
        return kites.containsKey(p.getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Kite k = kites.remove(event.getPlayer().getUniqueId());
        if (k != null) k.end(true);
    }

    public void clear() {
        kites.values().forEach(k -> k.end(true));
        kites.clear();
    }

    public long flown() {
        return flown;
    }
}
