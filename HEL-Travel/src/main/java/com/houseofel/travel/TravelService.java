package com.houseofel.travel;

import com.houseofel.travel.bedrock.BedrockCamera;
import com.houseofel.travel.logic.InFlightRecord;
import com.houseofel.travel.logic.PathMath;
import com.houseofel.travel.logic.RestorePolicy;
import com.houseofel.travel.logic.SwoopPlan;
import com.houseofel.travel.logic.TravelSettings;
import com.houseofel.travel.logic.Vec3;
import com.houseofel.travel.logic.WaystoneNames;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/** Runs every swoop: interception, the per-tick timeline, and the always-safe restore. */
final class TravelService {
    enum State { PRELOAD, RUNNING, HANDBACK }

    /** One traveller mid-swoop. */
    static final class Swoop {
        final UUID id;
        final Player player;
        InFlightRecord record;
        final Location origin;
        final Location originEye;
        final Location destination;
        final boolean preview;
        String name;
        CameraDriver driver;
        SwoopPlan plan;
        State state = State.PRELOAD;
        int waited;
        int legIndex;
        int legTick;
        int handbackWait;
        boolean preloadDone;
        boolean bedrock;
        final List<long[]> chunks = new ArrayList<>();
        final long startedAt = System.currentTimeMillis();

        Swoop(Player p, InFlightRecord record, Location destination, boolean preview) {
            this.id = p.getUniqueId();
            this.player = p;
            this.record = record;
            this.origin = p.getLocation();
            this.originEye = p.getEyeLocation();
            this.destination = destination.clone();
            this.preview = preview;
        }

        World originWorld() { return origin.getWorld(); }
        World destWorld() { return destination.getWorld(); }
    }

    private final HELTravel plugin;
    private final InFlightStore store;
    private final Map<UUID, Swoop> swoops = new ConcurrentHashMap<>();
    private final Set<UUID> internal = new HashSet<>();
    private final Map<String, Integer> tickets = new HashMap<>();
    private TravelSettings settings;

    TravelService(HELTravel plugin, InFlightStore store, TravelSettings settings) {
        this.plugin = plugin;
        this.store = store;
        this.settings = settings;
    }

    void settings(TravelSettings s) { this.settings = s; }
    TravelSettings settings() { return settings; }
    boolean travelling(UUID id) { return swoops.containsKey(id); }
    Swoop swoop(UUID id) { return swoops.get(id); }
    Collection<Swoop> all() { return swoops.values(); }
    boolean isInternal(UUID id) { return internal.contains(id); }
    InFlightStore store() { return store; }

    /** Runs {@code r} with this player's teleports / game-mode / spectate changes marked as our own. */
    void internal(Player p, Runnable r) {
        boolean added = internal.add(p.getUniqueId());
        try {
            r.run();
        } finally {
            if (added) internal.remove(p.getUniqueId());
        }
    }

    // ------------------------------------------------------------------ start

    /** Starts a swoop to {@code destination} (feet position, with the arrival yaw/pitch). */
    Swoop start(Player p, Location destination, boolean preview) {
        if (destination.getWorld() == null || swoops.containsKey(p.getUniqueId())) return null;
        Location o = p.getLocation();
        InFlightRecord rec = new InFlightRecord(p.getUniqueId(), p.getGameMode().name(), p.getAllowFlight(),
                p.isFlying(), p.isInvulnerable(), spot(o), spot(destination), false, System.currentTimeMillis());
        store.write(rec);
        Swoop s = new Swoop(p, rec, destination, preview);
        swoops.put(s.id, s);

        p.closeInventory();
        clearWaystoneEffects(p);
        p.setInvulnerable(true);
        p.setFallDistance(0);
        p.setVelocity(new Vector());
        for (Player other : Bukkit.getOnlinePlayers()) if (other != p) other.hidePlayer(plugin, p);
        preload(s);
        plugin.getLogger().info("Swoop start: " + p.getName() + " " + describe(o) + " -> " + describe(destination)
                + (preview ? " (preview)" : ""));
        return s;
    }

    /** The datapack gives nausea 4 s + blindness 1 s to hide its instant teleport; the swoop replaces that. */
    private static void clearWaystoneEffects(Player p) {
        PotionEffect n = p.getPotionEffect(PotionEffectType.NAUSEA);
        if (n != null && n.getDuration() <= 80 && n.getAmplifier() == 0) p.removePotionEffect(PotionEffectType.NAUSEA);
        PotionEffect b = p.getPotionEffect(PotionEffectType.BLINDNESS);
        if (b != null && b.getDuration() <= 20 && b.getAmplifier() == 0) p.removePotionEffect(PotionEffectType.BLINDNESS);
    }

    private void preload(Swoop s) {
        World w = s.destWorld();
        int cx = s.destination.getBlockX() >> 4, cz = s.destination.getBlockZ() >> 4;
        int r = Math.max(0, Math.min(6, settings.preloadRadiusChunks()));
        List<CompletableFuture<?>> all = new ArrayList<>();
        for (int x = cx - r; x <= cx + r; x++) {
            for (int z = cz - r; z <= cz + r; z++) {
                final int fx = x, fz = z;
                all.add(w.getChunkAtAsync(x, z, true).thenAccept(c -> {
                    if (swoops.get(s.id) != s) return;
                    addTicket(w, fx, fz);
                    s.chunks.add(new long[]{fx, fz});
                }));
            }
        }
        CompletableFuture.allOf(all.toArray(CompletableFuture[]::new))
                .whenComplete((v, t) -> Bukkit.getScheduler().runTask(plugin, () -> s.preloadDone = true));
    }

    private void addTicket(World w, int x, int z) {
        String k = w.getUID() + ":" + x + ":" + z;
        int n = tickets.merge(k, 1, Integer::sum);
        if (n == 1) w.addPluginChunkTicket(x, z, plugin);
    }

    private void releaseTickets(Swoop s) {
        World w = s.destWorld();
        for (long[] c : s.chunks) {
            String k = w.getUID() + ":" + c[0] + ":" + c[1];
            Integer n = tickets.get(k);
            if (n == null) continue;
            if (n <= 1) {
                tickets.remove(k);
                w.removePluginChunkTicket((int) c[0], (int) c[1], plugin);
            } else {
                tickets.put(k, n - 1);
            }
        }
        s.chunks.clear();
    }

    // ------------------------------------------------------------------ per tick

    void tick() {
        for (Swoop s : new ArrayList<>(swoops.values())) {
            try {
                step(s);
            } catch (Throwable t) {
                plugin.getLogger().log(Level.SEVERE, "Swoop for " + s.player.getName() + " failed; restoring.", t);
                finish(s, RestorePolicy.Reason.ERROR);
            }
        }
    }

    private void step(Swoop s) {
        if (!s.player.isOnline()) {
            finish(s, RestorePolicy.Reason.QUIT);
            return;
        }
        switch (s.state) {
            case PRELOAD -> {
                s.waited++;
                if (s.preloadDone || s.waited >= TravelSettings.ticks(settings.preloadTimeoutSeconds())) {
                    if (!s.preloadDone) plugin.getLogger().warning("Destination chunks for " + s.player.getName()
                            + " not ready after " + settings.preloadTimeoutSeconds() + " s; flying anyway.");
                    begin(s);
                }
            }
            case RUNNING -> run(s);
            case HANDBACK -> {
                if (--s.handbackWait <= 0) finish(s, RestorePolicy.Reason.COMPLETE);
            }
        }
    }

    private void begin(Swoop s) {
        Player p = s.player;
        double eye = p.getEyeHeight();
        World ow = s.originWorld(), dw = s.destWorld();
        Vec3 oEye = vec(s.originEye);
        Vec3 dEye = vec(s.destination).add(new Vec3(0, eye, 0));
        boolean same = ow == dw;
        double pathTop = same ? pathTop(ow, oEye, dEye) : Double.NaN;
        SwoopPlan.Input in = new SwoopPlan.Input(oEye, s.originEye.getYaw(), s.originEye.getPitch(), dEye,
                s.destination.getYaw(), s.destination.getPitch(), same,
                top(ow, s.origin.getBlockX(), s.origin.getBlockZ()),
                top(dw, s.destination.getBlockX(), s.destination.getBlockZ()), pathTop,
                ow.hasCeiling(), dw.hasCeiling(), capY(ow), capY(dw));
        s.plan = SwoopPlan.plan(in, settings);
        s.bedrock = Bukkit.getPluginManager().isPluginEnabled("Geyser-Spigot") && BedrockCamera.isBedrock(s.id);
        s.driver = s.bedrock
                ? new BedrockDriver(p, this, settings.bedrockEaseType(), settings.bedrockBodyOffset(),
                settings.bedrockHandbackFade())
                : new JavaCamera(p, this, settings.javaInterpolationTicks(), settings.javaHandbackBlindTicks());
        s.state = State.RUNNING;
        s.legIndex = 0;
        s.legTick = 0;
        s.driver.begin(location(s, s.plan.legs().get(0).sample(0)));
        plugin.getLogger().info("Swoop plan for " + p.getName() + " (" + s.driver.platform() + "): "
                + s.plan.mode() + ", " + Math.round(Double.isFinite(s.plan.horizontalDistance())
                ? s.plan.horizontalDistance() : -1) + " blocks, cruise Y " + Math.round(s.plan.originCruiseY())
                + "/" + Math.round(s.plan.destCruiseY()) + ", " + s.plan.totalTicks() + " ticks.");
    }

    private void run(Swoop s) {
        List<SwoopPlan.Leg> legs = s.plan.legs();
        SwoopPlan.Leg leg = legs.get(s.legIndex);
        if (s.legTick == 0) {
            if (leg.kind() == SwoopPlan.Kind.BLACKOUT) {
                double in = leg.relocateTick() / 20.0;
                double hold = (leg.ticks() - leg.relocateTick()) / 20.0;
                s.driver.fadeStart(in, hold, settings.fadeOutSeconds());
            }
            s.driver.legStarted(leg, location(s, leg.sample(0)));
        }
        if (leg.kind() == SwoopPlan.Kind.BLACKOUT && s.legTick == leg.relocateTick()) {
            s.driver.relocate(location(s, leg.sample(s.legTick)), s.originWorld() != s.destWorld());
        }
        s.driver.tick(location(s, leg.sample(s.legTick)));
        s.legTick++;
        if (s.legTick >= leg.ticks()) {
            if (leg.kind() == SwoopPlan.Kind.BLACKOUT) s.driver.fadeEnd();
            s.legIndex++;
            s.legTick = 0;
            if (s.legIndex >= legs.size()) {
                s.driver.tick(location(s, leg.end()));
                s.handbackWait = s.driver.handbackStart();
                s.state = State.HANDBACK;
                if (s.handbackWait <= 0) finish(s, RestorePolicy.Reason.COMPLETE);
            }
        }
    }

    // ------------------------------------------------------------------ finish / restore

    /** Ends a swoop for any reason and puts the player back safely. Never throws. */
    void finish(Swoop s, RestorePolicy.Reason reason) {
        if (!swoops.remove(s.id, s)) return;
        Player p = s.player;
        try {
            if (s.driver != null) s.driver.release();
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "Camera release failed for " + p.getName(), t);
        }
        boolean placed = place(p, s.record, reason);
        restoreModes(p, s.record);
        for (Player other : Bukkit.getOnlinePlayers()) if (other != p) other.showPlayer(plugin, p);
        try {
            releaseTickets(s);
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "Chunk ticket release failed", t);
        }
        if (placed || reason != RestorePolicy.Reason.QUIT) {
            store.delete(s.id);
        } else {
            store.write(s.record); // finish on next join
        }
        if (reason == RestorePolicy.Reason.COMPLETE) arrival(s);
        if (reason != RestorePolicy.Reason.COMPLETE) {
            plugin.getLogger().info("Swoop for " + p.getName() + " ended early (" + reason.name().toLowerCase(Locale.ROOT)
                    + "); restored" + (placed ? "" : " (position left for next join)") + ".");
        }
    }

    /** Recovers a player from a marker left by a crash/restart (or a failed restore at logout). */
    void recover(Player p) {
        if (swoops.containsKey(p.getUniqueId())) return;
        InFlightRecord r = store.read(p.getUniqueId());
        if (r == null) {
            store.delete(p.getUniqueId());
            return;
        }
        if (p.getSpectatorTarget() != null) internal(p, () -> p.setSpectatorTarget(null));
        try {
            if (Bukkit.getPluginManager().isPluginEnabled("Geyser-Spigot") && BedrockCamera.isBedrock(p.getUniqueId())) {
                new BedrockCamera(p, "LINEAR", 0, false, l -> {}).release();
            }
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "Bedrock camera release on recovery failed", t);
        }
        place(p, r, RestorePolicy.Reason.RECOVERY);
        restoreModes(p, r);
        store.delete(p.getUniqueId());
        plugin.getLogger().info("Recovered " + p.getName() + " from an interrupted waystone swoop.");
    }

    /** Teleports per {@link RestorePolicy}. Returns false only when the player could not be placed. */
    private boolean place(Player p, InFlightRecord r, RestorePolicy.Reason reason) {
        Location dest = location(r.destination());
        Location origin = location(r.origin());
        RestorePolicy.Target t = RestorePolicy.target(reason, dest != null, origin != null, r.destinationRefused());
        if (t == RestorePolicy.Target.STAY) return true;
        for (int attempt = 0; attempt < 2 && t != RestorePolicy.Target.STAY; attempt++) {
            Location to = t == RestorePolicy.Target.DESTINATION ? dest : origin;
            boolean[] ok = {false};
            internal(p, () -> ok[0] = p.teleport(to, PlayerTeleportEvent.TeleportCause.PLUGIN));
            if (ok[0]) return true;
            plugin.getLogger().warning("Teleport of " + p.getName() + " to the " + t.name().toLowerCase(Locale.ROOT)
                    + " was refused.");
            t = RestorePolicy.fallback(t, origin != null);
        }
        // nowhere to put them: they may be up in the sky, so let them float down safely
        p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 20 * 30, 0, true, false, true));
        return false;
    }

    private void restoreModes(Player p, InFlightRecord r) {
        GameMode gm;
        try {
            gm = GameMode.valueOf(r.gameMode());
        } catch (IllegalArgumentException e) {
            gm = GameMode.SURVIVAL;
        }
        GameMode target = gm;
        if (p.getGameMode() != target) internal(p, () -> p.setGameMode(target));
        p.setAllowFlight(r.allowFlight() || target == GameMode.CREATIVE || target == GameMode.SPECTATOR);
        if (p.getAllowFlight()) p.setFlying(r.flying());
        p.setInvulnerable(r.invulnerable());
        p.setFallDistance(0);
        p.setVelocity(new Vector());
    }

    private void arrival(Swoop s) {
        Location at = s.destination.clone().add(0, 1, 0);
        World w = at.getWorld();
        if (settings.particles()) {
            w.spawnParticle(Particle.END_ROD, at, 40, 0.4, 0.8, 0.4, 0.03);
            w.spawnParticle(Particle.REVERSE_PORTAL, at, 60, 0.5, 0.9, 0.5, 0.05);
        }
        if (settings.sounds()) {
            w.playSound(at, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 0.8f);
            w.playSound(at, Sound.BLOCK_BEACON_POWER_SELECT, 0.4f, 1.6f);
        }
        String name = s.name != null ? s.name : (s.preview ? "Travel preview" : null);
        if (settings.title() && name != null) {
            s.player.showTitle(Title.title(Component.text(name, NamedTextColor.GOLD), Component.empty(),
                    Title.Times.times(Duration.ofMillis(250), Duration.ofMillis(1500), Duration.ofMillis(600))));
        }
        plugin.getLogger().info("Swoop done: " + s.player.getName() + " arrived"
                + (s.name != null ? " at '" + s.name + "'" : "") + " after "
                + (System.currentTimeMillis() - s.startedAt) + " ms.");
    }

    /** Ends every swoop now (plugin disable / server stop). */
    void finishAll(RestorePolicy.Reason reason) {
        for (Swoop s : new ArrayList<>(swoops.values())) finish(s, reason);
    }

    // ------------------------------------------------------------------ names

    /** Looks the destination waystone's name up (storage first, then the companion/fix caches). */
    void resolveName(Swoop s) {
        String dim = s.destWorld().getKey().toString();
        double x = s.destination.getX(), y = s.destination.getY(), z = s.destination.getZ();
        StringBuilder out = new StringBuilder();
        try {
            var sender = Bukkit.createCommandSender(c -> out.append(
                    net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(c))
                    .append('\n'));
            Bukkit.dispatchCommand(sender, "data get storage pk:common temp.targeted_waystone");
        } catch (Throwable t) {
            plugin.getLogger().log(Level.FINE, "Storage read failed", t);
        }
        WaystoneNames.Waystone w = WaystoneNames.parseStorage(out.toString());
        if (w != null && w.name() != null && WaystoneNames.matches(w, dim, x, y, z)) {
            s.name = w.name();
            return;
        }
        for (String folder : List.of("pkWaystonesCompanion", "pkWaystonesFix")) {
            var f = plugin.getDataFolder().toPath().getParent().resolve(folder).resolve("pk_waystones.json");
            try {
                if (!java.nio.file.Files.isRegularFile(f)) continue;
                String name = WaystoneNames.lookup(WaystoneNames.parseCache(java.nio.file.Files.readString(f)),
                        dim, x, y, z);
                if (name != null) {
                    s.name = name;
                    return;
                }
            } catch (Exception e) {
                plugin.getLogger().log(Level.FINE, "Could not read " + f, e);
            }
        }
    }

    // ------------------------------------------------------------------ helpers

    private Location location(Swoop s, SwoopPlan.Pose pose) {
        return toLocation(pose, pose.side() == SwoopPlan.Side.ORIGIN ? s.originWorld() : s.destWorld());
    }

    static Location toLocation(SwoopPlan.Pose pose, World w) {
        return new Location(w, pose.pos().x(), pose.pos().y(), pose.pos().z(),
                (float) PathMath.wrapDegrees(pose.yaw()), (float) PathMath.clamp(pose.pitch(), -90, 90));
    }

    private static Location location(InFlightRecord.Spot s) {
        if (s == null) return null;
        World w = Bukkit.getWorld(s.world());
        return w == null ? null : new Location(w, s.x(), s.y(), s.z(), s.yaw(), s.pitch());
    }

    private static InFlightRecord.Spot spot(Location l) {
        return new InFlightRecord.Spot(l.getWorld().getName(), l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch());
    }

    private static Vec3 vec(Location l) {
        return new Vec3(l.getX(), l.getY(), l.getZ());
    }

    private static double capY(World w) {
        return w.hasCeiling() ? w.getMinHeight() + w.getLogicalHeight() - 6 : w.getMaxHeight() - 2;
    }

    /** Highest terrain (incl. trees) in a small grid around (x, z), loaded chunks only; NaN if none loaded. */
    private double top(World w, int x, int z) {
        int r = Math.max(0, settings.terrainRadius());
        int step = Math.max(1, r / 2);
        double best = Double.NaN;
        for (int dx = -r; dx <= r; dx += step) {
            for (int dz = -r; dz <= r; dz += step) {
                int bx = x + dx, bz = z + dz;
                if (!w.isChunkLoaded(bx >> 4, bz >> 4)) continue;
                double y = w.getHighestBlockYAt(bx, bz, HeightMap.MOTION_BLOCKING) + 1;
                best = Double.isNaN(best) ? y : Math.max(best, y);
            }
        }
        return best;
    }

    /** Highest loaded terrain along the straight line, every 16 blocks (unloaded stretches are skipped). */
    private static double pathTop(World w, Vec3 a, Vec3 b) {
        double d = a.horizontalDistance(b);
        int n = (int) Math.min(256, Math.ceil(d / 16.0));
        double best = Double.NaN;
        for (int i = 1; i < n; i++) {
            Vec3 p = Vec3.lerp(a, b, (double) i / n);
            int bx = (int) Math.floor(p.x()), bz = (int) Math.floor(p.z());
            if (!w.isChunkLoaded(bx >> 4, bz >> 4)) continue;
            double y = w.getHighestBlockYAt(bx, bz, HeightMap.MOTION_BLOCKING) + 1;
            best = Double.isNaN(best) ? y : Math.max(best, y);
        }
        return best;
    }

    static String describe(Location l) {
        return l.getWorld().getName() + " " + l.getBlockX() + "," + l.getBlockY() + "," + l.getBlockZ();
    }
}
