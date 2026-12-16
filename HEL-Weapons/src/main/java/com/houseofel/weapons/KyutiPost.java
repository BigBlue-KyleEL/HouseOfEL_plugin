package com.houseofel.weapons;

import com.houseofel.weapons.engine.SkillTag;
import com.houseofel.weapons.fx.KyutiFx;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.util.Vector;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Pinwheel Post (skill button, slot 9): she plants a small pinwheel (a display / entity, never a real block) up to ~5
 * blocks where she looks, or at her feet. Allies within ~4 of it heal ~1 HP every 2 s for ~15 s. One at a time: a new
 * one replaces the old. Cooldown ~20 s. Threat: Support (each pulse that healed someone). Look: Bedrock = the pack's
 * 3D {@code hel_weapons:pinwheel} (a pole with spinning blades); Java = two item_displays (pole + spinning blades);
 * every heal pulse sends a wind ring out to its radius.
 */
public final class KyutiPost implements Listener {
    public record Settings(boolean enabled, double range, double radius, double heal, int healEveryTicks, int ticks,
                           long cooldownMs) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true), c.getDouble("range", 5), c.getDouble("radius", 4),
                    c.getDouble("heal", 1), (int) Math.round(c.getDouble("heal-interval-seconds", 2) * 20),
                    (int) Math.round(c.getDouble("seconds", 15) * 20), Math.round(c.getDouble("cooldown-seconds", 20) * 1000));
        }
    }

    public final class Post {
        final UUID owner;
        public final Location at;
        final KyutiFx.Piece pole, blades;
        int age;
        public int pulses, healed;

        Post(UUID owner, Location at) {
            this.owner = owner;
            this.at = at;
            this.pole = kit.fx().piece(at.clone().add(0, 0.5, 0), "hel_weapons:pinwheel", "kyuti_post", 1, new Vector3f(0, 1, 0), 0);
            this.blades = kit.fx().piece(at.clone().add(0, 1.0, 0), null, "kyuti_blades", 0.7, new Vector3f(0, 0, 1), 27f);
        }

        void remove() {
            pole.remove();
            blades.remove();
            kit.fx().puff(at.getWorld(), at.toVector().add(new Vector(0, 1, 0)), 6, 0.4);
        }
    }

    private final Kyuti kit;
    private final Settings s;
    private final Map<UUID, Post> posts = new HashMap<>();
    private long planted;

    public KyutiPost(Kyuti kit, Settings settings) {
        this.kit = kit;
        this.s = settings;
        Bukkit.getScheduler().runTaskTimer(kit.plugin(), this::tick, 1L, 1L);
    }

    public Settings settings() {
        return s;
    }

    /** The button: plants it where she looks (within range), else at her feet. Always fires. */
    public boolean press(Player p) {
        if (!s.enabled()) return false;
        Location at = kit.aimedGround(p, s.range());
        at.setYaw(p.getLocation().getYaw() + 180);   // blades face her
        at.setPitch(0);
        plant(p.getUniqueId(), at);
        p.getWorld().playSound(at, "entity.breeze.land", 0.8f, 1.5f);
        return true;
    }

    /** Plants a post for {@code owner} (replacing theirs). */
    public Post plant(UUID owner, Location at) {
        Post old = posts.remove(owner);
        if (old != null) old.remove();
        Post post = new Post(owner, at.clone());
        posts.put(owner, post);
        planted++;
        kit.fx().puff(at.getWorld(), at.toVector().add(new Vector(0, 0.3, 0)), 6, 0.3);
        return post;
    }

    public Post post(UUID owner) {
        return posts.get(owner);
    }

    private void tick() {
        for (Iterator<Map.Entry<UUID, Post>> it = posts.entrySet().iterator(); it.hasNext(); ) {
            Post post = it.next().getValue();
            post.age++;
            if (post.age > s.ticks() || !post.at.isChunkLoaded()) {
                post.remove();
                it.remove();
                continue;
            }
            if (post.age % 2 == 0) {
                post.pole.move(post.at.clone().add(0, 0.5, 0));
                post.blades.move(post.at.clone().add(0, 1.0, 0));
            }
            if (post.age % s.healEveryTicks() == 0) pulse(post);
        }
    }

    private void pulse(Post post) {
        Player owner = post.owner == null ? null : Bukkit.getPlayer(post.owner);
        int healed = 0;
        double r = s.radius();
        for (Entity e : post.at.getWorld().getNearbyEntities(post.at, r, r, r)) {
            if (!(e instanceof LivingEntity le) || !Kyuti.ally(le) || e.getLocation().distanceSquared(post.at) > r * r) continue;
            if (kit.heal(owner, le, s.heal()) > 0) healed++;
        }
        post.pulses++;
        post.healed += healed;
        if (healed > 0 && owner != null) ThreatService.record(owner, SkillTag.SUPPORT, "Pinwheel Post");
        kit.fx().ring(post.at.getWorld(), post.at.toVector().add(new Vector(0, 0.15, 0)), r);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Post post = posts.remove(event.getPlayer().getUniqueId());
        if (post != null) post.remove();
    }

    public void clear() {
        posts.values().forEach(Post::remove);
        posts.clear();
    }

    public long planted() {
        return planted;
    }
}
