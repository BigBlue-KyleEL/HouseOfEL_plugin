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
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Every visual of Narashi's Sunset Bubbler, drawn the best way per platform (Weapon Effects Style Guide -> Narashi:
 * hard sheen bands on the outline, clear inside, plum edge, pale-gold highlight, cute shine; pops crumble in hard
 * chunks; gold dust = 3D gold cubes). Art: tools/weapons/make_bubble_fx.py, packs: port_spike_packs.py (1.0.25).
 * <ul>
 *   <li><b>Bedrock</b>: pack particles hel_weapons:bubble_* / big_* / pop_* / mini / spark through HEL-WeaponsExt
 *       (a bubble = a billboard re-sent every tick by the server simulation, moving with the bubble's own velocity for
 *       its 1-2 tick life, so copies line up), and the gold_dust carrier entity (3D cubes).</li>
 *   <li><b>Java</b>: item_displays for the big things (Big Bubble, shield / carry shells: a billboard quad with the
 *       sheen as an animated texture; the gold-cube ring), and vanilla particles sent ONLY to Java players for the
 *       small things: crisp dust in the band colours for stream bubbles and foam, item crumbs of a chunk texture for
 *       pops (hard pixel chunks).</li>
 * </ul>
 * No entity per stream bubble on either platform. Nothing here may throw into the skill code: failures are logged.
 */
public final class BubbleFx {
    /** Palettes: normal sunset, Sunset Shimmer (warmer), full-feed purple. */
    public enum Pal {
        N("n"), S("s"), P("p");
        public final String code;

        Pal(String code) {
            this.code = code;
        }
    }

    /** Band colours (same as make_bubble_fx.PALETTES) for Java dust. */
    private static final Map<Pal, Color[]> BANDS = new EnumMap<>(Map.of(
            Pal.N, new Color[]{Color.fromRGB(242, 163, 58), Color.fromRGB(238, 106, 77), Color.fromRGB(224, 80, 143), Color.fromRGB(154, 76, 200)},
            Pal.S, new Color[]{Color.fromRGB(255, 186, 64), Color.fromRGB(250, 128, 48), Color.fromRGB(236, 78, 70), Color.fromRGB(214, 70, 118)},
            Pal.P, new Color[]{Color.fromRGB(206, 156, 244), Color.fromRGB(168, 98, 226), Color.fromRGB(132, 66, 204), Color.fromRGB(98, 44, 170)}));
    private static final Color HIGHLIGHT = Color.fromRGB(255, 250, 236), FOAM = Color.fromRGB(236, 226, 246),
            GLINT = Color.fromRGB(255, 214, 110);
    /** Gold ring model: cube centres 7.5 px from the middle at scale 1. */
    private static final double GOLD_MODEL_RADIUS = 7.5 / 16.0;

    private final Plugin plugin;
    private final PlatformService platforms;
    private final double viewRange;
    private final Map<String, ItemStack> stacks = new HashMap<>();
    private long tick;
    private int bedrockParticles, javaParticles;

    public BubbleFx(Plugin plugin, PlatformService platforms, double viewRange) {
        this.plugin = plugin;
        this.platforms = platforms;
        this.viewRange = viewRange;
        Bukkit.getScheduler().runTaskTimer(plugin, () -> tick++, 1L, 1L);
    }

    /** The sheen step (0..3), one step every 4 ticks for everything at once (hard steps, never blended). */
    public int frame() {
        return (int) ((tick / 4) % 4);
    }

    public long tick() {
        return tick;
    }

    // ------------------------------------------------------------------ small things (particles)

    /** One stream bubble (or Barrage drop) at {@code pos} flying along unit {@code dir} at {@code perTick} blocks. */
    public void streamBubble(World w, Vector pos, Vector dir, double perTick, Pal pal) {
        Location at = pos.toLocation(w);
        if (bedrock(at)) {
            BedrockFx.particleVars(at, "hel_weapons:bubble_" + pal.code, viewRange, Map.of("dx", dir.getX(),
                    "dy", dir.getY(), "dz", dir.getZ(), "spd", perTick * 20, "frame", (double) frame()));
            bedrockParticles++;
        }
        List<Player> java = javaViewers(at);
        if (java.isEmpty()) return;
        Color band = BANDS.get(pal)[(int) ((tick / 2 + (long) (pos.getX() * 3)) & 3)];
        Particle.DustOptions body = new Particle.DustOptions(band, 1.1f), shine = new Particle.DustOptions(HIGHLIGHT, 0.55f);
        Location hi = at.clone().add(0, 0.12, 0);
        for (Player v : java) {
            v.spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, body, true);
            v.spawnParticle(Particle.DUST, hi, 1, 0, 0, 0, 0, shine, true);
        }
        javaParticles += 2 * java.size();
    }

    /**
     * Hard chunks bursting out and crumbling (full, eroded, one pixel). {@code sheet}: n, s, p (bubble palettes),
     * steam, gold, foam. n chunks from a shell of radius r at spd blocks/s, half-size px, life seconds, gravity g
     * (negative = falls, positive = rises like steam).
     */
    public void chunks(World w, Vector pos, String sheet, int n, double r, double spd, double px, double life, double g) {
        Location at = pos.toLocation(w);
        if (bedrock(at)) {
            BedrockFx.particleVars(at, "hel_weapons:pop_" + sheet, viewRange, Map.of("n", (double) n, "r", r,
                    "spd", spd, "px", px, "life", life, "g", g));
            bedrockParticles++;
        }
        List<Player> java = javaViewers(at);
        if (java.isEmpty()) return;
        ItemStack crumb = stack("hel_weapons:fx/narashi_chunk_" + sheet, Material.PAPER);
        int count = Math.max(2, n / 2);
        for (Player v : java) v.spawnParticle(Particle.ITEM, at, count, r * 0.5, r * 0.5, r * 0.5, spd * 0.04, crumb, true);
        javaParticles += count * java.size();
    }

    /** A stream bubble popping on a hit: 5 small chunks, gone in about a third of a second. */
    public void hitPop(World w, Vector pos, Pal pal) {
        chunks(w, pos, pal.code, 5, 0.12, 2.2, 0.07, 0.3, -6);
    }

    /** Small foam bubbles on a disc of radius r rising at spd (soap marker, lift column, Deep Breath). */
    public void mini(World w, Vector pos, int n, double r, double spd, double g, double life) {
        Location at = pos.toLocation(w);
        if (bedrock(at)) {
            BedrockFx.particleVars(at, "hel_weapons:mini", viewRange, Map.of("n", (double) n, "r", r, "spd", spd,
                    "g", g, "life", life));
            bedrockParticles++;
        }
        List<Player> java = javaViewers(at);
        if (java.isEmpty()) return;
        Particle.DustOptions foam = new Particle.DustOptions(FOAM, 0.7f);
        for (Player v : java) v.spawnParticle(Particle.DUST, at, n, r * 0.6, 0.15, r * 0.6, 0, foam, true);
        javaParticles += n * java.size();
    }

    /** Sunset Shimmer: n sparks blinking on and off on a shell of radius r. */
    public void sparks(World w, Vector pos, int n, double r) {
        Location at = pos.toLocation(w);
        if (bedrock(at)) {
            BedrockFx.particleVars(at, "hel_weapons:spark", viewRange, Map.of("n", (double) n, "r", r));
            bedrockParticles++;
        }
        List<Player> java = javaViewers(at);
        if (java.isEmpty()) return;
        Particle.DustOptions spark = new Particle.DustOptions(GLINT, 0.6f);
        for (Player v : java) v.spawnParticle(Particle.DUST, at, n, r * 0.7, r * 0.7, r * 0.7, 0, spark, true);
    }

    // ------------------------------------------------------------------ big things (Big Bubble, shells)

    /** A big bubble (Big Bubble, a shield or carry shell). {@code except}: who must not see it (null = everyone). */
    public Orb orb(World w, Vector pos, double radius, Pal pal, UUID except) {
        Orb o = new Orb(w, except);
        try {
            o.move(pos, new Vector(), radius, pal);
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "[narashi fx] orb failed", e);
        }
        return o;
    }

    /** One big bubble: call {@link #move} every tick (it is redrawn each tick on Bedrock), {@link #remove} at the end. */
    public final class Orb {
        private final World world;
        private final UUID except;
        private ItemDisplay java;
        private ItemDisplay javaGold;
        private TextDisplay bedrockGold;
        private final List<UUID> javaShown = new ArrayList<>();
        private Pal pal;
        private Vector pos = new Vector();
        private double radius;
        private boolean gold, gone;
        private int age;

        private Orb(World world, UUID except) {
            this.world = world;
            this.except = except;
        }

        public Vector position() {
            return pos.clone();
        }

        public double radius() {
            return radius;
        }

        /** Gold dust on / off (the purple, fully fed Big Bubble). */
        public void gold(boolean on) {
            if (gone || on == gold) return;
            gold = on;
            if (!on) dropGold();
        }

        /** Next tick: the bubble is at {@code to}, moving {@code velPerTick}, with this radius and palette. */
        public void move(Vector to, Vector velPerTick, double r, Pal p) {
            if (gone) return;
            age++;
            pos = to.clone();
            radius = r;
            Location at = to.toLocation(world);
            try {
                double speed = velPerTick.length();
                Vector dir = speed > 1e-6 ? velPerTick.clone().multiply(1 / speed) : new Vector(0, 1, 0);
                if (bedrock(at)) {
                    BedrockFx.particleVarsExcept(at, "hel_weapons:big_" + p.code, viewRange, Map.of("size", r,
                            "frame", (double) frame(), "dx", dir.getX(), "dy", dir.getY(), "dz", dir.getZ(),
                            "spd", speed * 20), except);
                    bedrockParticles++;
                }
                javaBubble(at, r, p);
                if (gold) goldDust(at, r);
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "[narashi fx] orb move failed", e);
            }
            pal = p;
        }

        private void javaBubble(Location at, double r, Pal p) {
            if (java == null || !java.isValid()) {
                List<Player> j = javaViewers(at);
                if (j.isEmpty()) return;
                java = world.spawn(at, ItemDisplay.class, e -> {
                    e.setPersistent(false);
                    e.setVisibleByDefault(false);
                    e.setBillboard(Display.Billboard.CENTER);
                    e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                    e.setBrightness(new Display.Brightness(15, 15));
                    e.setShadowRadius(0);
                    e.setItemStack(stack("hel_weapons:fx/narashi_big_" + p.code, Material.PAPER));
                    e.setTeleportDuration(1);
                    e.addScoreboardTag("hel_weapons_carrier");
                });
                javaShown.clear();
                pal = p;
            }
            if (p != pal) java.setItemStack(stack("hel_weapons:fx/narashi_big_" + p.code, Material.PAPER));
            float d = (float) (r * 2);
            Transformation t = java.getTransformation();
            if (Math.abs(t.getScale().x - d) > 1e-3) {
                java.setInterpolationDelay(0);
                java.setInterpolationDuration(2);
                java.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(d, d, d), new Quaternionf()));
            }
            java.teleport(at);
            if (age % 10 == 1) showTo(java, at, javaShown);
        }

        private void goldDust(Location at, double r) {
            double ring = r * 1.15;
            if (WeaponFxEvent.listened() && bedrock(at)) {
                if (bedrockGold == null || !bedrockGold.isValid()) {
                    bedrockGold = world.spawn(at, TextDisplay.class, e -> {
                        e.setPersistent(false);
                        e.setVisibleByDefault(false);
                        e.setText("");
                        e.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                        e.addScoreboardTag("hel_weapons_carrier");
                        WeaponFxEvent.fire(Map.of("type", "carrier", "uuid", e.getUniqueId(), "entity", "hel_weapons:gold_dust",
                                "scale", ring));
                    });
                    for (Player v : at.getWorld().getPlayers()) {
                        if (platforms.isBedrock(v) && v.getLocation().distanceSquared(at) <= viewRange * viewRange) {
                            v.showEntity(plugin, bedrockGold);
                        }
                    }
                } else {
                    bedrockGold.teleport(at.clone().subtract(0, 0, 0));
                }
            }
            List<Player> j = javaViewers(at);
            if (j.isEmpty() && javaGold == null) return;
            if (javaGold == null || !javaGold.isValid()) {
                javaGold = world.spawn(at, ItemDisplay.class, e -> {
                    e.setPersistent(false);
                    e.setVisibleByDefault(false);
                    e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                    e.setBrightness(new Display.Brightness(15, 15));
                    e.setShadowRadius(0);
                    e.setItemStack(stack("hel_weapons:fx/narashi_gold_dust", Material.PAPER));
                    e.setTeleportDuration(1);
                    e.addScoreboardTag("hel_weapons_carrier");
                });
                for (Player v : j) v.showEntity(plugin, javaGold);
            }
            javaGold.teleport(at);
            if (age % 5 == 0) {   // spin: a new turn every 5 ticks, the client glides between them
                float s = (float) (ring / GOLD_MODEL_RADIUS);
                float angle = (float) Math.toRadians((age * 14) % 360);
                javaGold.setInterpolationDelay(0);
                javaGold.setInterpolationDuration(5);
                javaGold.setTransformation(new Transformation(new Vector3f(),
                        new Quaternionf(new AxisAngle4f(angle, 0.12f, 1f, 0.08f)), new Vector3f(s, s, s), new Quaternionf()));
            }
        }

        private void dropGold() {
            if (bedrockGold != null) endCarrier(bedrockGold);
            if (javaGold != null) javaGold.remove();
            bedrockGold = null;
            javaGold = null;
        }

        /** Gone at once (the pop effect is drawn by the caller). */
        public void remove() {
            if (gone) return;
            gone = true;
            dropGold();
            if (java != null) java.remove();
            java = null;
        }

        public boolean removed() {
            return gone;
        }

        private void showTo(Entity e, Location at, List<UUID> shown) {
            for (Player v : javaViewers(at)) {
                if (except != null && v.getUniqueId().equals(except)) continue;
                if (!shown.contains(v.getUniqueId())) {
                    v.showEntity(plugin, e);
                    shown.add(v.getUniqueId());
                }
            }
        }
    }

    // ------------------------------------------------------------------ shared

    private static void endCarrier(Entity carrier) {
        carrier.remove();
        WeaponFxEvent.fire(Map.of("type", "carrier_end", "uuid", carrier.getUniqueId()));
    }

    private ItemStack stack(String model, Material base) {
        return stacks.computeIfAbsent(model, m -> {
            ItemStack s = new ItemStack(base);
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

    private List<Player> javaViewers(Location at) {
        List<Player> out = new ArrayList<>(2);
        double r2 = viewRange * viewRange;
        for (Player v : at.getWorld().getPlayers()) {
            if (!platforms.isBedrock(v) && v.getLocation().distanceSquared(at) <= r2) out.add(v);
        }
        return out;
    }

    /** For the self-test / logs: effects sent so far. */
    public String counts() {
        return bedrockParticles + " Bedrock particle orders, " + javaParticles + " Java particles";
    }
}
