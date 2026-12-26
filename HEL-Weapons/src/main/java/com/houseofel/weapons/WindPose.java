package com.houseofel.weapons;

import com.houseofel.weapons.engine.StaffRings;
import com.houseofel.weapons.engine.WindMind;
import com.houseofel.weapons.fx.BedrockFx;
import com.houseofel.weapons.fx.ClientChannel;
import com.houseofel.weapons.fx.KyutiFx;
import com.houseofel.weapons.fx.ScytheFx;
import org.bukkit.Bukkit;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * What everyone sees KyutiCorgi do with the Wind Staff V2 (Kyle 2026-12-24): her 24 clips. {@link WindMind} has the rules; this
 * looks at the player and sends: animation.hel_weapons.tp.kyuti_* to Bedrock viewers (the staff in her hand reads the clip's number
 * from there), the client mod's clips to Java viewers that have them (0.5.2+). Others see a plain staff. The little winds that
 * belong to a clip and not to a skill are drawn here too.
 */
public final class WindPose implements Listener {
    private static final class Her {
        final Player p;
        final WindMind mind = new WindMind(ThreadLocalRandom.current());
        String shown;
        int held;
        boolean toggle, wakes;
        Location one, two;

        Her(Player p) {
            this.p = p;
        }
    }

    private final Predicate<Player> holds, otherClips;
    private final ClientChannel channel;
    private final KyutiFx fx;
    private final StaffRings wheels;
    private final Map<UUID, Her> hers = new HashMap<>();
    /** Self-test: hears every clip as it is sent. */
    BiConsumer<Player, String> heard = (p, clip) -> { };

    /** {@code otherClips}: something else has her body now (another weapon's clip, a ride on the chain). */
    public WindPose(Plugin plugin, Predicate<Player> holds, Predicate<Player> otherClips, ClientChannel channel, KyutiFx fx, StaffRings wheels) {
        this.holds = holds;
        this.otherClips = otherClips;
        this.channel = channel;
        this.fx = fx;
        this.wheels = wheels;
        Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(), 2L, 1L);
    }

    // ------------------------------------------------------------------ what the skills say

    private void with(LivingEntity e, Consumer<Her> what) {
        if (e == null) return;
        Her h = hers.get(e.getUniqueId());
        if (h != null) what.accept(h);
    }

    /** @return which of the three gusts it is */
    int gust(Player p) {
        Her h = p == null ? null : hers.get(p.getUniqueId());
        return h == null ? 0 : h.mind.gust();
    }

    void play(LivingEntity p, String clip) {
        with(p, h -> h.mind.play(clip));
    }

    void later(LivingEntity p, String clip) {
        with(p, h -> h.mind.later(clip, 40));
    }

    void keep(LivingEntity p, String clip, int linger) {
        with(p, h -> h.mind.keep(clip, linger));
    }

    void drop(LivingEntity p, String clip) {
        with(p, h -> h.mind.drop(clip));
    }

    /** The clip she is in; null = none of ours. */
    String current(Player p) {
        Her h = hers.get(p.getUniqueId());
        return h == null || h.shown == null ? null : h.mind.current();
    }

    int time(Player p) {
        Her h = hers.get(p.getUniqueId());
        return h == null ? 0 : h.mind.time();
    }

    /** Her pinwheel in the world, as others see it. */
    Location wheel(Player p) {
        Her h = hers.get(p.getUniqueId());
        String clip = h == null || h.mind.current() == null ? "ready" : h.mind.current();
        int[] r = wheels.at(clip, h == null ? 0 : h.mind.time() % Math.max(1, WindMind.get(clip).ticks()));
        return ScytheFx.place(body(p), r[0], r[1], r[2], ScytheFx.BODY, p.getBodyYaw());
    }

    private static Location body(Player p) {
        Location l = p.getLocation();
        l.setYaw(p.getBodyYaw());
        l.setPitch(0);
        return l;
    }

    /** /hel weapon kyuti-show &lt;player&gt; clip:&lt;name&gt; or fx:&lt;name&gt;: one clip (a loop for five seconds) or one effect. */
    String show(Player p, String name) {
        if (name.startsWith("fx:")) {
            if (!KyutiFx.names().contains(name.substring(3))) return "No such effect. " + KyutiFx.names();
            Location at = p.getLocation().add(p.getLocation().getDirection().setY(0).normalize().multiply(4));
            at.setYaw(p.getLocation().getYaw());
            fx.test(name.substring(3), at, 100);
            return p.getName() + ": " + name;
        }
        WindMind.Clip c = WindMind.CLIPS.get(name.replaceFirst("^clip:", ""));
        if (c == null || !hers.containsKey(p.getUniqueId())) return c == null ? "No such clip." : p.getName() + " isn't holding the Wind Staff.";
        play(p, c.name());
        return p.getName() + ": " + c.name() + ", " + c.ticks() + " ticks";
    }

    // ------------------------------------------------------------------ every tick

    /** Quiet poses give way to a friend's chain (HadalClip); what she does in a fight does not. */
    static boolean quiet(String clip) {
        String c = clip.replaceFirst("^kyuti_", "");
        return c.startsWith("ready") || c.startsWith("walk") || c.startsWith("run") || c.startsWith("idle_") || c.startsWith("garden")
                || c.startsWith("herd") || c.startsWith("peek") || c.startsWith("cheer") || c.equals("kite") || c.equals("kite_up");
    }

    private void tick() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            Her h = hers.get(p.getUniqueId());
            if (holds.test(p)) {
                if (h == null || h.p != p) hers.put(p.getUniqueId(), h = new Her(p));
                h.held++;
                // a few ticks after she takes it out: the scythe's "off" (ThirdPerson, every 2 ticks) must not land on top
                if (h.held > 4 && !StaffPose.flat(p)) tick(h);
                else off(h);
            } else if (h != null) {
                hers.remove(p.getUniqueId());
                off(h);
            }
        }
    }

    private void off(Her h) {
        if (h.shown == null) return;
        h.shown = null;
        heard.accept(h.p, "off");
        if (otherClips.test(h.p)) return;
        BedrockFx.tpClip(h.p, "off");
        BedrockFx.mark(h.p, 0);
        channel.anim(h.p, "off");
    }

    private void tick(Her h) {
        Player p = h.p;
        boolean walks = walks(h), ground = ((org.bukkit.entity.Entity) p).isOnGround();
        boolean legs = walks || !ground || p.isSneaking() || p.isInWater() || p.isFlying() || p.isInsideVehicle();
        WindMind.Send s = h.mind.tick(new WindMind.Now(legs, walks && !p.isInsideVehicle(), p.isSprinting()));
        if (h.mind.current() != null) little(h, h.mind.current(), h.mind.time());
        if (s == null) return;
        String clip = "kyuti_" + s.name();
        boolean again = clip.equals(h.shown) && !s.clip().loop();
        h.shown = clip;
        heard.accept(p, clip);
        if (again) BedrockFx.tpClip(p, "off");              // Bedrock: the same clip again, from the start
        BedrockFx.tpClip(p, clip, 0.1f);
        if (!otherClips.test(p)) {
            h.toggle = !h.toggle;
            BedrockFx.mark(p, StaffPose.mark(s.clip().id(), h.toggle));
        }
        channel.kyuti(p, clip);
    }

    /** The winds of her small moments; she sees them as part of her staff, or not at all. */
    private void little(Her h, String clip, int t) {
        Player p = h.p;
        switch (clip) {
            case "run" -> {
                if (t != 4 || h.wakes) return;
                h.wakes = true;
                fx.with("wake", p, ScytheFx.except(p), () -> {
                    boolean on = h.shown != null && "run".equals(h.mind.current()) && !p.isDead();
                    if (!on) h.wakes = false;
                    return on;
                });
            }
            case "idle_blow" -> {
                if (t == 42) fx.others("idle_blow", body(p), p);
            }
            case "idle_twirl" -> {
                if (t == 52) fx.others("idle_twirl", body(p), p);
            }
            case "herd" -> {
                if (t == 2) fx.others("herd", body(p), p);
            }
            default -> {
            }
        }
    }

    /** The keys she holds, or that she really moved over the last two ticks. */
    private static boolean walks(Her h) {
        Location l = h.p.getLocation();
        boolean moved = h.two != null && HadalClip.moved(h.two.getX() - l.getX(), h.two.getZ() - l.getZ(), h.two.getWorld() == l.getWorld());
        h.two = h.one;
        h.one = l;
        Input keys = h.p.getCurrentInput();
        return moved || keys.isForward() != keys.isBackward() || keys.isLeft() != keys.isRight();
    }

    /** All who are posed now (self-test). */
    List<Player> posed() {
        return hers.values().stream().filter(h -> h.shown != null).map(h -> h.p).toList();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        hers.remove(event.getPlayer().getUniqueId());
    }

    /** Death, another world: whatever she was in the middle of is over. */
    void forget(Player p) {
        Her h = hers.remove(p.getUniqueId());
        if (h != null) off(h);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        forget(event.getEntity());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorld(PlayerChangedWorldEvent event) {
        forget(event.getPlayer());
    }
}
