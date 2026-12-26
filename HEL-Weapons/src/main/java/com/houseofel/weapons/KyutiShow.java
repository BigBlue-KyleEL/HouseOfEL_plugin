package com.houseofel.weapons;

import com.houseofel.weapons.fx.KyutiFx;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Sheep;
import org.bukkit.entity.Sniffer;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * /hel weapon kyuti-show &lt;player&gt; &lt;skill|all&gt;: plays the skills of the Wind Staff V2 on a player who holds it and just stands
 * there, so anyone can look at them on any device: no cooldown, the Wind Gauge untouched. Practice dummies are there to be caught;
 * they are gone again after each part. {@code clip:<name>} and {@code fx:<name>} play a single clip or effect.
 */
public final class KyutiShow {
    private interface Play {
        void on(Player p, int ticks);
    }

    private record Part(int ticks, Play play) {
    }

    private final Kyuti kit;
    private final Map<String, Part> parts = new LinkedHashMap<>();

    KyutiShow(Kyuti kit, KyutiGusts gusts, KyutiBreeze breeze, KyutiClearingWind clear, KyutiWhirl whirl, KyutiPost post, KyutiEye eye,
              KyutiShepherd shepherd, KyutiSniffer sniffer, KyutiKite kite) {
        this.kit = kit;
        parts.put("gusts", new Part(90, (p, n) -> {
            dummy(p, 8, 0, n);
            for (int i = 0; i < 6; i++) later(1 + 10 * i, p, () -> gusts.gust(p));
        }));
        parts.put("breeze", new Part(100, (p, n) -> {
            dummy(p, 4.5, .6, n);
            for (int i = 0; i < 70; i++) {
                int t = i;
                later(1 + i, p, () -> breeze.breeze(p, t * 50L));
            }
            later(72, p, () -> breeze.breezeEnd(p));
        }));
        parts.put("clearing-wind", new Part(60, (p, n) -> {
            clear.press(p);
            if (p.getHealth() >= p.getAttribute(Attribute.MAX_HEALTH).getValue()) kit.fx().heal(p, KyutiFx.Heal.BIG, KyutiClearingWind.BREATH);   // only the look
        }));
        parts.put("whirl", new Part(130, (p, n) -> {
            for (int i = 0; i < 6; i++) dummy(p, 5 + 3.2 * Math.cos(i * Math.PI / 3 + .4), 3.2 * Math.sin(i * Math.PI / 3 + .4), n);
            later(3, p, () -> whirl.press(p));
        }));
        parts.put("pinwheel-post", new Part(150, (p, n) -> post.press(p)));
        parts.put("eye", new Part(eye.settings().ticks() + 80, (p, n) -> {
            for (int i = 0; i < 6; i++) dummy(p, 5.4 * Math.cos(i * Math.PI / 3), 5.4 * Math.sin(i * Math.PI / 3), n);
            later(3, p, () -> eye.start(p.getUniqueId(), p.getLocation()));
        }));
        parts.put("shepherd", new Part(140, (p, n) -> {
            List<Sheep> flock = new ArrayList<>();
            for (int i = -1; i < 2; i++) flock.add((Sheep) spawn(p, EntityType.SHEEP, 8, i * 2.5, n));
            later(1, p, () -> kit.pose().later(p, "herd"));
            later(100, p, () -> flock.stream().filter(s -> s.isValid() && shepherd.shear(s)).findFirst());
        }));
        parts.put("sniffer", new Part(200, (p, n) -> {
            Sniffer s = (Sniffer) spawn(p, EntityType.SNIFFER, 3.5, 0, n);
            later(10, p, () -> sniffer.snack(s, p));
        }));
        parts.put("garden", new Part(110, (p, n) -> {
            int[] t = {0};
            for (int i = 0; i < 80; i++) later(1 + i, p, () -> {
                t[0]++;
                kit.pose().keep(p, "garden", 3);
            });
            kit.fx().wind("breath", p, p.getLocation(), () -> t[0] < 80 && kit.holdsStaff(p));
            later(20, p, () -> kit.fx().at("grow", spot(p, 2, 1)));
            later(40, p, () -> kit.fx().at("tree", spot(p, 2.5, -1)));
        }));
        parts.put("kite", new Part(240, (p, n) -> kite.fly(p)));
    }

    List<String> names() {
        List<String> n = new ArrayList<>(parts.keySet());
        n.add("all");
        return n;
    }

    /** @return what to tell whoever asked. */
    String play(Player p, String skill) {
        boolean one = skill.startsWith("clip:") || skill.startsWith("fx:");
        if (!one && !skill.equals("all") && !parts.containsKey(skill)) return "Skills: " + String.join(", ", names()) + ", clip:<name>, fx:<name>";
        if (!kit.holdsStaff(p)) return p.getName() + " has to hold the Wind Staff (/hel weapon give " + p.getName() + " " + HELWeapons.KYUTI_STAFF + ").";
        if (one) return kit.pose().show(p, skill);
        int at = 1;
        for (Map.Entry<String, Part> e : parts.entrySet()) {
            if (!skill.equals("all") && !skill.equals(e.getKey())) continue;
            Part part = e.getValue();
            later(at, p, () -> part.play().on(p, part.ticks() - 5));
            at += part.ticks();
        }
        return "Playing " + skill + " on " + p.getName() + ", " + Math.round(at / 20.0) + " s.";
    }

    private void later(int ticks, Player p, Runnable r) {
        Bukkit.getScheduler().runTaskLater(kit.plugin(), () -> {
            if (p.isOnline() && !p.isDead() && kit.holdsStaff(p)) r.run();
        }, ticks);
    }

    /** {@code ahead} blocks in front of her and {@code right} to her right, on the ground. */
    private static Location spot(Player p, double ahead, double right) {
        Location l = p.getLocation();
        double a = Math.toRadians(l.getYaw());
        l.add(new Vector(-Math.sin(a), 0, Math.cos(a)).multiply(ahead)).add(new Vector(-Math.cos(a), 0, -Math.sin(a)).multiply(right));
        l.setPitch(0);
        Location g = KyutiFx.ground(l.clone().add(0, 2, 0), 6);
        return g == null ? l : g;
    }

    private LivingEntity spawn(Player p, EntityType type, double ahead, double right, int ticks) {
        LivingEntity e = (LivingEntity) p.getWorld().spawnEntity(spot(p, ahead, right), type);
        e.setPersistent(false);
        e.setSilent(true);
        e.setCanPickupItems(false);
        Bukkit.getScheduler().runTaskLater(kit.plugin(), e::remove, ticks);
        return e;
    }

    /** A husk that does nothing and can take a lot. */
    private void dummy(Player p, double ahead, double right, int ticks) {
        LivingEntity d = spawn(p, EntityType.HUSK, ahead, right, ticks);
        ((org.bukkit.entity.Husk) d).setAdult();
        ((org.bukkit.entity.Husk) d).setAware(false);
        d.getEquipment().clear();
        d.getAttribute(Attribute.MAX_HEALTH).setBaseValue(200);
        d.setHealth(200);
        d.addScoreboardTag(ScytheShow.DUMMY);
    }
}
