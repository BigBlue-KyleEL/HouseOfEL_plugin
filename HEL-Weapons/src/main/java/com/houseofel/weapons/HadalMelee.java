package com.houseofel.weapons;

import com.houseofel.weapons.fx.BubbleFx;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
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
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Hadal Knell's left click (context-sensitive, kit 2026-10-12) and Ballast (2026-10-13):
 * <ul>
 *   <li><b>Heavy Bash</b> (anchor in hand): a slow, heavy close-range hit in front of him. Kyle 2026-12-14 "should be slow
 *       because it is heavy": it lands windup-ticks after the click, when the swing comes down, and shakes the ground.</li>
 *   <li><b>Wrecking Swing</b> (anchor out): the anchor is yanked in to a set radius and sweeps one full circle around
 *       him, hitting and throwing back everything it passes; on a stuck anchor it rips it free into the swing.</li>
 *   <li><b>Ballast</b> (anchor in hand): knockback immunity + a small damage reduction, no slowdown. Anchor out: light.</li>
 * </ul>
 */
public final class HadalMelee implements Listener {
    private static final NamespacedKey BALLAST = new NamespacedKey(WeaponItems.NAMESPACE, "ballast");

    public record Settings(double bashDamage, double bashReach, double bashArc, long bashCooldownMs, double bashKnockback,
                           double swingRadius, int swingTicks, double swingDamage, double swingKnockback, long swingCooldownMs,
                           boolean ballast, double ballastReduction, int bashWindup, double feed) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getDouble("heavy-bash.damage", 9), c.getDouble("heavy-bash.reach", 4),
                    c.getDouble("heavy-bash.arc-degrees", 120), c.getLong("heavy-bash.cooldown-ms", 1500),
                    c.getDouble("heavy-bash.knockback", 1.2), c.getDouble("wrecking-swing.radius", 5),
                    c.getInt("wrecking-swing.ticks", 26), c.getDouble("wrecking-swing.damage", 7),
                    c.getDouble("wrecking-swing.knockback", 0.9), c.getLong("wrecking-swing.cooldown-ms", 3300),
                    c.getBoolean("ballast.enabled", true), c.getDouble("ballast.damage-reduction", 0.15),
                    c.getInt("heavy-bash.windup-ticks", 9), c.getDouble("pressure-per-hit", 5));
        }
    }

    private static final class Swing {
        int t;
        double startAngle, angle, spin, fall;
        boolean spent, down;
        final Set<UUID> hit = new HashSet<>();
    }

    private final Plugin plugin;
    private final Settings s;
    private final HadalKnell hadal;
    private final Sweep sweep;
    private final BubbleFx fx;
    private final Map<UUID, Long> bashCd = new HashMap<>(), swingCd = new HashMap<>();
    private final Map<UUID, Swing> swings = new HashMap<>();

    public HadalMelee(Plugin plugin, Settings settings, HadalKnell hadal, Sweep sweep, BubbleFx fx) {
        this.plugin = plugin;
        this.s = settings;
        this.hadal = hadal;
        this.sweep = sweep;
        this.fx = fx;
        hadal.onSwing("hand", this::bash);
        hadal.onSwing("out", this::startSwing);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    void bash(Player p) {
        long now = System.currentTimeMillis();
        Long cd = bashCd.get(p.getUniqueId());
        if (cd != null && now < cd) return;
        bashCd.put(p.getUniqueId(), now + s.bashCooldownMs());
        p.getWorld().playSound(p.getLocation(), "entity.iron_golem.attack", 0.6f, 0.5f);
        p.getWorld().playSound(p.getLocation(), "block.chain.step", 0.8f, 0.5f);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline() && !p.isDead() && hadal.inHand(p)) land(p);
        }, s.bashWindup());
    }

    /** The swing comes down. */
    private void land(Player p) {
        Vector f = p.getLocation().getDirection().setY(0);
        f = f.lengthSquared() < 1e-6 ? new Vector(0, 0, 1) : f.normalize();
        int n = 0;
        for (LivingEntity m : sweep.targets(p, s.bashReach(), s.bashArc())) {
            if (n++ < 5) hadal.feedPressure(p.getUniqueId(), s.feed());
            sweep.damage(m, p, s.bashDamage());
            m.setVelocity(m.getVelocity().add(f.clone().multiply(s.bashKnockback()).setY(0.4)));
            fx.chunks(m.getWorld(), m.getLocation().add(0, 1, 0).toVector(), "abyss", 8, 0.3, 2.5, 0.1, 0.3, -8);
        }
        Location at = p.getLocation().add(f.clone().multiply(2.2)).add(0, 0.2, 0);
        fx.chunks(at.getWorld(), at.toVector(), "rust", 16, 0.6, 4, 0.11, 0.45, -11);
        hadal.fx().groundDust(at, 35, 0.8, 0.15);
        hadal.thump.accept(at, 0.6);
        at.getWorld().playSound(at, "block.anvil.land", 0.7f, 0.5f);
        at.getWorld().playSound(at, "block.heavy_core.fall", 1.2f, 0.5f);
    }

    void startSwing(Player p) {
        long now = System.currentTimeMillis();
        Long cd = swingCd.get(p.getUniqueId());
        if ((cd != null && now < cd) || swings.containsKey(p.getUniqueId())) return;
        HadalKnell.Anchor a = hadal.anchor(p);
        if (a.state == HadalKnell.State.HAND || a.state == HadalKnell.State.CARRIED) return;
        swingCd.put(p.getUniqueId(), now + s.swingCooldownMs());
        if (a.state == HadalKnell.State.STUCK) a.world.playSound(a.pos.toLocation(a.world), "block.chain.break", 1f, 0.7f);
        hadal.release(a);
        hadal.unline(a);
        a.hooked = null;
        a.ripped = a.slung = false;
        a.vel = new Vector();
        a.swinging = true;
        a.state = HadalKnell.State.LYING;   // the swing drives it from here
        Swing sw = new Swing();
        Vector rel = a.pos.clone().subtract(p.getLocation().toVector());
        sw.startAngle = Math.atan2(rel.getZ(), rel.getX());
        swings.put(p.getUniqueId(), sw);
        p.getWorld().playSound(p.getLocation(), "entity.player.attack.sweep", 1f, 0.5f);
    }

    private void tick() {
        for (var it = swings.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            Player p = hadal.player(e.getKey());
            Swing sw = e.getValue();
            HadalKnell.Anchor a = p == null ? null : hadal.anchors.get(p.getUniqueId());
            if (a == null || a.state == HadalKnell.State.HAND) {
                it.remove();
                continue;
            }
            sw.t++;
            Vector c = p.getLocation().add(0, 1.0, 0).toVector();
            if (!sw.spent) {
                double f = Math.min(1, sw.t / (double) s.swingTicks());   // heaved into motion, let go at full speed
                sw.angle = sw.startAngle + Math.PI * 2 * (1.5 * f * f - 0.5 * f * f * f);
                a.face = new Vector(Math.cos(sw.angle), 0, Math.sin(sw.angle));   // crown out, the chain holds the ring
                a.pos = c.clone().add(a.face.clone().multiply(s.swingRadius()));
                if (f >= 1) {
                    sw.spent = true;
                    sw.spin = Math.PI * 3 / s.swingTicks();   // what is left of the swing
                }
            } else if (!coast(a, sw, c)) {
                it.remove();
                continue;
            }
            if (sw.t % 6 == 0 && !sw.down) p.getWorld().playSound(a.pos.toLocation(a.world), "entity.player.attack.sweep", 0.8f, 0.4f);
            for (Entity m : a.world.getNearbyEntities(a.pos.toLocation(a.world), 1.6, 1.6, 1.6)) {
                if (!sweep.hittable(m) || !sw.hit.add(m.getUniqueId())) continue;
                sweep.damage((LivingEntity) m, p, sw.spent ? s.swingDamage() * 0.5 : s.swingDamage());
                if (sw.hit.size() <= 5) hadal.feedPressure(p.getUniqueId(), s.feed());
                Vector out = m.getLocation().toVector().subtract(c).setY(0);
                if (out.lengthSquared() > 1e-4) m.setVelocity(out.normalize().multiply(s.swingKnockback()).setY(0.4));
                fx.chunks(a.world, m.getLocation().add(0, 1, 0).toVector(), "abyss", 6, 0.3, 2, 0.09, 0.3, -7);
            }
            if (sw.t % 3 == 0) fx.chunks(a.world, a.pos, "abyss", 3, 0.2, 1, 0.07, 0.25, -4);
        }
        if (!s.ballast()) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            AttributeInstance kb = p.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
            if (kb == null) continue;
            boolean on = hadal.inHand(p), has = kb.getModifier(BALLAST) != null;
            if (on && !has) kb.addModifier(new AttributeModifier(BALLAST, 1, AttributeModifier.Operation.ADD_NUMBER));
            else if (!on && has) kb.removeModifier(BALLAST);
        }
    }

    /**
     * After the circle (Kyle 2026-12-15: "leftover inertia ... slowly descends as it's spinning and drags in the ground"):
     * it keeps going round him, sinking, then scrapes to a stop. Pulling takes over at any moment.
     * @return false when it is done.
     */
    private boolean coast(HadalKnell.Anchor a, Swing sw, Vector c) {
        if (a.pulling || a.state != HadalKnell.State.LYING) {
            a.swinging = false;
            return false;
        }
        sw.spin *= sw.down ? 0.80 : 0.94;
        sw.angle += sw.spin;
        Vector flat = new Vector(Math.cos(sw.angle), 0, Math.sin(sw.angle));
        double r = Math.max(1.5, Math.min(s.swingRadius(), a.pos.clone().subtract(c).setY(0).length()));
        Vector next = c.clone().add(flat.clone().multiply(r)).setY(a.pos.getY());
        if (!next.toLocation(a.world).getBlock().isPassable()) {
            if (sw.down && next.clone().add(new Vector(0, 1, 0)).toLocation(a.world).getBlock().isPassable()) next.setY(Math.floor(next.getY()) + 1.2);
            else {   // a wall stops it
                a.world.playSound(a.pos.toLocation(a.world), "block.anvil.land", 0.6f, 0.6f);
                a.swinging = false;
                hadal.drop(a);
                return false;
            }
        }
        sw.fall = Math.min(0.5, sw.fall + 0.012);
        var ground = a.world.rayTraceBlocks(next.toLocation(a.world), new Vector(0, -1, 0), sw.fall + 0.2,
                org.bukkit.FluidCollisionMode.NEVER, true);
        if (ground != null) {
            next.setY(ground.getHitPosition().getY() + 0.2);
            if (!sw.down) {
                a.world.playSound(next.toLocation(a.world), "block.heavy_core.fall", 1.2f, 0.5f);
                hadal.thump.accept(next.toLocation(a.world), 0.3);
            }
            sw.down = true;
            sw.fall = 0.1;
        } else {
            next.setY(next.getY() - sw.fall);
            sw.down = false;
        }
        a.pos = next;
        double droop = sw.down ? 0 : Math.min(0.6, sw.fall * 2.5);   // the crown hangs lower as it loses speed
        a.face = flat.setY(-droop).normalize();
        if (sw.down) {
            hadal.fx().groundDust(next.toLocation(a.world), 5, 0.3, 0.08);
            if (sw.t % 3 == 0) a.world.playSound(next.toLocation(a.world), "block.heavy_core.step", 0.9f, 0.5f);
        }
        if (sw.down && sw.spin < 0.012) {
            a.swinging = false;
            return false;
        }
        if (sw.t > 160) {   // over a drop: let it fall the rest of the way
            a.swinging = false;
            hadal.drop(a);
            return false;
        }
        return true;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        if (s.ballast() && event.getEntity() instanceof Player p && hadal.inHand(p)) {
            event.setDamage(event.getDamage() * (1 - s.ballastReduction()));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        AttributeInstance kb = event.getPlayer().getAttribute(Attribute.KNOCKBACK_RESISTANCE);
        if (kb != null) kb.removeModifier(BALLAST);
        swings.remove(event.getPlayer().getUniqueId());
    }
}
