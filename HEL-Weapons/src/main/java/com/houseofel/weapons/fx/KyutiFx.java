package com.houseofel.weapons.fx;

import com.houseofel.weapons.PlatformService;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * KyutiCorgi's wind effects (Kit 1 "Steady Breeze", Claude Code 2026-12-14). Style Guide rule-2 structure in her wind
 * palette: near-white edge, sky-teal / mint body, slate-blue depths; crisp pixels, no glow. Hits crumble in ~1/3 s;
 * heals are small mint chunks rising.
 * <ul>
 *   <li>Bedrock viewers: pack particles {@code hel_weapons:wind_bolt} (a spinning pinwheel-blade shard), {@code
 *       wind_ring} (Clearing Wind), {@code kite} (Sunset Kite), the shared chunk particle with sheets {@code wind},
 *       {@code mint}, {@code leaf}; and 3D custom entities on a carrier (HEL-WeaponsExt): {@code wind_cubes} (a ring of
 *       big 3D wind cubes: Whirl, the Eye's tornado) and {@code pinwheel} (Pinwheel Post).</li>
 *   <li>Java viewers: crisp dust in the same colours, item crumbs for chunks, and item_displays for the 3D pieces
 *       ({@code hel_weapons:fx/kyuti_wind_cubes}, {@code kyuti_pinwheel}, {@code kyuti_kite}).</li>
 * </ul>
 * Phone budget: every effect has a capped count; the tornado is a few big cubes, not streaks.
 */
public final class KyutiFx {
    public static final Color EDGE = Color.fromRGB(240, 255, 252), TEAL = Color.fromRGB(110, 214, 206),
            MINT = Color.fromRGB(150, 236, 190), SLATE = Color.fromRGB(62, 86, 122), DEEP = Color.fromRGB(36, 48, 74),
            LEAF = Color.fromRGB(96, 180, 84);

    private final Plugin plugin;
    private final PlatformService platforms;
    private final BubbleFx chunks;
    private final double viewRange;
    private final Map<String, ItemStack> stacks = new HashMap<>();
    private final List<Piece> pieces = new ArrayList<>();
    private long tick;

    public KyutiFx(Plugin plugin, PlatformService platforms, BubbleFx chunks, double viewRange) {
        this.plugin = plugin;
        this.platforms = platforms;
        this.chunks = chunks;
        this.viewRange = viewRange;
        Bukkit.getScheduler().runTaskTimer(plugin, () -> tick++, 1L, 1L);
    }

    public double viewRange() {
        return viewRange;
    }

    // ------------------------------------------------------------------ particles

    /** One gust shard at {@code pos} flying along unit {@code dir} at {@code perTick} blocks; size = half size. */
    public void bolt(World w, Vector pos, Vector dir, double perTick, double size) {
        Location at = pos.toLocation(w);
        if (bedrock(at)) BedrockFx.particleVars(at, "hel_weapons:wind_bolt", viewRange, Map.of("dx", dir.getX(),
                "dy", dir.getY(), "dz", dir.getZ(), "spd", perTick * 20, "size", size, "frame", (double) (tick % 4),
                "life", 0.075));
        List<Player> java = java(at);
        if (java.isEmpty()) return;
        Particle.DustOptions edge = new Particle.DustOptions(EDGE, (float) (size * 3.2)),
                body = new Particle.DustOptions((tick & 1) == 0 ? TEAL : MINT, (float) (size * 4.5));
        Location back = at.clone().subtract(dir.clone().multiply(perTick * 0.5));
        for (Player v : java) {
            v.spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, edge, true);
            v.spawnParticle(Particle.DUST, back, 1, 0, 0, 0, 0, body, true);
        }
    }

    /**
     * A Breeze streak: one shard sent once, flying {@code perTick} blocks a tick along {@code dir} for {@code life}
     * seconds (it is a lasting effect while she holds). Java: a short dotted line of dust.
     */
    public void streak(World w, Vector start, Vector dir, double perTick, double life) {
        Location at = start.toLocation(w);
        if (bedrock(at)) BedrockFx.particleVars(at, "hel_weapons:wind_bolt", viewRange, Map.of("dx", dir.getX(),
                "dy", dir.getY(), "dz", dir.getZ(), "spd", perTick * 20, "size", 0.13, "frame", (double) (tick % 4),
                "life", life));
        List<Player> java = java(at);
        if (java.isEmpty()) return;
        double len = perTick * life * 20;
        int n = 4;
        for (int i = 1; i <= n; i++) {
            Location p = at.clone().add(dir.clone().multiply(len * i / n));
            Particle.DustOptions d = new Particle.DustOptions(i == n ? EDGE : (i % 2 == 0 ? MINT : TEAL), 0.8f);
            for (Player v : java) v.spawnParticle(Particle.DUST, p, 1, 0, 0, 0, 0, d, true);
        }
    }

    /** A gust ending / hitting: a few wind chunks crumbling, gone in ~1/3 s. */
    public void puff(World w, Vector pos, int n, double r) {
        chunks.chunks(w, pos, "wind", Math.min(n, 10), r, 2.0, 0.07, 0.3, -4);
    }

    /** A heal on someone: small mint chunks rising off them. */
    public void heal(World w, Vector feet, double height) {
        Vector mid = feet.clone().add(new Vector(0, height * 0.55, 0));
        Location at = mid.toLocation(w);
        if (bedrock(at)) BedrockFx.particleVars(at, "hel_weapons:pop_mint", viewRange, Map.of("n", 4.0, "r", 0.35,
                "spd", 0.35, "px", 0.07, "life", 0.5, "g", 2.5));
        List<Player> java = java(at);
        if (java.isEmpty()) return;
        Particle.DustOptions mint = new Particle.DustOptions(MINT, 0.9f), edge = new Particle.DustOptions(EDGE, 0.6f);
        for (Player v : java) {
            v.spawnParticle(Particle.DUST, at, 3, 0.25, height * 0.3, 0.25, 0, mint, true);
            v.spawnParticle(Particle.DUST, at.clone().add(0, height * 0.45, 0), 1, 0.15, 0.05, 0.15, 0, edge, true);
        }
    }

    /** Green leaf pixels (Garden Breath; potted plants only get this). */
    public void leaves(World w, Vector pos) {
        chunks.chunks(w, pos, "leaf", 4, 0.25, 0.8, 0.06, 0.35, 1.0);
    }

    /** Wind pixels racing out over the ground to radius r (Clearing Wind). */
    public void ring(World w, Vector pos, double r) {
        Location at = pos.toLocation(w);
        if (bedrock(at)) BedrockFx.particleVars(at, "hel_weapons:wind_ring", viewRange, Map.of("r", r));
        List<Player> java = java(at);
        if (java.isEmpty()) return;
        int n = 28;
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            Color c = i % 3 == 0 ? EDGE : i % 3 == 1 ? TEAL : SLATE;
            Particle.DustOptions d = new Particle.DustOptions(c, 1.3f);
            for (double f : new double[]{0.45, 1.0}) {
                Location p = at.clone().add(Math.cos(a) * r * f, 0.15, Math.sin(a) * r * f);
                for (Player v : java) v.spawnParticle(Particle.DUST, p, 1, 0, 0, 0, 0, d, true);
            }
        }
    }

    /** Crisp wind dust on Java only (Bedrock gets the pack effect drawn elsewhere). */
    public void javaDust(World w, Vector pos, int n, double r, Color c, float size) {
        Location at = pos.toLocation(w);
        for (Player v : java(at)) v.spawnParticle(Particle.DUST, at, n, r, r, r, 0, new Particle.DustOptions(c, size), true);
    }

    /** The Sunset Kite sprite (Bedrock), re-sent every couple of ticks; Java uses {@link #piece}. */
    public void kiteSprite(World w, Vector pos) {
        Location at = pos.toLocation(w);
        if (bedrock(at)) BedrockFx.particleVars(at, "hel_weapons:kite", viewRange, Map.of("frame", (double) ((tick / 4) % 2)));
    }

    // ------------------------------------------------------------------ 3D pieces (entity on Bedrock, item_display on Java)

    /**
     * A 3D piece that follows a spot: on Bedrock a pack custom entity on a hidden carrier ({@code bedrockEntity}, its
     * scale = {@code scale}); on Java an item_display of {@code javaModel} at the same scale, turned {@code spinPerTick}
     * degrees a tick around {@code axis}. Null ids = nothing on that platform.
     */
    public Piece piece(Location at, String bedrockEntity, String javaModel, double scale, Vector3f axis, float spinPerTick) {
        Piece p = new Piece(at, bedrockEntity, javaModel, scale, axis, spinPerTick);
        pieces.add(p);
        return p;
    }

    public int liveRings() {
        return pieces.size();
    }

    /** Removes every 3D piece (plugin disable). */
    public void clear() {
        new ArrayList<>(pieces).forEach(Piece::remove);
    }

    public final class Piece {
        private final World world;
        private final String bedrockEntity, javaModel;
        private final double scale;
        private final Vector3f axis;
        private final float spin;
        private TextDisplay carrier;
        private ItemDisplay java;
        private final Set<UUID> shownB = new HashSet<>(), shownJ = new HashSet<>();
        private float angle;
        private int age;
        private boolean removed, billboard;

        Piece(Location at, String bedrockEntity, String javaModel, double scale, Vector3f axis, float spin) {
            this.world = at.getWorld();
            this.bedrockEntity = bedrockEntity;
            this.javaModel = javaModel;
            this.scale = scale;
            this.axis = axis;
            this.spin = spin;
            move(at);
        }

        /** Follows {@code at} (call every tick or two). */
        public void move(Location at) {
            if (removed) return;
            age++;
            if (bedrockEntity != null && WeaponFxEvent.listened()) {
                if (carrier == null || !carrier.isValid()) {
                    carrier = world.spawn(at, TextDisplay.class, e -> {
                        e.setPersistent(false);
                        e.setVisibleByDefault(false);
                        e.setText("");
                        e.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                        e.addScoreboardTag("hel_weapons_carrier");
                        WeaponFxEvent.fire(Map.of("type", "carrier", "uuid", e.getUniqueId(), "entity", bedrockEntity,
                                "scale", scale));
                    });
                    shownB.clear();
                } else {
                    carrier.teleport(at);
                }
                if (age % 10 == 1) show(carrier, at, true, shownB);
            }
            if (javaModel != null) {
                if (java == null || !java.isValid()) {
                    java = world.spawn(at, ItemDisplay.class, e -> {
                        e.setPersistent(false);
                        e.setVisibleByDefault(false);
                        e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                        e.setBrightness(new Display.Brightness(15, 15));
                        e.setShadowRadius(0);
                        e.setItemStack(stack("hel_weapons:fx/" + javaModel));
                        e.setTeleportDuration(1);
                        if (billboard) e.setBillboard(Display.Billboard.CENTER);
                    });
                    shownJ.clear();
                }
                angle += spin;
                float s = (float) scale;
                java.setInterpolationDelay(0);
                java.setInterpolationDuration(2);
                java.setTransformation(new Transformation(new Vector3f(),
                        new Quaternionf(new AxisAngle4f((float) Math.toRadians(angle), axis)), new Vector3f(s, s, s),
                        new Quaternionf()));
                java.teleport(at);
                if (age % 10 == 1) show(java, at, false, shownJ);
            }
        }

        /** Java side always faces the viewer (a flat picture like the kite). */
        public Piece billboard() {
            this.billboard = true;
            if (java != null) java.setBillboard(Display.Billboard.CENTER);
            return this;
        }

        public void remove() {
            if (removed) return;
            removed = true;
            if (carrier != null) {
                carrier.remove();
                WeaponFxEvent.fire(Map.of("type", "carrier_end", "uuid", carrier.getUniqueId()));
            }
            if (java != null) java.remove();
            pieces.remove(this);
        }

        public boolean removed() {
            return removed;
        }

        private void show(Entity e, Location at, boolean bedrockSide, Set<UUID> shown) {
            double r2 = viewRange * viewRange;
            for (Player v : at.getWorld().getPlayers()) {
                if (platforms.isBedrock(v) != bedrockSide || v.getLocation().distanceSquared(at) > r2) continue;
                if (shown.add(v.getUniqueId())) v.showEntity(plugin, e);
            }
        }
    }

    // ------------------------------------------------------------------ shared

    private ItemStack stack(String model) {
        return stacks.computeIfAbsent(model, m -> {
            ItemStack s = new ItemStack(Material.PAPER);
            ItemMeta meta = s.getItemMeta();
            meta.setItemModel(NamespacedKey.fromString(m));
            s.setItemMeta(meta);
            return s;
        }).clone();
    }

    private boolean bedrock(Location at) {
        if (!WeaponFxEvent.listened()) return false;
        double r2 = viewRange * viewRange;
        for (Player v : at.getWorld().getPlayers()) {
            if (platforms.isBedrock(v) && v.getLocation().distanceSquared(at) <= r2) return true;
        }
        return false;
    }

    private List<Player> java(Location at) {
        List<Player> out = new ArrayList<>(2);
        double r2 = viewRange * viewRange;
        for (Player v : at.getWorld().getPlayers()) {
            if (!platforms.isBedrock(v) && v.getLocation().distanceSquared(at) <= r2) out.add(v);
        }
        return out;
    }
}
