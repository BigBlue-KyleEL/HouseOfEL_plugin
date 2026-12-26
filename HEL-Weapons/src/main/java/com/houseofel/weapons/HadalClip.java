package com.houseofel.weapons;

import com.houseofel.weapons.fx.BedrockFx;
import com.houseofel.weapons.fx.ClientChannel;
import org.bukkit.Bukkit;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * Kyle's Hadal Knell from outside (Kyle 2026-12-24): which of his body clips ({@link HadalMoves}) everyone sees on him, and on
 * the friends who hold his chain. The skills only say what happens; none of this changes what they do.
 * <ul>
 *   <li>{@link #play}: a clip from its first tick, now. {@link #keep}: shown for as long as it is asked for every tick.
 *       {@link #rest}: only if nothing else is on.</li>
 *   <li>Between the clips he carries the anchor (or the chain): on Java the client mod does that by itself, following his
 *       steps (0.4.5+), for Bedrock the carry clips are sent from here.</li>
 *   <li>Mods from before 0.4.5 only know the Heavy Bash.</li>
 *   <li>A direction and a tilt go along with some clips: by name to Java ({@code hadal_tow_fly@250,20}), as one number on
 *       the player to Bedrock ({@link #mark}).</li>
 * </ul>
 * One entry per player says which clip is on; "off" is only ever sent for that entry, so a late "off" cannot cut the clip
 * that came after it.
 */
public final class HadalClip implements Listener {
    private static final String READY = "hadal_ready", CARRY = "hadal_carry";
    /** A clip that loops or holds is sent again this often, for those who have only now come near. */
    private static final int AGAIN = 40;
    /** Standing still this long, he sets the anchor down and leans on it. */
    private static final int SETTLE = 30;
    /** The last pose stays a moment, the next clip is about to come. */
    private static final Map<String, Integer> LINGER = Map.of("swing", 3, "tear_loose", 8);

    /** Pulling does not cut these short. */
    static final String[] FIRST = {"bell_plant", "bell_call", "maw_open", "maw_slam"};

    private static final class On {
        final Player p;
        HadalMoves.Clip clip;
        String asked;
        /** Began in, last asked for in (-1 = nobody has to ask), last sent in: ticks. */
        int since, fed, sent;
        /** Java: last sent in, and the direction that was in it. */
        int told;
        long toldWay;
        double way, tilt;
        boolean upright;

        On(Player p) {
            this.p = p;
        }
    }

    /** What a Bedrock player sees him carry it like. */
    private static final class Carry {
        HadalMoves.Clip clip;
        int held, since, sent;
    }

    /** Where he was one and two ticks ago; ticks since he last moved. */
    private static final class Spot {
        Location one, two;
        int still;
    }

    private final Plugin plugin;
    private final Predicate<Player> holds, inHand, otherClips;
    private final ClientChannel channel;
    private final Map<UUID, On> on = new HashMap<>();
    private final Map<UUID, Carry> carries = new HashMap<>();
    private final Map<UUID, Spot> spots = new HashMap<>();
    /** Let go in the air: his boots will touch down soon. */
    private final Map<UUID, Integer> falls = new HashMap<>();
    /** A friend's own weapon: its last quiet pose on Bedrock, and when it last did something. */
    private final Map<UUID, String> under = new HashMap<>();
    private final Map<UUID, Integer> busy = new HashMap<>();
    /** The number on the player is taken back a little after its clip, while that fades. */
    private final Map<UUID, Integer> unmark = new HashMap<>();
    private final Map<UUID, Integer> marks = new HashMap<>();
    private int ticks;
    /** Self-test: hears every clip and "off" as it is sent. */
    BiConsumer<Player, String> heard = (p, clip) -> { };
    /** He is in the middle of a skill of his own weapon (ducky's leek): no friend's pose on the chain over that. */
    Predicate<Player> skill = p -> false;

    /** {@code otherClips}: now holds a weapon whose own clip replaces ours (the scythe). */
    public HadalClip(Plugin plugin, Predicate<Player> holds, Predicate<Player> inHand, Predicate<Player> otherClips, ClientChannel channel) {
        this.plugin = plugin;
        this.holds = holds;
        this.inHand = inHand;
        this.otherClips = otherClips;
        this.channel = channel;
        BedrockFx.clipGate = this::others;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    // ------------------------------------------------------------------ what the skills ask for

    /** One of our clips is on him. */
    public boolean on(Player p) {
        return on.containsKey(p.getUniqueId());
    }

    /** Which one; null = none. */
    String current(Player p) {
        On o = on.get(p.getUniqueId());
        return o == null ? null : o.clip.name();
    }

    /** ... and he does nothing else than that (or nothing at all). */
    boolean idle(Player p, String... but) {
        String c = current(p);
        return c == null || List.of(but).contains(c);
    }

    /** Ticks the current clip runs. */
    int time(Player p) {
        On o = on.get(p.getUniqueId());
        return o == null ? 0 : ticks - o.since;
    }

    void play(Player p, String name) {
        play(p, name, Double.NaN);
    }

    /** ... turned to the yaw {@code way} (the clips that face something). */
    void play(Player p, String name, double way) {
        if (!may(p, name)) return;
        falls.remove(p.getUniqueId());
        start(p, name, way, 0, -1);
    }

    void keep(Player p, String name) {
        keep(p, name, Double.NaN, 0);
    }

    void keep(Player p, String name, double way, double tilt) {
        On o = on.get(p.getUniqueId());
        if (o != null && (o.asked.equals(name) || o.clip.name().equals(name))) {   // also what it has run on into by itself
            o.asked = name;
            o.fed = ticks;
            steer(o, way, tilt);
        } else if (may(p, name) && !(name.startsWith("strain") && o != null && !idle(p) && idle(p, FIRST))) {
            falls.remove(p.getUniqueId());
            start(p, name, way, tilt, ticks);
        }
    }

    /** Only while nothing else is on; @return whether it is now. */
    boolean rest(Player p, String name, double way) {
        if (idle(p)) play(p, name, way);
        return name.equals(current(p));
    }

    /** He was let go of in the air after a tow: braced until his boots touch. */
    void fall(Player p) {
        if (may(p, "tow_brace")) falls.put(p.getUniqueId(), ticks);
    }

    /** Ends his clip at once, if one is on. */
    public void off(Player p) {
        falls.remove(p.getUniqueId());
        On o = on.remove(p.getUniqueId());
        if (o != null) end(o);                               // it is off the list, so the gate below lets the old pose back in
    }

    private boolean may(Player p, String name) {
        if (flat(p)) return false;                           // these are standing poses
        if (!name.startsWith("mate_")) return holds.test(p);
        return !skill.test(p) && ticks - busy.getOrDefault(p.getUniqueId(), -100) > 30;
    }

    // ------------------------------------------------------------------ sending

    private void start(Player p, String name, double way, double tilt, int fed) {
        if (name.equals("heavy_bash") && legsBusy(p)) name = "heavy_bash_walk";
        On o = on.get(p.getUniqueId()), was = o;
        if (o == null) on.put(p.getUniqueId(), o = new On(p));
        else if (o.clip.name().equals(name)) BedrockFx.tpClip(p, "off");   // Bedrock: the same clip again, from the start
        boolean bash = was != null && was.clip.name().startsWith("heavy_bash");
        o.asked = name.equals("heavy_bash_walk") ? "heavy_bash" : name;
        o.clip = HadalMoves.get(name);
        o.since = ticks;
        o.fed = fed;
        o.way = way;
        o.tilt = tilt;
        show(o, bash);
    }

    private void show(On o, boolean oldBash) {
        o.sent = ticks;
        String name = "hadal_" + o.clip.name();
        heard.accept(o.p, name);
        mark(o);
        BedrockFx.tpClip(o.p, name, o.clip.fade());
        java(o, oldBash);
        upright(o, o.clip.legs() == HadalMoves.ALWAYS && o.p.isSneaking());
    }

    private void java(On o, boolean oldBash) {
        o.told = ticks;
        o.toldWay = Math.round(o.way);
        String name = "hadal_" + o.clip.name(), full = name;
        if (o.clip.faces() && !Double.isNaN(o.way)) {
            full += "@" + Math.round(o.way);
            if (o.tilt != 0) full += "," + Math.round(o.tilt);
        }
        channel.hadal(o.p, full, name.startsWith("hadal_heavy_bash") ? name : oldBash ? "off" : null);
    }

    private void end(On o) {
        heard.accept(o.p, "off");
        channel.hadal(o.p, "hadal_off", o.clip.name().startsWith("heavy_bash") ? "off" : null);
        upright(o, false);
        UUID id = o.p.getUniqueId();
        if (o.clip.name().startsWith("mate_")) BedrockFx.tpClip(o.p, under.getOrDefault(id, "off"));
        else {
            Spot s = spots.get(id);
            if (s != null && !o.clip.name().equals("lightning")) s.still = 0;   // from a fight he stands ready, he does not lean yet
            Carry c = carries.get(id);
            boolean carried = c != null && c.held > 5 && holds.test(o.p) && !flat(o.p);   // that pose comes right after
            if (!carried && !otherClips.test(o.p)) BedrockFx.tpClip(o.p, "off");   // else the other weapon's clip has replaced it, or is about to
        }
        if (marks.containsKey(id)) unmark.put(id, ticks + 5);
    }

    /** Bedrock: direction and tilt as one number, in steps of 5 degrees. 0 = none. */
    static int mark(double way, double tilt) {
        return Double.isNaN(way) ? 0 : 1 + Math.floorMod(Math.round(way / 5), 72) + 72 * (Math.clamp(Math.round(tilt / 5), -12, 24) + 12);
    }

    private void mark(On o) {
        UUID id = o.p.getUniqueId();
        if (otherClips.test(o.p)) return;                    // the scythe reads that number too
        if (!o.clip.faces()) {
            if (marks.containsKey(id)) unmark.putIfAbsent(id, ticks + 5);
            return;
        }
        unmark.remove(id);
        int m = mark(o.way, o.tilt);
        if (Integer.valueOf(m).equals(marks.put(id, m))) return;
        BedrockFx.mark(o.p, m);
    }

    /** Follows a new direction, not faster than a man turns. */
    private void steer(On o, double way, double tilt) {
        if (Double.isNaN(way) || !o.clip.faces()) return;
        double was = o.way, lean = o.tilt;
        boolean boat = o.clip.name().startsWith("boat_");    // he turns with the anchor he sits on, and that turns as fast as he looks
        o.way = Double.isNaN(was) ? way : HadalMoves.wrap(was + Math.clamp(HadalMoves.wrap(way - was), boat ? -70 : -20, boat ? 70 : 20));
        o.tilt = lean + Math.clamp(tilt - lean, -10, 10);
        if (mark(o.way, o.tilt) != mark(was, lean)) mark(o);
        else if (!boat || Math.round(o.way) == o.toldWay) return;   // his legs lie along the shank: Java gets every degree
        java(o, false);
    }

    /** Clips with legs of their own are shown standing up while he holds the sneak key. */
    private void upright(On o, boolean want) {
        if (o.upright == want) return;
        o.upright = want;
        if (want) BedrockFx.showSneak(o.p, false);
        else if (o.p.isSneaking()) BedrockFx.showSneak(o.p, true);
    }

    /**
     * Another weapon wants to pose a Bedrock player. A friend on the chain keeps our clip as long as that is only a quiet pose;
     * the moment they fight, ours goes. @return whether it may.
     */
    private boolean others(Player p, String clip) {
        if (clip.startsWith("hadal_")) return true;
        UUID id = p.getUniqueId();
        boolean quiet = clip.startsWith("nara_") ? StaffPose.quiet(clip) : clip.startsWith("kyuti_") ? WindPose.quiet(clip) : clip.equals("off") || clip.equals("ducky_off") || clip.startsWith("ducky_") && clip.contains("_walk") || clip.contains("idle") || clip.contains("ready") || clip.contains("run") || clip.contains("sheathe");
        On o = on.get(id);
        boolean mate = o != null && o.clip.name().startsWith("mate_");
        if ((clip.equals("off") || clip.equals("ducky_off")) && !mate) under.remove(id);
        else if (quiet && !holds.test(p)) under.put(id, clip);
        if (!quiet) {
            busy.put(id, ticks);
            if (mate) {
                on.remove(id);
                upright(o, false);
                heard.accept(p, "off");
                channel.hadal(p, "hadal_off", null);
            }
            return true;
        }
        return !mate;
    }

    // ------------------------------------------------------------------ what he does

    private static boolean flat(Player p) {
        return p.isSwimming() || p.isGliding() || p.isSleeping() || p.isDead();
    }

    /** He really moves (his position, or the keys he holds), or his legs are bent: the clip leaves them alone. */
    private boolean legsBusy(Player p) {
        return p.isSneaking() || p.isInsideVehicle() || p.isFlying() || walks(p);
    }

    boolean walks(Player p) {
        Input keys = p.getCurrentInput();
        if (keys.isForward() != keys.isBackward() || keys.isLeft() != keys.isRight()) return true;
        Spot s = spots.get(p.getUniqueId());
        Location l = p.getLocation();
        return s != null && s.two != null && moved(s.two.getX() - l.getX(), s.two.getZ() - l.getZ(), s.two.getWorld() == l.getWorld());
    }

    /** He has stood still for this many ticks. */
    int still(Player p) {
        Spot s = spots.get(p.getUniqueId());
        return s == null ? 0 : s.still;
    }

    /** Over the last two ticks. Sneaking is 0.13, walking 0.43; a push or a settling step is less. */
    static boolean moved(double dx, double dz, boolean sameWorld) {
        return sameWorld && dx * dx + dz * dz > 0.08 * 0.08;
    }

    /** Where he was, tick by tick. */
    void spot(Player p) {
        Spot s = spots.computeIfAbsent(p.getUniqueId(), k -> new Spot());
        s.still = walks(p) ? 0 : s.still + 1;
        s.two = s.one;
        s.one = p.getLocation();
    }

    /** The yaw his body is shown at now. */
    double yaw(Player p) {
        On o = on.get(p.getUniqueId());
        return p.getBodyYaw() + (o == null ? 0 : HadalMoves.turn(o.clip, ticks - o.since, o.way, p.getBodyYaw()));
    }

    /** His right fist, where the chain ends. */
    Vector fist(Player p) {
        On o = on.get(p.getUniqueId());
        Vector feet = p.getLocation().toVector();
        if (o != null) return feet.add(HadalMoves.fist(o.clip, ticks - o.since, o.way, o.tilt, p.getBodyYaw()));
        return feet.add(HadalMoves.fist(HadalMoves.get("chain_idle"), 0, Double.NaN, 0, p.getBodyYaw()));
    }

    // ------------------------------------------------------------------ every tick

    private void tick() {
        ticks++;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (holds.test(p) || on(p)) spot(p);
            else spots.remove(p.getUniqueId());
        }
        for (var it = falls.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            On o = on.get(e.getKey());
            if (o == null || !o.clip.name().startsWith("tow_") || ticks - e.getValue() > 80 || flat(o.p)) {
                it.remove();
                continue;
            }
            if (((org.bukkit.entity.Entity) o.p).isOnGround()) {
                it.remove();
                start(o.p, "tow_land", o.way, 0, -1);
            } else if (o.clip.name().equals("tow_brace")) o.fed = ticks;
            else start(o.p, "tow_brace", o.way, 0, ticks);
        }
        for (On o : List.copyOf(on.values())) {
            if (on.get(o.p.getUniqueId()) == o && !goesOn(o)) {
                on.remove(o.p.getUniqueId());
                end(o);
            }
        }
        for (Player p : Bukkit.getOnlinePlayers()) carry(p);
        unmark.entrySet().removeIf(e -> {
            if (ticks < e.getValue()) return false;
            Player p = Bukkit.getPlayer(e.getKey());
            if (marks.remove(e.getKey()) != null && p != null && !otherClips.test(p)) BedrockFx.mark(p, 0);
            return true;
        });
    }

    private boolean goesOn(On o) {
        HadalMoves.Clip c = o.clip;
        int t = ticks - o.since;
        if (flat(o.p) || o.fed >= 0 && ticks - o.fed > 2) return false;
        if (!c.name().startsWith("mate_") && !(c.held() && !c.name().startsWith("maw_") ? inHand : holds).test(o.p)) return false;
        String then = HadalMoves.THEN.get(c.name());
        if (c.plays() != HadalMoves.LOOP && t >= c.ticks() && then != null) {
            o.clip = HadalMoves.get(then);
            o.since = ticks;
            show(o, false);
            return true;
        }
        if (c.plays() == HadalMoves.ONCE && t >= c.ticks() + LINGER.getOrDefault(c.name(), 0)) return false;
        if (c.free() >= 0 && t >= c.free() && walks(o.p)) return false;   // his own step ends the quiet rest of it
        upright(o, c.legs() == HadalMoves.ALWAYS && o.p.isSneaking());
        if (c.plays() == HadalMoves.ONCE || ticks - o.sent < AGAIN) return true;
        if (c.plays() == HadalMoves.LOOP && t % c.ticks() == 0) {   // Bedrock starts it over: only where it does anyway
            o.sent = ticks;
            BedrockFx.tpClip(o.p, "hadal_" + c.name(), c.fade());
            java(o, false);
        } else if (c.plays() == HadalMoves.HOLD || ticks - o.told >= AGAIN) {   // a long loop too: the mod lets go of one it hears nothing of for 100 ticks
            if (c.plays() == HadalMoves.HOLD) o.sent = ticks;
            java(o, false);
        }
        return true;
    }

    /** Nothing else going on: Bedrock players see him stand, lean on it, walk and run with it. */
    private void carry(Player p) {
        UUID id = p.getUniqueId();
        Carry c = carries.get(id);
        if (!holds.test(p)) {
            if (c == null) return;
            carries.remove(id);
            if (c.clip != null && !on(p) && !otherClips.test(p)) BedrockFx.tpClip(p, "off");
            return;
        }
        if (c == null) carries.put(id, c = new Carry());
        // a few ticks after he takes it out: another weapon's "off" must not land on top
        if (++c.held <= 5 || on(p)) {
            c.clip = null;
            return;
        }
        if (flat(p)) {
            if (c.clip != null) BedrockFx.tpClip(p, "off");
            c.clip = null;
            return;
        }
        String was = c.clip == null ? "" : c.clip.name(), want;
        boolean walks = walks(p) && !p.isInsideVehicle();
        if (!inHand.test(p)) want = walks ? "chain_walk" : "chain_idle";
        else if (walks) {
            boolean tips = was.equals("idle") || was.equals("tip") && ticks - c.since < 20;
            want = tips ? "tip" : p.isSprinting() ? "run" : "walk";
        } else want = still(p) > SETTLE && !legsBusy(p) && ((org.bukkit.entity.Entity) p).isOnGround() && !p.isInWater() ? "idle" : "ready";
        if (!want.equals(was)) {
            c.clip = HadalMoves.get(want);
            c.since = ticks;
        } else if (c.clip.plays() != HadalMoves.LOOP || ticks - c.sent < AGAIN || (ticks - c.since) % c.clip.ticks() != 0) return;
        c.sent = ticks;
        BedrockFx.tpClip(p, "hadal_" + want, c.clip.fade());
    }

    // ------------------------------------------------------------------ what cuts it (a throw's start: HadalKnell.input)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSwitch(PlayerItemHeldEvent event) {
        String c = current(event.getPlayer());
        if (c != null && !c.startsWith("mate_")) off(event.getPlayer());
    }

    /** F and sneak + F (bell, Kraken's Maw). Both cancel the event, so cancelled ones count. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onF(PlayerSwapHandItemsEvent event) {
        off(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        off(event.getEntity());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        String c = current(event.getPlayer());
        if (c != null && c.startsWith("boat_") && event.getFrom().getWorld() == event.getTo().getWorld()
                && event.getFrom().distanceSquared(event.getTo()) < 4) return;   // the anchor boat sails by moving its seat, tick by tick
        off(event.getPlayer());
        spots.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent event) {
        off(event.getPlayer());
        spots.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        off(event.getPlayer());
        UUID id = event.getPlayer().getUniqueId();
        spots.remove(id);
        carries.remove(id);
        under.remove(id);
        busy.remove(id);
        unmark.remove(id);
        marks.remove(id);
    }

    /**
     * Tells his mod, once, that this server plays the clips: it then leaves its own older heave out from the first click on
     * (that one starts with the click, a ping before the clip), and from 0.4.5 on carries the anchor the new way. Entity -1
     * is nobody, so older mods skip it.
     */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) greet(p);
        }, 20L);
    }

    /** ... and whenever his mod says it is there: a slow join took longer than that second (2026-12-24, my test client). */
    @EventHandler
    public void onMod(org.bukkit.event.player.PlayerRegisterChannelEvent event) {
        if (!event.getChannel().equals(ClientChannel.CHANNEL) && !event.getChannel().equals(ClientChannel.HADAL_V2)) return;
        Player p = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) greet(p);
        }, 2L);
    }

    private void greet(Player p) {
        channel.send(p, ClientChannel.animBytes(-1, READY));
        channel.send(p, ClientChannel.animBytes(-1, CARRY));
    }
}
