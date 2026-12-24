package com.houseofel.weapons;

import com.houseofel.weapons.engine.PlayerWeaponState;
import com.houseofel.weapons.engine.ScytheSkill;
import com.houseofel.weapons.engine.WeaponSettings;
import com.houseofel.weapons.fx.BedrockFx;
import com.houseofel.weapons.fx.ClientChannel;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.logging.Logger;

/**
 * What the scythe holder's body is doing, sent to both platforms: take it out -> unsheathe -> ready; click -> the one-two;
 * a skill -> its own clip (V2, 2026-12-24); calm for a while -> sheathe -> relaxed; put away -> off.
 * <ul>
 *   <li>Bedrock viewers get animation.hel_weapons.tp.*; her own first-person scythe follows the same clip: the clip's
 *       timeline tells it which skill runs, and a number on her player entity says the same a second way.</li>
 *   <li>Java viewers get the clip name over {@link ClientChannel}.</li>
 *   <li>While she walks, "_up" clips leave root, waist and legs to the game. A skill's quiet ending gives way to an
 *       attack or to walking ({@link ScytheSkill#free}).</li>
 * </ul>
 */
public final class ThirdPerson {
    private enum State { DRAW, READY, SWING, SKILL, SHEATHE, RELAXED }

    private static final class Tp {
        State state;
        long until, lastActive, lastSent;
        String clip = "";
        ScytheSkill skill;
        int skillStart, seq;
        boolean skillUp, slides;
        double x, z;
    }

    private final Map<UUID, Tp> states = new ConcurrentHashMap<>();
    private final WeaponSettings settings;
    private final ClientChannel channel;
    private final Function<Player, PlayerWeaponState> weaponState;
    private final Logger log;
    private java.util.function.Consumer<Player> itemShown;
    /** A clip that is already on him instead (Hadal Knell): our "off" must not cut it. */
    public java.util.function.Predicate<Player> replaced = p -> false;

    public ThirdPerson(WeaponSettings settings, ClientChannel channel, Function<Player, PlayerWeaponState> weaponState,
                       Logger log) {
        this.settings = settings;
        this.channel = channel;
        this.weaponState = weaponState;
        this.log = log;
    }

    /** Called when the server has just shown everyone her item again in the middle of a skill. */
    public void onItemShown(java.util.function.Consumer<Player> then) {
        itemShown = then;
    }

    /** Her legs belong to the game right now: walking, in the air, in water, riding... */
    static boolean walking(Player p) {
        var in = p.getCurrentInput();
        return in.isForward() || in.isBackward() || in.isLeft() || in.isRight() || !p.isOnGround() || p.isInWater() || p.isInsideVehicle();
    }

    /** ...or sneaking. */
    static boolean moving(Player p) {
        return walking(p) || p.isSneaking();
    }

    /** Really going somewhere, whatever the keys say (a tablet's stick, ice, a push): her legs must not stand still then. */
    private static final double SLIDES = 0.12;

    private static String ready(Player p, Tp s) {
        if (p.isSprinting() && p.isOnGround() && !p.isInWater()) return "v2_run";
        return moving(p) || s.slides ? "v2_ready_up" : "v2_ready";
    }

    /**
     * The flip over a ledge ends the moment she is down and wants to go (Kyle 2026-12-24: she stayed in the landing pose and
     * slid). It is upright again from tick 13 and lands on 16; when she is still falling then, her legs are the game's.
     */
    static boolean flipOver(int t, boolean onGround, boolean keys, boolean slides) {
        return onGround ? t >= 13 && keys || t >= 16 && slides : t >= 16;
    }

    /** Every 2 ticks for every online player. */
    public void tick(Player p, boolean holdsWeapon, long now) {
        Tp s = states.get(p.getUniqueId());
        if (!holdsWeapon) {
            if (s != null) {
                states.remove(p.getUniqueId());
                if (s.skill != null) BedrockFx.mark(p, 0);
                if (!replaced.test(p)) send(p, "off", "off");
            }
            return;
        }
        if (s == null) {
            s = new Tp();
            states.put(p.getUniqueId(), s);
            set(p, s, State.DRAW, "unsheathe", now, settings.tpDrawMs);
            return;
        }
        org.bukkit.Location at = p.getLocation();
        s.slides = Math.hypot(at.getX() - s.x, at.getZ() - s.z) > SLIDES;
        s.x = at.getX();
        s.z = at.getZ();
        switch (s.state) {
            case DRAW, SWING -> {
                // a queued swing is about to start: don't flash the ready pose in between
                if (now >= s.until && !weaponState.apply(p).swings.busy(now)) set(p, s, State.READY, ready(p, s), now, 0);
            }
            case SKILL -> {
                int t = Bukkit.getCurrentTick() - s.skillStart;
                boolean walks = s.skill.walkFree() >= 0 && t >= s.skill.walkFree() && !s.skillUp && moving(p);
                boolean down = s.skill == ScytheSkill.HOOK_FLIP && flipOver(t, p.isOnGround(), moving(p), s.slides);
                if (t >= s.skill.lasts || walks || down) endSkill(p, s, now);
                else if (s.skill == ScytheSkill.HOOK_DRAG && !s.skillUp && moving(p)) play(p, s, s.skill, now);
            }
            case SHEATHE -> {
                if (now >= s.until) set(p, s, State.RELAXED, "idle_relaxed", now, 0);
            }
            case READY -> {
                String clip = ready(p, s);
                if (now - s.lastActive >= settings.tpCalmMs) {
                    set(p, s, State.SHEATHE, "sheathe", now, settings.tpSheatheMs);
                } else if (!clip.equals(s.clip) || now - s.lastSent >= settings.tpResendMs) {
                    s.lastSent = now;
                    s.clip = clip;
                    send(p, clip, clip);
                }
            }
            case RELAXED -> {
                if (now - s.lastSent >= settings.tpResendMs) {
                    s.lastSent = now;
                    send(p, "idle_relaxed", "idle_relaxed");
                }
            }
        }
    }

    /** A swing starts now: hit {@code step}'s clip, unless a skill still needs her arms. */
    public void swing(Player p, int step, long now, long swingMs) {
        Tp s = states.get(p.getUniqueId());
        if (s == null || !p.isOnline()) return;
        if (s.state == State.SKILL) {
            if (Bukkit.getCurrentTick() - s.skillStart < s.skill.free) return;
            dropSkill(p, s);
        }
        set(p, s, State.SWING, "v2_hit" + (step == 2 ? 2 : 1) + (moving(p) ? "_up" : ""), now, Math.max(swingMs, step == 2 ? 700 : 1150));
    }

    /** Plays a skill from its first tick (it replaces whatever she was doing, a held scythe comes off her back). */
    public void skill(Player p, ScytheSkill skill) {
        Tp s = states.computeIfAbsent(p.getUniqueId(), k -> new Tp());
        play(p, s, skill, System.currentTimeMillis());
    }

    private void play(Player p, Tp s, ScytheSkill skill, long now) {
        s.skill = skill;
        s.skillStart = Bukkit.getCurrentTick();
        // Twin Rifts is cut while sneaking: standing still she is shown upright (BedrockFx.showSneak), with the full clip
        boolean rift = skill == ScytheSkill.RIFT_CUT || skill == ScytheSkill.RIFT_TWIN;
        s.skillUp = skill.up && (rift ? walking(p) : moving(p));
        s.seq = s.seq + 1 & 7;
        set(p, s, State.SKILL, skill.clip(s.skillUp), now, skill.lasts * 50L);
        BedrockFx.mark(p, ScytheSkill.mark(skill, s.seq, 0));
    }

    /** {@code skill} is over (a held pose waits for this); another one that started since is left alone. */
    public void endSkill(Player p, ScytheSkill skill) {
        Tp s = states.get(p.getUniqueId());
        if (s != null && s.state == State.SKILL && s.skill == skill) endSkill(p, s, System.currentTimeMillis());
    }

    private void endSkill(Player p, Tp s, long now) {
        dropSkill(p, s);
        set(p, s, State.READY, ready(p, s), now, 0);
    }

    private static void dropSkill(Player p, Tp s) {
        s.skill = null;
        BedrockFx.mark(p, 0);
    }

    /** Ticks since the running skill began. */
    public int skillTicks(Player p) {
        Tp s = states.get(p.getUniqueId());
        return s == null ? 0 : Bukkit.getCurrentTick() - s.skillStart;
    }

    /** What plays now, null = no skill. */
    public ScytheSkill playing(Player p) {
        Tp s = states.get(p.getUniqueId());
        return s == null || s.state != State.SKILL ? null : s.skill;
    }

    /** Transformation and Exhale: no attack and no other skill before their free tick. */
    public boolean busy(Player p) {
        Tp s = states.get(p.getUniqueId());
        return s != null && s.state == State.SKILL && (s.skill == ScytheSkill.ECLIPSE || s.skill == ScytheSkill.EXHALE)
                && Bukkit.getCurrentTick() - s.skillStart < s.skill.free;
    }

    /** Her item was replaced mid-skill (new look): the new one starts with no memory, so tell it where the skill is. */
    public void itemChanged(Player p) {
        Tp s = states.get(p.getUniqueId());
        if (s == null || s.state != State.SKILL) return;
        if (itemShown != null) itemShown.accept(p);
        s.seq = s.seq + 1 & 7;
        BedrockFx.mark(p, ScytheSkill.mark(s.skill, s.seq, Bukkit.getCurrentTick() - s.skillStart));
    }

    public void forget(UUID id) {
        states.remove(id);
    }

    private void set(Player p, Tp s, State state, String clip, long now, long duration) {
        s.state = state;
        s.clip = clip;
        s.until = now + duration;
        s.lastSent = now;
        if (state != State.SHEATHE && state != State.RELAXED) s.lastActive = now;
        send(p, clip, clip);
    }

    private void send(Player p, String javaClip, String bedrockClip) {
        BedrockFx.tpClip(p, bedrockClip);
        int java = channel.anim(p, javaClip);
        log.fine(() -> "[tp] " + p.getName() + " -> " + javaClip + " / " + bedrockClip + " (" + java + " Java)");
    }
}
