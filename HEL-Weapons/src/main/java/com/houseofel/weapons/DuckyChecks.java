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
