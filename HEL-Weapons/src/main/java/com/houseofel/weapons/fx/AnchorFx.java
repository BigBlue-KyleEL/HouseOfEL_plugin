package com.houseofel.weapons.fx;

import com.houseofel.weapons.PlatformService;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The Hadal Knell out of his hand, as a real 3D anchor (tools/weapons/make_anchor3d.py; Kyle 2026-12-14: rusted, chunky,
 * as big as the character). Java: an item_display turned crown first along its flight, plus one display a block of
 * chain. Bedrock: the pack's anchor3d_&lt;fly|stuck|lie&gt; entity on a carrier (an entity there only turns by yaw, so each
 * pose is its own entity); its chain stays the textured particle quads.
 */
public final class AnchorFx {
    /** Drawn size (the model is 2.4 blocks tall at 1). */
    public static final double SCALE = 0.9;
    /** Ring and crown tip, blocks from the model's centre at SCALE. */
    private static final double RING = 14 / 16.0 * SCALE, TIP = 21 / 16.0 * SCALE;
    /** How deep the crown bites in. */
    private static final double BITE = 0.45;

    public enum Pose { FLY, STUCK, LIE }

    private final Plugin plugin;
    private final PlatformService platforms;
    private final double viewRange;

    public AnchorFx(Plugin plugin, PlatformService platforms, double viewRange) {
        this.plugin = plugin;
        this.platforms = platforms;
        this.viewRange = viewRange;
    }

    public Drawn drawn() {
        return new Drawn();
    }

    /** One anchor being drawn. draw() every tick; remove() when it's back in hand. */
    public final class Drawn {
        private ItemDisplay java;
        private TextDisplay bedrock;
        private String bedrockPose = "";
        private Vector lastFace = new Vector(0, -1, 0);
        private final List<ItemDisplay> links = new ArrayList<>();

        private Drawn() {
        }

        /**
         * @param pos   where the game has the anchor (its biting point when stuck)
         * @param face  unit vector the crown points along
         * @return where the ring is: the chain starts there
         */
        public Vector draw(World w, Vector pos, Vector face, Pose pose) {
            Vector c = pos.clone();
            if (pose == Pose.STUCK) c.subtract(face.clone().multiply(TIP - BITE));
            else if (pose == Pose.LIE) c.add(new Vector(0, 0.15, 0));
            Location at = c.toLocation(w);
            List<Player> j = viewers(at, false), b = viewers(at, true);
            if (java != null && (!java.isValid() || java.getWorld() != w)) dropJava();
            if (java == null && !j.isEmpty()) {
                java = display(at, "hel_weapons:fx/hadal_anchor", 2);
                java.setTransformation(turned(face, SCALE, SCALE));
                lastFace = face.clone();
            }
            if (java != null) {
                java.teleport(at);
                if (lastFace.distanceSquared(face) > 1e-4) {
                    java.setInterpolationDelay(0);
                    java.setInterpolationDuration(2);
                    java.setTransformation(turned(face, SCALE, SCALE));
                    lastFace = face.clone();
                }
                show(java, j);
            }
            bedrock(at, face, pose, b);
            return c.subtract(face.clone().multiply(RING));
        }

        private void bedrock(Location at, Vector face, Pose pose, List<Player> viewers) {
            if (!WeaponFxEvent.listened()) return;
            // stuck into a wall reads as "flying": crown level, not down
            String p = pose == Pose.LIE ? "lie" : pose == Pose.STUCK && face.getY() < -0.55 ? "stuck" : "fly";
            Location l = at.clone();
            l.setYaw(Math.hypot(face.getX(), face.getZ()) < 0.05 ? (bedrock == null ? 0 : bedrock.getYaw()) : VoidFx.yaw(face));
            l.setPitch(0);
            if (bedrock != null && bedrock.isValid() && bedrock.getWorld() == l.getWorld() && p.equals(bedrockPose)) {
                bedrock.teleport(l);
                show(bedrock, viewers);
                return;
            }
            TextDisplay old = bedrock;
            bedrock = null;
            if (!viewers.isEmpty()) {
                bedrock = l.getWorld().spawn(l, TextDisplay.class, e -> {
                    e.setPersistent(false);
                    e.setVisibleByDefault(false);
                    e.setText("");
                    e.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                    e.setTeleportDuration(1);
                    e.addScoreboardTag("hel_weapons_carrier");
                    WeaponFxEvent.fire(Map.of("type", "carrier", "uuid", e.getUniqueId(), "entity", "hel_weapons:anchor3d_" + p, "scale", SCALE));
                });
                bedrockPose = p;
                for (Player v : viewers) v.showEntity(plugin, bedrock);
            }
            if (old != null) endCarrier(old);
        }

        /** Java's chain: one block of links per display along {@code pts} (ring, bends, his hand). */
        public void chain(World w, List<Vector> pts) {
            int n = 0;
            for (int i = 1; i < pts.size(); i++) {
                Vector a = pts.get(i - 1), d = pts.get(i).clone().subtract(a);
                double len = d.length();
                if (len < 0.05) continue;
                d.multiply(1 / len);
                int k = (int) Math.max(1, Math.round(len));
                double seg = len / k;
                for (int q = 0; q < k && n < 40; q++) {
                    Location at = a.clone().add(d.clone().multiply((q + 0.5) * seg)).toLocation(w);
                    ItemDisplay l = n < links.size() ? links.get(n) : null;
                    if (l != null && (!l.isValid() || l.getWorld() != w)) {
                        l.remove();
                        l = null;
                    }
                    if (l == null) {
                        if (viewers(at, false).isEmpty()) return;
                        l = display(at, "hel_weapons:fx/hadal_chain", 1);
                        if (n < links.size()) links.set(n, l);
                        else links.add(l);
                    }
                    l.teleport(at);
                    l.setInterpolationDelay(0);
                    l.setInterpolationDuration(1);
                    l.setTransformation(turned(d, 0.9, seg * 1.02));
                    show(l, viewers(at, false));
                    n++;
                }
            }
            while (links.size() > n) links.remove(links.size() - 1).remove();
        }

        private void show(Entity e, List<Player> viewers) {
            for (Player v : viewers) if (!v.canSee(e)) v.showEntity(plugin, e);
        }

        private void dropJava() {
            if (java != null) java.remove();
            java = null;
        }

        public void remove() {
            dropJava();
            links.forEach(Entity::remove);
            links.clear();
            if (bedrock != null) endCarrier(bedrock);
            bedrock = null;
        }
    }

    /** The model's crown (-y) along {@code face}; its arms level when it can be, so it lies flat and flies steady. */
    public static Transformation turned(Vector face, double width, double length) {
        Vector y = face.clone().multiply(-1).normalize();
        Vector ref = Math.abs(y.getY()) > 0.95 ? new Vector(0, 0, 1) : new Vector(0, 1, 0);
        Vector z = ref.subtract(y.clone().multiply(ref.dot(y))).normalize(), x = y.getCrossProduct(z);
        Quaternionf q = new Quaternionf().setFromNormalized(new Matrix3f(
                (float) x.getX(), (float) x.getY(), (float) x.getZ(), (float) y.getX(), (float) y.getY(), (float) y.getZ(),
                (float) z.getX(), (float) z.getY(), (float) z.getZ()));
        return new Transformation(new Vector3f(), q, new Vector3f((float) width, (float) length, (float) width), new Quaternionf());
    }

    /** Dirt, stone... thrown up from the block under {@code at}: something heavy touched the ground. Java viewers. */
    public void groundDust(Location at, int n, double spread, double speed) {
        BlockData data = null;
        for (int dy = 0; dy <= 2 && data == null; dy++) {
            var b = at.clone().subtract(0, dy * 0.6, 0).getBlock();
            if (b.getType().isSolid()) data = b.getBlockData();
        }
        if (data == null) return;
        for (Player v : viewers(at, false)) v.spawnParticle(Particle.BLOCK, at, n, spread, 0.1, spread, speed, data);
    }

    private ItemDisplay display(Location at, String model, int glide) {
        ItemStack stack = new ItemStack(Material.PAPER);
        ItemMeta meta = stack.getItemMeta();
        meta.setItemModel(NamespacedKey.fromString(model));
        stack.setItemMeta(meta);
        Location l = at.clone();
        l.setYaw(0);
        l.setPitch(0);
        return l.getWorld().spawn(l, ItemDisplay.class, e -> {
            e.setPersistent(false);
            e.setVisibleByDefault(false);
            e.setItemStack(stack);
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            e.setTeleportDuration(glide);
            e.addScoreboardTag("hel_weapons_carrier");
        });
    }

    private static void endCarrier(Entity carrier) {
        carrier.remove();
        WeaponFxEvent.fire(Map.of("type", "carrier_end", "uuid", carrier.getUniqueId()));
    }

    private List<Player> viewers(Location at, boolean bedrock) {
        List<Player> out = new ArrayList<>(2);
        for (Player v : at.getWorld().getPlayers()) {
            if (platforms.isBedrock(v) == bedrock && v.getLocation().distanceSquared(at) <= viewRange * viewRange) out.add(v);
        }
        return out;
    }
}
