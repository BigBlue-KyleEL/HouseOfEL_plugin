package com.houseofel.weapons;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * /hel weapon narashi-test [part|all]  (admin / console; dev only): runs the server-side code path of each Sunset
 * Bubbler piece headlessly, with test mobs in a sealed spot high above spawn, and reports OK / FAIL per check in chat
 * and the log ("[narashi-test]"). Proves the code runs without errors; it does not judge feel or looks (Kyle does).
 */
public final class NarashiTest {
    /** One check: gets a Ctx, calls ok()/fail(), may schedule later steps with ctx.later(). */
    public interface Check extends Consumer<Ctx> {
    }

    public final class Ctx {
        final String part;
        final CommandSender sender;
        public final Location at;
        final List<LivingEntity> spawned = new ArrayList<>();

        Ctx(String part, CommandSender sender, Location at) {
            this.part = part;
            this.sender = sender;
            this.at = at;
        }

        /** The same part, somewhere else (several set-ups side by side). */
        Ctx moved(double dx, double dy, double dz) {
            return new Ctx(part, sender, at.clone().add(dx, dy, dz));
        }

        public void ok(String what) {
            report("OK   " + part + ": " + what);
        }

        public void fail(String what) {
            report("FAIL " + part + ": " + what);
        }

        public void check(boolean cond, String what) {
            if (cond) ok(what);
            else fail(what);
        }

        /** A still, silent test mob (no AI) at {@code at} + offset. Removed after the test. */
        public LivingEntity mob(EntityType type, double dx, double dy, double dz) {
            LivingEntity e = (LivingEntity) at.getWorld().spawnEntity(at.clone().add(dx, dy, dz), type);
            if (e instanceof Mob m) {
                m.setAI(false);
                m.setRemoveWhenFarAway(false);
            }
            e.setSilent(true);
            e.setPersistent(false);
            e.addScoreboardTag("hel_narashi_test");
            spawned.add(e);
            return e;
        }

        /** A test mob that keeps its AI (needed where it must move, e.g. towed by Bubble Carry). */
        public LivingEntity mobAi(EntityType type, double dx, double dy, double dz) {
            LivingEntity e = mob(type, dx, dy, dz);
            if (e instanceof Mob m) m.setAI(true);
            return e;
        }

        public void later(long ticks, Runnable r) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                try {
                    r.run();
                } catch (RuntimeException e) {
                    fail("threw " + e);
                    plugin.getLogger().log(java.util.logging.Level.WARNING, "[narashi-test] " + part, e);
                }
            }, ticks);
        }

        private void report(String line) {
            plugin.getLogger().info("[narashi-test] " + line);
            if (!(sender instanceof org.bukkit.command.ConsoleCommandSender)) sender.sendMessage(line);
        }
    }

    private final Plugin plugin;
    private final Map<String, Check> checks = new LinkedHashMap<>();
    private int runs;

    public NarashiTest(Plugin plugin) {
        this.plugin = plugin;
    }

    public void add(String part, Check check) {
        checks.put(part, check);
    }

    /** Parts that reach across the whole test area: "all" leaves them out, they are run by name afterwards. */
    private final java.util.Set<String> alone = new java.util.HashSet<>();

    public void addAlone(String part, Check check) {
        alone.add(part);
        checks.put(part, check);
    }

    public void run(CommandSender sender, String[] args) {
        run(sender, args, "");
    }

    /** Only the parts whose name starts with {@code prefix} ("kyuti-": /hel weapon kyuti-test); a part may be named
     *  with or without the prefix. */
    public void run(CommandSender sender, String[] args, String prefix) {
        String which = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "all";
        if (!prefix.isEmpty() && !which.equals("all") && !which.startsWith(prefix)) which = prefix + which;
        World w = Bukkit.getWorlds().get(0);
        // a sealed test spot: 90 blocks above spawn, away from anything built; chunk kept loaded while testing
        Location base = w.getSpawnLocation().clone().add(0.5, 90, 0.5 + 48 * (runs++ % 6));   // each run its own row
        base.getChunk().addPluginChunkTicket(plugin);
        int n = 0;
        long delay = 0;
        for (Map.Entry<String, Check> e : checks.entrySet()) {
            if (!e.getKey().startsWith(prefix)) continue;
            if (!which.equals("all") && !e.getKey().equals(which)) continue;
            if (which.equals("all") && alone.contains(e.getKey())) {
                plugin.getLogger().info("[narashi-test] not in \"all\", run it by name: " + e.getKey());
                continue;
            }
            Location at = base.clone().add(n * 16, 0, 0);   // one spot per part, 16 blocks apart
            for (int cx = -1; cx <= 1; cx++) {   // the neighbours too: mobs in them stand frozen otherwise (no player near)
                for (int cz = -1; cz <= 1; cz++) w.addPluginChunkTicket((at.getBlockX() >> 4) + cx, (at.getBlockZ() >> 4) + cz, plugin);
            }
            Ctx ctx = new Ctx(e.getKey(), sender, at);
            long start = delay;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                try {
                    e.getValue().accept(ctx);
                } catch (RuntimeException | LinkageError ex) {   // a missing API field is an Error: it must count as a FAIL
                    ctx.fail("threw " + ex);
                    plugin.getLogger().log(java.util.logging.Level.WARNING, "[narashi-test] " + e.getKey(), ex);
                }
            }, start);
            // tidy up 15 s after the part started (long enough for an auto-burst + the 5 s Bubble Rain to finish)
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                ctx.spawned.forEach(m -> {
                    if (m.isValid()) m.remove();
                });
                ctx.report("done " + e.getKey());
            }, start + 300);
            n++;
            delay += 10;
        }
        if (n == 0) sender.sendMessage("test parts: " + String.join(", ", checks.keySet().stream()
                .filter(k -> k.startsWith(prefix)).toList()) + ", all");
        else plugin.getLogger().info("[narashi-test] started " + n + " part(s) at " + base.getBlockX() + " " + base.getBlockY() + " " + base.getBlockZ());
    }
}
