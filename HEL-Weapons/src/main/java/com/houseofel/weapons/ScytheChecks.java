package com.houseofel.weapons;

import com.houseofel.weapons.engine.PlayerWeaponState;
import com.houseofel.weapons.engine.ScytheSkill;
import com.houseofel.weapons.engine.WeaponDefinition;
import com.houseofel.weapons.engine.WeaponSettings;
import com.houseofel.weapons.fx.ScytheFx;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Display;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.IntConsumer;

/**
 * /hel weapon scythe-test: the V2 rules on a running server. They need players, so the dev server's test players
 * (tools/weapons/test-players, /heltest spawn 6: HelTest1..6) stand in for miriyoku; without them each part says so.
 */
final class ScytheChecks {
    private final Plugin plugin;
    private final WeaponItems items;
    private final WeaponDefinition scythe;
    private final WeaponSettings settings;
    private final ScytheFx fx;
    private final StandStill still;
    private final EclipseTransform transform;
    private final FormService forms;
    private final ThirdPerson body;
    private final CleavingCrescent crescent;
    private final ReapersHook hook;
    private final Exhale exhale;
    private final PactService pact;
    private final Function<Player, PlayerWeaponState> states;

    ScytheChecks(Plugin plugin, WeaponItems items, WeaponDefinition scythe, WeaponSettings settings, ScytheFx fx, StandStill still,
                 EclipseTransform transform, FormService forms, ThirdPerson body, CleavingCrescent crescent, ReapersHook hook,
                 Exhale exhale, PactService pact, Function<Player, PlayerWeaponState> states) {
        this.plugin = plugin;
        this.items = items;
        this.scythe = scythe;
        this.settings = settings;
        this.fx = fx;
        this.still = still;
        this.transform = transform;
        this.forms = forms;
        this.body = body;
        this.crescent = crescent;
        this.hook = hook;
        this.exhale = exhale;
        this.pact = pact;
        this.states = states;
    }

    void addTo(NarashiTest t) {
        t.addAlone("scythe-burst", ctx -> with(ctx, 1, false, p -> burst(ctx, p, false)));
        t.addAlone("scythe-burst-eclipse", ctx -> with(ctx, 2, true, p -> burst(ctx, p, true)));
        t.addAlone("scythe-hook", ctx -> with(ctx, 3, true, p -> claw(ctx, p)));
        t.addAlone("scythe-land", ctx -> with(ctx, 3, false, p -> land(ctx, p)));
        t.addAlone("scythe-transform", ctx -> with(ctx, 4, true, p -> change(ctx, p)));
        t.addAlone("scythe-letgo", ctx -> with(ctx, 5, true, p -> letGo(ctx, p)));
        t.addAlone("scythe-logout", ctx -> with(ctx, 6, true, p -> logout(ctx, p)));
    }

    /** Test player {@code n} on a stone floor at the test spot, looking along +z, a Normal scythe in hand. */
    private void with(NarashiTest.Ctx ctx, int n, boolean bedrock, java.util.function.Consumer<Player> then) {
        Player p = Bukkit.getPlayerExact("HelTest" + n);
        if (p == null) {
            ctx.fail("needs the test players: /heltest spawn 6 (dev only)");
            return;
        }
        if (bedrock) PlatformService.PRETEND.add(p.getUniqueId());
        else PlatformService.PRETEND.remove(p.getUniqueId());
        List<Block> floor = new ArrayList<>();
        for (int x = -6; x <= 6; x++) for (int z = -4; z <= 14; z++) floor.add(ctx.at.clone().add(x, -1, z).getBlock());
        floor.forEach(b -> b.setType(Material.STONE, false));
        ctx.later(295, () -> floor.forEach(b -> b.setType(Material.AIR, false)));
        ready(ctx, p);
        ctx.later(12, () -> then.accept(p));
    }

    private void ready(NarashiTest.Ctx ctx, Player p) {
        Location l = ctx.at.clone();
        l.setYaw(0);
        l.setPitch(0);
        p.setGameMode(GameMode.SURVIVAL);
        p.setInvulnerable(false);                            // the test players come invulnerable
        p.teleport(l);
        p.getInventory().clear();
        p.getInventory().setHeldItemSlot(0);
        p.getInventory().setItemInMainHand(items.create(scythe, scythe.defaultForm()));
        states.apply(p).umbra.set(0, settings.umbraMax);
        p.setHealth(p.getAttribute(Attribute.MAX_HEALTH).getValue());
        p.setFoodLevel(10);   // no healing in between
    }

    private LivingEntity target(NarashiTest.Ctx ctx, double x, double z) {
        LivingEntity e = ctx.mob(EntityType.HUSK, x, 0, z);
        ((org.bukkit.entity.Husk) e).setAdult();
        e.getEquipment().clear();
        e.getAttribute(Attribute.ARMOR).setBaseValue(0);
        return e;
    }

    /** Tells the first tick (from now) {@code e} lost health. */
    private void firstHurt(LivingEntity e, int within, IntConsumer tick) {
        double hp = e.getHealth();
        int start = Bukkit.getCurrentTick();
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            int t = Bukkit.getCurrentTick() - start;
            if (e.getHealth() < hp) tick.accept(t);
            else if (t > within) tick.accept(-1);
            else return;
            task.cancel();
        }, 1, 1);
    }

    private static double lost(LivingEntity e, double from) {
        return Math.round((from - (e.isDead() ? 0 : e.getHealth())) * 100) / 100.0;
    }

    private void burst(NarashiTest.Ctx ctx, Player p, boolean eclipse) {
        // it stops at the first mob in its way; two beside that one, one just out of reach, one behind it
        LivingEntity first = target(ctx, 0, 8), near = target(ctx, 2.2, 7.6), near2 = target(ctx, -2.4, 7.6),
                out = target(ctx, 4.2, 7.6), behind = target(ctx, 0, 12.5);
        double hp = first.getHealth(), k = eclipse ? settings.crescentEclipseMultiplier : 1;
        firstHurt(near, 60, t -> ctx.ok("burst " + t + " ticks after the press"));
        crescent.launch(p, eclipse);
        ctx.check(body.playing(p) == ScytheSkill.CRESCENT_THROW, "her throw plays");
        ctx.later(1, () -> ctx.check(crescent.out(p.getUniqueId()) == 0, "tick 1: still on the scythe"));
        ctx.later(3, () -> ctx.check(crescent.out(p.getUniqueId()) == 1, "tick 3: on its way (leaves on 2)"));
        ctx.later(45, () -> {
            double direct = settings.crescentDamage * k, burst = settings.crescentBurstDamage * k;
            ctx.check(lost(first, hp) == direct + burst, "the one it stops at: " + direct + " + " + burst + ", once each (" + lost(first, hp) + ")");
            ctx.check(lost(near, hp) == burst && lost(near2, hp) == burst, "within " + settings.crescentBurstRadius + " blocks: " + burst + " once ("
                    + lost(near, hp) + ", " + lost(near2, hp) + ")");
            ctx.check(lost(out, hp) == 0 && lost(behind, hp) == 0, "4 blocks off: nothing (" + lost(out, hp) + ", " + lost(behind, hp) + ")");
            ctx.check(crescent.out(p.getUniqueId()) == -1, "over");
        });
        ctx.later(70, () -> clean(ctx, p));
    }

    private void claw(NarashiTest.Ctx ctx, Player p) {
        LivingEntity mob = target(ctx, 0, 8);
        hook.launch(p, false);
        ctx.later(1, () -> ctx.check(hook.out(p.getUniqueId()) == 0, "tick 1: claw still on the scythe"));
        ctx.later(3, () -> ctx.check(hook.out(p.getUniqueId()) == 1, "tick 3: claw on its way (leaves on 2)"));
        ctx.later(3, () -> ctx.check(fx.count(p.getUniqueId()) > 0, "claw and chain drawn (" + fx.count(p.getUniqueId()) + " effects)"));
        ctx.later(16, () -> {
            ctx.check(body.playing(p) == ScytheSkill.HOOK_DRAG, "caught it, dragging (" + body.playing(p) + ")");
            hook.release(p, "test");
        });
        ctx.later(40, () -> clean(ctx, p));
    }

    /** The ledge flip gives her legs back when she is down and walks; standing still it plays to its end. */
    private void land(NarashiTest.Ctx ctx, Player p) {
        body.skill(p, ScytheSkill.HOOK_FLIP);
        ctx.later(18, () -> ctx.check(body.playing(p) == ScytheSkill.HOOK_FLIP, "stands still: the landing plays on (" + body.playing(p) + ")"));
        ctx.later(26, () -> ctx.check(body.playing(p) == null, "over after " + ScytheSkill.HOOK_FLIP.lasts + " ticks"));
        ctx.later(30, () -> {
            body.skill(p, ScytheSkill.HOOK_FLIP);
            Bukkit.getScheduler().runTaskTimer(plugin, task -> {           // slides along, no keys
                if (body.playing(p) == null || body.skillTicks(p) > 40) task.cancel();
                else p.teleport(p.getLocation().add(0, 0, 0.12));
            }, 1, 1);
        });
        ctx.later(30 + 12, () -> ctx.check(body.playing(p) == ScytheSkill.HOOK_FLIP, "still turning over"));
        ctx.later(30 + 19, () -> ctx.check(body.playing(p) == null, "down and moving: her legs are free (" + body.playing(p) + ")"));
        ctx.later(60, () -> clean(ctx, p));
    }

    private boolean looks(Player p, String form) {
        String want = WeaponItems.look(scythe.form(form).orElseThrow().itemModel());
        return want.equals(String.valueOf(p.getInventory().getItemInMainHand().getItemMeta().getItemModel()));
    }

    private boolean rules(Player p, String form) {
        return items.held(p).map(h -> h.isForm(form)).orElse(false);
    }

    private static double hit(Player p, DamageType type, double amount) {
        double before = p.getHealth();
        p.setNoDamageTicks(0);
        p.damage(amount, DamageSource.builder(type).build());
        return before - p.getHealth();
    }

    private void change(NarashiTest.Ctx ctx, Player p) {
        LivingEntity mob = target(ctx, 3, 0);
        states.apply(p).umbra.set(settings.umbraMax, settings.umbraMax);
        firstHurt(mob, 80, t -> ctx.check(t == 46, "the turning cut hits on tick 46 (" + t + ")"));
        ctx.check(forms.switchHeld(p, "eclipse", "test"), "form change starts");
        ctx.check(rules(p, "eclipse") && looks(p, "normal"), "rules: Eclipse at once, look: still Normal");
        ctx.check(still.held(p) && body.busy(p), "she is held, no attacks");
        Location spot = p.getLocation();
        ctx.later(6, () -> {
            ctx.check(hit(p, DamageType.MOB_ATTACK, 4) == 0, "no damage while held");
            ctx.check(hit(p, DamageType.OUT_OF_WORLD, 1) == 1, "except the void");
            ctx.check(hit(p, DamageType.GENERIC_KILL, 1) == 1, "except /kill");
            ctx.check(hit(p, DamageType.OUTSIDE_BORDER, 1) == 1, "except the world border");
            PlayerMoveEvent e = new PlayerMoveEvent(p, p.getLocation(), p.getLocation().add(1.5, -0.4, 0));
            Bukkit.getPluginManager().callEvent(e);
            ctx.check(Math.abs(e.getTo().getX() - spot.getX()) < 0.36 && e.getTo().getY() < spot.getY(), "walking off is undone, coming down is not");
        });
        ctx.later(34, () -> ctx.check(looks(p, "normal"), "tick 34: still looks Normal"));
        ctx.later(38, () -> ctx.check(looks(p, "eclipse"), "tick 38: looks Eclipse"));
        ctx.later(48, () -> ctx.check(still.held(p) && hit(p, DamageType.MOB_ATTACK, 4) == 0, "tick 48: held, no damage"));
        ctx.later(51, () -> {
            ctx.check(!still.held(p), "tick 51: let go");
            ctx.check(hit(p, DamageType.MOB_ATTACK, 4) > 0, "damage counts again");
            ctx.check(body.busy(p), "no attack before 52");
        });
        ctx.later(53, () -> ctx.check(!body.busy(p), "tick 53: she can act"));
        ctx.later(100, () -> {
            clean(ctx, p);
            Location here = p.getLocation().subtract(ctx.at);    // she has been pushed about by now
            LivingEntity mob2 = target(ctx, here.getX() + 2, here.getZ() + 2);
            double[] far = new double[1];
            ctx.later(14, () -> far[0] = mob2.getLocation().distance(p.getLocation()));
            firstHurt(mob2, 40, t -> ctx.check(t == exhale.settings().plantTicks(), "Exhale goes off on tick " + exhale.settings().plantTicks()
                    + " (" + t + "; he stands " + Math.round(far[0] * 10) / 10.0 + " away of " + exhale.settings().radius() + ")"));
            ctx.check(forms.switchHeld(p, "normal", "test"), "Exhale starts");
            ctx.check(rules(p, "normal") && looks(p, "eclipse"), "rules: Normal at once, look: still Eclipse");
            ctx.check(still.held(p) && !still.immune(p), "held, but not protected");
        });
        ctx.later(113, () -> ctx.check(looks(p, "eclipse"), "tick 13: still looks Eclipse"));
        ctx.later(117, () -> ctx.check(looks(p, "normal") && !still.held(p) && !body.busy(p), "tick 17: looks Normal, free"));
        ctx.later(175, () -> clean(ctx, p));
    }

    /** Every way out of the hold: afterwards nothing may be left of it. */
    private void letGo(NarashiTest.Ctx ctx, Player p) {
        World other = Bukkit.getWorlds().stream().filter(w -> w != p.getWorld()).findFirst().orElse(null);
        way(ctx, p, 0, "teleport", () -> p.teleport(p.getLocation().add(5, 0, 5)));
        way(ctx, p, 40, "scythe put away", () -> p.getInventory().setHeldItemSlot(3));
        way(ctx, p, 80, "server stop", () -> {
            transform.clear();
            still.clear();
            fx.clear();
        });
        if (other != null) way(ctx, p, 120, "world change", () -> p.teleport(other.getSpawnLocation()));
        way(ctx, p, 160, "death", () -> p.setHealth(0));
        ctx.later(190, () -> p.spigot().respawn());
    }

    private void way(NarashiTest.Ctx ctx, Player p, int at, String why, Runnable what) {
        ctx.later(at + 1, () -> ready(ctx, p));
        ctx.later(at + 6, () -> {
            states.apply(p).umbra.set(settings.umbraMax, settings.umbraMax);
            forms.switchHeld(p, "eclipse", "test: " + why);
        });
        ctx.later(at + 20, () -> {
            ctx.check(still.held(p) && fx.count(p.getUniqueId()) > 0, why + ": held first (" + fx.count(p.getUniqueId()) + " effects)");
            what.run();
        });
        ctx.later(at + 23, () -> {
            ctx.check(!still.held(p) && !transform.changing(p), why + ": let go");
            clean(ctx, p);
        });
    }

    private void logout(NarashiTest.Ctx ctx, Player p) {
        states.apply(p).umbra.set(settings.umbraMax, settings.umbraMax);
        forms.switchHeld(p, "eclipse", "test: logout");
        ctx.later(14, () -> {
            ctx.check(still.held(p) && fx.count(p.getUniqueId()) > 0, "logout: held first");
            p.kick(net.kyori.adventure.text.Component.text("test"));
        });
        ctx.later(18, () -> {
            ctx.check(!p.isOnline() && !still.held(p) && !transform.changing(p), "logout: let go");
            clean(ctx, p);
        });
    }

    /** Nothing of hers is left, and no effect entity is in any world that nobody keeps track of. */
    private void clean(NarashiTest.Ctx ctx, Player p) {
        long left = fx.count(p.getUniqueId());
        long there = Bukkit.getWorlds().stream().flatMap(w -> w.getEntitiesByClass(Display.class).stream())
                .filter(e -> e.isValid() && e.getScoreboardTags().contains(ScytheFx.OWN) && !e.getScoreboardTags().contains(LeekPlain.BIRD_TAG)).count();
        boolean mods = p.isOnline() && p.getAttribute(Attribute.MOVEMENT_SPEED).getModifiers().stream()
                .anyMatch(m -> m.getKey().getKey().equals("stand_still"));
        ctx.check(left == 0 && there <= fx.entities() && !mods, "nothing left behind (" + left + " of hers, " + there + " entities, "
                + fx.entities() + " known)");
    }
}
