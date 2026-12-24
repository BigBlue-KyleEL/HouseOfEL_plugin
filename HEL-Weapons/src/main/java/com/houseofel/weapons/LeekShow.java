package com.houseofel.weapons;

import org.bukkit.Bukkit;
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
