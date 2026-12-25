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

    /**
     * Ride bubble (2026-12-22) with a stand-in rider and scripted keys: lifts while she channels, stops for a ceiling,
     * flies like creative, holding crouch sinks, tapping it gets off, everything cleaned up.
     */
    static void ride(NarashiTest.Ctx ctx, BubbleRide rides) {
        LivingEntity her = ctx.mobAi(EntityType.ZOMBIE, 0, 0, 0);
        if (her instanceof org.bukkit.entity.Mob m) m.setAware(false);
        java.util.List<org.bukkit.block.Block> built = new java.util.ArrayList<>();
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            built.add(ctx.at.clone().add(dx, -1, dz).getBlock());   // a floor
            built.add(ctx.at.clone().add(dx, 1, 6 + dz).getBlock());    // and a low roof beside it
        }
        for (int dy = 0; dy < 14; dy++) for (int dx = -2; dx <= 2; dx++) built.add(ctx.at.clone().add(dx, dy, 14).getBlock());   // a wall south
        built.forEach(b -> b.setType(org.bukkit.Material.STONE, false));
        LivingEntity cramped = ctx.mob(EntityType.ZOMBIE, 0, 0, 6);
        BubbleRide.Keys[] keys = {BubbleRide.Keys.NONE};
        ctx.check(rides.start(cramped, () -> BubbleRide.Keys.NONE, ctx.at.getY() + 12, false) == null, "no room over her head: no bubble");
        BubbleRide.Ride r = rides.start(her, () -> keys[0], ctx.at.getY() + 12, false);
        ctx.check(r != null && her.getVehicle() != null && rides.lifting(her.getUniqueId()), "she sits on it, it is lifting");
        if (r == null) {
            built.forEach(b -> b.setType(org.bukkit.Material.AIR, false));
            return;
        }
        org.bukkit.entity.Entity seat = her.getVehicle();
        for (int i = 1; i <= 50; i++) ctx.later(i, () -> rides.held(her.getUniqueId()));
        double[] y = new double[3];
        ctx.later(20, () -> y[0] = r.at.getY());
        ctx.later(40, () -> ctx.check(Math.abs(r.at.getY() - y[0] - 3.5) < 0.4 && rides.lifting(her.getUniqueId()),
                "lifts " + BigBubble.round(r.at.getY() - y[0]) + " blocks in a second"));
        ctx.later(48, () -> keys[0] = BubbleRide.Keys.of(0, 0, false, true, false));     // still crouching as she lets go ...
        ctx.later(66, () -> {
            ctx.check(!rides.lifting(her.getUniqueId()) && rides.riding(her.getUniqueId()) && Math.abs(r.move.getY()) < 0.01,
                    "let go: she steers; the crouch from channeling neither sinks nor drops her");
            keys[0] = BubbleRide.Keys.of(1, 0, false, false, false);                      // forward (yaw 0 = south)
        });
        ctx.later(76, () -> y[1] = r.at.getZ());
        ctx.later(130, () -> {
            double z = r.at.getZ() - ctx.at.getZ();
            ctx.check(z > 12.5 && z < 13.4, "flew south and stopped at the wall (" + BigBubble.round(z) + ")");
            ctx.check(her.getVehicle() == seat && her.getLocation().distance(seat.getLocation()) < 1, "still sitting on it");
            keys[0] = BubbleRide.Keys.of(-1, 0, false, false, false);
        });
        ctx.later(150, () -> {
            keys[0] = BubbleRide.Keys.of(0, 0, true, false, false);
            y[1] = r.at.getY();
        });
        ctx.later(170, () -> {
            double up = r.at.getY() - y[1];
            ctx.check(up > 6 && up < 8, "jump key: up " + BigBubble.round(up) + " blocks in a second");
            keys[0] = BubbleRide.Keys.of(0, 0, false, true, false);
            y[2] = r.at.getY();
        });
        ctx.later(190, () -> {
            ctx.check(rides.riding(her.getUniqueId()) && r.at.getY() < y[2] - 3, "holding crouch: down " + BigBubble.round(y[2] - r.at.getY()) + " blocks, still on it");
            keys[0] = BubbleRide.Keys.NONE;
        });
        ctx.later(200, () -> {
            ctx.check(rides.riding(her.getUniqueId()), "letting go of a long crouch keeps her on it");
            keys[0] = BubbleRide.Keys.of(0, 0, false, true, false);
        });
        ctx.later(203, () -> keys[0] = BubbleRide.Keys.NONE);
        ctx.later(208, () -> {
            ctx.check(!rides.riding(her.getUniqueId()) && her.getVehicle() == null && !seat.isValid(), "a short crouch: off, the bubble pops");
            ctx.check(her.hasPotionEffect(PotionEffectType.SLOW_FALLING), "and she floats down");
            built.forEach(b -> b.setType(org.bukkit.Material.AIR, false));
        });
    }

    /**
     * Bedrock (Narashi's notes 2026-12-22): the client stays crouched the whole ride. That must neither pop the bubble, nor
     * sink it, nor hide her leaving; a "leave" left over from the lift is ignored.
     */
    static void rideBedrock(NarashiTest.Ctx ctx, BubbleRide rides) {
        LivingEntity her = ctx.mobAi(EntityType.ZOMBIE, 0, 0, 0);
        if (her instanceof org.bukkit.entity.Mob m) m.setAware(false);
        BubbleRide.Keys crouched = BubbleRide.Keys.of(0, 0, false, true, false);
        BubbleRide.Ride r = rides.start(her, () -> crouched, ctx.at.getY() + 8, true);
        ctx.check(r != null, "she sits on it");
        if (r == null) return;
        java.util.UUID id = her.getUniqueId();
        for (int i = 1; i <= 50; i++) ctx.later(i, () -> rides.held(id));
        ctx.later(30, () -> {
            rides.leave(id);
            ctx.check(rides.riding(id), "leave while it lifts: ignored");
        });
        double[] y = new double[1];
        for (int i = 51; i <= 66; i++) ctx.later(i, () -> {
            if (!r.lifting && r.flown < 5) rides.leave(id);
        });
        ctx.later(68, () -> {
            ctx.check(rides.riding(id) && !r.lifting, "leave right after letting go: ignored, she stays on it");
            y[0] = r.at.getY();
        });
        ctx.later(140, () -> {
            ctx.check(rides.riding(id) && Math.abs(r.at.getY() - y[0]) < 0.05, "crouched all along: it neither pops nor sinks");
            ((HELWeapons) org.bukkit.plugin.java.JavaPlugin.getProvidingPlugin(NarashiChecks.class)).bedrockLeave(id);
            ctx.check(!rides.riding(id) && her.getVehicle() == null && her.hasPotionEffect(PotionEffectType.SLOW_FALLING), "leave button: off, floats down");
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

    /**
     * Bubble Carry (reworked 2026-12-22): three cows circle a stand-in owner, evenly spaced and still centered while it
     * moves at sprint speed; no time limit; a nonstop stream never pops, a hit after a pause does; pass-through rules;
     * everything restored afterwards. Pets are never carried; Bubble Trap floats a zombie, then lets go.
     */
    static void carry(NarashiTest.Ctx ctx, BubbleCarry carry, BubbleStream stream, BigBubble big) {
        LivingEntity a = ctx.mobAi(EntityType.COW, 0, 0, 0), b = ctx.mobAi(EntityType.COW, 2, 0, 0);
        LivingEntity c = ctx.mobAi(EntityType.COW, -2, 0, 1), extra = ctx.mob(EntityType.COW, -5, 0, 3);
        java.util.List<LivingEntity> cows = java.util.List.of(a, b, c);
        LivingEntity zombie = ctx.mobAi(EntityType.ZOMBIE, 8, 0, 0);
        org.bukkit.entity.Wolf pet = (org.bukkit.entity.Wolf) ctx.mob(EntityType.WOLF, -4, 0, 0);
        pet.setTamed(true);
        ctx.check(carry.carriable(a) && !carry.carriable(pet) && !carry.carriable(zombie), "carriable: cow yes, tamed wolf no, zombie no");
        BubbleCarry.Held t = carry.trap(zombie, UUID.randomUUID());
        ctx.check(t != null && zombie instanceof org.bukkit.entity.Mob m && !m.isAware() && !zombie.hasGravity(), "zombie trapped: no AI, floating");
        ctx.check(carry.trap(zombie, UUID.randomUUID()) == null, "no second trap while trapped");
        ctx.later(carry.settings().trapMs() / 50 + 6, () -> ctx.check(zombie instanceof org.bukkit.entity.Mob m
                && m.isAware() && zombie.hasGravity() && !zombie.getScoreboardTags().contains(BubbleCarry.TAG), "trap ended: AI and gravity back"));

        UUID her = UUID.randomUUID();
        org.bukkit.Location anchor = ctx.at.clone().add(0, 0, 3);
        c.setCollidable(false);   // was like that before: must stay like that
        for (LivingEntity cow : cows) ctx.check(carry.hit(cow, her, anchor) == BubbleCarry.Hit.CAUGHT, "cow caught");
        ctx.check(!a.hasGravity() && !a.isCollidable() && inCarryTeam(a), "cow in a bubble: no gravity, pushes nobody");
        ctx.check(carry.hit(extra, her, anchor) == BubbleCarry.Hit.NOTHING && extra.hasGravity(), "a fourth one is not carried (max 3)");
        ctx.check(carry.hit(a, UUID.randomUUID(), anchor) == BubbleCarry.Hit.NOTHING, "someone else's bubble does nothing to it");

        int[] popped = {0};
        for (int i = 4; i <= 220; i += 4) ctx.later(i, () -> {   // she holds fire on the first cow for 11 s
            if (carry.hit(a, her, anchor) != BubbleCarry.Hit.NOTHING) popped[0]++;
        });
        double[] startAngle = {0};
        ctx.later(90, () -> {
            startAngle[0] = angle(a, anchor);
            circle(ctx, "standing", cows, anchor, carry.settings().radius(), 0.3);
        });
        ctx.later(100, () -> {
            double turned = Math.toDegrees(Math.IEEEremainder(angle(a, anchor) - startAngle[0], 2 * Math.PI));
            double want = Math.toDegrees(carry.settings().speed() / 2 / carry.settings().radius());
            ctx.check(Math.abs(turned - want) < want * 0.4, "goes round: " + BigBubble.round(turned) + " degrees in half a second (" + BigBubble.round(want) + " wanted)");
        });
        for (int i = 101; i <= 140; i++) ctx.later(i, () -> anchor.add(0, 0, 0.28));   // she sprints for 2 s
        ctx.later(140, () -> {
            org.bukkit.util.Vector mid = new org.bukkit.util.Vector();
            for (LivingEntity cow : cows) mid.add(cow.getLocation().toVector().subtract(anchor.toVector()).multiply(1 / 3.0));
            ctx.check(Math.abs(mid.getX()) < 0.3 && mid.getZ() > -0.3 && mid.getZ() < 0.9, "circle stays with her at a sprint (middle "
                    + BigBubble.round(mid.getZ()) + " blocks ahead of her, " + BigBubble.round(mid.getX()) + " to the side)");
        });

        ctx.later(170, () -> {   // what her bubbles run into: a carried cow only when she really shoots at it
            org.bukkit.util.Vector at = b.getBoundingBox().getCenter(), from = at.clone().add(new org.bukkit.util.Vector(0, 3, 0));
            ctx.check(hits(stream, her, b, from, false, false), "a plain bubble hits the carried cow");
            ctx.check(!hits(stream, her, b, from, true, false), "a bubble with an enemy target flies through it");
            ctx.check(!hits(stream, her, b, from, false, true), "a spread bubble flies through it");
            ctx.check(!hits(stream, UUID.randomUUID(), b, from, false, false), "someone else's bubble flies through it");
            BigBubble.Bubble bb = big.spawnFloating(her, ctx.at.getWorld(), ctx.at.toVector().add(new org.bukkit.util.Vector(0, 14, 0)), 1.0);
            ctx.check(!hits(stream, her, b, from, false, false), "flies through it while her Big Bubble floats");
            big.pop(bb, "narashi-test");
            org.bukkit.util.Vector free = extra.getBoundingBox().getCenter();
            ctx.check(hits(stream, her, extra, free.clone().add(new org.bukkit.util.Vector(0, 3, 0)), true, false), "a free cow still stops any bubble");
        });

        ctx.later(222, () -> {
            ctx.check(popped[0] == 0 && carry.held.containsKey(a.getUniqueId()), "11 s of nonstop hits never popped it (" + popped[0] + ")");
            ctx.check(carry.held.containsKey(b.getUniqueId()) && !b.hasGravity(), "a cow hit only once is still carried after 11 s");
            circle(ctx, "after 11 s", cows, anchor, carry.settings().radius(), 0.3);
        });
        ctx.later(246, () -> {   // 1.3 s after the last hit
            ctx.check(carry.hit(a, her, anchor) == BubbleCarry.Hit.POPPED, "a hit after a 1 s pause pops it");
            ctx.check(restored(a) && a.isCollidable() && a.hasPotionEffect(PotionEffectType.SLOW_FALLING),
                    "set down: gravity, collision, tag and team back, slow falling");
        });
        int[] again = {0};
        for (int i = 248; i <= 258; i += 2) ctx.later(i, () -> {
            if (carry.hit(a, her, anchor) != BubbleCarry.Hit.NOTHING) again[0]++;
        });
        ctx.later(260, () -> ctx.check(again[0] == 0 && !carry.held.containsKey(a.getUniqueId()), "the rest of the burst does not catch it again"));
        ctx.later(284, () -> {
            ctx.check(carry.hit(a, her, anchor) == BubbleCarry.Hit.CAUGHT, "after another pause it can be caught again");
            carry.releaseAll(her);   // what a logout does
            ctx.check(restored(a) && restored(b) && restored(c) && a.isCollidable() && b.isCollidable() && !c.isCollidable(),
                    "all set down; the one that never pushed still does not");
            // a crash mid-carry: the tag and the changes are still on the mob when its chunk loads
            extra.addScoreboardTag(BubbleCarry.TAG);
            extra.setGravity(false);
            extra.setCollidable(false);
            carry.restoreLeftover(extra);
            ctx.check(restored(extra) && extra.isCollidable(), "crash recovery: gravity, collision and tag back");
        });
    }

    private static boolean inCarryTeam(LivingEntity m) {
        var team = org.bukkit.Bukkit.getScoreboardManager().getMainScoreboard().getEntryTeam(m.getUniqueId().toString());
        return team != null && team.getName().equals(BubbleCarry.TEAM);
    }

    private static boolean restored(LivingEntity m) {
        return m.hasGravity() && !inCarryTeam(m) && !m.getScoreboardTags().contains(BubbleCarry.TAG)
                && !m.getScoreboardTags().contains(BubbleCarry.TAG_NO_COLLIDE);
    }

    private static double angle(LivingEntity m, org.bukkit.Location centre) {
        return Math.atan2(m.getLocation().getZ() - centre.getZ(), m.getLocation().getX() - centre.getX());
    }

    /** All on the circle, evenly spaced, at about 1 block up. */
    private static void circle(NarashiTest.Ctx ctx, String when, java.util.List<LivingEntity> mobs, org.bukkit.Location centre, double radius, double slack) {
        double r = radius, worst = 0, gap = 360, high = 0;
        for (LivingEntity m : mobs) {
            double dx = m.getLocation().getX() - centre.getX(), dz = m.getLocation().getZ() - centre.getZ();
            worst = Math.max(worst, Math.abs(Math.hypot(dx, dz) - r));
            high = Math.max(high, Math.abs(m.getLocation().getY() - centre.getY() - 1));
            for (LivingEntity o : mobs) {
                if (o != m) gap = Math.min(gap, Math.abs(Math.toDegrees(Math.IEEEremainder(angle(m, centre) - angle(o, centre), 2 * Math.PI))));
            }
        }
        ctx.check(worst < slack && high < 0.45, when + ": on the circle (at most " + BigBubble.round(worst) + " off, bob " + BigBubble.round(high) + ")");
        ctx.check(gap > 105, when + ": evenly spaced (closest two " + BigBubble.round(gap) + " degrees apart)");
    }

    /** Does a bubble flying straight down from {@code from} stop at this mob? */
    private static boolean hits(BubbleStream stream, UUID shooter, LivingEntity mob, org.bukkit.util.Vector from, boolean target, boolean spread) {
        var hit = stream.ray(shooter, mob.getWorld(), from, new org.bukkit.util.Vector(0, -1, 0), 4, target, spread);
        return hit != null && mob.equals(hit.getHitEntity());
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
