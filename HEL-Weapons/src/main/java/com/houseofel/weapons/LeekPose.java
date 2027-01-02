package com.houseofel.weapons;

import com.houseofel.weapons.engine.LeekClip;
import com.houseofel.weapons.engine.LeekLow;
import com.houseofel.weapons.fx.BedrockFx;
import com.houseofel.weapons.fx.ClientChannel;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.MainHand;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * How ducky carries and swings the leek (V2, Kyle + ducky 2026-12-24).
 * <ul>
 *   <li>Java: the client mod (0.4.8+) chooses standing, walking and running by itself and draws leek, Quaver and hologram;
 *       it only hears about skills ({@link ClientChannel#leek}). Without it: {@link LeekPlain}.</li>
 *   <li>Bedrock: everything from here, animation.hel_weapons.tp.ducky_*. "_up" leaves his legs to the game, "_go" is the
 *       same but goes on from where the clip is. The held leek follows the clip, or the number on his player.</li>
 * </ul>
 * There is one entry per player; it goes with the leek, so nothing can stay behind.
 */
public final class LeekPose implements Listener {
    private static final int BORED = 200;

    private static final class On {
        boolean aura, up, flat;
        LeekClip skill, shown;
        int start, sent, seq, still, air, wantFor;
        LeekClip want;
        Location last;
        double pace;
        final LeekLow low = new LeekLow();
        boolean fits, moving;
    }

    private final Function<Player, Boolean> aura;
    private final Predicate<Player> otherClips;
    private final ClientChannel channel;
    private final Map<UUID, On> on = new HashMap<>();
    private int now;
    /** He holds on to Hadal's chain by crouching: that is not the stance. Set by HELWeapons. */
    Predicate<Player> holdsOn = p -> false;

    /** {@code aura}: null = the leek is not in his hand, else its form. {@code otherClips}: what he holds now brings a clip itself. */
    public LeekPose(Plugin plugin, Function<Player, Boolean> aura, Predicate<Player> otherClips, ClientChannel channel) {
        this.aura = aura;
        this.otherClips = otherClips;
        this.channel = channel;
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            now++;
            for (Player p : Bukkit.getOnlinePlayers()) tick(p);
        }, 1L, 1L);
    }

    public boolean on(Player p) {
        return on.containsKey(p.getUniqueId());
    }

    /** The skill clip on him now, null = none. */
    public LeekClip playing(Player p) {
        On o = on.get(p.getUniqueId());
        return o == null ? null : o.skill;
    }

    /** Ticks since it began. */
    public int ticks(Player p) {
        On o = on.get(p.getUniqueId());
        return o == null ? 0 : now - o.start;
    }

    /** He crouches and nothing is in the way of the Shift stance: a skill may use the clips that start and end down there. */
    public boolean low(Player p) {
        On o = on.get(p.getUniqueId());
        return p.isSneaking() && !flat(p) && !busy(p, o) && !p.isFlying() && !holdsOn.test(p);
    }

    /** He is on his feet, or in the air on his own: a clip with legs fits. */
    static boolean free(Player p) {
        return !flat(p) && !p.isInsideVehicle() && !p.isClimbing() && !p.isInWater();
    }

    /** For the checks: the clip that is on him now. */
    LeekClip shown(Player p) {
        On o = on.get(p.getUniqueId());
        return o == null ? null : o.shown;
    }

    boolean moving(Player p) {
        On o = on.get(p.getUniqueId());
        return o != null && o.moving;
    }

    /** His legs are the game's, whether he crouches or not. */
    private static boolean busy(Player p, On o) {
        return p.isInsideVehicle() || o != null && o.air > 3 || p.isClimbing() || p.isInWater();
    }

    /** Plays a skill's clip from its first tick; it replaces the one before. */
    public void play(Player p, LeekClip clip) {
        On o = on.computeIfAbsent(p.getUniqueId(), k -> new On());
        o.skill = clip;
        o.start = now;
        o.still = 0;
        channel.leek(p, clip.clip(), 0);
        show(p, o, clip);
    }

    /** {@code clip} is over; if something else has started since, that stays. null = whatever plays. */
    public void stop(Player p, LeekClip clip) {
        On o = on.get(p.getUniqueId());
        if (o == null || o.skill == null || clip != null && o.skill != clip) return;
        o.skill = null;
        channel.leek(p, "", 0);
    }

    /** A clip on top of the one that plays (a hit in the Chop's stance); null = none any more. */
    public void layer(Player p, LeekClip clip) {
        channel.leek(p, clip == null ? "+" : "+" + clip.clip(), 0);
        if (clip != null && !flat(p)) BedrockFx.tpLayer(p, "ducky_" + clip.clip());    // Bedrock's ends by itself, in less than a second
    }

    /** His leek has just become the other one: Bedrock makes a new item of it, which has to hear where the clip is. */
    public void itemChanged(Player p) {
        On o = on.get(p.getUniqueId());
        if (o != null && o.shown != null) BedrockFx.mark(p, LeekClip.mark(o.shown, ++o.seq, now - o.sent));
    }

    /** Nothing of ours fits on him: he lies, flies or sleeps. */
    static boolean flat(Player p) {
        return p.isSwimming() || p.isGliding() || p.isRiptiding() || p.isSleeping() || p.isDead() || p.getGameMode() == GameMode.SPECTATOR
                || p.getMainHand() == MainHand.LEFT || p.isHandRaised() && p.getHandRaised() == org.bukkit.inventory.EquipmentSlot.OFF_HAND;
    }

    private void tick(Player p) {
        On o = on.get(p.getUniqueId());
        Boolean form = p.isDead() ? null : aura.apply(p);
        if (form == null) {
            if (o != null) drop(p);
            return;
        }
        if (o == null) on.put(p.getUniqueId(), o = new On());
        if (o.last == null) channel.anim(p, "off");               // a scythe's or a staff's clip may still be on him
        o.aura = form;
        Location l = p.getLocation();
        double dx = 0, dz = 0;
        if (o.last != null && o.last.getWorld() == l.getWorld()) {
            dx = l.getX() - o.last.getX();
            dz = l.getZ() - o.last.getZ();
        }
        o.last = l;
        double step = Math.sqrt(dx * dx + dz * dz), yaw = Math.toRadians(l.getYaw());
        o.pace += (Math.min(1.2, step) - o.pace) * .4;
        boolean ahead = -Math.sin(yaw) * dx + Math.cos(yaw) * dz > .5 * step, moving = o.pace > .03, ground = p.isOnGround();
        o.still = moving || !ground || o.skill != null ? 0 : o.still + 1;
        o.air = ground ? 0 : o.air + 1;
        boolean loose = busy(p, o) || p.isSneaking();
        o.moving = moving;
        o.fits = low(p);
        if (o.skill != null && !o.skill.loop && !o.skill.holds() && now - o.start >= o.skill.ticks) o.skill = null;   // the mod ends it by itself

        if (flat(p)) {
            if (!o.flat) off(p);
            o.flat = true;
            o.shown = null;
            return;
        }
        o.flat = false;
        if (o.skill != null) {
            o.low.skip(o.fits);
            if (o.shown != o.skill) show(p, o, o.skill);
            else if (o.skill.up && !o.skill.loop && !o.up && (o.skill.low ? !o.fits : loose || moving)) {   // he walks off in the middle of it
                o.up = true;
                BedrockFx.tpClip(p, "ducky_" + o.skill.clip() + "_go");
            } else if (o.skill.loop) again(p, o, o.skill, loose || moving);
            return;
        }
        LeekClip low = o.low.tick(form, o.fits, moving);
        LeekClip want = low != null ? low : LeekClip.carry(form, moving && ahead && !loose, p.isSprinting(), o.still > BORED);
        if (want == o.shown) {
            o.want = null;
            again(p, o, want, loose || moving);
            return;
        }
        if (want != o.want) {
            o.want = want;
            o.wantFor = 0;
        }
        boolean carrying = o.shown != null && o.shown.carries(), turn = !want.loop || o.shown != null && !o.shown.loop;   // down or up: at once
        if (!carrying || turn || ++o.wantFor >= 2) show(p, o, want);         // one odd tick is no change of mind
    }

    /** The same loop again at the end of a round, or at once when his legs change hands. */
    private void again(Player p, On o, LeekClip clip, boolean up) {
        up &= clip.up;
        int t = now - o.sent;
        if (up != o.up && t >= 5) show(p, o, clip);
        else if (t >= clip.again()) {
            o.sent = now;
            BedrockFx.tpClip(p, "ducky_" + clip.clip() + (o.up ? "_up" : ""));
            if (clip.guards()) channel.leek(p, clip.clip(), 0);   // held for as long as he likes: for whoever came by since (the mod goes on with it)
        }
    }

    private void show(Player p, On o, LeekClip clip) {
        boolean busy = clip.low ? !low(p) : busy(p, o) || p.isSneaking() || o.pace > .03, same = o.shown == clip;
        o.want = null;
        o.up = clip.up && busy;
        o.sent = now;
        if (flat(p)) return;
        if (same && !clip.loop) BedrockFx.tpClip(p, "ducky_off");    // the same clip only starts again after another one
        o.shown = clip;
        BedrockFx.tpClip(p, "ducky_" + clip.clip() + (o.up ? "_up" : ""));
        BedrockFx.mark(p, LeekClip.mark(clip, ++o.seq, 0));
    }

    private void off(Player p) {
        BedrockFx.tpClip(p, "ducky_off");
        BedrockFx.mark(p, 0);
    }

    private void drop(Player p) {
        On o = on.remove(p.getUniqueId());
        if (o.skill != null) channel.leek(p, "", 0);
        if (otherClips.test(p)) BedrockFx.mark(p, 0);
        else off(p);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        on.remove(event.getPlayer().getUniqueId());
    }

    /** The plugin stops: everyone gets his own pose back. */
    public void clear() {
        for (UUID id : java.util.List.copyOf(on.keySet())) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) drop(p);
        }
        on.clear();
    }
}
