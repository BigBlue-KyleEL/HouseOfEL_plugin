package com.houseofel.weapons;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

/**
 * Hidden feature: <b>Creeper Scare</b> (kit 2026-10-12; vanilla creepers already fear cats, her animal pick). While she
 * carries the staff, creepers within radius of her will not target her, drop any target they have (which also stops a
 * fuse that was started by approaching), and run away from her, like they run from a cat.
 */
public final class CreeperScare implements Listener {
    public record Settings(boolean enabled, double radius, double fleeDistance, double fleeSpeed) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true), c.getDouble("radius", 10), c.getDouble("flee-distance", 10),
                    c.getDouble("flee-speed", 1.3));
        }
    }

    private final Settings s;
    private final WeaponItems items;
    private final String staffId;
    private long scared;

    public CreeperScare(Plugin plugin, Settings settings, WeaponItems items, String staffId) {
        this.s = settings;
        this.items = items;
        this.staffId = staffId;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 10L, 10L);
    }

    private StaffPose pose;
    private Location last;
    /** Told when she says boo: she, and where a creeper stands. */
    private java.util.function.BiConsumer<Player, Location> boo = (p, at) -> { };

    void onBoo(java.util.function.BiConsumer<Player, Location> listener) {
        boo = listener;
    }

    void pose(StaffPose pose) {
        this.pose = pose;
    }

    public Settings settings() {
        return s;
    }

    private boolean carriesStaff(Player p) {
        for (ItemStack it : p.getInventory().getContents()) {
            if (it != null && items.read(it).map(h -> h.weapon().id().equals(staffId)).orElse(false)) return true;
        }
        return false;
    }

    private void tick() {
        if (!s.enabled()) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.isDead() && carriesStaff(p) && scareAround(p.getLocation()) > 0 && pose != null && pose.boo(p)) boo.accept(p, last);
        }
    }

    /** Every creeper within radius of {@code source}: no target, and off it runs. @return how many. */
    int scareAround(Location source) {
        int n = 0;
        double r = s.radius();
        for (Entity e : source.getWorld().getNearbyEntities(source, r, r, r)) {
            if (!(e instanceof Creeper c) || c.isDead() || c.getLocation().distanceSquared(source) > r * r) continue;
            if (c.getTarget() != null) c.setTarget(null);
            Vector away = c.getLocation().toVector().subtract(source.toVector()).setY(0);
            if (away.lengthSquared() < 1e-4) away = new Vector(1, 0, 0);
            Location to = c.getLocation().add(away.normalize().multiply(s.fleeDistance()));
            c.getPathfinder().moveTo(to, s.fleeSpeed());
            n++;
            scared++;
            last = c.getLocation();
        }
        return n;
    }

    /** A creeper near her can't pick her (or anyone next to her) as a target in the first place. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        if (!s.enabled() || !(event.getEntity() instanceof Creeper c) || event.getTarget() == null) return;
        double r2 = s.radius() * s.radius();
        for (Player p : c.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(c.getLocation()) <= r2 && carriesStaff(p)) {
                event.setCancelled(true);
                return;
            }
        }
    }
}
