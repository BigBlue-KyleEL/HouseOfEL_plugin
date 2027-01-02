package com.houseofel.weapons;

import com.houseofel.weapons.engine.ChopSwing;
import org.bukkit.World;
import com.houseofel.weapons.engine.DuckyRules;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * ducky's <b>All Might Chop</b> + <b>Three Nines Back to You</b> (kit 2026-10-11): in Aura Mode, hold right click to
 * enter a stance (rooted: no walking, no jumping); a giant leek is summoned in the air above him, growing while he holds.
 * Every point of damage he takes in the stance becomes the Chop's damage - counted BEFORE any ally protection (Synergy
 * Pact x Chop: "Three Nines counts damage before ally mitigation") - and it still hurts him: he can die mid-stance
 * (then Return to 39 s Ago may catch him). Let go, or reach the max stance time, and the leek slams down in front of him:
 * that damage (no base damage, capped) to every enemy within the radius, a shockwave ring, knockback. Cooldown after.
 * What it looks like: {@link ChopLook} (V2, Kyle 2026-12-24). A Return to 39 s Ago ends it, see {@link #cancel}.
 */
public final class AllMightChop implements Listener {
    private static final NamespacedKey ROOT = new NamespacedKey(WeaponItems.NAMESPACE, "chop_stance"),
            ROOT_JUMP = new NamespacedKey(WeaponItems.NAMESPACE, "chop_stance_jump");

    public record Settings(boolean enabled, int maxTicks, double cap, double radius, double reach, double knockback,
                           long cooldownMs, double impactWidth, boolean fixed, boolean boom, float boomVolume) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true), (int) Math.round(c.getDouble("max-stance-seconds", 3.9) * 20),
                    c.getDouble("damage-cap", 39), c.getDouble("radius", 6), c.getDouble("slam-distance", 3),
                    c.getDouble("knockback", 0.9), c.getLong("cooldown-ms", 9000),
                    c.getDouble("impact-width", 9), "fixed".equalsIgnoreCase(c.getString("leek", "hands")),
                    c.getBoolean("boom.enabled", true), (float) Math.max(0, Math.min(1, c.getDouble("boom.volume", 1.0))));
        }
    }

    private static final class Stance {
        int ticks;
        double taken;
        ChopLook.Show look;
        World world;
        // the swing (Kyle 2026-12-14: vertical, pulled back first, with weight): engine/ChopSwing
        boolean swinging;
        /** Held for as long as it goes: this one booms. */
        boolean full;
        int t;
        /** He cannot let go before this tick of the stance. */
        int hold = 4;
        float yaw;
    }

    /** Geyser passes a name it does not know on as it is, but Bedrock's own names have no ":". */
    static final String BOOM = "hel_weapons:chop_boom", BOOM_BEDROCK = "hel_weapons.chop_boom";

    /** Quaver is on his head and the slam's last pieces have begun: nothing is left to steer. */
    private static final int OVER = ChopSwing.IMPACT + 23;

    private final Plugin plugin;
    private final Settings s;
    private final DuckyLeek leek;
    private final Sweep sweep;
    private final ChopLook look;
    private final Map<UUID, Stance> stances = new HashMap<>();
    /** Third person while in the stance (Kyle 2026-12-14), through the Java client mod; set by HELWeapons. */
    java.util.function.BiConsumer<Player, Boolean> camera = (p, third) -> { };
    /** Camera kick for players near the impact; set by HELWeapons. */
    java.util.function.BiConsumer<Location, Double> thump = (at, strength) -> { };
    /** This click is for something else (he throws Kyle's anchor on); set by HELWeapons. */
    java.util.function.Predicate<Player> taken = p -> false;
    /** (player, where it came down); set by HELWeapons. */
    java.util.function.BiConsumer<Player, Location> landed = (p, at) -> { };
    private final Map<UUID, Long> cooldown = new HashMap<>();
    private long chops;

    public AllMightChop(Plugin plugin, Settings settings, DuckyLeek leek, Sweep sweep, ChopLook look) {
        this.plugin = plugin;
        this.s = settings;
        this.leek = leek;
        this.sweep = sweep;
        this.look = look;
        leek.on(DuckyLeek.AURA, "use", (p, sneaking) -> start(p));
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    public Settings settings() {
        return s;
    }

    private void start(Player p) {
        if (!s.enabled() || stances.containsKey(p.getUniqueId()) || taken.test(p)) return;
        Long cd = cooldown.get(p.getUniqueId());
        long now = System.currentTimeMillis();
        if (cd != null && now < cd) {
            p.sendActionBar(net.kyori.adventure.text.Component.text("Chop: " + ((cd - now) / 1000 + 1) + " s",
                    net.kyori.adventure.text.format.TextColor.color(0x39C5BB)));
            return;
        }
        Stance st = new Stance();
        st.look = look.start(p, s.fixed());
        st.world = p.getWorld();
        stances.put(p.getUniqueId(), st);
        root(p, true);
        camera.accept(p, true);   // see the leek grow (Java client mod; nothing without it)
        p.getWorld().playSound(p.getLocation(), "block.beacon.power_select", 1f, 1.4f);
        plugin.getLogger().info("[chop] " + p.getName() + " takes the stance");
    }

    private void tick() {
        if (stances.isEmpty()) return;
        for (var e : Map.copyOf(stances).entrySet()) {       // a copy: a slam can end in his own Return, and that ends the stance
            Player p = Bukkit.getPlayer(e.getKey());
            Stance st = e.getValue();
            if (p == null || p.isDead() || p.getWorld() != st.world || !leek.aura(p)) {
                stances.remove(e.getKey());
                end(p, st, true);
                continue;
            }
            if (st.swinging) {
                if (swing(p, st) && stances.remove(e.getKey(), st)) {
                    end(p, st, false);
                }
                continue;
            }
            st.ticks++;
            st.look.stance(st.ticks / (double) s.maxTicks());
            boolean released = !p.isHandRaised() && st.ticks > st.hold;
            if (released || st.ticks >= s.maxTicks()) {
                st.swinging = true;
                st.full = st.ticks >= s.maxTicks();
                st.yaw = p.getLocation().getYaw();
                st.look.swing(st.yaw);
                // the heave back: a deep slow whoosh and its leaves (the iron golem it had is the sound of Hadal's anchor; Kyle 2027-01-01)
                p.getWorld().playSound(p.getLocation(), "entity.ender_dragon.flap", 0.8f, 0.5f);
                p.getWorld().playSound(p.getLocation(), "block.sweet_berry_bush.break", 0.6f, 0.6f);
                p.getWorld().playSound(p.getLocation(), "block.wool.step", 1.2f, 0.5f);
            }
        }
    }

    /** One tick of the swing: rear back, hang, crash down, bounce, rest, shrink away. @return true when it's over. */
    private boolean swing(Player p, Stance st) {
        int t = ++st.t;
        st.look.swing(t, s.impactWidth() / 9);
        World w = p.getWorld();
        Vector ahead = new Vector(-Math.sin(Math.toRadians(st.yaw)), 0, Math.cos(Math.toRadians(st.yaw)));
        if (t == ChopSwing.BACK) w.playSound(p.getLocation(), "block.beacon.power_select", 0.8f, 0.6f);
        if (t == ChopSwing.BACK + ChopSwing.HANG) {
            w.playSound(p.getLocation(), "entity.player.attack.sweep", 1.5f, 0.4f);
            w.playSound(p.getLocation(), "entity.ender_dragon.flap", 1f, 0.6f);
        }
        if (t == ChopSwing.IMPACT) {
            Location impact = p.getLocation().add(ahead.clone().multiply(s.reach()));
            cooldown.put(p.getUniqueId(), System.currentTimeMillis() + s.cooldownMs());
            int n = slamAt(impact, p, st.taken);
            plugin.getLogger().info("[chop] " + p.getName() + " slams: took " + Math.round(st.taken) + " in the stance, hit " + n);
            crash(impact, p, "block.heavy_core.fall", 1.6f, 0.5f, AFAR);
            crash(impact, p, "entity.warden.attack_impact", 1.2f, 0.6f, AFAR);
            if (st.full && s.boom()) boom(p);
            thump.accept(impact, 1.0);
            landed.accept(p, impact);
        }
        if (t == ChopSwing.IMPACT + 6) root(p, false);
        if (t == ChopSwing.END + 1) camera.accept(p, false);      // he watched it land, and the giant leek is gone again
        return t >= OVER;
    }

    /**
     * A Chop held to the end lands with a deep boom on top of the crash (ducky 2027-01-01), as loud for everyone who sees the Chop
     * as for himself. So each hears it at his own ear, not at the impact; and because Java's ear is the camera, which our mod
     * pulls up to 14 blocks back here, the sound itself knows no distance: stereo on Java (the game only fades mono), "is3D"
     * off on Bedrock (tools/weapons/port_spike_packs.py, chop_boom). @return who heard it.
     */
    java.util.List<Player> boom(Player p) {
        Location at = p.getLocation();
        java.util.List<Player> ears = at.getWorld().getPlayers().stream().filter(v -> v == p || look.sees(v, at)).toList();
        for (Player v : ears) v.playSound(v.getEyeLocation(), look.bedrock(v) ? BOOM_BEDROCK : BOOM, s.boomVolume(), 1f);
        heard = ears;
        plugin.getLogger().info("[chop] " + p.getName() + "'s full Chop booms, heard by " + ears.size());
        return ears;
    }

    /** As loud for him, his camera 17 blocks from the impact, as for someone who stands beside it. */
    private static final float AFAR = 4.4f;

    /**
     * One of the slam's crash sounds. They fade out 16 blocks away, and our mod has his camera (Java's ear) about 17 from the
     * impact: he heard none of them in the open (Kyle 2027-01-02). So his own copy carries further; everyone else's is as it was.
     */
    private void crash(Location at, Player owner, String sound, float volume, float pitch, float his) {
        World w = at.getWorld();
        if (owner == null || owner.getWorld() != w || !outside.test(owner)) {
            w.playSound(at, sound, volume, pitch);
            return;
        }
        double reach = 16 * Math.max(1, volume);
        for (Player v : w.getPlayers()) {
            if (v != owner && v.getLocation().distanceSquared(at) < reach * reach) v.playSound(at, sound, volume, pitch);
        }
        owner.playSound(at, sound, his, pitch);
    }

    /** His game moves the camera out for the Chop (our mod); set by HELWeapons. */
    java.util.function.Predicate<Player> outside = p -> false;

    /** For the checks: who heard the last boom; null = none yet. */
    java.util.List<Player> heard;

    /** Three Nines: damage he takes in the stance, BEFORE anyone's protection (LOWEST runs first). It still hurts. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        Stance st = stances.get(event.getEntity().getUniqueId());
        if (st == null || event.getDamage() <= 0) return;
        st.taken += event.getDamage();
        Player p = (Player) event.getEntity();
        p.sendActionBar(net.kyori.adventure.text.Component.text("Chop " + Math.round(DuckyRules.chopDamage(st.taken, s.cap())),
                net.kyori.adventure.text.format.TextColor.color(0x86EEE2)));
        st.look.hurt();
    }

    /**
     * He has returned to 39 s ago (Kyle 2026-12-24, decision 6): the Chop he was in is over as if it had never begun. He walks,
     * jumps and sees with his own eyes again, the giant leek is gone everywhere, nothing lands, the damage he took (the hit
     * that would have killed him, too) is forgotten. Only what has already landed stays: that slam and its cooldown.
     * @return true if there was one
     */
    public boolean cancel(Player p) {
        Stance st = stances.remove(p.getUniqueId());
        if (st == null) return false;
        end(p, st, true);
        plugin.getLogger().info("[chop] " + p.getName() + "'s Chop is broken off" + (st.t >= ChopSwing.IMPACT ? " after the slam" : ", nothing lands"));
        return true;
    }

    /** For the checks: whether he is in it, what he has taken so far (-1 = he is not), whether it is on cooldown. */
    boolean in(Player p) {
        return stances.containsKey(p.getUniqueId());
    }

    double taken(Player p) {
        Stance st = stances.get(p.getUniqueId());
        return st == null ? -1 : st.taken;
    }

    /** For the checks: a Chop held for this many ticks, by someone who has no finger on a button. */
    boolean begin(Player p, int hold) {
        cooldown.remove(p.getUniqueId());
        start(p);
        Stance st = stances.get(p.getUniqueId());
        if (st != null) st.hold = hold;
        return st != null;
    }

    boolean cooling(Player p) {
        return cooldown.getOrDefault(p.getUniqueId(), 0L) > System.currentTimeMillis();
    }

    /** The impact (owner may be null in tests). @return enemies hit. */
    int slamAt(Location impact, Player owner, double taken) {
        double dmg = DuckyRules.chopDamage(taken, s.cap());
        int n = 0;
        double r = s.radius();
        for (Entity e : impact.getWorld().getNearbyEntities(impact, r, r, r)) {
            if (!sweep.hittable(e) || e.getLocation().distanceSquared(impact) > r * r) continue;
            LivingEntity m = (LivingEntity) e;
            if (dmg > 0) {
                if (owner != null) sweep.damage(m, owner, dmg);
                else {
                    m.setNoDamageTicks(0);
                    m.damage(dmg);
                }
            }
            Vector push = m.getLocation().toVector().subtract(impact.toVector()).setY(0);
            push = (push.lengthSquared() < 1e-4 ? new Vector(1, 0, 0) : push.normalize()).multiply(s.knockback()).setY(0.45);
            if (m.isValid()) m.setVelocity(m.getVelocity().add(push));
            n++;
        }
        chops++;
        crash(impact, owner, "block.anvil.land", 1f, 0.6f, AFAR);
        crash(impact, owner, "entity.generic.explode", 0.7f, 1.3f, AFAR / 2);
        return n;
    }

    private void root(Player p, boolean on) {
        for (var pair : new Object[][]{{Attribute.MOVEMENT_SPEED, ROOT}, {Attribute.JUMP_STRENGTH, ROOT_JUMP}}) {
            AttributeInstance a = p.getAttribute((Attribute) pair[0]);
            if (a == null) continue;
            a.removeModifier((NamespacedKey) pair[1]);
            if (on) a.addModifier(new AttributeModifier((NamespacedKey) pair[1], -1, AttributeModifier.Operation.ADD_SCALAR));
        }
    }

    /** {@code cut}: broken off, nothing of it may stay; else it has run its course. */
    private void end(Player p, Stance st, boolean cut) {
        if (p != null) {
            root(p, false);
            camera.accept(p, false);
        }
        if (st != null && st.look != null) st.look.end(cut);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Stance st = stances.remove(event.getPlayer().getUniqueId());
        if (st != null) end(event.getPlayer(), st, true);
    }

    public void clear() {
        for (var e : stances.entrySet()) end(Bukkit.getPlayer(e.getKey()), e.getValue(), true);
        stances.clear();
        look.clear();
    }
}
