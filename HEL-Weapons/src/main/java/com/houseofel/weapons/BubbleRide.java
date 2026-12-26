package com.houseofel.weapons;

import com.houseofel.weapons.engine.BubbleRules;
import com.houseofel.weapons.fx.AnchorFx;
import com.houseofel.weapons.fx.BubbleFx;
import com.houseofel.weapons.fx.RideFx;
import com.houseofel.weapons.fx.WeaponFxEvent;
import org.bukkit.Bukkit;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Bubble Lift's <b>ride bubble</b> (Narashi's note 2026-12-22). While she channels the lift, a white bubble swells out of
 * the ground under her, she sits down on it and it carries her up. When she lets go she flies it like creative flight:
 * W A S D level, jump up, hold crouch down, sprint faster. It never pops by itself: a short tap of crouch gets her off
 * (or sinking onto the ground), and she floats down.
 *
 * <p>Crouch is what channels the lift, what the game itself uses to leave a seat, and "down": so the game's own leaving is
 * cancelled, the crouch from channeling counts for nothing until it was let go once, and after that short = off, long =
 * down. On
 * Bedrock crouch is no use: a client that crouched when it sat down stays crouched. There, crouching and leaving are locked
 * while she channels, and after that only its own "leave the seat" message counts ({@link #leave}). A phone has no up / down buttons in a seat: there, looking far up or down while flying forward climbs / sinks.
 */
public final class BubbleRide implements Listener {
    /** Speeds in blocks a tick. */
    public record Settings(boolean enabled, double rise, double fly, double sprint, double climb, int tapTicks) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true), c.getDouble("rise-speed", 3.5) / 20, c.getDouble("fly-speed", 10.9) / 20,
                    c.getDouble("sprint-times", 2), c.getDouble("climb-speed", 7.5) / 20, c.getInt("tap-ticks", 6));
        }
    }

    /** What she presses. forward / left: 1, 0, -1. climb: -1..1 from looking up / down (phones). */
    record Keys(int forward, int left, boolean jump, boolean crouch, boolean sprint, float yaw, double climb) {
        static final Keys NONE = of(0, 0, false, false, false);

        static Keys of(int forward, int left, boolean jump, boolean crouch, boolean sprint) {
            return new Keys(forward, left, jump, crouch, sprint, 0, 0);
        }
    }

    static final class Ride {
        final LivingEntity rider;
        final Supplier<Keys> keys;
        final RideFx fx;
        /** Where she sits; how it moves a tick. */
        final Location at;
        Vector move = new Vector();
        final double ground, top;
        /** Still being lifted (she keeps channeling, or it isn't out of the ground yet). */
        boolean lifting = true, leaving;
        long lastHeld;
        /** Crouch was let go since the channeling: from now on it means something. */
        boolean armed;
        int crouched;
        final boolean bedrock;
        /** Ticks since she let go of the lift. */
        int flown;

        Ride(LivingEntity rider, Supplier<Keys> keys, RideFx fx, Location at, double ground, double top, boolean bedrock) {
            this.bedrock = bedrock;
            this.rider = rider;
            this.keys = keys;
            this.fx = fx;
            this.at = at;
            this.ground = ground;
            this.top = top;
            this.lastHeld = System.currentTimeMillis();
        }

        private float yaw = Float.NaN;
        private double turning;
        private String look = "ride_idle";
        private int lookFor;

        /** Which of her riding clips fits how it moves now; a new one only after a few ticks, so nothing flickers. */
        String look(Keys k) {
            float now = rider.getYaw();
            turning = Float.isNaN(yaw) ? 0 : turning * 0.6 + Math.IEEEremainder(now - yaw, 360) * 0.4;
            yaw = now;
            String want = lifting ? "ride_up" : BubbleRules.rideClip(move.getX(), move.getY(), move.getZ(), k.sprint(), turning);
            lookFor = want.equals(look) ? 0 : lookFor + 1;
            if (lookFor >= 4 || lifting) {
                look = want;
                lookFor = 0;
            }
            return look;
        }
    }

    /** She sits this high over her feet's old place at the start; under her: the bubble; over her: her upper body. */
    private static final double SIT = 0.1, UNDER = RideFx.DOWN + RideFx.RADIUS, OVER = 1.3, HALF = 0.6;
    /** Bedrock: a "leave" this soon after the lift is a leftover of the crouch that channeled it. */
    static final int LEAVE_AFTER = 20;
    /** A gap in the hold shorter than this isn't letting go (= the lift's cast-grace-ms). */
    private static final long GRACE_MS = 400;

    private final Plugin plugin;
    private final Settings s;
    private final BubbleFx bubbles;
    private final AnchorFx fx;
    private final PlatformService platforms;
    private final BubbleLift lift;
    final Map<UUID, Ride> rides = new HashMap<>();

    public BubbleRide(Plugin plugin, Settings settings, BubbleFx bubbles, AnchorFx fx, PlatformService platforms, BubbleLift lift) {
        this.plugin = plugin;
        this.s = settings;
        this.bubbles = bubbles;
        this.fx = fx;
        this.platforms = platforms;
        this.lift = lift;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    private StaffPose pose;

    void pose(StaffPose pose) {
        this.pose = pose;
    }

    public boolean riding(UUID id) {
        return rides.containsKey(id);
    }

    /** She is on it and still channeling. */
    public boolean lifting(UUID id) {
        Ride r = rides.get(id);
        return r != null && r.lifting;
    }

    /** She keeps channeling. */
    void held(UUID id) {
        Ride r = rides.get(id);
        if (r != null) r.lastHeld = System.currentTimeMillis();
    }

    /** The lift begins under her. */
    void start(Player p, double top) {
        if (!s.enabled() || p.isInsideVehicle()) return;
        boolean bedrock = platforms.isBedrock(p);
        if (start(p, () -> keys(p), top, bedrock) == null) return;
        p.setSneaking(false);
        if (bedrock) unsneak(p, true);
        p.sendActionBar(net.kyori.adventure.text.Component.text(platforms.isBedrock(p)
                        ? "Let go to fly - look up / down to climb / sink - crouch to get off"
                        : "Let go to fly - jump up, hold crouch down - tap crouch to get off",
                net.kyori.adventure.text.format.TextColor.color(0xE6DCFF)));
        plugin.getLogger().info("[bubble_ride] " + p.getName() + " sits on her bubble");
    }

    private static void unsneak(Player p, boolean lock) {
        WeaponFxEvent.fire(Map.of("type", "unsneak", "target", p.getUniqueId(), "lock", lock));
    }

    private Keys keys(Player p) {
        Input in = p.getCurrentInput();
        int forward = (in.isForward() ? 1 : 0) - (in.isBackward() ? 1 : 0), left = (in.isLeft() ? 1 : 0) - (in.isRight() ? 1 : 0);
        double climb = platforms.isBedrock(p) ? forward * BubbleRules.lookClimb(p.getPitch()) : 0;
        return new Keys(forward, left, in.isJump(), in.isSneak(), in.isSprint(), p.getYaw(), climb);
    }

    /** @return null when there is no room for her and the bubble */
    Ride start(LivingEntity rider, Supplier<Keys> keys, double top, boolean bedrock) {
        Location feet = rider.getLocation();
        World w = feet.getWorld();
        Location at = feet.clone().add(0, SIT, 0);
        double x = at.getX(), z = at.getZ(), y = at.getY();
        if (blocked(w, new BoundingBox(x - 0.3, feet.getY() + 0.05, z - 0.3, x + 0.3, feet.getY() + UNDER + SIT + OVER, z + 0.3))) return null;
        RideFx look = new RideFx(fx, bubbles, plugin, at, bedrock);
        if (!look.seat().addPassenger(rider)) {
            look.remove();
            return null;
        }
        rider.removePotionEffect(PotionEffectType.LEVITATION);
        Ride r = new Ride(rider, keys, look, at, feet.getY(), Math.max(top + SIT, y), bedrock);
        rides.put(rider.getUniqueId(), r);
        if (pose != null) pose.play(rider, "ride_call");
        return r;
    }

    private void tick() {
        for (Ride r : List.copyOf(rides.values())) {
            LivingEntity e = r.rider;
            if (!e.isValid() || e.isDead() || !r.fx.seat().isValid() || e.getVehicle() != r.fx.seat()) {
                getOff(r, "seat gone");
                continue;
            }
            Keys k = r.keys.get();
            // the game's own "crouch leaves the seat" looks at this flag every tick; what she really presses is in Keys
            if (e instanceof Player p && p.isSneaking()) p.setSneaking(false);
            e.setFallDistance(0);
            if (r.lifting) rise(r);
            else {
                String off = fly(r, k);
                if (off != null) {
                    getOff(r, off);
                    continue;
                }
            }
            r.fx.tick(r.at, r.move);
            if (pose != null) pose.keep(e, r.look(k), 2);
        }
    }

    /** Channeling: straight up, to the lift's top or under a ceiling. */
    private void rise(Ride r) {
        boolean out = r.at.getY() - UNDER >= r.ground;
        boolean held = System.currentTimeMillis() - r.lastHeld <= GRACE_MS;
        if (out && !held) {
            r.lifting = false;
            if (r.rider instanceof Player p && platforms.isBedrock(p)) unsneak(p, false);   // her leave button works again
            return;
        }
        double step = Math.min(s.rise(), r.top - r.at.getY()), x = r.at.getX(), y = r.at.getY(), z = r.at.getZ();
        if (step > 0 && blocked(r.at.getWorld(), new BoundingBox(x - 0.3, y, z - 0.3, x + 0.3, y + step + OVER, z + 0.3))) step = 0;
        r.move = new Vector(0, Math.max(0, step), 0);
        r.at.add(r.move);
    }

    /** @return why she gets off, null = she stays */
    private String fly(Ride r, Keys k) {
        r.flown++;
        if (r.bedrock) {
            r.crouched = 0;   // see leave()
        } else if (!k.crouch()) {
            if (r.armed && r.crouched > 0 && r.crouched <= s.tapTicks()) return "crouch";
            r.crouched = 0;
            r.armed = true;
        } else if (r.armed) {
            r.crouched++;
        }
        boolean down = r.crouched > s.tapTicks();
        double[] way = BubbleRules.steer(k.forward(), k.left(), k.yaw());
        double speed = s.fly() * (k.sprint() ? s.sprint() : 1), climb = Math.max(-1, Math.min(1, (k.jump() ? 1 : 0) - (down ? 1 : 0) + k.climb()));
        Vector v = r.move;
        v = new Vector(BubbleRules.flySide(v.getX(), way[0] * speed), BubbleRules.flyUp(v.getY(), climb * s.climb()),
                BubbleRules.flySide(v.getZ(), way[1] * speed));
        World w = r.at.getWorld();
        double ceiling = w.getMaxHeight() + 32, floor = w.getMinHeight() + UNDER;
        if (r.at.getY() + v.getY() > ceiling || r.at.getY() + v.getY() < floor) v.setY(0);
        int steps = (int) Math.max(1, Math.ceil(v.length() / 0.4));
        Vector went = new Vector();
        boolean stuck = blocked(w, box(r.at));   // something was built into it: it may still rise out
        for (int i = 0; i < steps; i++) {
            if (move(r, 0, v.getY() / steps, 0, stuck && v.getY() > 0)) went.setY(went.getY() + v.getY() / steps);
            else {
                if (v.getY() < 0 && down) return "landed";   // set down on the ground: she steps off
                v.setY(0);
            }
            if (move(r, v.getX() / steps, 0, 0, false)) went.setX(went.getX() + v.getX() / steps);
            else v.setX(0);
            if (move(r, 0, 0, v.getZ() / steps, false)) went.setZ(went.getZ() + v.getZ() / steps);
            else v.setZ(0);
        }
        r.move = went;
        return null;
    }

    private boolean move(Ride r, double dx, double dy, double dz, boolean through) {
        if (dx == 0 && dy == 0 && dz == 0) return true;
        Location to = r.at.clone().add(dx, dy, dz);
        if (!through && (blocked(to.getWorld(), box(to)) || !to.getWorld().getWorldBorder().isInside(to))) return false;
        r.at.add(dx, dy, dz);
        return true;
    }

    /** The bubble and her on it. */
    private static BoundingBox box(Location at) {
        return new BoundingBox(at.getX() - HALF, at.getY() - UNDER + 0.05, at.getZ() - HALF, at.getX() + HALF, at.getY() + OVER, at.getZ() + HALF);
    }

    private boolean blocked(World w, BoundingBox box) {
        int x1 = floor(box.getMaxX()), y1 = floor(box.getMaxY()), z1 = floor(box.getMaxZ());
        for (int x = floor(box.getMinX()); x <= x1; x++) {
            for (int z = floor(box.getMinZ()); z <= z1; z++) {
                if (!w.isChunkLoaded(x >> 4, z >> 4)) return true;   // never loads the world for it
                for (int y = floor(box.getMinY()) - 1; y <= y1; y++) {   // -1: fences stand higher than their block
                    if (y < w.getMinHeight() || y >= w.getMaxHeight()) continue;
                    Block b = w.getBlockAt(x, y, z);
                    if (b.isPassable() || b.getType() == Material.BARRIER && lift.isRaft(b)) continue;
                    for (BoundingBox shape : b.getCollisionShape().getBoundingBoxes()) {
                        if (shape.shift(x, y, z).overlaps(box)) return true;
                    }
                }
            }
        }
        return false;
    }

    private static int floor(double d) {
        return (int) Math.floor(d);
    }

    /** The bubble pops; in the air she floats down. */
    void getOff(Ride r, String why) {
        if (rides.remove(r.rider.getUniqueId()) == null) return;
        if (r.lifting && r.rider instanceof Player p && platforms.isBedrock(p)) unsneak(p, false);
        r.leaving = true;
        r.fx.pop();
        if (!r.rider.isValid() || r.rider.isDead()) return;
        r.rider.setFallDistance(0);
        if (pose != null && !why.equals("quit") && !why.equals("plugin stop")) pose.hop(r.rider);
        r.rider.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, lift.settings().slowFallingTicks(), 0, true, false, true));
        if (r.rider instanceof Player p) plugin.getLogger().info("[bubble_ride] " + p.getName() + " got off (" + why + ")");
    }

    /** A Bedrock client asks to leave its seat (it already stands beside it on its own screen; Geyser puts it back after 1 s). */
    void leave(UUID id) {
        Ride r = rides.get(id);
        if (r == null) return;
        if (r.lifting || r.flown < LEAVE_AFTER) plugin.getLogger().info("[bubble_ride] leave ignored: " + (r.lifting ? "still lifting" : r.flown + " ticks after the lift"));
        else getOff(r, "leave button");
    }

    /** A tap shorter than a tick would never be seen by the ticking. */
    @EventHandler
    public void onInput(PlayerInputEvent event) {
        Ride r = rides.get(event.getPlayer().getUniqueId());
        if (r != null && !r.bedrock && !r.lifting && r.armed && r.crouched == 0 && event.getInput().isSneak()) r.crouched = 1;
    }

    /** Crouching must not throw her off by itself; teleports, deaths and the rest may. */
    @EventHandler(ignoreCancelled = true)
    public void onDismount(EntityDismountEvent event) {
        Ride r = rides.get(event.getEntity().getUniqueId());
        if (r != null && !r.leaving && event.isCancellable() && event.getEntity() instanceof Player p && p.isSneaking()) event.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Ride r = rides.get(event.getPlayer().getUniqueId());
        if (r != null) getOff(r, "quit");
    }

    public void clear() {
        List.copyOf(rides.values()).forEach(r -> getOff(r, "plugin stop"));
    }
}
