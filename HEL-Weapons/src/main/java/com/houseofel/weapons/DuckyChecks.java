package com.houseofel.weapons;

import com.houseofel.weapons.engine.WeaponRegistry;

/** duet-test checks for ducky's leek (see {@link NarashiTest}). Most of his kit needs him playing; rules are unit-tested. */
final class DuckyChecks {
    private DuckyChecks() {
    }

    /** The leek item: both forms, hold-to-use, right models. */
    static void item(NarashiTest.Ctx ctx, WeaponRegistry weapons, WeaponItems items) {
        var def = weapons.get(HELWeapons.DUCKY_LEEK).orElse(null);
        ctx.check(def != null && def.forms().size() == 2, "weapon registered with Leek + Aura forms");
        if (def == null) return;
        var stack = items.create(def, def.defaultForm());
        var held = items.read(stack).orElse(null);
        ctx.check(held != null && held.isForm(DuckyLeek.LEEK), "new leek starts in Leek Mode");
        ctx.check(stack.hasData(io.papermc.paper.datacomponent.DataComponentTypes.CONSUMABLE), "hold-to-use (for the Chop's hold)");
        ctx.check(String.valueOf(stack.getItemMeta().getItemModel()).equals("hel_weapons:ducky_leek_v2"), "model hel_weapons:ducky_leek_v2");
        items.setForm(stack, def.form(DuckyLeek.AURA).orElseThrow());
        ctx.check(items.read(stack).map(h -> h.isForm(DuckyLeek.AURA)).orElse(false)
                && String.valueOf(stack.getItemMeta().getItemModel()).equals("hel_weapons:ducky_aura_v2"), "Aura form + its model");
    }

    /** Rocket flight (Kyle 2027-01-02): what a shot does on the ground, at a wall, in the air, sitting, and what ends it. */
    static void flight(NarashiTest.Ctx ctx, LeekFlight flight, WeaponRegistry weapons, WeaponItems items) {
        org.bukkit.entity.Player p = org.bukkit.Bukkit.getPlayerExact("HelTest1");
        if (p == null) {
            ctx.fail("needs the test players: /heltest spawn 3 (dev only)");
            return;
        }
        org.bukkit.inventory.ItemStack held = p.getInventory().getItemInMainHand().clone();
        org.bukkit.Location home = p.getLocation(), high = home.clone().add(0, 30, 0);
        var def = weapons.get(HELWeapons.DUCKY_LEEK).orElseThrow();
        p.getInventory().setItemInMainHand(items.create(def, def.defaultForm()));
        org.bukkit.util.Vector down = new org.bukkit.util.Vector(0, -1, 0), ahead = new org.bukkit.util.Vector(0, 0, 1), up = new org.bukkit.util.Vector(0, 1, 0);
        boolean flew = p.getAllowFlight();
        ctx.later(2, () -> {
            if (p.isOnGround()) {
                flight.stepped(p, new org.bukkit.util.Vector(0, 0, .28));
                ctx.check(flight.shot(p, ahead) == LeekFlight.NONE && flight.idle(p), "on the ground, nothing close: no push");
                ctx.check(flight.shot(p, down) == LeekFlight.LIFTED && Math.abs(flight.given.getY() - .47) < .02 && flight.given.getZ() > .1,
                        "on the ground, firing down: lifted, and his running speed goes along (" + flight.given + ")");
            } else ctx.fail("HelTest1 does not stand on the ground");
            p.teleport(high);
        });
        ctx.later(4, () -> {
            p.setFallDistance(20);
            ctx.check(!p.isOnGround(), "in the air");
            flight.given = new org.bukkit.util.Vector();
            ctx.check(flight.shot(p, ahead) == LeekFlight.NONE && flight.given.lengthSquared() == 0 && flight.idle(p), "not a step from his game in the air: it hangs, no push");
            flight.stepped(p, new org.bukkit.util.Vector());
            ctx.check(flight.shot(p, ahead) == LeekFlight.NONE && flight.given.getZ() < -.1 && !flight.idle(p), "a level shot pushes him backwards (" + flight.given + ")");
            ctx.check(p.getFallDistance() < 1, "what is left of his fall is counted (" + p.getFallDistance() + ")");
            p.setFallDistance(20);
            flight.stepped(p, new org.bukkit.util.Vector(0, -2, 0));
            ctx.check(flight.shot(p, up) == LeekFlight.NONE && flight.given.getY() < 0 && p.getFallDistance() > 10, "firing up pushes him down and protects from nothing");
            flight.stepped(p, new org.bukkit.util.Vector(0, -2, 0));
            ctx.check(flight.shot(p, down) == LeekFlight.LIFTED && flight.given.getY() > 2 && p.getFallDistance() == 0, "firing down catches his fall at once (" + flight.given + ")");
            double cap = flight.settings().cap();
            flight.stepped(p, new org.bukkit.util.Vector(0, 0, -cap));
            for (int i = 0; i < 6; i++) flight.shot(p, ahead);
            ctx.check(flight.given.length() < cap, "the cap is " + Math.round(cap * 200) / 10.0 + " blocks a second");
        });
        ctx.later(5, () -> {
            p.getInventory().setItemInMainHand(null);
            flight.shot(p, ahead);
        });
        ctx.later(7, () -> {
            ctx.check(flight.idle(p), "leek put away: the push is over");
            flight.shot(p, ahead);
            p.teleport(home);
            ctx.check(flight.idle(p), "teleported: the push is over");
            org.bukkit.entity.Entity cart = p.getWorld().spawn(home, org.bukkit.entity.Minecart.class);
            cart.addPassenger(p);
            ctx.check(flight.shot(p, down) == LeekFlight.NONE && flight.idle(p), "sitting in something: no push");
            cart.eject();
            cart.remove();
            p.getInventory().setItemInMainHand(held);
            p.setAllowFlight(flew);
            p.setFallDistance(0);
            p.teleport(home);
        });
    }

    /** A test player gets his leek; {@code back} puts everything about him back as it was. */
    private static org.bukkit.entity.Player lend(NarashiTest.Ctx ctx, WeaponRegistry weapons, WeaponItems items, String form, int after) {
        org.bukkit.entity.Player p = org.bukkit.Bukkit.getPlayerExact("HelTest1");
        if (p == null) {
            ctx.fail("needs the test players: /heltest spawn 3 (dev only)");
            return null;
        }
        org.bukkit.inventory.ItemStack held = p.getInventory().getItemInMainHand().clone();
        org.bukkit.Location home = p.getLocation();
        org.bukkit.GameMode mode = p.getGameMode();
        boolean safe = p.isInvulnerable();
        double hp = p.getHealth();
        p.setGameMode(org.bukkit.GameMode.SURVIVAL);
        p.setInvulnerable(false);
        var def = weapons.get(HELWeapons.DUCKY_LEEK).orElseThrow();
        p.getInventory().setItemInMainHand(items.create(def, def.form(form).orElseThrow()));
        ctx.later(after, () -> {
            p.setSneaking(false);
            p.getInventory().setItemInMainHand(held);
            p.setGameMode(mode);
            p.setInvulnerable(safe);
            p.setHealth(hp);
            p.setFallDistance(0);
            p.teleport(home);
        });
        return p;
    }

    /** One blow from this side (degrees from where he looks). @return it did him harm */
    private static boolean hurt(org.bukkit.entity.Player p, org.bukkit.entity.LivingEntity by, double side, double damage) {
        org.bukkit.Location l = p.getLocation();
        double a = Math.toRadians(l.getYaw() + side);
        by.teleport(l.clone().add(-Math.sin(a) * 2, 0, Math.cos(a) * 2));
        p.setNoDamageTicks(0);
        p.setHealth(20);
        p.damage(damage, org.bukkit.damage.DamageSource.builder(org.bukkit.damage.DamageType.MOB_ATTACK).withDirectEntity(by).withCausingEntity(by).build());
        return p.isDead() || p.getHealth() < 20;
    }

    /** The guard (ducky + Kyle 2027-01-02): like a shield in front, nothing behind him, an axe takes it down, nothing stays. */
    static void guard(NarashiTest.Ctx ctx, LeekGuard guard, LeekPose pose, ReturnTo39 back, WeaponRegistry weapons, WeaponItems items) {
        org.bukkit.entity.Player p = lend(ctx, weapons, items, DuckyLeek.AURA, 330);
        if (p == null) return;
        int used = back.usedToday(p);
        back.setUsed(p, 0);
        org.bukkit.entity.Mob[] mob = new org.bukkit.entity.Mob[1];
        ctx.later(2, () -> {
            mob[0] = (org.bukkit.entity.Mob) ctx.mob(org.bukkit.entity.EntityType.HUSK, 3, 0, 0);
            mob[0].setAI(false);
            mob[0].getEquipment().clear();
            ctx.check(hurt(p, mob[0], 0, 2), "no guard: a blow hurts");
            guard.click(p);
            ctx.check(hurt(p, mob[0], 0, 2), "just raised: not yet");
        });
        ctx.later(9, () -> {
            ctx.check(guard.up(p) && pose.playing(p) != null && pose.playing(p).guards(), "one click: the guard is up (" + pose.playing(p) + ")");
            ctx.check(!hurt(p, mob[0], 0, 6) && !hurt(p, mob[0], 85, 6) && !hurt(p, mob[0], -85, 6), "from the front half: nothing gets through");
            ctx.check(pose.playing(p) == com.houseofel.weapons.engine.LeekClip.GUARD_HIT, "he shows the blow");
            ctx.check(hurt(p, mob[0], 95, 2) && hurt(p, mob[0], 180, 2), "from the side behind him and from his back: it hurts");
            p.setNoDamageTicks(0);
            p.setHealth(20);
            p.damage(2, org.bukkit.damage.DamageSource.builder(org.bukkit.damage.DamageType.MAGIC).withDirectEntity(mob[0]).withCausingEntity(mob[0]).build());
            ctx.check(p.getHealth() < 20, "what goes through a shield goes through it, too");
            ctx.check(!hurt(p, mob[0], 0, 1000) && back.usedToday(p) == 0, "a deadly blow is stopped and Return to 39 s Ago stays unused");
        });
        ctx.later(40, () -> ctx.check(!guard.up(p) && guard.idle(p), "a second after the click it is down again"));
        for (int t = 50; t <= 98; t += 8) ctx.later(t, () -> guard.held(p, true));          // as our mod says it
        ctx.later(60, () -> p.setSneaking(true));
        ctx.later(85, () -> {
            ctx.check(guard.up(p) && pose.playing(p) == com.houseofel.weapons.engine.LeekClip.GUARD_LOW, "held down and crouching: he goes on guarding (" + pose.playing(p) + ")");
            ctx.check(!hurt(p, mob[0], 0, 6) && pose.playing(p) == com.houseofel.weapons.engine.LeekClip.GUARD_LOW_HIT, "and it holds");
            p.setSneaking(false);
        });
        ctx.later(97, () -> ctx.check(guard.up(p), "still up after " + 47 + " ticks"));
        ctx.later(130, () -> {
            ctx.check(guard.idle(p), "the mod has gone quiet: down by itself");
            guard.held(p, true);
        });
        ctx.later(145, () -> {
            ctx.check(guard.up(p), "up again");
            mob[0].getEquipment().setItemInMainHand(new org.bukkit.inventory.ItemStack(org.bukkit.Material.IRON_AXE));
            ctx.check(!hurt(p, mob[0], 0, 6), "an axe: this blow is stopped");
            ctx.check(!guard.up(p) && guard.broken(p) == 100, "but the guard is out for 5 s (" + guard.broken(p) + " ticks)");
            guard.held(p, true);
            guard.click(p);
        });
        ctx.later(155, () -> {
            ctx.check(!guard.up(p) && guard.idle(p), "and cannot be raised");
            guard.held(p, false);
        });
        ctx.later(250, () -> guard.click(p));
        ctx.later(257, () -> {
            ctx.check(guard.up(p), "after 5 s it can");
            p.getInventory().setItemInMainHand(null);
        });
        ctx.later(259, () -> {
            ctx.check(guard.idle(p) && pose.playing(p) == null, "leek put away: nothing of it is left");
            back.setUsed(p, used);
            mob[0].remove();
        });
    }

    /** The Shift stance: down and up, the shot behind him, the slash-throw. */
    static void stance(NarashiTest.Ctx ctx, LeekPose pose, NoteBullets bullets, LeekFlight flight, LeekPearl pearl, PearlLook flights, BigBubble big, WeaponRegistry weapons, WeaponItems items) {
        org.bukkit.entity.Player p = lend(ctx, weapons, items, DuckyLeek.LEEK, 260);
        if (p == null) return;
        ctx.later(4, () -> p.setSneaking(true));
        ctx.later(8, () -> ctx.check(pose.shown(p) == com.houseofel.weapons.engine.LeekClip.LEEK_ST_IN, "he goes down (" + pose.shown(p) + ")"));
        ctx.later(20, () -> {
            ctx.check(pose.shown(p) == com.houseofel.weapons.engine.LeekClip.LEEK_ST && pose.low(p), "he is down (" + pose.shown(p) + ")");
            org.bukkit.util.Vector look = p.getLocation().getDirection();
            flight.given = new org.bukkit.util.Vector();
            flight.stepped(p, new org.bukkit.util.Vector());
            bullets.behind(p);
            ctx.check(flight.given.dot(look) > .1, "the shot behind him pushes him to where he looks (" + flight.given + ")");
            ctx.check(pose.playing(p) == com.houseofel.weapons.engine.LeekClip.BACK_SHOT, "he fires backwards");
        });
        ctx.later(24, () -> {
            bullets.behind(p);
            ctx.check(pose.playing(p) != null && pose.playing(p).name().startsWith("BACK_NEXT"), "the next one only kicks (" + pose.playing(p) + ")");
        });
        ctx.later(45, () -> {
            ctx.check(pose.playing(p) == null && pose.shown(p) == com.houseofel.weapons.engine.LeekClip.LEEK_ST, "then he is in the stance again (" + pose.shown(p) + ")");
            p.setSneaking(false);
        });
        ctx.later(48, () -> ctx.check(pose.shown(p) == com.houseofel.weapons.engine.LeekClip.LEEK_ST_OUT, "he gets up (" + pose.shown(p) + ")"));
        ctx.later(62, () -> {
            ctx.check(pose.shown(p) == com.houseofel.weapons.engine.LeekClip.LEEK_READY, "and stands (" + pose.shown(p) + ")");
            p.setSneaking(true);
        });
        ctx.later(80, () -> {
            org.bukkit.Location up = p.getLocation();
            up.setPitch(-35);
            p.teleport(up);
            pearl.launch(p, p.getInventory().getItemInMainHand());
            ctx.check(pose.playing(p) == com.houseofel.weapons.engine.LeekClip.SLASH_THROW && flights.count() == 1, "the slash: the leek flies (" + pose.playing(p) + ")");
        });
        ctx.later(190, () -> ctx.check(flights.count() == 0 && (pose.playing(p) == null || pose.playing(p) == com.houseofel.weapons.engine.LeekClip.PEARL_LAND), "landed, the leek is back (" + pose.playing(p) + ")"));
        BigBubble.Bubble[] bubble = new BigBubble.Bubble[1];
        ctx.later(203, () -> {
            org.bukkit.util.Vector back = p.getEyeLocation().getDirection().normalize().multiply(-3.5);
            bubble[0] = big.spawnFloating(java.util.UUID.randomUUID(), p.getWorld(), p.getLocation().toVector().add(new org.bukkit.util.Vector(0, .85, 0)).add(back), 1.0);
            bubble[0].pinned = true;
            bullets.behind(p);
        });
        ctx.later(212, () -> {
            ctx.check(bubble[0].notesFed == 1 && !bubble[0].popped, "a note fired backwards feeds Narashi's Big Bubble (" + bubble[0].notesFed + ")");
            bubble[0].popped = true;
        });
        ctx.later(240, () -> {
            ctx.check(pose.playing(p) == null, "and all is over");
            org.bukkit.entity.Entity cart = p.getWorld().spawn(p.getLocation(), org.bukkit.entity.Minecart.class);
            cart.addPassenger(p);
            ctx.check(!pose.low(p), "sitting in something: no stance");
            cart.eject();
            cart.remove();
        });
    }

    /** He switches to Aura Mode and is killed in the same moment: Return to 39 s Ago has a place for him. */
    static void auraSpot(NarashiTest.Ctx ctx, DuckyLeek leek, ReturnTo39 back, WeaponRegistry weapons, WeaponItems items) {
        org.bukkit.entity.Player p = org.bukkit.Bukkit.getPlayerExact("HelTest1");
        if (p == null) {
            ctx.fail("needs the test players: /heltest spawn 3 (dev only)");
            return;
        }
        org.bukkit.inventory.ItemStack held = p.getInventory().getItemInMainHand().clone();
        org.bukkit.Location home = p.getLocation();
        org.bukkit.GameMode mode = p.getGameMode();
        int used = back.usedToday(p);
        var def = weapons.get(HELWeapons.DUCKY_LEEK).orElseThrow();
        p.setGameMode(org.bukkit.GameMode.SURVIVAL);
        boolean safe = p.isInvulnerable();
        p.setInvulnerable(false);                             // test players are
        back.setUsed(p, 0);
        p.getInventory().setItemInMainHand(items.create(def, def.defaultForm()));
        ctx.later(25, () -> {                                 // Leek Mode for over a second: nothing is saved from before
            p.setHealth(15);
            p.setNoDamageTicks(0);
            leek.switchMode(p, leek.leek(p).orElseThrow());
            p.damage(1000);
            ctx.check(!p.isDead() && back.usedToday(p) == 1, "killed in the tick of the switch: he returns");
            ctx.check(!p.isDead() && p.getHealth() == 15 && leek.leek(p).map(h -> h.isForm(DuckyLeek.LEEK)).orElse(false), "with the health he had, in Leek Mode");
        });
        ctx.later(40, () -> {
            back.setUsed(p, used);
            p.getInventory().setItemInMainHand(held);
            p.setGameMode(mode);
            p.setInvulnerable(safe);
            p.teleport(home);
        });
    }

    /** Notes x Big Bubble: a note segment reaching a Big Bubble feeds it (counted as notes). */
    static void noteFeed(NarashiTest.Ctx ctx, BigBubble big, BubbleFeeding feeding) {
        org.bukkit.util.Vector c = ctx.at.toVector().add(new org.bukkit.util.Vector(0, 2, 0));
        BigBubble.Bubble b = big.spawnFloating(java.util.UUID.randomUUID(), ctx.at.getWorld(), c, 1.0);
        b.pinned = true;
        boolean fed = feeding.feedFromNotes(java.util.UUID.randomUUID(), ctx.at.getWorld(), c.clone().add(new org.bukkit.util.Vector(-3, 0, 0)),
                new org.bukkit.util.Vector(1, 0, 0), 4, 1.0);
        ctx.check(fed && b.fed == 1 && b.notesFed == 1, "a note fed the Big Bubble (fed " + b.fed + ", notes " + b.notesFed + ")");
        ctx.check(!b.popped, "notes feed, never detonate");
        ctx.later(2, () -> b.popped = true);
    }

    /** Return to 39 s Ago: the safety check on saved spots (air over ground = safe; in a block / over the void = not). */
    static void return39(NarashiTest.Ctx ctx) {
        org.bukkit.block.Block floor = ctx.at.clone().add(0, -1, 0).getBlock();
        floor.setType(org.bukkit.Material.STONE, false);
        ctx.check(ReturnTo39.safe(ctx.at), "standing on a block: safe");
        ctx.check(!ReturnTo39.safe(ctx.at.clone().add(0, -1, 0)), "inside a block: not safe");
        ctx.check(!ReturnTo39.safe(ctx.at.clone().add(5, 40, 5)), "over 40+ blocks of air: not safe");
        ctx.later(2, () -> floor.setType(org.bukkit.Material.AIR, false));
    }

    /** Sparkly Molotov: the cap-size boom hits a husk 3 blocks away; the first small fizz doesn't reach it. */
    static void molotov(NarashiTest.Ctx ctx, SonicSpeed sonic) {
        org.bukkit.entity.LivingEntity near = ctx.mob(org.bukkit.entity.EntityType.HUSK, 3, 0, 0);
        double hp = near.getHealth();
        int small = sonic.molotov(ctx.at, null, sonic.settings().step());
        ctx.check(small == 0 && near.getHealth() == hp, "first-hop fizz: small, doesn't reach 3 blocks");
        int big = sonic.molotov(ctx.at, null, sonic.settings().cap());
        ctx.check(big == 1 && near.getHealth() < hp, "at the cap: big boom hits it (" + hp + " -> " + near.getHealth() + ")");
    }

    /** All Might Chop: no damage taken = no damage dealt (only the push); 12 taken = 12 to every enemy in the radius. */
    static void chop(NarashiTest.Ctx ctx, AllMightChop chop) {
        org.bukkit.entity.LivingEntity a = ctx.mob(org.bukkit.entity.EntityType.HUSK, 1, 0, 0);
        org.bukkit.entity.LivingEntity far = ctx.mob(org.bukkit.entity.EntityType.HUSK, chop.settings().radius() + 4, 0, 0);
        double hp = a.getHealth();
        int n0 = chop.slamAt(ctx.at, null, 0);
        ctx.check(n0 == 1 && a.getHealth() == hp, "zero taken: zero damage (no base damage)");
        int n = chop.slamAt(ctx.at, null, 12);
        ctx.check(n == 1 && hp - a.getHealth() >= 11.9, "12 taken in the stance -> 12 to the husk in range (" + (hp - a.getHealth()) + ")");
        ctx.check(far.getHealth() == far.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue(), "the far one untouched");
    }

    /**
     * Return to 39 s Ago during the Chop (Kyle 2026-12-24, decision 6), with three test players at once: the killing hit comes in the
     * stance, in the swing before the slam, and after the slam. He is himself again, nothing lands afterwards, and only a slam
     * that has landed costs its cooldown.
     */
    static void chopReturn(NarashiTest.Ctx ctx, AllMightChop chop, ReturnTo39 back, WeaponRegistry weapons, WeaponItems items, ChopLook look) {
        int[] kill = {20, 25 + 10, 25 + com.houseofel.weapons.engine.ChopSwing.IMPACT + 4};
        String[] when = {"in the stance", "in the swing before the slam", "after the slam"};
        for (int i = 0; i < 3; i++) {
            org.bukkit.entity.Player p = org.bukkit.Bukkit.getPlayerExact("HelTest" + (i + 1));
            if (p == null) {
                ctx.fail("needs the test players: /heltest spawn 3 (dev only)");
                return;
            }
            boolean landed = i == 2;
            String w = when[i];
            int at = kill[i], used = back.usedToday(p);
            var def = weapons.get(HELWeapons.DUCKY_LEEK).orElseThrow();
            var stack = items.create(def, def.form(DuckyLeek.AURA).orElseThrow());
            var held = p.getInventory().getItemInMainHand().clone();
            var speed = p.getAttribute(org.bukkit.attribute.Attribute.MOVEMENT_SPEED);
            var jump = p.getAttribute(org.bukkit.attribute.Attribute.JUMP_STRENGTH);
            p.getInventory().setItemInMainHand(stack);
            p.setGameMode(org.bukkit.GameMode.SURVIVAL);
            p.setInvulnerable(false);                         // the test players are, as they come
            p.setHealth(20);
            back.setUsed(p, 0);
            org.bukkit.Location home = p.getLocation(), there = home.clone().add(6 + 20 * i, 0, 0);   // apart: the third one's slam is a real one
            there.setY(there.getWorld().getHighestBlockYAt(there) + 1);
            double[] was = new double[3];
            org.bukkit.entity.LivingEntity[] husk = new org.bukkit.entity.LivingEntity[1];
            ctx.later(45, () -> {                             // he has been here for two seconds: a place to return to
                p.teleport(there);
                was[0] = speed.getValue();
                was[1] = jump.getValue();
                ctx.check(chop.begin(p, 25) && speed.getValue() == 0 && jump.getValue() == 0, w + ": he is in it, rooted");
                org.bukkit.util.Vector ahead = there.getDirection().setY(0).normalize().multiply(3);
                husk[0] = (org.bukkit.entity.LivingEntity) there.getWorld().spawnEntity(there.clone().add(ahead), org.bukkit.entity.EntityType.HUSK);
                husk[0].setAI(false);
                husk[0].setSilent(true);
                husk[0].setPersistent(false);
            });
            ctx.later(55, () -> p.damage(6));
            ctx.later(45 + at, () -> {
                was[2] = husk[0].getHealth();
                ctx.check(landed ? was[2] < 20 && chop.cooling(p) : was[2] == 20 && chop.taken(p) >= 6, w + ": before the killing hit (husk " + was[2] + ")");
                p.setNoDamageTicks(0);
                p.damage(1000);
                ctx.check(!p.isDead() && p.getLocation().distance(home) < 1, w + ": he returned");
                ctx.check(!chop.in(p) && speed.getValue() == was[0] && jump.getValue() == was[1], w + ": out of the Chop, walks and jumps");
                ctx.check(items.held(p).orElseThrow().isForm(DuckyLeek.LEEK), w + ": back in Leek Mode");
                ctx.check(chop.cooling(p) == landed, w + (landed ? ": the slam that landed keeps its cooldown" : ": no cooldown spent"));
            });
            ctx.later(45 + at + 50, () -> {
                ctx.check(husk[0].getHealth() == was[2], w + ": nothing lands afterwards");
                ctx.check(!chop.in(p) && speed.getValue() == was[0], w + ": still free");
                ctx.check(items.held(p).orElseThrow().isForm(DuckyLeek.LEEK), w + ": still in Leek Mode");
                husk[0].remove();
                back.setUsed(p, used);
                p.setInvulnerable(true);
                p.getInventory().setItemInMainHand(held);
                p.setHealth(20);
                p.teleport(home);
            });
        }
        java.util.function.Supplier<java.util.List<String>> pieces = () -> org.bukkit.Bukkit.getPlayerExact("HelTest1").getWorld()
                .getEntitiesByClass(org.bukkit.entity.ItemDisplay.class).stream().map(d -> d.getItemStack().getItemMeta())
                .map(m -> m == null || !m.hasItemModel() ? "" : m.getItemModel().getKey())
                .filter(m -> m.matches(".*leek_(giant|rider|fed\\d|stage.*|slam.*|after|hit)")).toList();
        ctx.later(88, () -> ctx.check(!pieces.get().isEmpty(), "while one of them slams: " + pieces.get().size() + " pieces are up"));
        ctx.later(140, () -> ctx.check(look.count() == 0 && pieces.get().isEmpty(), "no piece of a giant leek left " + pieces.get() + " " + look.count()));
    }

    /** Every return ends in Leek Mode (ducky 2027-01-01): while he channels a switch, with leeks anywhere on him, the day's 4th; none left = no change. */
    static void leekReturn(NarashiTest.Ctx ctx, DuckyLeek leek, ReturnTo39 back, WeaponRegistry weapons, WeaponItems items, LeekPose pose) {
        var def = weapons.get(HELWeapons.DUCKY_LEEK).orElseThrow();
        java.util.function.Supplier<org.bukkit.inventory.ItemStack> aura = () -> items.create(def, def.form(DuckyLeek.AURA).orElseThrow());
        String[] when = {"channelling a switch", "two Aura leeks, in the off hand and the bag", "the 4th return", "none left today"};
        for (int i = 0; i < 4; i++) {
            org.bukkit.entity.Player p = org.bukkit.Bukkit.getPlayerExact("HelTest" + (i + 1));
            if (p == null) {
                ctx.fail("needs the test players: /heltest spawn 4 (dev only)");
                return;
            }
            int k = i, used = back.usedToday(p);
            String w = when[i];
            var inv = p.getInventory();
            var before = inv.getContents();
            org.bukkit.Location home = p.getLocation();
            inv.clear();
            if (k == 1) {
                inv.setItemInOffHand(aura.get());
                inv.setItem(20, aura.get());
                inv.setItem(21, items.create(def, def.form(DuckyLeek.LEEK).orElseThrow()));
            } else inv.setItemInMainHand(aura.get());
            p.setGameMode(org.bukkit.GameMode.SURVIVAL);
            p.setInvulnerable(false);
            p.setHealth(20);
            back.setUsed(p, k == 2 ? 3 : k == 3 ? 4 : 0);
            ctx.later(45, () -> {
                p.teleport(home.clone().add(5, 0, 0));
                if (k == 0) ctx.check(leek.beginSwitch(p), w + ": the channel runs");
            });
            ctx.later(65, () -> {
                p.setNoDamageTicks(0);
                if (k == 3) {                                 // a hit that would kill him, without the dying
                    @SuppressWarnings("removal") var hit = new org.bukkit.event.entity.EntityDamageEvent(p, org.bukkit.event.entity.EntityDamageEvent.DamageCause.CUSTOM,
                            org.bukkit.damage.DamageSource.builder(org.bukkit.damage.DamageType.GENERIC).build(), 1000d);
                    back.onDamage(hit);
                    ctx.check(!hit.isCancelled() && leek.aura(p) && !leek.cooling(p), w + ": no return, still Aura Mode, no cooldown");
                    return;
                }
                p.damage(1000);
                ctx.check(!p.isDead() && p.getLocation().distance(home) < 1, w + ": he returned");
                ctx.check(!leek.aura(p) && leek.channelProgress(p.getUniqueId()) < 0 && leek.cooling(p), w + ": Leek Mode, no channel, the switch waits");
                if (k != 1) ctx.check(pose.playing(p) == com.houseofel.weapons.engine.LeekClip.RETURN_39, w + ": the return's own clip plays");
                if (k == 2) ctx.check(Math.abs(p.getHealth() - 18) < .01, w + ": 90% health (" + p.getHealth() + ")");
                if (k == 1) ctx.check(java.util.Arrays.stream(inv.getContents()).filter(x -> items.read(x).isPresent()).count() == 3, w + ": all three leeks still there");
            });
            ctx.later(120, () -> {
                if (k != 3) ctx.check(!leek.aura(p), w + ": still Leek Mode, nothing switched later");
                inv.setContents(before);
                back.setUsed(p, used);
                p.setInvulnerable(true);
                p.setHealth(20);
                p.teleport(home);
            });
        }
    }

    /** The boom: only for a Chop held to the end, for everyone who sees it. 1 chops to the end, 2 lets go early, 3 stands at the edge, 4 just outside. */
    static void chopBoom(NarashiTest.Ctx ctx, AllMightChop chop, WeaponRegistry weapons, WeaponItems items, double range) {
        org.bukkit.entity.Player[] p = new org.bukkit.entity.Player[4];
        org.bukkit.inventory.ItemStack[] held = new org.bukkit.inventory.ItemStack[4];
        org.bukkit.Location[] home = new org.bukkit.Location[4];
        var def = weapons.get(HELWeapons.DUCKY_LEEK).orElseThrow();
        for (int i = 0; i < 4; i++) {
            p[i] = org.bukkit.Bukkit.getPlayerExact("HelTest" + (i + 1));
            if (p[i] == null) {
                ctx.fail("needs the test players: /heltest spawn 4 (dev only)");
                return;
            }
            held[i] = p[i].getInventory().getItemInMainHand().clone();
            home[i] = p[i].getLocation();
        }
        org.bukkit.Location at = home[0].clone();
        p[2].teleport(at.clone().add(range - 1, 0, 0));
        p[3].teleport(at.clone().add(range + 1, 0, 0));
        for (int i = 0; i < 2; i++) p[i].getInventory().setItemInMainHand(items.create(def, def.form(DuckyLeek.AURA).orElseThrow()));
        int end = com.houseofel.weapons.engine.ChopSwing.IMPACT + 3, full = chop.settings().maxTicks();
        ctx.later(5, () -> {
            chop.heard = null;
            ctx.check(chop.begin(p[1], full - 2), "let go a moment early");
        });
        ctx.later(5 + full + end, () -> {
            ctx.check(chop.cooling(p[1]) && chop.heard == null, "it slams, without the boom");
            ctx.check(chop.begin(p[0], 1000), "held to the end");
        });
        ctx.later(5 + 2L * (full + end), () -> {
            var ears = chop.heard == null ? java.util.List.<org.bukkit.entity.Player>of() : chop.heard;
            ctx.check(chop.cooling(p[0]) && ears.contains(p[0]), "it slams with the boom, he hears it himself");
            ctx.check(ears.contains(p[2]) && !ears.contains(p[3]), "heard " + (range - 1) + " blocks away, not at " + (range + 1));
            for (int i = 0; i < 4; i++) {
                p[i].getInventory().setItemInMainHand(held[i]);
                p[i].teleport(home[i]);
            }
        });
    }

    /** A leek from before 2027-01-01 gets its new words and nothing else. */
    static void words(NarashiTest.Ctx ctx, WeaponRegistry weapons, WeaponItems items) {
        var def = weapons.get(HELWeapons.DUCKY_LEEK).orElseThrow();
        var fresh = items.create(def, def.form(DuckyLeek.AURA).orElseThrow());
        ctx.check(fresh.lore().size() == 1 && net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(fresh.lore().get(0)).equals(def.tagline()),
                "a new one says: " + def.tagline());
        var gray = fresh.lore().get(0).style();
        var mine = net.kyori.adventure.text.Component.text("ducky's own line");
        var old = fresh.clone();
        old.addUnsafeEnchantment(org.bukkit.enchantments.Enchantment.LOOTING, 2);
        old.editMeta(m -> m.customName(net.kyori.adventure.text.Component.text("Leeky")));
        var want = old.clone();
        want.lore(java.util.List.of(mine, fresh.lore().get(0)));
        old.lore(java.util.List.of(mine, net.kyori.adventure.text.Component.text(DuckyLeek.OLD_TAGLINE, gray)));
        var inv = org.bukkit.Bukkit.createInventory(null, 9);
        inv.setItem(4, old);
        ctx.check(items.replaceTagline(inv, def.id(), DuckyLeek.OLD_TAGLINE) == 1 && want.equals(inv.getItem(4)), "the old one: new words; name, enchantment, mode and his own line stay");
        ctx.check(items.replaceTagline(inv, def.id(), DuckyLeek.OLD_TAGLINE) == 0, "only once");
    }

    /** The looks of skills 6 and 7 on three test players: each begins, ends by itself or with whoever has it, and nothing stays. */
    static void looks(NarashiTest.Ctx ctx, WeaponRegistry weapons, WeaponItems items, LeekPose pose, ReturnLook back, LeekPearl pearl, PearlLook flights,
                      EncoreLook encore, com.houseofel.weapons.fx.ScytheFx fx) {
        org.bukkit.entity.Player[] p = new org.bukkit.entity.Player[3];
        org.bukkit.inventory.ItemStack[] held = new org.bukkit.inventory.ItemStack[3];
        org.bukkit.Location[] home = new org.bukkit.Location[3];
        var def = weapons.get(HELWeapons.DUCKY_LEEK).orElseThrow();
        for (int i = 0; i < 3; i++) {
            p[i] = org.bukkit.Bukkit.getPlayerExact("HelTest" + (i + 1));
            if (p[i] == null) {
                ctx.fail("needs the test players: /heltest spawn 3 (dev only)");
                return;
            }
            held[i] = p[i].getInventory().getItemInMainHand().clone();
            home[i] = p[i].getLocation();
            p[i].getInventory().setItemInMainHand(items.create(def, def.form(i == 0 ? DuckyLeek.AURA : DuckyLeek.LEEK).orElseThrow()));
        }
        ctx.later(20, () -> {
            back.back(p[0], p[0].getLocation());
            ctx.check(pose.playing(p[0]) == com.houseofel.weapons.engine.LeekClip.RETURN_39 && back.count() == 1, "return: he un-falls, one echo is up");
            org.bukkit.Location up = home[1].clone();
            up.setPitch(-35);
            p[1].teleport(up);
            pearl.launch(p[1], p[1].getInventory().getItemInMainHand());
            ctx.check(pose.playing(p[1]) == com.houseofel.weapons.engine.LeekClip.PEARL_THROW && flights.count() == 1, "pearl: it flies, his hand is empty");
        });
        ctx.later(30, () -> {
            var mob = ctx.mob(org.bukkit.entity.EntityType.HUSK, 2, 0, 0);
            encore.stage(p[2]);
            encore.freeze(mob, 60);
            ctx.check(pose.playing(p[2]) == com.houseofel.weapons.engine.LeekClip.ENCORE && encore.count() == 1, "encore: he poses, one husk has a sign");
            ctx.later(20, () -> {
                mob.remove();
                ctx.later(3, () -> ctx.check(encore.count() == 0, "the husk is gone, its sign too"));
            });
        });
        ctx.later(62, () -> ctx.check(back.count() == 0, "return: the echo is over"));
        boolean[] pulled = new boolean[1];
        for (int t = 22; t < 128; t += 2) ctx.later(t, () -> pulled[0] |= pose.playing(p[1]) == com.houseofel.weapons.engine.LeekClip.PEARL_LAND);
        ctx.later(130, () -> {
            ctx.check(pulled[0], "pearl: he pulled it out of the ground");
            ctx.check(flights.count() == 0 && pose.playing(p[1]) == null && p[1].getLocation().distance(home[1]) > 3, "pearl: landed " + Math.round(p[1].getLocation().distance(home[1])) + " blocks on, the leek is back");
            ctx.check(pose.playing(p[0]) == null && pose.playing(p[2]) == null, "both others are done, too");
            // thrown, and then he puts it away: nothing flies on
            pearl.launch(p[1], p[1].getInventory().getItemInMainHand());
            p[1].getInventory().setItemInMainHand(null);
        });
        ctx.later(280, () -> {                                // the last landing's marks fade for 54 ticks
            for (int i = 1; i < 3; i++) ctx.check(flights.count() == 0 && pose.playing(p[i]) == null && fx.count(p[i].getUniqueId()) == 0, "nothing of it left on " + p[i].getName() + " (" + fx.count(p[i].getUniqueId()) + ")");
            for (int i = 0; i < 3; i++) {
                p[i].getInventory().setItemInMainHand(held[i]);
                p[i].teleport(home[i]);
            }
        });
    }

    /** Concert: a note bullet on a note block plays it (handled); on stone it isn't. */
    static void concert(NarashiTest.Ctx ctx, Concert concert) {
        org.bukkit.block.Block nb = ctx.at.getBlock(), stone = ctx.at.clone().add(1, 0, 0).getBlock();
        nb.setType(org.bukkit.Material.NOTE_BLOCK, false);
        stone.setType(org.bukkit.Material.STONE, false);
        ctx.check(concert.hitBlock(null, nb) && concert.played() > 0, "note block played");
        ctx.check(!concert.hitBlock(null, stone), "stone: nothing");
        ctx.later(2, () -> { nb.setType(org.bukkit.Material.AIR, false); stone.setType(org.bukkit.Material.AIR, false); });
    }

    /** Encore: the 39th hit in a row completes it, and the count starts over. */
    static void encore(NarashiTest.Ctx ctx, Encore encore) {
        java.util.UUID who = java.util.UUID.randomUUID();
        boolean early = false;
        for (int i = 1; i < encore.settings().hits(); i++) early |= encore.count(who);
        ctx.check(!early && encore.count(who), "fires on hit " + encore.settings().hits() + ", not before");
        ctx.check(!encore.count(who), "then counts from zero again");
    }

    /** Glowing Elytra: the asset swap on and back off. */
    static void elytra(NarashiTest.Ctx ctx) {
        org.bukkit.inventory.ItemStack e = new org.bukkit.inventory.ItemStack(org.bukkit.Material.ELYTRA);
        GlowingElytra.set(e, true);
        ctx.check(GlowingElytra.glowing(e), "turquoise wings asset on");
        GlowingElytra.set(e, false);
        ctx.check(!GlowingElytra.glowing(e) && e.getData(io.papermc.paper.datacomponent.DataComponentTypes.EQUIPPABLE) != null,
                "back to the normal elytra");
    }
}
