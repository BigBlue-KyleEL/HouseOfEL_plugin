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

    /** Exhale: the planted scythe detonates after plant-ticks; enemies within the radius are hit, one outside is not. */
    static void exhale(NarashiTest.Ctx ctx, Exhale exhale) {
        // husks: zombies burn in daylight at the sky test spot, which spoils the health check
        LivingEntity near = ctx.mob(EntityType.HUSK, 2, 0, 0), far = ctx.mob(EntityType.HUSK, exhale.settings().radius() + 4, 0, 0);
        double nearHp = near.getHealth(), farHp = far.getHealth();
        long before = exhale.hits();
        exhale.plant(ctx.at, null);
        ctx.later(exhale.settings().plantTicks() - 2, () -> ctx.check(near.getHealth() == nearHp, "nothing yet while planted"));
        ctx.later(exhale.settings().plantTicks() + 3, () -> {
            ctx.check(exhale.hits() - before == 1, "detonation hit 1 enemy (" + (exhale.hits() - before) + ")");
            ctx.check((!near.isValid() || near.getHealth() < nearHp) && far.getHealth() == farHp, "near zombie hurt, far one not (near " + nearHp + " -> "
                    + (near.isValid() ? near.getHealth() : -1) + ", far " + farHp + " -> " + far.getHealth() + ")");
        });
    }

    /** Gale Harvest: ripe wheat in front is cut and replanted; unripe wheat and wheat behind her are left alone. */
    static void galeHarvest(NarashiTest.Ctx ctx, GaleHarvest gale) {
        java.util.List<org.bukkit.block.Block> touched = new java.util.ArrayList<>();
        org.bukkit.Location feet = ctx.at.clone();
        int[][] spots = {{0, 2, 7}, {1, 2, 7}, {-1, 2, 7}, {0, 3, 3}, {0, -2, 7}};   // dx, dz, age (z+ = in front)
        for (int[] sp : spots) {
            org.bukkit.block.Block soil = feet.clone().add(sp[0], -1, sp[1]).getBlock(), crop = soil.getRelative(0, 1, 0);
            soil.setType(org.bukkit.Material.FARMLAND, false);
            crop.setType(org.bukkit.Material.WHEAT, false);
            org.bukkit.block.data.Ageable a = (org.bukkit.block.data.Ageable) crop.getBlockData();
            a.setAge(sp[2]);
            crop.setBlockData(a, false);
            touched.add(soil);
            touched.add(crop);
        }
        int n = gale.harvest(feet, new org.bukkit.util.Vector(0, 0, 1));
        ctx.check(n == 3, "3 ripe crops in front harvested (" + n + ")");
        int young = ((org.bukkit.block.data.Ageable) touched.get(7).getBlockData()).getAge();
        int behind = ((org.bukkit.block.data.Ageable) touched.get(9).getBlockData()).getAge();
        int cut = ((org.bukkit.block.data.Ageable) touched.get(1).getBlockData()).getAge();
        ctx.check(cut == 0 && touched.get(1).getType() == org.bukkit.Material.WHEAT, "cut crop replanted (age 0)");
        ctx.check(young == 3 && behind == 7, "unripe and behind-her crops untouched");
        ctx.later(2, () -> {
            for (int i = touched.size() - 1; i >= 0; i--) touched.get(i).setType(org.bukkit.Material.AIR, false);
            ctx.at.getWorld().getNearbyEntities(ctx.at, 6, 6, 6).forEach(e -> { if (e instanceof org.bukkit.entity.Item) e.remove(); });
        });
    }

    /** Shadow Stroll: the rule (night + sneaking + carrying, not a boss, not recently hit). */
    static void shadowStroll(NarashiTest.Ctx ctx, ShadowStroll stroll) {
        long b = stroll.settings().brokenMs();
        ctx.check(ShadowStroll.hidden(true, true, true, false, Long.MAX_VALUE, b), "night + sneaking + scythe: hidden");
        ctx.check(!ShadowStroll.hidden(false, true, true, false, Long.MAX_VALUE, b), "day: seen");
        ctx.check(!ShadowStroll.hidden(true, false, true, false, Long.MAX_VALUE, b), "not sneaking: seen");
        ctx.check(!ShadowStroll.hidden(true, true, true, false, 1000, b), "a mob she just hit: seen");
        ctx.check(!ShadowStroll.hidden(true, true, true, true, Long.MAX_VALUE, b), "bosses: seen");
        ctx.ok("night now: " + stroll.night(ctx.at.getWorld()) + " (world time " + ctx.at.getWorld().getTime() + ")");
    }

    /** Reaper's Tally: the XP rule. */
    static void reapersTally(NarashiTest.Ctx ctx, ReapersTally tally) {
        ctx.check(ReapersTally.withBonus(5, 0.5) == 8, "5 XP -> 8 at night");
        ctx.check(ReapersTally.withBonus(1, 0.5) == 2 && ReapersTally.withBonus(0, 0.5) == 1, "always at least +1");
        ctx.ok("night now: " + tally.night(ctx.at.getWorld()));
    }

    /** Axolotl Friend: an axolotl near her targets the (underwater) mob she hit; one far away is not called. */
    static void axolotlFriend(NarashiTest.Ctx ctx, AxolotlFriend friend) {
        java.util.List<org.bukkit.block.Block> water = new java.util.ArrayList<>();
        for (int dx = -1; dx <= 4; dx++) for (int dy = 0; dy <= 1; dy++) {
            org.bukkit.block.Block b = ctx.at.clone().add(dx, dy, 0).getBlock();
            b.setType(org.bukkit.Material.WATER, false);
            water.add(b);
        }
        org.bukkit.entity.Axolotl ax = (org.bukkit.entity.Axolotl) ctx.mobAi(EntityType.AXOLOTL, 0, 0, 0);
        org.bukkit.entity.Axolotl farAx = (org.bukkit.entity.Axolotl) ctx.mobAi(EntityType.AXOLOTL, 0, 0, friend.settings().radius() + 8);
        LivingEntity prey = ctx.mob(EntityType.DROWNED, 1.5, 0, 0);
        ctx.later(2, () -> {
            int n = friend.rally(ctx.at, prey);
            ctx.check(n == 1, "one axolotl in range called (" + n + ")");
            ctx.check(ax.getPathfinder().hasPath() || friend.bites() > 0, "it goes for the mob she hit");
            ctx.check(farAx.getTarget() == null, "the far one is left alone");
        });
        double hp = prey.getHealth();
        ctx.later(4, () -> {
            friend.rally(ctx.at, prey);
            ctx.check(prey.getHealth() < hp, "bitten (" + hp + " -> " + prey.getHealth() + ")");
        });
        ctx.later(8, () -> water.forEach(b -> b.setType(org.bukkit.Material.AIR, false)));
    }
}
