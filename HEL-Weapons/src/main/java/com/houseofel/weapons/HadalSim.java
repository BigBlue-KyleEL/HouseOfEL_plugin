package com.houseofel.weapons;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * duet-test: the Hadal Knell played by a stand-in (a Citizens player NPC, by reflection; the parts report a FAIL without
 * Citizens), through the same tick loop as a real player. Added 2026-12-16 after "right click does nothing" on a stuck
 * anchor got past the headless checks.
 */
final class HadalSim {
    private HadalSim() {
    }

    private static final class Stage {
        final NarashiTest.Ctx ctx;
        final HadalKnell hadal;
        final Player p;
        final Object npc;
        final HadalKnell.Anchor a;
        final List<Block> blocks = new ArrayList<>();

        Stage(NarashiTest.Ctx ctx, HadalKnell hadal, int life) throws ReflectiveOperationException {
            this.ctx = ctx;
            this.hadal = hadal;
            for (int x = -6; x <= 9; x++) for (int z = -6; z <= 6; z++) block(x, -1, z);
            Class<?> api = Class.forName("net.citizensnpcs.api.CitizensAPI"), store = Class.forName("net.citizensnpcs.api.npc.NPCDataStore");
            Object reg = api.getMethod("createAnonymousNPCRegistry", store)
                    .invoke(null, Class.forName("net.citizensnpcs.api.npc.MemoryNPCDataStore").getConstructor().newInstance());
            Class<?> regT = Class.forName("net.citizensnpcs.api.npc.NPCRegistry"), npcT = Class.forName("net.citizensnpcs.api.npc.NPC");
            npc = regT.getMethod("createNPC", EntityType.class, String.class).invoke(reg, EntityType.PLAYER, "KnellTest");
            npcT.getMethod("spawn", Location.class).invoke(npc, ctx.at);
            p = (Player) npcT.getMethod("getEntity").invoke(npc);
            UUID id = p.getUniqueId();
            hadal.standIns.put(id, p);
            a = hadal.anchor(p);
            a.world = ctx.at.getWorld();
            ctx.later(life, () -> {
                hadal.home(a, p, null);
                hadal.standIns.remove(id);
                hadal.anchors.remove(id);
                try {
                    npcT.getMethod("destroy").invoke(npc);
                } catch (ReflectiveOperationException e) {
                    ctx.fail("stand-in not removed: " + e);
                }
                blocks.forEach(b -> b.setType(Material.AIR, false));
            });
        }

        void block(int x, int y, int z) {
            Block b = ctx.at.clone().add(x, y, z).getBlock();
            if (!b.getType().isAir()) return;
            b.setType(Material.STONE, false);
            blocks.add(b);
        }

        void wall() {
            for (int y = 0; y < 4; y++) for (int z = -3; z <= 3; z++) block(8, y, z);
        }

        /** Throws from his chest toward +x. */
        void launch(double speed, double charge) {
            a.pos = p.getLocation().add(0.9, 1.4, 0).toVector();
            a.vel = new Vector(speed, 0.05, 0);
            a.charge = charge;
            a.returning = false;
            a.state = HadalKnell.State.FLYING;
        }

        double dist() {
            return a.pos.distance(p.getLocation().add(0, 1.1, 0).toVector());
        }
    }

    interface Part {
        void run(Stage s);
    }

    private static void play(NarashiTest.Ctx ctx, HadalKnell hadal, int life, Part part) {
        try {
            part.run(new Stage(ctx, hadal, life));
        } catch (ReflectiveOperationException e) {
            ctx.fail("no stand-in: " + e);
        }
    }

    /**
     * 2026-12-19: through a group into the wall; right click locks everything on the chain for 5 s, even when he lets go;
     * then the anchor comes back and drags each of them about 3 blocks toward him. Nothing hurts.
     */
    static void pull(NarashiTest.Ctx ctx, HadalKnell hadal) {
        play(ctx, hadal, 240, s -> {
            s.wall();
            LivingEntity a = ctx.mobAi(EntityType.HUSK, 5.5, 0, 0.3), b = ctx.mobAi(EntityType.HUSK, 6.5, 0, -0.3);
            s.launch(1.3, 0.5);
            ctx.later(14, () -> {
                ctx.check(s.a.state == HadalKnell.State.STUCK, "medium throw went through two husks into the wall behind (" + s.a.state + ")");
                ctx.check(s.a.loops.size() == 2, "chain runs round both husks (" + s.a.loops.size() + ")");
                ctx.check(Math.abs(s.a.face.getX()) > 0.9, "stuck the way it flew in");
                s.a.testPull = true;
                ctx.later(4, () -> s.a.testPull = false);
                Location[] at = new Location[2];
                ctx.later(3, () -> {
                    at[0] = a.getLocation();
                    at[1] = b.getLocation();
                });
                ctx.later(90, () -> ctx.check(s.a.state == HadalKnell.State.STUCK && a.getLocation().distance(at[0]) < 0.3
                        && b.getLocation().distance(at[1]) < 0.3, "still locked after 4.5 s, although he let go"));
                ctx.later(120, () -> {
                    Vector me = s.p.getLocation().toVector();
                    double da = at[0].toVector().distance(me) - a.getLocation().toVector().distance(me), db = at[1].toVector().distance(me) - b.getLocation().toVector().distance(me);
                    ctx.check(s.a.state == HadalKnell.State.HAND, "then it came back to his hand (" + s.a.state + ")");
                    ctx.check(da > 2 && da < 4.5 && db > 2 && db < 4.5, "and dragged them " + BigBubble.round(da) + " and " + BigBubble.round(db) + " blocks toward him");
                    ctx.check(a.getHealth() == a.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue(), "not hurt");
                });
            });
        });
    }

    /** 2026-12-16 note 3: held left click: spins, fills the marks, lets go toward the cursor, then drags him after it. */
    static void tow(NarashiTest.Ctx ctx, HadalKnell hadal, HadalMelee melee) {
        play(ctx, hadal, 260, s -> {
            Location look = s.p.getLocation();
            for (int c = 0; c < 9; c++) {   // nobody is online to load the way
                for (int x = -1; x <= 1; x++) {
                    ctx.at.getWorld().addPluginChunkTicket((ctx.at.getBlockX() >> 4) + x, (ctx.at.getBlockZ() >> 4) + c, org.bukkit.Bukkit.getPluginManager().getPlugin("HEL-Weapons"));
                }
            }
            look.setYaw(0);      // +z, a little up
            look.setPitch(-12);
            s.p.teleport(look);
            s.a.pos = ctx.at.toVector().add(new Vector(4, 0.2, 0));
            s.a.state = HadalKnell.State.LYING;
            for (int t = 0; t < 100; t += 5) ctx.later(t + 1, () -> hadal.attackHeld(s.p.getUniqueId(), !s.a.tow));
            melee.startSwing(s.p);
            double[] low = {0}, far = {0, 0, 0};
            ctx.later(5, () -> low[0] = s.a.pos.getY() - ctx.at.getY());
            ctx.later(45, () -> ctx.check(low[0] < 0.5 && s.a.swinging && s.a.pos.getY() > ctx.at.getY() + 0.8,
                    "starts on the ground (" + BigBubble.round(low[0]) + "), keeps spinning while held"));
            for (int t = 60; t < 250; t++) {
                ctx.later(t, () -> {
                    if (!s.a.tow) return;
                    if (!s.a.towPull) far[0] = s.a.towFlown;
                    far[1] = Math.max(far[1], s.a.towFlown);
                    far[2] = Math.max(far[2], s.p.getLocation().distance(look));
                });
            }
            ctx.later(252, () -> ctx.check(far[0] >= 18 && far[1] >= 95 && far[2] > 60, "let go by itself; flew " + Math.round(far[0])
                    + " blocks before it took him, " + Math.round(far[1]) + " in all, dragged him " + Math.round(far[2])));
        });
    }

    /** 2027-01-02: ducky crouches by the chain in the air and fires: he stays on it; lets go of Shift: his shots push him again. */
    static void chainFlight(NarashiTest.Ctx ctx, HadalKnell hadal, HadalTeam team, LeekFlight flight, WeaponItems items, com.houseofel.weapons.engine.WeaponDefinition leek) {
        Player d = org.bukkit.Bukkit.getPlayerExact("HelTest1");
        if (d == null) {
            ctx.fail("needs the test players: /heltest spawn 3 (dev only)");
            return;
        }
        Location home = d.getLocation();
        var held = d.getInventory().getItemInMainHand().clone();
        Vector ahead = new Vector(0, 0, 1);
        play(ctx, hadal, 80, s -> {
            s.wall();
            s.launch(1.3, 0.5);
            d.getInventory().setItemInMainHand(items.create(leek, leek.defaultForm()));
            Location by = ctx.at.clone().add(4, 0.3, 0);
            ctx.later(8, () -> d.teleport(by.clone().add(0, 6, 0)));             // really falling: else he still counts as standing
            for (int t = 18; t < 40; t += 2) ctx.later(t, () -> d.teleport(by));
            ctx.later(16, () -> d.setSneaking(true));
            ctx.later(22, () -> {
                ctx.check(s.a.state == HadalKnell.State.STUCK && !d.isOnGround() && team.holdsOn(d), "he hangs on the chain in the air (" + s.a.state
                        + (d.isOnGround() ? ", but stands" : "") + (team.holdsOn(d) ? "" : ", but does not hold on") + ")");
                flight.stepped(d, new Vector());
                flight.given = new Vector();
                ctx.check(flight.shot(d, ahead) == LeekFlight.NONE && flight.given.lengthSquared() == 0 && flight.idle(d), "fires while he hangs on it: not torn off");
                d.setSneaking(false);
            });
            ctx.later(26, () -> {
                ctx.check(!team.holdsOn(d), "lets go of Shift: off the chain");
                flight.stepped(d, new Vector());
                flight.shot(d, ahead);
                ctx.check(flight.given.getZ() < -.1, "and his shots push him again (" + flight.given + ")");
            });
            ctx.later(42, () -> {
                d.getInventory().setItemInMainHand(held);
                d.setFallDistance(0);
                d.teleport(home);
            });
        });
    }

    /** 2026-12-17: spinning beside a "mountain" (a wall 3 blocks to his side): never inside it, and let go clear of it. */
    static void mountain(NarashiTest.Ctx ctx, HadalKnell hadal, HadalMelee melee) {
        play(ctx, hadal, 200, s -> {
            for (int x = 3; x <= 8; x++) for (int y = 0; y < 8; y++) for (int z = -8; z <= 8; z++) s.block(x, y, z);
            for (int c = 0; c < 9; c++) {
                for (int x = -1; x <= 1; x++) {
                    ctx.at.getWorld().addPluginChunkTicket((ctx.at.getBlockX() >> 4) + x, (ctx.at.getBlockZ() >> 4) + c, org.bukkit.Bukkit.getPluginManager().getPlugin("HEL-Weapons"));
                }
            }
            Location look = s.p.getLocation();
            look.setYaw(0);
            look.setPitch(-10);
            s.p.teleport(look);
            s.a.pos = ctx.at.toVector().add(new Vector(-3, 0.2, 0));
            s.a.state = HadalKnell.State.LYING;
            for (int t = 0; t < 100; t += 5) ctx.later(t + 1, () -> hadal.attackHeld(s.p.getUniqueId(), !s.a.tow));
            melee.startSwing(s.p);
            int[] inside = {0};
            boolean[] went = {false};
            for (int t = 1; t < 130; t++) {
                ctx.later(t, () -> {
                    if ((s.a.swinging || s.a.tow) && !s.a.pos.toLocation(ctx.at.getWorld()).getBlock().isPassable()) inside[0]++;
                    went[0] |= s.a.tow && s.a.towFlown > 8;
                });
            }
            ctx.later(132, () -> ctx.check(inside[0] == 0 && went[0], "spun beside the wall without entering it (" + inside[0]
                    + " ticks inside) and flew off clear of it (" + went[0] + ")"));
        });
    }

    /** 2026-12-16 note 7: hauled to an anchor behind a 3-high wall: he gets over it. */
    static void climb(NarashiTest.Ctx ctx, HadalKnell hadal) {
        play(ctx, hadal, 200, s -> {
            for (int y = 0; y < 3; y++) for (int z = -6; z <= 6; z++) s.block(4, y, z);
            s.a.pos = ctx.at.toVector().add(new Vector(8.5, 0.15, 0));
            s.a.face = new Vector(0, -1, 0);
            s.a.state = HadalKnell.State.STUCK;
            s.a.testPull = s.a.testSneak = true;
            boolean[] there = {false};
            int[] when = {0};
            for (int t = 2; t < 150; t++) {
                int k = t;
                ctx.later(t, () -> {
                    if (!there[0] && hadal.perch.on(s.a.owner)) {
                        there[0] = true;
                        when[0] = k;
                    }
                });
            }
            ctx.later(152, () -> ctx.check(there[0], "over the wall and onto the anchor (" + when[0] + " ticks, now "
                    + s.p.getLocation().toVector().subtract(ctx.at.toVector()) + ", " + s.a.bends.size() + " bends)"));
        });
    }

    /** Note 5: walking round a pillar bends the chain, walking back frees it. */
    static void wrap(NarashiTest.Ctx ctx, HadalKnell hadal) {
        play(ctx, hadal, 160, s -> {
            for (int y = 0; y < 4; y++) s.block(4, y, 0);
            s.a.pos = ctx.at.toVector().add(new Vector(8, 0.3, 0));
            s.a.state = HadalKnell.State.STUCK;
            int[] most = {0};
            boolean[] cut = {false};
            for (int t = 0; t <= 80; t++) {
                int k = t;
                ctx.later(2 + t, () -> {
                    double ang = Math.toRadians(-80 + (k <= 40 ? k * 6 : (80 - k) * 6));   // -80 .. 160 degrees round the pillar and back
                    s.p.teleport(ctx.at.clone().add(4 - 4 * Math.cos(ang), 0, 4 * Math.sin(ang)));
                    most[0] = Math.max(most[0], s.a.bends.size());
                    if (k == 40) {
                        List<Vector> pts = hadal.points(s.a, s.p);
                        for (int i = 1; i < pts.size(); i++) {
                            Vector d = pts.get(i).clone().subtract(pts.get(i - 1));
                            if (d.length() > 0.6 && s.a.world.rayTraceBlocks(pts.get(i - 1).toLocation(s.a.world), d.clone().normalize(), d.length() - 0.3) != null) cut[0] = true;
                        }
                    }
                });
            }
            ctx.later(86, () -> {
                ctx.check(most[0] >= 2, "chain went round the pillar (" + most[0] + " bends)");
                ctx.check(!cut[0], "no piece of it runs through the pillar");
                ctx.check(s.a.bends.isEmpty(), "walking back unwound it (" + s.a.bends.size() + " left)");
            });
        });
    }

    /** 2026-12-22: the Maw opens where the anchor is stuck, and the anchor is back in his hand moments later. */
    static void mawRecall(NarashiTest.Ctx ctx, HadalKnell hadal, KrakensMaw maw) {
        play(ctx, hadal, 220, s -> {
            s.a.pos = ctx.at.toVector().add(new Vector(8, 0.3, 0));
            s.a.state = HadalKnell.State.STUCK;
            ctx.later(5, () -> {
                for (int i = 0; i < 12; i++) maw.feed(s.p.getUniqueId(), 10);
                maw.trigger(s.p);
                var open = maw.maws.get(s.p.getUniqueId());
                ctx.check(open != null, "the Maw is open");
                ctx.later(15, () -> ctx.check(s.a.state == HadalKnell.State.HAND && maw.maws.get(s.p.getUniqueId()) == open, "the anchor is back in his hand, the Maw goes on (" + s.a.state + ")"));
            });
        });
    }

    /** 2026-12-19: no maximum: twenty husks along the line, all held, then all locked by the bell. */
    static void many(NarashiTest.Ctx ctx, HadalKnell hadal) {
        play(ctx, hadal, 120, s -> {
            s.a.pos = ctx.at.toVector().add(new Vector(8, 0.3, 0));
            s.a.state = HadalKnell.State.STUCK;
            s.p.teleport(ctx.at.clone().add(-4, 0, 0));
            List<LivingEntity> husks = new ArrayList<>();
            for (int i = 0; i < 20; i++) husks.add(ctx.mob(EntityType.HUSK, -3 + i * 0.5, 0, i % 2 == 0 ? 0.2 : -0.2));
            ctx.later(10, () -> {
                long held = husks.stream().filter(s.a::holds).count();
                ctx.check(held == 20, "20 husks on the line, " + held + " on the chain");
                ctx.check(hadal.lockAll(s.a, System.currentTimeMillis(), 500) >= 20, "the bell locks them all");
            });
        });
    }

    /** 2026-12-19: a chained mob is never let go, however far round he walks; the Ship's Bell lock pins it, then frees it. */
    static void hold(NarashiTest.Ctx ctx, HadalKnell hadal) {
        play(ctx, hadal, 200, s -> {
            s.a.pos = ctx.at.toVector().add(new Vector(8, 0.3, 0));
            s.a.state = HadalKnell.State.STUCK;
            LivingEntity m = ctx.mob(EntityType.HUSK, 4, 0, 0);
            m.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).setBaseValue(200);
            m.setHealth(200);
            boolean[] lost = {false};
            for (int t = 5; t <= 45; t++) {
                int k = t;
                ctx.later(t, () -> {
                    double ang = Math.toRadians((k - 5) * 5);   // 200 degrees round the anchor, 8 blocks out
                    s.p.teleport(ctx.at.clone().add(8 - 8 * Math.cos(ang), 0, 8 * Math.sin(ang)));
                    if (k > 6 && !s.a.holds(m)) lost[0] = true;
                });
            }
            ctx.later(48, () -> {
                ctx.check(!lost[0] && s.a.holds(m), "chained husk still held after he walked 200 degrees round");
                List<Vector> pts = hadal.points(s.a, s.p);
                ctx.check(pts.stream().anyMatch(v -> v.distance(m.getLocation().add(0, m.getHeight() / 2, 0).toVector()) < 0.1), "the chain still runs through it");
                Location spot = m.getLocation();
                int n = hadal.lockAll(s.a, System.currentTimeMillis(), 1500);
                double[] far = {0};
                for (int t = 1; t < 22; t++) {
                    ctx.later(t, () -> {
                        m.setVelocity(new Vector(0.5, 0.3, 0.2));
                        far[0] = Math.max(far[0], m.getLocation().distance(spot));
                    });
                }
                var speed = m.getAttribute(org.bukkit.attribute.Attribute.MOVEMENT_SPEED);
                ctx.later(22, () -> ctx.check(n == 1 && far[0] < 0.8 && speed.getValue() == 0, "Ship's Bell: shoved every tick, it stays put ("
                        + BigBubble.round(far[0]) + " blocks off at most)"));
                ctx.later(45, () -> ctx.check(speed.getValue() > 0 && s.a.holds(m), "lock over: it can move again, still on the chain"));
            });
        });
    }

    /** 2026-12-19: the Ship's Bell brings a husk 24 blocks to the bell (not to him, 6 blocks aside), faster, and stops arrows. */
    static void bell(NarashiTest.Ctx ctx, HadalKnell hadal, HadalShield shield) {
        play(ctx, hadal, 220, s -> {
            for (int x = -1; x <= 26; x++) for (int z = -1; z <= 1; z++) s.block(x, -1, z);
            for (int c = 0; c < 4; c++) ctx.at.getWorld().addPluginChunkTicket((ctx.at.getBlockX() >> 4) + c, ctx.at.getBlockZ() >> 4, org.bukkit.Bukkit.getPluginManager().getPlugin("HEL-Weapons"));
            ctx.later(20, () -> {
                org.bukkit.entity.Mob z = (org.bukkit.entity.Mob) ctx.mobAi(EntityType.HUSK, 24, 0, 0);
                double plain = z.getAttribute(org.bukkit.attribute.Attribute.MOVEMENT_SPEED).getValue();
                Location bell = s.p.getLocation();
                int n = shield.ring(s.p, bell, System.currentTimeMillis());
                s.p.teleport(bell.clone().add(-5, 0, 5));
                ctx.later(15, () -> ctx.check(n >= 1 && Math.abs(z.getAttribute(org.bukkit.attribute.Attribute.MOVEMENT_SPEED).getValue() / plain - 1.5) < 0.01,
                        "bell: called " + n + ", it runs 50% faster (" + BigBubble.round(plain) + " -> " + z.getAttribute(org.bukkit.attribute.Attribute.MOVEMENT_SPEED).getValue() + ", " + z.getAttribute(org.bukkit.attribute.Attribute.MOVEMENT_SPEED).getModifiers() + " " + z.getActivePotionEffects() + ")"));
                ctx.later(120, () -> ctx.check(z.isValid() && z.getLocation().distance(bell) < 4 && z.getTarget() == null, "came from 24 blocks to "
                        + BigBubble.round(z.getLocation().distance(bell)) + " from the bell, after nobody"));
                org.bukkit.entity.Arrow arrow = ctx.at.getWorld().spawnArrow(s.p.getLocation().add(0, 1.5, 10), new Vector(0, 0, -1), 0.6f, 0);
                arrow.setShooter((org.bukkit.projectiles.ProjectileSource) z);
                arrow.setGravity(false);
                ctx.later(8, () -> ctx.check(!arrow.isValid(), "its arrow stopped near him while the bell rings"));
            });
        });
    }

    /**
     * Bell Brawl (Kyle 2026-12-24): a test player carries the anchor while the bell tolls. Five kinds of mobs run after them
     * and hit; nobody has a target, no creeper goes off, lit or not; thrown on, they leave the friend and run to the anchor;
     * back in Kyle's hand they stay where they were sent last; then everything is as before.
     */
    static void brawl(NarashiTest.Ctx ctx, HadalKnell hadal, HadalShield shield, HadalTeam team, AllMightChop chop, WeaponItems items,
                      com.houseofel.weapons.engine.WeaponDefinition leek) {
        Player f = org.bukkit.Bukkit.getPlayerExact("HelTest1");
        if (f == null) {
            ctx.fail("needs the test players: /heltest spawn 1 (dev only)");
            return;
        }
        play(ctx, hadal, 420, s -> {
            for (int x = -9; x <= 16; x++) for (int z = -9; z <= 9; z++) s.block(x, -1, z);
            for (int x = -9; x <= 16; x++) for (int z : new int[]{-9, 9}) for (int y = 0; y < 3; y++) s.block(x, y, z);
            for (int z = -9; z <= 9; z++) for (int x : new int[]{-9, 16}) for (int y = 0; y < 3; y++) s.block(x, y, z);
            Location home = f.getLocation(), spot = ctx.at.clone().add(4, 0, 0);
            var most = f.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
            var held = f.getInventory().getItemInMainHand().clone();
            var mode = f.getGameMode();
            f.teleport(spot);
            f.setGameMode(org.bukkit.GameMode.SURVIVAL);
            f.setInvulnerable(false);
            most.setBaseValue(400);
            f.setHealth(400);
            f.getInventory().setItemInMainHand(items.create(leek, leek.form(DuckyLeek.AURA).orElseThrow()));
            List<org.bukkit.entity.Mob> mobs = new ArrayList<>();
            EntityType[] kinds = {EntityType.HUSK, EntityType.SKELETON, EntityType.CREEPER, EntityType.SPIDER, EntityType.ENDERMAN};
            for (int i = 0; i < kinds.length; i++) {
                var m = (org.bukkit.entity.Mob) ctx.at.getWorld().spawnEntity(ctx.at.clone().add(9, 0, -4 + 2 * i), kinds[i]);   // not ctx.mob: this takes longer than those live
                m.setPersistent(false);
                m.setRemoveWhenFarAway(false);
                if (kinds[i] == EntityType.SKELETON) m.getEquipment().setHelmet(new org.bukkit.inventory.ItemStack(Material.IRON_HELMET));
                m.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).setBaseValue(200);   // they outlive the Chop
                m.setHealth(200);
                mobs.add(m);
            }
            // what the game says it would have done to them, before anybody's protection, without what the last hit has already taken
            double[] raw = {0};
            double[] shove = {0};   // (the stand-in itself is no measure: the game lets a crowd push it about, a real player's own game decides that)
            var ears = new org.bukkit.event.Listener() {
                @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.MONITOR, ignoreCancelled = true)
                public void onShove(io.papermc.paper.event.entity.EntityKnockbackEvent e) {
                    if (!e.getEntity().equals(f)) return;
                    shove[0]++;
                }

                @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.LOWEST, ignoreCancelled = true)
                public void onHurt(org.bukkit.event.entity.EntityDamageEvent e) {
                    if (!e.getEntity().equals(f) || !chop.in(f)) return;
                    raw[0] += e.getDamage();
                }
            };
            org.bukkit.Bukkit.getPluginManager().registerEvents(ears, org.bukkit.Bukkit.getPluginManager().getPlugin("HEL-Weapons"));
            ctx.later(400, () -> org.bukkit.event.HandlerList.unregisterAll(ears));
            var creeper = (org.bukkit.entity.Creeper) mobs.get(2);
            int[] arrows = {0}, targets = {0}, fuse = {0};
            boolean[] near = new boolean[kinds.length];
            for (int t = 22; t < 334; t++) ctx.later(t, () -> {
                for (int i = 0; i < mobs.size(); i++) {
                    if (mobs.get(i).getTarget() != null) targets[0]++;
                    near[i] |= HadalTaunt.reaches(mobs.get(i), f);
                }
                fuse[0] = Math.max(fuse[0], creeper.getFuseTicks());
                arrows[0] += (int) ctx.at.getNearbyEntities(20, 8, 20).stream().filter(org.bukkit.entity.Arrow.class::isInstance).count();
            });
            UUID kyle = s.a.owner;
            ctx.later(10, () -> creeper.setIgnited(true));                      // already swelling when it is called
            ctx.later(20, () -> {
                s.a.pos = ctx.at.toVector().add(new Vector(4, 0.3, 0));
                s.a.state = HadalKnell.State.LYING;
                int n = shield.ring(s.p, s.a.pos.toLocation(s.a.world), System.currentTimeMillis());
                long own = mobs.stream().filter(m -> shield.taunt.called(m.getUniqueId())).count();      // a stray one from another part is called, too
                ctx.check(own == 5 && !creeper.isIgnited(), "called " + own + " of 5 (" + n + " in all); the creeper that was already swelling stopped");
            });
            ctx.later(50, () -> {                                               // picked up after it rang
                ctx.check(shield.brawl(kyle)[0] == 0, "nobody carries it: no hits");
                s.a.carrier = f.getUniqueId();
                s.a.state = HadalKnell.State.CARRIED;
                ctx.check(!team.throwsOn(f), "the Aura leek in hand while it tolls: the click is the Chop's");
                creeper.setIgnited(true);                                       // flint and steel
                ctx.check(!creeper.isIgnited(), "a called creeper cannot be lit");
            });
            ctx.later(130, () -> {
                double[] b = shield.brawl(kyle);
                ctx.check(b[0] >= 3 && b[1] > 3, "in 4 s the five did " + (int) b[0] + " hits, " + BigBubble.round(b[1]) + " damage after the protection");
                ctx.check(near[0] && near[1] && near[2] && near[3] && near[4], "all five got to the friend " + java.util.Arrays.toString(near) + mobs.stream().map(m -> " " + m.getType() + " " + BigBubble.round(m.getLocation().distance(f.getLocation()))).toList());
                ctx.check(chop.begin(f, 78), "the Chop starts with the anchor in the arms");
                ctx.later(75, () -> ctx.check(shove[0] == 0, "no hit has shoved the friend, before the Chop or in it"));
                ctx.later(76, () -> {
                    double[] d = shield.brawl(kyle);
                    double taken = chop.taken(f), after = d[1] - b[1];
                    ctx.check(Math.abs(raw[0] - taken) < 0.01, "it counted what came in before any protection (" + BigBubble.round(raw[0]) + ")");
                    ctx.check(taken > 0 && Math.abs(after - taken * 0.7) < 0.3, "3.8 s of the Chop: " + (int) (d[0] - b[0]) + " hits, it counted " + BigBubble.round(taken)
                            + ", the friend lost " + BigBubble.round(after) + " (30% less)");
                    ctx.check(s.a.stood != null && s.a.state == HadalKnell.State.CARRIED, "the anchor stands beside the friend meanwhile");
                });
            });
            Vector to = new Vector();                                           // thrown on: seven blocks from where they have pushed the friend
            ctx.later(260, () -> {
                ctx.check(chop.cooling(f), "the Chop has landed");
                f.getInventory().setItemInMainHand(null);
                ctx.check(team.throwsOn(f), "without the leek the click throws the anchor on");
                s.a.carrier = null;                                             // thrown on, to the far corner
                s.a.state = HadalKnell.State.LYING;
                Location fl = f.getLocation();
                to.copy(new Vector(fl.getX() + (fl.getX() > ctx.at.getX() + 3 ? -7 : 7), ctx.at.getY() + 0.3, fl.getZ() * 0.5 + ctx.at.getZ() * 0.5));
                s.a.pos = to.clone();
            });
            double[] hits = {0};
            java.util.function.DoubleSupplier off = () -> mobs.stream().filter(m -> m.isValid() && !(m instanceof org.bukkit.entity.Enderman)
                            && Math.abs(m.getLocation().getY() - ctx.at.getY()) < 20)   // the Chop can throw one off the test platform
                    .mapToDouble(m -> m.getLocation().toVector().distance(to)).max().orElse(99);
            ctx.later(263, () -> hits[0] = shield.brawl(kyle)[0]);
            ctx.later(318, () -> {
                ctx.check(shield.brawl(kyle)[0] == hits[0], "thrown on: not one more hit on the friend");
                ctx.check(off.getAsDouble() < 4.5, "they ran to the anchor again (the last one " + BigBubble.round(off.getAsDouble()) + " blocks off)" + mobs.stream().map(m -> " " + m.getType() + " " + m.getLocation().toVector().subtract(to).toBlockVector()).toList());
                hadal.home(s.a, s.p, null);
            });
            ctx.later(334, () -> {
                ctx.check(off.getAsDouble() < 4.5, "back in his hand: they stay at its last spot (" + BigBubble.round(off.getAsDouble()) + ")");
                ctx.check(targets[0] == 0 && arrows[0] == 0 && fuse[0] == 0, "never a target, an arrow or a fuse (" + targets[0] + " " + arrows[0] + " " + fuse[0] + ")");
                f.teleport(home);
            });
            ctx.later(360, () -> {
                boolean free = mobs.stream().noneMatch(m -> shield.taunt.called(m.getUniqueId())
                        || m.getAttribute(org.bukkit.attribute.Attribute.MOVEMENT_SPEED).getModifiers().stream().anyMatch(x -> x.getKey().getKey().equals("hadal_called")));
                ctx.check(free, "the bell is over: they are as before");
                var fresh = (org.bukkit.entity.Creeper) ctx.mob(EntityType.CREEPER, 0, 0, 5);
                fresh.setIgnited(true);
                ctx.check(fresh.isIgnited(), "... and a creeper is a creeper again");
                fresh.remove();
                creeper.remove();
            });
            ctx.later(400, () -> {
                mobs.forEach(org.bukkit.entity.Entity::remove);
                f.getInventory().setItemInMainHand(held);
                f.setGameMode(mode);
                most.setBaseValue(20);
                f.setHealth(20);
                f.setInvulnerable(true);
            });
        });
    }

    /**
     * KyutiCorgi's wind and Kyle's bell on the same mobs (2027-01-01): while the wind has them they do nothing, so they do not hit
     * the friend with the anchor either; set down, they go on. What is locked on the chain is hurt by the wind, but stays there.
     */
    static void windAndBell(NarashiTest.Ctx ctx, HadalKnell hadal, HadalShield shield, KyutiWhirl whirl, KyutiEye eye, WindCarry wind) {
        Player f = org.bukkit.Bukkit.getPlayerExact("HelTest1");
        if (f == null) {
            ctx.fail("needs the test players: /heltest spawn 1 (dev only)");
            return;
        }
        play(ctx, hadal, 330, s -> {
            for (int x = -9; x <= 16; x++) for (int z = -9; z <= 9; z++) s.block(x, -1, z);
            for (int x = -9; x <= 16; x++) for (int z : new int[]{-9, 9}) for (int y = 0; y < 3; y++) s.block(x, y, z);
            for (int z = -9; z <= 9; z++) for (int x : new int[]{-9, 16}) for (int y = 0; y < 3; y++) s.block(x, y, z);
            Location home = f.getLocation(), spot = ctx.at.clone().add(4, 0, 0);
            var most = f.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
            var mode = f.getGameMode();
            f.teleport(spot);
            f.setGameMode(org.bukkit.GameMode.SURVIVAL);
            f.setInvulnerable(false);
            most.setBaseValue(400);
            f.setHealth(400);
            List<org.bukkit.entity.Mob> mobs = new ArrayList<>();
            EntityType[] kinds = {EntityType.HUSK, EntityType.HUSK, EntityType.SKELETON, EntityType.CREEPER, EntityType.SPIDER};
            for (int i = 0; i < kinds.length; i++) {
                var m = (org.bukkit.entity.Mob) ctx.at.getWorld().spawnEntity(ctx.at.clone().add(8, 0, -4 + 2 * i), kinds[i]);
                m.setPersistent(false);
                m.setRemoveWhenFarAway(false);
                if (kinds[i] == EntityType.SKELETON) m.getEquipment().setHelmet(new org.bukkit.inventory.ItemStack(Material.IRON_HELMET));
                m.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).setBaseValue(200);
                m.setHealth(200);
                mobs.add(m);
            }
            UUID kyle = s.a.owner, kyuti = UUID.randomUUID();
            int[] fuse = {0}, carried = {0}, most_ = {0};
            for (int t = 22; t < 300; t++) ctx.later(t, () -> fuse[0] = Math.max(fuse[0], ((org.bukkit.entity.Creeper) mobs.get(3)).getFuseTicks()));
            ctx.later(20, () -> {
                s.a.pos = spot.toVector().add(new Vector(0, 0.3, 0));
                s.a.carrier = f.getUniqueId();
                s.a.state = HadalKnell.State.CARRIED;
                shield.ring(s.p, spot, System.currentTimeMillis());
            });
            double[] hits = new double[4];
            ctx.later(90, () -> {
                hits[0] = shield.brawl(kyle)[0];
                ctx.check(hits[0] >= 2, "before the wind they hit the friend (" + (int) hits[0] + ")");
                most_[0] = whirl.whirlAt(null, f.getLocation());
                StringBuilder out = new StringBuilder();
                for (var m : mobs) {
                    Vector d = m.getLocation().toVector().subtract(f.getLocation().toVector());
                    if (!wind.carries(m)) out.append(String.format(" %s %.1f %.1f %.1f%s", m.getType(), d.getX(), d.getY(), d.getZ(), m.isValid() ? "" : " gone"));
                }
                ctx.check(out.isEmpty(), "the Whirl has all five (" + most_[0] + " in all)" + out);   // now and then something else wanders in
            });
            for (int t = 92; t < 148; t++) ctx.later(t, () -> carried[0] = Math.max(carried[0], (int) mobs.stream().filter(wind::carries).count()));
            ctx.later(148, () -> ctx.check(shield.brawl(kyle)[0] == hits[0], "not one hit on the friend while the wind has them ("
                    + (int) (shield.brawl(kyle)[0] - hits[0]) + ")"));
            ctx.later(200, () -> {
                hits[1] = shield.brawl(kyle)[0];
                ctx.check(hits[1] > hits[0] && mobs.stream().allMatch(org.bukkit.entity.Mob::isAware), "set down, they go on hitting (" + (int) (hits[1] - hits[0]) + ")");
                eye.start(kyuti, f.getLocation().add(5.6, 0, 0));           // her Eye, its wall goes right through the crowd
            });
            ctx.later(230, () -> {
                var in = mobs.stream().filter(wind::carries).toList();
                ctx.check(!in.isEmpty(), "the Eye's wall has some of them (" + in.size() + ")");
                eye.storm(kyuti).remove();
                ctx.check(in.stream().allMatch(m -> m.isAware() && m.hasGravity()), "let go in the middle: each is itself again");
            });
            ctx.later(232, eye::clear);
            ctx.later(300, () -> {
                ctx.check(shield.brawl(kyle)[0] > hits[1], "and they hit again after it (" + (int) (shield.brawl(kyle)[0] - hits[1]) + ")");
                ctx.check(fuse[0] == 0, "the creeper never swelled, in the wind or out of it (" + fuse[0] + ")");
                hadal.home(s.a, s.p, null);
                mobs.forEach(org.bukkit.entity.Entity::remove);
                f.teleport(home);
                f.setGameMode(mode);
                most.setBaseValue(20);
                f.setHealth(20);
                f.setInvulnerable(true);
            });
        });
        NarashiTest.Ctx next = ctx.moved(0, 20, 0);
        play(next, hadal, 200, s -> {
            s.wall();
            LivingEntity a = next.mobAi(EntityType.HUSK, 5.5, 0, 0.3), b = next.mobAi(EntityType.HUSK, 6.5, 0, -0.3);
            s.launch(1.3, 0.5);
            Location[] at = new Location[2];
            double[] hp = new double[1], off = {0};
            next.later(20, () -> {
                int locked = hadal.lockAll(s.a, System.currentTimeMillis(), 5000);
                StringBuilder who = new StringBuilder();
                for (LivingEntity m : List.of(a, b)) {
                    Vector d = m.getLocation().subtract(next.at).toVector();
                    if (!hadal.pinned((org.bukkit.entity.Mob) m)) who.append(String.format(" not: %.1f %.1f %.1f%s", d.getX(), d.getY(), d.getZ(), m.isValid() ? "" : " gone"));
                }
                if (locked != 2) for (var e : next.at.getNearbyEntities(12, 6, 12)) if (e instanceof LivingEntity && e != a && e != b) {
                    Vector d = e.getLocation().subtract(next.at).toVector();
                    who.append(String.format(" also here: %s %.1f %.1f %.1f, %d ticks old", e.getType(), d.getX(), d.getY(), d.getZ(), e.getTicksLived()));
                }
                next.check(hadal.pinned((org.bukkit.entity.Mob) a) && hadal.pinned((org.bukkit.entity.Mob) b), "both husks locked on the chain (" + locked + " in all, anchor " + s.a.state + ")" + who);
                at[0] = a.getLocation();
                at[1] = b.getLocation();
                hp[0] = a.getHealth();
                int reached = whirl.whirlAt(null, next.at.clone().add(6, 0, 1));
                next.check(reached >= 2, "the Whirl reaches both (" + reached + " in all)");
            });
            for (int t = 21; t < 80; t++) next.later(t, () -> off[0] = Math.max(off[0], Math.max(a.getLocation().distance(at[0]), b.getLocation().distance(at[1]))));
            next.later(80, () -> {
                next.check(off[0] < 0.35 && !wind.carries(a), "the chain is stronger: they stay (" + BigBubble.round(off[0]) + " blocks off at most)");
                next.check(hp[0] - a.getHealth() > 2 && hp[0] - b.getHealth() > 2, "but the wind hurts them (" + BigBubble.round(hp[0] - a.getHealth()) + ", " + BigBubble.round(hp[0] - b.getHealth()) + ")");
                LivingEntity free = next.mobAi(EntityType.HUSK, 3, 0, 2.5);
                UUID her = UUID.randomUUID();
                eye.start(her, next.at.clone().add(6, 0, 3));
                off[0] = 0;
                next.later(1, () -> eye.burst(her));
                for (int t = 2; t < 14; t++) next.later(t, () -> off[0] = Math.max(off[0], Math.max(a.getLocation().distance(at[0]), b.getLocation().distance(at[1]))));
                Location was = free.getLocation();
                next.later(14, () -> next.check(off[0] < 0.35 && free.getLocation().distance(was) > 1, "the Eye's last throw leaves them too ("
                        + BigBubble.round(off[0]) + "), a free one flies (" + BigBubble.round(free.getLocation().distance(was)) + ")"));
            });
        });
    }

    /** Note 4: standing on an anchor stuck in a wall; note 2: a far throw leaves him where he is. */
    static void perch(NarashiTest.Ctx ctx, HadalKnell hadal) {
        play(ctx, hadal, 160, s -> {
            s.wall();
            s.a.pos = ctx.at.toVector().add(new Vector(7.35, 2.5, 0));
            s.a.face = new Vector(1, 0, 0);
            s.a.state = HadalKnell.State.STUCK;
            ctx.check(hadal.perch.stand(s.a, s.p), "room to stand on it");
            double y = s.p.getLocation().getY();
            ctx.later(30, () -> ctx.check(Math.abs(s.p.getLocation().getY() - y) < 0.1 && y > ctx.at.getY() + 2,
                    "he stays standing on the anchor (" + BigBubble.round(y - ctx.at.getY()) + " -> " + BigBubble.round(s.p.getLocation().getY() - ctx.at.getY()) + ")"));
            ctx.later(32, () -> {
                s.a.state = HadalKnell.State.LYING;
                ctx.later(3, () -> ctx.check(!hadal.perch.on(s.a.owner), "step gone with the anchor"));
            });
        });
    }

    static void far(NarashiTest.Ctx ctx, HadalKnell hadal) {
        play(ctx, hadal, 120, s -> {
            Location from = s.p.getLocation();
            s.a.pos = s.p.getLocation().add(0, 1.6, 0).toVector();
            s.a.vel = new Vector(0, 1.5, -1.5);   // the far stage (2.1), aimed 45 degrees up
            s.a.charge = 1;
            s.a.state = HadalKnell.State.FLYING;
            ctx.later(26, () -> ctx.check(s.dist() > 28 && s.p.getLocation().distance(from) < 0.3,
                    "far throw: " + Math.round(s.dist()) + " blocks out, he didn't move"));
        });
    }

    /** Note 12: after the circle it keeps spinning, sinks, scrapes and lies on the ground. */
    static void swing(NarashiTest.Ctx ctx, HadalKnell hadal, HadalMelee melee) {
        play(ctx, hadal, 200, s -> {
            s.a.pos = ctx.at.toVector().add(new Vector(4, 0.3, 0));
            s.a.state = HadalKnell.State.STUCK;
            melee.startSwing(s.p);
            double[] end = {0};
            ctx.later(27, () -> {
                end[0] = s.a.pos.getY();
                Vector was = s.a.pos.clone();
                ctx.later(4, () -> ctx.check(s.a.pos.distance(was) > 1, "still moving after the circle"));
            });
            ctx.later(150, () -> ctx.check(!s.a.swinging && s.a.state == HadalKnell.State.LYING && end[0] > ctx.at.getY() + 0.9
                            && !s.a.pos.toLocation(ctx.at.getWorld()).subtract(0, 0.4, 0).getBlock().isPassable(),
                    "sank from " + BigBubble.round(end[0] - ctx.at.getY()) + " to " + BigBubble.round(s.a.pos.getY() - ctx.at.getY())
                            + " above the ground and lies there (" + s.a.state + ")"));
        });
    }

    // ------------------------------------------------------------------ 2026-12-24: body clips, landing beside the anchor

    /** The bash's body clip: starts with the click, the hit 9 ticks later, off after 30, and everything that cuts it. */
    static void clip(NarashiTest.Ctx ctx, HadalKnell hadal, HadalMelee melee, HadalClip clips, WeaponItems items,
                     com.houseofel.weapons.engine.WeaponDefinition knell) {
        play(ctx, hadal, 280, s -> {
            var anchor = items.create(knell, knell.form(HadalKnell.FORM_HAND).orElseThrow());
            s.p.getInventory().setItemInMainHand(anchor);
            List<String> heard = new ArrayList<>();
            int zero = org.bukkit.Bukkit.getCurrentTick();   // this tick = 0, later(t) runs in tick t
            java.util.function.IntSupplier now = () -> org.bukkit.Bukkit.getCurrentTick() - zero;
            var before = clips.heard;
            clips.heard = (p, c) -> {
                if (p.equals(s.p)) heard.add(now.getAsInt() + " " + c);
                else before.accept(p, c);
            };
            var thump = hadal.thump;
            int[] hit = {-1};
            hadal.thump = (at, k) -> {
                if (hit[0] < 0 && at.getWorld() == s.p.getWorld() && at.distanceSquared(s.p.getLocation()) < 16) hit[0] = now.getAsInt();
                thump.accept(at, k);
            };
            for (int t = 1; t < 275; t++) {
                ctx.later(t, () -> clips.spot(s.p));         // the stand-in is not in Bukkit's player list
            }
            for (int t = 3; t < 30; t += 3) ctx.later(t, () -> melee.bash(s.p));   // clicking like mad: one bash
            ctx.later(36, () -> ctx.check(heard.equals(List.of("3 hadal_heavy_bash", "33 off")) && hit[0] == 12,
                    "one clip from the click to 30 ticks later whatever he clicks, hit 9 ticks in (" + heard + ", hit " + hit[0] + ")"));
            for (int t = 38; t < 44; t++) ctx.later(t, () -> s.p.setVelocity(new Vector(0.25, 0, 0)));
            ctx.later(43, () -> {
                heard.clear();
                clips.play(s.p, "heavy_bash");
            });
            ctx.later(72, () -> clips.play(s.p, "heavy_bash"));   // one tick before the first one's "off"
            ctx.later(104, () -> ctx.check(heard.equals(List.of("43 hadal_heavy_bash_walk", "72 hadal_heavy_bash", "102 off")),
                    "walking = the clip without legs; an old off never cuts a newer clip (" + heard + ")"));
            cut(ctx, clips, s, heard, 110, "starting a throw", () -> CombatListener.ROUTES.get(HadalKnell.DEFINITION.id()).accept(s.p, "use"));
            cut(ctx, clips, s, heard, 120, "another hotbar slot", () -> new org.bukkit.event.player.PlayerItemHeldEvent(s.p, 0, 1).callEvent());
            cut(ctx, clips, s, heard, 130, "a teleport", () -> s.p.teleport(s.p.getLocation().add(0, 0.1, 0)));
            cut(ctx, clips, s, heard, 140, "F", () -> clips.onF(new org.bukkit.event.player.PlayerSwapHandItemsEvent(s.p, anchor, anchor)));
            cut(ctx, clips, s, heard, 150, "the anchor leaving his hand", () -> s.p.getInventory().setItemInMainHand(null));
            ctx.later(160, () -> {
                s.p.getInventory().setItemInMainHand(anchor);
                heard.clear();
            });
            ctx.later(200, () -> {
                ctx.check(heard.isEmpty() && !clips.on(s.p), "nothing is sent after that " + heard);
                clips.heard = before;
                hadal.thump = thump;
            });
        });
    }

    /** All of his moves: which clip follows which, and when, for every skill (what they look like: tools/weapons/hadal_clips). */
    static void moves(NarashiTest.Ctx ctx, HadalKnell hadal, HadalMelee melee, HadalShield shield, KrakensMaw maw, HadalClip clips,
                      WeaponItems items, com.houseofel.weapons.engine.WeaponDefinition knell) {
        var item = items.create(knell, knell.form(HadalKnell.FORM_HAND).orElseThrow());
        java.util.Map<Player, List<String>> all = new java.util.HashMap<>();
        var before = clips.heard;
        int zero = org.bukkit.Bukkit.getCurrentTick();
        clips.heard = (p, c) -> {
            List<String> l = all.get(p);
            if (l != null) l.add(org.bukkit.Bukkit.getCurrentTick() - zero + " " + c.replace("hadal_", ""));
            else before.accept(p, c);
        };
        ctx.later(430, () -> clips.heard = before);
        scene(ctx, hadal, clips, item, all, 0, 200, "a light throw, an empty pull, the catch", s -> {
            ctx.later(2, () -> hadal.throwAnchor(s.p, s.a, 100));
            ctx.later(30, () -> {
                s.a.pos = s.p.getLocation().toVector().add(new Vector(0, 0.3, 8));
                s.a.state = HadalKnell.State.STUCK;
                s.a.testPull = true;
            });
        }, "2 throw_light", "20 off", "30 strain_short", "76 tear_loose", "~82 catch", "~108 off");
        scene(ctx, hadal, clips, item, all, 1, 60, "a medium throw", s -> ctx.later(2, () -> hadal.throwAnchor(s.p, s.a, 1000)), "2 throw_medium", "25 off");
        scene(ctx, hadal, clips, item, all, 2, 60, "a far throw", s -> ctx.later(2, () -> hadal.throwAnchor(s.p, s.a, 2000)), "2 throw_far", "40 off");
        scene(ctx, hadal, clips, item, all, 3, 200, "a pull with a mob on the chain", s -> {
            ctx.mob(EntityType.HUSK, 48, 0, 4);
            s.a.pos = s.p.getLocation().toVector().add(new Vector(0, 0.6, 8));
            s.a.state = HadalKnell.State.STUCK;
            ctx.later(10, () -> s.a.testPull = true);
        }, "10 strain", "110 tear_loose", "~116 catch", "~142 off");
        scene(ctx, hadal, clips, item, all, 4, 200, "one Wrecking Swing", s -> {
            s.a.pos = s.p.getLocation().toVector().add(new Vector(4, 0.3, 0));
            s.a.state = HadalKnell.State.STUCK;
            ctx.later(2, () -> melee.startSwing(s.p));
        }, "2 swing", "~28 swing_coast", "~91 off");
        scene(ctx, hadal, clips, item, all, 5, 160, "hauled to the anchor, standing on it", s -> {
            for (int y = 0; y < 4; y++) for (int x = -2; x <= 2; x++) s.block(x, y, 10);
            s.a.pos = s.p.getLocation().toVector().add(new Vector(0, 2.5, 9.35));
            s.a.face = new Vector(0, 0, 1);
            s.a.state = HadalKnell.State.STUCK;
            ctx.later(10, () -> s.a.testPull = s.a.testSneak = true);
        }, "10 haul_start", "?haul_fly", "?off", "* perch_land", "* perch_idle");
        scene(ctx, hadal, clips, item, all, 6, 420, "the bell from his hand", s -> ctx.later(20,
                () -> new org.bukkit.event.player.PlayerSwapHandItemsEvent(s.p, item, item).callEvent()),
                "20 bell_plant", "60 bell_vigil", "~340 bell_end", "~400 off");
        scene(ctx, hadal, clips, item, all, 7, 120, "the bell from afar", s -> {
            s.a.pos = s.p.getLocation().toVector().add(new Vector(0, 0.3, 8));
            s.a.state = HadalKnell.State.STUCK;
            ctx.later(20, () -> new org.bukkit.event.player.PlayerSwapHandItemsEvent(s.p, item, item).callEvent());
        }, "20 bell_call", "66 off");
        scene(ctx, hadal, clips, item, all, 8, 300, "Kraken's Maw", s -> ctx.later(20, () -> {
            for (int i = 0; i < 12; i++) maw.feed(s.p.getUniqueId(), 10);
            maw.trigger(s.p);
        }), "20 maw_open", "39 maw_haul", "~150 maw_slam", "~232 maw_rise", "~254 off");
    }

    /** {@code want}: "tick clip"; ~ = give or take 3 ticks, * = whenever, ? = may be missing. */
    private static void scene(NarashiTest.Ctx ctx, HadalKnell hadal, HadalClip clips, org.bukkit.inventory.ItemStack item,
                              java.util.Map<Player, List<String>> all, int place, int life, String what, Part part, String... want) {
        NarashiTest.Ctx here = ctx.moved(16 * place, 0, 0);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            here.at.getWorld().addPluginChunkTicket((here.at.getBlockX() >> 4) + x, (here.at.getBlockZ() >> 4) + z, org.bukkit.Bukkit.getPluginManager().getPlugin("HEL-Weapons"));
        }
        play(here, hadal, life, s -> {
            s.p.getInventory().setItemInMainHand(item.clone());
            Location l = s.p.getLocation();
            l.setYaw(0);
            l.setPitch(-5);
            s.p.teleport(l);
            List<String> heard = new ArrayList<>();
            all.put(s.p, heard);
            for (int t = 1; t < life - 2; t++) here.later(t, () -> clips.spot(s.p));
            part.run(s);
            here.later(life - 2, () -> {
                all.remove(s.p);
                int i = 0;
                boolean ok = true;
                for (String w : want) {
                    boolean maybe = w.startsWith("?");
                    String[] a = i < heard.size() ? heard.get(i).split(" ") : new String[]{"0", "nothing"}, b = maybe ? new String[]{"*", w.substring(1)} : w.split(" ");
                    boolean same = a[1].equals(b[1]) && (b[0].equals("*") || Math.abs(Integer.parseInt(a[0]) - Integer.parseInt(b[0].replace("~", ""))) <= (b[0].startsWith("~") ? 3 : 1));
                    if (same) i++;
                    else ok &= maybe;
                }
                here.check(ok && i == heard.size(), what + ": " + String.join(", ", heard) + (ok && i == heard.size() ? "" : " - wanted " + String.join(", ", want)));
            });
        });
    }

    private static void cut(NarashiTest.Ctx ctx, HadalClip clips, Stage s, List<String> heard, int at, String why, Runnable what) {
        ctx.later(at, () -> {
            heard.clear();
            clips.play(s.p, "heavy_bash");
            if (heard.size() != 1) ctx.fail(why + ": the clip did not start " + heard);
        });
        ctx.later(at + 5, what);
        ctx.later(at + 7, () -> ctx.check(heard.size() == 2 && heard.get(1).endsWith(" off"), why + " ends it at once (" + heard + ")"));
    }

    /** Coming down on an anchor 14 blocks ahead: left of it, right when the left is blocked or burns, as before when both are. */
    static void beside(NarashiTest.Ctx ctx, HadalKnell hadal) {
        String[] cases = {"free", "wall on the left", "lava on the left", "both sides blocked", "ditch on the left"};
        double[] want = {1, -1, -1, 0, -1};
        for (int c = 0; c < cases.length; c++) {
            int k = c;
            NarashiTest.Ctx here = ctx.moved(0, 16 + 14 * c, 0);   // one above the other: the parts beside it need their room
            play(here, hadal, 130, s -> {
                for (int x = -4; x <= 4; x++) for (int z = 0; z <= 20; z++) if (k != 4 || x < 1 || z < 8) s.block(x, -1, z);
                if (k == 1 || k == 3) for (int y = 0; y < 5; y++) for (int z = 11; z <= 17; z++) s.block(1, y, z);
                if (k == 3) for (int y = 0; y < 5; y++) for (int z = 11; z <= 17; z++) s.block(-2, y, z);
                if (k == 2) {
                    for (int z = 12; z <= 16; z++) {
                        for (int x = 1; x <= 2; x++) {
                            Block b = here.at.clone().add(x, -1, z).getBlock();
                            b.setType(Material.LAVA, false);
                            if (!s.blocks.contains(b)) s.blocks.add(b);
                        }
                    }
                }
                ride(here, hadal, s, 9);
                s.a.pos = here.at.clone().add(0, 0.2, 14).toVector();
                s.a.state = HadalKnell.State.STUCK;
                s.a.towDir = new Vector(0, -0.5, 1).normalize();
                double[] worst = {0};
                boolean[] burnt = {false};
                watch(here, s, 3, 100, worst, burnt);
                here.later(105, () -> {
                    Vector off = s.p.getLocation().toVector().subtract(s.a.pos);
                    boolean ok = !burnt[0] && (want[k] == 0 ? Math.abs(off.getX()) < 1 : Math.abs(off.getX() - want[k] * 1.5) < 0.5 && Math.abs(off.getZ()) < 0.7);
                    here.check(ok, cases[k] + ": " + said(off) + (burnt[0] ? ", touched something solid or burning" : ""));
                });
            });
        }
    }

    /** The great throw itself, before and after, side by side: how far from the anchor he ends (run by name; big). */
    static void land(NarashiTest.Ctx ctx, HadalKnell hadal) {
        record Throw(String name, double up, String ground) {
        }
        Throw[] all = {new Throw("0 degrees", 0, "flat"), new Throw("10 degrees", 10, "flat"), new Throw("20 degrees", 20, "flat"),
                new Throw("45 degrees", 45, "flat"), new Throw("60 degrees", 60, "flat"), new Throw("20 degrees, uphill", 20, "hill"),
                new Throw("20 degrees, high wall", 20, "wall"), new Throw("20 degrees, water", 20, "water")};
        var plugin = org.bukkit.Bukkit.getPluginManager().getPlugin("HEL-Weapons");
        for (int i = 0; i < all.length * 2; i++) {
            Throw th = all[i / 2];
            boolean before = i % 2 == 0;
            NarashiTest.Ctx here = ctx.moved(16 * i, 0, 0);
            for (int c = -1; c < 13; c++) for (int x = -1; x <= 1; x++) here.at.getWorld().addPluginChunkTicket((here.at.getBlockX() >> 4) + x, (here.at.getBlockZ() >> 4) + c, plugin);
            play(here, hadal, 420, s -> {
                for (int z = -4; z < 190; z++) {
                    int high = th.ground.equals("hill") && z > 25 ? Math.min(30, (z - 25) / 3) : 0;
                    boolean pool = th.ground.equals("water") && z > 30;
                    for (int x = -6; x <= 6; x++) {
                        for (int y = Math.max(0, high - 2); y <= high; y++) s.block(x, pool ? -4 : y - 1, z);
                        if (pool) {
                            for (int y = -3; y < 0; y++) {
                                Block b = here.at.clone().add(x, y, z).getBlock();
                                if (!b.getType().isAir()) continue;
                                b.setType(Math.abs(x) == 6 || z == 31 || z == 189 ? Material.STONE : Material.WATER, false);
                                s.blocks.add(b);
                            }
                        }
                        if (th.ground.equals("wall") && z == 60) for (int y = 0; y < 45; y++) s.block(x, y, z);
                    }
                }
                if (before) HadalLanding.BEFORE.add(s.p.getUniqueId());
                double r = Math.toRadians(th.up);
                s.a.pos = s.p.getLocation().add(0, 1.3, 1.2).toVector();
                hadal.startTow(s.a, s.p, s.a.pos.clone().add(new Vector(0, Math.sin(r) * 100, Math.cos(r) * 100)));
                double[] worst = {0}, end = {0, 0};
                boolean[] burnt = {false}, beside = {false, false};
                watch(here, s, 1, 400, worst, burnt);
                for (int t = 1; t < 400; t++) {
                    int k = t;
                    here.later(t, () -> {
                        end[1] = Math.max(end[1], s.p.getLocation().getY() - here.at.getY());
                        if (s.a.landing != null) {
                            beside[0] = true;
                            beside[1] = s.a.landing.left;
                        }
                        if (s.a.tow) end[0] = k;
                    });
                }
                here.later(405, () -> {
                    Vector off = s.p.getLocation().toVector().subtract(s.a.pos);
                    here.check(!s.a.tow && s.a.state != HadalKnell.State.HAND && !burnt[0], (before ? "before, " : "NOW,    ") + th.name + ": " + said(off)
                            + "; rose " + BigBubble.round(end[1]) + ", tow over after " + (int) end[0] + " ticks, anchor " + s.a.state + " " + Math.round(s.a.pos.getZ() - here.at.getZ())
                            + " blocks away, hardest jolt near the end " + BigBubble.round(worst[0]) + (beside[0] ? ", led to the " + (beside[1] ? "left" : "right") : "")
                            + (burnt[0] ? ", WENT INTO A BLOCK" : ""));
                    HadalLanding.BEFORE.remove(s.p.getUniqueId());
                });
            });
        }
    }

    /** Mid-ride, {@code up} blocks above the ground, the anchor's pull on him. */
    private static void ride(NarashiTest.Ctx ctx, HadalKnell hadal, Stage s, double up) {
        s.p.teleport(ctx.at.clone().add(0, up, 0));
        s.a.tow = s.a.towPull = true;
        s.a.towBest = Double.MAX_VALUE;
        s.a.towFlown = 50;
        s.a.towAir = 0;
    }

    private static String said(Vector off) {
        return "ends " + BigBubble.round(Math.hypot(off.getX(), off.getZ())) + " from the anchor's middle (" + BigBubble.round(off.getX()) + " left, "
                + BigBubble.round(off.getZ()) + " past it, " + BigBubble.round(off.getY()) + " above)";
    }

    /** worst = the biggest change of speed in one tick while the anchor lies still and he is within 9 blocks of it. */
    private static void watch(NarashiTest.Ctx ctx, Stage s, int from, int to, double[] worst, boolean[] burnt) {
        Vector[] was = new Vector[2];
        for (int t = from; t < to; t++) {
            ctx.later(t, () -> {
                Vector at = s.p.getLocation().toVector();
                if (s.a.tow && s.a.state != HadalKnell.State.FLYING && was[0] != null && at.distance(s.a.pos) < 9) {
                    worst[0] = Math.max(worst[0], at.clone().subtract(was[1]).subtract(was[1].clone().subtract(was[0])).length());
                }
                was[0] = was[1];
                was[1] = at;
                for (double y : new double[]{0.3, 1.1, 1.7}) {
                    Material m = s.p.getLocation().add(0, y, 0).getBlock().getType();
                    burnt[0] |= m.isOccluding() || m == Material.LAVA || m == Material.FIRE;
                }
            });
        }
    }
}
