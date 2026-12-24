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
 * Hadal Knell's left click (context-sensitive, kit 2026-10-12) and Ballast (2026-10-13). It throws mobs back and never hurts
 * them (Kyle 2026-12-19):
 * <ul>
 *   <li><b>Heavy Bash</b> (anchor in hand): a slow, heavy close-range hit in front of him. Kyle 2026-12-14 "should be slow
 *       because it is heavy": it lands windup-ticks after the click, when the swing comes down, and shakes the ground.</li>
 *   <li><b>Wrecking Swing</b> (anchor out): the anchor is yanked in to a set radius and sweeps one full circle around
 *       him, hitting and throwing back everything it passes; on a stuck anchor it rips it free into the swing. Held
 *       (2026-12-16): it keeps going round, faster, until the marks are full, then flies off toward the cursor and drags
 *       him along ({@link HadalKnell#startTow}).</li>
 *   <li><b>Ballast</b> (anchor in hand): knockback immunity + a small damage reduction, no slowdown. Anchor out: light.</li>
 * </ul>
 */
public final class HadalMelee implements Listener {
    private static final NamespacedKey BALLAST = new NamespacedKey(WeaponItems.NAMESPACE, "ballast");

    public record Settings(double bashReach, double bashArc, long bashCooldownMs, double bashKnockback,
                           double swingRadius, int swingTicks, double swingKnockback, long swingCooldownMs,
                           boolean ballast, double ballastReduction, int bashWindup, double feed, int spinTicks, double spinRadius) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getDouble("heavy-bash.reach", 4),
                    c.getDouble("heavy-bash.arc-degrees", 120), c.getLong("heavy-bash.cooldown-ms", 1500),
                    c.getDouble("heavy-bash.knockback", 1.2), c.getDouble("wrecking-swing.radius", 5),
                    c.getInt("wrecking-swing.ticks", 26),
                    c.getDouble("wrecking-swing.knockback", 0.9), c.getLong("wrecking-swing.cooldown-ms", 3300),
                    c.getBoolean("ballast.enabled", true), c.getDouble("ballast.damage-reduction", 0.15),
                    c.getInt("heavy-bash.windup-ticks", 9), c.getDouble("pressure-per-hit", 5),
                    (int) Math.round(c.getDouble("wrecking-swing.hold-seconds", 3) * 20), c.getDouble("wrecking-swing.hold-radius", 6.5));
        }
    }

    private static final class Swing {
        int t;
        double startAngle, startRadius, angle, spin, fall, round, way;
        boolean spent, down, spinning;
        final Set<UUID> hit = new HashSet<>();
    }

    private final Plugin plugin;
    private final Settings s;
    private final HadalKnell hadal;
    private final Sweep sweep;
    private final BubbleFx fx;
    private final Map<UUID, Long> bashCd = new HashMap<>(), swingCd = new HashMap<>();
    private final Map<UUID, Swing> swings = new HashMap<>();
    /** Last left click with the anchor out: without the client mod, clicking on keeps it spinning. */
    private final Map<UUID, Long> lastClick = new HashMap<>();
    private final Map<UUID, Integer> heldFor = new HashMap<>();

    public HadalMelee(Plugin plugin, Settings settings, HadalKnell hadal, Sweep sweep, BubbleFx fx) {
        this.plugin = plugin;
        this.s = settings;
        this.hadal = hadal;
        this.sweep = sweep;
        this.fx = fx;
        hadal.onSwing("hand", this::bash);
        hadal.onSwing("out", this::startSwing);
        hadal.swingRunning = swings::containsKey;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    void bash(Player p) {
        long now = System.currentTimeMillis();
        Long cd = bashCd.get(p.getUniqueId());
        if (cd != null && now < cd) return;
        bashCd.put(p.getUniqueId(), now + s.bashCooldownMs());
        hadal.clips.play(p, "heavy_bash");   // its hit frame is tick 9 = windup-ticks
        p.getWorld().playSound(p.getLocation(), "entity.iron_golem.attack", 0.6f, 0.5f);
        p.getWorld().playSound(p.getLocation(), "block.chain.step", 0.8f, 0.5f);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (hadal.player(p.getUniqueId()) == p && !p.isDead() && hadal.inHand(p)) land(p);
        }, s.bashWindup());
    }

    /** The swing comes down. */
    private void land(Player p) {
        Vector f = p.getLocation().getDirection().setY(0);
        f = f.lengthSquared() < 1e-6 ? new Vector(0, 0, 1) : f.normalize();
        int n = 0;
        for (LivingEntity m : sweep.targets(p, s.bashReach(), s.bashArc())) {
            if (n++ < 5) hadal.feedPressure(p.getUniqueId(), s.feed());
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

    /** He keeps left click down (client mod 0.3.7), or keeps clicking. */
    private boolean holding(UUID id) {
        Long c = lastClick.get(id);
        return hadal.attackHeld(id) || c != null && System.currentTimeMillis() - c < 650;
    }

    void startSwing(Player p) {
        long now = System.currentTimeMillis();
        lastClick.put(p.getUniqueId(), now);
        Long cd = swingCd.get(p.getUniqueId());
        if ((cd != null && now < cd) || swings.containsKey(p.getUniqueId())) return;
        HadalKnell.Anchor a = hadal.anchor(p);
        if (a.state == HadalKnell.State.HAND || a.state == HadalKnell.State.CARRIED || a.ripped || a.tow && a.towPull) return;
        swingCd.put(p.getUniqueId(), now + s.swingCooldownMs());
        if (a.state == HadalKnell.State.STUCK) a.world.playSound(a.pos.toLocation(a.world), "block.chain.break", 1f, 0.7f);
        hadal.release(a);
        hadal.unline(a);
        a.hooked = null;
        a.ripped = a.tow = a.towPull = false;
        a.vel = new Vector();
        a.swinging = true;
        a.state = HadalKnell.State.LYING;   // the swing drives it from here
        Swing sw = new Swing();
        Vector rel = a.pos.clone().subtract(p.getLocation().toVector());
        sw.startAngle = Math.atan2(rel.getZ(), rel.getX());
        sw.startRadius = Math.max(1.5, Math.hypot(rel.getX(), rel.getZ()));
        swings.put(p.getUniqueId(), sw);
        sw.way = HadalMoves.wrap(Math.toDegrees(sw.startAngle) - 90);
        hadal.clips.keep(p, "swing", sw.way, 0);
        p.getWorld().playSound(p.getLocation(), "entity.player.attack.sweep", 1f, 0.5f);
    }

    private void tick() {
        for (Player p : Bukkit.getOnlinePlayers()) {   // held down from the start, or through the last swing's cooldown
            UUID id = p.getUniqueId();
            if (!hadal.attackHeld(id) || !hadal.holdsWeapon(p)) {
                heldFor.remove(id);
                continue;
            }
            HadalKnell.Anchor a = hadal.anchors.get(id);
            if (heldFor.merge(id, 1, Integer::sum) > 4 && a != null && a.state != HadalKnell.State.HAND && !swings.containsKey(id)) startSwing(p);
        }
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
            boolean hold = holding(e.getKey());
            if (!sw.spent) {
                double f = Math.min(1, sw.t / (double) s.swingTicks());
                double r = s.swingRadius(), reel = Math.min(1, sw.t / (12 + Math.max(0, sw.startRadius - r) * 0.4));
                if (f < 1) {
                    sw.angle = sw.startAngle + Math.PI * 2 * (1.5 * f * f - 0.5 * f * f * f);   // heaved into motion
                    r = sw.startRadius + (r - sw.startRadius) * reel * reel * (3 - 2 * reel);
                } else {
                    double k = Math.min(1, (sw.t - s.swingTicks()) / (double) Math.max(1, s.spinTicks() - s.swingTicks()));
                    sw.spin = Math.PI * 3 / s.swingTicks() + 0.2 * k;                            // faster and wider while he holds
                    r += (s.spinRadius() - r) * k;
                    if (!hold && !sw.spinning) sw.spent = true;
                    else if (!sw.spinning) sw.spinning = true;
                    if (!hold) sw.spent = true;
                    if (!sw.spent) sw.angle += sw.spin;
                }
                if (!sw.spent) {
                    hadal.clips.keep(p, sw.spinning ? "spin_up" : "swing", sw.way, 0);
                    sweepTo(p, a, sw, c, r, f);
                    if (hold && sw.t > 5) hadal.marks.show(p, 3.0 * sw.t / s.spinTicks());
                    if (sw.t >= s.spinTicks() && hold && launch(p, a, sw)) {
                        hadal.marks.hide(p);
                        it.remove();
                        continue;
                    }
                } else {
                    hadal.marks.hide(p);
                    hadal.clips.play(p, "swing_coast", hadal.clips.yaw(p));   // it pulls him on round
                }
            } else if (!coast(a, sw, c)) {
                it.remove();
                continue;
            }
            if (sw.t % 6 == 0 && !sw.down) p.getWorld().playSound(a.pos.toLocation(a.world), "entity.player.attack.sweep", 0.8f, 0.4f);
            for (Entity m : a.world.getNearbyEntities(a.pos.toLocation(a.world), 1.6, 1.6, 1.6)) {
                if (!sweep.hittable(m) || !sw.hit.add(m.getUniqueId())) continue;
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
     * The anchor at {@code r} and sw.angle. It starts where it lay, dragged scraping over the ground, and only rises to
     * his height as it gets fast (Kyle 2026-12-16: "it levitates above ground ... we need the same for the beginning").
     */
    private void sweepTo(Player p, HadalKnell.Anchor a, Swing sw, Vector c, double r, double f) {
        Vector flat = new Vector(Math.cos(sw.angle), 0, Math.sin(sw.angle));
        Vector next = c.clone().add(flat.clone().multiply(r));
        double lift = Math.max(0, Math.min(1, (f - 0.4) / 0.6));
        lift = lift * lift * (3 - 2 * lift);
        double floor = a.pos.getY() - 0.6;
        var g = a.world.rayTraceBlocks(next.clone().setY(Math.max(c.getY(), a.pos.getY()) + 0.6).toLocation(a.world), new Vector(0, -1, 0), 8,
                org.bukkit.FluidCollisionMode.NEVER, true);
        if (g != null) floor = g.getHitPosition().getY() + 0.2;
        double want = floor + (c.getY() - floor) * lift, step = 0.7;
        next.setY(a.pos.getY() + Math.max(-step, Math.min(step, want - a.pos.getY())));
        next = free(a.world, next, c, flat, r);
        a.pos = next;
        boolean scraping = lift < 0.15 && Math.abs(next.getY() - floor) < 0.3;
        a.face = flat.setY(-0.35 * (1 - lift) * (scraping ? 0 : 1)).normalize();   // crown out, the chain holds the ring
        if (scraping) {
            hadal.fx().groundDust(next.toLocation(a.world), 6, 0.3, 0.08);
            if (sw.t % 3 == 0) p.getWorld().playSound(next.toLocation(a.world), "block.heavy_core.step", 0.9f, 0.5f);
        }
        if (sw.spinning) {
            sw.round += sw.spin;
            if (sw.round >= Math.PI * 2) {   // every round hits again
                sw.round -= Math.PI * 2;
                sw.hit.clear();
            }
        }
    }

    /**
     * Never inside terrain (Kyle 2026-12-16: next to a mountain it went through the rock and got stuck in it): up and over
     * what is there, else swung in closer to him.
     */
    private static Vector free(org.bukkit.World w, Vector at, Vector c, Vector flat, double r) {
        if (open(w, at)) return at;
        for (double up = 0.5; up <= 2.5; up += 0.5) {
            Vector v = at.clone().add(new Vector(0, up, 0));
            if (open(w, v)) return v;
        }
        for (double rr = r - 0.5; rr >= 1.2; rr -= 0.5) {
            Vector v = c.clone().add(flat.clone().multiply(rr)).setY(at.getY());
            if (open(w, v)) return v;
            if (open(w, v.clone().add(new Vector(0, 1, 0)))) return v.add(new Vector(0, 1, 0));
        }
        return c.clone();
    }

    private static boolean open(org.bukkit.World w, Vector v) {
        return v.toLocation(w).getBlock().isPassable();
    }

    /** Fully charged: it goes when it swings through the side from which it flies toward his cursor. @return gone. */
    private boolean launch(Player p, HadalKnell.Anchor a, Swing sw) {
        Vector eye = p.getEyeLocation().toVector(), dir = p.getEyeLocation().getDirection();
        double leave = Math.atan2(dir.getZ(), dir.getX()) - Math.PI / 2;
        double off = Math.abs(Math.IEEEremainder(sw.angle - leave, Math.PI * 2));
        if (off > sw.spin * 0.6 && sw.t < s.spinTicks() + 24) return false;
        var hit = a.world.rayTraceBlocks(p.getEyeLocation(), dir, 100, org.bukkit.FluidCollisionMode.NEVER, true);
        Vector target = hit == null ? eye.add(dir.clone().multiply(100)) : hit.getHitPosition();
        if (target.distance(a.pos) < 8) target = a.pos.clone().add(dir.clone().multiply(20));   // a wall right in front: just that way
        Vector chest = p.getLocation().add(0, 1.1, 0).toVector(), to = a.pos.clone().subtract(chest);
        var cut = to.lengthSquared() < 1e-4 ? null : a.world.rayTraceBlocks(chest.toLocation(a.world), to.clone().normalize(), to.length(),
                org.bukkit.FluidCollisionMode.NEVER, true);
        if (cut != null || !open(a.world, a.pos)) {   // never let go from inside rock or from behind a wall: from his side
            Vector aim = target.clone().subtract(chest).normalize();
            a.pos = chest.clone().add(aim.multiply(1.2));
        }
        hadal.startTow(a, p, target);
        swingCd.put(p.getUniqueId(), System.currentTimeMillis() + s.swingCooldownMs());
        heldFor.put(p.getUniqueId(), -40);
        return true;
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
        lastClick.remove(event.getPlayer().getUniqueId());
        heldFor.remove(event.getPlayer().getUniqueId());
    }
}
