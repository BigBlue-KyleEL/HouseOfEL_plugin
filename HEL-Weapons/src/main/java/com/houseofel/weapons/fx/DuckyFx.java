package com.houseofel.weapons.fx;

import com.houseofel.weapons.PlatformService;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;

/**
 * ducky's effects (Claude Duet 2026-12-11), Miku teal on the Style Guide structure (white-hot highlight, turquoise body,
 * deep teal depths), crisp pixels. Bedrock viewers: pack particles hel_weapons:note / chop_ring / pop_teal (shared chunk
 * particle); Java viewers (ducky himself is on Java): the vanilla note particle in turquoise + crisp dust, sent only to
 * Java players. Chunks go through {@link BubbleFx#chunks} (sheet "teal").
 */
public final class DuckyFx {
    /** Vanilla note colour: 9 / 24 (turquoise; and a 9 for the Mi-Ku joke). */
    private static final double NOTE_COLOUR = 9 / 24.0;
    public static final Color TEAL = Color.fromRGB(57, 197, 187), TEAL_HI = Color.fromRGB(134, 238, 226),
            WHITE = Color.fromRGB(250, 255, 254), TEAL_DK = Color.fromRGB(18, 120, 120);

    private final PlatformService platforms;
    private final BubbleFx chunks;
    private final double viewRange;
    private final org.bukkit.plugin.Plugin plugin;
    private final VoidFx bolts;

    public DuckyFx(org.bukkit.plugin.Plugin plugin, PlatformService platforms, BubbleFx chunks, double viewRange) {
        this.plugin = plugin;
        this.platforms = platforms;
        this.chunks = chunks;
        this.viewRange = viewRange;
        this.bolts = new VoidFx(plugin, platforms, viewRange);
    }

    // ------------------------------------------------------------------ round 2 (Kyle 2026-12-14): standard style

    /** One electric teal bolt (make_ducky_fx: the void bolt shapes in teal), lying along {@code yaw}; crumbles fast. */
    public void bolt(World w, Vector at, float yaw, float roll, double scale) {
        int v = ThreadLocalRandom.current().nextInt(VoidFx.BOLT_VARIANTS);
        bolts.bolt(w, at, yaw, "hel_weapons:ducky_bolt_" + v, "hel_weapons:fx/ducky_bolt_" + v + "_", 2, roll, scale);
    }

    /** n bolts shooting out flat from {@code c}, evenly round (a landing, the mode switch's flash). */
    public void boltBurst(World w, Vector c, int n, double r, double scale) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        double start = rnd.nextDouble(360);
        for (int i = 0; i < n; i++) {
            double deg = start + i * 360.0 / n;
            double a = Math.toRadians(deg);
            Vector dir = new Vector(-Math.sin(a), 0, Math.cos(a));   // Minecraft yaw: facing (-sin, 0, cos)
            Vector at = c.clone().add(dir.multiply(r)).add(new Vector(0, rnd.nextDouble(-0.2, 0.4), 0));
            bolt(w, at, (float) deg, (float) rnd.nextDouble(360), scale);
        }
    }

    /** Aura Mode's aura round a player (3D notes + cubes on spinning rings). Move it every tick; remove at the end. */
    public Aura aura(Player owner) {
        return new Aura(owner.getUniqueId());
    }

    public final class Aura {
        private final UUID owner;
        private org.bukkit.entity.TextDisplay bedrock;
        private org.bukkit.entity.ItemDisplay java;
        private double bedrockScale, javaScale;
        private final List<UUID> shown = new ArrayList<>();
        private int age;
        private float angle;
        private boolean gone;

        private Aura(UUID owner) {
            this.owner = owner;
        }

        /** Centre the rings on {@code at}, drawn at {@code scale} (1 = round his body; bigger = the channel closing in). */
        public void follow(Location at, double scale) {
            if (gone) return;
            age++;
            try {
                World w = at.getWorld();
                if (WeaponFxEvent.listened()) {
                    boolean resize = bedrock != null && Math.abs(scale - bedrockScale) > bedrockScale * 0.12;
                    if (bedrock == null || !bedrock.isValid() || resize || (bedrock.getWorld() != w)) {
                        List<Player> b = viewers(at, true);
                        org.bukkit.entity.TextDisplay old = bedrock;
                        bedrock = b.isEmpty() ? null : carrier(at, "hel_weapons:ducky_aura", scale, b);
                        if (old != null) endCarrier(old);
                        bedrockScale = scale;
                    } else {
                        bedrock.teleport(at);
                    }
                }
                if (java == null || !java.isValid() || java.getWorld() != w) {
                    if (java != null) java.remove();
                    List<Player> j = viewers(at, false);
                    java = j.isEmpty() ? null : javaDisplay(at, scale, j);
                    javaScale = scale;
                } else {
                    java.teleport(at);
                    if (age % 10 == 0 || Math.abs(scale - javaScale) > 0.02) {   // the spin, glided by the client
                        angle += age % 10 == 0 ? 0.9f : 0;
                        java.setInterpolationDelay(0);
                        java.setInterpolationDuration(10);
                        float s = (float) scale;
                        java.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(),
                                new org.joml.Quaternionf().rotateY(angle), new org.joml.Vector3f(s, s, s), new org.joml.Quaternionf()));
                        javaScale = scale;
                    }
                }
                if (age % 20 == 0) showNewcomers(at);
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "[ducky fx] aura failed", e);
            }
        }

        private void showNewcomers(Location at) {
            for (Player v : at.getWorld().getPlayers()) {
                if (shown.contains(v.getUniqueId()) || v.getLocation().distanceSquared(at) > viewRange * viewRange) continue;
                org.bukkit.entity.Entity e = platforms.isBedrock(v) ? bedrock : java;
                if (e != null && e.isValid()) {
                    v.showEntity(plugin, e);
                    shown.add(v.getUniqueId());
                }
            }
        }

        public void remove() {
            if (gone) return;
            gone = true;
            if (bedrock != null) endCarrier(bedrock);
            if (java != null) java.remove();
        }

        private org.bukkit.entity.TextDisplay carrier(Location at, String entity, double scale, List<Player> viewers) {
            org.bukkit.entity.TextDisplay c = at.getWorld().spawn(at, org.bukkit.entity.TextDisplay.class, e -> {
                e.setPersistent(false);
                e.setVisibleByDefault(false);
                e.setText("");
                e.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                e.setTeleportDuration(1);
                e.addScoreboardTag("hel_weapons_carrier");
                WeaponFxEvent.fire(Map.of("type", "carrier", "uuid", e.getUniqueId(), "entity", entity, "scale", scale));
            });
            for (Player v : viewers) {
                v.showEntity(plugin, c);
                if (!shown.contains(v.getUniqueId())) shown.add(v.getUniqueId());
            }
            return c;
        }

        private org.bukkit.entity.ItemDisplay javaDisplay(Location at, double scale, List<Player> viewers) {
            float s = (float) scale;
            org.bukkit.inventory.ItemStack stack = new org.bukkit.inventory.ItemStack(org.bukkit.Material.PAPER);
            org.bukkit.inventory.meta.ItemMeta meta = stack.getItemMeta();
            meta.setItemModel(org.bukkit.NamespacedKey.fromString("hel_weapons:fx/ducky_aura"));
            stack.setItemMeta(meta);
            org.bukkit.entity.ItemDisplay d = at.getWorld().spawn(at, org.bukkit.entity.ItemDisplay.class, e -> {
                e.setPersistent(false);
                e.setVisibleByDefault(false);
                e.setItemStack(stack);
                e.setItemDisplayTransform(org.bukkit.entity.ItemDisplay.ItemDisplayTransform.NONE);
                e.setBrightness(new org.bukkit.entity.Display.Brightness(15, 15));
                e.setShadowRadius(0);
                e.setTeleportDuration(1);
                e.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.Quaternionf(),
                        new org.joml.Vector3f(s, s, s), new org.joml.Quaternionf()));
                e.addScoreboardTag("hel_weapons_carrier");
            });
            for (Player v : viewers) {
                v.showEntity(plugin, d);
                if (!shown.contains(v.getUniqueId())) shown.add(v.getUniqueId());
            }
            return d;
        }
    }

    /** Dirt / stone thrown up at {@code at}, following the ground up to 2 blocks up or down (Java). @return that ground spot, or null. */
    public Location groundBurst(Location at, int n, double spread) {
        Location l = at.clone().add(0, 2, 0);
        for (int dy = 0; dy < 5; dy++, l.subtract(0, 1, 0)) {
            org.bukkit.block.Block b = l.getBlock();
            if (!b.getType().isSolid()) continue;
            if (dy == 0) return null;   // inside a wall
            Location top = new Location(l.getWorld(), at.getX(), b.getY() + 1.1, at.getZ());
            for (Player v : viewers(at, false)) v.spawnParticle(Particle.BLOCK, top, n, spread, 0.1, spread, 0.25, b.getBlockData());
            return top;
        }
        return null;
    }

    /** One step of the Chop's shockwave: the ground jumps all round at radius r (dirt for Java, teal chunks for both). */
    public void shockwave(Location centre, double r) {
        int n = (int) Math.max(8, Math.PI * 2 * r / 1.2);
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            Location top = groundBurst(centre.clone().add(Math.cos(a) * r, 0, Math.sin(a) * r), 7, 0.4);
            if (top != null && i % 4 == 0) chunks(top.getWorld(), top.toVector(), 4, 0.3, 3.5, 0.1, 0.4, -10);
        }
    }

    /** The Chop's giant leek for Bedrock viewers: the pack's entities animate themselves (leek_rise, then leek_slam). */
    public BedrockLeek bedrockLeek() {
        return new BedrockLeek();
    }

    public final class BedrockLeek {
        private org.bukkit.entity.TextDisplay e;

        /** Every tick of the stance. */
        public void rise(Location hands, float yaw) {
            if (e == null || !e.isValid()) e = spawn(hands, yaw, "hel_weapons:leek_rise", 1);
            else e.teleport(hands);
        }

        public void slam(Location hands, float yaw, double size) {
            remove();
            Location low = hands.clone().subtract(0, 1.0, 0);   // its hands don't drop with it: start lower
            e = spawn(low, yaw, "hel_weapons:leek_slam", size);
        }

        private org.bukkit.entity.TextDisplay spawn(Location at, float yaw, String entity, double scale) {
            List<Player> b = viewers(at, true);
            if (b.isEmpty() || !WeaponFxEvent.listened()) return null;
            Location l = at.clone();
            l.setYaw(yaw);
            l.setPitch(0);
            org.bukkit.entity.TextDisplay c = l.getWorld().spawn(l, org.bukkit.entity.TextDisplay.class, t -> {
                t.setPersistent(false);
                t.setVisibleByDefault(false);
                t.setText("");
                t.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                t.addScoreboardTag("hel_weapons_carrier");
                WeaponFxEvent.fire(Map.of("type", "carrier", "uuid", t.getUniqueId(), "entity", entity, "scale", scale));
            });
            for (Player v : b) v.showEntity(plugin, c);
            return c;
        }

        public void remove() {
            if (e != null) endCarrier(e);
            e = null;
        }
    }

    private static void endCarrier(org.bukkit.entity.Entity carrier) {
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

    /** A flying note at {@code pos} moving {@code perTick} blocks along unit {@code dir}; size = half size in blocks. */
    public void note(World w, Vector pos, Vector dir, double perTick, double size, double life) {
        Location at = pos.toLocation(w);
        BedrockFx.particleVars(at, "hel_weapons:note", viewRange, Map.of("dx", dir.getX(), "dy", dir.getY(),
                "dz", dir.getZ(), "spd", perTick * 20, "size", size, "life", life));
        for (Player v : java(at)) {
            v.spawnParticle(Particle.NOTE, at, 0, NOTE_COLOUR, 0, 0, 1, null, true);
            v.spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, new Particle.DustOptions(TEAL_HI, 0.7f), true);
        }
    }

    /** A burst of notes (Encore). */
    public void noteBurst(World w, Vector pos, int n, double r) {
        Location at = pos.toLocation(w);
        for (int i = 0; i < Math.min(n, 12); i++) {
            double a = i * Math.PI * 2 / Math.min(n, 12);
            Vector d = new Vector(Math.cos(a), 0.35, Math.sin(a)).normalize();
            note(w, pos, d, r / 8, 0.45, 0.4);
        }
        for (Player v : java(at)) v.spawnParticle(Particle.NOTE, at, n, r * 0.5, r * 0.4, r * 0.5, 1, null, true);
    }

    public void chunks(World w, Vector pos, int n, double r, double spd, double px, double life, double g) {
        chunks.chunks(w, pos, "teal", n, r, spd, px, life, g);
    }

    /** The Chop's shockwave: teal pixels racing out over the ground to radius r. */
    public void ring(World w, Vector pos, double r) {
        Location at = pos.toLocation(w);
        BedrockFx.particleVars(at, "hel_weapons:chop_ring", viewRange, Map.of("r", r));
        for (Player v : java(at)) {
            int n = Math.max(32, (int) (r * 10));
            for (int i = 0; i < n; i++) {
                double a = i * Math.PI * 2 / n;
                v.spawnParticle(Particle.DUST, at.clone().add(Math.cos(a) * r, 0.1, Math.sin(a) * r), 1, 0, 0, 0, 0,
                        new Particle.DustOptions(i % 2 == 0 ? TEAL_HI : TEAL, 1.4f), true);
            }
        }
    }

    /** Crisp teal dust around a point (channel glow build-up, stance), Java viewers; Bedrock gets chunks instead. */
    public void dust(World w, Vector pos, int n, double r, Color c, float size) {
        Location at = pos.toLocation(w);
        for (Player v : java(at)) v.spawnParticle(Particle.DUST, at, n, r, r, r, 0, new Particle.DustOptions(c, size), true);
    }

    private java.util.List<Player> java(Location at) {
        java.util.List<Player> out = new java.util.ArrayList<>(2);
        for (Player v : at.getWorld().getPlayers()) {
            if (!platforms.isBedrock(v) && v.getLocation().distanceSquared(at) <= viewRange * viewRange) out.add(v);
        }
        return out;
    }
}
