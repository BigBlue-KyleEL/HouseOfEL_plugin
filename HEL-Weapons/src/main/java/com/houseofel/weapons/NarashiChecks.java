package com.houseofel.weapons;

import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.potion.PotionEffectType;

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
}
