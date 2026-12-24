package com.houseofel.weapons;

import com.houseofel.weapons.engine.LeekClip;
import com.houseofel.weapons.fx.LeekFx;
import com.houseofel.weapons.fx.ScytheFx;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Aura Mode's aura (V2, Kyle + ducky 2026-12-24): two tilted rings of notes and cubes between his feet and his waist, and
 * sparks climbing off him. While he switches modes the switch's own effect has them, so they wait for its end.
 */
public final class DuckyAura implements Listener {
    private static final String[] JAVA = {"leek_ring0", "leek_ring1", "leek_sparks"};
    /** The rings' middle above his feet, in the art's pixels: they are models of their own, turned by {@link com.houseofel.weapons.fx.ScytheDisplays}. */
    public static final double RING = 8;

    private final DuckyLeek leek;
    private final LeekFx fx;
    private final Map<UUID, List<ScytheFx.Drawn>> auras = new HashMap<>();
    /** Not before this tick (the switch still draws them). */
    private final Map<UUID, Integer> wait = new HashMap<>();

    public DuckyAura(Plugin plugin, DuckyLeek leek, LeekFx fx) {
        this.leek = leek;
        this.fx = fx;
        leek.onModeChange((p, mode) -> {
            if (mode.equals(DuckyLeek.AURA)) wait.put(p.getUniqueId(), Bukkit.getCurrentTick() + LeekClip.TO_AURA.ticks - LeekClip.SWAP);
        });
        Bukkit.getScheduler().runTaskTimer(plugin, () -> Bukkit.getOnlinePlayers().forEach(this::tick), 1L, 1L);
    }

    private void tick(Player p) {
        UUID id = p.getUniqueId();
        boolean on = !p.isDead() && p.getGameMode() != GameMode.SPECTATOR && !p.isInvisible() && !p.hasPotionEffect(PotionEffectType.INVISIBILITY)
                && !p.isSwimming() && !p.isGliding() && !p.isRiptiding()          // he lies flat: it would hang above his back
                && leek.channelProgress(id) < 0 && leek.aura(p) && Bukkit.getCurrentTick() >= wait.getOrDefault(id, 0);
        List<ScytheFx.Drawn> a = auras.get(id);
        if (a != null && (!on || a.stream().anyMatch(ScytheFx.Drawn::gone))) {
            auras.remove(id).forEach(ScytheFx.Drawn::end);
            a = null;
        }
        if (!on || a != null) return;
        wait.remove(id);
        List<ScytheFx.Drawn> made = new ArrayList<>(4);
        made.add(fx.follow("leek_aura", feet(p, 0), fx.bedrock(), 0, p));
        for (String n : JAVA) made.add(fx.follow(n, feet(p, n.startsWith("leek_ring") ? RING : 0), fx.java(), 0, p));
        auras.put(id, made);
    }

    private static Supplier<Location> feet(Player p, double up) {
        return () -> {
            Location l = p.getLocation().add(0, up * ScytheFx.BODY / 16, 0);
            l.setYaw(0);
            l.setPitch(0);
            return l;
        };
    }

    public int showing() {
        return auras.size();
    }

    public void forget(UUID id) {
        wait.remove(id);
        List<ScytheFx.Drawn> a = auras.remove(id);
        if (a != null) a.forEach(ScytheFx.Drawn::end);
    }

    public void clear() {
        auras.values().forEach(a -> a.forEach(ScytheFx.Drawn::end));
        auras.clear();
    }
}
