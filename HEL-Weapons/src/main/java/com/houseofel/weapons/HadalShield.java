package com.houseofel.weapons;

import com.houseofel.weapons.fx.BedrockFx;
import com.houseofel.weapons.fx.BubbleFx;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Hadal Knell's F key (context-sensitive, kit 2026-10-12): anchor in hand = <b>Breakwater</b>: he slams the anchor into
 * the ground at his feet (it stays planted there: pull it to get it back) and a water-wall dome rises around it for a
 * while: players inside take less damage, and mob projectiles entering it stop dead. Anchor out = <b>Ship's Bell</b>: he
 * rings it where it lies: every mob on his chain is locked in place for a few seconds (Kyle 2026-12-19), and a big
 * ghost of a wreck's bell ({@link com.houseofel.weapons.fx.GhostBell}) tolls over it: every hostile mob within 100 blocks
 * runs to him, 50% faster ({@link HadalTaunt}). While it tolls, Breakwater's protection (less damage, mob projectiles stop)
 * covers him and the space round the bell too. Tank chain: F
 * plants the shield, F again rings the bell, enemies charge the wall. Sneak + F is Kraken's Maw (handed off).
 */
public final class HadalShield implements Listener {
    public record Settings(double radius, long ms, double reduction, long cooldownMs, double bellRange, long tauntMs,
                           long bellCooldownMs, long lockMs, double hurry, int maxCalled) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getDouble("breakwater.radius", 14), Math.round(c.getDouble("breakwater.seconds", 8) * 1000),
                    c.getDouble("breakwater.damage-reduction", 0.3), c.getLong("breakwater.cooldown-ms", 15000),
                    c.getDouble("ships-bell.range", 100), Math.round(c.getDouble("ships-bell.taunt-seconds", 16) * 1000),
                    c.getLong("ships-bell.cooldown-ms", 30000),
                    Math.round(c.getDouble("ships-bell.lock-seconds", 5) * 1000),
                    c.getDouble("ships-bell.speed-bonus", 0.5), c.getInt("ships-bell.max-mobs", 80));
        }
    }

    final class Wall {
        final UUID owner;
        final Location at;
        final long until;
        final com.houseofel.weapons.fx.SeaDome dome;

        Wall(UUID owner, Location at, long until) {
            this.owner = owner;
            this.at = at;
            this.until = until;
            this.dome = hadal.fx().dome(at, s.radius());
        }
    }

    private final Settings s;
    private final HadalKnell hadal;
    private final BubbleFx fx;
    private final PlatformService platforms;
    private final double viewRange;
    final List<Wall> walls = new ArrayList<>();
    private final Map<UUID, Long> wallCd = new HashMap<>(), bellCd = new HashMap<>();

    /** A tolling bell. */
    private static final class Ring {
        final UUID owner;
        final Location at;
        final long until;
        final com.houseofel.weapons.fx.GhostBell bell;

        Ring(UUID owner, Location at, long until, com.houseofel.weapons.fx.GhostBell bell) {
            this.owner = owner;
            this.at = at;
            this.until = until;
            this.bell = bell;
        }
    }

    private record Zone(UUID owner, Location at) {
    }

    private final List<Ring> rings = new ArrayList<>();
    final HadalTaunt taunt;
    private Consumer<Player> sneakF = p -> { };
    private long ticks;

    public HadalShield(Plugin plugin, Settings settings, HadalKnell hadal, BubbleFx fx, PlatformService platforms, double viewRange) {
        this.s = settings;
        this.hadal = hadal;
        this.fx = fx;
        this.platforms = platforms;
        this.viewRange = viewRange;
        this.taunt = new HadalTaunt(settings.hurry(), 5, settings.maxCalled(), hadal::player);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    public Settings settings() {
        return s;
    }

    void onSneakF(Consumer<Player> h) {
        sneakF = h;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onF(PlayerSwapHandItemsEvent event) {
        Player p = event.getPlayer();
        if (!hadal.holdsWeapon(p)) return;
        event.setCancelled(true);
        if (p.isSneaking()) {
            sneakF.accept(p);
            return;
        }
        HadalKnell.Anchor a = hadal.anchor(p);
        if (a.state == HadalKnell.State.HAND) breakwater(p, a);
        else bell(p, a);
    }

    private void breakwater(Player p, HadalKnell.Anchor a) {
        long now = System.currentTimeMillis();
        Long cd = wallCd.get(p.getUniqueId());
        if (cd != null && now < cd) {
            p.sendActionBar(net.kyori.adventure.text.Component.text("Breakwater: " + ((cd - now) / 1000 + 1) + " s",
                    net.kyori.adventure.text.format.TextColor.color(0x4696DC)));
            return;
        }
        wallCd.put(p.getUniqueId(), now + s.cooldownMs());
        Location feet = p.getLocation();
        a.world = p.getWorld();
        a.pos = feet.toVector().add(new Vector(0, 0.3, 0));
        a.state = HadalKnell.State.STUCK;   // planted: pull to get it back
        a.face = new Vector(0, -1, 0);
        a.vel = new Vector();
        hadal.unline(a);
        hadal.thump.accept(feet, 0.8);
        plant(p.getUniqueId(), feet, now);
        ThreatService.record(p, com.houseofel.weapons.engine.SkillTag.TANK, "Breakwater");
        p.getWorld().playSound(feet, "block.anvil.land", 1f, 0.5f);
        p.getWorld().playSound(feet, "entity.player.splash.high_speed", 1f, 0.7f);
        hadal.feedPressure(p.getUniqueId(), 0);
    }

    Wall plant(UUID owner, Location at, long now) {
        Wall w = new Wall(owner, at.clone(), now + s.ms());
        walls.add(w);
        fx.chunks(at.getWorld(), at.toVector().add(new Vector(0, 0.3, 0)), "abyss", 24, 2, 4, 0.11, 0.4, -6);
        return w;
    }

    private void bell(Player p, HadalKnell.Anchor a) {
        long now = System.currentTimeMillis();
        Long cd = bellCd.get(p.getUniqueId());
        if (cd != null && now < cd) {
            p.sendActionBar(net.kyori.adventure.text.Component.text("Ship's Bell: " + ((cd - now) / 1000 + 1) + " s",
                    net.kyori.adventure.text.format.TextColor.color(0x4696DC)));
            return;
        }
        bellCd.put(p.getUniqueId(), now + s.bellCooldownMs());
        Location at = a.pos.toLocation(a.world);
        int n = ring(p, at, now);
        int held = hadal.lockAll(a, now, s.lockMs());
        p.sendActionBar(net.kyori.adventure.text.Component.text(held == 0 ? "Ship's Bell: nothing on the chain" : "Ship's Bell: "
                + held + " locked in place", net.kyori.adventure.text.format.TextColor.color(0x4696DC)));
        ThreatService.record(p, com.houseofel.weapons.engine.SkillTag.TANK, "Ship's Bell");
        at.getWorld().playSound(at, "ambient.underwater.enter", 2f, 0.5f);
        fx.chunks(at.getWorld(), at.toVector(), "abyss", 14, 0.8, 5, 0.1, 0.35, -3);
        hadal.feedPressure(p.getUniqueId(), 5);
        Bukkit.getLogger().info("[hadal] " + p.getName() + " rings the Ship's Bell: " + held + " chained mobs locked, " + n + " taunted");
    }

    /** Rings the bell at {@code at} for {@code kyle}. @return how many mobs come. */
    int ring(Player kyle, Location at, long now) {
        rings.add(new Ring(kyle.getUniqueId(), at.clone(), now + s.tauntMs(), hadal.fx().bell(at)));
        return taunt.call(kyle.getUniqueId(), at, s.bellRange(), now + s.tauntMs());
    }

    /** Where Breakwater's protection holds now: in the domes, round a tolling bell and round whoever rang it. */
    private List<Zone> zones(long now) {
        List<Zone> out = new ArrayList<>();
        for (Wall w : walls) out.add(new Zone(w.owner, w.at));
        for (Ring r : rings) {
            if (now > r.until) continue;
            out.add(new Zone(r.owner, r.at));
            Player p = hadal.player(r.owner);
            if (p != null) out.add(new Zone(r.owner, p.getLocation()));
        }
        return out;
    }

    private void tick() {
        ticks++;
        long now = System.currentTimeMillis();
        walls.removeIf(w -> {
            if (now <= w.until) return false;
            w.dome.remove();
            w.at.getWorld().playSound(w.at, "ambient.underwater.exit", 2f, 0.6f);
            return true;
        });
        for (Wall w : walls) {
            w.dome.tick((int) ((w.until - now) / 50));
            if (ticks % 10 == 0) BedrockFx.particleVars(w.at, "hel_weapons:breakwater", viewRange, Map.of("r", s.radius()));
        }
        double r = s.radius();
        for (Zone z : zones(now)) {   // incoming mob projectiles stop dead
            for (Entity e : z.at().getWorld().getNearbyEntities(z.at(), r, r, r)) {
                if (e instanceof Projectile pr && !(pr.getShooter() instanceof Player) && e.getLocation().distanceSquared(z.at()) <= r * r) {
                    fx.chunks(e.getWorld(), e.getLocation().toVector(), "abyss", 5, 0.2, 1.5, 0.08, 0.25, -6);
                    e.remove();
                }
            }
        }
        rings.removeIf(x -> !x.bell.tick() && now > x.until);
        taunt.tick(now);
    }

    void clear() {
        walls.forEach(w -> w.dome.remove());
        walls.clear();
        rings.forEach(r -> r.bell.remove());
        rings.clear();
        taunt.clear();
    }

    /** Behind the Breakwater: players inside take less damage (and it fills Kyle's Pressure meter). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p) || walls.isEmpty() && rings.isEmpty()) return;
        for (Zone z : zones(System.currentTimeMillis())) {
            if (z.at().getWorld() != p.getWorld() || p.getLocation().distanceSquared(z.at()) > s.radius() * s.radius()) continue;
            double cut = event.getDamage() * s.reduction();
            event.setDamage(event.getDamage() - cut);
            hadal.feedPressure(z.owner(), cut * 2);
            return;
        }
    }

    boolean inside(Location l) {
        for (Wall w : walls) if (w.at.getWorld() == l.getWorld() && l.distanceSquared(w.at) <= s.radius() * s.radius()) return true;
        return false;
    }
}
