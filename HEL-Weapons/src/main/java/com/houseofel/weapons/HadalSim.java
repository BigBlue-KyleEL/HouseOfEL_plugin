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
}
