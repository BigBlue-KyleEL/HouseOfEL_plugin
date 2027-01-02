package com.houseofel.weapons;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** /hel weapon leek-show: plays the look of ducky's V2 skills on someone who holds the leek; nothing is hit, no cooldown starts. */
public final class LeekShow {
    /** The form it is played in, how long it takes, what it does. */
    private record Part(String form, int ticks, Consumer<Player> play) {
    }

    private final Plugin plugin;
    private final WeaponItems items;
    private final DuckyLeek leek;
    private final Map<String, Part> parts = new LinkedHashMap<>();

    LeekShow(Plugin plugin, WeaponItems items, DuckyLeek leek) {
        this.plugin = plugin;
        this.items = items;
        this.leek = leek;
        add("to-aura", DuckyLeek.LEEK, 100, p -> change(p, true));
        add("to-leek", DuckyLeek.AURA, 80, p -> change(p, false));
    }

    void add(String name, String form, int ticks, Consumer<Player> play) {
        parts.put(name, new Part(form, ticks, play));
    }

    /** The shots of skill 3, fired for him: they really fly (and hit what stands there). */
    void notes(NoteBullets notes) {
        add("tap", DuckyLeek.LEEK, 60, p -> every(p, 0, 12, 4, () -> notes.fire(p, false)));
        add("solo", DuckyLeek.LEEK, 140, p -> every(p, 0, 3, 32, () -> notes.fire(p, true)));
        add("jet", DuckyLeek.LEEK, 120, p -> {
            turn(p, 80);
            every(p, 1, 3, 9, () -> notes.fire(p, true));
            later(100, p, () -> turn(p, 0));
        });
    }

    /** Sixteen hops of skill 4 straight ahead, as fast as he would be, and the stop. Moves him about 90 blocks and back. */
    void sonic(SonicLook look, SonicSpeed.Settings s) {
        add("sonic", DuckyLeek.AURA, 260, p -> {
            look.show(p, 16 * 12 + 60);
            Location from = p.getLocation();
            org.bukkit.util.Vector dir = from.getDirection().setY(0).normalize();
            Location at = from.clone();
            for (int t = 0; t <= 16 * 12 + 30; t++) {
                int n = t / 12, k = t % 12, i = t;
                later(t + 1, p, () -> {
                    double was = bonus(s, n - 1), now = bonus(s, n);
                    if (i <= 16 * 12) {
                        if (i > 0) at.add(dir.clone().multiply(.285 * (1 + (k == 0 ? was : now))));
                        Location l = at.clone();
                        l.setY(from.getY() + JUMP[k]);
                        p.teleport(l);
                        if (k == 0 && n > 0) look.land(p, was, now, s.cap(), radius(s, now));
                        if (k == 0 && n < 16) look.hop(p, n);
                    } else p.teleport(at.add(dir.clone().multiply(.62 * Math.pow(.55, i - 192))));
                    look.tick(p, now / s.cap());
                });
            }
            later(16 * 12 + 60, p, () -> {
                look.end(p);
                p.teleport(from);
            });
        });
    }

    /** Skill 5: held to the end with three hits, let go early, cut off in the stance. Nothing lands, no cooldown. */
    void chop(ChopLook look, boolean fixed) {
        add("chop", DuckyLeek.AURA, 150, p -> chop(p, look, fixed, 78, 14, 30, 46));
        add("chop-early", DuckyLeek.AURA, 100, p -> chop(p, look, fixed, 25));
        add("chop-cut", DuckyLeek.AURA, 80, p -> {
            ChopLook.Show s = look.start(p, fixed);
            for (int t = 1; t < 50; t++) {
                int i = t;
                later(t, p, () -> s.stance(i / 78.0));
            }
            Bukkit.getScheduler().runTaskLater(plugin, () -> s.end(true), 50);
        });
    }

    /** Skills 6 and 7: put back (he stays where he is, his echo runs beside him), the pearl for real, the Encore with whoever is near. */
    void hidden(ReturnLook back, LeekPearl pearl, EncoreLook encore) {
        add("return", DuckyLeek.AURA, 100, back::show);
        add("pearl", DuckyLeek.LEEK, 140, p -> leek.leek(p).ifPresent(h -> pearl.launch(p, h.stack())));
        add("encore", DuckyLeek.LEEK, 130, p -> {
            encore.near(p, 37);
            later(8, p, () -> encore.near(p, 38));
            later(16, p, () -> {
                encore.stage(p);
                for (var e : p.getNearbyEntities(6, 6, 6)) if (e instanceof org.bukkit.entity.Mob m) encore.freeze(m, 60);
            });
        });
    }

    /** The Shift stance and the guard: he crouches for it, if he does as he is told (a real player's own Shift key wins). */
    void low(NoteBullets notes, LeekPearl pearl, LeekGuard guard) {
        add("stance", DuckyLeek.LEEK, 70, p -> crouch(p, 40));
        add("aura-stance", DuckyLeek.AURA, 70, p -> crouch(p, 40));
        add("back", DuckyLeek.LEEK, 80, p -> {
            crouch(p, 55);
            every(p, 15, 6, 4, () -> notes.behind(p));
        });
        add("slash", DuckyLeek.LEEK, 140, p -> {
            crouch(p, 45);
            later(15, p, () -> leek.leek(p).ifPresent(h -> pearl.launch(p, h.stack())));
        });
        add("guard", DuckyLeek.AURA, 70, p -> every(p, 0, 8, 5, () -> guard.click(p)));
        add("guard-low", DuckyLeek.AURA, 100, p -> {
            every(p, 0, 8, 8, () -> guard.click(p));
            later(25, p, () -> crouch(p, 30));
        });
    }

    private void crouch(Player p, int ticks) {
        p.setSneaking(true);
        later(ticks, p, () -> p.setSneaking(false));
    }

    private void chop(Player p, ChopLook look, boolean fixed, int held, int... hits) {
        ChopLook.Show s = look.start(p, fixed);
        for (int t = 1; t <= held; t++) {
            int i = t;
            later(t, p, () -> s.stance(i / 78.0));
        }
        for (int h : hits) later(h, p, s::hurt);
        later(held + 1, p, () -> s.swing(p.getLocation().getYaw()));
        for (int t = 1; t <= 42; t++) {
            int i = t;
            later(held + 1 + t, p, () -> s.swing(i, 1));
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> s.end(false), held + 45);
    }

    /** How high a jump is, tick by tick. */
    private static final double[] JUMP = {0, .42, .753, 1.001, 1.166, 1.249, 1.252, 1.177, 1.024, .797, .495, .121};

    private static double bonus(SonicSpeed.Settings s, int landings) {
        return com.houseofel.weapons.engine.DuckyRules.speedBonus(Math.max(0, landings), s.step(), s.cap());
    }

    private static double radius(SonicSpeed.Settings s, double bonus) {
        return com.houseofel.weapons.engine.DuckyRules.molotov(bonus, s.cap(), s.minRadius(), s.maxRadius(), s.minDamage(), s.maxDamage())[0];
    }

    private void every(Player p, int from, int step, int times, Runnable r) {
        for (int i = 0; i < times; i++) later(from + i * step + 1, p, r);
    }

    private static void turn(Player p, float pitch) {
        Location l = p.getLocation();
        l.setPitch(pitch);
        p.teleport(l);
    }

    private void change(Player p, boolean toAura) {
        leek.channelLook(p, toAura);
        later(com.houseofel.weapons.engine.LeekClip.SWAP, p, () -> {
            form(p, toAura ? DuckyLeek.AURA : DuckyLeek.LEEK);
            leek.switchLook(p, toAura);
        });
    }

    List<String> names() {
        List<String> n = new ArrayList<>(parts.keySet());
        n.add("all");
        return n;
    }

    /** @return what to tell whoever asked. */
    String play(Player p, String skill) {
        if (!skill.equals("all") && !parts.containsKey(skill)) return "Skills: " + String.join(", ", names());
        var held = leek.leek(p);
        if (held.isEmpty()) return p.getName() + " has to hold ducky's leek (/hel weapon give " + p.getName() + " " + HELWeapons.DUCKY_LEEK + ").";
        String was = held.get().form().id();
        int at = 1;
        for (Map.Entry<String, Part> e : parts.entrySet()) {
            if (!skill.equals("all") && !skill.equals(e.getKey())) continue;
            later(at, p, () -> {
                form(p, e.getValue().form());
                e.getValue().play().accept(p);
            });
            at += e.getValue().ticks();
        }
        later(at, p, () -> form(p, was));
        return "Playing " + skill + " on " + p.getName() + ", " + Math.round(at / 20.0) + " s.";
    }

    private void form(Player p, String id) {
        leek.leek(p).filter(h -> !h.isForm(id)).flatMap(h -> h.weapon().form(id)).ifPresent(f -> {
            var stack = p.getInventory().getItemInMainHand();
            items.setForm(stack, f);
            p.getInventory().setItemInMainHand(stack);
        });
    }

    private void later(int ticks, Player p, Runnable r) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline() && !p.isDead() && leek.leek(p).isPresent()) r.run();
        }, ticks);
    }
}
