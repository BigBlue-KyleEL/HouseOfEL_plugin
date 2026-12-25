package com.houseofel.weapons;

import com.houseofel.weapons.engine.BubbleRules;
import com.houseofel.weapons.fx.BubbleFx;
import org.bukkit.Bukkit;
import org.bukkit.Location;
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

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Bubble Shield (kit 2026-10-11; phone controls 2026-11-05: "Shield = Stream at an ally"): her stream bubbles that hit
 * an ally player build a bubble around them instead of popping. Each bubble adds per-bubble shield points up to max;
 * the shield soaks damage until it runs out (then it pops in chunks) and lasts seconds after the last top-up. While it
 * is up the ally takes no fall damage (the bubble floats them down; original pitch: "shoot a falling teammate to save
 * them"). Synergy note (Bubble Shield x Sonic Speed, 2026-10-12): hits land on the shield, not on the ally - built in
 * here; ducky's speed stacks themselves don't exist yet.
 * The bubble is drawn around the ally for everyone EXCEPT the ally (their camera is inside it).
 */
public final class BubbleShield implements Listener, BubbleStream.Hooks {
    public record Settings(boolean enabled, double perBubble, double max, long ms, boolean noFall, double shellRadius) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true), c.getDouble("per-bubble", 1.0), c.getDouble("max", 8),
                    Math.round(c.getDouble("seconds", 6) * 1000), c.getBoolean("no-fall-damage", true),
                    c.getDouble("shell-radius", 1.05));
        }
    }

    private static final class Shield {
        double hp;
        long until;
        com.houseofel.weapons.fx.NaraFx.Shield orb;
    }

    private final Plugin plugin;
    private final Settings s;
    private final BubbleFx fx;
    private final BubbleStream stream;
    private final Map<UUID, Shield> shields = new HashMap<>();
    private long absorbed;

    public BubbleShield(Plugin plugin, Settings settings, BubbleFx fx, BubbleStream stream) {
        this.plugin = plugin;
        this.s = settings;
        this.fx = fx;
        this.stream = stream;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    private StaffPose pose;

    void pose(StaffPose pose) {
        this.pose = pose;
    }

    public Settings settings() {
        return s;
    }

    @Override
    public void hitAlly(Player shooter, Player ally) {
        if (!s.enabled() || ally.equals(shooter)) return;
        boolean fresh = !shields.containsKey(ally.getUniqueId());
        double before = shieldOf(ally);
        give(ally, System.currentTimeMillis());
        shields.get(ally.getUniqueId()).orb.fed(shooter.getLocation().toVector().subtract(ally.getLocation().toVector()).setY(0));
        if (pose != null && before < s.max() && shieldOf(ally) >= s.max()) pose.later(shooter, "shield_ok");
        if (fresh) {
            ThreatService.record(shooter, com.houseofel.weapons.engine.SkillTag.SUPPORT, "Bubble Shield");
            plugin.getLogger().info("[bubble_shield] " + shooter.getName() + " shields " + ally.getName());
            ally.sendActionBar(net.kyori.adventure.text.Component.text("Bubble Shield",
                    net.kyori.adventure.text.format.TextColor.color(0xE0508F)));
        }
    }

    /** One bubble's worth of shield on {@code ally} (players in play; any living entity for the self-test). */
    void give(LivingEntity ally, long now) {
        Shield sh = shields.get(ally.getUniqueId());
        if (sh == null) {
            sh = new Shield();
            shields.put(ally.getUniqueId(), sh);
            sh.orb = fx.nara().shield(ally, centre(ally), s.shellRadius(), stream.palette(ally.getWorld()));
            ally.getWorld().playSound(ally.getLocation(), "block.bubble_column.upwards_inside", 0.8f, 1.4f);
        }
        sh.hp = BubbleRules.shieldAfterBubble(sh.hp, s.perBubble(), s.max());
        sh.until = now + s.ms();
    }

    public double shieldOf(Entity e) {
        Shield sh = shields.get(e.getUniqueId());
        return sh == null ? 0 : sh.hp;
    }

    private static Vector centre(LivingEntity e) {
        return e.getLocation().add(0, e.getHeight() * 0.5, 0).toVector();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        Shield sh = shields.get(event.getEntity().getUniqueId());
        if (sh == null) return;
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL && s.noFall()) {
            event.setCancelled(true);   // the bubble floats them down
            sh.orb.landed(event.getEntity().getLocation());
            return;
        }
        double[] a = BubbleRules.absorb(sh.hp, event.getDamage());
        if (a[0] <= 0) return;
        event.setDamage(event.getDamage() - a[0]);
        sh.hp = a[1];
        absorbed += Math.round(a[0]);
        LivingEntity ally = (LivingEntity) event.getEntity();
        Location from = event.getDamageSource().getSourceLocation();
        sh.orb.hit(from == null || from.getWorld() != ally.getWorld() ? null : from.toVector().subtract(ally.getLocation().toVector()).setY(0));
        if (sh.hp <= 0) burst(ally.getUniqueId(), sh, "used up");
    }

    private void burst(UUID id, Shield sh, String why) {
        shields.remove(id);
        Entity e = Bukkit.getEntity(id);
        if (e != null) sh.orb.burst();
        else sh.orb.remove();
        if (e != null) {
            e.getWorld().playSound(e.getLocation(), "block.bubble_column.bubble_pop", 1f, 0.9f);
            plugin.getLogger().info("[bubble_shield] " + (e instanceof Player p ? p.getName() : e.getType().name()) + "'s shield popped (" + why + ")");
        }
    }

    private void tick() {
        long now = System.currentTimeMillis();
        java.util.List<UUID> ended = new java.util.ArrayList<>();
        for (Map.Entry<UUID, Shield> en : shields.entrySet()) {
            Shield sh = en.getValue();
            Entity e = Bukkit.getEntity(en.getKey());
            if (!(e instanceof LivingEntity le) || !le.isValid() || le.isDead() || now > sh.until) {
                ended.add(en.getKey());
                continue;
            }
            Vector c = centre(le);
            sh.orb.move(c, le.getWorld(), stream.palette(le.getWorld()), sh.hp / s.max());
        }
        for (UUID id : ended) {
            Shield sh = shields.get(id);
            if (sh == null) continue;
            if (Bukkit.getEntity(id) != null) burst(id, sh, now > sh.until ? "time up" : "gone");
            else {
                shields.remove(id);
                sh.orb.remove();
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Shield sh = shields.remove(event.getPlayer().getUniqueId());
        if (sh != null) sh.orb.remove();
    }

    long absorbed() {
        return absorbed;
    }

    public void clear() {
        shields.values().forEach(sh -> sh.orb.remove());
        shields.clear();
    }
}
