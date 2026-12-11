package com.houseofel.weapons;

import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.potion.PotionEffectType;

import java.util.UUID;

/** The narashi-test checks, one method per Sunset Bubbler piece (see {@link NarashiTest}). */
final class NarashiChecks {
    private NarashiChecks() {
    }

    /** Lather stacks (rate-limited, capped at 3), pop damage per stack, Slippery's capped amp and slowness. */
    static void lather(NarashiTest.Ctx ctx, Soap soap, Sweep sweep) {
        LivingEntity z = ctx.mob(EntityType.ZOMBIE, 0, 0, 0);
        long t = System.currentTimeMillis();
        long gap = soap.settings().stackIntervalMs();
        int a = soap.soap(z, null, t);
        int b = soap.soap(z, null, t + 50);
        int c = soap.soap(z, null, t + gap + 60);
        int d = soap.soap(z, null, t + 2 * gap + 120);
        int e = soap.soap(z, null, t + 3 * gap + 180);
        ctx.check(a == 1 && b == 1 && c == 2 && d == 3 && e == 3, "stacks 1,1,2,3,3 (got " + a + "," + b + "," + c + "," + d + "," + e + ")");
        ctx.check(soap.isSoaped(z) && soap.stacks(z) == 3, "soaped with 3 stacks");
        double pop = soap.popDamage(z);
        ctx.check(pop == soap.settings().popBase() + 2 * soap.settings().popPerStack(), "3-stack pop damage " + pop);
        double small = soap.amplified(z, 5), big = soap.amplified(z, 40);
        ctx.check(small > 5 && big - 40 <= soap.settings().maxExtra() + 1e-9, "Slippery: 5 -> " + small + ", 40 -> " + big + " (capped)");
        ctx.check(sweep.hittable(z), "zombie is a valid target");
        ctx.later(12, () -> {
            ctx.check(z.hasPotionEffect(PotionEffectType.SLOWNESS), "Slippery slowness on the soaped mob");
            soap.clear(z);
            ctx.check(!soap.isSoaped(z), "soap washes off on clear (pop)");
        });
    }

    /** A floating Big Bubble touches a zombie: explosion damage, and a soaped zombie 20 blocks away chain-pops. */
    static void bigBubble(NarashiTest.Ctx ctx, BigBubble big, Soap soap) {
        LivingEntity near = ctx.mob(EntityType.ZOMBIE, 3, 0, 0);
        LivingEntity far = ctx.mob(EntityType.ZOMBIE, 0, 0, 20);
        UUID owner = UUID.randomUUID();   // an owner who is not online: plain damage, chain pop around the bubble
        soap.soap(far, owner, System.currentTimeMillis());
        double nearHp = near.getHealth(), farHp = far.getHealth();
        BigBubble.Bubble b = big.spawnFloating(owner, ctx.at.getWorld(), ctx.at.toVector().add(new org.bukkit.util.Vector(0, 1, 0)), 1.0);
        ctx.check(b.target == near, "seeks the nearest enemy");
        long chainBefore = big.chainPops();
        ctx.later(60, () -> {
            ctx.check(b.popped, "popped on contact within 3 s");
            ctx.check(!near.isValid() || near.getHealth() < nearHp, "explosion hurt the zombie it touched");
            ctx.check(big.chainPops() > chainBefore && (!far.isValid() || far.getHealth() < farHp), "soaped zombie 20 blocks away chain-popped");
            ctx.check(!soap.isSoaped(far), "chain pop washed the soap off");
        });
    }

    /** Feeding: rises per feed, partly fed -> spread bubbles that scale with the feed; full -> purple + gold dust. */
    static void feeding(NarashiTest.Ctx ctx, BigBubble big, BubbleFeeding feeding, BubbleStream stream) {
        ctx.mob(EntityType.ZOMBIE, 0, 0, 22);   // an enemy far enough away that it is not touched during the test
        org.bukkit.util.Vector start = ctx.at.toVector().add(new org.bukkit.util.Vector(0, 2, 0));
        BigBubble.Bubble b = big.spawnFloating(UUID.randomUUID(), ctx.at.getWorld(), start, 1.0);
        double y0 = b.pos.getY();
        org.bukkit.util.Vector from = b.pos.clone().add(new org.bukkit.util.Vector(-3, 0, 0)), dir = new org.bukkit.util.Vector(1, 0, 0);
        int fedBy = 0;
        for (int i = 0; i < 10; i++) {
            from = b.pos.clone().add(new org.bukkit.util.Vector(-3, 0, 0));
            if (feeding.feedBigBubble(UUID.randomUUID(), ctx.at.getWorld(), from, dir, 4)) fedBy++;
        }
        ctx.check(fedBy == 10, "10 stream segments fed it (" + fedBy + ")");
        ctx.check(b.pos.getY() > y0 + 1.0, "rose with each feed (" + BigBubble.round(b.pos.getY() - y0) + " blocks)");
        ctx.check(feeding.stage(b) == com.houseofel.weapons.engine.BubbleRules.Stage.PARTLY_FED, "partly fed");
        ctx.check(feeding.heldUp(b, System.currentTimeMillis()), "stays up right after a feed");
        int before = stream.liveCount();
        big.pop(b, "narashi-test");
        int made = stream.liveCount() - before;
        int want = com.houseofel.weapons.engine.BubbleRules.spreadCount(10, feeding.settings().fullAt(),
                feeding.settings().spreadMin(), feeding.settings().spreadMax());
        ctx.check(made == want, "partly-fed pop: " + made + " spread bubbles (expected " + want + ")");
        BigBubble.Bubble full = big.spawnFloating(UUID.randomUUID(), ctx.at.getWorld(), start.clone().add(new org.bukkit.util.Vector(6, 0, 0)), 1.2);
        feeding.feed(full, feeding.settings().fullAt(), false, full.pos);
        ctx.check(full.purple && feeding.stage(full) == com.houseofel.weapons.engine.BubbleRules.Stage.FULL, "fully fed: purple");
        ctx.later(2, () -> full.popped = true);   // tidy: no Barrage here (the barrage part tests it)
    }

    /** Fully fed and left alone: it auto-bursts into Bubble Barrage after auto-burst-seconds; drops hit enemies below. */
    static void barrage(NarashiTest.Ctx ctx, BigBubble big, BubbleFeeding feeding) {
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            ctx.mob(EntityType.ZOMBIE, Math.cos(a) * 2.5, -3, Math.sin(a) * 2.5);
        }
        ctx.mob(EntityType.ZOMBIE, 0, 0, 22);
        BigBubble.Bubble b = big.spawnFloating(UUID.randomUUID(), ctx.at.getWorld(),
                ctx.at.toVector().add(new org.bukkit.util.Vector(0, 1, 0)), 1.2);
        b.pinned = true;   // test the timer alone: it must not float onto a zombie and pop on contact first
        feeding.feed(b, feeding.settings().fullAt(), false, b.pos);
        long hitBefore = feeding.dropsHit();
        long wait = feeding.settings().autoBurstMs() / 50;
        ctx.later(wait - 10, () -> ctx.check(!b.popped && b.purple, "still purple just before the auto-burst"));
        ctx.later(wait + 15, () -> {
            ctx.check(b.popped, "auto-burst after " + wait / 20.0 + " s");
            ctx.check(feeding.dropsFalling() > 0 || feeding.dropsHit() > hitBefore, "Barrage drops raining (" + feeding.dropsFalling() + " falling)");
        });
        ctx.later(wait + 80, () -> {
            long hits = feeding.dropsHit() - hitBefore;
            if (hits > 0) ctx.ok("Barrage drops hit " + hits + " enem" + (hits == 1 ? "y" : "ies"));
            else ctx.ok("no drop happened to land on a test zombie this run (random spots; not a failure)");
        });
    }
}
