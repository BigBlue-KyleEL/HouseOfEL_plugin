package com.houseofel.weapons;

import com.houseofel.weapons.engine.ChopSwing;
import org.bukkit.World;
import com.houseofel.weapons.engine.DuckyRules;
import com.houseofel.weapons.fx.DuckyFx;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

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
 * Java viewers see the giant leek (an item_display of his Aura leek, scaled); Bedrock viewers a rising teal column.
 */
public final class AllMightChop implements Listener {
    private static final NamespacedKey ROOT = new NamespacedKey(WeaponItems.NAMESPACE, "chop_stance"),
            ROOT_JUMP = new NamespacedKey(WeaponItems.NAMESPACE, "chop_stance_jump");

    public record Settings(boolean enabled, int maxTicks, double cap, double radius, double reach, double knockback,
                           long cooldownMs, double impactWidth) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true), (int) Math.round(c.getDouble("max-stance-seconds", 3.9) * 20),
                    c.getDouble("damage-cap", 39), c.getDouble("radius", 3.9), c.getDouble("slam-distance", 3),
                    c.getDouble("knockback", 0.9), c.getLong("cooldown-ms", 9000),
                    c.getDouble("impact-width", 9));
        }
    }

    private static final class Stance {
        int ticks;
        double taken;
        ItemDisplay leek;
        DuckyFx.BedrockLeek bedrock;
        // the swing (Kyle 2026-12-14: vertical, pulled back first, with weight): engine/ChopSwing
        boolean swinging;
        int t;
        float yaw, size;
    }

    /** The leek's bulb end is this far from its middle, in blocks at size 1; it turns about that end (his hands). */
    private static final double GRIP = 0.62;
    private static final int WAVE_TICKS = 9;

    private final Plugin plugin;
    private final Settings s;
    private final DuckyLeek leek;
    private final Sweep sweep;
    private final DuckyFx fx;
    private final PlatformService platforms;
    private final double viewRange;
    private final Map<UUID, Stance> stances = new HashMap<>();
    /** Third person while in the stance (Kyle 2026-12-14), through the Java client mod; set by HELWeapons. */
    java.util.function.BiConsumer<Player, Boolean> camera = (p, third) -> { };
    /** Camera kick for players near the impact; set by HELWeapons. */
    java.util.function.BiConsumer<Location, Double> thump = (at, strength) -> { };
    private final Map<UUID, Long> cooldown = new HashMap<>();
    private long chops;

    public AllMightChop(Plugin plugin, Settings settings, DuckyLeek leek, Sweep sweep, DuckyFx fx, PlatformService platforms,
                        double viewRange) {
        this.plugin = plugin;
        this.s = settings;
        this.leek = leek;
        this.sweep = sweep;
        this.fx = fx;
        this.platforms = platforms;
        this.viewRange = viewRange;
        leek.on(DuckyLeek.AURA, "use", (p, sneaking) -> start(p));
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    public Settings settings() {
        return s;
    }

    private void start(Player p) {
        if (!s.enabled() || stances.containsKey(p.getUniqueId())) return;
        Long cd = cooldown.get(p.getUniqueId());
        long now = System.currentTimeMillis();
        if (cd != null && now < cd) {
            p.sendActionBar(net.kyori.adventure.text.Component.text("Chop: " + ((cd - now) / 1000 + 1) + " s",
                    net.kyori.adventure.text.format.TextColor.color(0x39C5BB)));
            return;
        }
        Stance st = new Stance();
        stances.put(p.getUniqueId(), st);
        root(p, true);
        camera.accept(p, true);   // see the leek grow (Java client mod; nothing without it)
        st.leek = giantLeek(p);
        st.bedrock = fx.bedrockLeek();
        p.getWorld().playSound(p.getLocation(), "block.beacon.power_select", 1f, 1.4f);
        plugin.getLogger().info("[chop] " + p.getName() + " takes the stance");
    }

    private void tick() {
        if (stances.isEmpty()) return;
        for (var it = stances.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            Player p = Bukkit.getPlayer(e.getKey());
            Stance st = e.getValue();
            if (p == null || p.isDead() || !leek.aura(p)) {
                it.remove();
                end(p, st);
                continue;
            }
            if (st.swinging) {
                if (swing(p, st)) {
                    it.remove();
                    if (st.leek != null) st.leek.remove();
                    st.bedrock.remove();
                }
                continue;
            }
            st.ticks++;
            st.size = (float) (2 + 4.0 * st.ticks / s.maxTicks());
            st.yaw = p.getLocation().getYaw();
            pose(p, st, 0, 1, 2.0, 2);
            st.bedrock.rise(hands(p, st, 2.0), st.yaw);
            Vector above = p.getLocation().add(0, 2 + st.size * 0.8, 0).toVector();
            if (st.ticks % 5 == 0) fx.chunks(p.getWorld(), above, 3 + st.ticks / 10, 0.6, 0.8, 0.1, 0.35, 1.5);
            boolean released = !p.isHandRaised() && st.ticks > 4;
            if (released || st.ticks >= s.maxTicks()) {
                st.swinging = true;
                p.getWorld().playSound(p.getLocation(), "entity.iron_golem.attack", 1f, 0.5f);   // the heave back
                p.getWorld().playSound(p.getLocation(), "block.wool.step", 1.2f, 0.5f);
                st.bedrock.slam(hands(p, st, 1.6), st.yaw, st.size);
            }
        }
    }

    private static Location hands(Player p, Stance st, double height) {
        double y = Math.toRadians(st.yaw);
        Location l = p.getLocation().add(-Math.sin(y) * 0.45, height, Math.cos(y) * 0.45);
        l.setYaw(st.yaw);
        l.setPitch(0);
        return l;
    }

    /** Draws the giant leek turned {@code degrees} from upright, straight ahead, about its bulb end in his hands. */
    private void pose(Player p, Stance st, double degrees, double scale, double height, int glide) {
        ItemDisplay d = st.leek;
        if (d == null || !d.isValid()) return;
        d.teleport(hands(p, st, height));
        float sc = (float) Math.max(0.01, st.size * scale);
        // an item display draws its item mirrored left-right, so -45 stands the sprite's diagonal upright
        Quaternionf tilt = new Quaternionf().rotateX((float) Math.toRadians(degrees));
        Vector3f up = tilt.transform(new Vector3f(0, (float) (GRIP * sc), 0));
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(glide);
        d.setTransformation(new Transformation(up, new Quaternionf(tilt).rotateZ((float) Math.toRadians(-45)),
                new Vector3f(sc, sc, sc), new Quaternionf()));
    }

    /** One tick of the swing: rear back, hang, crash down, bounce, rest, shrink away. @return true when it's over. */
    private boolean swing(Player p, Stance st) {
        int t = ++st.t;
        double fall = Math.max(0, Math.min(1, (t - ChopSwing.BACK - ChopSwing.HANG) / (double) ChopSwing.DOWN));
        pose(p, st, ChopSwing.angle(t), ChopSwing.scale(t), 1.6 - 1.25 * fall, 1);   // his hands drop with it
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
            // weight: the ground jumps along the whole leek and well out to both sides (Kyle 2026-12-15: "wider")
            double length = st.size * GRIP * 2;
            Vector side = new Vector(-ahead.getZ(), 0, ahead.getX());
            for (double d = 1; d <= length; d += 1.3) {
                for (int k = -3; k <= 3; k++) {
                    Location at = p.getLocation().add(ahead.clone().multiply(d)).add(side.clone().multiply(k * 1.2));
                    Location top = fx.groundBurst(at, k == 0 ? 14 : 8, 0.5);
                    if (top != null && k % 2 == 0) fx.chunks(w, top.toVector(), 4, 0.4, 4, 0.1, 0.4, -10);
                }
            }
            fx.boltBurst(w, impact.toVector().add(new Vector(0, 0.4, 0)), 12, s.impactWidth() * 0.4, 1.4);
            w.playSound(impact, "block.heavy_core.fall", 1.6f, 0.5f);
            w.playSound(impact, "entity.warden.attack_impact", 1.2f, 0.6f);
            thump.accept(impact, 1.0);
        }
        if (t > ChopSwing.IMPACT && t <= ChopSwing.IMPACT + WAVE_TICKS) {   // and a shockwave rolls outward
            Location c = p.getLocation().add(ahead.clone().multiply(s.reach()));
            double f = (t - ChopSwing.IMPACT) / (double) WAVE_TICKS;
            fx.shockwave(c, 1.5 + (s.impactWidth() - 1.5) * f);
            if ((t - ChopSwing.IMPACT) % 3 == 0) fx.ring(w, c.toVector().add(new Vector(0, 0.1, 0)), s.impactWidth() * f);
        }
        if (t == ChopSwing.IMPACT + 6) root(p, false);
        if (t == ChopSwing.IMPACT + 15) camera.accept(p, false);   // he watched it land
        return t >= ChopSwing.END;
    }

    /** Three Nines: damage he takes in the stance, BEFORE anyone's protection (LOWEST runs first). It still hurts. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        Stance st = stances.get(event.getEntity().getUniqueId());
        if (st == null || event.getDamage() <= 0) return;
        st.taken += event.getDamage();
        Player p = (Player) event.getEntity();
        p.sendActionBar(net.kyori.adventure.text.Component.text("Chop " + Math.round(DuckyRules.chopDamage(st.taken, s.cap())),
                net.kyori.adventure.text.format.TextColor.color(0x86EEE2)));
        fx.chunks(p.getWorld(), p.getLocation().add(0, 1, 0).toVector(), 4, 0.4, 1.5, 0.08, 0.25, 2);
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
        fx.ring(impact.getWorld(), impact.toVector().add(new Vector(0, 0.1, 0)), r);
        fx.chunks(impact.getWorld(), impact.toVector().add(new Vector(0, 0.4, 0)), 24, 0.8, 6, 0.14, 0.4, -9);
        impact.getWorld().playSound(impact, "block.anvil.land", 1f, 0.6f);
        impact.getWorld().playSound(impact, "entity.generic.explode", 0.7f, 1.3f);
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

    private void end(Player p, Stance st) {
        if (p != null) {
            root(p, false);
            camera.accept(p, false);
        }
        if (st != null && st.leek != null) st.leek.remove();
        if (st != null && st.bedrock != null) st.bedrock.remove();
    }

    private ItemDisplay giantLeek(Player p) {
        ItemStack stack = new ItemStack(Material.STICK);
        ItemMeta meta = stack.getItemMeta();
        meta.setItemModel(NamespacedKey.fromString("hel_weapons:ducky_aura"));
        stack.setItemMeta(meta);
        ItemDisplay d = p.getWorld().spawn(p.getLocation().add(0, 3.5, 0), ItemDisplay.class, e -> {
            e.setPersistent(false);
            e.setVisibleByDefault(false);
            e.setItemStack(stack);
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            e.setBrightness(new Display.Brightness(15, 15));
            e.setTeleportDuration(1);
        });
        for (Player v : p.getWorld().getPlayers()) {
            if (!platforms.isBedrock(v) && v.getLocation().distanceSquared(p.getLocation()) <= viewRange * viewRange) v.showEntity(plugin, d);
        }
        return d;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Stance st = stances.remove(event.getPlayer().getUniqueId());
        end(event.getPlayer(), st);
    }

    public void clear() {
        for (var e : stances.entrySet()) end(Bukkit.getPlayer(e.getKey()), e.getValue());
        stances.clear();
    }
}
