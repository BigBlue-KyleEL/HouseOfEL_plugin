package com.houseofel.weapons;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Hidden feature: <b>Leek Pearl</b> (kit 2026-10-11, his own fallback idea as an easter egg): sneak + right click in Leek
 * Mode throws the leek like an Ender Pearl (a real pearl that looks like his leek; normal pearl landing), cooldown.
 */
public final class LeekPearl {
    public record Settings(boolean enabled, long cooldownMs, double speed) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true), c.getLong("cooldown-ms", 9000), c.getDouble("speed", 1.5));
        }
    }

    private final Settings s;
    private final PearlLook fx;
    private final Map<UUID, Long> cooldown = new HashMap<>();

    public LeekPearl(Settings settings, DuckyLeek leek, PearlLook look) {
        this.s = settings;
        this.fx = look;
        leek.on(DuckyLeek.LEEK, "use", (p, sneaking) -> {
            if (sneaking) leek.leek(p).ifPresent(h -> toss(p, h.stack()));
        });
    }

    private void toss(Player p, org.bukkit.inventory.ItemStack look) {
        if (!s.enabled()) return;
        long now = System.currentTimeMillis();
        Long cd = cooldown.get(p.getUniqueId());
        if (cd != null && now < cd) return;
        cooldown.put(p.getUniqueId(), now + s.cooldownMs());
        launch(p, look);
    }

    void launch(Player p, org.bukkit.inventory.ItemStack look) {
        EnderPearl pearl = p.launchProjectile(EnderPearl.class, p.getEyeLocation().getDirection().multiply(s.speed()));
        pearl.setItem(look.clone());   // the V2 look flies in its place, see PearlLook
        fx.thrown(p, pearl);
        p.getWorld().playSound(p.getLocation(), "entity.ender_pearl.throw", 0.8f, 1.39f);
    }
}
