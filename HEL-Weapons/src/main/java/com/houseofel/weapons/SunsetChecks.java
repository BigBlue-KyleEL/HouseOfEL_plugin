package com.houseofel.weapons;

import com.houseofel.weapons.engine.StaffMind;
import com.houseofel.weapons.engine.WeaponDefinition;
import com.houseofel.weapons.fx.NaraFx;
import com.houseofel.weapons.fx.ScytheFx;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.IntConsumer;
import java.util.function.IntPredicate;

/**
 * narashi-test checks for the Sunset Bubbler V2 (2026-12-25) that need somebody holding it: the dev server's test players
 * (tools/weapons/test-players, /heltest spawn 6) stand in for her. All are run by name, one after the other:
 * nara-clips, nara-ways, nara-rides, nara-rooms, nara-peak; nara-busy, then a restart, then nara-left.
 */
final class SunsetChecks {
    record Kit(Plugin plugin, WeaponItems items, WeaponDefinition staff, BubbleStream stream, BigBubble big, BubbleFeeding feeding,
               BubbleShield shield, BubbleLift lift, BubbleRide ride, BubbleCarry carry, Soap soap, StaffPose pose, NaraFx fx,
               WeaponDefinition leek, LeekPose leekPose) {
    }

    private static final int APART = 28;
    /** Belong to her quiet moments and her steps, not to a skill. */
    private static final Set<String> SMALL = Set.of("blown", "trail_0", "trail_1", "sun");

    private final Kit k;

    SunsetChecks(Kit kit) {
        k = kit;
    }

    void addTo(NarashiTest t) {
        t.addAlone("nara-clips", this::clips);
        for (int i = 0; i < SKILLS; i++) {
            int n = i;
            t.addAlone("nara-play-" + n, ctx -> play(ctx, n));
        }
        t.addAlone("nara-ways", this::ways);
        t.addAlone("nara-leek", ctx -> swaps(ctx, 0));
        t.addAlone("nara-rides", this::rides);
        t.addAlone("nara-rooms", this::rooms);
        t.addAlone("nara-peak", this::peak);
        t.addAlone("nara-busy", this::busy);
        t.addAlone("nara-left", this::left);
    }

    // ------------------------------------------------------------------ the stage

    private static Player her(int n) {
        return Bukkit.getPlayerExact("HelTest" + n);
    }

    private static boolean six(NarashiTest.Ctx ctx) {
        for (int i = 1; i <= 6; i++) {
            if (her(i) != null) continue;
            ctx.fail("needs the test players: /heltest spawn 6 (dev only)");
            return false;
        }
        return true;
    }

    private static Location spot(NarashiTest.Ctx ctx, int n) {
        Location l = ctx.at.clone().add(n * APART, 0, 0);
        l.setYaw(0);
        l.setPitch(0);
        return l;
    }

    private static List<Block> box(Location at, int x0, int y0, int z0, int x1, int y1, int z1) {
        List<Block> out = new ArrayList<>();
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) out.add(at.clone().add(x, y, z).getBlock());
        return out;
    }

    private static void set(List<Block> blocks, Material m) {
        blocks.forEach(b -> b.setType(m, false));
    }

    private static List<Block> floor(Location at) {
        return box(at, -8, -1, -6, 8, -1, 16);
    }

    private void ready(Player p, Location at, boolean bedrock) {
        if (bedrock) PlatformService.PRETEND.add(p.getUniqueId());
        else PlatformService.PRETEND.remove(p.getUniqueId());
        if (p.isInsideVehicle()) p.leaveVehicle();
        p.setSneaking(false);
        p.setSprinting(false);
        p.setGameMode(GameMode.SURVIVAL);
        p.setInvulnerable(true);
        p.getActivePotionEffects().forEach(e -> p.removePotionEffect(e.getType()));
        p.setFallDistance(0);
        p.setVelocity(new Vector());
        p.teleport(at);
        p.getInventory().clear();
        p.getInventory().setHeldItemSlot(0);
        p.getInventory().setItemInMainHand(k.items.create(k.staff, k.staff.defaultForm()));
        p.setHealth(p.getMaxHealth());
        p.setFoodLevel(20);
    }

    private static LivingEntity mob(Location at, EntityType type, double x, double y, double z) {
        LivingEntity e = (LivingEntity) at.getWorld().spawnEntity(at.clone().add(x, y, z), type);
        e.setSilent(true);
        e.setRemoveWhenFarAway(false);
        e.addScoreboardTag("hel_narashi_test");
        if (e instanceof org.bukkit.entity.Ageable a) a.setAdult();
        return e;
    }

    /** Every tick, from 1; until it says false. */
    private void each(IntPredicate what) {
        int start = Bukkit.getCurrentTick();
        Bukkit.getScheduler().runTaskTimer(k.plugin, task -> {
            boolean on = false;
            try {
                on = what.test(Bukkit.getCurrentTick() - start);
            } finally {
                if (!on) task.cancel();
            }
        }, 1, 1);
    }

    // ------------------------------------------------------------------ every clip

    /** All 42, seven on each player: each starts within a tick, runs its length and gives way to the next pose by itself. */
    private void clips(NarashiTest.Ctx ctx) {
        if (!six(ctx)) return;
        List<Block> stone = new ArrayList<>();
        List<Deque<StaffMind.Clip>> todo = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            stone.addAll(floor(spot(ctx, i)));
            todo.add(new ArrayDeque<>());
        }
        set(stone, Material.STONE);
        Set<String> steps = Set.of("ready", "walk", "run", "gun");        // these come from what she does, further down
        int n = 0;
        for (String name : new TreeSet<>(StaffMind.CLIPS.keySet())) {
            if (!steps.contains(name)) todo.get(n++ % 6).add(StaffMind.get(name));
        }
        Map<UUID, List<Object[]>> heard = new HashMap<>();
        k.pose.heard = (p, c) -> heard.computeIfAbsent(p.getUniqueId(), x -> new ArrayList<>()).add(new Object[]{Bukkit.getCurrentTick(), c});
        int[] left = {6}, good = {0};
        for (int i = 0; i < 6; i++) {
            Player p = her(i + 1);
            ready(p, spot(ctx, i), i % 2 == 1);
            Deque<StaffMind.Clip> mine = todo.get(i);
            int[] from = {0, 0};
            StaffMind.Clip[] now = {null};
            each(t -> {
                if (t < 20) return true;
                List<Object[]> h = heard.computeIfAbsent(p.getUniqueId(), x -> new ArrayList<>());
                int tick = Bukkit.getCurrentTick();
                StaffMind.Clip c = now[0];
                if (c == null) {
                    if (mine.isEmpty()) {
                        if (--left[0] == 0) steps(ctx, heard, good, stone);
                        return false;
                    }
                    if (t < from[1]) return true;
                    c = now[0] = mine.poll();
                    from[0] = tick;
                    h.clear();
                    if (c.loop()) k.pose.keep(p, c.name(), 1);
                    else k.pose.play(p, c.name());
                    return true;
                }
                int age = tick - from[0], lasts = c.loop() ? 50 : c.ticks();
                if (c.loop() && age < lasts) k.pose.keep(p, c.name(), 1);
                if (age < lasts + 6) return true;
                String want = "nara_" + c.name(), all = String.join(", ", h.stream().map(x -> x[1] + "@" + ((int) x[0] - from[0])).toList());
                Object[] next = h.stream().filter(x -> !x[1].equals(want)).findFirst().orElse(null);
                boolean ok = !h.isEmpty() && h.get(0)[1].equals(want) && (int) h.get(0)[0] - from[0] <= 1
                        && next != null && Math.abs((int) next[0] - from[0] - lasts) <= 3 && next[1].equals("nara_ready");
                if (ok) good[0]++;
                else ctx.fail(c.name() + " (" + lasts + " ticks): " + all);
                now[0] = null;
                from[1] = t + 4;
                return true;
            });
        }
    }

    /** ready, walk, run and gun: from her legs and her finger. */
    private void steps(NarashiTest.Ctx ctx, Map<UUID, List<Object[]>> heard, int[] good, List<Block> stone) {
        Player p = her(1);
        List<Object[]> h = heard.get(p.getUniqueId());
        h.clear();
        each(t -> {
            if (t <= 40 && t % 5 == 0) k.stream.input(p, "swing");
            if (t == 70) Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "heltest walk on");
            if (t == 100) p.setSprinting(true);
            if (t == 101 || t == 115) p.setSprinting(true);
            if (t == 130) Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "heltest walk off");
            if (t < 150) return true;
            List<String> got = h.stream().map(x -> String.valueOf(x[1]).replaceFirst("^nara_", "").replaceFirst("_up$", "")).toList();
            for (String want : List.of("gun", "gun_end", "ready", "walk", "run")) {
                if (got.contains(want)) good[0] += want.equals("gun_end") ? 0 : 1;
                else ctx.fail(want + " never came: " + got);
            }
            ctx.check(got.get(got.size() - 1).equals("ready"), "she ends in ready (" + got + ")");
            ctx.check(good[0] == StaffMind.CLIPS.size(), good[0] + " of " + StaffMind.CLIPS.size() + " clips start and end cleanly");
            k.pose.heard = (a, b) -> { };
            set(stone, Material.AIR);
            ctx.ok("over");
            return false;
        });
    }

    // ------------------------------------------------------------------ every skill, and every way out in the middle of it

    private enum Way { SWITCH, DEATH, TELEPORT, WORLD, QUIT }

    /** {@code casts}: what she does every tick (from 1) until the way out; {@code before}, {@code after}: ticks to it and from it. */
    private record Skill(String name, int before, int after, IntConsumer casts, List<LivingEntity> mobs) {
    }

    private Skill skill(int n, Player p, Location at) {
        UUID id = p.getUniqueId();
        World w = at.getWorld();
        List<LivingEntity> mobs = new ArrayList<>();
        return switch (n) {
            case 0 -> {
                mobs.add(mob(at, EntityType.IRON_GOLEM, 0, 0, 12));
                yield new Skill("stream", 23, 230, t -> {
                    if (t % 5 == 1) k.stream.input(p, "swing");
                }, mobs);
            }
            case 1 -> {
                mobs.add(mob(at, EntityType.HUSK, 0, 0, 14));
                yield new Skill("big bubble", 48, 370, t -> k.stream.input(p, "hold"), mobs);
            }
            case 2 -> {
                for (int i = 0; i < 3; i++) mobs.add(mob(at, EntityType.HUSK, i * 3 - 3, 0, 9));
                yield new Skill("bubble rain", 40, 220, t -> {
                    if (t != 1) return;
                    BigBubble.Bubble b = k.big.spawnFloating(id, w, at.toVector().add(new Vector(0, 6, 7)), 1.2);
                    b.pinned = true;
                    k.feeding.feed(b, k.feeding.settings().fullAt(), false, b.pos);
                    k.big.pop(b, "narashi-test");
                }, mobs);
            }
            case 3 -> {
                mobs.add(mob(at, EntityType.HUSK, 0, 0, 5));
                yield new Skill("shield and soap", 20, 240, t -> {
                    if (t == 1) k.shield.give(p, System.currentTimeMillis());
                    if (t == 1 || t == 9 || t == 18) k.soap.soap(mobs.get(0), id, System.currentTimeMillis() + t * 60L);
                }, mobs);
            }
            case 4 -> {
                mobs.add(mob(at, EntityType.HUSK, 0, 0, 5));
                yield new Skill("bubble trap", 20, 90, t -> {
                    if (t == 1) k.carry.trap(mobs.get(0), id);
                }, mobs);
            }
            case 5 -> {
                for (int i = 0; i < 3; i++) mobs.add(mob(at, EntityType.COW, i * 2 - 2, 0, 4));
                yield new Skill("bubble carry", 60, 90, t -> {
                    if (t == 1) mobs.forEach(m -> k.carry.hit(m, id, null));
                }, mobs);
            }
            case 6 -> new Skill("lift", 26, 350, t -> {
                p.setSneaking(true);
                k.stream.input(p, "hold");
            }, mobs);
            case 7 -> new Skill("flying the bubble", 120, 350, t -> {
                if (t > 50) return;
                p.setSneaking(true);
                k.stream.input(p, "hold");
            }, mobs);
            default -> {
                set(box(at, -1, 0, 3, 1, 2, 5), Material.WATER);
                mobs.add(mob(at, EntityType.COW, 0, 0.2, 4));
                mobs.get(0).setAI(false);
                yield new Skill("deep breath", 40, 90, t -> mobs.get(0).setRemainingAir(20), mobs);
            }
        };
    }

    /** One skill for the camera: HelTest1 casts it on the ground at spawn, HelTest2 stands by; nothing is checked. */
    private void play(NarashiTest.Ctx ctx, int n) {
        Location at = ctx.at.getWorld().getSpawnLocation().toBlockLocation().add(0.5, 0, 0.5);
        at.setY(at.getWorld().getHighestBlockYAt(at) + 1);
        at.setYaw(0);
        ready(her(1), at, false);
        her(2).teleport(at.clone().add(2.5, 0, 2));
        ctx.later(10, () -> {
            Skill s = skill(n, her(1), at);
            each(t -> {
                if (t <= s.before) s.casts.accept(t);
                if (t < s.before + 200) return true;
                s.mobs.forEach(Entity::remove);
                her(1).setSneaking(false);
                if (n == 8) set(box(at, -1, 0, 3, 1, 2, 5), Material.AIR);
                return false;
            });
        });
    }

    private static final int SKILLS = 9;

    private void ways(NarashiTest.Ctx ctx) {
        if (!six(ctx)) return;
        List<Block> stone = new ArrayList<>();
        for (int i = 0; i < 6; i++) stone.addAll(floor(spot(ctx, i)));
        set(stone, Material.STONE);
        way(ctx, 0, stone);
    }

    private void way(NarashiTest.Ctx ctx, int n, List<Block> stone) {
        if (n == SKILLS) {
            set(stone, Material.AIR);
            ctx.ok("over");
            return;
        }
        World other = Bukkit.getWorlds().stream().filter(w -> w != ctx.at.getWorld()).findFirst().orElseThrow();
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "heltest spawn 6");
        ready(her(6), spot(ctx, 5), true);                                // watches from beside them, as a Bedrock player
        Way[] all = Way.values();
        Skill[] s = new Skill[all.length];
        for (int i = 0; i < all.length; i++) ready(her(i + 1), spot(ctx, i), false);
        ctx.later(10, () -> {
            for (int i = 0; i < all.length; i++) {
                Player p = her(i + 1);
                Skill mine = s[i] = skill(n, p, spot(ctx, i));
                each(t -> {
                    if (t < mine.before) mine.casts.accept(t);
                    return t < mine.before;
                });
            }
            ctx.later(s[0].before, () -> {
                List<String> on = k.fx.playing(null);
                ctx.check(on.stream().anyMatch(x -> !SMALL.contains(x.split(" ")[0])), s[0].name + ": going on (" + on.size() + " effects)");
                for (int i = 0; i < all.length; i++) leave(all[i], her(i + 1), spot(ctx, i), other);
            });
            ctx.later(s[0].before + 6, () -> {
                for (Way w : List.of(Way.SWITCH, Way.QUIT)) {
                    Player p = her(w.ordinal() + 1);
                    ctx.check(p == null || k.pose.current(p) == null, s[0].name + ", " + w + ": no pose of hers is left on her");
                }
            });
            ctx.later(s[0].before + 30, () -> {
                settle(ctx, s[Way.SWITCH.ordinal()], her(Way.SWITCH.ordinal() + 1));
                Player dead = her(Way.DEATH.ordinal() + 1);
                if (dead != null && dead.isDead()) dead.spigot().respawn();
                if (!s[0].name.equals("deep breath")) return;             // whoever is under water near her staff keeps getting air
                for (int i = 0; i < all.length; i++) {
                    s[i].mobs.forEach(Entity::remove);
                    set(box(spot(ctx, i), -1, 0, 3, 1, 2, 5), Material.AIR);
                }
            });
            ctx.later(s[0].before + s[0].after, () -> {
                for (int i = 0; i < all.length; i++) after(ctx, s[i], all[i], spot(ctx, i));
                clean(ctx, s[0].name);
                for (int i = 0; i < all.length; i++) {
                    s[i].mobs.forEach(Entity::remove);
                    set(box(spot(ctx, i), -1, 0, 3, 1, 2, 5), Material.AIR);
                    spot(ctx, i).getNearbyEntities(30, 40, 30).stream().filter(e -> e instanceof Item).forEach(Entity::remove);
                }
                ctx.later(6, () -> way(ctx, n + 1, stone));
            });
        });
    }

    private static void leave(Way way, Player p, Location at, World other) {
        switch (way) {
            case SWITCH -> p.getInventory().setHeldItemSlot(3);
            case DEATH -> p.setHealth(0);
            case TELEPORT -> p.teleport(at.clone().add(0, 0, 90));
            case WORLD -> p.teleport(other.getSpawnLocation());
            case QUIT -> p.kick(net.kyori.adventure.text.Component.text("test"));
        }
    }

    /** As before V2, putting the staff away ends neither the ride nor the carrying: she gets off / sets them down herself. */
    private void settle(NarashiTest.Ctx ctx, Skill s, Player p) {
        BubbleRide.Ride r = k.ride.rides.get(p.getUniqueId());
        if (s.name.equals("lift") || s.name.equals("flying the bubble")) {
            ctx.check(r != null && k.pose.current(p) == null, s.name + ", SWITCH: she flies on, without the staff's pose");
            if (r != null) k.ride.getOff(r, "test");
        }
        if (s.name.equals("bubble carry")) {
            ctx.check(s.mobs.stream().allMatch(m -> k.carry.held.containsKey(m.getUniqueId())), s.name + ", SWITCH: the animals stay with her");
            k.carry.releaseAll(p.getUniqueId());
        }
    }

    private void after(NarashiTest.Ctx ctx, Skill s, Way way, Location at) {
        Player p = her(way.ordinal() + 1);
        List<String> wrong = new ArrayList<>();
        for (LivingEntity m : s.mobs) {
            if (!m.isValid()) continue;
            if (!m.hasGravity() || m instanceof Mob a && !a.isAware() || m.getScoreboardTags().contains(BubbleCarry.TAG)) wrong.add(m.getType() + " still in a bubble");
            if (k.soap.isSoaped(m)) wrong.add(m.getType() + " still soaped");
        }
        long barriers = box(at, -6, 0, -6, 6, 24, 16).stream().filter(b -> b.getType() == Material.BARRIER).count();
        if (barriers > 0) wrong.add(barriers + " barrier blocks");
        if (p != null && p.isInsideVehicle()) wrong.add("she still sits");
        if (p != null && k.ride.riding(p.getUniqueId())) wrong.add("still riding");
        ctx.check(wrong.isEmpty(), s.name + ", " + way + ": " + (wrong.isEmpty() ? "over, nothing stuck" : wrong));
    }

    /** No effect of a skill is on screen and no entity of ours is in any loaded chunk that nobody keeps track of. */
    private void clean(NarashiTest.Ctx ctx, String after) {
        List<String> on = k.fx.playing(null).stream().filter(x -> !SMALL.contains(x.split(" ")[0])).toList();
        long there = Bukkit.getWorlds().stream().flatMap(w -> w.getEntitiesByClass(Display.class).stream())
                .filter(e -> e.isValid() && e.getScoreboardTags().contains(ScytheFx.OWN)).count();
        ctx.check(on.isEmpty() && there <= k.fx.entities(), after + ": nothing left in the world " + on + " (" + there + " entities, " + k.fx.entities() + " known)");
    }

    // ------------------------------------------------------------------ from the staff to ducky's leek and back

    /** Hears what Bedrock is told about each player: clips and the number the held item reads. */
    private static final class Told implements org.bukkit.event.Listener {
        private final Map<UUID, List<Object[]>> clips = new HashMap<>();
        private final Map<UUID, Integer> mark = new HashMap<>();

        @org.bukkit.event.EventHandler
        public void on(com.houseofel.weapons.fx.WeaponFxEvent e) {
            Map<String, Object> d = e.get();
            if ("mark".equals(d.get("type"))) mark.put((UUID) d.get("target"), (Integer) d.get("value"));
            if (!"animate".equals(d.get("type")) || !com.houseofel.weapons.fx.BedrockFx.RUNTIME_CONTROLLER.equals(d.get("controller"))) return;
            clips.computeIfAbsent((UUID) d.get("target"), x -> new ArrayList<>())
                    .add(new Object[]{Bukkit.getCurrentTick(), String.valueOf(d.get("animation")).replace("animation.hel_weapons.tp.", "")});
        }
    }

    private static final int[] FROM_STAFF = {0, 1, 2, 5, 6, 7};
    private static final String[] FROM_LEEK = {"chop", "tap", "return", "pearl", "encore", "to-aura", "solo", "jet", "sonic", "to-leek", "chop-early", "chop"};

    /** Each of six takes the other weapon in the middle of a skill, there and back: only the one in the hand may pose him from then on. */
    private void swaps(NarashiTest.Ctx ctx, int round) {
        if (!six(ctx)) return;
        Told told = new Told();
        Bukkit.getPluginManager().registerEvents(told, k.plugin);
        List<Block> stone = new ArrayList<>();
        List<Skill> skills = new ArrayList<>();
        int[] at = new int[6];
        for (int i = 0; i < 6; i++) {
            stone.addAll(floor(spot(ctx, i)));
            ready(her(i + 1), spot(ctx, i), i % 2 == 1);
        }
        set(stone, Material.STONE);
        for (int i = 0; i < 6; i++) {
            Player p = her(i + 1);
            Skill s = skill(FROM_STAFF[i], p, spot(ctx, i));
            skills.add(s);
            String back = FROM_LEEK[(i + round * 6) % FROM_LEEK.length];
            each(t -> {
                int u = t - 10 - s.before;
                if (t > 10 && u < 0) s.casts.accept(t - 10);
                if (u == 0) hand(told, p, at, k.items.create(k.leek, k.leek.defaultForm()));
                if (u == 1) p.setSneaking(false);
                if (u == 40) posed(ctx, told, p, at[p.getName().charAt(7) - '1'], "ducky_", s.name + " -> leek");
                if (u == 45) WeaponCommand.leekShow.play(p, back);
                if (u == 72) hand(told, p, at, k.items.create(k.staff, k.staff.defaultForm()));
                if (u == 112) posed(ctx, told, p, at[p.getName().charAt(7) - '1'], "nara_", back + " -> staff");
                if (u >= 115 && u < 142) hand(told, p, at, u % 6 < 3 ? k.items.create(k.leek, k.leek.defaultForm()) : k.items.create(k.staff, k.staff.defaultForm()));   // wildly to and fro
                if (u == 185) posed(ctx, told, p, at[p.getName().charAt(7) - '1'], "nara_", "to and fro, then the staff");
                if (u == 190) {
                    BubbleRide.Ride r = k.ride.rides.get(p.getUniqueId());
                    if (r != null) k.ride.getOff(r, "test");
                    k.carry.releaseAll(p.getUniqueId());
                    hand(told, p, at, null);
                }
                if (u == 230) {
                    List<Object[]> all = told.clips.getOrDefault(p.getUniqueId(), List.of());
                    String last = all.isEmpty() ? "nothing" : String.valueOf(all.get(all.size() - 1)[1]);
                    ctx.check(last.equals("off") && told.mark.getOrDefault(p.getUniqueId(), -1) == 0 && !k.leekPose.on(p), "empty hand after both: his own pose again (" + last + ")");
                }
                return u < 230;
            });
        }
        ctx.later(620, () -> {
            clean(ctx, "both weapons");
            org.bukkit.event.HandlerList.unregisterAll(told);
            skills.forEach(s -> s.mobs.forEach(Entity::remove));
            set(stone, Material.AIR);
            if (round == 0) ctx.later(6, () -> swaps(ctx, 1));
            else ctx.ok("over");
        });
    }

    private static void hand(Told told, Player p, int[] at, org.bukkit.inventory.ItemStack item) {
        at[p.getName().charAt(7) - '1'] = Bukkit.getCurrentTick();
        p.getInventory().setItemInMainHand(item);
    }

    /** From eight ticks after the change on, every clip he gets is {@code whose}, he has one, and the item's number is set. */
    private void posed(NarashiTest.Ctx ctx, Told told, Player p, int since, String whose, String what) {
        List<Object[]> after = told.clips.getOrDefault(p.getUniqueId(), List.of()).stream().filter(x -> (int) x[0] >= since).toList();
        List<String> late = after.stream().filter(x -> (int) x[0] > since + 8).map(x -> x[1] + "@" + ((int) x[0] - since)).toList();
        String last = after.isEmpty() ? "nothing" : String.valueOf(after.get(after.size() - 1)[1]);
        boolean strange = late.stream().anyMatch(x -> !x.startsWith(whose) && !x.startsWith("off@") || x.startsWith("ducky_off"));
        boolean mine = whose.equals("nara_") ? k.pose.current(p) != null && !k.leekPose.on(p) : k.leekPose.on(p) && k.pose.current(p) == null;
        ctx.check(last.startsWith(whose) && !last.equals("ducky_off") && !strange && mine && told.mark.getOrDefault(p.getUniqueId(), 0) != 0,
                what + ": posed by what is in the hand (" + last + ", number " + told.mark.get(p.getUniqueId()) + (strange ? ", strange: " + late : "") + ")");
    }

    // ------------------------------------------------------------------ on and off the ride

    /** (Test players don't fall, so ride_float is only seen with a real client.) What she looks like getting on, flying and getting off, high up and just above the ground; twice in a row. */
    private void rides(NarashiTest.Ctx ctx) {
        if (!six(ctx)) return;
        Player p = her(1);
        Location at = spot(ctx, 0);
        List<Block> stone = floor(at);
        set(stone, Material.STONE);
        ready(p, at, false);
        List<String> got = new ArrayList<>();
        k.pose.heard = (q, c) -> {
            String name = c.replaceFirst("^nara_", "");
            if (q == p && (got.isEmpty() || !got.get(got.size() - 1).equals(name))) got.add(name);
        };
        each(t -> {
            int u = (t - 10) % 330;
            if (t < 10) return true;
            if (u < 40) {
                p.setSneaking(true);
                k.stream.input(p, "hold");
            }
            if (u == 20) ctx.check(p.isInsideVehicle() && k.ride.lifting(p.getUniqueId()), "on it, going up");
            if (u == 100) {
                ctx.check(p.isInsideVehicle() && !k.ride.lifting(p.getUniqueId()), "flying");
                k.ride.getOff(k.ride.rides.get(p.getUniqueId()), "test");
                ctx.check(!p.isInsideVehicle() && p.hasPotionEffect(org.bukkit.potion.PotionEffectType.SLOW_FALLING), "off, floating down");
            }
            if (u == 325) {
                ctx.check(got.containsAll(List.of("ride_call", "ride_up", "ride_idle", "ride_hop", "ride_land", "ready"))
                        && got.indexOf("ride_hop") > got.indexOf("ride_up"), "her poses: " + got);
                got.clear();
                clean(ctx, "ride");
            }
            if (t < 10 + 659) return true;
            k.pose.heard = (a, b) -> { };
            set(stone, Material.AIR);
            ctx.ok("over");
            return false;
        });
    }

    // ------------------------------------------------------------------ carried animals where there is no room

    private void rooms(NarashiTest.Ctx ctx) {
        Location a = spot(ctx, 0), b = spot(ctx, 1), c = spot(ctx, 2), d = spot(ctx, 3), e = spot(ctx, 4);
        for (int x = -2; x <= 19; x++) for (int z = -2; z <= 3; z++) {     // awake although nobody stands there
            ctx.at.getWorld().addPluginChunkTicket((ctx.at.getBlockX() >> 4) + x, (ctx.at.getBlockZ() >> 4) + z, k.plugin);
        }
        List<Block> stone = new ArrayList<>();
        // under a ceiling two blocks high, open to the sides
        stone.addAll(box(a, -7, -1, -7, 7, -1, 7));
        stone.addAll(box(a, -7, 2, -7, 7, 2, 7));
        // a closet, three by three
        stone.addAll(shell(b, -2, -1, -2, 2, 3, 2));
        // a corridor two wide, she walks through it
        stone.addAll(box(c, -4, -1, -2, 4, -1, 24));
        stone.addAll(box(c, -2, 0, -2, -2, 2, 24));
        stone.addAll(box(c, 1, 0, -2, 1, 2, 24));
        stone.addAll(box(c, -2, 3, -2, 1, 3, 24));
        // trees every four blocks, she walks between them
        stone.addAll(box(d, -10, -1, -8, 10, -1, 28));
        for (int x = -10; x <= 10; x += 4) for (int z = -8; z <= 28; z += 4) stone.addAll(box(d, x + (z / 4 % 2 == 0 ? 0 : 2), 0, z, x + (z / 4 % 2 == 0 ? 0 : 2), 5, z));
        // a room seven by seven with a door, she walks out of it
        stone.addAll(box(e, -9, -1, -5, 9, -1, 24));
        List<Block> house = shell(e, -4, -1, -4, 4, 3, 4);
        house.removeAll(box(e, 0, 0, 4, 0, 1, 4));
        stone.addAll(house);
        // the same house again: whether they get through hangs on where in the doorway she walks and where her steps fall
        double[][] doors = {{0.2, 0.25, 0.2}, {-0.2, 0.5, 0.28}, {0.12, 0.75, 0.13}, {-0.07, 0.9, 0.2}, {0.2, 0.6, 0.28}};
        for (int i = 0; i < doors.length; i++) {
            Location f = spot(ctx, 5 + i);
            stone.addAll(box(f, -9, -1, -5, 9, -1, 24));
            List<Block> next = shell(f, -4, -1, -4, 4, 3, 4);
            next.removeAll(box(f, 0, 0, 4, 0, 1, 4));
            stone.addAll(next);
            double pace = doors[i][2];
            boolean back = i == 4;
            room(ctx, "door " + (i + 1) + (back ? ", out and in again" : ""), f.clone().add(doors[i][0], 0, doors[i][1]), 1.5,
                    t -> t > 60 && t < 120 ? pace : back && t > 180 && t < 240 ? -pace : 0, back ? 380 : 300);
        }
        set(stone, Material.STONE);
        room(ctx, "low ceiling", a, 1.0, t -> 0, 260);
        room(ctx, "closet", b, 0.6, t -> 0, 260);
        room(ctx, "corridor", c.clone().add(-0.5, 0, 0), 0.4, t -> t > 40 && t < 140 ? 0.2 : 0, 260);
        room(ctx, "between trees", d.clone().add(1, 0, 0), 0.6, t -> t > 40 && t < 140 ? 0.2 : 0, 260);
        room(ctx, "out through a door", e.clone().add(0.2, 0, 0), 1.5, t -> t > 60 && t < 140 ? 0.2 : 0, 300);
        ctx.later(400, () -> {
            set(stone, Material.AIR);
            ctx.ok("over");
        });
    }

    private static List<Block> shell(Location at, int x0, int y0, int z0, int x1, int y1, int z1) {
        List<Block> out = box(at, x0, y0, z0, x1, y1, z1);
        out.removeAll(new HashSet<>(box(at, x0 + 1, y0 + 1, z0 + 1, x1 - 1, y1 - 1, z1 - 1)));
        return out;
    }

    /** Three cows round a point that moves along +z like she would. Never in a block, never left behind, always going round. */
    private void room(NarashiTest.Ctx ctx, String name, Location at, double spread, java.util.function.IntToDoubleFunction step, int ticks) {
        UUID owner = UUID.randomUUID();
        List<LivingEntity> cows = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            cows.add(mob(at, EntityType.COW, 0, 0, (i - 1) * spread));
            k.carry.hit(cows.get(i), owner, at);
        }
        Vector start = at.toVector();
        int[] inside = {0}, away = new int[3], longest = {0};
        StringBuilder trace = new StringBuilder();
        double[] wide = {0}, turned = new double[3], last = new double[3];
        each(t -> {
            at.add(0, 0, step.applyAsDouble(t));
            if (t % 15 == 0 || t > ticks - 100 && t % 5 == 0) for (int c = 0; c < 3; c++) {
                BubbleCarry.Held h = k.carry.held.get(cows.get(c).getUniqueId());
                trace.append("\n   #").append(c);
                Vector v = cows.get(c).getLocation().toVector().subtract(start);
                trace.append(' ').append(t).append(": she ").append(BigBubble.round(at.getZ() - start.getZ())).append(", it ").append(BigBubble.round(v.getX())).append('/')
                        .append(BigBubble.round(v.getY())).append('/').append(BigBubble.round(v.getZ()));
                if (h != null && h.crumb != null) trace.append(" to ").append(BigBubble.round(h.crumb.getX() - start.getX())).append('/').append(BigBubble.round(h.crumb.getY() - start.getY())).append('/').append(BigBubble.round(h.crumb.getZ() - start.getZ()));
                if (h != null) trace.append(" r ").append(BigBubble.round(h.radius)).append(" room ").append(BigBubble.round(h.room));
            }
            for (int i = 0; i < 3; i++) {
                LivingEntity m = cows.get(i);
                if (t > 5 && m.getWorld().hasCollisionsIn(m.getBoundingBox().expand(-0.06))) inside[0]++;
                Vector v = m.getLocation().toVector().subtract(at.toVector());
                double far = Math.hypot(v.getX(), v.getZ()), angle = Math.atan2(v.getZ(), v.getX());
                away[i] = far > 6 || Math.abs(v.getY()) > 3.5 ? away[i] + 1 : 0;
                longest[0] = Math.max(longest[0], away[i]);
                if (t > ticks - 100) {
                    turned[i] += Math.IEEEremainder(angle - last[i], 2 * Math.PI);
                    wide[0] = Math.max(wide[0], far);
                }
                last[i] = angle;
            }
            if (t < ticks) return true;
            long held = cows.stream().filter(m -> k.carry.held.containsKey(m.getUniqueId())).count();
            double least = Math.toDegrees(java.util.Arrays.stream(turned).sorted().skip(1).findFirst().orElse(0));   // one may wait beside her until a trunk is out of its way
            ctx.check(held == 3 && inside[0] == 0, name + ": all three still carried, " + inside[0] + " ticks inside a block");
            ctx.check(longest[0] < 40, name + ": left behind for at most " + longest[0] + " ticks");
            ctx.check(least > 20, name + ": keep going round, two of them at least " + Math.round(least) + " degrees in 5 s, up to " + BigBubble.round(wide[0]) + " blocks out");
            if (longest[0] >= 40 || least <= 20) k.plugin.getLogger().info("[nara-rooms] " + name + trace);
            k.carry.releaseAll(owner);
            cows.forEach(Entity::remove);
            return false;
        });
    }

    // ------------------------------------------------------------------ what is on her screen at the worst moment

    /** Writes every effect she and a friend see, tick by tick; tools/weapons/narashi_v2/peak.py counts the faces. */
    private void peak(NarashiTest.Ctx ctx) {
        if (!six(ctx)) return;
        Location at = spot(ctx, 0);
        List<Block> stone = box(at, -14, -1, -8, 14, -1, 24);
        set(stone, Material.STONE);
        Player p = her(1);
        for (int i = 1; i <= 6; i++) ready(her(i), i == 1 ? at : at.clone().add(i == 5 ? 3 : i == 6 ? 5 : i * 2 - 5, 0, 9), true);
        for (int i = 5; i <= 6; i++) her(i).teleport(spot(ctx, 8));       // three friends
        List<LivingEntity> mobs = new ArrayList<>();
        List<String> out = new ArrayList<>();
        each(t -> {
            if (t == 10) for (int i = 0; i < 6; i++) mobs.add(mob(at, EntityType.IRON_GOLEM, (i % 3) * 3 - 3, 0, 10 + i / 3 * 3));
            if (t == 20 || t == 40 || t == 60) for (LivingEntity m : mobs) k.soap.soap(m, p.getUniqueId(), System.currentTimeMillis());
            if (t == 62) k.big.pop(big(p, at, 2.2, 10), "narashi-test");
            if (t == 200) {
                BigBubble.Bubble b = big(p, at, 6, 11);
                b.pinned = true;
                k.feeding.feed(b, k.feeding.settings().fullAt(), false, b.pos);
                k.big.pop(b, "narashi-test");
            }
            if (t > 60) for (Player v : List.of(p, her(2))) out.add((t < 200 ? "pop" : "rain") + "|" + (v == p ? "her" : "friend") + "|" + t + "|" + String.join(",", k.fx.playing(v)));
            if (t < 360) return true;
            java.nio.file.Path file = k.plugin.getDataFolder().toPath().resolve("nara-peak.txt");
            try {
                java.nio.file.Files.write(file, out);
                ctx.ok("written: " + file);
            } catch (java.io.IOException e) {
                ctx.fail("not written: " + e);
            }
            mobs.forEach(Entity::remove);
            set(stone, Material.AIR);
            return false;
        });
    }

    private BigBubble.Bubble big(Player p, Location at, double y, double z) {
        return k.big.spawnFloating(p.getUniqueId(), at.getWorld(), at.toVector().add(new Vector(0, y, z)), 1.2);
    }

    // ------------------------------------------------------------------ a restart in the middle of everything

    /** Six players in the middle of nine skills, for 25 seconds. Stop (or kill) the server meanwhile, then run nara-left. */
    private void busy(NarashiTest.Ctx ctx) {
        if (!six(ctx)) return;
        for (int i = 0; i < 6; i++) {
            set(floor(spot(ctx, i)), Material.STONE);
            ready(her(i + 1), spot(ctx, i), i == 5);
        }
        ctx.later(10, () -> {
            int[] at = {5, 3, 4, 8, 0, 1, 2, 7, 6};                      // the slow ones first
            for (int i = 0; i < at.length; i++) {
                Player p = her(i % 6 + 1);
                Skill s = skill(at[i], p, spot(ctx, i % 6));
                int first = i < 6 ? 0 : 60;
                each(t -> {
                    if (t > first) s.casts.accept((t - first - 1) % 200 + 1);
                    return t < 500 && p.isOnline();
                });
            }
        });
        ctx.later(150, () -> ctx.ok("in the middle of it: " + k.fx.count() + " effects, " + k.fx.entities() + " entities, "
                + k.carry.held.size() + " animals and mobs held, " + k.ride.rides.size() + " rides"));
    }

    private void left(NarashiTest.Ctx ctx) {
        for (int i = 0; i < 6; i++) spot(ctx, i).getNearbyEntities(1, 1, 1);   // loads the chunks
        ctx.later(60, () -> {
            int barriers = 0, bubbles = 0, mobs = 0;
            List<String> wrong = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                Location at = spot(ctx, i);
                barriers += (int) box(at, -10, 0, -10, 10, 30, 20).stream().filter(b -> b.getType() == Material.BARRIER).count();
                for (Entity e : at.getWorld().getNearbyEntities(at, 14, 60, 30)) {
                    if (e.getScoreboardTags().contains(ScytheFx.OWN) || e instanceof Display || e.getType() == EntityType.INTERACTION || e.getType() == EntityType.ARMOR_STAND) bubbles++;
                    if (!(e instanceof LivingEntity m) || e instanceof Player || !e.getScoreboardTags().contains("hel_narashi_test")) continue;
                    mobs++;
                    if (!m.hasGravity() || m instanceof Mob a && !a.isAware() || m.getScoreboardTags().contains(BubbleCarry.TAG)) wrong.add(m.getType().name());
                    m.remove();
                }
                set(box(at, -1, 0, 3, 1, 2, 5), Material.AIR);
                set(floor(at), Material.AIR);
            }
            ctx.check(mobs > 0, mobs + " test mobs are still there from before the restart");
            ctx.check(barriers == 0 && bubbles == 0, "left behind: " + barriers + " barrier blocks, " + bubbles + " effect or seat entities");
            ctx.check(wrong.isEmpty(), "all mobs walk and fall again " + wrong);
        });
    }
}
