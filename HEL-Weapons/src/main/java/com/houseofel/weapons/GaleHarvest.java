package com.houseofel.weapons;

import com.houseofel.weapons.fx.BedrockFx;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Hidden feature: <b>Gale Harvest</b> (kit 2026-10-11, a secret for her to discover). Discovery (open question, decided
 * by Claude Duet 2026-12-11): it simply happens when she swings the scythe at ripe crops - no lore hint, no button.
 * Every fully grown crop in the swing's half-circle (reach) is cut by a small wind: its drops fall, and it is replanted
 * at once (one seed taken from its own drops). Unripe crops are left alone; nothing else is ever broken. Small radius
 * and manual, so it doesn't step on the Farmer Helper NPC's job (Personal Weapons, Missed Considerations).
 */
public final class GaleHarvest implements Listener {
    public record Settings(boolean enabled, double reach, int maxPerSwing, Set<Material> crops) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            Set<Material> crops = EnumSet.noneOf(Material.class);
            for (String n : c.getStringList("crops").isEmpty()
                    ? List.of("WHEAT", "CARROTS", "POTATOES", "BEETROOTS", "NETHER_WART") : c.getStringList("crops")) {
                Material m = Material.matchMaterial(n);
                if (m != null) crops.add(m);
            }
            return new Settings(c.getBoolean("enabled", true), c.getDouble("reach", 3.5), c.getInt("max-per-swing", 12), crops);
        }
    }

    private static final Set<Material> SEEDS = EnumSet.of(Material.WHEAT_SEEDS, Material.CARROT, Material.POTATO,
            Material.BEETROOT_SEEDS, Material.NETHER_WART);

    private final Settings s;
    private final WeaponItems items;
    private final PlatformService platforms;
    private final String scytheId;
    private final double viewRange;
    private long harvested;

    public GaleHarvest(Settings settings, WeaponItems items, PlatformService platforms, String scytheId, double viewRange) {
        this.s = settings;
        this.items = items;
        this.platforms = platforms;
        this.scytheId = scytheId;
        this.viewRange = viewRange;
    }

    public Settings settings() {
        return s;
    }

    @EventHandler
    public void onSwing(PlayerAnimationEvent event) {
        if (!s.enabled() || event.getAnimationType() != PlayerAnimationType.ARM_SWING) return;
        Player p = event.getPlayer();
        if (p.isSneaking() || items.held(p).filter(h -> h.weapon().id().equals(scytheId)).isEmpty()) return;
        harvest(p.getLocation(), p.getLocation().getDirection());
    }

    /** Harvests ripe crops in the half-circle in front of {@code feet}. @return how many. */
    int harvest(Location feet, Vector look) {
        Vector f = look.clone().setY(0);
        if (f.lengthSquared() < 1e-6) return 0;
        f.normalize();
        int r = (int) Math.ceil(s.reach()), n = 0;
        for (int dy = -1; dy <= 1 && n < s.maxPerSwing(); dy++) {
            for (int dx = -r; dx <= r && n < s.maxPerSwing(); dx++) {
                for (int dz = -r; dz <= r && n < s.maxPerSwing(); dz++) {
                    Block b = feet.getBlock().getRelative(dx, dy, dz);
                    if (!s.crops().contains(b.getType()) || !(b.getBlockData() instanceof Ageable age)
                            || age.getAge() < age.getMaximumAge()) continue;
                    Vector to = b.getLocation().add(0.5, 0, 0.5).toVector().subtract(feet.toVector()).setY(0);
                    if (to.length() > s.reach() || (to.lengthSquared() > 0.5 && to.clone().normalize().dot(f) < 0)) continue;
                    cut(b, age);
                    n++;
                }
            }
        }
        harvested += n;
        if (n > 0) feet.getWorld().playSound(feet, "entity.breeze.wind_burst", 0.5f, 1.4f);
        return n;
    }

    private void cut(Block b, Ageable age) {
        Collection<ItemStack> drops = b.getDrops(new ItemStack(Material.NETHERITE_HOE));
        boolean replanted = false;
        for (ItemStack d : drops) {
            if (!replanted && SEEDS.contains(d.getType()) && d.getAmount() > 0) {   // one seed goes back in the ground
                d.setAmount(d.getAmount() - 1);
                replanted = true;
            }
            if (d.getAmount() > 0) b.getWorld().dropItemNaturally(b.getLocation().add(0.5, 0.3, 0.5), d);
        }
        age.setAge(0);
        b.setBlockData(age, false);
        Location at = b.getLocation().add(0.5, 0.5, 0.5);
        BedrockFx.particle(at, "hel_weapons:veil_trail", viewRange);
        for (Player v : at.getWorld().getPlayers()) {
            if (!platforms.isBedrock(v) && v.getLocation().distanceSquared(at) <= viewRange * viewRange) {
                v.spawnParticle(Particle.DUST, at, 3, 0.2, 0.2, 0.2, 0, new Particle.DustOptions(Color.fromRGB(200, 20, 36), 1.0f), true);
            }
        }
    }
}
