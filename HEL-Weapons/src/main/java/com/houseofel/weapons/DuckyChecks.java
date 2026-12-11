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
        ctx.check(String.valueOf(stack.getItemMeta().getItemModel()).equals("hel_weapons:ducky_leek"), "model hel_weapons:ducky_leek");
        items.setForm(stack, def.form(DuckyLeek.AURA).orElseThrow());
        ctx.check(items.read(stack).map(h -> h.isForm(DuckyLeek.AURA)).orElse(false)
                && String.valueOf(stack.getItemMeta().getItemModel()).equals("hel_weapons:ducky_aura"), "Aura form + its model");
    }
}
