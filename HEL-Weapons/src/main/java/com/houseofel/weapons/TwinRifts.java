package com.houseofel.weapons;

import com.houseofel.weapons.fx.BedrockFx;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * miriyoku's <b>Twin Rifts</b> (kit 2026-10-11: paired portals, long cooldown; built by Claude Duet 2026-12-11, every
 * rule below is a "Decision Duet made", all config):
 * <ul>
 *   <li><b>Input:</b> sneak + long-press in the air (Bedrock; Java: sneak + right click). Unused until now (sneak + tap
 *       stays the Pact menu), so no new skill button or reserved slot.</li>
 *   <li>Press 1 opens rift A where she is aiming (the face of the first block within 24, else 24 blocks out); press 2
 *       within 30 s opens rift B. Then they are linked for 20 s: a player, tamed pet, passive animal or dropped item that
 *       touches one comes out of the other (2 s before the same one can go again). Hostiles can't pass.</li>
 *   <li>Same world only; B at most 160 blocks from A. Long cooldown: 60 s after the pair closes (8 s if A closes unlinked).</li>
 *   <li>Teleports go through PlayerTeleportEvent (cause PLUGIN), so protection plugins can refuse one.</li>
 * </ul>
 * Look (Style Guide: crisp void/crimson pixels, may stay on screen): a round rift ring of pixels swirling inward, facing
 * the way she was looking, with near-black pixels drifting in its middle; Eclipse = violet void. Bedrock: pack particles
 * hel_weapons:rift_ring[_e] / rift_core; Java: crisp dust in the same colours. Opening / passing / closing: the Veil Step
 * burst.
 */
public final class TwinRifts implements Listener {
    public record Settings(boolean enabled, double aimRange, long linkWindowMs, long openMs, long cooldownMs,
                           long unlinkedCooldownMs, double maxLinkDistance, double radius, long reentryMs) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true), c.getDouble("aim-range", 24),
                    Math.round(c.getDouble("link-window-seconds", 30) * 1000), Math.round(c.getDouble("open-seconds", 20) * 1000),
                    c.getLong("cooldown-ms", 60000), c.getLong("unlinked-cooldown-ms", 8000),
                    c.getDouble("max-link-distance", 160), c.getDouble("radius", 1.1), c.getLong("reentry-ms", 2000));
        }
    }

    final class Rift {
        final Location at;
        final Vector facing;
        final boolean eclipse;
        /** Round 2 (Kyle 2026-12-13): a messy diamond tear in space and time (3D pack art). */
        com.houseofel.weapons.fx.VoidFx.Tear tear;
        Rift(Location at, Vector facing, boolean eclipse) {
            this.at = at;
            this.facing = facing;
            this.eclipse = eclipse;
        }
    }

    final class Pair {
        Rift a, b;
        long openedAt, linkedAt;
    }

    private static final Color[] RING = {Color.fromRGB(220, 26, 40), Color.fromRGB(128, 6, 22), Color.fromRGB(40, 0, 8)},
            RING_E = {Color.fromRGB(140, 60, 200), Color.fromRGB(70, 8, 50), Color.fromRGB(18, 0, 18)};

    private final Plugin plugin;
    private final Settings s;
    private final WeaponItems items;
    private final PlatformService platforms;
    private final String scytheId;
    private final double viewRange;
    private final com.houseofel.weapons.fx.VoidFx voidFx;
    final Map<UUID, Pair> pairs = new HashMap<>();
    private final Map<UUID, Long> cooldownUntil = new HashMap<>(), lastPress = new HashMap<>(), passedAt = new HashMap<>();
    private long ticks, passes;

    private CooldownIcon icons;

    void icons(CooldownIcon icons) {
        this.icons = icons;
    }

    public TwinRifts(Plugin plugin, Settings settings, WeaponItems items, PlatformService platforms, String scytheId,
                     double viewRange) {
        this.plugin = plugin;
        this.s = settings;
        this.items = items;
        this.platforms = platforms;
        this.scytheId = scytheId;
        this.viewRange = viewRange;
        this.voidFx = new com.houseofel.weapons.fx.VoidFx(plugin, platforms, viewRange);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    public Settings settings() {
        return s;
    }

    /** Sneak + long-press in the air (one "use" on Bedrock; sneak + right click on Java). */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onUse(PlayerInteractEvent event) {
        if (!s.enabled() || event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.RIGHT_CLICK_AIR) return;
        Player p = event.getPlayer();
        if (!p.isSneaking()) return;
        var held = items.held(p).filter(h -> h.weapon().id().equals(scytheId));
        if (held.isEmpty()) return;
        long now = System.currentTimeMillis();
        Long last = lastPress.put(p.getUniqueId(), now);
        if (last != null && now - last < 600) return;   // one long-press = one press
        press(p, held.get().isForm("eclipse"), now);
    }

    void press(Player p, boolean eclipse, long now) {
        Pair pair = pairs.get(p.getUniqueId());
        if (pair == null) {
            Long cd = cooldownUntil.get(p.getUniqueId());
            if (cd != null && now < cd) {
                p.sendActionBar(net.kyori.adventure.text.Component.text("Twin Rifts: " + ((cd - now) / 1000 + 1) + " s",
                        net.kyori.adventure.text.format.TextColor.color(0x9A4CC8)));
                p.playSound(p.getLocation(), "block.note_block.hat", 0.5f, 0.6f);
                return;
            }
            pair = new Pair();
            pair.a = open(p, eclipse);
            pair.openedAt = now;
            pairs.put(p.getUniqueId(), pair);
            plugin.getLogger().info("[twin_rifts] " + p.getName() + " opens rift A at " + pair.a.at.toVector().toBlockVector());
            p.sendActionBar(net.kyori.adventure.text.Component.text("Rift open - place its twin",
                    net.kyori.adventure.text.format.TextColor.color(0x9A4CC8)));
            return;
        }
        if (pair.b != null) return;   // already linked
        Rift b = open(p, eclipse);
        if (b.at.getWorld() != pair.a.at.getWorld() || b.at.distance(pair.a.at) > s.maxLinkDistance()) {
            p.sendActionBar(net.kyori.adventure.text.Component.text("Too far from the first rift",
                    net.kyori.adventure.text.format.TextColor.color(0x9A4CC8)));
            burst(b, true);
            return;
        }
        pair.b = b;
        pair.linkedAt = now;
        cooldownUntil.put(p.getUniqueId(), now + s.openMs() + s.cooldownMs());
        if (icons != null) icons.show(p, CooldownIcon.Skill.TWIN_RIFTS, s.openMs() + s.cooldownMs());
        p.getWorld().playSound(b.at, "block.respawn_anchor.charge", 0.8f, 0.6f);
        plugin.getLogger().info("[twin_rifts] " + p.getName() + " links rift B at " + b.at.toVector().toBlockVector()
                + " (" + Math.round(pair.a.at.distance(b.at)) + " blocks)");
    }

    /** A rift where she aims: in front of the first block face within aim-range, else at aim-range. */
    private Rift open(Player p, boolean eclipse) {
        ThreatService.record(p, com.houseofel.weapons.engine.SkillTag.UTILITY, "Twin Rifts");
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        RayTraceResult hit = p.getWorld().rayTraceBlocks(eye, dir, s.aimRange(), FluidCollisionMode.NEVER, true);
        Vector at = hit == null ? eye.toVector().add(dir.clone().multiply(s.aimRange()))
                : hit.getHitPosition().add(hit.getHitBlockFace() == null ? new Vector() : hit.getHitBlockFace().getDirection().multiply(0.6));
        Location l = at.toLocation(p.getWorld());
        // stand it on the ground if it is near the floor: centre ~1.1 above the block below
        Block below = l.getBlock();
        for (int i = 0; i < 2 && !below.getType().isSolid(); i++) below = below.getRelative(0, -1, 0);
        if (below.getType().isSolid() && l.getY() - (below.getY() + 1) < 1.6) l.setY(below.getY() + 1 + s.radius());
        Vector facing = dir.clone().setY(0);
        if (facing.lengthSquared() < 1e-4) facing = new Vector(0, 0, 1);
        Rift r = new Rift(l, facing.normalize().multiply(-1), eclipse);   // faces back toward her
        burst(r, false);
        p.getWorld().playSound(l, "block.end_portal_frame.fill", 0.8f, 0.7f);
        return r;
    }

    private void tick() {
        if (pairs.isEmpty()) return;
        ticks++;
        long now = System.currentTimeMillis();
        for (var it = pairs.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            Pair pair = e.getValue();
            boolean linked = pair.b != null;
            boolean over = linked ? now - pair.linkedAt > s.openMs() : now - pair.openedAt > s.linkWindowMs();
            if (over) {
                it.remove();
                burst(pair.a, true);
                if (linked) burst(pair.b, true);
                else {
                    cooldownUntil.put(e.getKey(), now + s.unlinkedCooldownMs());
                    Player owner = Bukkit.getPlayer(e.getKey());
                    if (owner != null && icons != null) icons.show(owner, CooldownIcon.Skill.TWIN_RIFTS, s.unlinkedCooldownMs());
                }
                continue;
            }
            if (ticks % 2 == 0) {
                draw(pair.a);
                if (linked) draw(pair.b);
            }
            if (linked) {
                pass(pair.a, pair.b, now);
                pass(pair.b, pair.a, now);
            }
        }
    }

    /** Everything allowed that touches {@code from} comes out of {@code to}, a little in front of it. */
    private void pass(Rift from, Rift to, long now) {
        double r = s.radius();
        for (Entity e : from.at.getWorld().getNearbyEntities(from.at, r, r, r)) {
            if (!passes(e)) continue;
            Vector c = e instanceof LivingEntity le ? le.getLocation().add(0, le.getHeight() / 2, 0).toVector() : e.getLocation().toVector();
            if (c.distanceSquared(from.at.toVector()) > r * r) continue;
            Long last = passedAt.get(e.getUniqueId());
            if (last != null && now - last < s.reentryMs()) continue;
            Location out = to.at.clone().add(to.facing.clone().multiply(1.3));
            out.setY(to.at.getY() - r + 0.05);
            out.setDirection(to.facing);
            if (e instanceof Player pl) {
                out.setPitch(pl.getLocation().getPitch());
                if (!pl.teleport(out, PlayerTeleportEvent.TeleportCause.PLUGIN)) continue;   // refused (protection)
            } else if (!e.teleport(out)) continue;
            Vector v = e.getVelocity();
            e.setVelocity(to.facing.clone().multiply(Math.max(0.15, v.length() * 0.6)));
            e.setFallDistance(0);
            passedAt.put(e.getUniqueId(), now);
            passes++;
            from.at.getWorld().playSound(from.at, "entity.enderman.teleport", 0.6f, 0.6f);
            burst(to, false);
        }
    }

    /** Players, tamed pets, passive animals, dropped items. Never hostiles, NPCs or vehicles' riders' mounts. */
    private static boolean passes(Entity e) {
        if (e.hasMetadata("NPC") || e.isInsideVehicle() || !e.getPassengers().isEmpty()) return false;
        if (e instanceof Player p) return !p.isDead();
        if (e instanceof Tameable t && t.isTamed()) return true;
        return e instanceof Animals || e instanceof Item;
    }

    // ------------------------------------------------------------------ look

    private void draw(Rift r) {
        // round 2: the tear itself (3D, both platforms); the old ring of particles is gone, the core keeps swirling
        if (r.tear == null) {
            r.tear = voidFx.tear(r.at, r.facing, r.eclipse, s.radius() / com.houseofel.weapons.fx.VoidFx.TEAR_HALF_HEIGHT * 1.15);
        } else if (ticks % 10 == 0) {
            r.tear.tick();
        }
        if (ticks % 4 == 0 && anyBedrock(r.at)) {
            BedrockFx.particleVars(r.at, "hel_weapons:rift_core", viewRange,
                    Map.of("nx", r.facing.getX(), "ny", 0.0, "nz", r.facing.getZ(), "r", s.radius()));
        }
    }

    private void burst(Rift r, boolean close) {
        if (close && r.tear != null) {
            r.tear.remove();
            r.tear = null;
        }
        BedrockFx.particle(r.at, r.eclipse ? "hel_weapons:veil_burst_e" : "hel_weapons:veil_burst", viewRange);
        Color c = (r.eclipse ? RING_E : RING)[close ? 2 : 0];
        for (Player v : r.at.getWorld().getPlayers()) {
            if (!platforms.isBedrock(v) && v.getLocation().distanceSquared(r.at) <= viewRange * viewRange) {
                v.spawnParticle(Particle.DUST, r.at, 12, 0.5, 0.7, 0.5, 0, new Particle.DustOptions(c, 1.4f), true);
            }
        }
        if (close) r.at.getWorld().playSound(r.at, "block.beacon.deactivate", 0.5f, 1.6f);
    }

    private boolean anyBedrock(Location at) {
        for (Player v : at.getWorld().getPlayers()) {
            if (platforms.isBedrock(v) && v.getLocation().distanceSquared(at) <= viewRange * viewRange) return true;
        }
        return false;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Pair pair = pairs.remove(event.getPlayer().getUniqueId());
        if (pair != null) {
            burst(pair.a, true);
            if (pair.b != null) burst(pair.b, true);
        }
        lastPress.remove(event.getPlayer().getUniqueId());
    }

    long passes() {
        return passes;
    }

    /** narashi-test style check helper: opens a linked pair at fixed spots for {@code owner}. */
    Pair openTestPair(UUID owner, Location a, Location b, Vector facing) {
        Pair pair = new Pair();
        pair.a = new Rift(a, facing.clone().normalize(), false);
        pair.b = new Rift(b, facing.clone().normalize(), false);
        pair.openedAt = pair.linkedAt = System.currentTimeMillis();
        pairs.put(owner, pair);
        return pair;
    }

    public void clear() {
        for (Pair p : pairs.values()) {
            for (Rift r : new Rift[]{p.a, p.b}) {
                if (r != null && r.tear != null) r.tear.remove();
            }
        }
        pairs.clear();
    }
}
