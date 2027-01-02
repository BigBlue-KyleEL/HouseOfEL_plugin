package com.houseofel.weapons;

import com.houseofel.weapons.engine.Rocket;
import com.houseofel.weapons.engine.Rocket.Medium;
import com.houseofel.weapons.engine.Track;
import com.houseofel.weapons.fx.Shove;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * What a note's recoil does to ducky (Kyle 2027-01-02). On the ground as before: firing down lifts him, firing at a close wall
 * throws him back; only he now keeps the speed he walks or sprints with. In mid-air every shot pushes him the other way from where
 * it goes, and the pushes add up: rocket flight, up to {@code top-speed} times an elytra with rockets.
 * <p>
 * Java gets each push as something to add to his own speed ({@link Shove}), a third of it every tick until the next shot, so it
 * is even. Bedrock only knows "this is your speed now", so it gets the sum, once a shot; {@link Rocket} works out what he has.
 */
public final class LeekFlight implements Listener {
    public static final int NONE = 0, LIFTED = 1, PUSHED = 2;

    public record Settings(double downPitch, double lift, double maxLift, double wallRange, double wallPush,
                           boolean flight, double elytra, double factor, double push, double fullPush, double fluid) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getDouble("jetpack.min-pitch", 60), c.getDouble("jetpack.lift", 0.39), c.getDouble("jetpack.max-vertical-speed", 0.78),
                    c.getDouble("recoil.wall-range", 3.9), c.getDouble("recoil.push", 0.39),
                    c.getBoolean("flight.enabled", true), c.getDouble("flight.elytra-speed", 33.65) / 20, c.getDouble("flight.top-speed", 1.39),
                    c.getDouble("flight.push", 0.39), c.getDouble("flight.full-push", 0.68), c.getDouble("flight.in-water", 0.39));
        }

        double cap() {
            return elytra * factor;
        }
    }

    /** Ticks between two shots: a push lasts that long. */
    private static final int BURN = 3;
    /** Shots in a row until the push is at its full strength. */
    private static final int BUILD = 3;
    private static final int IN_A_ROW = 8;
    private static final int OLDEST = 12;
    /** In the air and not a step for so long: his game hangs, no more pushes until it goes on. */
    private static final int HANGS = 10;

    private record Sent(int tick, Vector by) {
    }

    private static final class State {
        Vector step = new Vector();
        int stepped = -100, shot = -100, lifted = -100, hurt = -100, row;
        final List<Sent> sent = new ArrayList<>();
        /** What is left to burn: each is given once a tick. */
        final List<Vector[]> burn = new ArrayList<>();
        /** Bedrock: the speed he should have. */
        final Track track = new Track();
    }

    private final Settings s;
    private final Predicate<Player> bedrock;
    /** He still holds the leek in Leek Mode. */
    private final Predicate<Player> armed;
    private final Map<UUID, State> states = new HashMap<>();
    /** Set by HELWeapons: he holds on to Hadal's chain. In the air his shots then leave him where he is, else they would tear him off it. */
    Predicate<Player> holdsOn = p -> false;

    public LeekFlight(Plugin plugin, Settings settings, Predicate<Player> bedrock, Predicate<Player> armed) {
        this.s = settings;
        this.bedrock = bedrock;
        this.armed = armed;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    public Settings settings() {
        return s;
    }

    /** A note leaves the leek along {@code dir}. @return what it did, for the looks */
    int shot(Player p, Vector dir) {
        return shot(p, dir, false);
    }

    /** {@code behind}: out of the stance, away from where he looks; that pushes him on the ground too. */
    int shot(Player p, Vector dir, boolean behind) {
        if (p.isInsideVehicle()) return NONE;
        int now = Bukkit.getCurrentTick();
        State st = states.computeIfAbsent(p.getUniqueId(), k -> new State());
        st.row = now - st.shot <= IN_A_ROW ? st.row + 1 : 0;
        st.shot = now;
        boolean down = -Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, dir.getY())))) >= s.downPitch() - 1e-3;
        Medium m = medium(p, st, now);
        if (m != Medium.GROUND && holdsOn.test(p)) {
            st.burn.clear();
            return NONE;
        }
        if (m == Medium.GROUND && now - st.stepped > 5) st.step = new Vector();      // he stands still: no steps come
        if (hangs(st, m, now)) return down ? LIFTED : NONE;
        Vector has = has(p, st, m, now);
        if (m == Medium.GROUND || m == Medium.WATER || m == Medium.LAVA || !s.flight()) {
            if (down) {
                Vector to = has.clone().setY(Math.min(s.maxLift(), Math.max(has.getY(), 0) + s.lift()));
                if (m == Medium.GROUND) {                       // off the ground with the speed he ran with, not with what it leaves him
                    to.setX(st.step.getX()).setZ(st.step.getZ());
                    st.lifted = now;
                }
                give(p, st, has, to, now);
                p.setFallDistance(0);
                return LIFTED;
            }
            if (behind && m == Medium.GROUND || p.getWorld().rayTraceBlocks(p.getEyeLocation(), dir, s.wallRange(), FluidCollisionMode.NEVER, true) != null) {
                Vector back = dir.clone().setY(0), to = m == Medium.GROUND ? st.step.clone().setY(has.getY()) : has.clone();
                if (back.lengthSquared() > 1e-6) {              // walking at the wall does not make it weaker
                    Vector flat = back.clone().normalize();
                    double into = to.getX() * flat.getX() + to.getZ() * flat.getZ();
                    if (into > 0 || m == Medium.GROUND) to.subtract(flat.multiply(into));
                }
                to.add(back.multiply(-s.wallPush()));
                if (m == Medium.GROUND) tell(p, st, has, to, now);   // as it has always been: every shot the whole push, not added up
                else give(p, st, has, to, now);
                return PUSHED;
            }
            if (m == Medium.GROUND || !s.flight()) return NONE;
        }
        Vector by = Rocket.recoil(dir, Rocket.power(st.row, s.push(), s.fullPush(), BUILD) * (m == Medium.WATER || m == Medium.LAVA ? s.fluid() : 1));
        double caught = down ? Math.max(0, -has.getY()) : 0;    // firing straight down has always stopped a fall at once
        if (adds(p)) {
            Vector[] parts = new Vector[BURN];
            for (int i = 0; i < BURN; i++) parts[i] = by.clone().multiply(1.0 / BURN);
            parts[0].setY(parts[0].getY() + caught);
            st.burn.add(parts);
            burn(p, st, m, now);
        } else {
            give(p, st, has, Rocket.push(has.clone().setY(has.getY() + caught), by, cap(m)), now);
        }
        p.setFallDistance(down ? 0 : (float) Math.min(p.getFallDistance(), Rocket.fallen(has.getY() + by.getY())));
        return down ? LIFTED : NONE;
    }

    /** One step that comes with a slash: only from the ground, and not off Hadal's chain. */
    void slide(Player p, Vector by) {
        int now = Bukkit.getCurrentTick();
        State st = states.computeIfAbsent(p.getUniqueId(), k -> new State());
        if (p.isInsideVehicle() || medium(p, st, now) != Medium.GROUND || holdsOn.test(p)) return;
        if (now - st.stepped > 5) st.step = new Vector();
        Vector has = has(p, st, Medium.GROUND, now);
        tell(p, st, has, st.step.clone().setY(has.getY()).add(by), now);
    }

    private static boolean hangs(State st, Medium m, int now) {
        return m == Medium.AIR && now - st.stepped > HANGS && now - st.lifted > HANGS;
    }

    /** Gliding he gets no faster than rockets would make him: a wall hurts there. */
    private double cap(Medium m) {
        return m == Medium.GLIDE ? s.elytra() : s.cap();
    }

    private boolean adds(Player p) {
        return !bedrock.test(p);
    }

    private static Medium medium(Player p, State st, int now) {
        if (p.isInLava()) return Medium.LAVA;
        if (p.isInWater()) return Medium.WATER;
        if (p.isGliding()) return Medium.GLIDE;
        // his game has not told us yet that the last shot took him off the ground
        return p.isOnGround() && now - st.lifted > age(p) + 1 ? Medium.GROUND : Medium.AIR;
    }

    /** How old, in ticks, what we know of him is by the time something reaches him. */
    private static int age(Player p) {
        return Math.max(0, Math.min(OLDEST - 2, (int) Math.round(ping(p) / 50.0)));
    }

    /** Set by HELWeapons: a Bedrock player's own ping (what Paper knows is only the way to Geyser). */
    static java.util.function.ToIntFunction<Player> PING = Player::getPing;

    private static int ping(Player p) {
        return Math.max(p.getPing(), PING.applyAsInt(p));
    }

    /** His speed at the moment something sent now reaches him. */
    private Vector has(Player p, State st, Medium m, int now) {
        // no steps: on the ground he stands still, in the air nobody does: his game hangs, and all we send arrives at once later
        int quiet = m == Medium.AIR ? HANGS : 5;
        Vector step = now - st.stepped > quiet ? new Vector() : st.step;
        int silent = Math.max(0, Math.min(quiet, now - st.stepped - 1)), age = age(p) + (step == st.step ? silent : 0);
        if (step != st.step) silent = 0;
        Vector[] sent = new Vector[age + 1];
        for (Sent x : st.sent) {
            int i = age - (now - x.tick());
            if (i >= 0) sent[i] = sent[i] == null ? x.by().clone() : sent[i].add(x.by());
        }
        double slippery = slippery(p, m);
        if (!adds(p) && m != Medium.GROUND) {
            st.track.pass(now, m, slippery);
            if (!st.track.empty()) return st.track.has(step, step == st.step ? st.stepped : now, age(p));
        }
        return Rocket.predict(step, sent, silent, m, slippery);
    }

    private static double slippery(Player p, Medium m) {
        var under = p.getLocation().subtract(0, .5, 0).getBlock().getType();
        return m == Medium.GROUND && under.isBlock() ? under.getSlipperiness() : .6;
    }

    private void give(Player p, State st, Vector has, Vector to, int now) {
        Vector by = to.clone().subtract(has);
        given = by.clone();
        if (by.lengthSquared() < 1e-8) return;
        st.sent.add(new Sent(now, by));
        if (!adds(p)) {
            if (st.track.empty() || now - st.lifted == 0) st.track.start(now, to);
            else st.track.told(to);
        }
        if (!adds(p) || !Shove.add(p, by)) p.setVelocity(to);
    }

    /** Java too: this is your speed now. */
    private void tell(Player p, State st, Vector has, Vector to, int now) {
        given = to.clone().subtract(has);
        st.sent.add(new Sent(now, given.clone()));
        if (!adds(p)) st.track.start(now, to);
        p.setVelocity(to);
    }

    private void burn(Player p, State st, Medium m, int now) {
        Vector by = new Vector();
        for (var it = st.burn.iterator(); it.hasNext(); ) {
            Vector[] parts = it.next();
            int i = 0;
            while (parts[i] == null) i++;
            by.add(parts[i]);
            parts[i] = null;
            if (i == parts.length - 1) it.remove();
        }
        Vector has = has(p, st, m, now);
        give(p, st, has, Rocket.push(has, by, cap(m)), now);
    }

    private void tick() {
        int now = Bukkit.getCurrentTick();
        for (var e : states.entrySet()) {
            State st = e.getValue();
            st.sent.removeIf(x -> now - x.tick() > OLDEST + HANGS);
            if (now - st.shot > OLDEST) st.track.clear();
            if (st.burn.isEmpty() || st.shot == now) continue;
            Player p = Bukkit.getPlayer(e.getKey());
            Medium m = p == null ? Medium.GROUND : medium(p, st, now);
            if (m == Medium.GROUND || p.isInsideVehicle() || !armed.test(p) || holdsOn.test(p)) st.burn.clear();    // landed, put the leek away, caught the chain
            else if (hangs(st, m, now)) st.burn.clear();
            else burn(p, st, m, now);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (!event.hasChangedPosition()) return;
        State st = states.computeIfAbsent(event.getPlayer().getUniqueId(), k -> new State());
        st.step = event.getTo().toVector().subtract(event.getFrom().toVector());
        st.stepped = Bukkit.getCurrentTick();
    }

    /** How long after his last shot a landing still belongs to the flight. */
    private static final int FLEW = 200;

    /**
     * A landing that hurts makes the game tell him his speed, and what the server knows is none: from full flight he stood still in
     * one tick. So he is not told, and slides out on his own like after an elytra flight.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLanding(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL) return;
        State st = states.get(event.getEntity().getUniqueId());
        if (st != null && Bukkit.getCurrentTick() - st.shot < FLEW) st.hurt = Bukkit.getCurrentTick();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTold(PlayerVelocityEvent event) {
        State st = states.get(event.getPlayer().getUniqueId());
        if (st == null || Bukkit.getCurrentTick() - st.hurt > 1) return;
        st.hurt = -100;
        Vector told = event.getVelocity();
        if (told.getX() * told.getX() + told.getZ() * told.getZ() > .01) return;             // a real knock in the same moment stays
        if (Shove.untold(event.getPlayer())) event.setCancelled(true);
        else event.setVelocity(has(event.getPlayer(), st, Medium.GROUND, Bukkit.getCurrentTick()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        states.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent event) {
        states.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        states.remove(event.getEntity().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        states.remove(event.getPlayer().getUniqueId());
    }

    /** For the checks: the last thing added to somebody's speed. */
    Vector given = new Vector();

    /** For the checks: he has just made this step. */
    void stepped(Player p, Vector step) {
        State st = states.computeIfAbsent(p.getUniqueId(), k -> new State());
        st.step = step.clone();
        st.stepped = Bukkit.getCurrentTick();
    }

    /** For the checks: nothing of a flight is left. */
    boolean idle(Player p) {
        State st = states.get(p.getUniqueId());
        return st == null || st.burn.isEmpty();
    }
}
