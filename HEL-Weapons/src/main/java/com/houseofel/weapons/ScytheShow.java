package com.houseofel.weapons;

import com.houseofel.weapons.engine.DoubleTap;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Husk;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * /hel weapon scythe-show &lt;player&gt; &lt;skill|all&gt; [normal|eclipse]: plays miriyoku's skills on a player who just
 * stands there, so anyone can look at them on any device: no cooldown, no Umbra, her form's rules untouched.
 * Transformation and Exhale hurt nothing and hold nobody; Reaper's Hook gets a practice dummy to catch.
 */
public final class ScytheShow {
    static final String DUMMY = "hel_scythe_dummy";

    private interface Play {
        void on(Player p, boolean eclipse);
    }

    private record Part(int ticks, Play play) {
    }

    private final Plugin plugin;
    private final WeaponItems items;
    private final String scytheId;
    private final Map<String, Part> parts = new LinkedHashMap<>();

    public ScytheShow(Plugin plugin, WeaponItems items, String scytheId, ReapingArc arc, VeilStep veil, ReapersHook hook,
                      CleavingCrescent crescent, TwinRifts rifts, EclipseTransform transform) {
        this.plugin = plugin;
        this.items = items;
        this.scytheId = scytheId;
        parts.put("attack", new Part(50, (p, e) -> {
            arc.show(p, 1, e);
            later(14, p, () -> arc.show(p, 2, e));
        }));
        parts.put("veil-forward", new Part(30, (p, e) -> veil.dash(p, DoubleTap.FORWARD, e)));
        parts.put("veil-back", new Part(30, (p, e) -> veil.dash(p, DoubleTap.BACK, e)));
        parts.put("veil-left", new Part(30, (p, e) -> veil.dash(p, DoubleTap.LEFT, e)));
        parts.put("veil-right", new Part(30, (p, e) -> veil.dash(p, DoubleTap.RIGHT, e)));
        parts.put("hook", new Part(90, (p, e) -> {
            dummy(p);
            hook.launch(p, e);
        }));
        parts.put("crescent", new Part(70, crescent::launch));
        parts.put("rifts", new Part(110, rifts::show));
        parts.put("transform", new Part(115, (p, e) -> transform.toEclipse(p, true)));
        parts.put("exhale", new Part(85, (p, e) -> transform.toNormal(p, true)));
    }

    List<String> names() {
        List<String> n = new java.util.ArrayList<>(parts.keySet());
        n.add("all");
        return n;
    }

    /** @return what to tell whoever asked. */
    String play(Player p, String skill, boolean eclipse) {
        if (!skill.equals("all") && !parts.containsKey(skill)) return "Skills: " + String.join(", ", names());
        if (items.held(p).filter(h -> h.weapon().id().equals(scytheId)).isEmpty()) {
            return p.getName() + " has to hold miriyoku's scythe (/hel weapon give " + p.getName() + " " + scytheId + ").";
        }
        int at = 1;
        for (Map.Entry<String, Part> e : parts.entrySet()) {
            if (!skill.equals("all") && !skill.equals(e.getKey())) continue;
            later(at, p, () -> {
                items.showLook(p, eclipse ? "eclipse" : "normal");
                e.getValue().play().on(p, eclipse);
            });
            at += e.getValue().ticks();
        }
        later(at, p, () -> items.refreshLooks(p.getInventory()));
        return "Playing " + skill + " (" + (eclipse ? "eclipse" : "normal") + ") on " + p.getName() + ", " + Math.round(at / 20.0) + " s.";
    }

    private void later(int ticks, Player p, Runnable r) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline() && !p.isDead() && items.held(p).filter(h -> h.weapon().id().equals(scytheId)).isPresent()) r.run();
        }, ticks);
    }

    /** Something to catch, eight blocks where she looks; gone again after four seconds. */
    private void dummy(Player p) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection();
        if (eye.getWorld().rayTraceBlocks(eye, dir, 9) != null) return;   // she looks at a wall: that is what it bites
        Location at = eye.clone().add(dir.multiply(8)).subtract(0, 1.1, 0);
        if (at.getBlock().getType() != Material.AIR && at.getBlock().isSolid()) return;
        Husk d = (Husk) at.getWorld().spawnEntity(at, EntityType.HUSK);
        d.setAdult();
        d.setAware(false);   // it moves when pulled, and does nothing else
        d.setSilent(true);
        d.setPersistent(false);
        d.setCanPickupItems(false);
        d.getEquipment().clear();
        d.addScoreboardTag(DUMMY);
        Bukkit.getScheduler().runTaskLater(plugin, d::remove, 80);
    }

    static void sweepDummies(org.bukkit.World w) {
        for (Husk h : w.getEntitiesByClass(Husk.class)) if (h.getScoreboardTags().contains(DUMMY)) h.remove();
    }
}
