package com.houseofel.weapons;

import com.houseofel.weapons.engine.PlayerWeaponState;
import com.houseofel.weapons.engine.WeaponSettings;
import com.houseofel.weapons.fx.BedrockFx;
import com.houseofel.weapons.fx.ClientChannel;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.logging.Logger;

/**
 * What every weapon holder's body is doing, sent to both platforms (ported from the spike's state machine):
 * take the weapon out -> unsheathe -> ready idle; click -> swing; calm for a while -> sheathe -> relaxed (Java: carried
 * on the back); a click while relaxed draws it again; put away -> off.
 * Bedrock viewers get Kyle's Blockbench clips (animation.hel_weapons.tp.*), Java viewers get the clip name over
 * {@link ClientChannel} (Better Combat's animations in the client mod). The held idles are re-sent every few seconds so
 * players who arrive later catch up.
 */
public final class ThirdPerson {
    private enum State { DRAW, READY, SWING, SHEATHE, RELAXED }

    private static final class Tp {
        State state;
        long until, lastActive, lastSent;
    }

    private final Map<UUID, Tp> states = new ConcurrentHashMap<>();
    private final WeaponSettings settings;
    private final ClientChannel channel;
    private final Function<Player, PlayerWeaponState> weaponState;
    private final Logger log;

    public ThirdPerson(WeaponSettings settings, ClientChannel channel, Function<Player, PlayerWeaponState> weaponState,
                       Logger log) {
        this.settings = settings;
        this.channel = channel;
        this.weaponState = weaponState;
        this.log = log;
    }

    /** Every 2 ticks for every online player. */
    public void tick(Player p, boolean holdsWeapon, long now) {
        Tp s = states.get(p.getUniqueId());
        if (!holdsWeapon) {
            if (s != null) {
                states.remove(p.getUniqueId());
                send(p, "off", "off");
            }
            return;
        }
        if (s == null) {
            s = new Tp();
            states.put(p.getUniqueId(), s);
            set(p, s, State.DRAW, "unsheathe", "unsheathe", now, settings.tpDrawMs);
            return;
        }
        switch (s.state) {
            case DRAW, SWING -> {
                // a queued swing is about to start: don't flash the ready pose in between
                if (now >= s.until && !weaponState.apply(p).swings.busy(now)) {
                    set(p, s, State.READY, "idle_ready", "idle_ready", now, 0);
                }
            }
            case SHEATHE -> {
                if (now >= s.until) set(p, s, State.RELAXED, "idle_relaxed", "idle_relaxed", now, 0);
            }
            case READY -> {
                if (now - s.lastActive >= settings.tpCalmMs) {
                    set(p, s, State.SHEATHE, "sheathe", "sheathe", now, settings.tpSheatheMs);
                } else if (now - s.lastSent >= settings.tpResendMs) {
                    s.lastSent = now;
                    send(p, "idle_ready", "idle_ready");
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

    /** A swing starts now: draw first if the weapon is put away, else this hit's clips. */
    public void swing(Player p, WeaponSettings.ComboHit hit, long now, long swingMs) {
        Tp s = states.get(p.getUniqueId());
        if (s == null || !p.isOnline()) return;
        if (s.state == State.RELAXED || s.state == State.SHEATHE) {
            set(p, s, State.DRAW, "unsheathe", "unsheathe", now, settings.tpDrawMs);
        } else {
            set(p, s, State.SWING, hit.javaClip(), hit.bedrockClip(), now, swingMs);
        }
    }

    public void forget(UUID id) {
        states.remove(id);
    }

    private void set(Player p, Tp s, State state, String javaClip, String bedrockClip, long now, long duration) {
        s.state = state;
        s.until = now + duration;
        s.lastSent = now;
        if (state != State.SHEATHE && state != State.RELAXED) s.lastActive = now;
        send(p, javaClip, bedrockClip);
    }

    private void send(Player p, String javaClip, String bedrockClip) {
        BedrockFx.tpClip(p, bedrockClip);
        int java = channel.anim(p, javaClip);
        log.fine(() -> "[tp] " + p.getName() + " -> " + javaClip + " / " + bedrockClip + " (" + java + " Java)");
    }
}
