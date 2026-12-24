package com.houseofel.weapons;

import com.houseofel.weapons.engine.CrescentRules;
import com.houseofel.weapons.engine.EffectCap;
import com.houseofel.weapons.engine.PlayerWeaponState;
import com.houseofel.weapons.engine.SkillDefinition;
import com.houseofel.weapons.engine.SkillTag;
import com.houseofel.weapons.engine.WeaponSettings;
import com.houseofel.weapons.fx.BedrockFx;
import com.houseofel.weapons.fx.ClientChannel;
import com.houseofel.weapons.fx.ScytheFx;
import com.houseofel.weapons.engine.ScytheSkill;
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
 *   <li>Where it stops it clenches for 3 ticks, then bursts flat: every target within 3 blocks takes 3, once each, on top
 *       of the 8 (Kyle 2026-12-24; it was 5 falling shards).</li>
 *   <li>Eclipse Form, Void Coil: targets within 5 blocks of the stop point are pulled to it over 0.5 s (horizontal,
 *       never thrown up, not over a cliff), then it bursts. Bosses aren't pulled but still take damage.</li>
 *   <li>7 s cooldown from the throw. Umbra: like Reaping Arc, once per throw, counting each mob hit once.</li>
 * </ul>
 * Targets: the shared weapon filter ({@link Sweep}); damage through {@link Sweep#damage}, so region protection applies.
 * Look (V2, 2026-12-24, tools/weapons/scythe_v2/fx_crescent.py): one flying effect that leaves the scythe on tick 2, dust
 * where it stops, Void Coil, the burst and the cuts it scores into a floor close below. Effects need a slot from the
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
    private final ScytheFx fx;
    private final ThirdPerson body;
    /** It leaves the scythe on this tick of the throw (V2). */
    static final int LEAVES = 2;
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
    private long ticks, thrown, capped;

    private enum Phase { WINDUP, FLY, COIL, CLENCH }

    private final class Throw {
        final UUID player;
        final World world;
        final Vector origin, dir;
        final boolean eclipse, fx;
        final float yaw, pitch;           // along her aim
        ScytheFx.Drawn wave;
        final CrescentRules.Hits hits = new CrescentRules.Hits();
        Phase phase = Phase.WINDUP;
        final int thrown = Bukkit.getCurrentTick();
        int flightTicks, phaseTicks;
        Vector tip;
        Location stop;
        String stopReason = "";
        final List<LivingEntity> coiled = new ArrayList<>();
        int burstHits;

        Throw(Player p, boolean eclipse, boolean fx) {
            this.player = p.getUniqueId();
            this.world = p.getWorld();
            Location eye = p.getEyeLocation();
            this.origin = eye.toVector();
            this.dir = eye.getDirection().normalize();
            this.eclipse = eclipse;
            this.fx = fx;
            this.yaw = eye.getYaw();
            this.pitch = eye.getPitch();
            this.tip = origin.clone();
        }

        String form() {
            return eclipse ? "_e" : "_n";
        }
    }

    public CleavingCrescent(Plugin plugin, WeaponSettings settings, WeaponItems items, PlatformService platforms,
                            Sweep sweep, ReapingArc reapingArc, ClientChannel channel, Function<Player, PlayerWeaponState> states,
                            EffectCap cap, String weaponId, ScytheFx fx, ThirdPerson body) {
        this.plugin = plugin;
        this.settings = settings;
        this.items = items;
        this.platforms = platforms;
        this.sweep = sweep;
        this.reapingArc = reapingArc;
        this.channel = channel;
        this.fx = fx;
        this.body = body;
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
        if (held.isEmpty() || body.busy(p)) return;
        long now = System.currentTimeMillis();
        PlayerWeaponState st = states.apply(p);
        long left = st.cooldowns.remainingMs(COOLDOWN, now);
        if (left > 0) {
            plugin.getLogger().info("[cleaving_crescent] " + p.getName() + " press ignored: on cooldown, " + left + " ms left");
            if (settings.crescentDenySound) p.playSound(p.getLocation(), "block.note_block.hat", 0.4f, 0.6f);
            return;
        }
        st.cooldowns.start(COOLDOWN, now, settings.crescentCooldownMs);
        if (icons != null) icons.show(p, CooldownIcon.Skill.CLEAVING_CRESCENT, settings.crescentCooldownMs);
        sendHud(p, now, true);
        launch(p, held.get().isForm("eclipse"));
    }

    /** The throw itself, no cooldown asked (also /hel weapon scythe-show). Aim is taken now, it leaves on {@link #LEAVES}. */
    void launch(Player p, boolean eclipse) {
        boolean draw = cap.tryAcquire(p.getUniqueId(), settings.maxEffectsPerPlayer, settings.maxEffectsServer);
        if (!draw && ++capped % 20 == 1) {
            plugin.getLogger().info("[cleaving_crescent] effect cap reached, skipped " + capped + " throw effect(s) so far");
        }
        throwsActive.add(new Throw(p, eclipse, draw));
        body.skill(p, ScytheSkill.CRESCENT_THROW);
        thrown++;
        Location eye = p.getEyeLocation();
        World w = p.getWorld();
        w.playSound(eye, "entity.player.attack.sweep", 0.9f, eclipse ? 0.9f : 1.35f);
        w.playSound(eye, "item.trident.throw", 0.7f, eclipse ? 0.6f : 0.9f);
        plugin.getLogger().info("[cleaving_crescent] " + p.getName() + " throw #" + thrown + (eclipse ? " Eclipse" : "")
                + ": range " + settings.crescentRange + " b, pitch " + Math.round(eye.getPitch()));
    }

    /** Is one of hers in the air? -1 none, 0 still on the scythe, 1 thrown (duet-test). */
    int out(UUID id) {
        int n = -1;
        for (Throw t : throwsActive) if (t.player.equals(id)) n = Math.max(n, t.phase == Phase.WINDUP ? 0 : 1);
        return n;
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
            case WINDUP -> {
                if (Bukkit.getCurrentTick() - t.thrown < LEAVES) break;
                t.phase = Phase.FLY;
                t.phaseTicks = 0;
                leave(p, t);
                fly(p, t);
            }
            case FLY -> fly(p, t);
            case COIL -> coil(p, t);
            case CLENCH -> {
                if (++t.phaseTicks < settings.crescentClenchTicks) break;
                burst(p, t);
                return true;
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
                stop(p, t);
                return;
            }
            t.tip = t.origin.clone().add(t.dir.clone().multiply(after));
        }
        if (CrescentRules.atRangeEnd(after, settings.crescentRange)) {
            t.stopReason = "end of range";
            stop(p, t);
        }
    }

    private void stop(Player p, Throw t) {
        t.stop = t.tip.toLocation(t.world);
        t.stop.setYaw(t.yaw);
        if (t.wave != null) {   // it stops dead where it is and crumbles
            t.wave.variant(ScytheSkill.rig(1, t.pitch, t.stop.toVector().distance(t.wave.at().toVector())));
            t.wave.endIn(4);
            fx.draw("cres_dust" + t.form(), t.stop, 1, 7);
        }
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
            body.skill(p, ScytheSkill.CRESCENT_COIL);
            if (t.fx) fx.draw("cres_coil", t.stop.clone().add(0, 2 / 16.0, 0), 1, 11);
        } else {
            clench(p, t);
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
        if (t.phaseTicks >= settings.crescentCoilTicks) clench(p, t);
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

    // ---- the burst ----

    /** Its pieces draw together for clench-ticks (her other hand closes), then {@link #burst}. */
    private void clench(Player p, Throw t) {
        t.phase = Phase.CLENCH;
        t.phaseTicks = 0;
        body.skill(p, t.eclipse ? ScytheSkill.CRESCENT_BURST_E : ScytheSkill.CRESCENT_BURST);
        if (t.fx) fx.draw("cres_burst" + t.form(), t.stop.clone().add(0, -1 / 16.0, 0), 1, 13);
    }

    /** Every target within reach of the stop point, once each (Kyle 2026-12-24: instead of the falling shards). */
    private void burst(Player p, Throw t) {
        double r = settings.crescentBurstRadius;
        double dmg = CrescentRules.damage(settings.crescentBurstDamage, t.eclipse, settings.crescentEclipseMultiplier);
        for (Entity e : t.world.getNearbyEntities(t.stop, r + 0.1, r + 0.1, r + 0.1)) {
            if (e == p || !sweep.hittable(e)) continue;
            var b = e.getBoundingBox().shift(t.stop.toVector().multiply(-1));
            if (!CrescentRules.inBurst(b.getMinX(), b.getMinY(), b.getMinZ(), b.getMaxX(), b.getMaxY(), b.getMaxZ(), r)) continue;
            LivingEntity target = (LivingEntity) e;
            if (sweep.damage(target, p, dmg)) {
                t.hits.add(target.getUniqueId());
                t.burstHits++;
                reapingArc.spark(target, t.eclipse);
            }
        }
        t.world.playSound(t.stop, "entity.player.attack.sweep", 1.0f, t.eclipse ? 0.5f : 0.7f);
        t.world.playSound(t.stop, "block.amethyst_cluster.break", 0.9f, t.eclipse ? 0.5f : 0.8f);
        if (!t.fx) return;
        thump.accept(t.stop, .5);
        // the floor is scored under the pieces when there is one close below
        RayTraceResult floor = t.world.rayTraceBlocks(t.stop, new Vector(0, -1, 0), 22 / 16.0, FluidCollisionMode.NEVER, true);
        if (floor != null) {
            Location l = floor.getHitPosition().toLocation(t.world);
            l.setYaw(t.yaw);
            fx.draw("cres_cut" + t.form(), l, 1, 11);
        }
    }

    private java.util.function.BiConsumer<Location, Double> thump = (l, k) -> { };

    void thump(java.util.function.BiConsumer<Location, Double> thump) {
        this.thump = thump;
    }

    private void finish(Player p, Throw t) {
        if (t.wave != null) t.wave.endIn(4);   // e.g. the thrower left mid-flight
        if (t.fx) Bukkit.getScheduler().runTaskLater(plugin, () -> cap.release(t.player), 8L);
        int mobs = t.hits.mobs();
        if (p != null && p.isOnline() && mobs > 0) {
            PlayerWeaponState st = states.apply(p);
            st.umbra.gain(settings.umbraGain(mobs, t.eclipse), settings.umbraMax);   // like one Reaping Arc swing
            if (afterUmbraChange != null) afterUmbraChange.accept(p);
        }
        plugin.getLogger().info("[cleaving_crescent] " + (p == null ? t.player : p.getName()) + " throw done: "
                + mobs + " mob(s) hit, " + t.hits.hits() + " hit(s) (" + t.burstHits + " from the burst)" + (t.eclipse ? ", coiled " + t.coiled.size() : ""));
    }

    // ---- effects ----

    /** Off the scythe: the flying crescent is one effect that knows how far it may go; {@link #stop} tells it the rest. */
    private void leave(Player p, Throw t) {
        if (!t.fx) return;
        RayTraceResult wall = t.world.rayTraceBlocks(t.origin.toLocation(t.world), t.dir, settings.crescentRange, FluidCollisionMode.NEVER, true);
        double far = wall == null ? settings.crescentRange : wall.getHitPosition().distance(t.origin);
        Location at = t.origin.clone().add(t.dir.clone().multiply(6 / 16.0)).toLocation(t.world, t.yaw, 0);
        t.wave = fx.draw("crescent" + t.form(), at, 1, ScytheSkill.rig(0, t.pitch, Math.max(0.1, far - 6 / 16.0)), ScytheFx.ALL, 0, p);
    }

    /** The standard hit sparks at a point (Bedrock pack particle; the client mod draws them for Java viewers). */
    private void spark(Location at, boolean eclipse) {
        if (!settings.hitSparks) return;
        BedrockFx.particle(at, settings.bedrockSparkId(eclipse), settings.viewRange);
        channel.spark(at, eclipse, settings.viewRange);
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
            if (t.wave != null) t.wave.end();
            if (t.fx) cap.release(t.player);
        }
        throwsActive.clear();
        hudSent.clear();
    }
}
