package com.houseofel.weapons;

import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Vector;

import java.util.UUID;

/** duet-test checks for miriyoku's remaining kit (see {@link NarashiTest}; same runner, same command). */
final class MiriyokuChecks {
    private MiriyokuChecks() {
    }

    /** Twin Rifts: a cow walking into rift A comes out of rift B; a zombie does not pass; the pair closes on time. */
    static void twinRifts(NarashiTest.Ctx ctx, TwinRifts rifts) {
        Location a = ctx.at.clone().add(0, 1.1, 0), b = ctx.at.clone().add(10, 1.1, 0);
        UUID owner = UUID.randomUUID();
        rifts.openTestPair(owner, a, b, new Vector(0, 0, 1));
        LivingEntity cow = ctx.mob(EntityType.COW, 0, 0, 0), zombie = ctx.mob(EntityType.ZOMBIE, 0.3, 0, 0.3);
        long before = rifts.passes();
        ctx.later(4, () -> {
            ctx.check(cow.getLocation().distance(b) < 3, "cow went through A and came out at B ("
                    + BigBubble.round(cow.getLocation().distance(b)) + " blocks from B)");
            ctx.check(zombie.getLocation().distance(a) < 2, "hostile zombie stayed (hostiles can't pass)");
            ctx.check(rifts.passes() > before, "passes counted");
        });
        ctx.later(rifts.settings().openMs() / 50 + 4, () -> ctx.check(!rifts.pairs.containsKey(owner), "pair closed after "
                + rifts.settings().openMs() / 1000.0 + " s"));
    }
}
