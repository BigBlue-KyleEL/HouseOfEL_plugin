package com.houseofel.weapons;

import com.houseofel.weapons.engine.KyutiRules;
import com.houseofel.weapons.engine.SkillTag;
import com.houseofel.weapons.fx.KyutiFx;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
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
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Whirl (skill button, slot 8; Kyle 2026-12-24): ONE light whirlwind, 5 blocks in front of her, that stays where she made it. Every
 * enemy within {@code area} (5.5) blocks of ITS middle at the press rides round it for ~3 s, taking ~1 damage every 0.5 s, and is
 * set down dizzy where it then is. No limit on their number; enemies at her far sides and behind her stay where they are. Nobody
 * caught = nothing happens and no cooldown (~10 s). Bosses take the damage but are never moved. Threat: Control.
 * <p>
 * It is over early, and everybody is let go, when she dies, leaves, changes world or puts the staff away.
 */
public final class KyutiWhirl implements Listener {
    public record Settings(boolean enabled, double ahead, double area, int ticks, double damage, int damageEveryTicks,
                           long cooldownMs, Set<String> bosses) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            List<String> b = c.getStringList("bosses");
            if (b.isEmpty()) b = List.of("WITHER", "ENDER_DRAGON", "WARDEN", "ELDER_GUARDIAN");
            return new Settings(c.getBoolean("enabled", true), c.getDouble("ahead", 5), c.getDouble("area", 5.5),
                    (int) Math.round(c.getDouble("seconds", 3) * 20), c.getDouble("damage", 1),
                    (int) Math.max(1, Math.round(c.getDouble("damage-interval-ms", 500) / 50.0)),
                    Math.round(c.getDouble("cooldown-seconds", 10) * 1000), Set.copyOf(b));
        }
    }

    /** One enemy in it; {@code rider} is null for a boss, and for one another wind has already. */
    private static final class Caught {
        final LivingEntity mob;
        final double angle, distance;
        final int slot;
        WindCarry.Rider rider;
        KyutiFx.Lasting wind;

        Caught(LivingEntity mob, double angle, double distance, int slot) {
            this.mob = mob;
            this.angle = angle;
            this.distance = distance;
            this.slot = slot;
        }
    }

    private final class Wind {
        final UUID owner;
        final Location foot;
        final KyutiFx.Whirl look;
        final List<Caught> caught = new ArrayList<>();
        int riders, age;

        Wind(Player owner, Location foot) {
            this.owner = owner == null ? null : owner.getUniqueId();
            this.foot = foot;
            this.look = kit.fx().whirl(owner, foot);
        }
    }

    private final Kyuti kit;
    private final Settings s;
    private final List<Wind> winds = new ArrayList<>();
    private long casts, ticksHeld, damageTicks;

    public KyutiWhirl(Kyuti kit, Settings settings) {
        this.kit = kit;
        this.s = settings;
        Bukkit.getScheduler().runTaskTimer(kit.plugin(), this::tick, 1L, 1L);
    }

    public Settings settings() {
        return s;
    }

    /** Where it would stand now. */
    public Location foot(Player p) {
        return Kyuti.groundAhead(p.getLocation(), p.getEyeHeight(), s.ahead());
    }

    /** The button. @return true when at least one enemy was caught (only then does the cooldown start) */
    public boolean press(Player p) {
        if (!s.enabled()) return false;
        int n = whirlAt(p, foot(p));
        if (n == 0) {
            p.sendActionBar(Component.text("Whirl: no enemies in front of you", TextColor.color(0x6ED6CE)));
            return false;
        }
        kit.pose().play(p, "whirl");
        ThreatService.record(p, SkillTag.CONTROL, "Whirl");
        p.getWorld().playSound(p.getLocation(), "entity.breeze.charge", 0.8f, 1.4f);
        return true;
    }

    /** Catches every enemy round {@code foot} (owner may be null: self-test). @return how many */
    public int whirlAt(Player owner, Location foot) {
        List<LivingEntity> found = new ArrayList<>();
        double r = s.area();
        for (Entity e : foot.getWorld().getNearbyEntities(foot, r + 1, 6, r + 1)) {
            Location l = e.getLocation();
            if (e instanceof LivingEntity le && KyutiRules.whirled(l.getX() - foot.getX(), l.getY() - foot.getY(), l.getZ() - foot.getZ(), r)
                    && kit.enemy(e) && !spinning(e)) found.add(le);
        }
        if (found.isEmpty()) return 0;
        casts++;
        Wind w = new Wind(owner, foot.clone());
        found.sort(Comparator.comparingDouble(m -> KyutiRules.angle(m.getLocation().getX() - foot.getX(), m.getLocation().getZ() - foot.getZ())));
        w.riders = (int) found.stream().filter(m -> !boss(m)).count();
        int slot = 0;
        for (LivingEntity mob : found) {
            Location l = mob.getLocation();
            double dx = l.getX() - foot.getX(), dz = l.getZ() - foot.getZ();
            boolean boss = boss(mob);
            Caught c = new Caught(mob, KyutiRules.angle(dx, dz), Math.hypot(dx, dz), boss ? 0 : slot++);
            if (!boss) c.rider = kit.carry().take(mob);
            w.caught.add(c);
        }
        winds.add(w);
        return found.size();
    }

    private boolean boss(Entity e) {
        return s.bosses().contains(e.getType().name());
    }

    public boolean spinning(Entity e) {
        for (Wind w : winds) for (Caught c : w.caught) if (c.mob.equals(e)) return true;
        return false;
    }

    /** Enemies in a whirlwind now. */
    public int active() {
        return winds.stream().mapToInt(w -> w.caught.size()).sum();
    }

    private void tick() {
        for (Wind w : List.copyOf(winds)) {
            Player owner = w.owner == null ? null : Bukkit.getPlayer(w.owner);
            boolean here = w.owner == null || owner != null && !owner.isDead() && owner.getWorld() == w.foot.getWorld() && kit.holdsStaff(owner);
            w.age++;
            if (!here || w.age > s.ticks() || !w.foot.isChunkLoaded()) {
                end(w, w.age <= s.ticks());
                continue;
            }
            step(w, owner);
            if (w.caught.isEmpty() && winds.contains(w)) end(w, w.age < s.ticks() - 2);
        }
    }

    /** Everybody one tick further, and the damage, in one go. */
    private void step(Wind w, Player owner) {
        boolean hurts = w.age % s.damageEveryTicks() == 0;
        w.caught.removeIf(c -> {
            if (!winds.contains(w)) return false;                    // she died of an enemy's thorns: all are let go already
            boolean on = c.mob.isValid() && !c.mob.isDead();
            if (on && c.rider != null) {
                KyutiRules.Ride at = KyutiRules.whirl(c.slot, w.riders, w.age, c.angle, c.distance, s.ticks());
                double[] o = at.offset();
                float yaw = turned(c.rider.at().getYaw(), at.yaw());
                on = c.rider.to(w.foot.clone().add(o[0], o[1], o[2]), yaw);
                if (on) ticksHeld++;
                if (on && w.age == 8) c.wind = w.look.rider(c.mob, yaw);
                if (on && c.wind != null) {
                    Location l = c.rider.at();
                    l.setYaw(at.yaw());
                    c.wind.move(l);
                }
            }
            if (on && hurts) {
                kit.damage(c.mob, owner, s.damage());
                damageTicks++;
                on = c.mob.isValid() && !c.mob.isDead();
            }
            if (!on) out(c);
            return !on;
        });
    }

    /** It turns to its way, but not in one jerk. */
    static float turned(float now, float to) {
        return (float) (now + Math.clamp(KyutiRules.wrap(to - now), -30, 30));
    }

    private void out(Caught c) {
        if (c.wind != null) c.wind.end();
        if (c.rider != null) c.rider.letGo();
    }

    private void end(Wind w, boolean early) {
        winds.remove(w);
        for (Caught c : w.caught) {
            out(c);
            if (c.rider != null && c.mob.isValid() && !c.mob.isDead()) kit.fx().dizzy(c.mob);
        }
        w.look.end(early);
    }

    private void gone(Player p) {
        for (Wind w : List.copyOf(winds)) if (p.getUniqueId().equals(w.owner)) end(w, true);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        gone(event.getEntity());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        gone(event.getPlayer());
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent event) {
        gone(event.getPlayer());
    }

    public void clear() {
        List.copyOf(winds).forEach(w -> end(w, true));
    }

    public String describe() {
        return casts + " Whirls, " + ticksHeld + " carried ticks, " + damageTicks + " damage ticks";
    }
}
