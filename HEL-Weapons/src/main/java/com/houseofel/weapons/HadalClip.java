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

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * Kyle's Hadal Knell, third-person body clips (Kyle 2026-12-24, Heavy Bash first). They contain the held anchor, begin and
 * end in the carry pose, and exist twice: whole body, and {@code _walk} without legs for when his own legs are busy.
 * Java plays them in the client mod (0.4.2+, hadal_knell.json), Bedrock from the pack (1.0.58+).
 * <p>
 * One entry per player says which clip is on and since when; "off" is only ever sent for that entry, so a late "off"
 * cannot cut the clip that came after it.
 */
public final class HadalClip implements Listener {
    /** Every clip so far is this long; the last frame is the carry pose. */
    public static final int TICKS = 30;
    private static final String READY = "hadal_ready";

    private static final class On {
        final Player p;
        final long since;

        On(Player p, long since) {
            this.p = p;
            this.since = since;
        }
    }

    private final Plugin plugin;
    private final Predicate<Player> inHand, otherClips;
    private final ClientChannel channel;
    private final Map<UUID, On> on = new HashMap<>();
    private final Map<UUID, Location[]> spots = new HashMap<>();
    private long ticks;
    /** Self-test: hears every clip and "off" as it is sent. */
    BiConsumer<Player, String> heard = (p, clip) -> { };

    /** {@code otherClips}: now holds a weapon whose own clip replaces ours (the scythe). */
    public HadalClip(Plugin plugin, Predicate<Player> inHand, Predicate<Player> otherClips, ClientChannel channel) {
        this.plugin = plugin;
        this.inHand = inHand;
        this.otherClips = otherClips;
        this.channel = channel;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    public boolean on(Player p) {
        return on.containsKey(p.getUniqueId());
    }

    /** Plays {@code clip} (or its _walk version) on him now, from its first frame. */
    public void play(Player p, String clip) {
        if (flat(p)) return;                                 // these are standing poses
        if (on.put(p.getUniqueId(), new On(p, ticks)) != null) BedrockFx.tpClip(p, "off");   // Bedrock: the same clip again, from the start
        String name = legsBusy(p) ? clip + "_walk" : clip;
        heard.accept(p, name);
        BedrockFx.tpClip(p, name);
        channel.anim(p, name);
    }

    /** Ends his clip at once, if one is on. */
    public void off(Player p) {
        if (on.remove(p.getUniqueId()) == null) return;
        heard.accept(p, "off");
        BedrockFx.tpClip(p, "off");
        channel.anim(p, "off");
    }

    private static boolean flat(Player p) {
        return p.isSwimming() || p.isGliding() || p.isSleeping() || p.isDead();
    }

    /** He really moves (his position, or the keys he holds), or his legs are bent: the clip leaves them alone. */
    private boolean legsBusy(Player p) {
        if (p.isSneaking() || p.isInsideVehicle() || p.isFlying()) return true;
        Input keys = p.getCurrentInput();
        if (keys.isForward() != keys.isBackward() || keys.isLeft() != keys.isRight()) return true;
        Location[] was = spots.get(p.getUniqueId());
        Location l = p.getLocation();
        return was != null && was[0] != null && moved(was[0].getX() - l.getX(), was[0].getZ() - l.getZ(), was[0].getWorld() == l.getWorld());
    }

    /** Over the last two ticks. Sneaking is 0.13, walking 0.43; a push or a settling step is less. */
    static boolean moved(double dx, double dz, boolean sameWorld) {
        return sameWorld && dx * dx + dz * dz > 0.08 * 0.08;
    }

    private void tick() {
        ticks++;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (inHand.test(p)) spot(p);
            else spots.remove(p.getUniqueId());
        }
        for (Iterator<On> it = on.values().iterator(); it.hasNext(); ) {
            On o = it.next();
            boolean over = ticks - o.since >= TICKS || flat(o.p), away = !inHand.test(o.p);
            if (!over && !away) continue;
            it.remove();
            if (away && otherClips.test(o.p)) continue;      // the other weapon's clip has replaced it, or is about to
            heard.accept(o.p, "off");
            BedrockFx.tpClip(o.p, "off");
            channel.anim(o.p, "off");
        }
    }

    /** Remembers where he was two ticks ago ([0]) and one ([1]). */
    void spot(Player p) {
        Location[] was = spots.computeIfAbsent(p.getUniqueId(), k -> new Location[2]);
        was[0] = was[1];
        was[1] = p.getLocation();
    }

    // ------------------------------------------------------------------ what cuts it (a throw's start: HadalKnell.input)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSwitch(PlayerItemHeldEvent event) {
        off(event.getPlayer());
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
        spots.remove(event.getPlayer().getUniqueId());
    }

    /**
     * Tells his mod, once, that this server plays the bash as a clip: it then leaves its own older heave out from the
     * first click on (that one starts with the click, a ping before the clip). Entity -1 is nobody, so older mods skip it.
     */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) channel.send(p, ClientChannel.animBytes(-1, READY));
        }, 20L);
    }
}
