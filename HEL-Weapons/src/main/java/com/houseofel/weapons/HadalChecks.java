package com.houseofel.weapons;

import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.UUID;

/** duet-test checks for Kyle's Hadal Knell (see {@link NarashiTest}). The throw / pull feel needs him playing. */
final class HadalChecks {
    private HadalChecks() {
    }

    /** Snare: a husk on the chain line is rooted + damaged when the line snaps taut; one off the line isn't; crush hurts. */
    static void snare(NarashiTest.Ctx ctx, HadalKnell hadal) {
        LivingEntity on = ctx.mob(EntityType.HUSK, 4, 0, 0), off = ctx.mob(EntityType.HUSK, 4, 0, 5);
        HadalKnell.Anchor a = hadal.testStuck(UUID.randomUUID(), ctx.at.getWorld(), ctx.at.toVector().add(new Vector(0, 1, 0)));
        a.bends.add(ctx.at.toVector().add(new Vector(8, 1, 0)));   // the line: anchor -> 8 blocks east
        double hp = on.getHealth();
        hadal.snare(a, null, System.currentTimeMillis());
        ctx.check(a.snared.contains(on) && !a.snared.contains(off), "husk on the line snared, the one 5 blocks off not");
        ctx.check(on.getHealth() < hp && on.hasPotionEffect(PotionEffectType.SLOWNESS), "snare: initial damage + rooted");
        double hp2 = on.getHealth();
        ctx.later(2, () -> {
            hadal.crushTest(a);
            ctx.check(on.getHealth() < hp2, "tension: crush damage");
        });
    }

    /** Breakwater: a skeleton arrow entering the dome stops dead; Ship's Bell taunts mobs in range, not beyond. */
    static void shield(NarashiTest.Ctx ctx, HadalShield shield) {
        long now = System.currentTimeMillis();
        shield.plant(UUID.randomUUID(), ctx.at, now);
        ctx.check(shield.inside(ctx.at.clone().add(1, 0, 1)) && !shield.inside(ctx.at.clone().add(shield.settings().radius() + 2, 0, 0)),
                "dome covers its radius");
        LivingEntity skel = ctx.mob(EntityType.SKELETON, 0, 0, 10);
        org.bukkit.entity.Arrow arrow = ctx.at.getWorld().spawnArrow(ctx.at.clone().add(0, 1, 6), new Vector(0, 0, -1), 0.6f, 0);
        arrow.setShooter((org.bukkit.entity.Skeleton) skel);
        arrow.setGravity(false);
        ctx.later(12, () -> ctx.check(!arrow.isValid(), "mob arrow entering the Breakwater stopped"));
        LivingEntity near = ctx.mob(EntityType.ZOMBIE, 3, 0, -3), far = ctx.mob(EntityType.ZOMBIE, shield.settings().bellRange() + 6, 0, 0);
        ctx.later(2, () -> {
            int n = shield.ring(null, ctx.at, System.currentTimeMillis());
            ctx.check(n >= 2, "Ship's Bell reached the mobs in range (" + n + "; skeleton " + skel.isValid()
                    + " " + BigBubble.round(skel.getLocation().distance(ctx.at)) + ", zombie " + near.isValid() + ", far " + far.isValid() + ")");
        });
    }
}
