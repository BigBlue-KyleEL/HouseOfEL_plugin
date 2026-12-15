package com.houseofel.weapons;

import com.houseofel.weapons.fx.BedrockFx;
import com.houseofel.weapons.fx.BubbleFx;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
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
 * rings it where it lies, and every mob within range is forced onto him for a few seconds (hard taunt). Tank chain: F
 * plants the shield, F again rings the bell, enemies charge the wall. Sneak + F is Kraken's Maw (handed off).
 */
public final class HadalShield implements Listener {
    public record Settings(double radius, long ms, double reduction, long cooldownMs, double bellRange, long tauntMs,
                           long bellCooldownMs) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getDouble("breakwater.radius", 4), Math.round(c.getDouble("breakwater.seconds", 8) * 1000),
                    c.getDouble("breakwater.damage-reduction", 0.3), c.getLong("breakwater.cooldown-ms", 15000),
                    c.getDouble("ships-bell.range", 12), Math.round(c.getDouble("ships-bell.taunt-seconds", 5) * 1000),
                    c.getLong("ships-bell.cooldown-ms", 10000));
        }
    }

    final class Wall {
        final UUID owner;
        final Location at;
        final long until;

        Wall(UUID owner, Location at, long until) {
            this.owner = owner;
            this.at = at;
            this.until = until;
        }
    }

    private static final Color FOAM = Color.fromRGB(214, 240, 236), SEA = Color.fromRGB(70, 150, 220);

    private final Settings s;
    private final HadalKnell hadal;
    private final BubbleFx fx;
    private final PlatformService platforms;
    private final double viewRange;
    final List<Wall> walls = new ArrayList<>();
    private final Map<UUID, Long> wallCd = new HashMap<>(), bellCd = new HashMap<>();
    /** mob -> (Kyle, until) */
    private final Map<UUID, Object[]> taunted = new HashMap<>();
    private Consumer<Player> sneakF = p -> { };
    private long ticks;

    public HadalShield(Plugin plugin, Settings settings, HadalKnell hadal, BubbleFx fx, PlatformService platforms, double viewRange) {
        this.s = settings;
        this.hadal = hadal;
        this.fx = fx;
        this.platforms = platforms;
        this.viewRange = viewRange;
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
        a.bends.clear();
        plant(p.getUniqueId(), feet, now);
        ThreatService.record(p, com.houseofel.weapons.engine.SkillTag.TANK, "Breakwater");
        p.getWorld().playSound(feet, "block.anvil.land", 1f, 0.5f);
        p.getWorld().playSound(feet, "entity.player.splash.high_speed", 1f, 0.7f);
        hadal.feedPressure(p.getUniqueId(), 0);
    }

    Wall plant(UUID owner, Location at, long now) {
        Wall w = new Wall(owner, at.clone(), now + s.ms());
        walls.add(w);
        fx.chunks(at.getWorld(), at.toVector().add(new Vector(0, 0.3, 0)), "abyss", 16, s.radius() * 0.5, 4, 0.11, 0.4, -6);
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
        ThreatService.record(p, com.houseofel.weapons.engine.SkillTag.TANK, "Ship's Bell");
        at.getWorld().playSound(at, "block.bell.use", 2f, 0.5f);
        at.getWorld().playSound(at, "block.bell.resonate", 1f, 0.7f);
        BedrockFx.particleVars(at, "hel_weapons:breakwater", viewRange, Map.of("r", 1.5));
        fx.chunks(at.getWorld(), at.toVector(), "abyss", 14, 0.8, 5, 0.1, 0.35, -3);
        hadal.feedPressure(p.getUniqueId(), 5);
        Bukkit.getLogger().info("[hadal] " + p.getName() + " rings the Ship's Bell: " + n + " mobs taunted");
    }

    /** Hard taunt: every mob in range targets {@code kyle} for taunt-seconds. @return how many. */
    int ring(Player kyle, Location at, long now) {
        int n = 0;
        double r = s.bellRange();
        for (Entity e : at.getWorld().getNearbyEntities(at, r, r, r)) {
            if (!(e instanceof Mob m) || e.hasMetadata("NPC") || e.getLocation().distanceSquared(at) > r * r) continue;
            if (kyle != null) {
                m.setTarget(kyle);
                ThreatService.force(m, kyle, s.tauntMs());   // the Bell beats the threat counters (Masterfile 3.A)
            }
            taunted.put(m.getUniqueId(), new Object[]{kyle == null ? null : kyle.getUniqueId(), now + s.tauntMs()});
            n++;
        }
        return n;
    }

    private void tick() {
        ticks++;
        long now = System.currentTimeMillis();
        walls.removeIf(w -> now > w.until);
        for (Wall w : walls) {
            if (ticks % 5 == 0) drawWall(w);
            double r = s.radius();
            for (Entity e : w.at.getWorld().getNearbyEntities(w.at, r, r, r)) {   // incoming mob projectiles stop dead
                if (e instanceof Projectile pr && !(pr.getShooter() instanceof Player) && e.getLocation().distanceSquared(w.at) <= r * r) {
                    fx.chunks(e.getWorld(), e.getLocation().toVector(), "abyss", 5, 0.2, 1.5, 0.08, 0.25, -6);
                    e.remove();
                }
            }
        }
        if (ticks % 10 == 0) {   // keep the taunt on
            taunted.entrySet().removeIf(en -> (long) en.getValue()[1] < now);
            for (var en : taunted.entrySet()) {
                if (Bukkit.getEntity(en.getKey()) instanceof Mob m && en.getValue()[0] instanceof UUID k
                        && Bukkit.getPlayer(k) instanceof Player kyle && kyle.getWorld() == m.getWorld()) m.setTarget(kyle);
            }
        }
    }

    private void drawWall(Wall w) {
        BedrockFx.particleVars(w.at.clone().add(0, 0.5, 0), "hel_weapons:breakwater", viewRange, Map.of("r", s.radius()));
        for (Player v : w.at.getWorld().getPlayers()) {
            if (platforms.isBedrock(v) || v.getLocation().distanceSquared(w.at) > viewRange * viewRange) continue;
            for (int i = 0; i < 24; i++) {
                double a = i * Math.PI / 12 + ticks * 0.02;
                Location l = w.at.clone().add(Math.cos(a) * s.radius(), 0.3 + (i % 3) * 0.7, Math.sin(a) * s.radius());
                v.spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, new Particle.DustOptions(i % 2 == 0 ? SEA : FOAM, 1.1f), true);
            }
        }
    }

    /** Behind the Breakwater: players inside take less damage (and it fills Kyle's Pressure meter). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p) || walls.isEmpty()) return;
        for (Wall w : walls) {
            if (w.at.getWorld() != p.getWorld() || p.getLocation().distanceSquared(w.at) > s.radius() * s.radius()) continue;
            double cut = event.getDamage() * s.reduction();
            event.setDamage(event.getDamage() - cut);
            hadal.feedPressure(w.owner, cut);
            return;
        }
    }

    boolean inside(Location l) {
        for (Wall w : walls) if (w.at.getWorld() == l.getWorld() && l.distanceSquared(w.at) <= s.radius() * s.radius()) return true;
        return false;
    }
}
