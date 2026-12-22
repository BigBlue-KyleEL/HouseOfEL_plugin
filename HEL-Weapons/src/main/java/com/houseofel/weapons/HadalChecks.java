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

    /** Taut: a husk on the chain line is caught, half as fast, then locked; one off the line isn't. Nothing hurts. */
    static void snare(NarashiTest.Ctx ctx, HadalKnell hadal) {
        LivingEntity on = ctx.mob(EntityType.HUSK, 4, 0, 0), off = ctx.mob(EntityType.HUSK, 4, 0, 5);
        HadalKnell.Anchor a = hadal.testStuck(UUID.randomUUID(), ctx.at.getWorld(), ctx.at.toVector().add(new Vector(0, 1, 0)));
        a.bends.add(ctx.at.toVector().add(new Vector(8, 1, 0)));   // the line: anchor -> 8 blocks east
        double hp = on.getHealth();
        var speed = on.getAttribute(org.bukkit.attribute.Attribute.MOVEMENT_SPEED);
        double plain = speed.getValue();
        hadal.catchLoops(a, null);
        ctx.check(a.holds(on) && !a.holds(off), "husk on the line caught, the one 5 blocks off not");
        ctx.check(Math.abs(speed.getValue() / plain - 0.5) < 0.01, "on the chain: half as fast");
        hadal.grip(a, null, System.currentTimeMillis());
        ctx.check(speed.getValue() == 0 && on.getHealth() == hp, "taut: locked, not hurt");
        hadal.unline(a);
        ctx.check(Math.abs(speed.getValue() - plain) < 1e-6, "off the chain: as fast as before");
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

    /** Ship's Bell: who comes. (The rest: HadalSim.bell.) */
    static void shield(NarashiTest.Ctx ctx) {
        LivingEntity zombie = ctx.mob(EntityType.ZOMBIE, 3, 0, -3), cow = ctx.mob(EntityType.COW, 3, 0, 3), villager = ctx.mob(EntityType.VILLAGER, 4, 0, 3);
        ctx.check(HadalTaunt.comes(zombie, 90) && !HadalTaunt.comes(cow, 3) && !HadalTaunt.comes(villager, 4),
                "Ship's Bell calls hostile mobs, not animals or villagers");
    }

    /** Kraken's Maw: Pressure fills to full from role actions; a goo arm grabs a husk and hauls it in, the chain can't have it; the slam lifts it for 2 s; no damage. */
    static void maw(NarashiTest.Ctx ctx, KrakensMaw maw, HadalKnell hadal) {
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
        ctx.later(12, () -> {
            var speed = husk.getAttribute(org.bukkit.attribute.Attribute.MOVEMENT_SPEED);
            ctx.check(maw.covers(husk) && speed.getValue() == 0 && husk.getLocation().distance(ctx.at) > d0 - 0.8, "a goo arm holds it fast, not yet pulled in");
            HadalKnell.Anchor a = hadal.testStuck(UUID.randomUUID(), ctx.at.getWorld(), ctx.at.toVector().add(new Vector(0, 1, 0)));
            a.bends.add(ctx.at.toVector().add(new Vector(8, 1, 0)));
            hadal.catchLoops(a, null);
            ctx.check(!a.holds(husk), "the chain can't take it from the goo");
        });
        ctx.later(50, () -> {
            double d = husk.getLocation().distance(ctx.at);
            ctx.check(d < d0 - 0.7 && d > 3, "hauled in slowly (" + BigBubble.round(d0) + " -> " + BigBubble.round(d) + " after 2.5 s)");
        });
        ctx.later(140, () -> ctx.check(husk.getLocation().distance(ctx.at) < 2.4, "at the middle before the slam (" + BigBubble.round(husk.getLocation().distance(ctx.at)) + ")"));
        double hp = husk.getHealth();
        ctx.later(maw.settings().ms() / 50 + 5, () -> {
            ctx.check(!maw.maws.containsKey(kyle), "ended with the slam");
            int[] up = {0};
            double[] top = {0};
            for (int i = 1; i <= 60; i++) ctx.later(i, () -> {
                double y = husk.getLocation().getY() - ctx.at.getY();
                if (y > 0.3) up[0]++;
                top[0] = Math.max(top[0], y);
            });
            ctx.later(62, () -> {
                ctx.check(up[0] >= 30 && up[0] <= 44 && top[0] > 2, "slam: airborne for " + up[0] / 20.0 + " s, up to " + BigBubble.round(top[0]) + " blocks");
                ctx.check(husk.isValid() && husk.getHealth() == hp, "and nothing of it hurt");
                floor.forEach(b -> b.setType(org.bukkit.Material.AIR, false));
            });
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
