package com.houseofel.weapons;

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
                           long cooldownMs) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true), (int) Math.round(c.getDouble("max-stance-seconds", 3.9) * 20),
                    c.getDouble("damage-cap", 39), c.getDouble("radius", 3.9), c.getDouble("slam-distance", 3),
                    c.getDouble("knockback", 0.9), c.getLong("cooldown-ms", 9000));
        }
    }

    private static final class Stance {
        int ticks;
        double taken;
        ItemDisplay leek;
    }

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
            st.ticks++;
            Location above = p.getLocation().add(0, 3.5 + st.ticks * 0.02, 0);
            if (st.leek != null && st.leek.isValid()) {
                st.leek.teleport(above);
                float sc = (float) (2 + 4.0 * st.ticks / s.maxTicks());
                st.leek.setInterpolationDelay(0);
                st.leek.setInterpolationDuration(2);
                st.leek.setTransformation(new Transformation(new Vector3f(), new Quaternionf().rotateZ((float) Math.toRadians(-45)),
                        new Vector3f(sc, sc, sc), new Quaternionf()));
            }
            if (st.ticks % 5 == 0) fx.chunks(p.getWorld(), above.toVector(), 3 + st.ticks / 10, 0.6, 0.8, 0.1, 0.35, 1.5);
            boolean released = !p.isHandRaised() && st.ticks > 4;
            if (released || st.ticks >= s.maxTicks()) {
                it.remove();
                slam(p, st);
            }
        }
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

    private void slam(Player p, Stance st) {
        Vector f = p.getLocation().getDirection().setY(0);
        if (f.lengthSquared() < 1e-6) f = new Vector(0, 0, 1);
        Location impact = p.getLocation().add(f.normalize().multiply(s.reach()));
        if (st.leek != null && st.leek.isValid()) {   // the slam: the giant leek swings down onto the impact point
            ItemDisplay d = st.leek;
            d.teleport(impact.clone().add(0, 1, 0));
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(3);
            Transformation t = d.getTransformation();
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf().rotateZ((float) Math.toRadians(-135)),
                    t.getScale(), new Quaternionf()));
            Bukkit.getScheduler().runTaskLater(plugin, d::remove, 10L);
        }
        root(p, false);   // the camera stays behind him a moment longer, to see the slam land
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline() && !stances.containsKey(p.getUniqueId())) camera.accept(p, false);
        }, 15L);
        cooldown.put(p.getUniqueId(), System.currentTimeMillis() + s.cooldownMs());
        int n = slamAt(impact, p, st.taken);
        plugin.getLogger().info("[chop] " + p.getName() + " slams: took " + Math.round(st.taken) + " in the stance, hit " + n);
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
            e.setTeleportDuration(2);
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
