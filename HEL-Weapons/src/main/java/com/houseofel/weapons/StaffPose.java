package com.houseofel.weapons;

import com.houseofel.weapons.engine.StaffMind;
import com.houseofel.weapons.fx.BedrockFx;
import com.houseofel.weapons.fx.ClientChannel;
import org.bukkit.Bukkit;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffectType;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * What everyone sees Narashi do with the Sunset Bubbler V2 (Kyle 2026-12-25): her 42 clips. {@link StaffMind} has the rules;
 * this looks at the player and sends: animation.hel_weapons.tp.nara_* to Bedrock viewers (the staff in her hand reads the
 * clip's number from there), the client mod's clips to Java viewers (0.4.7+; older mods keep today's two poses).
 */
public final class StaffPose implements Listener {
    /** She keeps pointing this long after her last shot (older mods). */
    private static final long POINT_TICKS = 12;
    private static final int BOO_AGAIN = 400;

    private static final class Her {
        final Player p;
        final StaffMind mind = new StaffMind(ThreadLocalRandom.current());
        String shown;
        /** Ticks the staff is out; when a fire went out, a creeper ran; was it sunset; floating down from the ride. */
        int held, fireAt = -100, booAt = -BOO_AGAIN, still;
        boolean sunset, floats, toggle;
        Location one, two;

        Her(Player p) {
            this.p = p;
        }
    }

    private final Predicate<Player> holds, otherClips;
    private final ClientChannel channel;
    private final Map<UUID, Her> hers = new HashMap<>();
    private Predicate<org.bukkit.World> sunset = w -> false;
    private Every every = (p, clip, tick) -> { };
    private int ticks;
    /** Self-test: hears every clip as it is sent. */
    BiConsumer<Player, String> heard = (p, clip) -> { };

    /** {@code otherClips}: holds a weapon with body clips of its own (the scythe), which replace ours by themselves. */
    public StaffPose(Plugin plugin, Predicate<Player> holds, Predicate<Player> otherClips, ClientChannel channel) {
        this.holds = holds;
        this.otherClips = otherClips;
        this.channel = channel;
        Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(), 2L, 1L);
    }

    void sunset(Predicate<org.bukkit.World> active) {
        sunset = active;
    }

    /** Hears every tick of every clip (the effects that belong to one). */
    interface Every {
        void tick(Player p, String clip, int tick);
    }

    void everyTick(Every listener) {
        every = listener;
    }

    // ------------------------------------------------------------------ what the skills say

    private void with(LivingEntity e, Consumer<Her> what) {
        if (e == null) return;
        Her h = hers.get(e.getUniqueId());
        if (h != null) what.accept(h);
    }

    void shot(Player p, boolean high) {
        with(p, h -> h.mind.shot(high));
    }

    void play(LivingEntity p, String clip) {
        with(p, h -> h.mind.play(clip));
    }

    void later(LivingEntity p, String clip) {
        with(p, h -> h.mind.later(clip, 100));
    }

    void keep(LivingEntity p, String clip, int linger) {
        with(p, h -> h.mind.keep(clip, linger));
    }

    void drop(LivingEntity p, String clip) {
        with(p, h -> h.mind.drop(clip));
    }

    /** /hel weapon nara-show: a clip by name (a loop for five seconds), or "fx:" and an effect, two blocks in front of her. */
    String show(Player p, String name) {
        if (name.startsWith("fx:")) {
            if (nara == null || !com.houseofel.weapons.fx.NaraFx.names().contains(name.substring(3))) return "No such effect. " + com.houseofel.weapons.fx.NaraFx.names();
            nara.test(name.substring(3), p.getEyeLocation().add(p.getLocation().getDirection().multiply(2.5)), 1, 0, 60);
            return p.getName() + ": " + name;
        }
        StaffMind.Clip c = StaffMind.CLIPS.get(name);
        if (c == null || !hers.containsKey(p.getUniqueId())) return c == null ? "No such clip." : p.getName() + " isn't holding the Sunset Bubbler.";
        if (c.loop()) keep(p, name, 100);
        else play(p, name);
        return p.getName() + ": " + name + ", " + c.ticks() + " ticks";
    }

    private com.houseofel.weapons.fx.NaraFx nara;

    void effects(com.houseofel.weapons.fx.NaraFx fx) {
        nara = fx;
    }

    void fireOut(Player p) {
        with(p, h -> h.fireAt = ticks);
    }

    /** A creeper starts to flee. @return whether she says boo to it (once in 20 seconds) */
    boolean boo(Player p) {
        Her h = hers.get(p.getUniqueId());
        if (h == null || h.shown == null || ticks - h.booAt < BOO_AGAIN || h.mind.shooting()) return false;
        h.booAt = ticks;
        h.mind.play("boo");
        return true;
    }

    /** Off her ride bubble. */
    void hop(LivingEntity p) {
        with(p, h -> {
            h.mind.play("ride_hop");
            h.floats = true;
        });
    }

    /** The clip she is in and its tick; null = none of ours. */
    String current(Player p) {
        Her h = hers.get(p.getUniqueId());
        return h == null || h.shown == null ? null : h.mind.current();
    }

    int time(Player p) {
        Her h = hers.get(p.getUniqueId());
        return h == null ? 0 : h.mind.time();
    }

    // ------------------------------------------------------------------ every tick

    /** Quiet poses give way to a friend's chain (HadalClip); what she does in a fight does not. */
    static boolean quiet(String clip) {
        String c = clip.replaceFirst("^nara_", "");
        return c.startsWith("ready") || c.startsWith("walk") || c.startsWith("run") || c.startsWith("idle_") || c.startsWith("carry_idle") || c.startsWith("sun_salute");
    }

    static boolean flat(Player p) {
        return p.isSwimming() || p.isGliding() || p.isSleeping() || p.isDead();
    }

    private void tick() {
        ticks++;
        for (Player p : Bukkit.getOnlinePlayers()) {
            Her h = hers.get(p.getUniqueId());
            if (holds.test(p)) {
                if (h == null || h.p != p) hers.put(p.getUniqueId(), h = new Her(p));
                h.held++;
                // a few ticks after she takes it out: the scythe's "off" (ThirdPerson, every 2 ticks) must not land on top
                if (h.held > 4 && !flat(p)) tick(h);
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
        h.still = legs ? 0 : h.still + 1;
        if (h.floats) {
            if (ground || p.isInWater() || p.isInsideVehicle()) {
                h.floats = false;
                h.mind.drop("ride_float");
                if (ground) h.mind.play("ride_land");
            } else if (p.hasPotionEffect(PotionEffectType.SLOW_FALLING)) h.mind.keep("ride_float", 2);
            else h.floats = false;
        }
        if (ticks - h.fireAt == 20) h.mind.later("blow_tip", 60);
        boolean sun = sunset.test(p.getWorld());
        if (sun && !h.sunset && h.still > 60 && h.mind.sinceShot() > 200) {
            h.sunset = true;
            h.mind.play("sun_salute");
        } else if (!sun) h.sunset = false;
        StaffMind.Send s = h.mind.tick(new StaffMind.Now(legs, walks && !p.isInsideVehicle(), p.isSprinting()));
        if (h.mind.current() != null) every.tick(p, h.mind.current(), h.mind.time());
        if (s == null) return;
        String clip = "nara_" + s.name();
        boolean again = clip.equals(h.shown) && !s.clip().loop();
        h.shown = clip;
        heard.accept(p, clip);
        if (again) BedrockFx.tpClip(p, "off");              // Bedrock: the same clip again, from the start
        BedrockFx.tpClip(p, clip, s.clip().name().startsWith("ride_") ? 0.25f : 0.12f);
        if (!otherClips.test(p)) {
            h.toggle = !h.toggle;
            BedrockFx.mark(p, mark(s.clip().id(), h.toggle));
        }
        channel.nara(p, clip, h.mind.sinceShot() < POINT_TICKS || s.clip().name().startsWith("big_") ? "staff_point" : "staff_idle");
    }

    /** The backup for the staff on Bedrock: the clip's number, and one bit so that the same clip again is a new number. */
    static int mark(int id, boolean toggle) {
        return id + (toggle ? 8192 : 0);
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

    /** Death, another world, a long teleport: whatever she was in the middle of is over. */
    void forget(Player p) {
        Her h = hers.remove(p.getUniqueId());
        if (h != null) off(h);
    }

    @EventHandler(priority = org.bukkit.event.EventPriority.MONITOR)
    public void onDeath(org.bukkit.event.entity.PlayerDeathEvent event) {
        forget(event.getEntity());
    }

    @EventHandler(priority = org.bukkit.event.EventPriority.MONITOR)
    public void onWorld(org.bukkit.event.player.PlayerChangedWorldEvent event) {
        forget(event.getPlayer());
    }
}
