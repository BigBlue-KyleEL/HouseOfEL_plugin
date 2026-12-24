package com.houseofel.weapons;

import com.houseofel.weapons.engine.EclipseTimes;
import com.houseofel.weapons.engine.ScytheSkill;
import com.houseofel.weapons.engine.WeaponSettings;
import com.houseofel.weapons.fx.BedrockFx;
import com.houseofel.weapons.fx.ScytheFx;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * miriyoku changing form, both ways (V2, approved 2026-12-24). The form's rules change at once ({@link FormService});
 * what she looks like follows the film:
 * <ul>
 *   <li><b>In:</b> the scythe lifts, comes apart, breaks; a flat eclipse stands over her; the Eclipse scythe is the item
 *       from tick 36; totality at 41; the turning cut hits everything around her at release-ticks (46). She stands
 *       still and takes no damage until she lands (50), and acts again from 52.</li>
 *   <li><b>Out, Exhale:</b> she plants the scythe, it bursts at plant-ticks (15, {@link Exhale}) and is the Normal one
 *       from there. She stands still until the blast.</li>
 * </ul>
 */
public final class EclipseTransform implements Listener {
    private static final double DUSK_RANGE = 20;

    final class Run {
        final Player p;
        final boolean in, show;
        final int start = Bukkit.getCurrentTick();
        final List<ScytheFx.Drawn> mine = new ArrayList<>();
        final List<Player> dusk = new ArrayList<>();
        boolean looked;
        int fog;

        Run(Player p, boolean in, boolean show) {
            this.p = p;
            this.in = in;
            this.show = show;
        }

        int t() {
            return Bukkit.getCurrentTick() - start;
        }
    }

    private final Plugin plugin;
    private final WeaponSettings settings;
    private final WeaponItems items;
    private final PlatformService platforms;
    private final Sweep sweep;
    private final ScytheFx fx;
    private final ReapingArc arc;
    private final ThirdPerson body;
    private final StandStill still;
    private final Predicate<Player> scythe;
    private final Map<UUID, Run> runs = new HashMap<>();
    private Exhale exhale;
    private BiConsumer<Location, Double> thump = (l, s) -> { };
    private java.util.function.Consumer<Player> onStart = p -> { };
    private int releases;

    public EclipseTransform(Plugin plugin, WeaponSettings settings, WeaponItems items, PlatformService platforms, Sweep sweep,
                            ScytheFx fx, ReapingArc arc, ThirdPerson body, StandStill still, Predicate<Player> scythe) {
        this.plugin = plugin;
        this.settings = settings;
        this.items = items;
        this.platforms = platforms;
        this.sweep = sweep;
        this.fx = fx;
        this.arc = arc;
        this.body = body;
        this.still = still;
        this.scythe = scythe;
        still.onLetGo(this::stop);   // moved away in the middle of it: the film stops, her form stays
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    void wire(Exhale exhale, BiConsumer<Location, Double> thump, java.util.function.Consumer<Player> onStart) {
        this.exhale = exhale;
        this.thump = thump;
        this.onStart = onStart;
    }

    /** She is changing into Eclipse Form and does not look it yet (her aura waits). */
    public boolean changing(Player p) {
        return runs.containsKey(p.getUniqueId());
    }

    /** {@code show}: only the film (/hel weapon scythe-show): no damage, nobody is held, her form stays. */
    public void toEclipse(Player p, boolean show) {
        begin(p, true, show);
        p.getWorld().playSound(p.getLocation(), "block.respawn_anchor.charge", 1.0f, 0.6f);
    }

    public void toNormal(Player p, boolean show) {
        if (exhale == null || !exhale.settings().enabled()) {
            stop(p, "no Exhale");
            items.refreshLooks(p.getInventory());
            p.getWorld().playSound(p.getLocation(), "block.respawn_anchor.deplete", 0.8f, 0.8f);
            return;
        }
        begin(p, false, show);
        p.getWorld().playSound(p.getLocation(), "item.trident.hit_ground", 1f, 0.6f);
        p.getWorld().playSound(p.getLocation(), "block.respawn_anchor.charge", 0.7f, 0.5f);
    }

    private void begin(Player p, boolean in, boolean show) {
        stop(p, "the other way");
        onStart.accept(p);   // lets go of the hook and anything else that would move her
        if (show) items.showLook(p, in ? "normal" : "eclipse");
        Run r = new Run(p, in, show);
        runs.put(p.getUniqueId(), r);
        if (!show) still.start(p, in ? EclipseTimes.LANDS : exhale.settings().plantTicks(), in);
        body.skill(p, in ? ScytheSkill.ECLIPSE : ScytheSkill.EXHALE);
        String name = in ? "eclipse" : "exhale";
        int life = in ? 90 : 66;
        r.mine.add(fx.draw(name + "_o", p.getLocation(), 1, 0, ScytheFx.except(p), life, p));
        r.mine.add(fx.draw(name + "_h", p.getLocation(), 1, 0, ScytheFx.only(p), life, p));
        for (Player v : p.getWorld().getPlayers()) {
            if (platforms.isBedrock(v) && v.getLocation().distanceSquared(p.getLocation()) < DUSK_RANGE * DUSK_RANGE) r.dusk.add(v);
        }
    }

    private void tick() {
        for (Run r : List.copyOf(runs.values())) {
            try {
                step(r);
            } catch (RuntimeException e) {
                plugin.getLogger().log(java.util.logging.Level.WARNING, "[eclipse] stopped by an error", e);
                stop(r.p, "an error");
            }
        }
    }

    private void step(Run r) {
        Player p = r.p;
        int t = r.t();
        if (!p.isOnline() || p.isDead() || !scythe.test(p)) {
            stop(p, "interrupted at tick " + t);
            return;
        }
        fog(r, EclipseTimes.dusk(r.in, t));
        int holds = r.in ? EclipseTimes.FREE : exhale.settings().plantTicks();
        if (t <= holds) {   // she may come down, or turn: what is round her goes along
            for (ScytheFx.Drawn d : r.mine) {
                Location now = p.getLocation(), was = d.at();
                if (was.distanceSquared(now) > 1e-4 || Math.abs(was.getYaw() - now.getYaw()) > 1) d.move(now);
            }
        }
        World w = p.getWorld();
        Location at = p.getLocation();
        if (r.in) {
            if (t == 12) thump.accept(at, .35);
            if (t == EclipseTimes.SUN) {
                fx.draw("sun_o", ScytheFx.place(at, 0, 71, 34, 1, 0), 1, 0, ScytheFx.except(p), 38, p);
                fx.draw("sun_h", ScytheFx.place(at, 0, 100, -190, 1, 0), 1, 0, ScytheFx.only(p), 38, p);
            }
            if (t == 20) w.playSound(at, "block.respawn_anchor.charge", 1.0f, 0.8f);
            if (t == 33) w.playSound(at, "block.amethyst_cluster.break", 0.9f, 0.5f);
            if (t == EclipseTimes.LOOK_IN) look(r, "eclipse");
            if (t == EclipseTimes.FLASH) {
                thump.accept(at, .3);
                BedrockFx.fade(p, 0xFFF0FF, 0, .045, .04);
                w.playSound(at, "entity.illusioner.cast_spell", 1.0f, 0.7f);
            }
            if (t == EclipseTimes.CUT) fx.draw("slash_eclipse_e", at, ScytheFx.BODY, 0, ScytheFx.ALL, 12, p);
            if (t == settings.transformReleaseTicks) {
                w.playSound(at, "entity.warden.sonic_boom", 0.35f, 1.4f);
                thump.accept(at, 1.0);
                if (!r.show) release(p);
            }
            if (t == 49) thump.accept(at, .45);
            if (t >= EclipseTimes.IN_LENGTH) end(r);
        } else {
            int blast = exhale.settings().plantTicks();
            if (t == 2) fx.draw("exhale_cut", at, ScytheFx.BODY, 0, ScytheFx.ALL, 9, p);
            if (t == 4) thump.accept(at, .4);
            if (t == blast) {
                look(r, "normal");
                BedrockFx.fade(p, 0xFFF0FF, 0, .04, .05);
                thump.accept(at, 1.0);
                exhale.detonate(at, p, !r.show);
            }
            if (t >= EclipseTimes.OUT_LENGTH) end(r);
        }
    }

    /** All around her: the turning cut's reduced damage. */
    private void release(Player p) {
        int hits = 0;
        for (LivingEntity t : sweep.targets(p, settings.transformAoeRadius, 360)) {
            if (sweep.damage(t, p, settings.transformAoeDamage)) {
                hits++;
                arc.spark(t, true);
            }
        }
        releases++;
        plugin.getLogger().info("[eclipse] " + p.getName() + " transform release hit " + hits + " mob(s) for "
                + settings.transformAoeDamage);
    }

    /** Her scythe is the other one from now on; its clip runs on. */
    private void look(Run r, String form) {
        r.looked = true;
        if (r.show) items.showLook(r.p, form);
        else items.refreshLooks(r.p.getInventory());
        body.itemChanged(r.p);
    }

    private void fog(Run r, int step) {
        if (step == r.fog) return;
        r.fog = step;
        for (Player v : r.dusk) if (v.isOnline()) BedrockFx.fog(v, step == 0 ? "" : "hel_weapons:dusk_" + step);
    }

    private void end(Run r) {
        runs.remove(r.p.getUniqueId());
        fog(r, 0);
        items.refreshLooks(r.p.getInventory());   // look = form again, whatever happened on the way
    }

    /** Breaks off: her look follows her form at once, the sky clears, every effect goes. */
    public void stop(Player p, String why) {
        Run r = runs.get(p.getUniqueId());
        if (r == null) return;
        end(r);
        fx.endAll(p.getUniqueId());
        still.release(p, why);
        body.endSkill(p, r.in ? ScytheSkill.ECLIPSE : ScytheSkill.EXHALE);
        plugin.getLogger().info("[eclipse] " + p.getName() + " " + (r.in ? "transformation" : "Exhale") + " broken off: " + why);
    }

    int releases() {
        return releases;
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        // the dropped scythe must look like its form as well
        e.getDrops().forEach(items::refreshLook);
        stop(e.getPlayer(), "death");
        fx.endAll(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        var stack = e.getItemDrop().getItemStack();
        if (items.refreshLook(stack)) e.getItemDrop().setItemStack(stack);
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        stop(e.getPlayer(), "world change");
        fx.endAll(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        stop(e.getPlayer(), "logout");
        fx.endAll(e.getPlayer().getUniqueId());
    }

    public void clear() {
        for (Run r : List.copyOf(runs.values())) stop(r.p, "server stop");
    }
}
