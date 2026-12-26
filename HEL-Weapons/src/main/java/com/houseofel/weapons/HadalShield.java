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
 * <p>A friend who carries the anchor while it tolls has them all on them (Bell Brawl, Kyle 2026-12-24): the called mobs, the bell and
 * the protection go where the friend goes, see {@link #follow}.
 */
public final class HadalShield implements Listener {
    public record Settings(double radius, double reduction, double bellRange, long tauntMs,
                           long bellCooldownMs, long lockMs, double hurry, int maxCalled, double leastHit, int hitTicks) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getDouble("breakwater.radius", 14),
                    c.getDouble("breakwater.damage-reduction", 0.3),
                    c.getDouble("ships-bell.range", 100), Math.round(c.getDouble("ships-bell.taunt-seconds", 16) * 1000),
                    c.getLong("ships-bell.cooldown-ms", 30000),
                    Math.round(c.getDouble("ships-bell.lock-seconds", 5) * 1000),
                    c.getDouble("ships-bell.speed-bonus", 0.5), c.getInt("ships-bell.max-mobs", 80),
                    c.getDouble("ships-bell.min-hit-damage", 3), (int) Math.round(c.getDouble("ships-bell.hit-seconds", 1) * 20));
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
        /** Where it hangs and protects. */
        Location at;
        final long until;
        final HadalTaunt.Goal goal;
        /** A friend has carried the anchor since it rang: from then on everything goes with the anchor. */
        boolean roams;
        int age;
        final com.houseofel.weapons.fx.GhostBell bell;

        Ring(UUID owner, Location at, long until, com.houseofel.weapons.fx.GhostBell bell) {
            this.owner = owner;
            this.at = at;
            this.until = until;
            this.goal = new HadalTaunt.Goal(at, until);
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
        this.taunt = new HadalTaunt(settings.hurry(), 5, settings.maxCalled(), settings.leastHit(), settings.hitTicks());
        this.taunt.pinned = hadal::pinned;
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
        Ring r = new Ring(kyle.getUniqueId(), at.clone(), now + s.tauntMs(), hadal.fx().bell(at));
        rings.add(r);
        follow(r, now);
        return taunt.call(r.goal, s.bellRange());
    }

    /** Whether {@code kyle}'s bell tolls now. */
    boolean tolls(UUID kyle) {
        return ring(kyle, System.currentTimeMillis()) != null;
    }

    private Ring ring(UUID kyle, long now) {
        for (int i = rings.size() - 1; i >= 0; i--) if (rings.get(i).owner.equals(kyle) && now <= rings.get(i).until) return rings.get(i);
        return null;
    }

    /**
     * Bell Brawl: who the called mobs are after, and where the bell hangs. In a friend's arms: the friend. Thrown on or
     * dropped: the anchor again (the bell and its protection come after it once it has come to rest). On its way back to
     * Kyle, swung by him or in his hand: all stays where it was last. Until a friend has had it, nothing moves at all.
     */
    private void follow(Ring r, long now) {
        HadalKnell.Anchor a = hadal.anchors.get(r.owner);
        r.goal.holder = null;
        if (a == null || now > r.until || a.world != r.at.getWorld()) return;
        if (a.state == HadalKnell.State.CARRIED) {
            Player p = a.carrier == null ? null : hadal.player(a.carrier);
            if (p == null || p.getWorld() != a.world || p.isDead()) return;
            r.roams = true;
            r.goal.at = p.getLocation();
            if (HadalTaunt.mayBeHit(p)) r.goal.holder = p;
        } else if (r.roams && a.state != HadalKnell.State.HAND && !a.returning && !a.pulling && !a.swinging && !a.tow) {
            r.goal.at = a.pos.toLocation(a.world);
            if (a.state == HadalKnell.State.FLYING) return;
        } else return;
        r.at = r.goal.at.clone();
        r.bell.moveTo(r.at);
    }

    /** ducky's Chop comes down while the bell tolls over him: one last toll and one great ring of water from there. Only for show. */
    boolean chopLanded(Player p, Location impact) {
        long now = System.currentTimeMillis();
        for (Ring r : rings) {
            HadalKnell.Anchor a = hadal.anchors.get(r.owner);
            if (now > r.until || a == null || a.state != HadalKnell.State.CARRIED || !p.getUniqueId().equals(a.carrier)) continue;
            r.bell.crash(impact);
            return true;
        }
        return false;
    }

    /** For the checks: {hits, damage} on whoever carried the anchor under {@code kyle}'s bell. */
    double[] brawl(UUID kyle) {
        for (int i = rings.size() - 1; i >= 0; i--) if (rings.get(i).owner.equals(kyle)) return new double[]{rings.get(i).goal.hits, rings.get(i).goal.dealt};
        return new double[2];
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
        for (Ring x : rings) follow(x, now);
        for (Zone z : zones(now)) {   // incoming mob projectiles stop dead
            for (Entity e : z.at().getWorld().getNearbyEntities(z.at(), r, r, r)) {
                if (e instanceof Projectile pr && !(pr.getShooter() instanceof Player) && e.getLocation().distanceSquared(z.at()) <= r * r) {
                    fx.chunks(e.getWorld(), e.getLocation().toVector(), "abyss", 5, 0.2, 1.5, 0.08, 0.25, -6);
                    e.remove();
                }
            }
        }
        for (Ring x : rings) vigil(x);
        rings.removeIf(x -> {
            if (x.bell.tick() || now <= x.until) return false;
            if (x.goal.hits > 0) Bukkit.getLogger().info("[hadal] the bell is over: " + x.goal.hits + " hits on whoever held the anchor, " + Math.round(x.goal.dealt * 10) / 10.0 + " damage after protection");
            return true;
        });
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

    /**
     * Whoever has the anchor in the arms is heavy: a crowd's hits would shove them forty blocks across the land while the bell
     * tolls (2026-12-26). In the Chop they stand like a rock.
     */
    @EventHandler(ignoreCancelled = true)
    public void onShove(io.papermc.paper.event.entity.EntityKnockbackEvent event) {
        if (taunt.hitting == null || !event.getEntity().equals(taunt.hitting)) return;
        if (hadal.chopping.test(taunt.hitting)) event.setCancelled(true);
        else event.setKnockback(event.getKnockback().multiply(0.25));
    }

    /** ... and no creeper blows up on its way there or while it brawls, flint and steel or not. */
    @EventHandler(ignoreCancelled = true)
    public void onIgnite(com.destroystokyo.paper.event.entity.CreeperIgniteEvent event) {
        if (event.isIgnited() && taunt.called(event.getEntity().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPrime(org.bukkit.event.entity.ExplosionPrimeEvent event) {
        if (event.getEntity() instanceof org.bukkit.entity.Creeper c && taunt.called(c.getUniqueId())) {
            event.setCancelled(true);
            c.setIgnited(false);
            HadalTaunt.calm(c);
        }
    }
}
