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
 * chain. Bedrock: the pack's anchor3d_&lt;p0..p6|lie&gt; entity on a carrier (an entity there only turns by yaw, so every 30
 * degrees of pitch is its own entity), and its chain is chain3d_0..6 the same way (2 blocks a piece, every 15 degrees).
 */
public final class AnchorFx {
    /** Drawn size (the model is 2.4 blocks tall at 1). */
    public static final double SCALE = 0.9;
    /** Ring and crown tip, blocks from the model's centre at SCALE. */
    private static final double RING = 14 / 16.0 * SCALE, TIP = 21 / 16.0 * SCALE;
    /** How deep the crown bites in. */
    private static final double BITE = 0.85;

    /** A loop of chain round a mob. */
    public record Loop(Vector at, double radius) {
    }

    private record Piece(TextDisplay e, String entity) {
    }

    /** Where he can stand on an anchor stuck at {@code pos} with its crown pointing along {@code face}. */
    public static Vector perch(Vector pos, Vector face) {
        Vector c = pos.clone().subtract(face.clone().multiply(TIP - BITE));
        if (face.getY() > 0.8) return c.subtract(new Vector(0, 0.9, 0));                  // in a ceiling: on the ring
        return c.add(new Vector(0, 0.35 + 0.65 * Math.abs(Math.min(0, face.getY())), 0));
    }

    public enum Pose { FLY, STUCK, LIE }

    private final Plugin plugin;
    private final PlatformService platforms;
    private final double viewRange;

    public AnchorFx(Plugin plugin, PlatformService platforms, double viewRange) {
        this.plugin = plugin;
        this.platforms = platforms;
        this.viewRange = viewRange;
    }

    public SeaDome dome(Location at, double radius) {
        return new SeaDome(this, plugin, at, radius);
    }

    public MawFx maw(BubbleFx chunks, Location at, double radius) {
        return new MawFx(this, chunks, plugin, at, radius);
    }

    public GhostBell bell(Location at) {
        return new GhostBell(this, plugin, at);
    }

    public EclipseVeil veil() {
        return new EclipseVeil(this, plugin);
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
        private int glide = 1;

        /** Over how many ticks clients glide it to its next place (1 = at once; the Anchor Boat: as smooth as its seat). */
        public void glide(int ticks) {
            if (ticks == glide) return;
            glide = ticks;
            if (java != null) java.setTeleportDuration(ticks == 1 ? 2 : ticks);
            if (bedrock != null) bedrock.setTeleportDuration(ticks);
        }

        private final List<ItemDisplay> links = new ArrayList<>(), rings = new ArrayList<>();
        private final List<Piece> pieces = new ArrayList<>(), ringPieces = new ArrayList<>();

        /** The hanging chain, one entry a node: offset from the tight line, its speed, where the tight line was. */
        private final List<Vector[]> rope = new ArrayList<>();

        private Drawn() {
        }

        /**
         * The chain with weight (Kyle 2026-12-16: "could be improved more"): between the points it is held at, its nodes
         * hang down as far as the spare length allows, lie on the ground, and lag behind when the line moves, so it
         * swings. {@code slack} 0 = pulled tight; {@code capacity} = its length (the nearer he is, the more hangs loose).
         */
        private List<Vector> hang(World w, List<Vector> pts, double slack, double capacity) {
            double total = 0;
            for (int i = 1; i < pts.size(); i++) total += pts.get(i - 1).distance(pts.get(i));
            double spare = total >= capacity ? 0 : 0.5 * Math.sqrt(capacity * capacity - total * total);
            List<Vector> out = new ArrayList<>();
            out.add(pts.get(0));
            int n = 0;
            for (int i = 1; i < pts.size(); i++) {
                Vector a = pts.get(i - 1), b = pts.get(i);
                double len = a.distance(b);
                double deep = slack * Math.max(Math.min(1.2, len * 0.11), Math.min(3, spare * len / Math.max(1, total) * 0.8));
                int k = (int) Math.min(40, Math.max(1, Math.round(len / 1.4)));
                for (int q = 1; q < k; q++, n++) {
                    double t = q / (double) k, most = deep * 4 * t * (1 - t);
                    Vector base = a.clone().multiply(1 - t).add(b.clone().multiply(t));
                    if (n == rope.size()) rope.add(new Vector[]{new Vector(), new Vector(), base.clone()});
                    Vector[] r = rope.get(n);
                    Vector off = r[0], v = r[1], shift = base.clone().subtract(r[2]);
                    r[2] = base.clone();
                    if (shift.lengthSquared() > 9) shift.zero();
                    double loose = 0.05 + 0.5 * Math.min(1, most);
                    off.subtract(shift.multiply(Math.min(0.7, loose)));                 // it lags behind the moving line
                    v.setY(v.getY() - 0.07).multiply(0.82);
                    off.add(v);
                    double h = Math.hypot(off.getX(), off.getZ());
                    if (h > 1e-6) {
                        double keep = Math.min(h, loose) / h * 0.84;                    // and swings back under it
                        off.setX(off.getX() * keep).setZ(off.getZ() * keep);
                    }
                    if (off.getY() < -most) {
                        off.setY(off.getY() + (-most - off.getY()) * 0.5);              // the rest is pulled up, not snapped up
                        v.setY(0);
                    }
                    if (off.getY() > 0.4) off.setY(0.4);
                    Vector at = base.clone().add(off);
                    for (int c = 0; c < 4; c++) {                                       // it lies on what is under it
                        var block = at.toLocation(w).getBlock();
                        if (block.isPassable()) break;
                        double top = block.getBoundingBox().getMaxY() + 0.09;
                        if (top > base.getY() + 0.01) {                                 // a wall, not a floor: stay on the line
                            at = base.clone();
                            break;
                        }
                        if (at.getY() >= top) break;
                        at.setY(top);
                    }
                    off.copy(at.clone().subtract(base));
                    out.add(at);
                }
                out.add(b);
            }
            while (rope.size() > n) rope.remove(rope.size() - 1);
            return out;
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
            double pitch = Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, face.getY()))));
            String p = pose == Pose.LIE ? "lie" : "p" + Math.round((pitch + 90) / 30);
            Location l = at.clone();
            l.setYaw(Math.hypot(face.getX(), face.getZ()) < 0.05 ? (bedrock == null ? 0 : bedrock.getYaw()) : VoidFx.yaw(face));
            l.setPitch(0);
            if (bedrock != null && bedrock.isValid() && bedrock.getWorld() == l.getWorld() && p.equals(bedrockPose)) {
                bedrock.teleport(l);
                show(bedrock, viewers);
                return;
            }
            TextDisplay old = bedrock;
            bedrock = viewers.isEmpty() ? null : carrier(l, "hel_weapons:anchor3d_" + p, SCALE, viewers);
            bedrockPose = p;
            if (old != null) endCarrier(old);
        }

        /**
         * The chain along {@code pts} (ring, bends, looped mobs, his hand), drawn with {@code slack} 0..1 (it sags until
         * he pulls it taut), and a loop of it round every mob in {@code loops}.
         */
        public void chain(World w, List<Vector> pts, double slack, List<Loop> loops, double capacity) {
            List<Vector> line = hang(w, pts, slack, capacity);
            // a long chain is drawn with fewer, longer pieces: each one is a packet to every viewer every tick, and a
            // 100-block great throw flooded the players' connections (Kyle on live, 2026-12-17: the anchor stuttered)
            double total = 0;
            for (int i = 1; i < line.size(); i++) total += line.get(i - 1).distance(line.get(i));
            double javaLink = Math.max(1, total / 40), bedrockPiece = Math.max(2, total / 22);
            int n = 0, m = 0;
            for (int i = 1; i < line.size(); i++) {
                Vector a = line.get(i - 1), d = line.get(i).clone().subtract(a);
                double len = d.length();
                if (len < 0.05) continue;
                d.multiply(1 / len);
                int k = (int) Math.max(1, Math.round(len / javaLink));
                double seg = len / k;
                for (int q = 0; q < k && n < 110; q++) {
                    Location at = a.clone().add(d.clone().multiply((q + 0.5) * seg)).toLocation(w);
                    if (link(links, n, at, "hel_weapons:fx/hadal_chain", turned(d, 0.9, seg * 1.02))) n++;
                }
                int kb = (int) Math.max(1, Math.ceil(len / bedrockPiece - 0.05));
                for (int q = 0; q < kb && m < 52; q++) {
                    Location at = a.clone().add(d.clone().multiply((q + 0.5) * len / kb)).toLocation(w);
                    Vector up = d.getY() < 0 ? d.clone().multiply(-1) : d;
                    int step = (int) Math.round(Math.toDegrees(Math.asin(Math.min(1, up.getY()))) / 15);
                    at.setYaw(step == 6 ? 0 : VoidFx.yaw(up));
                    if (piece(pieces, m, at, "hel_weapons:chain3d_" + step, Math.min(2.5, len / kb / 2))) m++;
                }
            }
            trim(links, n);
            trimPieces(pieces, m);
            n = 0;
            m = 0;
            for (Loop l : loops) {
                Location at = l.at().toLocation(w);
                double k = l.radius() / (9 / 16.0);
                if (link(rings, n, at, "hel_weapons:fx/hadal_ring", new Transformation(new Vector3f(), new Quaternionf(),
                        new Vector3f((float) k, (float) Math.min(1.2, k), (float) k), new Quaternionf()))) n++;
                if (piece(ringPieces, m, at, "hel_weapons:chain3d_ring", k)) m++;
            }
            trim(rings, n);
            trimPieces(ringPieces, m);
        }

        /** Kraken's Maw: sticky strands from {@code from} to every point of {@code to}, stretching as they need. */
        public void strands(World w, Vector from, List<Vector> to) {
            int n = 0, m = 0;
            for (Vector end : to) {
                Vector d = end.clone().subtract(from);
                double len = d.length();
                if (len < 0.4) continue;
                d.multiply(1 / len);
                if (link(links, n, from.clone().add(end).multiply(0.5).toLocation(w), "hel_weapons:fx/goo_strand", turned(d, 1.1, len))) n++;
                int k = (int) Math.max(1, Math.ceil(len / 2.6));
                Vector up = d.getY() < 0 ? d.clone().multiply(-1) : d;
                int step = (int) Math.round(Math.toDegrees(Math.asin(Math.min(1, up.getY()))) / 15);
                for (int q = 0; q < k; q++) {
                    Location at = from.clone().add(d.clone().multiply((q + 0.5) * len / k)).toLocation(w);
                    at.setYaw(step == 6 ? 0 : VoidFx.yaw(up));
                    if (piece(pieces, m, at, "hel_weapons:goo3d_" + step, len / k / 2)) m++;
                }
            }
            trim(links, n);
            trimPieces(pieces, m);
        }

        private boolean link(List<ItemDisplay> list, int n, Location at, String model, Transformation t) {
            if (!at.isChunkLoaded()) return false;
            List<Player> j = viewers(at, false);
            ItemDisplay l = n < list.size() ? list.get(n) : null;
            if (l != null && (!l.isValid() || l.getWorld() != at.getWorld())) {
                l.remove();
                l = null;
            }
            if (l == null) {
                if (j.isEmpty()) return false;
                l = display(at, model, 1);
                if (n < list.size()) list.set(n, l);
                else list.add(l);
            }
            if (l.getLocation().distanceSquared(at) > 4e-4) l.teleport(at);    // only what changed is sent
            if (!t.equals(l.getTransformation())) {
                l.setInterpolationDelay(0);
                l.setInterpolationDuration(1);
                l.setTransformation(t);
            }
            show(l, j);
            return true;
        }

        private boolean piece(List<Piece> list, int n, Location at, String entity, double scale) {
            if (!WeaponFxEvent.listened() || !at.isChunkLoaded()) return false;
            List<Player> b = viewers(at, true);
            if (b.isEmpty()) return false;
            Piece old = n < list.size() ? list.get(n) : null;
            if (old != null && old.e().isValid() && old.e().getWorld() == at.getWorld() && old.entity().equals(entity)) {
                if (old.e().getLocation().distanceSquared(at) > 4e-4 || Math.abs(old.e().getLocation().getYaw() - at.getYaw()) > 0.5) old.e().teleport(at);
                show(old.e(), b);
                return true;
            }
            if (old != null) endCarrier(old.e());
            Piece now = new Piece(carrier(at, entity, scale, b), entity);
            if (n < list.size()) list.set(n, now);
            else list.add(now);
            return true;
        }

        private void trim(List<ItemDisplay> list, int n) {
            while (list.size() > n) list.remove(list.size() - 1).remove();
        }

        private void trimPieces(List<Piece> list, int n) {
            while (list.size() > n) endCarrier(list.remove(list.size() - 1).e());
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
            trim(links, 0);
            trim(rings, 0);
            trimPieces(pieces, 0);
            trimPieces(ringPieces, 0);
            rope.clear();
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

    /** A Bedrock-only carrier drawn as the pack's {@code entity}. */
    TextDisplay carrier(Location at, String entity, double scale, List<Player> viewers) {
        TextDisplay d = at.getWorld().spawn(at, TextDisplay.class, e -> {
            e.setPersistent(false);
            e.setVisibleByDefault(false);
            e.setText("");
            e.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            e.setTeleportDuration(1);
            e.addScoreboardTag("hel_weapons_carrier");
            WeaponFxEvent.fire(Map.of("type", "carrier", "uuid", e.getUniqueId(), "entity", entity, "scale", scale));
        });
        for (Player v : viewers) v.showEntity(plugin, d);
        return d;
    }

    ItemDisplay display(Location at, String model, int glide) {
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

    static void endCarrier(Entity carrier) {
        carrier.remove();
        WeaponFxEvent.fire(Map.of("type", "carrier_end", "uuid", carrier.getUniqueId()));
    }

    List<Player> viewers(Location at, boolean bedrock) {
        List<Player> out = new ArrayList<>(2);
        for (Player v : at.getWorld().getPlayers()) {
            if (platforms.isBedrock(v) == bedrock && v.getLocation().distanceSquared(at) <= viewRange * viewRange) out.add(v);
        }
        return out;
    }
}
