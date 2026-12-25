package com.houseofel.weapons;

import com.houseofel.weapons.fx.AnchorFx;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.Shulker;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Standing on the stuck anchor after hauling himself to it (Kyle 2026-12-15: "as of now when I reach the anchor I just
 * fall down again"). What holds him is an invisible shulker, the one mob everything stands on in vanilla, on both
 * platforms; it rides a display so it isn't pulled onto the block grid.
 */
final class HadalPerch {
    static final String TAG = "hel_anchor_perch";

    private record Step(BlockDisplay base, Shulker shulker, Vector top) {
    }

    private final Plugin plugin;
    private final Map<UUID, Step> steps = new HashMap<>();

    HadalPerch(Plugin plugin) {
        this.plugin = plugin;
    }

    boolean on(UUID owner) {
        return steps.containsKey(owner);
    }

    /** Puts {@code p} on top of the anchor. @return false when there is no room to stand there. */
    boolean stand(HadalKnell.Anchor a, Player p) {
        Vector top = AnchorFx.perch(a.seen(), a.seenFace());
        Location feet = top.toLocation(a.world);
        for (double dy : new double[]{0.05, 1, 1.75}) if (!feet.clone().add(0, dy, 0).getBlock().isPassable()) return false;
        remove(a.owner);
        BlockDisplay base = a.world.spawn(feet.clone().subtract(0, 0.8, 0), BlockDisplay.class, e -> {
            e.setPersistent(false);
            e.addScoreboardTag(TAG);
        });
        Shulker sh = a.world.spawn(feet.clone().subtract(0, 0.8, 0), Shulker.class, e -> {
            e.setAI(false);
            e.setInvisible(true);
            e.setInvulnerable(true);
            e.setSilent(true);
            e.setGravity(false);
            e.setPersistent(false);
            e.addScoreboardTag(TAG);
            e.setMetadata("NPC", new FixedMetadataValue(plugin, true));   // every target filter skips it
            var scale = e.getAttribute(Attribute.SCALE);
            if (scale != null) scale.setBaseValue(0.8);
        });
        base.addPassenger(sh);
        steps.put(a.owner, new Step(base, sh, top));
        Location to = feet.clone();
        to.setY(to.getY() + 0.03);
        to.setYaw(p.getLocation().getYaw());
        to.setPitch(p.getLocation().getPitch());
        p.teleport(to);
        p.setVelocity(new Vector());
        p.setFallDistance(0);
        return true;
    }

    /** Gone once the anchor moves or he has left it. */
    void tick(HadalKnell.Anchor a, Player p) {
        Step s = steps.get(a.owner);
        if (s == null) return;
        if (a.state != HadalKnell.State.STUCK || !s.shulker().isValid() || p.getWorld() != a.world
                || p.getLocation().toVector().distanceSquared(s.top()) > 9) remove(a.owner);
    }

    void remove(UUID owner) {
        Step s = steps.remove(owner);
        if (s == null) return;
        s.shulker().remove();
        s.base().remove();
    }
}
