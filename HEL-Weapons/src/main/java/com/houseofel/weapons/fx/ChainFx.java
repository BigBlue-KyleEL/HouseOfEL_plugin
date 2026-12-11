package com.houseofel.weapons.fx;

import com.houseofel.weapons.PlatformService;
import com.houseofel.weapons.engine.WeaponSettings;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Reaper's Hook's chain for Java viewers in the standard blood-pixel style (Kyle 2026-12-11: the hook was "still the
 * particle effects only"): one item_display per segment holding the chain-link model (hel_weapons:fx/hook_chain_*,
 * two crossed 8 x 32 px planes along +Y, tools/weapons/make_blood_fx.py), turned and stretched along the segment, moved
 * every tick with a one-tick client glide. A chain not drawn for a tick crumbles (d1, d2, d3) and is gone.
 * Bedrock viewers get the pack particle hel_weapons:hook_chain[_e] with the same art instead.
 */
public final class ChainFx {
    /** Model: 32 px long (2 blocks at scale 1), 8 px wide; drawn about 0.32 blocks wide. */
    private static final float MODEL_LENGTH = 2.0f, WIDTH_SCALE = 0.64f;
    private static final String[] CRUMBLE = {"d1", "d2", "d3"};

    private final Plugin plugin;
    private final PlatformService platforms;
    private final WeaponSettings settings;
    private final Map<UUID, Chain> chains = new HashMap<>();
    private long tick;

    private static final class Chain {
        final List<ItemDisplay> links = new ArrayList<>();
        boolean eclipse;
        long drawn;
    }

    public ChainFx(Plugin plugin, PlatformService platforms, WeaponSettings settings) {
        this.plugin = plugin;
        this.platforms = platforms;
        this.settings = settings;
        Bukkit.getScheduler().runTaskTimer(plugin, this::sweep, 1L, 1L);
    }

    /** The scale and turn that lay the model along {@code dir} (unit) over {@code length} blocks. */
    static Transformation along(Vector dir, double length) {
        Quaternionf rot = new Quaternionf().rotationTo(0, 1, 0, (float) dir.getX(), (float) dir.getY(), (float) dir.getZ());
        return new Transformation(new Vector3f(), rot,
                new Vector3f(WIDTH_SCALE, (float) (length / MODEL_LENGTH), WIDTH_SCALE), new Quaternionf());
    }

    /** This tick's chain of {@code owner} from {@code from} to {@code to}, in segments of at most {@code spacing}. */
    public void draw(UUID owner, World world, Vector from, Vector to, boolean eclipse, double spacing) {
        try {
            Vector d = to.clone().subtract(from);
            double len = d.length();
            List<Player> viewers = viewers(from.toLocation(world));
            if (len < 1e-3 || viewers.isEmpty()) {
                end(owner);
                return;
            }
            Vector unit = d.multiply(1 / len);
            int segments = Math.max(1, (int) Math.ceil(len / spacing));
            double seg = len / segments;
            Chain c = chains.computeIfAbsent(owner, k -> new Chain());
            c.eclipse = eclipse;
            c.drawn = tick;
            while (c.links.size() > segments) c.links.remove(c.links.size() - 1).remove();
            Transformation t = along(unit, seg);
            for (int i = 0; i < segments; i++) {
                Location mid = from.clone().add(unit.clone().multiply((i + 0.5) * seg)).toLocation(world);
                if (i < c.links.size() && c.links.get(i).isValid()) {
                    ItemDisplay link = c.links.get(i);
                    link.teleport(mid);
                    link.setInterpolationDelay(0);
                    link.setInterpolationDuration(1);
                    link.setTransformation(t);
                } else {
                    ItemDisplay link = spawn(mid, eclipse, t, viewers);
                    if (i < c.links.size()) c.links.set(i, link);
                    else c.links.add(link);
                }
            }
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "[fx] hook chain failed", e);
            end(owner);
        }
    }

    /** Crumbles {@code owner}'s chain now (the hook is done). */
    public void end(UUID owner) {
        Chain c = chains.remove(owner);
        if (c == null) return;
        for (ItemDisplay link : c.links) {
            for (int k = 0; k < CRUMBLE.length; k++) {
                String stage = CRUMBLE[k];
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (link.isValid()) link.setItemStack(item(c.eclipse, stage));
                }, k + 1L);
            }
            Bukkit.getScheduler().runTaskLater(plugin, link::remove, CRUMBLE.length + 1L);
        }
    }

    /** Every chain gone at once (plugin disable). */
    public void clear() {
        for (Chain c : chains.values()) c.links.forEach(ItemDisplay::remove);
        chains.clear();
    }

    private void sweep() {
        tick++;
        for (Iterator<Map.Entry<UUID, Chain>> it = chains.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Chain> e = it.next();
            if (e.getValue().drawn < tick - 1) {   // not drawn last tick: the hook is over
                UUID owner = e.getKey();
                Bukkit.getScheduler().runTask(plugin, () -> end(owner));
            }
        }
    }

    private ItemDisplay spawn(Location at, boolean eclipse, Transformation t, List<Player> viewers) {
        ItemDisplay d = at.getWorld().spawn(at, ItemDisplay.class, e -> {
            e.setPersistent(false);
            e.setVisibleByDefault(false);   // Bedrock viewers never get it
            e.setItemStack(item(eclipse, "full"));
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            e.setBrightness(new Display.Brightness(15, 15));
            e.setShadowRadius(0);
            e.setTeleportDuration(1);
            e.setTransformation(t);
        });
        for (Player v : viewers) v.showEntity(plugin, d);
        return d;
    }

    private static ItemStack item(boolean eclipse, String stage) {
        ItemStack stack = new ItemStack(org.bukkit.Material.PAPER);
        ItemMeta meta = stack.getItemMeta();
        meta.setItemModel(NamespacedKey.fromString("hel_weapons:fx/hook_chain_" + (eclipse ? "e" : "n") + "_" + stage));
        stack.setItemMeta(meta);
        return stack;
    }

    private List<Player> viewers(Location at) {
        double range2 = (settings.viewRange + 25) * (settings.viewRange + 25);
        List<Player> out = new ArrayList<>();
        for (Player v : at.getWorld().getPlayers()) {
            if (!platforms.isBedrock(v) && v.getLocation().distanceSquared(at) <= range2) out.add(v);
        }
        return out;
    }
}
