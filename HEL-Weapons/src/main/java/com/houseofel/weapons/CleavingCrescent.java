package com.houseofel.weapons;

import com.houseofel.weapons.engine.CrescentRules;
import com.houseofel.weapons.engine.EffectCap;
import com.houseofel.weapons.engine.PlayerWeaponState;
import com.houseofel.weapons.engine.SkillDefinition;
import com.houseofel.weapons.engine.SkillTag;
import com.houseofel.weapons.engine.WeaponSettings;
import com.houseofel.weapons.fx.BedrockFx;
import com.houseofel.weapons.fx.ClientChannel;
import com.houseofel.weapons.fx.CrescentFx;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Cleaving Crescent, miriyoku's thrown crescent (Kyle 2026-12-09 "Balanced"; every number in config
 * {@code cleaving-crescent}):
 * <ul>
 *   <li>Input: the third Bedrock skill button (reserved hotbar slot 9, {@link SkillBar}), left of Reaper's Hook's.</li>
 *   <li>Flies straight where she looks, 1.2 blocks a tick, up to 20 blocks. Stops at the first valid target (8 damage),
 *       the first solid block, or the end of its range. Villagers, pets, NPCs and other non-targets don't stop it.</li>
 *   <li>Splits: 5 shards land on a 3-block circle around the stop point over 0.3 s, each dealing 3 to every target
 *       within 1 block of where it lands. Each shard lands on the ground of its own column (up to 6 blocks down) or
 *       fades without hitting.</li>
 *   <li>Eclipse Form, Void Coil: targets within 5 blocks of the stop point are pulled to it over 0.5 s (horizontal,
 *       never thrown up, not over a cliff), then the shards fall. Bosses aren't pulled but still take damage.</li>
 *   <li>7 s cooldown from the throw. Umbra: like Reaping Arc, once per throw, counting each mob hit once.</li>
 * </ul>
 * Targets: the shared weapon filter ({@link Sweep}); damage through {@link Sweep#damage}, so region protection applies.
 * Effects (Weapon Effects Style Guide, the normal attacks' look): the flying crescent is the slash ribbon itself
 * ({@link CrescentFx}), crumbling where it stops; hits and the split throw the standard hit sparks; each landing shard
 * cuts a small slash. Bedrock also gets falling-shard streaks and Void Coil's void streaks. Effects need a slot from the
 * shared {@link EffectCap}; without one the skill still works, just without its effects.
 */
public final class CleavingCrescent implements Listener {
    public static final SkillDefinition DEFINITION =
            new SkillDefinition("cleaving_crescent", "Cleaving Crescent", Set.of(SkillTag.DAMAGE));
    private static final String COOLDOWN = DEFINITION.id();

    private final Plugin plugin;
    private final WeaponSettings settings;
    private final WeaponItems items;
    private final PlatformService platforms;
    private final Sweep sweep;
    private final ReapingArc reapingArc;
    private final ClientChannel channel;
    private final CrescentFx ribbons;
    private final Function<Player, PlayerWeaponState> states;
    private final EffectCap cap;
    private final String weaponId;
    private Consumer<Player> afterUmbraChange;
    private CooldownIcon icons;

    void icons(CooldownIcon icons) {
        this.icons = icons;
    }

    private final List<Throw> throwsActive = new ArrayList<>();
    private final Map<UUID, String> hudSent = new HashMap<>();
    private final Random rnd = new Random();
    private long ticks, thrown, capped;

    private enum Phase { FLY, COIL, SHARDS }

    private static final class ShardFall {
        final Location from, to;          // where it starts falling, where it lands (or just fades out)
        final boolean fades;              // no ground within reach: it fades without hitting
        final int startTick;              // ticks after the split
        boolean done;
        Location last;

        ShardFall(Location from, Location to, boolean fades, int startTick) {
            this.from = from;
            this.to = to;
            this.fades = fades;
            this.startTick = startTick;
            this.last = from;
        }
    }

    private final class Throw {
        final UUID player;
        final World world;
        final Vector origin, dir, right;
        final boolean eclipse, fx;
        final float yaw;                  // the ribbon faces along her aim
        CrescentFx.Ribbon ribbon;
        final CrescentRules.Hits hits = new CrescentRules.Hits();
        Phase phase = Phase.FLY;
        int flightTicks, phaseTicks;
        Vector tip;
        Location stop;
        String stopReason = "";
        final List<LivingEntity> coiled = new ArrayList<>();
        final List<ShardFall> shards = new ArrayList<>();
        int shardHits, faded;

        Throw(Player p, boolean eclipse, boolean fx) {
            this.player = p.getUniqueId();
            this.world = p.getWorld();
            Location eye = p.getEyeLocation();
            this.origin = eye.toVector();
            this.dir = eye.getDirection().normalize();
            Vector r = new Vector(-dir.getZ(), 0, dir.getX());
            this.right = r.lengthSquared() < 1e-6 ? new Vector(1, 0, 0) : r.normalize();
            this.eclipse = eclipse;
            this.fx = fx;
            this.yaw = p.getLocation().getYaw();
            this.tip = origin.clone();
        }
    }

    public CleavingCrescent(Plugin plugin, WeaponSettings settings, WeaponItems items, PlatformService platforms,
                            Sweep sweep, ReapingArc reapingArc, ClientChannel channel, Function<Player, PlayerWeaponState> states,
                            EffectCap cap, String weaponId) {
        this.plugin = plugin;
        this.settings = settings;
        this.items = items;
        this.platforms = platforms;
        this.sweep = sweep;
        this.reapingArc = reapingArc;
        this.channel = channel;
        this.ribbons = new CrescentFx(plugin, platforms, settings);
        this.states = states;
        this.cap = cap;
        this.weaponId = weaponId;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    /** Reacts to Umbra changes (full Umbra -> Eclipse Form), like Reaping Arc's. */
    public void onUmbraChange(Consumer<Player> listener) {
        this.afterUmbraChange = listener;
    }

    private Optional<WeaponItems.Held> scythe(Player p) {
        return items.held(p).filter(h -> h.weapon().id().equals(weaponId));
    }

    /** A counted skill-button press (already debounced by {@link SkillBar}). */
    public void press(Player p) {
        var held = scythe(p);
        if (held.isEmpty()) return;
        long now = System.currentTimeMillis();
        PlayerWeaponState st = states.apply(p);
        long left = st.cooldowns.remainingMs(COOLDOWN, now);
        if (left > 0) {
            plugin.getLogger().info("[cleaving_crescent] " + p.getName() + " press ignored: on cooldown, " + left + " ms left");
            if (settings.crescentDenySound) p.playSound(p.getLocation(), "block.note_block.hat", 0.4f, 0.6f);
            return;
        }
        boolean eclipse = held.get().isForm("eclipse");
        boolean fx = cap.tryAcquire(p.getUniqueId(), settings.maxEffectsPerPlayer, settings.maxEffectsServer);
        if (!fx && ++capped % 20 == 1) {
            plugin.getLogger().info("[cleaving_crescent] effect cap reached, skipped " + capped + " throw effect(s) so far");
        }
        Throw t = new Throw(p, eclipse, fx);
        throwsActive.add(t);
        st.cooldowns.start(COOLDOWN, now, settings.crescentCooldownMs);
        if (icons != null) icons.show(p, CooldownIcon.Skill.CLEAVING_CRESCENT, settings.crescentCooldownMs);
        thrown++;
        Location eye = p.getEyeLocation();
        World w = p.getWorld();
        w.playSound(eye, "entity.player.attack.sweep", 0.9f, eclipse ? 0.9f : 1.35f);
        w.playSound(eye, "item.trident.throw", 0.7f, eclipse ? 0.6f : 0.9f);
        plugin.getLogger().info("[cleaving_crescent] " + p.getName() + " throw #" + thrown + (eclipse ? " Eclipse" : "")
                + ": range " + settings.crescentRange + " b, pitch " + Math.round(eye.getPitch()));
        sendHud(p, now, true);
        fly(p, t);   // first stretch right away
    }

    private void tick() {
        ticks++;
        long now = System.currentTimeMillis();
        for (Iterator<Throw> it = throwsActive.iterator(); it.hasNext(); ) {
            Throw t = it.next();
            Player p = Bukkit.getPlayer(t.player);
            boolean over;
            try {
                over = step(p, t);
            } catch (RuntimeException e) {
                plugin.getLogger().warning("[cleaving_crescent] throw stopped by an error: " + e);
                over = true;
            }
            if (over) {
                it.remove();
                finish(p, t);
            }
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (scythe(p).isPresent()) sendHud(p, now, false);
            else hudSent.remove(p.getUniqueId());
        }
    }

    /** One tick of a throw; true when it's over. A thrower who left mid-throw just ends it (no damage). */
    private boolean step(Player p, Throw t) {
        if (p == null || !p.isOnline()) return true;
        switch (t.phase) {
            case FLY -> fly(p, t);
            case COIL -> coil(p, t);
            case SHARDS -> {
                return shards(p, t);
            }
        }
        return false;
    }

    // ---- flight ----

    private void fly(Player p, Throw t) {
        if (t.phase != Phase.FLY) return;
        t.flightTicks++;
        double before = t.tip.distance(t.origin);
        double after = CrescentRules.flown(t.flightTicks, settings.crescentSpeed, settings.crescentRange);
        double len = after - before;
        if (len > 1e-6) {
            RayTraceResult hit = t.world.rayTrace(t.tip.toLocation(t.world), t.dir, len, FluidCollisionMode.NEVER, true,
                    settings.crescentHitSize, e -> e != p && sweep.hittable(e));
            if (hit != null) {
                if (hit.getHitEntity() instanceof LivingEntity target) {
                    t.tip = hit.getHitPosition();
                    double dmg = CrescentRules.damage(settings.crescentDamage, t.eclipse, settings.crescentEclipseMultiplier);
                    if (sweep.damage(target, p, dmg)) {
                        t.hits.add(target.getUniqueId());
                        reapingArc.spark(target, t.eclipse);
                    }
                    t.stopReason = "hit " + target.getType().name().toLowerCase();
                } else {
                    t.tip = hit.getHitPosition().clone().subtract(t.dir.clone().multiply(0.3));
                    t.stopReason = "hit a block (" + (hit.getHitBlock() == null ? "?" : hit.getHitBlock().getType()) + ")";
                }
                drawArc(t);
                stop(p, t);
                return;
            }
            t.tip = t.origin.clone().add(t.dir.clone().multiply(after));
        }
        drawArc(t);
        if (CrescentRules.atRangeEnd(after, settings.crescentRange)) {
            t.stopReason = "end of range";
            stop(p, t);
        }
    }

    private void stop(Player p, Throw t) {
        t.stop = t.tip.toLocation(t.world);
        // Kyle 2026-12-11: it "just stops without getting stuck": the wave crumbles the moment it stops, in both forms
        // (round 2-3 kept it hanging through Void Coil, which read as stuck on the block)
        if (t.ribbon != null) t.ribbon.crumble();
        t.phaseTicks = 0;
        if (t.fx && t.hits.hits() == 0) spark(t.stop, t.eclipse);   // a target hit already sparked on the target
        t.world.playSound(t.stop, "block.respawn_anchor.deplete", 0.8f, t.eclipse ? 0.7f : 1.2f);
        t.world.playSound(t.stop, "entity.player.attack.crit", 0.8f, 0.7f);
        int pulled = 0;
        if (t.eclipse) {
            double r = settings.crescentCoilRadius;
            for (Entity e : t.world.getNearbyEntities(t.stop, r, r, r)) {
                if (e == p || !sweep.hittable(e)) continue;
                Location c = e.getLocation();
                if (!CrescentRules.inCoil(c.getX() - t.stop.getX(), c.getY() - t.stop.getY(), c.getZ() - t.stop.getZ(), r)) continue;
                if (CrescentRules.isBoss(e.getType().name(), settings.crescentCoilBosses)) continue;
                t.coiled.add((LivingEntity) e);
                pulled++;
            }
            t.world.playSound(t.stop, "entity.illusioner.cast_spell", 0.9f, 0.6f);
            t.phase = Phase.COIL;
        } else {
            startShards(t);
        }
        plugin.getLogger().info("[cleaving_crescent] " + p.getName() + " stopped at " + String.format("%.1f", t.stop.toVector().distance(t.origin))
                + " b (" + t.stopReason + ")" + (t.eclipse ? ", Void Coil pulling " + pulled : ""));
    }

    // ---- Eclipse: Void Coil ----

    private void coil(Player p, Throw t) {
        t.phaseTicks++;
        int left = settings.crescentCoilTicks - t.phaseTicks + 1;
        for (LivingEntity e : t.coiled) {
            if (!e.isValid() || e.isDead() || !e.getWorld().equals(t.world)) continue;
            Location c = e.getLocation();
            double dx = t.stop.getX() - c.getX(), dz = t.stop.getZ() - c.getZ();
            double[] v = CrescentRules.coilStep(dx, dz, left, settings.crescentCoilMaxSpeed, settings.crescentCoilArrive);
            if (e.isOnGround() && (v[0] != 0 || v[1] != 0) && cliffAhead(c, v)) v = new double[]{0, 0};
            double vy;
            if (e.isInWater()) vy = Math.max(-0.15, Math.min(0.15, (t.stop.getY() - c.getY()) * 0.2));
            else vy = Math.min(e.getVelocity().getY(), 0);   // never thrown upward
            e.setVelocity(new Vector(v[0], vy, v[1]));
            e.setFallDistance(0);
        }
        if (t.fx && t.phaseTicks % 2 == 1) coilStreaks(t);
        if (t.phaseTicks >= settings.crescentCoilTicks) startShards(t);
    }

    /** Would a step of v from c walk off a drop deeper than cliff-drop blocks? */
    private boolean cliffAhead(Location c, double[] v) {
        double len = Math.hypot(v[0], v[1]);
        Location next = c.clone().add(v[0] / len * 0.8, 0, v[1] / len * 0.8);
        int x = next.getBlockX(), z = next.getBlockZ(), y = c.getBlockY() - 1;
        for (int d = 0; d < settings.crescentCoilCliffDrop; d++) {
            if (solid(c.getWorld(), x, y - d, z)) return false;
        }
        return true;
    }

    private static boolean solid(World w, int x, int y, int z) {
        return !w.getBlockAt(x, y, z).isPassable();
    }

    // ---- shards ----

    private void startShards(Throw t) {
        t.phase = Phase.SHARDS;
        t.phaseTicks = 0;
        List<CrescentRules.Shard> plan = CrescentRules.shards(settings.crescentShardCount, settings.crescentShardRadius,
                settings.crescentShardJitter, settings.crescentShardWindowTicks, rnd);
        int fromY = t.stop.getBlockY();
        for (CrescentRules.Shard s : plan) {
            double x = t.stop.getX() + s.x(), z = t.stop.getZ() + s.z();
            int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
            int ground = CrescentRules.groundY(fromY, settings.crescentGroundMaxDown, y -> solid(t.world, bx, y, bz));
            Location to = ground == Integer.MIN_VALUE ? null : new Location(t.world, x, ground + 1.05, z);
            double landY = to != null ? to.getY() : t.stop.getY() - 1.5;
            Location from = new Location(t.world, t.stop.getX() + s.x() * 0.35,
                    Math.max(t.stop.getY(), landY) + settings.crescentShardDropHeight * 0.5, t.stop.getZ() + s.z() * 0.35);
            int start = Math.max(0, s.delayTicks() - settings.crescentShardFallTicks + 1);
            boolean fades = to == null;
            t.shards.add(new ShardFall(from, fades ? new Location(t.world, x, landY, z) : to, fades, start));
            if (fades) t.faded++;
        }
    }

    /** One tick of the falling shards; true when every shard is down. */
    private boolean shards(Player p, Throw t) {
        t.phaseTicks++;
        boolean all = true;
        int fall = settings.crescentShardFallTicks;
        for (ShardFall s : t.shards) {
            if (s.done) continue;
            all = false;
            int k = t.phaseTicks - s.startTick;
            if (k <= 0) continue;
            double u = Math.min(1.0, (double) k / fall);
            Location at = s.from.clone().add(s.to.toVector().subtract(s.from.toVector()).multiply(u));
            at.add(0, Math.sin(u * Math.PI) * 0.4, 0);   // a small arc out of the split
            if (t.fx) {
                Vector d = at.toVector().subtract(s.last.toVector());
                double len = d.length();
                if (len > 1e-6) {
                    d.multiply(1 / len);
                    BedrockFx.particleVars(at, t.eclipse ? "hel_weapons:crescent_shard_e" : "hel_weapons:crescent_shard",
                            settings.viewRange, Map.of("dx", d.getX(), "dy", d.getY(), "dz", d.getZ(), "len", Math.min(len, 1.5)));
                }
            }
            s.last = at;
            if (u >= 1.0) {
                s.done = true;
                if (s.fades) continue;   // no ground: it just fades, no hit
                land(p, t, s.to);
            }
        }
        return all;
    }

    private void land(Player p, Throw t, Location at) {
        if (t.fx) {   // the shard cuts a small slash where it lands, at its own angle
            ribbons.mark(t.world, at.toVector().add(new Vector(0, 0.45, 0)), (float) (t.yaw + rnd.nextInt(360)), t.eclipse);
            spark(at.clone().add(0, 0.3, 0), t.eclipse);
        }
        t.world.playSound(at, "block.pointed_dripstone.land", 0.6f, t.eclipse ? 0.7f : 1.1f);
        double r = settings.crescentShardHitRadius;
        double dmg = CrescentRules.damage(settings.crescentShardDamage, t.eclipse, settings.crescentEclipseMultiplier);
        for (Entity e : t.world.getNearbyEntities(at, r + 0.6, 2.0, r + 0.6)) {
            if (e == p || !sweep.hittable(e)) continue;
            Location c = e.getLocation();
            double half = e.getWidth() / 2;
            double dx = Math.max(0, Math.abs(c.getX() - at.getX()) - half), dz = Math.max(0, Math.abs(c.getZ() - at.getZ()) - half);
            if (!CrescentRules.shardHits(dx, dz, r) || c.getY() > at.getY() + 1.5 || c.getY() + e.getHeight() < at.getY() - 0.5) continue;
            LivingEntity target = (LivingEntity) e;
            if (sweep.damage(target, p, dmg)) {
                t.hits.add(target.getUniqueId());
                t.shardHits++;
                reapingArc.spark(target, t.eclipse);
            }
        }
    }

    private void finish(Player p, Throw t) {
        if (t.ribbon != null) t.ribbon.crumble();   // no-op if it already crumbled (e.g. thrower left mid-flight)
        if (t.fx) Bukkit.getScheduler().runTaskLater(plugin, () -> cap.release(t.player), 8L);
        int mobs = t.hits.mobs();
        if (p != null && p.isOnline() && mobs > 0) {
            PlayerWeaponState st = states.apply(p);
            st.umbra.gain(settings.umbraGain(mobs, t.eclipse), settings.umbraMax);   // like one Reaping Arc swing
            if (afterUmbraChange != null) afterUmbraChange.accept(p);
        }
        plugin.getLogger().info("[cleaving_crescent] " + (p == null ? t.player : p.getName()) + " throw done: "
                + mobs + " mob(s) hit, " + t.hits.hits() + " hit(s) (" + t.shardHits + " from shards), "
                + t.faded + " shard(s) faded" + (t.eclipse ? ", coiled " + t.coiled.size() : ""));
    }

    // ---- effects ----

    /** The flying crescent: the slash ribbon, launched on the first tick of the flight and moved with it after. */
    private void drawArc(Throw t) {
        if (!t.fx) return;
        if (t.ribbon == null) t.ribbon = ribbons.launch(t.world, t.tip, t.yaw, t.eclipse);
        else t.ribbon.move(t.tip);
    }

    /** The standard hit sparks at a point (Bedrock pack particle; the client mod draws them for Java viewers). */
    private void spark(Location at, boolean eclipse) {
        if (!settings.hitSparks) return;
        BedrockFx.particle(at, settings.bedrockSparkId(eclipse), settings.viewRange);
        channel.spark(at, eclipse, settings.viewRange);
    }

    /** Void Coil: void streaks rushing in from the coil's edge to the stop point (the Eclipse transform's pull-in). */
    private void coilStreaks(Throw t) {
        double r = settings.crescentCoilRadius;
        for (int i = 0; i < 6; i++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            Location at = t.stop.clone().add(Math.cos(a) * r, 0.3 + rnd.nextDouble() * 1.2, Math.sin(a) * r);
            Vector in = t.stop.toVector().subtract(at.toVector());
            double len = in.length();
            in.multiply(1 / len);
            BedrockFx.particleVars(at, "hel_weapons:crescent_coil", settings.viewRange,
                    Map.of("dx", in.getX(), "dy", in.getY(), "dz", in.getZ(), "len", len));
        }
    }

    // ---- Bedrock button cooldown ----

    /** The button's digit when it changes, plus a heartbeat on tick 15 (Umbra 0, Hook 5, Veil Step 10). */
    private void sendHud(Player p, long now, boolean force) {
        if (!settings.crescentBedrockHud || !platforms.isBedrock(p)) return;
        String code = CrescentRules.code(states.apply(p).cooldowns.remainingMs(COOLDOWN, now));
        String before = hudSent.put(p.getUniqueId(), code);
        if (force || !code.equals(before) || ticks % 20 == 15) {
            BedrockFx.hudText(p, CrescentRules.TIP_PREFIX + code);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        hudSent.remove(event.getPlayer().getUniqueId());
    }

    /** Clears every per-player trace (plugin disable). */
    public void clear() {
        for (Throw t : throwsActive) {
            if (t.ribbon != null) t.ribbon.remove();
            if (t.fx) cap.release(t.player);
        }
        throwsActive.clear();
        hudSent.clear();
    }
}
