package com.houseofel.blueprint;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * {@link BlueprintMarkers.Backend} with real entities: a small armour stand (not marker=true: Bedrock needs a hitbox
 * to tap), visible, named after the build, no gravity, invulnerable, non-persistent, tagged in its PDC so leftovers
 * can be found. Standing on the highest solid block of the share's origin column.
 *
 * Markers are only spawned while their chunk is loaded (a player is near): a non-persistent entity goes with its
 * chunk, and {@link BlueprintMarkers#reconcile} spawns a fresh one once the chunk is back. No chunk tickets: Bukkit
 * keeps one ticket per plugin per chunk, so releasing a marker's would also release the build carrier's.
 */
final class MarkerEntities implements BlueprintMarkers.Backend {

    private final Plugin plugin;
    private final NamespacedKey key;
    MarkerEntities(Plugin plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "marker");
    }

    @Override
    public UUID spawn(BlueprintMarkers.Spec spec) {
        World world = world(spec.world());
        if (world == null) {
            return null;
        }
        int bx = (int) Math.floor(spec.x());
        int bz = (int) Math.floor(spec.z());
        if (!world.isChunkLoaded(bx >> 4, bz >> 4)) {
            return null;   // nobody near; spawned once the chunk loads
        }
        int y = BlueprintMarkers.groundY(yy -> solid(world.getBlockAt(bx, yy, bz).getType()),
                world.getMinHeight(), world.getMaxHeight() - 1, (int) Math.floor(spec.y()));
        Location at = new Location(world, bx + 0.5, y, bz + 0.5);
        ArmorStand stand = world.spawn(at, ArmorStand.class, a -> {
            a.setPersistent(false);
            a.setSmall(true);
            a.setGravity(false);
            a.setInvulnerable(true);
            a.setInvisible(false);
            a.setMarker(false);
            a.setBasePlate(true);
            a.setSilent(true);
            a.setCanTick(false);
            a.customName(Component.text(spec.name(), NamedTextColor.GOLD));
            a.setCustomNameVisible(true);
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                try {
                    a.addDisabledSlots(slot);
                } catch (IllegalArgumentException ignored) {
                    // slots an armour stand doesn't have (body, saddle)
                }
            }
            a.getPersistentDataContainer().set(key, PersistentDataType.STRING, spec.tile());
        });
        return stand.getUniqueId();
    }

    /** Solid ground to stand on: leaves don't count (a tree over the origin would lift the marker into the canopy). */
    static boolean solid(Material m) {
        return m.isSolid() && !Tag.LEAVES.isTagged(m);
    }

    @Override
    public boolean alive(UUID marker) {
        Entity e = Bukkit.getEntity(marker);
        return e != null && e.isValid();
    }

    @Override
    public void remove(UUID marker) {
        Entity e = Bukkit.getEntity(marker);
        if (e != null) {
            e.remove();
        }
    }

    @Override
    public void hide(UUID viewer, UUID marker) {
        Player p = Bukkit.getPlayer(viewer);
        Entity e = Bukkit.getEntity(marker);
        if (p != null && e != null) {
            p.hideEntity(plugin, e);
        }
    }

    @Override
    public Collection<UUID> tagged() {
        List<UUID> out = new ArrayList<>();
        for (World w : Bukkit.getWorlds()) {
            for (ArmorStand a : w.getEntitiesByClass(ArmorStand.class)) {
                if (a.getPersistentDataContainer().has(key, PersistentDataType.STRING)) {
                    out.add(a.getUniqueId());
                }
            }
        }
        return out;
    }

    private static World world(String dimension) {
        for (World w : Bukkit.getWorlds()) {
            if (w.getKey().toString().equals(dimension)) {
                return w;
            }
        }
        return null;
    }
}
