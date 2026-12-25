package com.houseofel.weapons.fx;

import com.houseofel.weapons.PlatformService;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.Plugin;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.logging.Level;

/**
 * Draws miriyoku's V2 effects (tools/weapons/scythe_v2): one pack entity {@code hel_weapons:v2_<name>} each, played by
 * the client itself. An effect turns by yaw only; what else it needs (pitch, length, phase) is its variant number
 * ({@link com.houseofel.weapons.engine.ScytheSkill#rig}). Java viewers get the same effect from {@link ScytheFxJava}.
 * Everything drawn is on one list, so nothing outlives a death, a logout or a restart. Never throws into skill code.
 */
public final class ScytheFx {
    /** Every carrier has the first tag (the Geyser extension's and the aura's too); only these effects have the second. */
    public static final String TAG = "hel_weapons_carrier", OWN = "hel_scythe_fx";
    /** Players are drawn a little smaller than the art's 16 pixels a block: what sits on her body follows that. */
    public static final double BODY = 0.9375;
    public static final Predicate<Player> ALL = v -> true;

    private final Plugin plugin;
    private final PlatformService platforms;
    private final double viewRange;
    private final Set<Drawn> live = new HashSet<>();
    private final String prefix;
    private ScytheFxJava java;

    public ScytheFx(Plugin plugin, PlatformService platforms, double viewRange) {
        this(plugin, platforms, viewRange, "hel_weapons:v2_");
    }

    /** {@code prefix}: what the pack's entities are called before their name (Narashi's: {@link NaraFx}). */
    public ScytheFx(Plugin plugin, PlatformService platforms, double viewRange, String prefix) {
        this.prefix = prefix;
        this.plugin = plugin;
        this.platforms = platforms;
        this.viewRange = viewRange;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    public void java(ScytheFxJava java) {
        this.java = java;
    }

    public static Predicate<Player> only(Player p) {
        UUID id = p.getUniqueId();
        return v -> v.getUniqueId().equals(id);
    }

    public static Predicate<Player> except(Player p) {
        return only(p).negate();
    }

    /**
     * A point of the art (pixels from her feet: x her right, y up, z behind her) in the world, turned with {@code feet}'s
     * yaw; {@code k} = the art's scale, {@code yaw} = which way the effect there points.
     */
    public static Location place(Location feet, double x, double y, double z, double k, float yaw) {
        double a = Math.toRadians(feet.getYaw()), s = Math.sin(a), c = Math.cos(a), q = k / 16;
        Location l = feet.clone().add((-c * x + s * z) * q, y * q, (-s * x - c * z) * q);
        l.setYaw(yaw);
        l.setPitch(0);
        return l;
    }

    /** A point of her own view (pixels from her eye: x right, y up, z towards her) in the world. */
    public static Location view(Location eye, double x, double y, double z) {
        org.bukkit.util.Vector f = eye.getDirection();
        double a = Math.toRadians(eye.getYaw());
        org.bukkit.util.Vector r = new org.bukkit.util.Vector(-Math.cos(a), 0, -Math.sin(a)), u = r.getCrossProduct(f);
        return eye.clone().add(r.multiply(x / 16)).add(u.multiply(y / 16)).add(f.multiply(-z / 16));
    }

    /** One effect on screen. {@code owner} may be null; an owned effect ends when its owner is gone. */
    public final class Drawn {
        private final String name;
        private final double scale;
        private final Predicate<Player> who;
        private final UUID owner;
        private final Set<UUID> shown = new HashSet<>();
        private Location at;
        private int variant, life, age;
        private TextDisplay carrier;
        private ScytheFxJava.Shown javaShown;
        private boolean gone;

        private Drawn(String name, Location at, double scale, int variant, Predicate<Player> who, int life, UUID owner) {
            this.name = name;
            this.at = at.clone();
            this.at.setPitch(0);
            this.scale = scale;
            this.variant = variant;
            this.who = who;
            this.life = life;
            this.owner = owner;
        }

        public String name() {
            return name;
        }

        public boolean gone() {
            return gone;
        }

        public Location at() {
            return at.clone();
        }

        /** Where it is now and which way (yaw) it points. */
        public void move(Location to) {
            if (gone) return;
            at = to.clone();
            at.setPitch(0);
            if (carrier != null) carrier.teleport(at);
            if (javaShown != null) javaShown.move(at);
        }

        public void variant(int value) {
            if (gone || value == variant) return;
            variant = value;
            if (carrier != null) WeaponFxEvent.fire(Map.of("type", "variant", "uuid", carrier.getUniqueId(), "value", value));
            if (javaShown != null) javaShown.variant(value);
        }

        public int age() {
            return age;
        }

        /** Shows it at once to whoever may see it now (lasting ones look by themselves twice a second). */
        public void refresh() {
            if (!gone) show();
        }

        /** Gone in {@code ticks} (a rig that plays its end first). */
        public void endIn(int ticks) {
            life = age + Math.max(1, ticks);
        }

        public void end() {
            if (gone) return;
            gone = true;
            live.remove(this);
            if (carrier != null) {
                carrier.remove();
                WeaponFxEvent.fire(Map.of("type", "carrier_end", "uuid", carrier.getUniqueId()));
            }
            if (javaShown != null) javaShown.end();
        }

        /** Spawns what is missing and shows it to whoever sees it now; short effects do this once, at the start. */
        private void show() {
            if (!at.isChunkLoaded()) return;
            List<Player> near = at.getWorld().getPlayers().stream()
                    .filter(v -> v.getLocation().distanceSquared(at) <= viewRange * viewRange && who.test(v)).toList();
            if (WeaponFxEvent.listened()) {
                for (Player v : near) {
                    if (!platforms.isBedrock(v)) continue;
                    if (carrier == null) carrier = carrier();
                    if (shown.add(v.getUniqueId())) v.showEntity(plugin, carrier);
                }
            }
            if (java != null) {
                List<Player> j = near.stream().filter(v -> !platforms.isBedrock(v)).toList();
                if (javaShown == null && !j.isEmpty()) javaShown = java.draw(name, at, scale, variant, age);
                if (javaShown != null) javaShown.viewers(j);
            }
        }

        private TextDisplay carrier() {
            return at.getWorld().spawn(at, TextDisplay.class, e -> {
                e.setPersistent(false);
                e.setVisibleByDefault(false);
                e.setText("");
                e.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                e.setTeleportDuration(1);
                e.addScoreboardTag(TAG);
                e.addScoreboardTag(OWN);
                // before the entity exists for anyone: the extension must know what it is when its spawn packet goes out
                WeaponFxEvent.fire(Map.of("type", "carrier", "uuid", e.getUniqueId(), "entity", prefix + name,
                        "scale", scale, "variant", variant));
            });
        }
    }

    /** Draws effect {@code name}; {@code life} in ticks, 0 = until {@link Drawn#end}. Never null. */
    public Drawn draw(String name, Location at, double scale, int variant, Predicate<Player> who, int life, Player owner) {
        Drawn d = new Drawn(name, at, scale, variant, who, life, owner == null ? null : owner.getUniqueId());
        try {
            live.add(d);
            d.show();
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "[scythe fx] " + name + " failed", e);
            d.end();
        }
        return d;
    }

    /** A plain effect for everyone in range, gone after {@code life} ticks. */
    public Drawn draw(String name, Location at, double scale, int life) {
        return draw(name, at, scale, 0, ALL, life, null);
    }

    private void tick() {
        for (Drawn d : List.copyOf(live)) {
            d.age++;
            if (d.life > 0 && d.age >= d.life) {
                d.end();
                continue;
            }
            if (d.javaShown != null) d.javaShown.tick(d.age);
            if (d.life == 0 && d.age % 10 == 0) {   // lasting ones: whoever walked into range since
                try {
                    d.show();
                } catch (RuntimeException e) {
                    plugin.getLogger().log(Level.WARNING, "[scythe fx] " + d.name + " failed", e);
                    d.end();
                }
            }
        }
    }

    /** Ends everything that belongs to {@code owner} (death, logout, world change). */
    public void endAll(UUID owner) {
        for (Drawn d : List.copyOf(live)) if (owner.equals(d.owner)) d.end();
    }

    public int count() {
        return live.size();
    }

    /** Entities in the world for what is on screen now. */
    public int entities() {
        return live.stream().mapToInt(d -> (d.carrier == null ? 0 : 1) + (d.javaShown == null ? 0 : d.javaShown.entities())).sum();
    }

    /** What {@code viewer} (null = anybody) has on screen: "name age variant scale" each (self-tests). */
    public List<String> playing(Player viewer) {
        return live.stream().filter(d -> viewer == null || d.who.test(viewer)).map(d -> d.name + " " + d.age + " " + d.variant + " " + d.scale).toList();
    }

    public long count(UUID owner) {
        return live.stream().filter(d -> owner.equals(d.owner)).count();
    }

    public void clear() {
        List.copyOf(live).forEach(Drawn::end);
    }

    /** Effect entities a crash left in a loaded chunk. @return how many */
    public static int sweepStrays(org.bukkit.World w) {
        int n = 0;
        for (Entity e : w.getEntitiesByClass(org.bukkit.entity.Display.class)) {
            if (e.getScoreboardTags().contains(OWN)) {
                e.remove();
                n++;
            }
        }
        return n;
    }
}
