package com.houseofel.weapons;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Sniffer;
import org.bukkit.inventory.ItemStack;
import org.bukkit.loot.LootContext;
import org.bukkit.loot.LootTables;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Sniffer Snack Wind (hidden): a Sniffer hit by her tap digs sooner. The game keeps a Sniffer's dig wait inside its
 * AI where no server API reaches, so "sooner" is done directly: if it can dig where it stands (vanilla's own check),
 * it starts digging right away and, after the vanilla dig time, turns up one find from the vanilla sniffer-digging loot
 * table, then goes back to its normal life. Where it can't dig, it only sniffs the air (a puff, no cooldown used).
 * Per-Sniffer cooldown ~60 s, so it can't be spammed.
 */
public final class KyutiSniffer implements Kyuti.Hooks {
    public record Settings(boolean enabled, long cooldownMs, int digTicks) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true), Math.round(c.getDouble("cooldown-seconds", 60) * 1000),
                    c.getInt("dig-ticks", 120));
        }
    }

    private final Kyuti kit;
    private final Settings s;
    private final Map<UUID, Long> cooldown = new HashMap<>();
    private long digs;

    public KyutiSniffer(Kyuti kit, Settings settings) {
        this.kit = kit;
        this.s = settings;
    }

    public Settings settings() {
        return s;
    }

    @Override
    public void touchedPassive(Player p, LivingEntity mob) {
        if (s.enabled() && mob instanceof Sniffer sniffer) snack(sniffer, p);
    }

    /** @return "dig" (started digging), "cooldown", or "sniff" (can't dig here) */
    public String snack(Sniffer sniffer) {
        return snack(sniffer, null);
    }

    /** ... for {@code her}, who watches it dig and is glad of what it finds. */
    String snack(Sniffer sniffer, Player her) {
        long now = System.currentTimeMillis();
        Long until = cooldown.get(sniffer.getUniqueId());
        if (until != null && now < until) return "cooldown";
        kit.fx().at("poke", nose(sniffer));
        if (!sniffer.canDig()) {
            sniffer.setState(Sniffer.State.SNIFFING);
            return "sniff";
        }
        cooldown.put(sniffer.getUniqueId(), now + s.cooldownMs());
        sniffer.setState(Sniffer.State.DIGGING);
        digs++;
        kit.pose().later(her, "peek");
        Location hole = nose(sniffer);
        boolean[] digging = {true};
        float way = sniffer.getLocation().getYaw();
        // it was only told to look as if it digs: its own mind would walk on and look about
        Bukkit.getScheduler().runTaskTimer(kit.plugin(), task -> {
            if (!digging[0] || !sniffer.isValid()) task.cancel();
            else {
                sniffer.getPathfinder().stopPathfinding();
                sniffer.setRotation(way, 0);
                sniffer.setBodyYaw(way);
            }
        }, 1L, 1L);
        Bukkit.getScheduler().runTaskLater(kit.plugin(), () -> kit.fx().wind("digwind", null, hole, () -> digging[0] && sniffer.isValid()), 14L);
        for (int t = 30; t < s.digTicks() - 8; t += 14) {
            boolean again = t == 72;        // the clip is 70 ticks long, the dig 120
            Bukkit.getScheduler().runTaskLater(kit.plugin(), () -> {
                if (!sniffer.isValid()) return;
                kit.fx().at("digdirt", nose(sniffer));
                if (again && her != null && her.getLocation().distanceSquared(hole) < 100) kit.pose().later(her, "peek");
            }, t);
        }
        Bukkit.getScheduler().runTaskLater(kit.plugin(), () -> {
            digging[0] = false;
            if (!sniffer.isValid() || sniffer.isDead()) return;
            kit.fx().at("find", nose(sniffer));
            if (her != null && her.getWorld() == hole.getWorld() && her.getLocation().distanceSquared(hole) < 100) kit.pose().later(her, "cheer");
            Location at = sniffer.getLocation().add(sniffer.getLocation().getDirection().setY(0).normalize().multiply(1.2)).add(0, 0.3, 0);
            var table = LootTables.SNIFFER_DIGGING.getLootTable();
            if (table != null) {
                for (ItemStack it : table.populateLoot(ThreadLocalRandom.current(), new LootContext.Builder(at).lootedEntity(sniffer).build())) {
                    sniffer.getWorld().dropItemNaturally(at, it);
                }
            }
            sniffer.setState(Sniffer.State.RISING);
            Bukkit.getScheduler().runTaskLater(kit.plugin(), () -> {
                if (sniffer.isValid() && sniffer.getState() == Sniffer.State.RISING) sniffer.setState(Sniffer.State.IDLING);
            }, 20L);
        }, s.digTicks());
        return "dig";
    }

    /** The ground under its nose. */
    private static Location nose(Sniffer sniffer) {
        Location l = sniffer.getLocation();
        l.setPitch(0);
        return l.add(l.getDirection().multiply(1.7)).add(0, 0.02, 0);
    }

    public long digs() {
        return digs;
    }
}
