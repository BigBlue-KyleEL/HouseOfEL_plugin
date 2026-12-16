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

    /** Kyle's notes 7, 8, 10: through a group into the wall, hold: taut, snap, tears loose, comes back through them. */
    static void pull(NarashiTest.Ctx ctx, HadalKnell hadal) {
        play(ctx, hadal, 200, s -> {
            s.wall();
            LivingEntity a = ctx.mob(EntityType.HUSK, 3, 0, 0.3), b = ctx.mob(EntityType.HUSK, 5, 0, -0.3);
            for (LivingEntity m : List.of(a, b)) {
                m.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).setBaseValue(200);
                m.setHealth(200);
            }
            s.launch(1.3, 0.5);
            ctx.later(14, () -> {
                ctx.check(s.a.state == HadalKnell.State.STUCK, "medium throw went through two husks into the wall behind (" + s.a.state + ")");
                ctx.check(s.a.loops.size() == 2, "chain runs round both husks (" + s.a.loops.size() + ")");
                ctx.check(Math.abs(s.a.face.getX()) > 0.9, "stuck the way it flew in");
                double hp = a.getHealth();
                s.a.testPull = true;
                ctx.later(22, () -> ctx.check(a.getHealth() == hp && s.a.state == HadalKnell.State.STUCK, "pulling taut: nothing yet"));
                ctx.later(32, () -> ctx.check(a.getHealth() < hp && b.getHealth() < hp && s.a.snapped, "snap: both looped husks hurt"));
                ctx.later(45, () -> {
                    double hp2 = a.getHealth();
                    ctx.later(25, () -> {
                        ctx.check(s.a.state == HadalKnell.State.HAND, "tore loose and came back to his hand (" + s.a.state + ")");
                        ctx.check(a.getHealth() < hp2, "hit them again on the way back");
                    });
                });
            });
        });
    }

    /** Note 9: step aside while it comes at full speed. */
    static void sling(NarashiTest.Ctx ctx, HadalKnell hadal) {
        play(ctx, hadal, 160, s -> {
            s.wall();
            s.a.pos = ctx.at.toVector().add(new Vector(7, 1, 0));
            s.a.face = new Vector(1, 0, 0);
            s.a.state = HadalKnell.State.STUCK;
            s.a.testPull = true;
            boolean[] stepped = {false}, slung = {false};
            for (int t = 45; t < 75; t++) {
                ctx.later(t, () -> {
                    if (s.a.ripped && s.dist() < 6 && !stepped[0]) {
                        stepped[0] = true;
                        s.p.teleport(s.p.getLocation().add(0, 0, 2.5));
                    }
                    slung[0] |= s.a.slung;
                });
            }
            ctx.later(80, () -> ctx.check(stepped[0] && slung[0], "stepped aside: it shot past him (stepped " + stepped[0] + ", slung " + slung[0] + ", " + s.a.state + ")"));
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
