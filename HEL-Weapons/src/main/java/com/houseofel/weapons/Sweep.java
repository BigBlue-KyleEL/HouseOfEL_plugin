package com.houseofel.weapons;

import com.houseofel.weapons.engine.ArcMath;
import com.houseofel.weapons.engine.TargetKind;
import com.houseofel.weapons.engine.WeaponSettings;
import org.bukkit.Location;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Villager;
import org.bukkit.entity.WanderingTrader;

import java.util.ArrayList;
import java.util.List;

/**
 * The shared target filter + arc test every weapon skill uses. Hits hostile and neutral mobs only; NEVER players,
 * tamed pets (anyone's), villagers / wandering traders, armor stands, Citizens NPCs (Helper NPCs included) or anything
 * carrying the protected scoreboard tag.
 */
public final class Sweep {
    private final WeaponSettings settings;
    /** True while a weapon is dealing its own damage (so the "cancel vanilla hoe damage" listener lets it through). */
    private boolean dealing;

    public Sweep(WeaponSettings settings) {
        this.settings = settings;
    }

    public boolean dealing() {
        return dealing;
    }

    public TargetKind classify(Entity e) {
        boolean tamed = e instanceof Tameable t && t.isTamed();
        return TargetKind.classify(e.hasMetadata("NPC"), e instanceof Player, e instanceof ArmorStand,
                e instanceof Villager || (e instanceof AbstractVillager && !(e instanceof WanderingTrader)),
                e instanceof WanderingTrader, tamed, e.getScoreboardTags().contains(settings.protectedTag),
                e instanceof Enemy, settings.neutralTypes.contains(e.getType().name()), e instanceof Mob);
    }

    public boolean hittable(Entity e) {
        return e instanceof LivingEntity l && !l.isDead() && classify(e).hittable(settings.includePassive);
    }

    /** Everything hittable inside the arc around {@code attacker}'s eye (arcDegrees 360 = all around). */
    public List<LivingEntity> targets(Player attacker, double reach, double arcDegrees) {
        Location eye = attacker.getEyeLocation();
        double yaw = Math.toRadians(eye.getYaw());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        // the band follows where the attacker looks (an AOE all around stays level)
        double[] band = arcDegrees >= 360 ? new double[]{settings.below, settings.above}
                : ArcMath.verticalBand(eye.getPitch(), reach, settings.below, settings.above);
        List<LivingEntity> out = new ArrayList<>();
        double box = reach + 1;
        for (Entity e : attacker.getNearbyEntities(box, Math.max(band[0], band[1]) + 1, box)) {
            if (!hittable(e)) continue;
            LivingEntity target = (LivingEntity) e;
            Location feet = target.getLocation();
            double bottom = feet.getY() - eye.getY();
            if (ArcMath.inSweep(feet.getX() - eye.getX(), bottom, bottom + target.getHeight(), feet.getZ() - eye.getZ(),
                    fx, fz, reach, arcDegrees, target.getWidth() / 2, band[0], band[1], settings.hug)) {
                out.add(target);
            }
        }
        return out;
    }

    /** Deals the weapon's own damage (fires the normal damage events, so region protection still applies). */
    public boolean damage(LivingEntity target, Player attacker, double amount) {
        double before = target.getHealth();
        dealing = true;
        try {
            target.setNoDamageTicks(0);   // hit 2 must not be swallowed by hit 1's invulnerability frames
            target.damage(amount, attacker);
        } finally {
            dealing = false;
        }
        return target.isDead() || target.getHealth() < before;
    }
}
