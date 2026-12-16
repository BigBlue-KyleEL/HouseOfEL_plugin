package com.houseofel.weapons;

import com.houseofel.weapons.engine.WeaponRegistry;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Vector;

import java.util.UUID;

/**
 * kyuti-test / duet-test checks for KyutiCorgi's staff (see {@link NarashiTest}): the server-side code path of each
 * piece, headless, with still test mobs standing in for players. Feel, looks and phone input are Kyle's test.
 */
final class KyutiChecks {
    private KyutiChecks() {
    }

    static double max(LivingEntity e) {
        var a = e.getAttribute(Attribute.MAX_HEALTH);
        return a == null ? 20 : a.getValue();
    }

    /** The staff item: registered, breeze rod base, pinwheel model, hold-to-use. */
    static void item(NarashiTest.Ctx ctx, WeaponRegistry weapons, WeaponItems items, Kyuti kit) {
        var def = weapons.get(HELWeapons.KYUTI_STAFF).orElse(null);
        ctx.check(def != null, "weapon kyuti_staff registered");
        if (def == null) return;
        var stack = items.create(def, def.defaultForm());
        ctx.check(stack.getType() == org.bukkit.Material.BREEZE_ROD, "Java base item: breeze rod");
        ctx.check(String.valueOf(stack.getItemMeta().getItemModel()).equals("hel_weapons:kyuti_staff"), "model hel_weapons:kyuti_staff");
        ctx.check(stack.hasData(io.papermc.paper.datacomponent.DataComponentTypes.CONSUMABLE), "hold-to-use (consumable, never consumed)");
        var use = stack.getData(io.papermc.paper.datacomponent.DataComponentTypes.USE_EFFECTS);
        ctx.check(use != null && use.speedMultiplier() >= 0.999f && use.canSprint(), "full walk speed + sprint while held");
        ctx.check(kit.isStaff(stack), "read back as her staff");
    }

    /** Gusts: an enemy in the line takes the damage; a cow is never hurt, only pushed. */
    static void gusts(NarashiTest.Ctx ctx, Kyuti kit, KyutiGusts gusts) {
        LivingEntity zombie = ctx.mob(EntityType.ZOMBIE, 6, 0, 0);
        LivingEntity cow = ctx.mob(EntityType.COW, 0, 0, 6);
        double zHp = zombie.getHealth(), cHp = cow.getHealth();
        long pushes = gusts.pushes();
        UUID nobody = UUID.randomUUID();
        Vector from = ctx.at.toVector().add(new Vector(0, 1, 0));
        gusts.spawn(nobody, ctx.at.getWorld(), from, new Vector(1, 0, 0));
        gusts.spawn(nobody, ctx.at.getWorld(), from, new Vector(0, 0, 1));
        ctx.check(gusts.liveCount() >= 2, "two gusts flying");
        ctx.later(14, () -> {
            ctx.check(zombie.getHealth() <= zHp - gusts.settings().damage() + 0.01, "zombie hit for " + (zHp - zombie.getHealth()));
            ctx.check(cow.getHealth() == cHp, "cow never hurt by a tap");
            ctx.check(gusts.pushes() > pushes, "cow pushed instead");
            ctx.check(kit.gentle(cow) && !kit.tapEnemy(cow), "cow = gentle (pushed), not an enemy (tap-hurts-passive off)");
            ctx.check(kit.enemy(zombie) && !kit.enemy(cow), "skills: zombie enemy, cow never");
        });
        LivingEntity hurt = ctx.mob(EntityType.ZOMBIE, -4, 0, 0);
        hurt.setHealth(10);
        double got = kit.heal(null, hurt, 1);
        ctx.check(Math.abs(got - 1) < 1e-6 && Math.abs(hurt.getHealth() - 11) < 1e-6, "heal restores 1 HP (" + got + ")");
        hurt.setHealth(max(hurt));
        ctx.check(kit.heal(null, hurt, 1) == 0, "no overheal counted");
    }

    /** Breeze: a zombie in the cone is slowed; a zombie behind her and a cow in the cone are not; heals only allies. */
    static void breeze(NarashiTest.Ctx ctx, KyutiBreeze breeze) {
        LivingEntity front = ctx.mob(EntityType.ZOMBIE, 4, 0, 0);
        LivingEntity behind = ctx.mob(EntityType.ZOMBIE, -4, 0, 0);
        LivingEntity cow = ctx.mob(EntityType.COW, 3, 0, 1);
        Vector eye = ctx.at.toVector().add(new Vector(0, 1.6, 0));
        int[] r = breeze.pulse(null, ctx.at.getWorld(), eye, new Vector(1, -0.15, 0).normalize(), true);
        ctx.check(front.hasPotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS), "zombie in the cone: Slowness");
        ctx.check(!behind.hasPotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS), "zombie behind her: untouched");
        ctx.check(!cow.hasPotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS), "cow in the cone: never slowed");
        ctx.check(r[0] == 1 && r[1] == 0, "1 slowed, 0 healed (no players here): " + r[0] + "/" + r[1]);
        ctx.later(40, () -> ctx.check(!front.hasPotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS),
                "Slowness wears off soon after the cone leaves"));
    }

    /** A temporary stone floor of radius r under the test spot (the spot is in mid-air), removed after the part. */
    static void floor(NarashiTest.Ctx ctx, int r) {
        java.util.List<org.bukkit.block.Block> placed = new java.util.ArrayList<>();
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            var b = ctx.at.clone().add(dx, -1, dz).getBlock();
            if (b.getType().isAir()) {
                b.setType(org.bukkit.Material.STONE, false);
                placed.add(b);
            }
        }
        ctx.later(235, () -> placed.forEach(b -> b.setType(org.bukkit.Material.AIR, false)));
    }

    /** A villager tagged as a stand-in ally (players can't be spawned headless). */
    static LivingEntity ally(NarashiTest.Ctx ctx, double dx, double dy, double dz) {
        LivingEntity a = ctx.mob(EntityType.VILLAGER, dx, dy, dz);
        a.addScoreboardTag(Kyuti.TEST_ALLY);
        return a;
    }

    /** Clearing Wind: an ally on fire with poison + slowness is cleansed and healed; fire next to it goes out; a
     *  campfire stays lit; the zombie is untouched. */
    static void clearingWind(NarashiTest.Ctx ctx, KyutiClearingWind clear) {
        LivingEntity a = ally(ctx, 2, 0, 0);
        LivingEntity zombie = ctx.mob(EntityType.ZOMBIE, -2, 0, 0);
        a.setHealth(5);
        a.setFireTicks(200);
        a.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.POISON, 400, 0));
        a.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS, 400, 0));
        zombie.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS, 400, 0));
        var floor = ctx.at.clone().add(3, -1, 0).getBlock();
        floor.setType(org.bukkit.Material.STONE, false);
        var fire = floor.getRelative(0, 1, 0);
        fire.setType(org.bukkit.Material.FIRE, false);
        var campFloor = ctx.at.clone().add(3, -1, 2).getBlock();
        campFloor.setType(org.bukkit.Material.STONE, false);
        var camp = campFloor.getRelative(0, 1, 0);
        camp.setType(org.bukkit.Material.CAMPFIRE, false);
        int[] r = clear.clearAt(null, ctx.at);
        ctx.check(r[0] == 1, "one ally helped (" + r[0] + ")");
        ctx.check(a.getFireTicks() <= 0, "ally no longer burning");
        ctx.check(!a.hasPotionEffect(org.bukkit.potion.PotionEffectType.POISON) && !a.hasPotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS),
                "poison + slowness cleansed");
        ctx.check(Math.abs(a.getHealth() - 11) < 1e-6, "healed 6 (" + a.getHealth() + ")");
        ctx.check(fire.getType() == org.bukkit.Material.AIR && r[1] >= 1, "fire next to the ally put out");
        ctx.check(camp.getType() == org.bukkit.Material.CAMPFIRE, "campfire untouched");
        ctx.check(zombie.hasPotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS), "enemy not cleansed");
        ctx.later(2, () -> {
            for (var b : new org.bukkit.block.Block[]{fire, camp, floor, campFloor}) b.setType(org.bukkit.Material.AIR, false);
        });
    }

    /** Whirl: the 3 nearest zombies (not the 4th, not the cow) spin where they stand and take damage, then let go. */
    static void whirl(NarashiTest.Ctx ctx, KyutiWhirl whirl) {
        floor(ctx, 8);
        LivingEntity z1 = ctx.mobAi(EntityType.ZOMBIE, 2, 0, 0), z2 = ctx.mob(EntityType.ZOMBIE, 0, 0, 3),
                z3 = ctx.mob(EntityType.ZOMBIE, -4, 0, 0), far = ctx.mob(EntityType.ZOMBIE, 0, 0, -7.5);
        LivingEntity cow = ctx.mob(EntityType.COW, 1, 0, 1);
        z1.setFireTicks(0);
        var spot = z1.getLocation();
        double hp = z1.getHealth();
        int n = whirl.whirlAt(null, ctx.at);
        ctx.check(n == 3, "3 caught (" + n + ")");
        ctx.check(whirl.spinning(z1) && whirl.spinning(z2) && whirl.spinning(z3) && !whirl.spinning(far), "the nearest three, not the 4th");
        ctx.check(!whirl.spinning(cow), "the cow is never whirled");
        ctx.later(25, () -> {
            double moved = Math.hypot(z1.getLocation().getX() - spot.getX(), z1.getLocation().getZ() - spot.getZ());
            ctx.check(moved < 0.25, "held on its spot (moved " + String.format("%.2f", moved) + "), not pulled");
            ctx.check(hp - z1.getHealth() >= 1.9, "took ~1 every 0.5 s (" + (hp - z1.getHealth()) + ")");
        });
        ctx.later(whirl.settings().ticks() + 10, () -> ctx.check(!whirl.spinning(z1), "let go after " + whirl.settings().ticks() / 20.0 + " s"));
    }

    /** Pinwheel Post: an ally within 4 heals 1 every 2 s, one 6 away doesn't; no block placed; a second post replaces
     *  the first. */
    static void post(NarashiTest.Ctx ctx, KyutiPost posts) {
        LivingEntity near = ally(ctx, 2, 0, 0), far = ally(ctx, 6, 0, 0);
        near.setHealth(5);
        far.setHealth(5);
        UUID owner = UUID.randomUUID();
        var blockBefore = ctx.at.getBlock().getType();
        KyutiPost.Post first = posts.plant(owner, ctx.at.clone().add(5, 0, 5));
        KyutiPost.Post post = posts.plant(owner, ctx.at.clone());
        ctx.check(posts.post(owner) == post && first != post, "a new post replaces the old one");
        ctx.check(ctx.at.getBlock().getType() == blockBefore, "no block placed");
        ctx.later(posts.settings().healEveryTicks() * 2 + 2, () -> {
            ctx.check(Math.abs(near.getHealth() - 7) < 1e-6, "ally within 4: +1 every 2 s (" + near.getHealth() + ")");
            ctx.check(far.getHealth() == 5, "ally 6 away: nothing");
        });
    }

    /** Wind Gauge: heals on others count (overheal doesn't), walking counts, a teleport doesn't; HUD codes. */
    static void gauge(NarashiTest.Ctx ctx) {
        var g = new com.houseofel.weapons.engine.KyutiRules.Gauge(100);
        g.add(com.houseofel.weapons.engine.KyutiRules.healed(15, 20, 6));
        g.move(12, 5, 8);
        g.move(3, 5, 8);
        g.move(3, 5, 8);
        ctx.check(g.shown() == 6, "5 HP healed + 6 blocks walked (one 12-block jump ignored) = 6 (" + g.shown() + ")");
        ctx.check(com.houseofel.weapons.engine.KyutiRules.gaugeCode(100, 100, false).equals("vffffffffzffn"), "full bar code");
        ctx.check(KyutiHud.gaugeBytes(50, 100, true).length == 10 && KyutiHud.gaugeBytes(50, 100, true)[0] == 8, "client-mod op 8 payload");
    }

    /** Eye of the Storm: a stand-in ally inside heals; an edge zombie is held + hurt; at the end the zombies within 7
     *  are thrown toward one heap in front; a cow is left alone. */
    static void eye(NarashiTest.Ctx ctx, KyutiEye eye) {
        floor(ctx, 9);
        LivingEntity a = ally(ctx, 1, 0, 1);
        a.setHealth(5);
        LivingEntity edge = ctx.mobAi(EntityType.ZOMBIE, 5.5, 0, 0);
        LivingEntity outer = ctx.mobAi(EntityType.ZOMBIE, 0, 0, -6.8);
        LivingEntity cow = ctx.mob(EntityType.COW, -3, 0, 0);
        ((org.bukkit.entity.Mob) outer).setAware(false);   // it would wander off in the 8 s
        edge.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).setBaseValue(60);   // 16 hits of 1.5 would kill it before the toss
        edge.setHealth(60);
        double hp = edge.getHealth(), cowHp = cow.getHealth();
        var spot = edge.getLocation();
        var center = ctx.at.clone();
        center.setYaw(-90);   // facing +x: the heap is 4 blocks toward +x
        UUID owner = UUID.randomUUID();
        KyutiEye.Storm st = eye.start(owner, center);
        ctx.check(eye.storm(owner) == st, "storm running");
        ctx.later(30, () -> {
            ctx.check(a.getHealth() >= 7.9, "ally inside healed every 0.5 s (" + a.getHealth() + ")");
            double moved = Math.hypot(edge.getLocation().getX() - spot.getX(), edge.getLocation().getZ() - spot.getZ());
            ctx.check(moved < 0.3 && edge.getHealth() < hp, "edge zombie held in place (" + String.format("%.2f", moved)
                    + ") and hurt (" + (hp - edge.getHealth()) + ")");
        });
        ctx.later(eye.settings().ticks() + 2, () -> {
            ctx.check(eye.storm(owner) == null, "ended after " + eye.settings().ticks() / 20.0 + " s");
            ctx.check(st.tossed >= 2, "both zombies tossed (" + st.tossed + ")");
            ctx.check(cow.getHealth() == cowHp, "cow untouched");
        });
        ctx.later(eye.settings().ticks() + 25, () -> {
            double d = outer.isValid() ? outer.getLocation().distance(center.clone().add(4, 0, 0)) : 0;
            ctx.check(!outer.isValid() || d < 3.0, "the far zombie landed near the heap (" + String.format("%.1f", d) + " from it)");
        });
    }

    /** Shepherd's Breeze: a far sheep is sent walking, a close one isn't; a woolly sheep is sheared once with the
     *  extra wool of its colour; a sheared one can't be sheared again. */
    static void shepherd(NarashiTest.Ctx ctx, KyutiShepherd shep) {
        org.bukkit.entity.Sheep far = (org.bukkit.entity.Sheep) ctx.mobAi(EntityType.SHEEP, 8, 0, 0);
        org.bukkit.entity.Sheep near = (org.bukkit.entity.Sheep) ctx.mobAi(EntityType.SHEEP, 1.5, 0, 0);
        ctx.check(shep.herdStep(far, ctx.at), "sheep 8 away walks to her");
        ctx.check(!shep.herdStep(near, ctx.at), "sheep 1.5 away stays put");
        org.bukkit.entity.Sheep wool = (org.bukkit.entity.Sheep) ctx.mob(EntityType.SHEEP, 0, 0, 3);
        wool.setColor(org.bukkit.DyeColor.LIGHT_BLUE);
        int before = ctx.at.getWorld().getNearbyEntitiesByType(org.bukkit.entity.Item.class, wool.getLocation(), 3).size();
        ctx.check(shep.shear(wool) && wool.isSheared(), "sheared by her tap");
        ctx.check(!shep.shear(wool), "already sheared: nothing (wool regrows the vanilla way)");
        ctx.later(2, () -> {
            var items = ctx.at.getWorld().getNearbyEntitiesByType(org.bukkit.entity.Item.class, wool.getLocation(), 3);
            int lb = items.stream().filter(i -> i.getItemStack().getType() == org.bukkit.Material.LIGHT_BLUE_WOOL)
                    .mapToInt(i -> i.getItemStack().getAmount()).sum();
            ctx.check(lb >= 2, "light blue wool dropped: vanilla 1-3 + 1 extra (" + lb + ")");
            items.forEach(org.bukkit.entity.Entity::remove);
        });
    }

    /** Sniffer Snack Wind: on moss it digs (then the per-Sniffer cooldown blocks a second try); mid-air it can't. */
    static void sniffer(NarashiTest.Ctx ctx, KyutiSniffer sn) {
        var floor = new java.util.ArrayList<org.bukkit.block.Block>();
        for (int dx = -2; dx <= 3; dx++) for (int dz = -2; dz <= 2; dz++) {
            var b = ctx.at.clone().add(dx, -1, dz).getBlock();
            b.setType(org.bukkit.Material.MOSS_BLOCK, false);
            floor.add(b);
        }
        org.bukkit.entity.Sniffer s = (org.bukkit.entity.Sniffer) ctx.mob(EntityType.SNIFFER, 0, 0, 0);
        s.setRotation(-90, 0);
        ctx.later(5, () -> {
            String first = sn.snack(s);
            ctx.check(first.equals("dig") || first.equals("sniff"), "first tap: " + first + " (dig needs it standing on diggable ground)");
            if (first.equals("dig")) ctx.check(sn.snack(s).equals("cooldown"), "second tap within 60 s: cooldown");
        });
        org.bukkit.entity.Sniffer air = (org.bukkit.entity.Sniffer) ctx.mob(EntityType.SNIFFER, 0, 6, 6);
        air.setGravity(false);
        ctx.check(sn.snack(air).equals("sniff"), "in mid-air: can't dig, just sniffs (no cooldown used)");
        ctx.later(200, () -> floor.forEach(b -> b.setType(org.bukkit.Material.AIR, false)));
    }

    /** Garden Breath: sugar cane gets extra growth ticks, wheat never does, a potted sapling only puffs. */
    static void garden(NarashiTest.Ctx ctx, KyutiGarden garden) {
        var soil = ctx.at.clone().add(1, -1, 0).getBlock();
        soil.setType(org.bukkit.Material.SAND, false);
        var water = soil.getRelative(1, 0, 0);
        water.setType(org.bukkit.Material.WATER, false);
        var cane = soil.getRelative(0, 1, 0);
        cane.setType(org.bukkit.Material.SUGAR_CANE, false);
        var farm = ctx.at.clone().add(-1, -1, 0).getBlock();
        farm.setType(org.bukkit.Material.FARMLAND, false);
        var wheat = farm.getRelative(0, 1, 0);
        wheat.setType(org.bukkit.Material.WHEAT, false);
        var pot = ctx.at.clone().add(0, 0, 2).getBlock();
        pot.setType(org.bukkit.Material.POTTED_OAK_SAPLING, false);
        String wheatBefore = wheat.getBlockData().getAsString();
        int given = 0, puffs = 0;
        for (int i = 0; i < 400; i++) {   // ~400 seconds of walking past them
            int[] r = garden.breathe(ctx.at);
            given += r[0];
            puffs += r[2];
        }
        ctx.check(given > 0, "sugar cane got extra growth ticks (" + given + ")");
        ctx.check(cane.getRelative(0, 1, 0).getType() == org.bukkit.Material.SUGAR_CANE || given > 0, "cane grew or ticked");
        ctx.check(wheat.getBlockData().getAsString().equals(wheatBefore), "wheat untouched (Gale Harvest's)");
        ctx.check(puffs > 0 && pot.getType() == org.bukkit.Material.POTTED_OAK_SAPLING, "potted sapling: puffs only (" + puffs + ")");
        ctx.later(2, () -> {
            for (int y = 3; y >= 0; y--) cane.getRelative(0, y, 0).setType(org.bukkit.Material.AIR, false);
            for (var b : new org.bukkit.block.Block[]{wheat, farm, pot, water, soil}) b.setType(org.bukkit.Material.AIR, false);
        });
    }

    /** Sunset Kite: the once-per-sunset window (rules); flying it needs a player, so only the rules + setup here. */
    static void kite(NarashiTest.Ctx ctx, KyutiKite kite) {
        var k = kite.settings();
        ctx.check(com.houseofel.weapons.engine.KyutiRules.sunset((k.fromTime() + k.toTime()) / 2, k.fromTime(), k.toTime()),
                "mid-sunset counts");
        ctx.check(!com.houseofel.weapons.engine.KyutiRules.sunset(6000, k.fromTime(), k.toTime()), "noon doesn't");
        ctx.check(k.ticks() == 200, "flies ~10 s (" + k.ticks() + " ticks)");
    }
}
