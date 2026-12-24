package com.houseofel.weapons.fx;

import com.houseofel.weapons.PlatformService;
import com.houseofel.weapons.engine.ScytheFrames;
import com.houseofel.weapons.engine.ScytheSkill;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The scythe in her hand for Java viewers while a skill runs: the orb glows, it breaks up and forms anew. Only a picture:
 * the others are told she holds a frame of it, her real item never changes. She herself (a Java player looking from
 * outside) gets the frame from the client mod, because her own hand must keep the real item.
 */
public final class ScytheHand {
    private record Sent(int frame, UUID world) {
    }

    private final PlatformService platforms;
    private final ScytheFrames frames;
    private final ClientChannel channel;
    private final double range;
    private final Map<UUID, Sent> now = new HashMap<>();

    public ScytheHand(PlatformService platforms, ScytheFrames frames, ClientChannel channel, double range) {
        this.platforms = platforms;
        this.frames = frames;
        this.channel = channel;
        this.range = range;
    }

    /** Every tick: {@code skill} = what she plays (null = nothing), {@code t} ticks in. */
    public void tick(Player p, ScytheSkill skill, int t, boolean eclipse) {
        Sent was = now.get(p.getUniqueId());
        if (skill == null) {
            if (was != null) end(p);
            return;
        }
        int f = frames.hand(eclipse, skill, t);
        if (was != null && was.frame == f) return;
        now.put(p.getUniqueId(), new Sent(f, p.getWorld().getUID()));
        show(p, ScytheDisplays.picture(p.getInventory().getItemInMainHand(), "hand", f));
        channel.hand(p, f);
    }

    /** The real item again. */
    public void end(Player p) {
        if (now.remove(p.getUniqueId()) == null) return;
        show(p, p.getInventory().getItemInMainHand());
        channel.hand(p, -1);
    }

    /** The server itself has just shown her item (a new look): our frame goes over it again. */
    public void again(Player p) {
        Sent s = now.get(p.getUniqueId());
        if (s != null) now.put(p.getUniqueId(), new Sent(-1, s.world));
    }

    public void forget(UUID id) {
        now.remove(id);
    }

    public void clear() {
        for (UUID id : java.util.List.copyOf(now.keySet())) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) end(p);
        }
        now.clear();
    }

    private void show(Player p, ItemStack item) {
        for (Player v : p.getWorld().getPlayers()) {
            if (v == p || platforms.isBedrock(v) || !v.canSee(p) || v.getLocation().distanceSquared(p.getLocation()) > range * range) continue;
            v.sendEquipmentChange(p, EquipmentSlot.HAND, item);
        }
    }
}
