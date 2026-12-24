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
            org.bukkit.Location home = p.getLocation(), there = home.clone().add(6, 0, 0);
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
                ctx.check(chop.cooling(p) == landed, w + (landed ? ": the slam that landed keeps its cooldown" : ": no cooldown spent"));
            });
            ctx.later(45 + at + 50, () -> {
                ctx.check(husk[0].getHealth() == was[2], w + ": nothing lands afterwards");
                ctx.check(!chop.in(p) && speed.getValue() == was[0], w + ": still free");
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
