package com.houseofel.weapons;

import com.houseofel.weapons.engine.KyutiRules;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Sheep;
import org.bukkit.inventory.ItemStack;

/**
 * Shepherd's Breeze (hidden): while the staff is in her main hand, sheep within ~12 walk toward her and stop ~2 blocks
 * away (config {@code herding-mode}: always / out-of-combat / crouch; default always). Leashed sheep are left alone.
 * Her tap (a gust) on a sheep that can be sheared shears it by the vanilla rules (its wool regrows normally) and drops
 * 1 extra wool of the same colour.
 */
public final class KyutiShepherd implements Kyuti.Hooks {
    public record Settings(boolean enabled, KyutiRules.Herding mode, double radius, double stop, double speed, int extraWool) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true), KyutiRules.Herding.parse(c.getString("herding-mode", "always")),
                    c.getDouble("radius", 12), c.getDouble("stop-distance", 2), c.getDouble("speed", 1.0),
                    c.getInt("extra-wool", 1));
        }
    }

    private final Kyuti kit;
    private final Settings s;
    private long sheared, herdSteps;
    /** When she last beckoned; until when a sheep walks (server ticks). */
    private final java.util.Map<java.util.UUID, Long> beckoned = new java.util.HashMap<>(), walking = new java.util.HashMap<>();

    public KyutiShepherd(Kyuti kit, Settings settings) {
        this.kit = kit;
        this.s = settings;
        Bukkit.getScheduler().runTaskTimer(kit.plugin(), this::herd, 13L, 10L);
        Bukkit.getScheduler().runTaskTimer(kit.plugin(), () -> {
            walking.values().removeIf(t -> t + 40 < Bukkit.getCurrentTick());   // a sheep that is gone
            beckoned.values().removeIf(t -> t + 1200 < Bukkit.getCurrentTick());
        }, 200L, 200L);
    }

    public Settings settings() {
        return s;
    }

    private void herd() {
        if (!s.enabled()) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!kit.holdsStaff(p) || !KyutiRules.herding(s.mode(), kit.fightOn(p), p.isSneaking())) continue;
            double r = s.radius();
            for (Entity e : p.getNearbyEntities(r, r, r)) {
                if (!(e instanceof Sheep sheep) || sheep.isLeashed() || sheep.isInsideVehicle()) continue;
                if (herdStep(sheep, p.getLocation())) follows(p, sheep);
            }
        }
    }

    /** A sheep sets out: her crook draws a circle (once a minute at most), and a thread of wind walks behind it. */
    private void follows(Player p, Sheep sheep) {
        long now = Bukkit.getCurrentTick();
        Long last = beckoned.get(p.getUniqueId());
        if (last == null || now - last > 1200) {
            beckoned.put(p.getUniqueId(), now);
            kit.pose().later(p, "herd");
        }
        Long until = walking.put(sheep.getUniqueId(), now + 14);
        if (until != null) return;
        if (walking.size() > 6) {
            walking.remove(sheep.getUniqueId());
            return;
        }
        kit.fx().with("sheepwind", sheep, com.houseofel.weapons.fx.ScytheFx.ALL, () -> {
            boolean on = walking.getOrDefault(sheep.getUniqueId(), 0L) >= Bukkit.getCurrentTick();
            if (!on) walking.remove(sheep.getUniqueId());
            return on;
        });
    }

    /** One herding step for a sheep toward {@code to}. @return true when it was sent walking */
    public boolean herdStep(Sheep sheep, org.bukkit.Location to) {
        double d = sheep.getLocation().distance(to);
        if (KyutiRules.sheepWalks(d, s.radius(), s.stop())) {
            sheep.getPathfinder().moveTo(to, s.speed());
            herdSteps++;
            return true;
        }
        if (d <= s.stop()) sheep.getPathfinder().stopPathfinding();
        return false;
    }

    @Override
    public void touchedPassive(Player p, LivingEntity mob) {
        if (s.enabled() && mob instanceof Sheep sheep) shear(sheep);
    }

    /** Shears it if it can be (vanilla drops + 1 extra wool of its colour). @return true when sheared */
    public boolean shear(Sheep sheep) {
        if (!sheep.readyToBeSheared()) return false;
        sheep.shear();
        if (s.extraWool() > 0 && sheep.getColor() != null) {
            Material wool = Material.matchMaterial(KyutiRules.woolFor(sheep.getColor().name()));
            if (wool != null) sheep.getWorld().dropItemNaturally(sheep.getLocation().add(0, 0.6, 0), new ItemStack(wool, s.extraWool()));
        }
        kit.fx().at("shear", sheep.getLocation());
        sheared++;
        return true;
    }

    public String describe() {
        return sheared + " sheared, " + herdSteps + " herding steps";
    }
}
