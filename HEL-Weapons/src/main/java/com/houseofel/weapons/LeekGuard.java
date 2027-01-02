package com.houseofel.weapons;

import com.houseofel.weapons.engine.GuardRule;
import com.houseofel.weapons.engine.LeekClip;
import com.houseofel.weapons.fx.ClientChannel;
import com.houseofel.weapons.fx.LeekFx;
import com.houseofel.weapons.fx.ScytheFx;
import io.papermc.paper.datacomponent.DataComponentTypes;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.damage.DamageSource;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Warden;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.tag.DamageTypeTags;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * ducky's <b>guard</b> (Kyle + ducky 2027-01-02): in Aura Mode left click holds the leek up across him, and it stops what a shield
 * stops: everything from the front half, except what goes through shields anyway. An axe knocks it down for a while, as it does
 * with a shield. It deals no damage. Crouching he goes on guarding, right click is still the Chop.
 * <p>
 * Our mod (0.5.9+) tells us how long he holds the button down. Without it, and on Bedrock, a click holds the guard up for
 * {@code tap-seconds}, and clicking on keeps it up. What it stops is stopped early (LOW), so nothing else of his hears of it:
 * it cannot set off Return to 39 s Ago.
 */
public final class LeekGuard implements Listener {
    private static final NamespacedKey SLOW = new NamespacedKey(WeaponItems.NAMESPACE, "leek_guard");
    private static final TextColor TURQUOISE = TextColor.color(0x39C5BB);

    public record Settings(boolean enabled, int tapTicks, int delay, double angle, double speed) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true), (int) Math.round(c.getDouble("tap-seconds", 1.0) * 20),
                    Math.max(0, c.getInt("delay-ticks", 5)), c.getDouble("angle", 90), Math.clamp(c.getDouble("walk-speed", 0.7), 0, 1));
        }
    }

    /** Up for at least so long: shorter would be a twitch. And the mod says "still down" every 8 ticks: silent for so long = it is not. */
    private static final int SHORTEST = 8, SILENT = 20;
    private static final String WARD = "leek_ward";

    private static final class State {
        /** Up since this tick; -1 = down. */
        int since = -1, until, heardAt = -100, brokenUntil, clipAt, wardAt = -100;
        /** The mod says he holds the button down. */
        boolean held;
        LeekClip clip;
        List<ScytheFx.Drawn> ward = List.of();
    }

    private final Settings s;
    private final DuckyLeek leek;
    private final LeekPose pose;
    private final LeekFx fx;
    private final Predicate<Player> chopping;
    private final Map<UUID, State> states = new HashMap<>();
    private long blocked;

    public LeekGuard(Plugin plugin, Settings settings, DuckyLeek leek, LeekPose pose, LeekFx fx, Predicate<Player> chopping) {
        this.s = settings;
        this.leek = leek;
        this.pose = pose;
        this.fx = fx;
        this.chopping = chopping;
        leek.on(DuckyLeek.AURA, "swing", (p, sneaking) -> click(p));
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    public Settings settings() {
        return s;
    }

    private State of(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), k -> new State());
    }

    /** One left click: up for a moment, however it came. */
    void click(Player p) {
        if (!s.enabled()) return;
        State st = of(p);
        int now = Bukkit.getCurrentTick();
        if (now < st.brokenUntil) {
            p.sendActionBar(Component.text("Guard: " + ((st.brokenUntil - now) / 20 + 1) + " s", TURQUOISE));
            return;
        }
        st.until = now + s.tapTicks();
        if (can(p, st, now)) raise(p, st, now);
    }

    /** Our mod: the left button is down (said again and again while it is), or he has let go. */
    void held(Player p, boolean down) {
        if (!s.enabled()) return;
        State st = states.get(p.getUniqueId());
        if (st == null) {
            if (!down || !ready(p)) return;
            st = of(p);
        }
        int now = Bukkit.getCurrentTick();
        boolean was = st.held;
        st.held = down && ready(p);
        st.heardAt = now;
        if (was && !st.held) st.until = st.since < 0 ? now : Math.max(now, st.since + SHORTEST);
    }

    /** The Aura leek is in his hand. */
    private boolean ready(Player p) {
        return leek.leek(p).filter(h -> h.isForm(DuckyLeek.AURA)).isPresent();
    }

    private boolean can(Player p, State st, int now) {
        LeekClip on = pose.playing(p);
        return !p.isDead() && p.getGameMode() != org.bukkit.GameMode.SPECTATOR && now >= st.brokenUntil && ready(p) && !chopping.test(p) && on != LeekClip.TO_LEEK;
    }

    /** The guard is up, and has been long enough to stop something. */
    public boolean up(Player p) {
        State st = states.get(p.getUniqueId());
        return st != null && st.since >= 0 && Bukkit.getCurrentTick() - st.since >= s.delay();
    }

    private void raise(Player p, State st, int now) {
        if (st.since >= 0) return;
        st.since = now;
        st.clip = null;
        st.wardAt = -100;
        next(p, st, now);
        p.getWorld().playSound(p.getLocation(), "item.armor.equip_leather", 0.7f, 1.39f);
    }

    /** {@code pose}: he takes it down by himself, seen; else something else has his body now. */
    private void lower(Player p, State st, boolean seen) {
        if (st.since < 0) return;
        LeekClip on = pose.playing(p);
        boolean ours = on != null && on.guards();
        if (ours && seen && LeekPose.free(p)) {
            boolean down = pose.low(p);
            pose.play(p, down ? LeekClip.GUARD_LOW_DOWN : LeekClip.GUARD_DOWN);
        } else if (ours) {
            pose.stop(p, null);
        }
        off(p, st);
    }

    private void off(Player p, State st) {
        st.since = -1;
        st.clip = null;
        st.ward.forEach(ScytheFx.Drawn::end);
        st.ward = List.of();
        if (p != null) slow(p, false);
    }

    private void tick() {
        int now = Bukkit.getCurrentTick();
        for (var it = states.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            State st = e.getValue();
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null) {
                off(null, st);
                it.remove();
                continue;
            }
            if (st.held && (now - st.heardAt > SILENT || !ready(p))) st.held = false;
            boolean can = can(p, st, now), want = can && (st.held || now < st.until);
            if (!want) {
                if (st.since >= 0) lower(p, st, can);
                if (!st.held && now >= st.brokenUntil && now >= st.until) it.remove();
                continue;
            }
            if (st.since < 0) raise(p, st, now);
            else next(p, st, now);
            slow(p, !p.isSneaking());                         // crouching he is slow enough
            ward(p, st, now);
        }
    }

    /** His body: up, holding it, going down behind it and up again. */
    private void next(Player p, State st, int now) {
        if (LeekPose.flat(p)) {
            LeekClip on = pose.playing(p);
            if (on != null && on.guards()) pose.stop(p, null);
            st.clip = null;
            return;
        }
        boolean low = pose.low(p);
        LeekClip was = st.clip, on = pose.playing(p);
        boolean over = was != null && !was.loop && now - st.clipAt >= was.ticks;
        LeekClip next = on != null && !on.guards() && was != null ? low ? LeekClip.GUARD_LOW : LeekClip.GUARD   // something else came between
                : GuardRule.next(was, over, low, pose.moving(p));
        if (next != was || on != next) play(p, st, next, now);
    }

    private void play(Player p, State st, LeekClip clip, int now) {
        st.clip = clip;
        st.clipAt = now;
        pose.play(p, clip);
    }

    private void slow(Player p, boolean on) {
        AttributeInstance a = p.getAttribute(Attribute.MOVEMENT_SPEED);
        if (a == null || on == (a.getModifier(SLOW) != null)) return;
        if (on) a.addTransientModifier(new AttributeModifier(SLOW, s.speed() - 1, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        else a.removeModifier(SLOW);
    }

    /** A shimmer before the leek, for whoever cannot see him hold it up: Java without our mod, and everyone while he lies or flies. */
    private void ward(Player p, State st, int now) {
        int round = fx.ticks(WARD);
        if (now - st.wardAt < round) return;
        st.wardAt = now;
        Predicate<Player> blind = v -> fx.java().test(v) && !ClientChannel.hasGuard(v) || LeekPose.flat(p);
        java.util.function.Supplier<Location> at = () -> {
            Location l = p.getLocation();
            l.setPitch(0);
            return l;
        };
        st.ward = List.of(fx.follow(WARD, at, ScytheFx.except(p).and(blind), round, p), fx.follow(WARD + "_me", at, ScytheFx.only(p).and(blind), round, p));
    }

    // ------------------------------------------------------------------------------------------------ what it stops

    /** Would the guard stop this, whatever hit him? Same rules as a shield's. */
    boolean stops(Player p, EntityDamageEvent event) {
        if (!up(p) || event.getDamage() <= 0) return false;
        DamageSource source = event.getDamageSource();
        if (DamageTypeTags.BYPASSES_SHIELD.isTagged(source.getDamageType())) return false;
        if (source.getDirectEntity() instanceof AbstractArrow a && a.getPierceLevel() > 0) return false;
        Location from = source.getSourceLocation();
        if (from == null || from.getWorld() != null && from.getWorld() != p.getWorld()) return false;
        Location l = p.getLocation();
        return GuardRule.covers(l.getYaw(), from.getX() - l.getX(), from.getZ() - l.getZ(), s.angle());
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p) || !states.containsKey(p.getUniqueId()) || !stops(p, event)) return;
        event.setCancelled(true);
        blocked++;
        State st = of(p);
        int now = Bukkit.getCurrentTick();
        fx.on(p, "leek_block", true);
        p.getWorld().playSound(p.getLocation(), "item.shield.block", 1f, 1.1f);
        p.getWorld().playSound(p.getLocation(), "block.note_block.chime", 0.5f, 1.39f);
        boolean melee = event.getDamageSource().getDirectEntity() instanceof LivingEntity && !event.getDamageSource().isIndirect();
        float broken = 0;
        if (melee) {
            LivingEntity by = (LivingEntity) event.getDamageSource().getDirectEntity();
            Location l = p.getLocation(), b = by.getLocation();
            by.knockback(0.5, l.getX() - b.getX(), l.getZ() - b.getZ());     // as a shield throws him back
            broken = disables(by);
        }
        if (broken > 0) {
            st.held = false;
            st.until = now;
            st.brokenUntil = now + Math.round(broken * 20);
            lower(p, st, true);
            p.getWorld().playSound(p.getLocation(), "item.shield.break", 0.8f, 1f);
            p.sendActionBar(Component.text("Guard: " + Math.round(broken) + " s", TURQUOISE));
        } else if (LeekPose.free(p)) {
            play(p, st, pose.low(p) ? LeekClip.GUARD_LOW_HIT : LeekClip.GUARD_HIT, now);
        }
    }

    /** Seconds a hit of this one puts a shield out of action: what its weapon says (axes 5), and the Warden's bare fists. */
    static float disables(LivingEntity by) {
        if (by instanceof Warden) return 5;
        ItemStack hand = by.getEquipment() == null ? null : by.getEquipment().getItemInMainHand();
        var weapon = hand == null || hand.isEmpty() ? null : hand.getData(DataComponentTypes.WEAPON);
        return weapon == null ? 0 : weapon.disableBlockingForSeconds();
    }

    // ------------------------------------------------------------------------------------------------ nothing stays behind

    private void forget(Player p) {
        State st = states.remove(p.getUniqueId());
        if (st == null) return;
        if (st.since >= 0) lower(p, st, false);
        slow(p, false);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        forget(event.getPlayer());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        forget(event.getEntity());
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent event) {
        forget(event.getPlayer());
    }

    public void clear() {
        for (UUID id : List.copyOf(states.keySet())) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) forget(p);
        }
        states.clear();
    }

    /** For the checks. */
    long blocked() {
        return blocked;
    }

    /** For the checks: nothing of a guard is left on him. */
    boolean idle(Player p) {
        AttributeInstance a = p.getAttribute(Attribute.MOVEMENT_SPEED);
        State st = states.get(p.getUniqueId());
        return (st == null || st.since < 0 && st.ward.isEmpty()) && (a == null || a.getModifier(SLOW) == null);
    }

    /** For the checks: how long it is still out of action, ticks. */
    int broken(Player p) {
        State st = states.get(p.getUniqueId());
        return st == null ? 0 : Math.max(0, st.brokenUntil - Bukkit.getCurrentTick());
    }
}
