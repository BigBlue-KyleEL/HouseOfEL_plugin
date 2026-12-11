package com.houseofel.weapons;

import com.houseofel.weapons.fx.BedrockFx;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;

/**
 * Hidden feature: <b>Reaper's Tally</b> (kit 2026-10-12): night kills drop bonus XP. A hostile mob she kills while
 * holding the scythe at night (world time 13000-23000) drops bonus-share more XP (at least +1), with a small crimson
 * pixel burst where it fell (the Veil Step burst) so the tally can be noticed.
 */
public final class ReapersTally implements Listener {
    public record Settings(boolean enabled, double bonus, long nightFrom, long nightTo) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true), c.getDouble("bonus", 0.5), c.getLong("night-from", 13000),
                    c.getLong("night-to", 23000));
        }
    }

    private final Settings s;
    private final WeaponItems items;
    private final String scytheId;
    private final double viewRange;
    private long tallied;

    public ReapersTally(Settings settings, WeaponItems items, String scytheId, double viewRange) {
        this.s = settings;
        this.items = items;
        this.scytheId = scytheId;
        this.viewRange = viewRange;
    }

    public Settings settings() {
        return s;
    }

    /** The XP a night kill drops. */
    static int withBonus(int xp, double bonus) {
        return xp + Math.max(1, (int) Math.round(xp * bonus));
    }

    boolean night(World w) {
        long t = Math.floorMod(w.getTime(), 24000L);
        return w.getEnvironment() == World.Environment.NORMAL && t >= s.nightFrom() && t <= s.nightTo();
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (!s.enabled() || killer == null || !(event.getEntity() instanceof Enemy) || !night(event.getEntity().getWorld())) return;
        if (items.held(killer).filter(h -> h.weapon().id().equals(scytheId)).isEmpty()) return;
        event.setDroppedExp(withBonus(event.getDroppedExp(), s.bonus()));
        BedrockFx.particle(event.getEntity().getLocation().add(0, 0.6, 0), "hel_weapons:veil_burst", viewRange);
        tallied++;
    }
}
