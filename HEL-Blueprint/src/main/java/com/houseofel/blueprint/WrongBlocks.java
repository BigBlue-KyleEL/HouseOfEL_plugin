package com.houseofel.blueprint;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Live "wrong block" outlines for Bedrock blueprint viewers. The hologram only shows ghosts in air: where the design
 * wants block X and the world already has another block Y, the ghost hides inside Y. So, around each Bedrock viewer,
 * this compares the live blocks with the build's design and outlines, with particles only that player sees:
 * <ul>
 *   <li>WRONG (red): the design has a block, the world has a different one;</li>
 *   <li>REMOVE (orange): the design has air, the world has a block (loose plants on the ignore list excepted).</li>
 * </ul>
 * Live air where the design has a block gets nothing: the hologram already shows it.
 *
 * <p>Only the cuboid of radius blocks around each player, inside the build's box and in the layers picked by
 * wrong-blocks.layers ({@link LayerRule}; by default the lowest layer the hologram shows and everything above it), is
 * checked; no work at all without a Bedrock viewer near a build. Designs come from share-sync
 * (designs/&lt;tile&gt;.design.json.gz, {@link Design}), loaded off the main thread the first time they're needed.
 *
 * <p>Particles (wrong-blocks.particle, checked in Geyser b1302's ParticleMapping, 2026-11-21):
 * <ul>
 *   <li>trail (default): Java TRAIL with its target at its own position. Geyser sends it as Bedrock's
 *       minecraft:creaking_heart_trail with variable.color = the RGB colour, variable.direction = target - position
 *       (zero) and variable.particle_initial_speed = distance / lifetime (zero), so it stays where it is, in colour,
 *       for its duration. The only coloured particle Geyser sends with a speed it takes from us.</li>
 *   <li>dust: Java DUST, sent as Bedrock's FALLING_DUST level event with the colour; it sinks while it fades, so each
 *       point starts {@link #DUST_LIFT} above its edge and sinks onto it.</li>
 * </ul>
 * Other coloured mappings move by themselves (effect/instant_effect -> mobspell_emitter rises; wax and glow use fixed or
 * random colours).
 * A block placed or broken inside an active build rechecks that player on the next tick, not at the next interval.
 */
final class WrongBlocks implements org.bukkit.event.Listener {

    enum Kind { WRONG, REMOVE }

    /** Which layers get outlines (config wrong-blocks.layers). Layer 0 = the build's bottom. */
    enum LayerRule {
        /** From the lowest layer the hologram shows up to the top: single L -> L..top, up_to L / all -> 0..top. */
        FROM_SHOWN("from-shown"),
        /** Every layer, whatever the hologram shows. */
        ALL("all"),
        /** Only the layers the hologram shows (single / up_to / all, as the hologram). */
        SHOWN("shown");

        final String config;

        LayerRule(String config) {
            this.config = config;
        }

        /** null for an unknown value. */
        static LayerRule fromConfig(String s) {
            for (LayerRule r : values()) {
                if (r.config.equalsIgnoreCase(s == null ? "" : s.trim())) {
                    return r;
                }
            }
            return null;
        }

        boolean includes(BlueprintView view, int layer, int height) {
            return switch (this) {
                case ALL -> true;
                case SHOWN -> view.showsLayer(layer, height);
                case FROM_SHOWN -> layer >= lowestShown(view, height);
            };
        }

        /** The lowest layer this view's hologram shows. */
        static int lowestShown(BlueprintView view, int height) {
            return view.mode() == BlueprintView.Mode.SINGLE ? view.clampLayer(height) : 0;
        }
    }

    record Hit(int x, int y, int z, Kind kind, double distSq) {
    }

    /** The live world, one block at a time. */
    interface Live {
        /** The block id there, or null for air (or a chunk that isn't loaded: not checked). */
        String name(int x, int y, int z);

        /** The normalised ({@link StateNorm}) full state there; only asked when name() wasn't null. */
        String state(int x, int y, int z);
    }

    /** wrong-blocks.particle. */
    enum Look {
        TRAIL, DUST;

        static Look fromConfig(String s) {
            for (Look l : values()) {
                if (l.name().equalsIgnoreCase(s == null ? "" : s.trim())) {
                    return l;
                }
            }
            return null;
        }
    }

    /** DUST sinks on Bedrock while it fades: start this far above the edge so it ends on it. */
    static final double DUST_LIFT = 0.2;

    record Settings(boolean enabled, int intervalTicks, int radius, int maxBlocks, List<String> removeIgnore, LayerRule layers,
                    Look particle) {
        static final List<String> DEFAULT_IGNORE = List.of("minecraft:short_grass", "minecraft:tall_grass",
                "minecraft:fern", "minecraft:large_fern", "minecraft:dead_bush", "minecraft:snow", "#minecraft:flowers",
                "minecraft:seagrass", "minecraft:tall_seagrass", "minecraft:vine", "minecraft:cave_vines",
                "minecraft:cave_vines_plant");
        static final Settings DEFAULT = new Settings(true, 20, 12, 48, DEFAULT_IGNORE, LayerRule.FROM_SHOWN, Look.TRAIL);

        static Settings from(ConfigurationSection s, Consumer<String> problems) {
            if (s == null) {
                return DEFAULT;
            }
            int interval = s.getInt("interval-ticks", DEFAULT.intervalTicks());
            int radius = s.getInt("radius", DEFAULT.radius());
            int max = s.getInt("max-blocks", DEFAULT.maxBlocks());
            if (interval < 5) {
                problems.accept("wrong-blocks.interval-ticks " + interval + " is too fast; using 5");
                interval = 5;
            }
            if (radius < 1 || radius > 32) {
                problems.accept("wrong-blocks.radius must be 1..32; using " + DEFAULT.radius());
                radius = DEFAULT.radius();
            }
            List<String> ignore = s.isList("remove-ignore") ? s.getStringList("remove-ignore") : DEFAULT_IGNORE;
            String layersValue = s.getString("layers", DEFAULT.layers().config);
            LayerRule layers = LayerRule.fromConfig(layersValue);
            if (layers == null) {
                problems.accept("wrong-blocks.layers \"" + layersValue + "\" is not from-shown, all or shown; using from-shown");
                layers = LayerRule.FROM_SHOWN;
            }
            String lookValue = s.getString("particle", "trail");
            Look look = Look.fromConfig(lookValue);
            if (look == null) {
                problems.accept("wrong-blocks.particle \"" + lookValue + "\" is not trail or dust; using trail");
                look = Look.TRAIL;
            }
            return new Settings(s.getBoolean("enabled", true), interval, radius, Math.max(1, max), ignore, layers, look);
        }
    }

    // ------------------------------------------------------------------ the check (pure)

    /**
     * Wrong / to-remove blocks of one design within radius of (px, py, pz) (a cube), in the layers the rule picks for
     * this view (layer 0 = the design's bottom), nearest first, at most max.
     */
    static List<Hit> check(Design d, BlueprintView view, LayerRule layers, double px, double py, double pz, int radius,
                           Live live, Predicate<String> ignoreRemove, int max) {
        int bx = (int) Math.floor(px);
        int by = (int) Math.floor(py);
        int bz = (int) Math.floor(pz);
        int x0 = Math.max(d.ox, bx - radius);
        int x1 = Math.min(d.ox + d.sx - 1, bx + radius);
        int y0 = Math.max(d.oy, by - radius);
        int y1 = Math.min(d.oy + d.sy - 1, by + radius);
        int z0 = Math.max(d.oz, bz - radius);
        int z1 = Math.min(d.oz + d.sz - 1, bz + radius);
        List<Hit> hits = new ArrayList<>();
        for (int y = y0; y <= y1; y++) {
            if (!layers.includes(view, y - d.oy, d.sy)) {
                continue;
            }
            for (int z = z0; z <= z1; z++) {
                for (int x = x0; x <= x1; x++) {
                    String want = d.at(x, y, z);
                    if (want == null) {
                        continue;   // not part of any schematic region
                    }
                    String name = live.name(x, y, z);
                    if (name == null) {
                        continue;   // live air (or not loaded): the hologram shows what goes there
                    }
                    Kind kind;
                    if (d.isAir(want)) {
                        if (ignoreRemove.test(name)) {
                            continue;
                        }
                        kind = Kind.REMOVE;
                    } else if (!StateNorm.compareKey(want).equals(StateNorm.compareKey(live.state(x, y, z)))) {
                        // compared without neighbour-computed properties: a stair still "straight" until its
                        // neighbour is placed, a fence without its connections yet, is right
                        kind = Kind.WRONG;
                    } else {
                        continue;
                    }
                    double dx = x + 0.5 - px;
                    double dy = y + 0.5 - py;
                    double dz = z + 0.5 - pz;
                    hits.add(new Hit(x, y, z, kind, dx * dx + dy * dy + dz * dz));
                }
            }
        }
        hits.sort(Comparator.comparingDouble(Hit::distSq));
        return hits.size() > max ? List.copyOf(hits.subList(0, max)) : hits;
    }

    /** Counts per kind. */
    static Map<Kind, Integer> count(List<Hit> hits) {
        Map<Kind, Integer> out = new LinkedHashMap<>();
        out.put(Kind.WRONG, 0);
        out.put(Kind.REMOVE, 0);
        hits.forEach(h -> out.merge(h.kind(), 1, Integer::sum));
        return out;
    }

    /** A point on a block's outline, in half blocks (so corners and edge midpoints are whole numbers). */
    record Point(int x2, int y2, int z2) {
    }

    /**
     * The particle points of the outlines: each block's 8 corners and its 12 edge midpoints, shared points once
     * (a patch of wrong blocks shares edges). A point both kinds share keeps the nearer block's kind.
     */
    static Map<Point, Kind> outline(List<Hit> hits) {
        Map<Point, Kind> out = new LinkedHashMap<>();
        for (Hit h : hits) {
            int x = h.x() * 2;
            int y = h.y() * 2;
            int z = h.z() * 2;
            for (int i = 0; i <= 2; i++) {
                for (int j = 0; j <= 2; j++) {
                    for (int k = 0; k <= 2; k++) {
                        int odd = (i == 1 ? 1 : 0) + (j == 1 ? 1 : 0) + (k == 1 ? 1 : 0);
                        if (odd <= 1) {   // 0: a corner, 1: an edge midpoint; 2+: face / centre (not drawn)
                            out.putIfAbsent(new Point(x + i, y + j, z + k), h.kind());
                        }
                    }
                }
            }
        }
        return out;
    }

    /** Ignore-list matcher: block ids ("minecraft:fern", or "fern") and block tags ("#minecraft:flowers"). */
    static Predicate<String> ignoreMatcher(List<String> entries, java.util.function.Function<String, Set<String>> tagMembers) {
        Set<String> names = new HashSet<>();
        for (String e : entries) {
            String s = e.trim().toLowerCase(Locale.ROOT);
            if (s.startsWith("#")) {
                String tag = s.substring(1);
                names.addAll(tagMembers.apply(tag.contains(":") ? tag : "minecraft:" + tag));
            } else if (!s.isEmpty()) {
                names.add(s.contains(":") ? s : "minecraft:" + s);
            }
        }
        return names::contains;
    }

    // ------------------------------------------------------------------ runtime

    private static final Color RED = Color.fromRGB(255, 40, 40);
    private static final Color ORANGE = Color.fromRGB(255, 150, 0);

    private final HELBlueprint plugin;
    private Settings settings = Settings.DEFAULT;
    private Predicate<String> ignore = s -> false;
    private BukkitTask task;

    private record Cached(Design design, String file) {
    }

    /** Tile id -> loaded design. */
    private final Map<String, Cached> designs = new ConcurrentHashMap<>();
    private final Set<String> loading = ConcurrentHashMap.newKeySet();
    /** Tiles already reported as having no usable design (cleared on tiles.json change). */
    private final Set<String> reported = ConcurrentHashMap.newKeySet();
    /** Normalised state per live BlockData (CraftBlockData is equal by state): getAsString is the costly part. */
    private final Map<BlockData, String> normCache = new HashMap<>();

    WrongBlocks(HELBlueprint plugin) {
        this.plugin = plugin;
    }

    void settings(Settings s) {
        settings = s;
        ignore = ignoreMatcher(s.removeIgnore(), WrongBlocks::blockTag);
        if (task != null) {
            task.cancel();
            task = null;
        }
        if (s.enabled()) {
            task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, s.intervalTicks(), s.intervalTicks());
        }
    }

    Settings settings() {
        return settings;
    }

    void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    /** tiles.json changed: designs may have changed too. */
    void clearDesigns() {
        designs.clear();
        reported.clear();
    }

    /** A build ended. */
    void forget(String tileId) {
        designs.remove(tileId);
        reported.remove(tileId);
    }

    private static Set<String> blockTag(String key) {
        Set<String> out = new HashSet<>();
        NamespacedKey k = NamespacedKey.fromString(key);
        Tag<Material> tag = k == null ? null : Bukkit.getTag(Tag.REGISTRY_BLOCKS, k, Material.class);
        if (tag != null) {
            tag.getValues().forEach(m -> out.add(m.getKey().toString()));
        }
        return out;
    }

    /** Main thread, every interval: outlines for each Bedrock viewer near a build. */
    private void tick() {
        try {
            if (normCache.size() > 4096) {
                normCache.clear();
            }
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (!plugin.seesBlueprints(player) || !plugin.canView(player)) {
                    continue;
                }
                List<Hit> hits = hitsFor(player, null, settings.maxBlocks(), true);
                if (!hits.isEmpty()) {
                    draw(player, hits);
                }
            }
        } catch (RuntimeException e) {
            plugin.getLogger().warning("wrong-block outlines: " + e);
        }
    }

    /**
     * This player's wrong/remove blocks, nearest first, over every active build near them (or only `only`).
     * respectToggles: skip builds whose view is hidden or has outlines switched off (status counts ignore those).
     */
    List<Hit> hitsFor(Player player, Tile only, int max, boolean respectToggles) {
        Location at = player.getLocation();
        World world = at.getWorld();
        if (world == null) {
            return List.of();
        }
        String dim = world.getKey().toString();
        int r = settings.radius();
        List<Hit> all = new ArrayList<>();
        for (BlueprintSelector.Active a : plugin.activeBuilds()) {
            Tile tile = a.tile();
            if ((only != null && !only.id().equals(tile.id())) || !dim.equals(a.placement().dimension())
                    || ItemControls.distanceSq(tile, at.getX(), at.getY(), at.getZ()) > (double) r * r * 3) {
                continue;
            }
            BlueprintView view = plugin.viewOf(player, tile);
            if (respectToggles && (!view.visible() || !view.wrongBlocks())) {
                continue;
            }
            Design d = design(tile.id());
            if (d == null) {
                continue;
            }
            all.addAll(check(d, view, settings.layers(), at.getX(), at.getY(), at.getZ(), r, live(world), ignore, max));
        }
        all.sort(Comparator.comparingDouble(Hit::distSq));
        return all.size() > max ? all.subList(0, max) : all;
    }

    private Live live(World world) {
        return new Live() {
            @Override
            public String name(int x, int y, int z) {
                if (!world.isChunkLoaded(x >> 4, z >> 4)) {
                    return null;
                }
                Material m = world.getBlockAt(x, y, z).getType();
                return m.isAir() ? null : m.getKey().toString();
            }

            @Override
            public String state(int x, int y, int z) {
                Block b = world.getBlockAt(x, y, z);
                return normCache.computeIfAbsent(b.getBlockData(), bd -> StateNorm.norm(bd.getAsString()));
            }
        };
    }

    private void draw(Player player, List<Hit> hits) {
        World w = player.getWorld();
        // A little longer than the redraw, so outlines don't blink; a fixed block's outline is gone within one interval.
        int life = settings.intervalTicks() + 4;
        for (Map.Entry<Point, Kind> e : outline(hits).entrySet()) {
            Point p = e.getKey();
            Color c = e.getValue() == Kind.WRONG ? RED : ORANGE;
            if (settings.particle() == Look.TRAIL) {
                Location at = new Location(w, p.x2() / 2.0, p.y2() / 2.0, p.z2() / 2.0);
                player.spawnParticle(Particle.TRAIL, at, 1, 0, 0, 0, 0, new Particle.Trail(at, c, life));
            } else {
                Location at = new Location(w, p.x2() / 2.0, p.y2() / 2.0 + DUST_LIFT, p.z2() / 2.0);
                player.spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, new Particle.DustOptions(c, 0.8f));
            }
        }
    }

    // ------------------------------------------------------------------ recheck after building

    /** Players to recheck on the next tick (a block of theirs changed inside a build). */
    private final Set<java.util.UUID> recheck = new HashSet<>();

    @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(org.bukkit.event.block.BlockPlaceEvent event) {
        changed(event.getPlayer(), event.getBlock());
    }

    @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(org.bukkit.event.block.BlockBreakEvent event) {
        changed(event.getPlayer(), event.getBlock());
    }

    private void changed(Player player, Block block) {
        if (!settings.enabled() || !plugin.seesBlueprints(player) || !inActiveBuild(block)) {
            return;
        }
        if (recheck.add(player.getUniqueId()) && recheck.size() == 1) {
            Bukkit.getScheduler().runTask(plugin, this::recheckNow);   // next tick: the block is in the world by then
        }
    }

    private boolean inActiveBuild(Block b) {
        String dim = b.getWorld().getKey().toString();
        for (BlueprintSelector.Active a : plugin.activeBuilds()) {
            Tile t = a.tile();
            if (dim.equals(a.placement().dimension()) && b.getX() >= t.ox() && b.getX() < t.ox() + t.sx()
                    && b.getY() >= t.oy() && b.getY() < t.oy() + t.sy() && b.getZ() >= t.oz() && b.getZ() < t.oz() + t.sz()) {
                return true;
            }
        }
        return false;
    }

    private void recheckNow() {
        List<java.util.UUID> who = List.copyOf(recheck);
        recheck.clear();
        for (java.util.UUID id : who) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && plugin.canView(p)) {
                List<Hit> hits = hitsFor(p, null, settings.maxBlocks(), true);
                if (!hits.isEmpty()) {
                    draw(p, hits);
                }
            }
        }
    }

    /** The loaded design of an active build, or null (none, still loading, or broken: reported once). */
    Design design(String tileId) {
        Cached c = designs.get(tileId);
        if (c != null) {
            return c.design();
        }
        String file = plugin.designFile(tileId);
        if (file == null) {
            if (reported.add(tileId)) {
                plugin.getLogger().info(tileId + " has no design file in tiles.json (built before 2026-11-20?); no wrong-block outlines for it");
            }
            return null;
        }
        Path path = plugin.designsDir().resolve(file);
        if (!loading.add(tileId)) {
            return null;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                if (!Files.isRegularFile(path)) {
                    if (reported.add(tileId)) {
                        plugin.getLogger().warning("Design file missing for " + tileId + ": " + path + " (no wrong-block outlines)");
                    }
                    return;
                }
                Design d = Design.read(path);
                designs.put(tileId, new Cached(d, file));
                plugin.getLogger().info("Loaded design of " + tileId + " (" + d.sx + "x" + d.sy + "x" + d.sz + ", "
                        + d.paletteSize() + " states) for wrong-block outlines");
            } catch (Exception e) {
                if (reported.add(tileId)) {
                    plugin.getLogger().warning("Could not read design " + path + ": " + e.getMessage());
                }
            } finally {
                loading.remove(tileId);
            }
        });
        return null;
    }

    /** "/blueprint status" line for this player's target build. */
    String statusLine(Player player, Tile tile) {
        if (tile == null) {
            return null;
        }
        if (!settings.enabled()) {
            return "Wrong-block outlines are off (config.yml wrong-blocks.enabled).";
        }
        Design d = design(tile.id());
        if (d == null) {
            return plugin.designFile(tile.id()) == null
                    ? "No design file for " + tile.id() + ", so no wrong-block outlines (re-share it to make one)."
                    : "Design of " + tile.id() + " is loading; try again in a moment.";
        }
        Map<Kind, Integer> n = count(hitsFor(player, tile, Integer.MAX_VALUE, false));
        BlueprintView view = plugin.viewOf(player, tile);
        String where = switch (settings.layers()) {
            case FROM_SHOWN -> "from the lowest layer you see up";
            case ALL -> "in every layer";
            case SHOWN -> "in the layers you see";
        };
        return "Within " + settings.radius() + " blocks of you, " + where + ": " + n.get(Kind.WRONG) + " wrong (red), "
                + n.get(Kind.REMOVE) + " to remove (orange)" + (view.wrongBlocks() ? "" : " - outlines are off for this build");
    }
}
