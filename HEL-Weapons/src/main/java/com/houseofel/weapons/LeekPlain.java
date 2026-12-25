package com.houseofel.weapons;

import com.houseofel.weapons.fx.ClientChannel;
import com.houseofel.weapons.fx.ScytheDisplays;
import com.houseofel.weapons.fx.ScytheFx;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/** Quaver for Java players without our client mod: a display that sits on ducky's head. Never for ducky himself: it would be in his view. */
final class LeekPlain {
    /** From leek_java.py: how much his two models were shrunk, and their middle in pixels above his feet. */
    private static final float[][] BIRD = {{.272f, .06f, 5.54f, -.43f}, {.258f, .15f, 5.03f, -.43f}};

    /** On his Quaver, for checks that count effects: this one is no effect that has to end. */
    static final String BIRD_TAG = "hel_leek_quaver";

    private static final class Bird {
        ItemDisplay d;
        boolean aura;
        final Set<UUID> shown = new HashSet<>();
    }

    private final Plugin plugin;
    private final PlatformService platforms;
    private final Function<Player, Boolean> aura;
    private final double range;
    private final Map<UUID, Bird> birds = new HashMap<>();

    LeekPlain(Plugin plugin, PlatformService platforms, Function<Player, Boolean> aura, double range) {
        this.plugin = plugin;
        this.platforms = platforms;
        this.aura = aura;
        this.range = range;
        Bukkit.getScheduler().runTaskTimer(plugin, () -> Bukkit.getOnlinePlayers().forEach(this::tick), 1L, 1L);
    }

    private void tick(Player p) {
        Boolean form = LeekPose.flat(p) || p.isInvisible() || p.hasPotionEffect(PotionEffectType.INVISIBILITY) || p.isInsideVehicle()
                || p.getShoulderEntityLeft() != null || p.getShoulderEntityRight() != null ? null : aura.apply(p);
        Bird b = birds.get(p.getUniqueId());
        if (b != null && (form == null || !b.d.isValid() || b.d.getWorld() != p.getWorld() || b.aura != form)) {
            b.d.remove();
            birds.remove(p.getUniqueId());
            b = null;
        }
        if (form == null) return;
        Location at = p.getLocation();
        at.setPitch(0);
        at.add(0, p.getEyeHeight() + .25, 0);
        if (b == null || p.getTicksLived() % 10 == 0) {
            for (Player v : p.getWorld().getPlayers()) {
                if (v == p || platforms.isBedrock(v) || v.getListeningPluginChannels().contains(ClientChannel.LEEK_V2)
                        || v.getLocation().distanceSquared(at) > range * range) continue;
                if (b == null) birds.put(p.getUniqueId(), b = bird(at, form));
                if (b.shown.add(v.getUniqueId())) v.showEntity(plugin, b.d);
            }
        }
        if (b != null) b.d.teleport(at);
    }

    private Bird bird(Location at, boolean aura) {
        Bird b = new Bird();
        b.aura = aura;
        float[] m = BIRD[aura ? 1 : 0];
        float k = (float) ScytheFx.BODY, s = m[0] * k;
        b.d = at.getWorld().spawn(at, ItemDisplay.class, e -> {
            e.setPersistent(false);
            e.setVisibleByDefault(false);
            e.setItemStack(ScytheDisplays.picture(new org.bukkit.inventory.ItemStack(org.bukkit.Material.PAPER), aura ? "leek_angel" : "leek_quaver", 0));
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            e.setShadowRadius(0);
            e.setTeleportDuration(2);
            e.setTransformation(new Transformation(new Vector3f(-m[1], m[2], -m[3]).mul(k / 16), new Quaternionf(), new Vector3f(s, s, s), new Quaternionf()));
            e.addScoreboardTag(ScytheFx.TAG);
            e.addScoreboardTag(ScytheFx.OWN);
            e.addScoreboardTag(BIRD_TAG);
        });
        return b;
    }

    int count() {
        return birds.size();
    }

    void forget(UUID id) {
        Bird b = birds.remove(id);
        if (b != null) b.d.remove();
    }

    void clear() {
        birds.values().forEach(b -> b.d.remove());
        birds.clear();
    }
}
