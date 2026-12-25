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
 * Hadal Knell's F key = the <b>Ship's Bell</b>, whether he holds the anchor or not (Kyle 2026-12-19; Breakwater's water dome
 * is gone). Anchor in hand: it is planted at his feet first (pull it to get it back). Then a big ghost of a wreck's bell
 * ({@link com.houseofel.weapons.fx.GhostBell}) tolls over it: every mob on his chain is locked in place for a few seconds,
 * and every hostile mob within 100 blocks is drawn to the ANCHOR, 50% faster, forgetting whoever it was after
 * ({@link HadalTaunt}). While it tolls, he and everyone round the bell take less damage, and mob projectiles there stop dead.
 * Sneak + F is Kraken's Maw (handed off).
 */
public final class HadalShield implements Listener {
    public record Settings(double radius, double reduction, double bellRange, long tauntMs,
                           long bellCooldownMs, long lockMs, double hurry, int maxCalled) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getDouble("breakwater.radius", 14),
                    c.getDouble("breakwater.damage-reduction", 0.3),
                    c.getDouble("ships-bell.range", 100), Math.round(c.getDouble("ships-bell.taunt-seconds", 16) * 1000),
                    c.getLong("ships-bell.cooldown-ms", 30000),
                    Math.round(c.getDouble("ships-bell.lock-seconds", 5) * 1000),
                    c.getDouble("ships-bell.speed-bonus", 0.5), c.getInt("ships-bell.max-mobs", 80));
        }
    }

    private final Settings s;
    private final HadalKnell hadal;
    private final BubbleFx fx;
    private final PlatformService platforms;
    private final double viewRange;
    private final Map<UUID, Long> bellCd = new HashMap<>();

    /** A tolling bell. */
    private static final class Ring {
        final UUID owner;
        final Location at;
        final long until;
        int age;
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

    public HadalShield(Plugin plugin, Settings settings, HadalKnell hadal, BubbleFx fx, PlatformService platforms, double viewRange) {
        this.s = settings;
        this.hadal = hadal;
        this.fx = fx;
        this.platforms = platforms;
        this.viewRange = viewRange;
        this.taunt = new HadalTaunt(settings.hurry(), 5, settings.maxCalled());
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
        bell(p, a);
    }

    /** Into the ground at his feet, from his hand. */
    private void plant(Player p, HadalKnell.Anchor a) {
        Location feet = p.getLocation();
        a.world = p.getWorld();
        a.pos = feet.toVector().add(new Vector(0, 0.3, 0));
        a.state = HadalKnell.State.STUCK;
        a.face = new Vector(0, -1, 0);
        a.vel = new Vector();
        a.planted = beside(p, a);
        hadal.unline(a);
        hadal.thump.accept(feet, 0.8);
        p.getWorld().playSound(feet, "block.anvil.land", 1f, 0.5f);
    }

    /** It is seen on his right, where his clip rams it in, if there is ground and room for it. */
    private static HadalKnell.Planted beside(Player p, HadalKnell.Anchor a) {
        HadalKnell.Planted at = new HadalKnell.Planted(p.getLocation().toVector(), p.getBodyYaw(), a.pos.clone())
                .at(HadalMoves.get("bell_vigil"), 0);
        Vector c = com.houseofel.weapons.fx.AnchorFx.middle(at.pos, at.face);
        var g = a.world.rayTraceBlocks(c.toLocation(a.world).add(0, 0.6, 0), new Vector(0, -1, 0), 2.4, org.bukkit.FluidCollisionMode.NEVER, true);
        return g != null && Math.abs(g.getHitPosition().getY() - p.getLocation().getY()) < 0.6
                && c.clone().add(new Vector(0, 0.6, 0)).toLocation(a.world).getBlock().isPassable() ? at : null;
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
        boolean home = a.state == HadalKnell.State.HAND;
        if (home) plant(p, a);
        Location at = a.pos.toLocation(a.world);
        int n = ring(p, at, now);
        int held = hadal.lockAll(a, now, s.lockMs());
        p.sendActionBar(net.kyori.adventure.text.Component.text(held == 0 ? "Ship's Bell: nothing on the chain" : "Ship's Bell: "
                + held + " locked in place", net.kyori.adventure.text.format.TextColor.color(0x4696DC)));
        ThreatService.record(p, com.houseofel.weapons.engine.SkillTag.TANK, "Ship's Bell");
        if (home) hadal.clips.play(p, "bell_plant", p.getBodyYaw());
        else hadal.clips.play(p, "bell_call", HadalMoves.yaw(a.pos.clone().subtract(p.getLocation().toVector())));
        at.getWorld().playSound(at, "ambient.underwater.enter", 2f, 0.5f);
        fx.chunks(at.getWorld(), at.toVector(), "abyss", 14, 0.8, 5, 0.1, 0.35, -3);
        hadal.feedPressure(p.getUniqueId(), 5);
        Bukkit.getLogger().info("[hadal] " + p.getName() + " rings the Ship's Bell: " + held + " chained mobs locked, " + n + " drawn to the anchor");
    }

    /** Rings the bell at {@code at} for {@code kyle}. @return how many mobs come. */
    int ring(Player kyle, Location at, long now) {
        rings.add(new Ring(kyle.getUniqueId(), at.clone(), now + s.tauntMs(), hadal.fx().bell(at)));
        return taunt.call(at, s.bellRange(), now + s.tauntMs());
    }

    /** Where the protection holds now: round a tolling bell and round whoever rang it. */
    private List<Zone> zones(long now) {
        List<Zone> out = new ArrayList<>();
        for (Ring r : rings) {
            if (now > r.until) continue;
            out.add(new Zone(r.owner, r.at));
            Player p = hadal.player(r.owner);
            if (p != null) out.add(new Zone(r.owner, p.getLocation()));
        }
        return out;
    }

    private void tick() {
        long now = System.currentTimeMillis();
        double r = s.radius();
        for (Zone z : zones(now)) {   // incoming mob projectiles stop dead
            for (Entity e : z.at().getWorld().getNearbyEntities(z.at(), r, r, r)) {
                if (e instanceof Projectile pr && !(pr.getShooter() instanceof Player) && e.getLocation().distanceSquared(z.at()) <= r * r) {
                    fx.chunks(e.getWorld(), e.getLocation().toVector(), "abyss", 5, 0.2, 1.5, 0.08, 0.25, -6);
                    e.remove();
                }
            }
        }
        for (Ring x : rings) vigil(x);
        rings.removeIf(x -> !x.bell.tick() && now > x.until);
        taunt.tick(now);
    }

    /** He stands by the bell he planted, his hand on it, as long as it tolls; he may walk off and come back. */
    private void vigil(Ring r) {
        Player p = hadal.player(r.owner);
        HadalKnell.Anchor a = hadal.anchors.get(r.owner);
        int t = r.age++;
        if (p == null || a == null || p.getWorld() != a.world) return;
        if (a.planted == null || a.state != HadalKnell.State.STUCK) {     // he has it back, or threw it from there: nothing to stand by
            if ("bell_vigil".equals(hadal.clips.current(p))) hadal.clips.off(p);
            return;
        }
        int over = com.houseofel.weapons.fx.GhostBell.TICKS;
        if (t == over && "bell_vigil".equals(hadal.clips.current(p))) hadal.clips.play(p, "bell_end", a.planted.yaw);
        boolean there = p.getLocation().toVector().distanceSquared(a.planted.feet) < 0.36;
        if (!there && "bell_vigil".equals(hadal.clips.current(p))) hadal.clips.off(p);
        if (there && t >= 40 && t < over - 20 && t % 40 == 0 && !a.pulling && !a.swinging && hadal.clips.still(p) >= 8) {
            hadal.clips.rest(p, "bell_vigil", a.planted.yaw);
        }
    }

    void clear() {
        rings.forEach(r -> r.bell.remove());
        rings.clear();
        taunt.clear();
    }

    /** Near the tolling bell players take less damage (and it fills Kyle's Pressure meter). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p) || rings.isEmpty()) return;
        for (Zone z : zones(System.currentTimeMillis())) {
            if (z.at().getWorld() != p.getWorld() || p.getLocation().distanceSquared(z.at()) > s.radius() * s.radius()) continue;
            double cut = event.getDamage() * s.reduction();
            event.setDamage(event.getDamage() - cut);
            hadal.feedPressure(z.owner(), cut * 2);
            return;
        }
    }

    /** A mob on its way to the bell wants nothing else. */
    @EventHandler(ignoreCancelled = true)
    public void onTarget(org.bukkit.event.entity.EntityTargetEvent event) {
        if (event.getTarget() != null && taunt.called(event.getEntity().getUniqueId())) event.setCancelled(true);
    }
}
