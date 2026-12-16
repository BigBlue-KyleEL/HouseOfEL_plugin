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

    /** The heavy item in both forms (2026-12-15), and the 3D anchor turned crown first along its flight. */
    static void heavy(NarashiTest.Ctx ctx, WeaponItems items, com.houseofel.weapons.engine.WeaponDefinition knell) {
        for (String form : new String[]{HadalKnell.FORM_HAND, HadalKnell.FORM_OUT}) {
            var stack = items.create(knell, knell.form(form).orElseThrow());
            var swing = HadalKnell.ARM_SWING.isEmpty() ? null : stack.getData(HadalKnell.ARM_SWING.get(0));
            var use = stack.getData(io.papermc.paper.datacomponent.DataComponentTypes.CONSUMABLE);
            ctx.check(swing != null && swing.duration() >= 20 && use != null
                    && stack.hasData(io.papermc.paper.datacomponent.DataComponentTypes.MINIMUM_ATTACK_CHARGE), "form " + form + ": slow swing ("
                    + (swing == null ? "none" : swing.duration() + " ticks") + "), hold = " + (use == null ? "none" : use.animation()));
            ctx.check(items.read(stack).map(h -> h.isForm(form)).orElse(false), "form " + form + " reads back");
        }
        boolean ok = true;
        for (Vector d : new Vector[]{new Vector(1, 0, 0), new Vector(0, -1, 0), new Vector(0, 1, 0), new Vector(0.5, -0.6, 0.62).normalize()}) {
            var v = com.houseofel.weapons.fx.AnchorFx.turned(d, 1, 1).getLeftRotation().transform(new org.joml.Vector3f(0, -1, 0));
            ok &= new Vector(v.x, v.y, v.z).distance(d) < 1e-3;
        }
        ctx.check(ok, "thrown anchor points its crown where it flies");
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

    /** Kraken's Maw: Pressure fills to full from role actions; the whirlpool drags a husk inward; the crash hits it. */
    static void maw(NarashiTest.Ctx ctx, KrakensMaw maw) {
        UUID kyle = UUID.randomUUID();
        for (int i = 0; i < 12; i++) maw.feed(kyle, 10);
        ctx.check(maw.pressure.get(kyle) == maw.settings().max(), "Pressure fills to full and stops there");
        LivingEntity husk = ctx.mobAi(EntityType.HUSK, 5, 0, 0);
        java.util.List<org.bukkit.block.Block> floor = new java.util.ArrayList<>();
        for (int dx = -8; dx <= 8; dx++) for (int dz = -8; dz <= 8; dz++) {
            org.bukkit.block.Block b = ctx.at.clone().add(dx, -1, dz).getBlock();
            if (b.getType().isAir()) { b.setType(org.bukkit.Material.STONE, false); floor.add(b); }
        }
        maw.start(kyle, ctx.at);
        ctx.check(maw.pressure.get(kyle) == 0, "Pressure spent on the Maw");
        double d0 = husk.getLocation().distance(ctx.at);
        ctx.later(30, () -> ctx.check(husk.getLocation().distance(ctx.at) < d0 - 1, "undertow dragged it in ("
                + BigBubble.round(d0) + " -> " + BigBubble.round(husk.getLocation().distance(ctx.at)) + ")"));
        double hp = husk.getHealth();
        ctx.later(maw.settings().ms() / 50 + 5, () -> {
            ctx.check(!maw.maws.containsKey(kyle) && husk.getHealth() < hp, "ended with the crash hitting it");
            floor.forEach(b -> b.setType(org.bukkit.Material.AIR, false));
        });
    }

    static void drowned(NarashiTest.Ctx ctx, DrownedFear fear) {
        org.bukkit.entity.Drowned d = (org.bukkit.entity.Drowned) ctx.mobAi(EntityType.DROWNED, 3, 0, 0);
        LivingEntity bait = ctx.mob(EntityType.ZOMBIE, 0, 0, 0);
        ctx.later(4, () -> {
            d.setTarget(bait);
            ctx.check(fear.keepAway(ctx.at) == 1 && d.getTarget() == null, "drowned near him dropped its target and backs off");
        });
    }

    static void tide(NarashiTest.Ctx ctx, TideCall tide) {
        LivingEntity husk = ctx.mob(EntityType.HUSK, 1, 0, 0);
        double hp = husk.getHealth();
        ctx.check(tide.strike(ctx.at, null) == 1 && husk.getHealth() < hp, "landing strike: lightning effect + a small trickle");
        ctx.check(husk.getFireTicks() <= 0, "no fire from it");
    }

    static void skip(NarashiTest.Ctx ctx, HadalKnell hadal, SkippingStone stone) {
        java.util.List<org.bukkit.block.Block> pool = new java.util.ArrayList<>();
        for (int dx = -1; dx <= 2; dx++) {
            org.bukkit.block.Block b = ctx.at.clone().add(dx, -1, 0).getBlock();
            b.setType(org.bukkit.Material.WATER, false);
            pool.add(b);
        }
        HadalKnell.Anchor a = hadal.testStuck(UUID.randomUUID(), ctx.at.getWorld(), ctx.at.toVector().add(new Vector(0, 0.2, 0)));
        a.state = HadalKnell.State.FLYING;
        a.vel = new Vector(0.8, -0.4, 0);
        stone.armForTest(a.owner);
        ctx.check(stone.skip(a) && a.vel.getY() > 0, "low fast anchor bounced off the water");
        a.vel = new Vector(0.1, -0.4, 0);
        a.pos = ctx.at.toVector().add(new Vector(0, 0.2, 0));
        ctx.check(!stone.skip(a), "too slow: no skip");
        ctx.later(2, () -> pool.forEach(b -> b.setType(org.bukkit.Material.AIR, false)));
    }

    static void boat(NarashiTest.Ctx ctx, HadalKnell hadal, AnchorBoat boat) {
        org.bukkit.block.Block w = ctx.at.clone().add(0, -1, 0).getBlock();
        w.setType(org.bukkit.Material.WATER, false);
        HadalKnell.Anchor a = hadal.testStuck(UUID.randomUUID(), ctx.at.getWorld(), ctx.at.toVector().add(new Vector(0, 0.3, 0)));
        a.state = HadalKnell.State.FLYING;
        a.vel = new Vector(0, -0.6, 0);
        ctx.check(boat.floatOn(a) && a.state == HadalKnell.State.LYING && Math.abs(a.pos.getY() - (w.getY() + 1.05)) < 1e-6,
                "a thrown anchor floats on the water surface");
        ctx.later(2, () -> w.setType(org.bukkit.Material.AIR, false));
    }
}
