package com.houseofel.weapons;

import com.houseofel.weapons.engine.PlayerWeaponState;
import com.houseofel.weapons.engine.ReapersHookRules;
import com.houseofel.weapons.engine.ReapersHookRules.Catch;
import com.houseofel.weapons.engine.SkillDefinition;
import com.houseofel.weapons.engine.SkillTag;
import com.houseofel.weapons.engine.WeaponSettings;
import com.houseofel.weapons.fx.BedrockFx;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/**
 * Reaper's Hook, miriyoku's grapple (Kyle 2026-11-21 starting values, all in config {@code reapers-hook}):
 * <ul>
 *   <li>Input: the Bedrock skill button above Veil Step's (reserved hotbar slot 7, {@link SkillBar}); tapping the real
 *       slot also works. Pressing again while it's pulling lets go; so does sneaking.</li>
 *   <li>A chain flies where she is looking (the middle of the screen), 25 blocks, 3 blocks a tick.</li>
 *   <li>Catches a block: she is reeled to it, with a hop at the end when it's above her (onto a ledge).</li>
 *   <li>Catches a mob (any mob, any size) or an ally (another player): it is dragged to her, ending just in front.</li>
 *   <li>Eclipse Form: a caught mob brings every other mob within 2 blocks of it along too.</li>
 *   <li>8 s cooldown from the throw; a miss only 2 s. No fall damage while being reeled.</li>
 *   <li>Bedrock: the button dims and counts down (hidden tip {@code helhook:h<digit>}, the Veil Step button's twin).</li>
 * </ul>
 * Any mob is caught, passive ones too, and other players as allies; never Helper / Citizens NPCs or armor stands.
 * Look (V2, 2026-12-24): a 3D claw and chain from the scythe's orb ({@link com.houseofel.weapons.fx.HookFx}), chain rings
 * round what it caught, and a clip for every part of it. The claw leaves on tick 2 of the throw.
 */
public final class ReapersHook implements Listener {
    public static final SkillDefinition DEFINITION = new SkillDefinition("reapers_hook", "Reaper's Hook", Set.of(SkillTag.UTILITY));
    private static final String COOLDOWN = DEFINITION.id();
    private static final int RETRACT_TICKS = 4;

    private final Plugin plugin;
    private final WeaponSettings settings;
    private final WeaponItems items;
    private final PlatformService platforms;
    private final Sweep sweep;
    private final Function<Player, PlayerWeaponState> states;
    private final String weaponId;
    private final com.houseofel.weapons.fx.ScytheFx fx;
    private final ThirdPerson body;
    /** The claw leaves the scythe on this tick of the throw (V2). */
    static final int LEAVES = 2;
    /** The flip over a ledge starts this long before she is there. */
    private static final int FLIP_AHEAD = 3;

    private final Map<UUID, Hook> hooks = new HashMap<>();
    private final Map<UUID, String> hudSent = new HashMap<>();
    private long ticks, throwsCount;
    private CooldownIcon icons;

    void icons(CooldownIcon icons) {
        this.icons = icons;
    }

    private enum Phase { WINDUP, FLYING, PULL, DRAG, RETRACT }

    private static final class Hook {
        final Vector origin, dir;
        final double range;
        final boolean eclipse;
        Phase phase = Phase.WINDUP;
        final int thrown = Bukkit.getCurrentTick();
        com.houseofel.weapons.fx.HookFx look;
        boolean flipped;
        int flightTicks, phaseTicks;
        Vector tip;
        Location anchor;                       // PULL: where her feet are reeled to
        org.bukkit.block.Block hitBlock;       // PULL: the block the hook bit, and which face
        org.bukkit.block.BlockFace face;
        final List<LivingEntity> dragged = new ArrayList<>();
        Location lastPos;
        int stuckTicks;

        Hook(Vector origin, Vector dir, double range, boolean eclipse) {
            this.origin = origin;
            this.dir = dir;
            this.range = range;
            this.eclipse = eclipse;
            this.tip = origin.clone();
        }
    }

    public ReapersHook(Plugin plugin, WeaponSettings settings, WeaponItems items, PlatformService platforms, Sweep sweep,
                       Function<Player, PlayerWeaponState> states, String weaponId,
                       com.houseofel.weapons.fx.ScytheFx fx, ThirdPerson body) {
        this.plugin = plugin;
        this.settings = settings;
        this.fx = fx;
        this.body = body;
        this.items = items;
        this.platforms = platforms;
        this.sweep = sweep;
        this.states = states;
        this.weaponId = weaponId;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    private Optional<WeaponItems.Held> scythe(Player p) {
        return items.held(p).filter(h -> h.weapon().id().equals(weaponId));
    }

    /** A counted skill-button press (already debounced by {@link SkillBar}). */
    public void press(Player p) {
        UUID id = p.getUniqueId();
        Hook active = hooks.get(id);
        if (active != null) {
            if (active.phase == Phase.PULL || active.phase == Phase.DRAG) release(p, "let go (pressed again)");
            return;
        }
        var held = scythe(p);
        if (held.isEmpty() || body.busy(p)) return;
        long now = System.currentTimeMillis();
        PlayerWeaponState st = states.apply(p);
        long left = st.cooldowns.remainingMs(COOLDOWN, now);
        if (left > 0) {
            plugin.getLogger().info("[reapers_hook] " + p.getName() + " press ignored: on cooldown, " + left + " ms left");
            if (settings.hookDenySound) p.playSound(p.getLocation(), "block.note_block.hat", 0.4f, 0.6f);
            return;
        }
        st.cooldowns.start(COOLDOWN, now, settings.hookCooldownMs);
        if (icons != null) icons.show(p, CooldownIcon.Skill.REAPERS_HOOK, settings.hookCooldownMs);
        ThreatService.record(p, com.houseofel.weapons.engine.SkillTag.UTILITY, "Reaper's Hook");
        sendHud(p, now, true);
        launch(p, held.get().isForm("eclipse"));
    }

    /** The throw itself, no cooldown asked (also /hel weapon scythe-show). Aim is taken now, the claw leaves on {@link #LEAVES}. */
    void launch(Player p, boolean eclipse) {
        Location eye = p.getEyeLocation();
        Hook hook = new Hook(eye.toVector(), eye.getDirection().normalize(),
                eclipse ? settings.hookEclipseRange : settings.hookRange, eclipse);
        Hook old = hooks.put(p.getUniqueId(), hook);
        if (old != null && old.look != null) old.look.end();
        hook.look = new com.houseofel.weapons.fx.HookFx(fx, p, eclipse);
        body.skill(p, com.houseofel.weapons.engine.ScytheSkill.HOOK_CAST);
        throwsCount++;
        World w = p.getWorld();
        w.playSound(eye, "entity.fishing_bobber.throw", 0.9f, 0.6f);
        plugin.getLogger().info("[reapers_hook] " + p.getName() + " throw #" + throwsCount + (eclipse ? " Eclipse" : "")
                + ": range " + hook.range + " b, pitch " + Math.round(eye.getPitch()));
    }

    /** {@link #LEAVES} ticks after the press: off it goes. */
    private void windup(Player p, Hook hook) {
        if (Bukkit.getCurrentTick() - hook.thrown < LEAVES) return;
        hook.phase = Phase.FLYING;
        hook.phaseTicks = 0;
        World w = p.getWorld();
        w.playSound(p.getEyeLocation(), "block.chain.place", 0.8f, hook.eclipse ? 0.6f : 0.9f);
        RayTraceResult wall = w.rayTraceBlocks(hook.origin.toLocation(w), hook.dir, hook.range, FluidCollisionMode.NEVER, true);
        hook.look.fly(wall != null ? wall.getHitPosition() : hook.origin.clone().add(hook.dir.clone().multiply(hook.range)));
        fly(p, hook);
    }

    /** Is her hook out? -1 no hook, 0 still in her hands, 1 on its way or holding something (duet-test). */
    int out(UUID id) {
        Hook h = hooks.get(id);
        return h == null ? -1 : h.phase == Phase.WINDUP ? 0 : 1;
    }

    /** Lets go of whatever the hook holds (pressing again, sneaking, Veil Step, leaving). */
    public void release(Player p, String why) {
        Hook hook = hooks.get(p.getUniqueId());
        if (hook == null) return;
        if (hook.phase == Phase.PULL || hook.phase == Phase.DRAG) {
            plugin.getLogger().info("[reapers_hook] " + p.getName() + " released: " + why);
            p.getWorld().playSound(p.getLocation(), "item.trident.return", 0.6f, 1.4f);
            body.skill(p, com.houseofel.weapons.engine.ScytheSkill.HOOK_LET_GO);
        }
        hook.look.letGo();
        hook.dragged.clear();
        hook.phase = Phase.RETRACT;
        hook.phaseTicks = 0;
    }

    private void tick() {
        ticks++;
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            Hook hook = hooks.get(id);
            if (hook != null) {
                if (!p.isOnline() || p.isDead()) {
                    drop(id);
                } else {
                    switch (hook.phase) {
                        case WINDUP -> windup(p, hook);
                        case FLYING -> fly(p, hook);
                        case PULL -> pull(p, hook);
                        case DRAG -> drag(p, hook);
                        case RETRACT -> retract(p, hook);
                    }
                    hook.look.tick();
                }
            }
            ledgeAssistTick(p);
            if (scythe(p).isPresent()) sendHud(p, now, false);
            else hudSent.remove(id);
        }
    }

    // ---- the throw ----

    private void fly(Player p, Hook hook) {
        World w = p.getWorld();
        hook.flightTicks++;
        double before = hook.tip.distance(hook.origin);
        double after = ReapersHookRules.flown(hook.flightTicks, settings.hookSpeed, hook.range);
        double len = after - before;
        if (len > 1e-6) {
            Location from = hook.tip.toLocation(w);
            RayTraceResult hit = w.rayTrace(from, hook.dir, len, FluidCollisionMode.NEVER, true, 0.3,
                    e -> e != p && catchable(e));
            if (hit != null) {
                hook.tip = hit.getHitPosition();
                if (hit.getHitEntity() instanceof LivingEntity target) {
                    caught(p, hook, target);
                } else if (hit.getHitBlock() != null) {
                    caughtBlock(p, hook, hit);
                }
                return;
            }
            hook.tip = hook.origin.clone().add(hook.dir.clone().multiply(after));
        }
        if (after >= hook.range - 1e-6) {
            long miss = ReapersHookRules.cooldownMs(Catch.MISS, settings.hookCooldownMs, settings.hookMissCooldownMs);
            states.apply(p).cooldowns.start(COOLDOWN, System.currentTimeMillis(), miss);
            if (icons != null) icons.show(p, CooldownIcon.Skill.REAPERS_HOOK, miss);
            plugin.getLogger().info("[reapers_hook] " + p.getName() + " missed (nothing within " + hook.range + " b)");
            sendHud(p, System.currentTimeMillis(), true);
            hook.phase = Phase.RETRACT;
            hook.phaseTicks = 0;
            hook.look.miss();
            body.skill(p, com.houseofel.weapons.engine.ScytheSkill.HOOK_MISS);
        }
    }

    /**
     * Hookable: any mob, passive ones too (Kyle 2026-11-22: "aiming at cows and pigs ... only passes through them"), or
     * another player when hook-allies is on. Never Helper / Citizens NPCs, armor stands or protected entities.
     */
    private boolean catchable(Entity e) {
        if (e instanceof Player other) {
            return settings.hookAllies && !other.hasMetadata("NPC") && !other.isDead()
                    && other.getGameMode() != GameMode.SPECTATOR;
        }
        return e instanceof org.bukkit.entity.Mob m && !m.isDead() && !m.hasMetadata("NPC")
                && !m.getScoreboardTags().contains(settings.protectedTag);
    }

    private void caughtBlock(Player p, Hook hook, RayTraceResult hit) {
        // a little back from the face she hit. On a wall her feet go a body-height below the hook so her chest arrives
        // at it; on TOP of a block her feet go on top (the first build put them a block underground there, so a pull
        // along the ground ended "stuck on the way" - Kyle 2026-11-22); under a ceiling she hangs below it.
        Location point = hit.getHitPosition().clone().subtract(hook.dir.clone().multiply(0.4)).toLocation(p.getWorld());
        org.bukkit.block.BlockFace face = hit.getHitBlockFace();
        double drop = face == org.bukkit.block.BlockFace.UP ? -0.1 : face == org.bukkit.block.BlockFace.DOWN ? 1.9 : 1.0;
        hook.anchor = point.subtract(0, drop, 0);
        hook.hitBlock = hit.getHitBlock();
        hook.face = face;
        hook.phase = Phase.PULL;
        hook.look.wall(hit.getHitPosition(), hook.dir);
        body.skill(p, com.houseofel.weapons.engine.ScytheSkill.HOOK_PULL);
        hook.phaseTicks = 0;
        hook.lastPos = p.getLocation();
        p.getWorld().playSound(hit.getHitPosition().toLocation(p.getWorld()), "item.trident.hit_ground", 1.0f, 0.8f);
        plugin.getLogger().info("[reapers_hook] " + p.getName() + " caught a block (" + hit.getHitBlock().getType()
                + ", " + (face == null ? "?" : face.name().toLowerCase()) + " face) at " + String.format("%.1f", hook.tip.distance(hook.origin)) + " b: reeling her in");
    }

    private void caught(Player p, Hook hook, LivingEntity target) {
        boolean ally = target instanceof Player;
        hook.dragged.add(target);
        if (hook.eclipse && !ally && settings.hookEclipseClusterMax > 0) {
            double r = settings.hookEclipseClusterRadius;
            Location c = target.getLocation();
            target.getWorld().getNearbyEntities(c, r + 1, r + 1, r + 1).stream()
                    .filter(e -> e != target && e != p && !(e instanceof Player) && catchable(e))
                    .filter(e -> e.getLocation().distanceSquared(c) <= r * r)
                    .sorted(Comparator.comparingDouble(e -> e.getLocation().distanceSquared(c)))
                    .limit(settings.hookEclipseClusterMax)
                    .forEach(e -> hook.dragged.add((LivingEntity) e));
        }
        hook.phase = Phase.DRAG;
        hook.look.mobs(hook.dragged, hook.dir);
        body.skill(p, com.houseofel.weapons.engine.ScytheSkill.HOOK_DRAG);
        hook.phaseTicks = 0;
        Location at = target.getLocation();
        at.getWorld().playSound(at, "item.trident.hit", 1.0f, ally ? 1.3f : 0.8f);
        if (hook.eclipse && hook.dragged.size() > 1) at.getWorld().playSound(at, "block.chain.break", 0.9f, 0.5f);
        plugin.getLogger().info("[reapers_hook] " + p.getName() + " caught " + (ally ? "ally " + target.getName()
                : target.getType().name().toLowerCase()) + " at " + String.format("%.1f", hook.tip.distance(hook.origin))
                + " b" + (hook.dragged.size() > 1 ? " + " + (hook.dragged.size() - 1) + " more (Eclipse)" : "")
                + ": dragging to her");
    }

    // ---- reeling her in ----

    private void pull(Player p, Hook hook) {
        hook.phaseTicks++;
        Location loc = p.getLocation();
        p.setFallDistance(0);
        if (!loc.getWorld().equals(hook.anchor.getWorld()) || hook.phaseTicks > settings.hookPullMaxTicks) {
            finishPull(p, hook, "took too long");
            return;
        }
        Vector off = hook.anchor.toVector().subtract(loc.toVector());
        double[] v = ReapersHookRules.reel(off.getX(), off.getY(), off.getZ(), settings.hookPullSpeed, settings.hookPullArrive);
        if (v == null) {
            finishPull(p, hook, "arrived");
            return;
        }
        // stuck on something on the way (she barely moved for 4 ticks): stop rather than grind against it
        if (hook.lastPos != null && hook.phaseTicks > 3 && loc.distanceSquared(hook.lastPos) < 0.02) {
            if (++hook.stuckTicks >= 4) {
                finishPull(p, hook, "stuck on the way");
                return;
            }
        } else {
            hook.stuckTicks = 0;
        }
        hook.lastPos = loc;
        p.setVelocity(new Vector(v[0], v[1] + 0.08, v[2]));   // a touch of lift against gravity
        hook.tip = hook.anchor.toVector().add(new Vector(0, 1.0, 0));
        if (!hook.flipped && off.length() < settings.hookPullSpeed * FLIP_AHEAD + settings.hookPullArrive && hops(p, hook)) {
            hook.flipped = true;
            body.skill(p, com.houseofel.weapons.engine.ScytheSkill.HOOK_FLIP);
        }
        if (hook.phaseTicks % 6 == 1) p.getWorld().playSound(loc, "block.chain.hit", 0.35f, 1.5f);
    }

    /** Will she end this pull with a hop up onto something? */
    private boolean hops(Player p, Hook hook) {
        double y = p.getLocation().getY(), top = ledgeTop(hook);
        return Double.isNaN(top) ? hook.anchor.getY() + 0.5 > y : top + LEDGE_MARGIN > y;
    }

    private void finishPull(Player p, Hook hook, String why) {
        Location loc = p.getLocation();
        if (!hook.flipped) {
            body.skill(p, hops(p, hook) ? com.houseofel.weapons.engine.ScytheSkill.HOOK_FLIP
                    : com.houseofel.weapons.engine.ScytheSkill.HOOK_SKID);
        }
        hook.look.letGo();
        boolean above = hook.anchor.getY() + 0.5 > loc.getY();
        Vector flat = new Vector(hook.dir.getX(), 0, hook.dir.getZ());
        if (flat.lengthSquared() > 1e-6) flat.normalize().multiply(0.25);
        // a hop at the end when the hook is above her, so she gets up onto the ledge instead of sliding back down.
        // On a wall the hop is sized to the real ledge (Kyle 2026-12-02: a fixed 2.5-block hop did not clear a 2-block
        // lip; she can stop up to ~3 blocks below the top): find the top of the cliff above the hooked block, jump that
        // high plus a margin, then push her forward once she is over it (ledgeAssist).
        String hop = "";
        double topY = ledgeTop(hook);
        if (!Double.isNaN(topY)) {
            double rise = topY + LEDGE_MARGIN - loc.getY();
            double vy = rise > 0 ? ReapersHookRules.hopVelocity(rise, MAX_HOP) : 0.1;
            if (flat.lengthSquared() > 1e-6) flat.normalize().multiply(0.12);   // lean in a little on the way up
            p.setVelocity(flat.clone().setY(vy));
            if (flat.lengthSquared() > 1e-6) {
                ledgeAssist.put(p.getUniqueId(),
                        new LedgeAssist(topY, flat.clone().normalize().multiply(settings.hookLedgeForward), 30));
            }
            hop = String.format(", ledge %.1f b above her feet: hop %.2f", rise, vy);
        } else {
            if (above && flat.lengthSquared() > 1e-6) flat.normalize().multiply(settings.hookLedgeForward);
            p.setVelocity(above ? flat.setY(settings.hookLedgeBoost) : flat.setY(0.1));
        }
        p.setFallDistance(0);
        p.getWorld().playSound(loc, "item.trident.return", 0.7f, 1.0f);
        plugin.getLogger().info("[reapers_hook] " + p.getName() + " pull done (" + why + ", " + hook.phaseTicks + " ticks, "
                + String.format("%.1f", loc.distance(hook.anchor)) + " b from the hook point" + hop + ")");
        hook.phase = Phase.RETRACT;
        hook.phaseTicks = 0;
    }

    private static final double LEDGE_MARGIN = 0.8, MAX_HOP = 0.95;   // margin 0.8 (Kyle 2026-12-02: 0.4 still missed a few); 0.95 = about 5.4 blocks
    private static final int LEDGE_SCAN = 4;

    /**
     * The y of the walkable top of the cliff she hooked (the first solid block at or above the hooked one with two free
     * blocks over it, at most 4 up), or NaN when the hook is not on a wall or there is no such ledge (a tall wall).
     */
    private double ledgeTop(Hook hook) {
        if (hook.hitBlock == null || hook.face == null || hook.face == org.bukkit.block.BlockFace.UP
                || hook.face == org.bukkit.block.BlockFace.DOWN) return Double.NaN;
        for (int k = 0; k <= LEDGE_SCAN; k++) {
            org.bukkit.block.Block b = hook.hitBlock.getRelative(0, k, 0);
            if (b.isPassable()) continue;
            if (b.getRelative(0, 1, 0).isPassable() && b.getRelative(0, 2, 0).isPassable()) {
                return b.getBoundingBox().getMaxY();
            }
        }
        return Double.NaN;
    }

    /** After a ledge hop: once her feet are above the ledge, push her forward onto it (once). */
    private record LedgeAssist(double topY, Vector push, int ticksLeft) {
    }

    private final Map<UUID, LedgeAssist> ledgeAssist = new HashMap<>();

    private void ledgeAssistTick(Player p) {
        LedgeAssist a = ledgeAssist.get(p.getUniqueId());
        if (a == null) return;
        p.setFallDistance(0);
        if (p.getLocation().getY() >= a.topY() + 0.05) {
            Vector v = p.getVelocity();
            p.setVelocity(new Vector(a.push().getX(), Math.max(v.getY(), 0), a.push().getZ()));
            ledgeAssist.remove(p.getUniqueId());
        } else if (a.ticksLeft() <= 1 || (p.isOnGround() && a.ticksLeft() < 26)) {
            ledgeAssist.remove(p.getUniqueId());
        } else {
            ledgeAssist.put(p.getUniqueId(), new LedgeAssist(a.topY(), a.push(), a.ticksLeft() - 1));
        }
    }

    // ---- dragging a mob / an ally to her ----

    private void drag(Player p, Hook hook) {
        hook.phaseTicks++;
        Location her = p.getLocation();
        Vector look = her.getDirection().setY(0);
        if (look.lengthSquared() < 1e-6) look = new Vector(hook.dir.getX(), 0, hook.dir.getZ());
        if (look.lengthSquared() > 1e-6) look.normalize();
        Location end = her.clone().add(look.multiply(settings.hookDragHoldDistance));
        hook.dragged.removeIf(e -> {
            if (!e.isValid() || e.isDead() || !e.getWorld().equals(her.getWorld())
                    || e.getLocation().distance(her) > hook.range + 6) return true;
            Vector off = end.toVector().subtract(e.getLocation().toVector());
            double[] v = ReapersHookRules.reel(off.getX(), off.getY(), off.getZ(), settings.hookDragSpeed, 1.0);
            e.setFallDistance(0);
            if (v == null) {
                e.setVelocity(new Vector(0, 0.05, 0));
                return true;
            }
            e.setVelocity(new Vector(v[0], v[1] + 0.12, v[2]));   // a little lift so it doesn't drag along the ground
            return false;
        });
        if (!hook.dragged.isEmpty()) hook.tip = hook.dragged.getFirst().getLocation().add(0, hook.dragged.getFirst().getHeight() / 2, 0).toVector();
        if (hook.dragged.isEmpty() || hook.phaseTicks > settings.hookDragMaxTicks) {
            plugin.getLogger().info("[reapers_hook] " + p.getName() + " drag done ("
                    + (hook.dragged.isEmpty() ? "arrived" : "took too long") + ", " + hook.phaseTicks + " ticks)");
            hook.dragged.clear();
            hook.phase = Phase.RETRACT;
            hook.phaseTicks = 0;
            hook.look.letGo();
            body.skill(p, com.houseofel.weapons.engine.ScytheSkill.HOOK_LET_GO);
            return;
        }
        if (hook.phaseTicks % 6 == 1) p.getWorld().playSound(her, "block.chain.hit", 0.35f, 1.3f);
    }

    /** The chain crumbles (it draws that itself); then she can throw again. */
    private void retract(Player p, Hook hook) {
        if (++hook.phaseTicks > RETRACT_TICKS) hooks.remove(p.getUniqueId());
    }

    private void drop(UUID id) {
        Hook hook = hooks.remove(id);
        if (hook != null) hook.look.end();
    }

    // ---- Bedrock button cooldown ----

    /** Sends the button's digit when it changes, and every second as a heartbeat on tick 5 (Umbra 0, Veil Step 10). */
    private void sendHud(Player p, long now, boolean force) {
        if (!settings.hookBedrockHud || !platforms.isBedrock(p)) return;
        String code = ReapersHookRules.code(states.apply(p).cooldowns.remainingMs(COOLDOWN, now));
        String before = hudSent.put(p.getUniqueId(), code);
        if (force || !code.equals(before) || ticks % 20 == 5) {
            BedrockFx.hudText(p, ReapersHookRules.TIP_PREFIX + code);
        }
    }

    @EventHandler
    public void onSneak(PlayerToggleSneakEvent event) {
        if (event.isSneaking()) release(event.getPlayer(), "sneaked");
    }

    @EventHandler
    public void onWorld(org.bukkit.event.player.PlayerChangedWorldEvent event) {
        drop(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        drop(id);
        hudSent.remove(id);
        ledgeAssist.remove(id);
    }

    /** Clears every per-player trace (plugin disable). */
    public void clear() {
        List.copyOf(hooks.keySet()).forEach(this::drop);
        hudSent.clear();
        ledgeAssist.clear();
    }
}
