package com.houseofel.weapons;

import com.houseofel.weapons.engine.SkillTag;
import com.houseofel.weapons.engine.ThreatRules;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The shared threat / aggro system (Masterfile 3.A; built by Claude Duet 2026-12-12 for every weapon). Skills call
 * {@link #record} when a Utility / Support / Control / Tank action really happens; each adds 1 to that player's counter
 * for that tag. A "fight" = a player's combat window: it ends (counters back to 0) after idle-reset-seconds with no
 * damage dealt or taken. Twice a second, every hostile mob already fighting a player switches to the player the rules
 * pick ({@link ThreatRules#pick}: past the threshold, highest wins, archetype weighting). Ship's Bell's forced target
 * ({@link #force}) beats everything until it runs out. /hel weapon threat shows the counters.
 */
public final class ThreatService implements Listener {
    private static ThreatService instance;

    public record Settings(boolean enabled, int threshold, long idleMs, double range, Map<String, ThreatRules.Archetype> archetypes,
                           boolean announce) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            Map<String, ThreatRules.Archetype> arch = new HashMap<>();
            ConfigurationSection a = c.getConfigurationSection("archetypes");
            if (a != null) for (String kind : a.getKeys(false)) {
                ThreatRules.Archetype at;
                try {
                    at = ThreatRules.Archetype.valueOf(kind.toUpperCase(java.util.Locale.ROOT));
                } catch (IllegalArgumentException e) {
                    continue;
                }
                for (String type : a.getStringList(kind)) arch.put(type.toUpperCase(java.util.Locale.ROOT), at);
            } else {
                for (String t : List.of("SPIDER", "CAVE_SPIDER", "PHANTOM", "VEX", "WITCH", "BLAZE", "BREEZE")) arch.put(t, ThreatRules.Archetype.DIVER);
                for (String t : List.of("ZOMBIE", "HUSK", "DROWNED", "VINDICATOR", "PIGLIN_BRUTE", "RAVAGER", "WARDEN", "ZOGLIN", "HOGLIN"))
                    arch.put(t, ThreatRules.Archetype.HOLDER);
            }
            return new Settings(c.getBoolean("enabled", true), c.getInt("threshold", 3),
                    Math.round(c.getDouble("idle-reset-seconds", 30) * 1000), c.getDouble("range", 24), arch,
                    c.getBoolean("announce", true));
        }
    }

    private final Plugin plugin;
    private final Settings s;
    private final Map<UUID, Map<SkillTag, Integer>> counters = new HashMap<>();
    private final Map<UUID, Long> lastCombat = new HashMap<>();
    /** mob -> {player, until} (Ship's Bell). */
    private final Map<UUID, Object[]> forced = new HashMap<>();
    private long switches;

    public ThreatService(Plugin plugin, Settings settings) {
        this.plugin = plugin;
        this.s = settings;
        instance = this;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 10L, 10L);
    }

    public Settings settings() {
        return s;
    }

    /** One threat-raising action (no-op for Damage, a disabled system or a missing service). */
    public static void record(Player p, SkillTag tag, String what) {
        if (instance != null && p != null) instance.add(p, tag, what);
    }

    /** Ship's Bell: {@code mob} targets {@code p} for {@code ms}, whatever the counters say. */
    public static void force(Mob mob, Player p, long ms) {
        if (instance != null) instance.forced.put(mob.getUniqueId(), new Object[]{p.getUniqueId(), System.currentTimeMillis() + ms});
    }

    void add(Player p, SkillTag tag, String what) {
        if (!s.enabled() || !ThreatRules.raises(tag)) return;
        long now = System.currentTimeMillis();
        expire(p.getUniqueId(), now);
        lastCombat.put(p.getUniqueId(), now);
        Map<SkillTag, Integer> c = counters.computeIfAbsent(p.getUniqueId(), k -> new EnumMap<>(SkillTag.class));
        int before = ThreatRules.weight(c, ThreatRules.Archetype.ANY);
        c.merge(tag, 1, Integer::sum);
        int after = ThreatRules.weight(c, ThreatRules.Archetype.ANY);
        if (before < s.threshold() && after >= s.threshold()) {
            plugin.getLogger().info("[threat] " + p.getName() + " crossed the threshold (" + what + ")");
            if (s.announce()) p.sendActionBar(Component.text("Enemies have noticed you", NamedTextColor.RED));
        }
    }

    public Map<SkillTag, Integer> counters(UUID player) {
        expire(player, System.currentTimeMillis());
        return Map.copyOf(counters.getOrDefault(player, Map.of()));
    }

    private void expire(UUID player, long now) {
        Long last = lastCombat.get(player);
        if (last != null && now - last > s.idleMs()) {
            counters.remove(player);
            lastCombat.remove(player);
        }
    }

    /** Dealing or taking damage keeps a player's fight going. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCombat(EntityDamageByEntityEvent event) {
        long now = System.currentTimeMillis();
        if (event.getDamager() instanceof Player p && counters.containsKey(p.getUniqueId())) lastCombat.put(p.getUniqueId(), now);
        if (event.getEntity() instanceof Player p && counters.containsKey(p.getUniqueId())) lastCombat.put(p.getUniqueId(), now);
    }

    private void tick() {
        if (!s.enabled()) return;
        long now = System.currentTimeMillis();
        forced.entrySet().removeIf(e -> (long) e.getValue()[1] < now);
        for (UUID id : List.copyOf(counters.keySet())) expire(id, now);
        for (var e : forced.entrySet()) {   // Ship's Bell beats the counters
            if (Bukkit.getEntity(e.getKey()) instanceof Mob m && Bukkit.getPlayer((UUID) e.getValue()[0]) instanceof Player p
                    && p.getWorld() == m.getWorld()) m.setTarget(p);
        }
        if (counters.isEmpty()) return;
        java.util.Set<UUID> seen = new java.util.HashSet<>();
        for (UUID id : List.copyOf(counters.keySet())) {
            Player hot = Bukkit.getPlayer(id);
            if (hot == null) continue;
            double r = s.range();
            for (Entity e : hot.getNearbyEntities(r, r, r)) {
                if (!(e instanceof Mob m) || !(e instanceof Enemy) || !seen.add(e.getUniqueId()) || forced.containsKey(e.getUniqueId())) continue;
                if (!(m.getTarget() instanceof Player)) continue;   // only enemies already in the fight
                Map<UUID, Map<SkillTag, Integer>> candidates = new HashMap<>();
                for (Player p : m.getWorld().getPlayers()) {
                    if (p.isDead() || p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) continue;
                    if (p.getLocation().distanceSquared(m.getLocation()) > r * r) continue;
                    candidates.put(p.getUniqueId(), counters(p.getUniqueId()));
                }
                UUID pick = ThreatRules.pick(candidates, s.archetypes().getOrDefault(m.getType().name(), ThreatRules.Archetype.ANY), s.threshold());
                if (pick != null && !pick.equals(m.getTarget().getUniqueId())) {
                    Player to = Bukkit.getPlayer(pick);
                    if (to != null) {
                        m.setTarget(to);
                        switches++;
                    }
                }
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        counters.remove(event.getPlayer().getUniqueId());
        lastCombat.remove(event.getPlayer().getUniqueId());
    }

    long switches() {
        return switches;
    }

    /** {@code /hel weapon threat [player]} text. */
    public String describe(Player p) {
        var c = counters(p.getUniqueId());
        int total = ThreatRules.weight(c, ThreatRules.Archetype.ANY);
        return p.getName() + ": threat " + total + " / " + s.threshold() + (total >= s.threshold() ? " (enemies target them)" : "")
                + (c.isEmpty() ? "" : " " + c);
    }

    public void clear() {
        counters.clear();
        forced.clear();
        if (instance == this) instance = null;
    }
}
