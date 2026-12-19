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
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Hadal Knell's big moment, <b>Kraken's Maw</b>, and its <b>Pressure</b> meter (decided 2026-10-13). Pressure fills by
 * doing the role (snares, crushes, hooks, Ship's Bell, damage soaked behind Breakwater), not raw damage; it drains when
 * nothing fed it for a while; shown as a boss bar (he's on Java). Full = Maw ready; trigger <b>sneak + F</b> in either
 * anchor state: the anchor (where it is, or planted at his feet) becomes a whirlpool for 8 s - undertow drags enemies
 * inward and slows their escape, players inside get Breakwater's damage reduction, he keeps fighting - and it ends with
 * a huge Impact. Looks (Kyle 2026-12-19, {@link MawFx}): water circles in, goo-dripping tentacles rise round the edge
 * one by one, and at the end they all lash into the middle as it lands.
 */
public final class KrakensMaw implements Listener {
    public record Settings(double max, long idleMs, double drainPerSecond, long ms, double radius, double pull,
                           double reduction, double crashDamage, double crashRadius) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getDouble("pressure.max", 100), Math.round(c.getDouble("pressure.idle-seconds", 15) * 1000),
                    c.getDouble("pressure.drain-per-second", 2), Math.round(c.getDouble("seconds", 8) * 1000),
                    c.getDouble("radius", 10), c.getDouble("undertow", 0.14), c.getDouble("ally-damage-reduction", 0.3),
                    c.getDouble("crash.damage", 9), c.getDouble("crash.radius", 10));
        }
    }

    private static final class Maw {
        Location at;
        long until;
        int t;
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

    /** The thrown-up ground never becomes blocks. */
    @EventHandler
    public void onDebrisLands(org.bukkit.event.entity.EntityChangeBlockEvent event) {
        if (!event.getEntity().getScoreboardTags().contains(MawFx.DEBRIS)) return;
        event.setCancelled(true);
        event.getEntity().remove();
    }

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
        if (a.state == HadalKnell.State.HAND || a.state == HadalKnell.State.CARRIED) {
            at = p.getLocation();
            a.world = p.getWorld();
            a.pos = at.toVector().add(new Vector(0, 0.3, 0));
            a.state = HadalKnell.State.STUCK;   // planted at his feet
            a.vel = new Vector();
            a.face = new Vector(0, -1, 0);
            hadal.unline(a);
        } else at = a.pos.toLocation(a.world);
        start(p.getUniqueId(), at);
    }

    Maw start(UUID owner, Location at) {
        pressure.put(owner, 0.0);
        Maw m = new Maw();
        m.at = at.clone();
        m.until = System.currentTimeMillis() + s.ms();
        maws.put(owner, m);
        drawn.add(hadal.fx().maw(fx, m.at, s.radius()));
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
            Player kyle = Bukkit.getPlayer(e.getKey());
            if (m.t >= s.ms() / 50) {   // by ticks, so it lands with the tentacles
                it.remove();
                crash(m, kyle);
                continue;
            }
            if (m.t % 2 == 0) undertow(m);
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

    private void undertow(Maw m) {
        double r = s.radius();
        for (Entity e : m.at.getWorld().getNearbyEntities(m.at, r, r, r)) {
            if (!sweep.hittable(e) || e.getLocation().distanceSquared(m.at) > r * r) continue;
            Vector in = m.at.toVector().subtract(e.getLocation().toVector()).setY(0);
            if (in.lengthSquared() < 1) continue;
            Vector side = new Vector(-in.getZ(), 0, in.getX()).normalize().multiply(0.05);   // a swirl, not a straight pull
            e.setVelocity(in.normalize().multiply(s.pull()).add(side).setY(Math.min(e.getVelocity().getY(), 0.05)));
            ((LivingEntity) e).addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 10, 1, true, false, false));
        }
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

    /** It erupts out and crashes down: a huge Impact. @return enemies hit. */
    int crash(Maw m, Player kyle) {
        slam.accept(m.at);
        fx.chunks(m.at.getWorld(), m.at.toVector().add(new Vector(0, 1, 0)), "abyss", 24, 0.6, 7, 0.13, 0.45, -5);
        m.at.getWorld().playSound(m.at, "entity.generic.explode", 1f, 0.6f);
        m.at.getWorld().playSound(m.at, "block.anvil.land", 1f, 0.5f);
        int n = 0;
        double r = s.crashRadius();
        for (Entity e : m.at.getWorld().getNearbyEntities(m.at, r, r, r)) {
            if (!sweep.hittable(e) || e.getLocation().distanceSquared(m.at) > r * r) continue;
            LivingEntity le = (LivingEntity) e;
            if (kyle != null) sweep.damage(le, kyle, s.crashDamage());
            else {
                le.setNoDamageTicks(0);
                le.damage(s.crashDamage());
            }
            Vector out = le.getLocation().toVector().subtract(m.at.toVector()).setY(0);
            le.setVelocity((out.lengthSquared() < 1e-4 ? new Vector(1, 0, 0) : out.normalize()).multiply(0.45).setY(0.5));
            n++;
        }
        BedrockFx.particleVars(m.at.clone().add(0, 0.2, 0), "hel_weapons:breakwater", viewRange, Map.of("r", r));
        plugin.getLogger().info("[kraken] crash hit " + n);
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
        maws.clear();
        drawn.forEach(MawFx::remove);
        drawn.clear();
    }
}
