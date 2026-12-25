package com.houseofel.weapons;

import com.houseofel.weapons.fx.BedrockFx;
import com.houseofel.weapons.fx.BubbleFx;
import com.houseofel.weapons.fx.MawFx;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Hadal Knell's big moment, <b>Kraken's Maw</b>, and its <b>Pressure</b> meter (decided 2026-10-13). Pressure fills by
 * doing the role (locks, hooks, Ship's Bell, damage soaked round the bell), not raw damage; it drains when
 * nothing fed it for a while; shown as a boss bar (he's on Java). Full = Maw ready; trigger <b>sneak + F</b> in either
 * anchor state: a whirlpool opens where the anchor is (in his hand: at his feet) for 8 s, and the
 * anchor comes straight back to him.
 * Arms of black goo shoot out of it, wrap round every enemy in range, hold it fast and haul it in ({@link HadalGoo}; his
 * chain can take nothing in there meanwhile). Players inside take less damage, he keeps fighting. Goo-dripping tentacles
 * rise round the edge ({@link MawFx}) and at the end lash into the middle: the slam throws every enemy into the air for
 * 2 s. No damage (Kyle 2026-12-19: control only).
 */
public final class KrakensMaw implements Listener {
    public record Settings(double max, long idleMs, double drainPerSecond, long ms, double radius,
                           double reduction, double crashRadius, double airHeight, int airTicks) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getDouble("pressure.max", 100), Math.round(c.getDouble("pressure.idle-seconds", 15) * 1000),
                    c.getDouble("pressure.drain-per-second", 2), Math.round(c.getDouble("seconds", 8) * 1000),
                    c.getDouble("radius", 20), c.getDouble("ally-damage-reduction", 0.3),
                    c.getDouble("crash.radius", 20),
                    c.getDouble("crash.airborne-height", 3), (int) Math.round(c.getDouble("crash.airborne-seconds", 2) * 20));
        }
    }

    static final class Maw {
        Location at;
        long until;
        int t;
        MawFx fx;
        HadalGoo goo;
    }

    private final Plugin plugin;
    private final Settings s;
    private final HadalKnell hadal;
    private final Sweep sweep;
    private final BubbleFx fx;
    private final PlatformService platforms;
    private final double viewRange;
    final Map<UUID, Double> pressure = new HashMap<>();
    private final Map<UUID, Long> lastFed = new HashMap<>();
    private final Map<UUID, BossBar> bars = new HashMap<>();
    final Map<UUID, Maw> maws = new HashMap<>();
    /** Drawn a little longer than the Maw itself: the tentacles sink back. */
    private final List<MawFx> drawn = new ArrayList<>();
    private long ticks;
    /** The big camera shake of the slam; set by HELWeapons. */
    java.util.function.Consumer<Location> slam = at -> { };

    public KrakensMaw(Plugin plugin, Settings settings, HadalKnell hadal, HadalShield shield, Sweep sweep, BubbleFx fx,
                      PlatformService platforms, double viewRange) {
        this.plugin = plugin;
        this.s = settings;
        this.hadal = hadal;
        this.sweep = sweep;
        this.fx = fx;
        this.platforms = platforms;
        this.viewRange = viewRange;
        hadal.onPressure(this::feed);
        shield.onSneakF(this::trigger);
        hadal.taken = this::covers;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    public Settings settings() {
        return s;
    }

    void feed(UUID owner, double amount) {
        if (amount <= 0 || maws.containsKey(owner)) return;
        double before = pressure.getOrDefault(owner, 0.0);
        double now = Math.min(s.max(), before + amount);
        pressure.put(owner, now);
        lastFed.put(owner, System.currentTimeMillis());
        Player p = Bukkit.getPlayer(owner);
        if (p != null && before < s.max() && now >= s.max()) {
            p.sendActionBar(net.kyori.adventure.text.Component.text("Kraken's Maw ready - sneak + F",
                    net.kyori.adventure.text.format.TextColor.color(0x4696DC)));
            p.playSound(p.getLocation(), "block.conduit.activate", 1f, 0.7f);
        }
    }

    void trigger(Player p) {
        if (pressure.getOrDefault(p.getUniqueId(), 0.0) < s.max() || maws.containsKey(p.getUniqueId())) {
            p.sendActionBar(net.kyori.adventure.text.Component.text("Pressure " + Math.round(pressure.getOrDefault(p.getUniqueId(), 0.0))
                    + " / " + Math.round(s.max()), net.kyori.adventure.text.format.TextColor.color(0x4696DC)));
            return;
        }
        ThreatService.record(p, com.houseofel.weapons.engine.SkillTag.CONTROL, "Kraken's Maw");
        HadalKnell.Anchor a = hadal.anchor(p);
        Location at;
        boolean out = a.state != HadalKnell.State.HAND && a.state != HadalKnell.State.CARRIED;
        at = out ? a.pos.toLocation(a.world) : p.getLocation();
        start(p.getUniqueId(), at);
        if (out) hadal.recall(a, p);   // it opened the Maw; now he has it back (Kyle 2026-12-22)
        else if (a.state == HadalKnell.State.CARRIED) hadal.home(a, p, null);
        hadal.clips.play(p, "maw_open", toward(p, at));
    }

    /** The yaw from him to the Maw; where he looks if he stands in it. */
    private static double toward(Player p, Location maw) {
        Vector d = maw.toVector().subtract(p.getLocation().toVector()).setY(0);
        return d.lengthSquared() < 2.25 ? p.getLocation().getYaw() : HadalMoves.yaw(d);
    }

    /** He hauls at the deep as long as he stands there, and tears it all up into the slam. Heaves at 26, 54, 82, 110. */
    private void haul(UUID owner, Maw m) {
        Player p = hadal.player(owner);
        if (p == null || p.getWorld() != m.at.getWorld()) return;
        int slam = (int) (s.ms() / 50) - 30;
        if (m.t == slam) {
            if (hadal.inHand(p) && hadal.clips.idle(p, "maw_haul") && hadal.clips.still(p) >= 8) hadal.clips.play(p, "maw_slam", toward(p, m.at));
            else if ("maw_haul".equals(hadal.clips.current(p))) hadal.clips.off(p);
        } else if (m.t > 19 && m.t < slam - 20 && (m.t - 19) % 28 == 0 && hadal.inHand(p) && hadal.clips.still(p) >= 8) {
            hadal.clips.rest(p, "maw_haul", toward(p, m.at));
        }
    }

    Maw start(UUID owner, Location at) {
        pressure.put(owner, 0.0);
        Maw m = new Maw();
        m.at = at.clone();
        m.until = System.currentTimeMillis() + s.ms();
        maws.put(owner, m);
        m.fx = hadal.fx().maw(fx, m.at, s.radius());
        drawn.add(m.fx);
        m.goo = new HadalGoo(m.fx.ground(), s.radius(), sweep, hadal.fx().goo(fx, m.fx.ground()));
        at.getWorld().playSound(at, "entity.elder_guardian.curse", 0.8f, 0.6f);
        at.getWorld().playSound(at, "block.conduit.ambient", 1f, 0.5f);
        plugin.getLogger().info("[kraken] Kraken's Maw at " + at.toVector().toBlockVector());
        return m;
    }

    private void tick() {
        ticks++;
        drawn.removeIf(d -> !d.tick());
        long now = System.currentTimeMillis();
        for (var it = maws.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            Maw m = e.getValue();
            m.t++;
            if (m.t >= s.ms() / 50) {   // by ticks, so it lands with the tentacles
                it.remove();
                crash(m);
                continue;
            }
            m.goo.tick();
            haul(e.getKey(), m);
            if (m.t % 6 == 0) BedrockFx.particleVars(m.at.clone().add(0, 0.2, 0), "hel_weapons:maw_swirl", viewRange, Map.of("r", s.radius()));
        }
        for (var it = pressure.entrySet().iterator(); it.hasNext(); ) {   // drain when idle
            var e = it.next();
            Long fed = lastFed.get(e.getKey());
            if (e.getValue() > 0 && (fed == null || now - fed > s.idleMs()) && !maws.containsKey(e.getKey())) {
                e.setValue(Math.max(0, e.getValue() - s.drainPerSecond() / 20));
            }
        }
        if (ticks % 5 == 0) bars();
    }

    /** In an open Maw: the goo's, so his chain can't take it (Kyle 2026-12-22). */
    boolean covers(Entity e) {
        for (Maw m : maws.values()) if (m.goo.covers(e)) return true;
        return false;
    }

    /** Players inside a Maw take less damage (Breakwater's reduction). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p) || maws.isEmpty()) return;
        for (Maw m : maws.values()) {
            if (m.at.getWorld() == p.getWorld() && p.getLocation().distanceSquared(m.at) <= s.radius() * s.radius()) {
                event.setDamage(event.getDamage() * (1 - s.reduction()));
                return;
            }
        }
    }

    /** The slam: every enemy goes up. @return how many. */
    int crash(Maw m) {
        m.goo.end();
        slam.accept(m.at);
        fx.chunks(m.at.getWorld(), m.at.toVector().add(new Vector(0, 1, 0)), "abyss", 24, 0.6, 7, 0.13, 0.45, -5);
        m.at.getWorld().playSound(m.at, "entity.generic.explode", 1f, 0.6f);
        m.at.getWorld().playSound(m.at, "block.anvil.land", 1f, 0.5f);
        int n = 0;
        double r = s.crashRadius();
        for (Entity e : m.at.getWorld().getNearbyEntities(m.at, r, HadalGoo.HIGH, r)) {
            if (!sweep.hittable(e) || e.getLocation().toVector().setY(0).distanceSquared(m.at.toVector().setY(0)) > r * r) continue;
            hadal.force.airborne((LivingEntity) e, s.airHeight(), s.airTicks());
            n++;
        }
        BedrockFx.particleVars(m.at.clone().add(0, 0.2, 0), "hel_weapons:breakwater", viewRange, Map.of("r", r));
        plugin.getLogger().info("[kraken] slam: " + n + " airborne");
        return n;
    }

    /** Boss bar while there is any Pressure (Kyle is on Java). */
    private void bars() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            double v = pressure.getOrDefault(p.getUniqueId(), 0.0);
            BossBar bar = bars.get(p.getUniqueId());
            if (v <= 0 && !maws.containsKey(p.getUniqueId())) {
                if (bar != null) bar.removeAll();
                bars.remove(p.getUniqueId());
                continue;
            }
            if (bar == null) {
                bar = Bukkit.createBossBar("Pressure", BarColor.BLUE, BarStyle.SEGMENTED_10);
                bar.addPlayer(p);
                bars.put(p.getUniqueId(), bar);
            }
            boolean maw = maws.containsKey(p.getUniqueId());
            bar.setTitle(maw ? "Kraken's Maw" : v >= s.max() ? "Pressure - Kraken's Maw ready (sneak + F)" : "Pressure");
            bar.setProgress(maw ? Math.max(0, (maws.get(p.getUniqueId()).until - System.currentTimeMillis()) / (double) s.ms()) : Math.min(1, v / s.max()));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        BossBar bar = bars.remove(event.getPlayer().getUniqueId());
        if (bar != null) bar.removeAll();
    }

    public void clear() {
        bars.values().forEach(BossBar::removeAll);
        bars.clear();
        maws.values().forEach(m -> m.goo.end());
        maws.clear();
        drawn.forEach(MawFx::remove);
        drawn.clear();
    }
}
