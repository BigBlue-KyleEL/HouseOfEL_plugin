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
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;

/**
 * Every visual of Narashi's Sunset Bubbler. Round 2 (Kyle 2026-12-13, test notes): every bubble is a 3D pixel ball
 * (tools/weapons/make_bubble3d.py: a hollow voxel sphere, see-through sunset film, small shine and glint), the same on
 * both platforms, so Java now sees the real stream bubbles too.
 * <ul>
 *   <li><b>Bedrock</b>: a hidden text_display carrier that HEL-WeaponsExt swaps for the pack entity
 *       hel_weapons:bubble3d_&lt;pal&gt; (small: stream bubbles, Barrage drops) or orb3d_&lt;pal&gt; (Big Bubble and
 *       shells), at a scale = diameter in blocks, moved every tick. A carrier's size is fixed when it spawns, so a
 *       growing Big Bubble swaps to a new carrier each time it has grown about 10%.</li>
 *   <li><b>Java</b>: item_displays with the same models (hel_weapons:fx/narashi_mote_* / narashi_orb_*), facing the
 *       viewer, teleported every tick with a one-tick glide.</li>
 *   <li>Particles stay for the small stuff: chunk pops, foam, sparks, wand droplets, lift wind.</li>
 * </ul>
 * Nothing here may throw into the skill code: failures are logged.
 */
public final class BubbleFx {
    /** Palettes: normal sunset, Sunset Shimmer (warmer), full-feed gold (glittering). */
    public enum Pal {
        N("n", "n"), S("s", "s"), G("g", "gold");
        /** Entity / model suffix. */
        public final String code;
        /** Chunk sheet for its pops. */
        public final String chunks;

        Pal(String code, String chunks) {
            this.code = code;
            this.chunks = chunks;
        }
    }

    private static final Particle.DustOptions WIND_WHITE = new Particle.DustOptions(Color.fromRGB(250, 250, 255), 0.9f);
    private static final Color FOAM = Color.fromRGB(236, 226, 246), FOAM_HI = Color.fromRGB(255, 255, 255),
            GLINT = Color.fromRGB(255, 214, 110);
    /** Stream bubble and Barrage drop diameters (blocks). */
    public static final double MOTE = 0.45, DROP = 0.5;

    private NaraFx nara;
    private final Plugin plugin;
    private final PlatformService platforms;
    private final double viewRange;
    private final Map<String, ItemStack> stacks = new HashMap<>();
    private final Set<Mote> motes = new HashSet<>();
    private long tick;
    private int bedrockParticles, javaParticles, motesMade;

    public BubbleFx(Plugin plugin, PlatformService platforms, double viewRange) {
        this.plugin = plugin;
        this.platforms = platforms;
        this.viewRange = viewRange;
        Bukkit.getScheduler().runTaskTimer(plugin, () -> tick++, 1L, 1L);
    }

    /** The Sunset Bubbler V2's own effects. */
    public NaraFx nara() {
        return nara;
    }

    public void nara(NaraFx fx) {
        nara = fx;
    }

    public long tick() {
        return tick;
    }

    // ------------------------------------------------------------------ small 3D bubbles

    /** A small 3D bubble at {@code pos} (stream bubble, spread bubble, Barrage drop). Move it every tick, then pop or remove it. */
    public Mote mote(World w, Vector pos, Pal pal, double diameter) {
        Mote m = new Mote(w, pal, diameter);
        try {
            m.spawn(pos);
            motes.add(m);
            motesMade++;
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "[narashi fx] mote failed", e);
            m.remove();
        }
        return m;
    }

    public final class Mote {
        private final World world;
        private final Pal pal;
        private final double diameter;
        private TextDisplay bedrock;
        private ItemDisplay java;
        private Vector pos = new Vector();
        private boolean gone;

        private Mote(World world, Pal pal, double diameter) {
            this.world = world;
            this.pal = pal;
            this.diameter = diameter;
        }

        private void spawn(Vector at) {
            pos = at.clone();
            Location l = at.toLocation(world);
            List<Player> b = viewers(l, true, null), j = viewers(l, false, null);
            if (!b.isEmpty() && WeaponFxEvent.listened()) bedrock = carrier(world, at, "hel_weapons:bubble3d_" + pal.code, diameter, b);
            if (!j.isEmpty()) java = javaBall(world, at, "hel_weapons:fx/narashi_mote_" + pal.code, diameter, j);
        }

        public void move(Vector to) {
            if (gone) return;
            pos = to.clone();
            try {
                Location l = to.toLocation(world);
                if (bedrock != null && bedrock.isValid()) bedrock.teleport(l);
                if (java != null && java.isValid()) java.teleport(l);
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "[narashi fx] mote move failed", e);
                remove();
            }
        }

        /** Bursts where it is (the hit pop) and is gone. */
        public void pop() {
            if (gone) return;
            Vector at = pos.clone();
            remove();
            hitPop(world, at, pal);
        }

        public void remove() {
            if (gone) return;
            gone = true;
            motes.remove(this);
            if (bedrock != null) endCarrier(bedrock);
            if (java != null) java.remove();
            bedrock = null;
            java = null;
        }

        public Vector position() {
            return pos.clone();
        }
    }

    // ------------------------------------------------------------------ particles (small stuff)

    /**
     * Hard chunks bursting out and crumbling (full, eroded, one pixel). {@code sheet}: n, s, p, gold, steam, foam (and
     * other weapons' teal / abyss). n chunks from a shell of radius r at spd blocks/s, half-size px, life seconds,
     * gravity g (negative = falls, positive = rises like steam).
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
        ItemStack crumb = stack("hel_weapons:fx/narashi_chunk_" + sheet);
        int count = Math.max(2, n / 2);
        for (Player v : java) v.spawnParticle(Particle.ITEM, at, count, r * 0.5, r * 0.5, r * 0.5, spd * 0.04, crumb, true);
        javaParticles += count * java.size();
    }

    /** {@link #chunks} for Bedrock viewers only (Java's item crumbs of some sheets look like grey smoke). */
    public void bedrockChunks(World w, Vector pos, String sheet, int n, double r, double spd, double px, double life, double g) {
        Location at = pos.toLocation(w);
        if (bedrock(at)) {
            BedrockFx.particleVars(at, "hel_weapons:pop_" + sheet, viewRange, Map.of("n", (double) n, "r", r,
                    "spd", spd, "px", px, "life", life, "g", g));
            bedrockParticles++;
        }
    }

    /**
     * A stream bubble popping (Kyle 2026-12-13: "more noticeable"): the bubble swells for two ticks, then bursts into
     * a ring of chunks plus foam crumbs and a splash.
     */
    public void hitPop(World w, Vector pos, Pal pal) {
        try {
            flash(w, pos, pal);
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "[narashi fx] pop flash failed", e);
        }
        chunks(w, pos, pal.chunks, 12, 0.2, 3.4, 0.1, 0.45, -6);
        chunks(w, pos, "foam", 6, 0.15, 2.2, 0.08, 0.4, -3);
        Location at = pos.toLocation(w);
        for (Player v : javaViewers(at)) v.spawnParticle(Particle.SPLASH, at, 8, 0.15, 0.15, 0.15, 0.1, null, true);
    }

    /** The swell before the burst: a slightly bigger copy of the bubble for two ticks. */
    private void flash(World w, Vector pos, Pal pal) {
        Location at = pos.toLocation(w);
        List<Player> b = viewers(at, true, null), j = viewers(at, false, null);
        if (!b.isEmpty() && WeaponFxEvent.listened()) {
            TextDisplay c = carrier(w, pos, "hel_weapons:bubble3d_" + pal.code, MOTE * 1.7, b);
            later(2, () -> endCarrier(c));
        }
        if (!j.isEmpty()) {
            ItemDisplay d = javaBall(w, pos, "hel_weapons:fx/narashi_mote_" + pal.code, MOTE * 1.2, j);
            float s = (float) (MOTE * 1.9);
            later(1, () -> {
                if (!d.isValid()) return;
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(2);
                d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(s, s, s), new Quaternionf()));
            });
            later(3, d::remove);
        }
    }

    /** Water droplets spraying out of the wand along {@code dir} while she fires (Kyle 2026-12-13). */
    public void droplets(World w, Vector pos, Vector dir, int n) {
        Location at = pos.toLocation(w);
        if (bedrock(at)) {
            BedrockFx.particleVars(at, "hel_weapons:droplet", viewRange, Map.of("n", (double) n,
                    "dx", dir.getX(), "dy", dir.getY(), "dz", dir.getZ()));
            bedrockParticles++;
        }
        List<Player> java = javaViewers(at);
        if (java.isEmpty()) return;
        Location ahead = at.clone().add(dir.clone().multiply(0.2));
        for (Player v : java) {
            v.spawnParticle(Particle.SPLASH, ahead, n + 2, 0.08, 0.08, 0.08, 0.15, null, true);
            v.spawnParticle(Particle.FALLING_WATER, ahead, 1, 0.1, 0.05, 0.1, 0, null, true);
        }
        javaParticles += (n + 3) * java.size();
    }

    /** Small foam bubbles on a disc of radius r rising at spd (soap marker, lift column, Deep Breath); sz = size. */
    public void mini(World w, Vector pos, int n, double r, double spd, double g, double life, double sz) {
        Location at = pos.toLocation(w);
        if (bedrock(at)) {
            BedrockFx.particleVars(at, "hel_weapons:mini", viewRange, Map.of("n", (double) n, "r", r, "spd", spd,
                    "g", g, "life", life, "sz", sz));
            bedrockParticles++;
        }
        List<Player> java = javaViewers(at);
        if (java.isEmpty()) return;
        float size = (float) (0.7 * sz / 0.15);
        Particle.DustOptions foam = new Particle.DustOptions(FOAM, size), hi = new Particle.DustOptions(FOAM_HI, size * 0.6f);
        for (Player v : java) {
            v.spawnParticle(Particle.DUST, at, n, r * 0.6, 0.15, r * 0.6, 0, foam, true);
            if (sz > 0.18) v.spawnParticle(Particle.DUST, at, Math.max(1, n / 3), r * 0.5, 0.15, r * 0.5, 0, hi, true);
        }
        javaParticles += n * java.size();
    }

    public void mini(World w, Vector pos, int n, double r, double spd, double g, double life) {
        mini(w, pos, n, r, spd, g, life, 0.15);
    }

    /** Sunset Shimmer / gold glitter: n sparks blinking on and off on a shell of radius r. */
    public void sparks(World w, Vector pos, int n, double r) {
        Location at = pos.toLocation(w);
        if (bedrock(at)) {
            BedrockFx.particleVars(at, "hel_weapons:spark", viewRange, Map.of("n", (double) n, "r", r));
            bedrockParticles++;
        }
        List<Player> java = javaViewers(at);
        if (java.isEmpty()) return;
        Particle.DustOptions spark = new Particle.DustOptions(GLINT, 0.9f);
        for (Player v : java) v.spawnParticle(Particle.DUST, at, n, r * 0.7, r * 0.7, r * 0.7, 0, spark, true);
    }

    /**
     * Java only (round 3, Kyle 2026-12-13: "bubbles on Bubble Lift should also show on Java"): n small 3D bubbles on a
     * disc of radius r that rise {@code height} blocks over {@code lifeTicks}. The client glides each one up on its own
     * (one transformation with a long interpolation), so the server sends nothing per tick.
     */
    public void javaRisers(World w, Vector base, double r, double height, int n, int lifeTicks) {
        Location at = base.toLocation(w);
        List<Player> java = javaViewers(at);
        if (java.isEmpty()) return;
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int i = 0; i < n; i++) {
            double a = rnd.nextDouble(Math.PI * 2), d = r * Math.sqrt(rnd.nextDouble());
            Vector p = base.clone().add(new Vector(Math.cos(a) * d, 0, Math.sin(a) * d));
            double size = rnd.nextDouble(0.18, 0.3);
            ItemDisplay disp = javaBall(w, p, "hel_weapons:fx/narashi_mote_w", size, java);   // foam white (round 4)
            // round 7 (Kyle 2026-12-13): round 6's long glided teleport blinked on Java ("looks cheap"); round 5's rise
            // inside the transform glided smoothly but leaned toward a close viewer looking up, because the
            // face-the-viewer billboard turned it. So: the smooth transform glide, with the billboard OFF for these
            // small foam bubbles (no lean), plus a slow turn while they rise so they still look alive.
            disp.setBillboard(Display.Billboard.FIXED);
            float s = (float) size, up = (float) (height * rnd.nextDouble(0.8, 1.0));
            float turn = (float) Math.toRadians(rnd.nextDouble(120, 240) * (rnd.nextBoolean() ? 1 : -1));
            later(1, () -> {
                if (!disp.isValid()) return;
                disp.setInterpolationDelay(0);
                disp.setInterpolationDuration(lifeTicks);
                disp.setTransformation(new Transformation(new Vector3f(0, up, 0), new Quaternionf().rotateY(turn),
                        new Vector3f(s, s, s), new Quaternionf()));
            });
            later(lifeTicks + 1, disp::remove);
        }
        javaParticles += n * java.size();
    }

    /** Bubble Lift wind (Kyle 2026-12-13): pale streaks spiralling up the column, plus a little rising smoke. */
    public void wind(World w, Vector base, double r, double height, int n) {
        Location at = base.toLocation(w);
        double spd = 7, life = Math.max(0.6, height / spd);
        if (bedrock(at)) {
            BedrockFx.particleVars(at, "hel_weapons:wind", viewRange, Map.of("n", (double) n, "r", r, "spd", spd, "life", life));
            bedrockParticles++;
        }
        List<Player> java = javaViewers(at);
        if (java.isEmpty()) return;
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int i = 0; i < n; i++) {
            double a = rnd.nextDouble(Math.PI * 2), d = r * rnd.nextDouble(0.5, 1.0);
            Location p = at.clone().add(Math.cos(a) * d, rnd.nextDouble(0, height * 0.5), Math.sin(a) * d);
            // round 5: white pixels swirling up (Java's cloud particle read as grey smoke)
            for (Player v : java) v.spawnParticle(Particle.DUST, p, 2, 0.12, 0.3, 0.12, 0, WIND_WHITE, true);
        }
        // round 4 (Kyle 2026-12-13: Java's grey smoke "doesn't look magical"): white sparkles drifting up instead
        for (int i = 0; i < 2; i++) {
            double a = rnd.nextDouble(Math.PI * 2), d = r * rnd.nextDouble(0.3, 1.0);
            Location p = at.clone().add(Math.cos(a) * d, rnd.nextDouble(0.2, height * 0.8), Math.sin(a) * d);
            for (Player v : java) v.spawnParticle(Particle.FIREWORK, p, 0, 0, 0.12, 0, 1, null, true);
        }
        javaParticles += (n + 2) * java.size();
    }

    // ------------------------------------------------------------------ big things (Big Bubble, shells)

    /** A big bubble (Big Bubble, a shield / carry / trap shell). {@code except}: who must not see it (null = everyone). */
    public Orb orb(World w, Vector pos, double radius, Pal pal, UUID except) {
        Orb o = new Orb(w, except);
        try {
            o.move(pos, new Vector(), radius, pal);
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "[narashi fx] orb failed", e);
        }
        return o;
    }

    /** One big 3D bubble: call {@link #move} every tick, {@link #remove} at the end. */
    public final class Orb {
        private final World world;
        private final UUID except;
        private ItemDisplay java;
        private TextDisplay bedrock;
        private double bedrockDiameter;
        private Pal bedrockPal, javaPal;
        private final List<UUID> javaShown = new ArrayList<>(), bedrockShown = new ArrayList<>();
        private Vector pos = new Vector();
        private double radius;
        private boolean gone;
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

        /** Kept for round-1 callers (the gold dust cubes are gone: the full-feed bubble itself glitters). */
        public void gold(boolean on) {
        }

        /** Next tick: the bubble is at {@code to}, moving {@code velPerTick}, with this radius and palette. */
        public void move(Vector to, Vector velPerTick, double r, Pal p) {
            if (gone) return;
            age++;
            pos = to.clone();
            radius = r;
            Location at = to.toLocation(world);
            try {
                bedrockBall(at, r * 2, p);
                javaBall(at, r * 2, p);
                if (p == Pal.G && age % 3 == 0) sparks(world, to, 2, r * 1.05);   // the gold one glitters
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "[narashi fx] orb move failed", e);
            }
        }

        private void bedrockBall(Location at, double d, Pal p) {
            if (!WeaponFxEvent.listened()) return;
            boolean resize = bedrock != null && (p != bedrockPal || Math.abs(d - bedrockDiameter) > bedrockDiameter * 0.1);
            if (bedrock == null || !bedrock.isValid() || resize) {
                List<Player> b = viewers(at, true, except);
                if (b.isEmpty()) {
                    if (bedrock != null) endCarrier(bedrock);
                    bedrock = null;
                    return;
                }
                TextDisplay old = bedrock;
                bedrock = carrier(world, at.toVector(), "hel_weapons:orb3d_" + p.code, d, b);   // new first: no gap
                if (old != null) endCarrier(old);
                bedrockDiameter = d;
                bedrockPal = p;
                bedrockShown.clear();
                for (Player v : b) bedrockShown.add(v.getUniqueId());
                return;
            }
            bedrock.teleport(at);
            if (age % 10 == 1) {   // someone walked into range
                for (Player v : viewers(at, true, except)) {
                    if (!bedrockShown.contains(v.getUniqueId())) {
                        v.showEntity(plugin, bedrock);
                        bedrockShown.add(v.getUniqueId());
                    }
                }
            }
        }

        private void javaBall(Location at, double d, Pal p) {
            if (java == null || !java.isValid()) {
                List<Player> j = viewers(at, false, except);
                if (j.isEmpty()) return;
                java = BubbleFx.this.javaBall(world, at.toVector(), "hel_weapons:fx/narashi_orb_" + p.code, d, j);
                javaShown.clear();
                for (Player v : j) javaShown.add(v.getUniqueId());
                javaPal = p;
                return;
            }
            if (p != javaPal) {
                java.setItemStack(stack("hel_weapons:fx/narashi_orb_" + p.code));
                javaPal = p;
            }
            float s = (float) d;
            Transformation t = java.getTransformation();
            if (Math.abs(t.getScale().x - s) > 1e-3) {
                java.setInterpolationDelay(0);
                java.setInterpolationDuration(2);
                java.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(s, s, s), new Quaternionf()));
            }
            java.teleport(at);
            if (age % 10 == 1) {
                for (Player v : viewers(at, false, except)) {
                    if (!javaShown.contains(v.getUniqueId())) {
                        v.showEntity(plugin, java);
                        javaShown.add(v.getUniqueId());
                    }
                }
            }
        }

        /** Gone at once (the pop effect is drawn by the caller). */
        public void remove() {
            if (gone) return;
            gone = true;
            if (bedrock != null) endCarrier(bedrock);
            if (java != null) java.remove();
            bedrock = null;
            java = null;
        }

        public boolean removed() {
            return gone;
        }
    }

    // ------------------------------------------------------------------ shared

    private TextDisplay carrier(World world, Vector at, String entity, double size, List<Player> viewers) {
        TextDisplay c = world.spawn(at.toLocation(world), TextDisplay.class, e -> {
            e.setPersistent(false);
            e.setVisibleByDefault(false);   // Java viewers never get it
            e.setText("");
            e.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            e.setTeleportDuration(1);
            e.addScoreboardTag("hel_weapons_carrier");
            // before the entity exists for anyone: the extension must know what (and how big) it is
            WeaponFxEvent.fire(Map.of("type", "carrier", "uuid", e.getUniqueId(), "entity", entity, "scale", size));
        });
        for (Player v : viewers) v.showEntity(plugin, c);
        return c;
    }

    private ItemDisplay javaBall(World world, Vector at, String model, double diameter, List<Player> viewers) {
        float s = (float) diameter;
        ItemDisplay d = world.spawn(at.toLocation(world), ItemDisplay.class, e -> {
            e.setPersistent(false);
            e.setVisibleByDefault(false);   // Bedrock viewers never get it
            e.setBillboard(Display.Billboard.CENTER);   // the shine always sits top-left for the viewer
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            e.setBrightness(new Display.Brightness(15, 15));
            e.setShadowRadius(0);
            e.setItemStack(stack(model));
            e.setTeleportDuration(1);
            e.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(s, s, s), new Quaternionf()));
            e.addScoreboardTag("hel_weapons_carrier");
        });
        for (Player v : viewers) v.showEntity(plugin, d);
        return d;
    }

    private static void endCarrier(Entity carrier) {
        carrier.remove();
        WeaponFxEvent.fire(Map.of("type", "carrier_end", "uuid", carrier.getUniqueId()));
    }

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

    private List<Player> javaViewers(Location at) {
        return viewers(at, false, null);
    }

    private List<Player> viewers(Location at, boolean bedrock, UUID except) {
        List<Player> out = new ArrayList<>(2);
        double r2 = viewRange * viewRange;
        for (Player v : at.getWorld().getPlayers()) {
            if (platforms.isBedrock(v) == bedrock && v.getLocation().distanceSquared(at) <= r2
                    && (except == null || !v.getUniqueId().equals(except))) out.add(v);
        }
        return out;
    }

    private void later(long ticks, Runnable r) {
        if (ticks <= 0) r.run();
        else Bukkit.getScheduler().runTaskLater(plugin, r, ticks);
    }

    /** Everything still drawn (plugin disable). */
    public void clear() {
        if (nara != null) nara.clear();
        for (Mote m : new ArrayList<>(motes)) m.remove();
    }

    public int liveMotes() {
        return motes.size();
    }

    /** For the self-test / logs: effects sent so far. */
    public String counts() {
        return motesMade + " 3D bubbles, " + bedrockParticles + " Bedrock particle orders, " + javaParticles + " Java particles";
    }
}
