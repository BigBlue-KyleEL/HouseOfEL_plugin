package com.houseofel.weapons;

import com.houseofel.weapons.engine.DoubleTap;
import com.houseofel.weapons.engine.PlayerWeaponState;
import com.houseofel.weapons.engine.SkillDefinition;
import com.houseofel.weapons.engine.SkillTag;
import com.houseofel.weapons.engine.VeilStepRules;
import com.houseofel.weapons.engine.WeaponSettings;
import com.houseofel.weapons.fx.BedrockFx;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/**
 * Veil Step, miriyoku's dash (Kyle 2026-11-06 starting values, all in config {@code veil-step}):
 * <ul>
 *   <li>Input: double tap of a movement arrow / key with the scythe in hand (Kyle 2026-12-19; it had its own button
 *       before). The dash goes the way of that arrow, relative to where she looks. Horizontal. Bedrock + Java.</li>
 *   <li>She keeps running out of the dash while the arrow stays held (forward: sprinting).</li>
 *   <li>7 blocks (Eclipse 10) over 4 ticks: she is moved a slice each tick, stopping early at a wall and stepping up
 *       slabs / stairs. In the air she keeps her height during the dash. A little speed is kept at the end.</li>
 *   <li>0.5 s invulnerable from the moment she dashes; 5 s cooldown; one dash in mid-air until she lands.</li>
 *   <li>Eclipse Form: every enemy she dashes through takes damage once per dash (same target filter as Reaping Arc).</li>
 *   <li>Cooling down: its icon top right, like a potion effect ({@link CooldownIcon}), gone with a soft chime when it is
 *       ready.</li>
 * </ul>
 * Effects (V2, 2026-12-24): her clip for each direction, shadow copies of her and a cut along the way ({@link #look}), with
 * void bolts between them. Bedrock pack particles {@code hel_weapons:veil_burst[_e]} at both ends and {@code veil_trail[_e]} along the
 * path, crisp crimson pixels (Weapon Effects Style Guide); Java viewers get crimson dust. Sound for everyone nearby.
 */
public final class VeilStep implements Listener {
    public static final SkillDefinition DEFINITION = new SkillDefinition("veil_step", "Veil Step", Set.of(SkillTag.UTILITY));
    private static final String COOLDOWN = DEFINITION.id();
    private static final double SUBSTEP = 0.25;
    private static final double STEP_UP = 0.6;

    private final Plugin plugin;
    private final WeaponSettings settings;
    private final WeaponItems items;
    private final PlatformService platforms;
    private final Sweep sweep;
    private final ReapingArc reapingArc;
    private final Function<Player, PlayerWeaponState> states;
    private final String weaponId;
    /** Round 2 (Kyle 2026-12-13): the dash leaves 3D void streaks in the standard style. */
    private final com.houseofel.weapons.fx.VoidFx voidFx;
    private final com.houseofel.weapons.fx.ScytheFx fx;
    private final ThirdPerson body;

    private final Map<UUID, DoubleTap> taps = new HashMap<>();
    private final Set<UUID> airDashUsed = new HashSet<>();
    private final Map<UUID, Long> invulnerableUntil = new HashMap<>();
    private final Map<UUID, Dash> dashing = new HashMap<>();
    /** Whose cooldown runs: they get the ready chime. */
    private final Set<UUID> waiting = new HashSet<>();
    private java.util.function.Consumer<Player> onDash = p -> { };
    private long ticks, dashes;

    private static final class Dash {
        final double dx, dz, perTick;
        final boolean eclipse;
        final Set<UUID> hit = new HashSet<>();
        int ticksLeft;
        boolean blocked;
        double travelled;
        int hits;
        Location trailFrom;
        /** Where this dash's bolts went, so new ones keep their distance (round 3 spacing rule). */
        final java.util.List<Vector> bolts = new java.util.ArrayList<>();

        Dash(double dx, double dz, double perTick, int ticks, boolean eclipse, Location start) {
            this.dx = dx;
            this.dz = dz;
            this.perTick = perTick;
            this.ticksLeft = ticks;
            this.eclipse = eclipse;
            this.trailFrom = start;
        }
    }

    public VeilStep(Plugin plugin, WeaponSettings settings, WeaponItems items, PlatformService platforms, Sweep sweep,
                    ReapingArc reapingArc, Function<Player, PlayerWeaponState> states, String weaponId,
                    com.houseofel.weapons.fx.ScytheFx fx, ThirdPerson body) {
        this.plugin = plugin;
        this.settings = settings;
        this.items = items;
        this.platforms = platforms;
        this.sweep = sweep;
        this.reapingArc = reapingArc;
        this.states = states;
        this.weaponId = weaponId;
        this.fx = fx;
        this.body = body;
        this.voidFx = new com.houseofel.weapons.fx.VoidFx(plugin, platforms, settings.viewRange);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    private Optional<WeaponItems.Held> scythe(Player p) {
        return items.held(p).filter(h -> h.weapon().id().equals(weaponId));
    }

    private CooldownIcon icons;

    void icons(CooldownIcon icons) {
        this.icons = icons;
    }

    /** Called just before she dashes. */
    void onDash(java.util.function.Consumer<Player> handler) {
        onDash = handler;
    }

    @EventHandler
    public void onInput(org.bukkit.event.player.PlayerInputEvent event) {
        Player p = event.getPlayer();
        var in = event.getInput();
        int key = taps.computeIfAbsent(p.getUniqueId(), k -> new DoubleTap()).update(
                DoubleTap.keys(in.isForward(), in.isBackward(), in.isLeft(), in.isRight()), System.currentTimeMillis(),
                settings.veilStepDoubleTapMs);
        if (key != 0 && settings.veilStepEnabled && !p.isInsideVehicle() && !p.isFlying() && !p.isGliding() && !p.isDead()) press(p, key);
    }

    /** {@code key} ({@link DoubleTap}) was double-tapped. */
    void press(Player p, int key) {
        var held = scythe(p);
        if (held.isEmpty() || body.busy(p)) return;
        long now = System.currentTimeMillis();
        UUID id = p.getUniqueId();
        PlayerWeaponState st = states.apply(p);
        long left = st.cooldowns.remainingMs(COOLDOWN, now);
        if (left > 0 || dashing.containsKey(id)) {
            return;   // silent: a double tap is also how she starts to sprint
        }
        boolean onGround = p.isOnGround();
        if (!VeilStepRules.allowed(onGround, airDashUsed.contains(id))) {
            deny(p, "air dash already used (lands to reset)");
            return;
        }
        boolean eclipse = held.get().isForm("eclipse");
        if (!onGround) airDashUsed.add(id);
        st.cooldowns.start(COOLDOWN, now, settings.veilStepCooldownMs);
        ThreatService.record(p, com.houseofel.weapons.engine.SkillTag.UTILITY, "Veil Step");
        invulnerableUntil.put(id, now + settings.veilStepInvulnerableMs);
        waiting.add(id);
        if (icons != null) icons.show(p, CooldownIcon.Skill.VEIL_STEP, settings.veilStepCooldownMs);
        dash(p, key, eclipse);
    }

    /** The dash itself, no cooldown asked (also /hel weapon scythe-show). */
    void dash(Player p, int key, boolean eclipse) {
        UUID id = p.getUniqueId();
        boolean onGround = p.isOnGround();
        onDash.accept(p);
        VeilStepRules.Direction dir = VeilStepRules.direction(key, p.getLocation().getYaw());
        double distance = eclipse ? settings.veilStepEclipseDistance : settings.veilStepDistance;
        Location start = p.getLocation();
        Dash dash = new Dash(dir.x(), dir.z(), VeilStepRules.perTick(distance, settings.veilStepDashTicks),
                settings.veilStepDashTicks, eclipse, start.clone());
        dashing.put(id, dash);
        dashes++;
        burst(start, eclipse);
        World w = p.getWorld();
        w.playSound(start, "entity.illusioner.mirror_move", 0.9f, eclipse ? 0.8f : 1.3f);
        w.playSound(start, "entity.breeze.wind_burst", 0.35f, 1.6f);
        plugin.getLogger().info("[veil_step] " + p.getName() + " dash #" + dashes + (eclipse ? " Eclipse" : "")
                + ": key " + key + ", " + distance + " b over " + settings.veilStepDashTicks + " ticks"
                + (onGround ? "" : ", in the air"));
        look(p, key, dir, distance, eclipse);
        if (settings.veilStepShakeIntensity > 0 && platforms.isBedrock(p)) {
            BedrockFx.shake(p, settings.veilStepShakeIntensity, settings.veilStepShakeSeconds, false);
        }
        step(p, dash);   // first slice right away, so the press feels instant
    }

    /** V2: her clip, the cut along her way (as long as she really gets) and the shadow copies she leaves behind. */
    private void look(Player p, int key, VeilStepRules.Direction dir, double distance, boolean eclipse) {
        var skill = switch (key) {
            case DoubleTap.BACK -> com.houseofel.weapons.engine.ScytheSkill.VEIL_BACK;
            case DoubleTap.LEFT -> com.houseofel.weapons.engine.ScytheSkill.VEIL_LEFT;
            case DoubleTap.RIGHT -> com.houseofel.weapons.engine.ScytheSkill.VEIL_RIGHT;
            default -> com.houseofel.weapons.engine.ScytheSkill.VEIL;
        };
        body.skill(p, skill);
        String name = skill.clip(false).substring(3), form = eclipse ? "_e" : "_n";
        double body = com.houseofel.weapons.fx.ScytheFx.BODY;
        int px = (int) Math.round(way(p.getWorld(), p.getBoundingBox(), dir.x(), dir.z(), distance) * 16 / body);
        fx.draw("line_" + name + form, p.getLocation(), body, px, com.houseofel.weapons.fx.ScytheFx.ALL, 11, p);
        for (int t : eclipse ? new int[]{1, 2, 4} : new int[]{1, 3}) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline() && !p.isDead()) {
                    fx.draw("ghost_" + name + (t < 2 ? "_0" : "_1") + form, p.getLocation(), body, 0,
                            com.houseofel.weapons.fx.ScytheFx.ALL, 10, p);
                }
            }, t);
        }
    }

    /** How far a dash gets before a wall (blocks): the same steps {@link #step} takes, without moving her. */
    static double way(World w, BoundingBox box, double dx, double dz, double distance) {
        double gone = 0, oy = 0;
        while (distance - gone > 1e-6) {
            double len = Math.min(SUBSTEP, distance - gone);
            BoundingBox next = box.clone().shift(dx * (gone + len), oy, dz * (gone + len));
            if (w.hasCollisionsIn(next)) {
                if (w.hasCollisionsIn(next.clone().shift(0, STEP_UP, 0))) break;
                oy += STEP_UP;
            }
            gone += len;
        }
        return gone;
    }

    private void deny(Player p, String why) {
        plugin.getLogger().info("[veil_step] " + p.getName() + " press ignored: " + why);
        if (settings.veilStepDenySound) p.playSound(p.getLocation(), "block.note_block.hat", 0.4f, 0.6f);
    }

    private void tick() {
        ticks++;
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            Dash dash = dashing.get(id);
            if (dash != null) step(p, dash);
            if (p.isOnGround() && !dashing.containsKey(id)) airDashUsed.remove(id);
            if (waiting.contains(id) && states.apply(p).cooldowns.remainingMs(COOLDOWN, now) <= 0) {
                waiting.remove(id);
                if (scythe(p).isPresent()) p.playSound(p.getLocation(), "block.amethyst_block.chime", 0.5f, 1.6f);
            }
        }
        invulnerableUntil.values().removeIf(until -> until < now);
    }

    /** One tick of the dash: moves her a slice along the path (collision-checked), hits enemies in Eclipse. */
    private void step(Player p, Dash dash) {
        UUID id = p.getUniqueId();
        if (!p.isOnline() || p.isDead() || dash.ticksLeft <= 0) {
            dashing.remove(id);
            return;
        }
        Location loc = p.getLocation();
        World w = loc.getWorld();
        BoundingBox box = p.getBoundingBox();
        double ox = 0, oy = 0, oz = 0;
        double remaining = dash.perTick;
        while (remaining > 1e-6 && !dash.blocked) {
            double len = Math.min(SUBSTEP, remaining);
            double sx = dash.dx * len, sz = dash.dz * len;
            BoundingBox next = box.clone().shift(ox + sx, oy, oz + sz);
            if (w.hasCollisionsIn(next)) {
                BoundingBox up = next.clone().shift(0, STEP_UP, 0);
                if (w.hasCollisionsIn(up)) {
                    dash.blocked = true;
                    break;
                }
                oy += STEP_UP;
            }
            ox += sx;
            oz += sz;
            remaining -= len;
            dash.travelled += len;
            if (dash.eclipse) hitAlong(p, dash, box.clone().shift(ox, oy, oz));
        }
        dash.ticksLeft--;
        boolean last = dash.ticksLeft <= 0 || dash.blocked;
        if (ox != 0 || oy != 0 || oz != 0) {
            // loc carries where she is looking right now, so the camera keeps its direction. (The first build passed
            // yaw/pitch 0 with the "relative rotation" flags; Paper deprecated those for removal and ignores them now,
            // so every dash turned her to face south - Kyle 2026-11-09.)
            Location to = loc.clone().add(ox, oy, oz);
            p.teleport(to);
            trail(dash.trailFrom, to, dash.eclipse, dash.bolts);
            dash.trailFrom = to.clone();
            streaks(p, dash);
        }
        p.setFallDistance(0);
        if (last) {
            dashing.remove(id);
            Location end = p.getLocation();
            burst(end, dash.eclipse);
            p.setVelocity(new Vector(dash.dx * settings.veilStepEndCarry, p.isOnGround() ? 0 : -0.05,
                    dash.dz * settings.veilStepEndCarry));
            DoubleTap keys = taps.get(id);
            if (keys != null && (keys.held() & DoubleTap.FORWARD) != 0) p.setSprinting(true);   // she runs on out of it
            plugin.getLogger().info("[veil_step] " + p.getName() + " dash done: " + String.format("%.1f", dash.travelled)
                    + " b" + (dash.blocked ? " (stopped at a wall)" : "")
                    + (dash.eclipse ? ", " + dash.hits + " enemy hit(s)" : ""));
        } else {
            p.setVelocity(new Vector());
        }
    }

    /** Eclipse: every hittable enemy touching her body (plus the hit radius) takes the dash damage, once per dash. */
    private void hitAlong(Player p, Dash dash, BoundingBox body) {
        double r = settings.veilStepEclipseHitRadius;
        for (Entity e : p.getWorld().getNearbyEntities(body.clone().expand(r))) {
            if (e == p || !sweep.hittable(e) || !dash.hit.add(e.getUniqueId())) continue;
            LivingEntity target = (LivingEntity) e;
            if (sweep.damage(target, p, settings.veilStepEclipseDamage)) {
                dash.hits++;
                reapingArc.spark(target, true);
            }
        }
    }

    // ---- effects ----

    private void burst(Location at, boolean eclipse) {
        Location c = at.clone().add(0, 1.0, 0);
        BedrockFx.particle(c, eclipse ? "hel_weapons:veil_burst_e" : "hel_weapons:veil_burst", settings.viewRange);
        javaDust(c, eclipse, 14, 0.35);
    }

    /** Bolts per tick of the dash, how far apart any two must be (blocks), and tries to find such a spot. */
    private static final int BOLTS_PER_TICK = 1, BOLT_TRIES = 10;
    private static final double BOLT_SPACING = 0.7;

    private void trail(Location from, Location to, boolean eclipse, java.util.List<Vector> placed) {
        Vector d = to.toVector().subtract(from.toVector());
        double len = d.length();
        if (len < 1e-6) return;
        // round 3 (Kyle 2026-12-13: "like random thunders ... random [spots] ... enough spacing so they won't be
        // generated on top of each other"): zigzag bolts at random spots around her body along this tick's stretch,
        // a random shape each, never within BOLT_SPACING of another bolt of the same dash
        java.util.concurrent.ThreadLocalRandom rnd = java.util.concurrent.ThreadLocalRandom.current();
        Vector dir = d.clone().multiply(1 / len), side = new Vector(-dir.getZ(), 0, dir.getX());
        float yaw = com.houseofel.weapons.fx.VoidFx.yaw(d);
        for (int n = 0; n < BOLTS_PER_TICK; n++) {
            for (int tries = 0; tries < BOLT_TRIES; tries++) {
                Vector at = from.toVector().add(d.clone().multiply(rnd.nextDouble()))
                        .add(side.clone().multiply(rnd.nextDouble(-0.85, 0.85))).add(new Vector(0, rnd.nextDouble(0.25, 1.85), 0));
                boolean free = true;
                for (Vector o : placed) {
                    if (o.distanceSquared(at) < BOLT_SPACING * BOLT_SPACING) {
                        free = false;
                        break;
                    }
                }
                if (!free) continue;
                placed.add(at);
                voidFx.bolt(from.getWorld(), at, yaw + (float) rnd.nextDouble(-12, 12), eclipse,
                        rnd.nextInt(com.houseofel.weapons.fx.VoidFx.BOLT_VARIANTS), (float) rnd.nextDouble(0, 360));
                break;
            }
        }
    }

    /**
     * First person: a ring of pixels ahead of her eye, around the edges of her view (never the middle), at two
     * distances. She moves ~1.75 blocks a tick, so she passes them at once and they rush by. Only she sees them.
     */
    private void streaks(Player p, Dash dash) {
        if (!settings.veilStepFirstPersonStreaks || !platforms.isBedrock(p)) return;
        Location eye = p.getEyeLocation();
        double rx = -dash.dz, rz = dash.dx;   // her right-hand side, perpendicular to the dash
        String id = dash.eclipse ? "hel_weapons:veil_streak_e" : "hel_weapons:veil_streak";
        for (double ahead : STREAK_AHEAD) {
            for (int k = 0; k < STREAK_POINTS; k++) {
                double a = Math.toRadians(k * 360.0 / STREAK_POINTS + (ahead > 2 ? 30 : 0));
                double side = Math.cos(a) * STREAK_RADIUS, up = Math.sin(a) * STREAK_RADIUS * 0.75;
                Location at = eye.clone().add(dash.dx * ahead + rx * side, up, dash.dz * ahead + rz * side);
                BedrockFx.particleFor(p, at, id, settings.viewRange);
            }
        }
    }

    private static final double[] STREAK_AHEAD = {1.3, 2.6};
    private static final int STREAK_POINTS = 6;
    private static final double STREAK_RADIUS = 0.9;

    /** Java viewers only (Bedrock viewers get the pack particles, so no doubles through Geyser). */
    private void javaDust(Location at, boolean eclipse, int count, double spread) {
        Particle.DustOptions dust = new Particle.DustOptions(eclipse ? Color.fromRGB(0x5A0F3C) : Color.fromRGB(0xC8102E), 1.2f);
        double range2 = settings.viewRange * settings.viewRange;
        for (Player viewer : at.getWorld().getPlayers()) {
            if (platforms.isBedrock(viewer) || viewer.getLocation().distanceSquared(at) > range2) continue;
            viewer.spawnParticle(Particle.DUST, at, count, spread, spread * 1.5, spread, 0, dust);
        }
    }

    // ---- invulnerability ----

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        Long until = invulnerableUntil.get(p.getUniqueId());
        if (until == null || until < System.currentTimeMillis()) return;
        if (settings.veilStepExcludedCauses.contains(event.getCause().name())) return;
        event.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        taps.remove(id);
        airDashUsed.remove(id);
        invulnerableUntil.remove(id);
        dashing.remove(id);
        waiting.remove(id);
    }

    /** Clears every per-player trace (plugin disable). */
    public void clear() {
        taps.clear();
        airDashUsed.clear();
        invulnerableUntil.clear();
        dashing.clear();
        waiting.clear();
    }
}
