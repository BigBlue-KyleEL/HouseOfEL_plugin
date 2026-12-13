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
        ctx.check(full.purple && feeding.stage(full) == com.houseofel.weapons.engine.BubbleRules.Stage.FULL, "fully fed: gold");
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
        ctx.later(wait - 10, () -> ctx.check(!b.popped && b.purple, "still gold just before the auto-burst"));
        long rainTicks = feeding.settings().barrageTicks();
        ctx.later(wait + 15, () -> {
            ctx.check(b.popped, "auto-burst after " + wait / 20.0 + " s");
            ctx.check(feeding.raining() == 1 && !b.orb.removed(), "the gold bubble stays up while it rains");
            ctx.check(feeding.dropsFalling() > 0 || feeding.dropsHit() > hitBefore, "Bubble Rain drops arcing out (" + feeding.dropsFalling() + " in the air)");
        });
        ctx.later(wait + rainTicks + 10, () -> ctx.check(feeding.raining() == 0 && b.orb.removed(),
                "the gold bubble burst after the " + rainTicks / 20.0 + " s rain"));
        ctx.later(wait + rainTicks + 40, () -> {
            long hits = feeding.dropsHit() - hitBefore;
            if (hits > 0) ctx.ok("Barrage drops hit " + hits + " enem" + (hits == 1 ? "y" : "ies"));
            else ctx.ok("no drop happened to land on a test zombie this run (random spots; not a failure)");
        });
    }

    /** Bloom Pop: flowers only on grass / dirt with air above; never on stone; never replacing a block. */
    static void bloomPop(NarashiTest.Ctx ctx, BloomPop bloom) {
        org.bukkit.World w = ctx.at.getWorld();
        int bx = ctx.at.getBlockX(), by = ctx.at.getBlockY() - 6, bz = ctx.at.getBlockZ();
        java.util.List<org.bukkit.block.Block> touched = new java.util.ArrayList<>();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                org.bukkit.block.Block g = w.getBlockAt(bx + dx, by, bz + dz);
                g.setType((dx + dz) % 2 == 0 ? org.bukkit.Material.GRASS_BLOCK : org.bukkit.Material.STONE, false);
                touched.add(g);
                touched.add(g.getRelative(org.bukkit.block.BlockFace.UP));
            }
        }
        org.bukkit.block.Block kept = w.getBlockAt(bx, by + 1, bz);   // a grass block that already has a fern on it
        kept.setType(org.bukkit.Material.FERN, false);
        org.bukkit.util.Vector above = new org.bukkit.util.Vector(bx + 0.5, by + 5, bz + 0.5);
        int grown = 0;
        for (int i = 0; i < 40; i++) if (bloom.bloom(w, above, null)) grown++;
        int onGrass = 0, wrong = 0;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                org.bukkit.block.Block up = w.getBlockAt(bx + dx, by + 1, bz + dz);
                boolean flower = bloom.settings().flowers().contains(up.getType());
                if (flower && w.getBlockAt(bx + dx, by, bz + dz).getType() == org.bukkit.Material.GRASS_BLOCK) onGrass++;
                else if (flower) wrong++;
            }
        }
        ctx.check(grown > 0 && onGrass == grown, grown + " flowers grown, all on grass");
        ctx.check(wrong == 0, "none on stone");
        ctx.check(kept.getType() == org.bukkit.Material.FERN, "the fern already there was not replaced");
        ctx.later(200, () -> touched.forEach(b -> b.setType(org.bukkit.Material.AIR, false)));   // leave the sky clean
    }

    /** Bubble Shield: tops up per bubble to max, soaks a hit, cancels fall damage, pops when used up. */
    static void shield(NarashiTest.Ctx ctx, BubbleShield shield) {
        LivingEntity ally = ctx.mob(EntityType.ZOMBIE, 0, 0, 0);   // stand-in for an ally player (same code path)
        long now = System.currentTimeMillis();
        for (int i = 0; i < 12; i++) shield.give(ally, now);
        ctx.check(shield.shieldOf(ally) == shield.settings().max(), "12 bubbles -> capped at " + shield.settings().max());
        double hp = ally.getHealth();
        ally.setNoDamageTicks(0);
        ally.damage(5);
        ctx.check(ally.getHealth() == hp && shield.shieldOf(ally) == shield.settings().max() - 5, "a 5-damage hit landed on the shield");
        ally.setNoDamageTicks(0);
        ally.damage(6, org.bukkit.damage.DamageSource.builder(org.bukkit.damage.DamageType.FALL).build());
        ctx.check(ally.getHealth() == hp, "no fall damage while shielded");
        ally.setNoDamageTicks(0);
        ally.damage(10);
        ctx.check(shield.shieldOf(ally) == 0 && ally.getHealth() < hp, "used up: popped, the rest went through");
    }

    /**
     * Bubble Lift (round 3): Levitation while casting, hover at the top, then (cast over) a raft of barriers at the top
     * for hold-seconds that a rider stands on, then the raft is gone (air again) and the rider floats down.
     */
    static void lift(NarashiTest.Ctx ctx, BubbleLift lift) {
        LivingEntity rider = ctx.mob(EntityType.ZOMBIE, 0, 0, 0);   // stand-in rider (players in play)
        UUID owner = UUID.randomUUID();
        long cast = 1500;
        BubbleLift.Column col = lift.open(owner, ctx.at.clone(), cast);
        ctx.later(3, () -> ctx.check(rider.hasPotionEffect(PotionEffectType.LEVITATION), "Levitation while casting"));
        ctx.later(5, () -> rider.teleport(ctx.at.clone().add(0, Math.floor(lift.settings().height()) + 0.2, 0)));
        ctx.later(8, () -> ctx.check(!rider.hasPotionEffect(PotionEffectType.LEVITATION), "at the top: hovering, no Levitation"));
        java.util.List<org.bukkit.block.Block> raftBlocks = new java.util.ArrayList<>();
        ctx.later(cast / 50 + 6, () -> {
            raftBlocks.addAll(col.raft);
            ctx.check(!col.casting() && !col.raft.isEmpty(), "cast over, rider up: a raft of " + col.raft.size() + " barrier blocks");
            ctx.check(col.raft.stream().allMatch(b -> b.getType() == org.bukkit.Material.BARRIER), "raft blocks are barriers");
        });
        ctx.later(cast / 50 + 30, () -> ctx.check(rider.getLocation().getY() >= col.top() - 0.3,
                "the rider stands on the raft (" + BigBubble.round(rider.getLocation().getY() - col.base.getY()) + " up)"));
        // round 5: someone who steps in after the raft is up is carried up and set on it (spawned into the column then;
        // AI on because Levitation only moves mobs with AI, unaware so it doesn't wander off)
        LivingEntity[] late = new LivingEntity[1];
        ctx.later(cast / 50 + 20, () -> {
            late[0] = ctx.mobAi(EntityType.ZOMBIE, 0.3, 0, 0.3);
            if (late[0] instanceof org.bukkit.entity.Mob m) m.setAware(false);
        });
        ctx.later(cast / 50 + 140, () -> ctx.check(late[0] != null && late[0].getLocation().getY() >= col.top() - 0.3,
                "a late rider was carried up onto the raft (" + (late[0] == null ? "none"
                        : BigBubble.round(late[0].getLocation().getY() - col.base.getY())) + " up)"));
        java.util.List<org.bukkit.block.Block> raft = col.raft;
        ctx.later(cast / 50 + lift.settings().holdMs() / 50 + 8, () -> {
            ctx.check(!lift.columns.containsKey(owner), "gone after the " + lift.settings().holdMs() / 1000.0 + " s raft");
            ctx.check(raftBlocks.stream().allMatch(b -> b.getType().isAir()), "raft blocks back to air");
            ctx.check(rider.hasPotionEffect(PotionEffectType.SLOW_FALLING), "rider floats down (Slow Falling)");
        });
    }

    /** Deep Breath: an underwater ally near her gets air back; one out of range does not. */
    static void deepBreath(NarashiTest.Ctx ctx, DeepBreath breath) {
        LivingEntity near = ctx.mob(EntityType.ZOMBIE, 2, 0, 0), far = ctx.mob(EntityType.ZOMBIE, breath.settings().radius() + 6, 0, 0);
        java.util.List<org.bukkit.block.Block> water = new java.util.ArrayList<>();
        for (LivingEntity z : java.util.List.of(near, far)) {
            org.bukkit.block.Block b = z.getEyeLocation().getBlock();
            b.setType(org.bukkit.Material.WATER, false);
            water.add(b);
            z.setRemainingAir(60);
        }
        int helped = breath.around(ctx.at);
        ctx.check(helped == 1, "one underwater ally helped (" + helped + ")");
        ctx.check(near.getRemainingAir() > 60 && far.getRemainingAir() == 60, "air: near " + near.getRemainingAir() + ", far " + far.getRemainingAir());
        ctx.later(2, () -> water.forEach(b -> b.setType(org.bukkit.Material.AIR, false)));
    }

    /** Bubble Carry tows a cow toward its anchor; pets are never carried; Bubble Trap floats a zombie, then lets go. */
    static void carry(NarashiTest.Ctx ctx, BubbleCarry carry) {
        LivingEntity cow = ctx.mobAi(EntityType.COW, 0, 0, 0);
        LivingEntity zombie = ctx.mobAi(EntityType.ZOMBIE, 8, 0, 0);
        org.bukkit.entity.Wolf pet = (org.bukkit.entity.Wolf) ctx.mob(EntityType.WOLF, -4, 0, 0);
        pet.setTamed(true);
        ctx.check(carry.carriable(cow) && !carry.carriable(pet) && !carry.carriable(zombie), "carriable: cow yes, tamed wolf no, zombie no");
        org.bukkit.Location anchor = ctx.at.clone().add(0, 0, 5);
        double d0 = cow.getLocation().distance(anchor);
        BubbleCarry.Held h = carry.carry(cow, UUID.randomUUID(), anchor);
        ctx.check(h != null && !cow.hasGravity(), "cow in a bubble (no gravity)");
        BubbleCarry.Held t = carry.trap(zombie, UUID.randomUUID());
        ctx.check(t != null && zombie instanceof org.bukkit.entity.Mob m && !m.isAware() && !zombie.hasGravity(), "zombie trapped: no AI, floating");
        ctx.check(carry.trap(zombie, UUID.randomUUID()) == null, "no second trap while trapped");
        ctx.later(30, () -> ctx.check(cow.getLocation().distance(anchor) < d0 - 1, "towed toward her ("
                + BigBubble.round(d0) + " -> " + BigBubble.round(cow.getLocation().distance(anchor)) + " blocks)"));
        ctx.later(carry.settings().trapMs() / 50 + 6, () -> ctx.check(zombie instanceof org.bukkit.entity.Mob m
                && m.isAware() && zombie.hasGravity() && !zombie.getScoreboardTags().contains(BubbleCarry.TAG), "trap ended: AI and gravity back"));
        ctx.later(carry.settings().trapMs() / 50 + 8, () -> {
            carry.held.remove(cow.getUniqueId());   // end the carry early for the test
            cow.setGravity(true);
            cow.removeScoreboardTag(BubbleCarry.TAG);
        });
    }

    /** Creeper Scare: a creeper near her drops its target and runs away; one beyond the radius is left alone. */
    static void creeperScare(NarashiTest.Ctx ctx, CreeperScare scare) {
        java.util.List<org.bukkit.block.Block> floor = new java.util.ArrayList<>();   // pathing needs ground
        for (int dx = -6; dx <= (int) scare.settings().radius() + 8; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                org.bukkit.block.Block b = ctx.at.clone().add(dx, -1, dz).getBlock();
                if (b.getType().isAir()) {
                    b.setType(org.bukkit.Material.STONE, false);
                    floor.add(b);
                }
            }
        }
        ctx.later(40, () -> floor.forEach(b -> b.setType(org.bukkit.Material.AIR, false)));
        org.bukkit.entity.Creeper near = (org.bukkit.entity.Creeper) ctx.mobAi(EntityType.CREEPER, 3, 0, 0);
        org.bukkit.entity.Creeper far = (org.bukkit.entity.Creeper) ctx.mobAi(EntityType.CREEPER, scare.settings().radius() + 5, 0, 0);
        LivingEntity bait = ctx.mob(EntityType.ZOMBIE, 0, 0, 0);
        ctx.later(10, () -> {   // once they stand on the floor
            near.setTarget(bait);
            far.setTarget(bait);
            int n = scare.scareAround(ctx.at);
            ctx.check(n == 1, "one creeper in range scared (" + n + ")");
            ctx.check(near.getTarget() == null, "it dropped its target");
            ctx.check(near.getPathfinder().hasPath(), "it runs away (has a path)");
            ctx.check(far.getTarget() == bait, "the one out of range kept its target");
        });
        ctx.later(14, () -> {   // no explosions in the test sky
            near.remove();
            far.remove();
        });
    }

    /** Fire Fizz: a bubble through a fire block puts it out; a campfire is left alone; a burning ally is put out. */
    static void fireFizz(NarashiTest.Ctx ctx, FireFizz fizz) {
        org.bukkit.World w = ctx.at.getWorld();
        org.bukkit.block.Block floor = ctx.at.clone().add(0, -1, 0).getBlock(), fire = ctx.at.getBlock();
        org.bukkit.block.Block floor2 = ctx.at.clone().add(2, -1, 0).getBlock(), camp = ctx.at.clone().add(2, 0, 0).getBlock();
        floor.setType(org.bukkit.Material.NETHERRACK, false);
        fire.setType(org.bukkit.Material.FIRE, false);
        floor2.setType(org.bukkit.Material.STONE, false);
        camp.setType(org.bukkit.Material.CAMPFIRE, false);
        boolean popped = fizz.touch(null, w, ctx.at.toVector().add(new org.bukkit.util.Vector(0, 0.6, 0)));
        ctx.check(popped && fire.getType() == org.bukkit.Material.AIR, "fire block put out, bubble popped");
        boolean campHit = fizz.touch(null, w, camp.getLocation().add(0.5, 0.5, 0.5).toVector());
        ctx.check(!campHit && camp.getType() == org.bukkit.Material.CAMPFIRE, "campfire left alone");
        LivingEntity ally = ctx.mob(EntityType.ZOMBIE, -3, 0, 0);   // stand-in for a burning ally player
        ally.setFireTicks(200);
        ctx.check(fizz.fizz(ally) && ally.getFireTicks() <= 0, "burning ally put out");
        ctx.later(2, () -> {
            for (org.bukkit.block.Block b : java.util.List.of(fire, camp, floor, floor2)) b.setType(org.bukkit.Material.AIR, false);
        });
    }

    /** Sunset Shimmer: the stream palette is the warmer ramp at sunset and normal otherwise. */
    static void sunsetShimmer(NarashiTest.Ctx ctx, SunsetShimmer shimmer, BubbleStream stream) {
        org.bukkit.World w = ctx.at.getWorld();
        shimmer.forced = true;
        ctx.check(stream.palette(w) == com.houseofel.weapons.fx.BubbleFx.Pal.S, "sunset: warmer bands");
        shimmer.decorate(w, ctx.at.toVector());
        shimmer.decorateBig(w, ctx.at.toVector(), 1.2);
        shimmer.forced = false;
        ctx.check(stream.palette(w) == com.houseofel.weapons.fx.BubbleFx.Pal.N, "otherwise: normal bands");
        shimmer.forced = null;
        ctx.ok("world time now " + w.getTime() + " -> " + stream.palette(w));
    }
}
