package com.houseofel.weapons;

import com.houseofel.weapons.fx.BedrockFx;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Holds miriyoku in place while she changes form (Kyle 2026-12-24): she can look around, but not walk or jump. Only
 * sideways: in the air or in water she still comes down. The transformation also takes no damage meanwhile, except from
 * {@link #ALWAYS}. Always lets go: time up, death, logout, world change, teleport, scythe put away, server stop. Bedrock
 * holds her with the client's own input locks (which end by themselves too), Java with a passing speed change; the
 * server puts either back if she drifts.
 */
public final class StandStill implements Listener {
    static final Set<EntityDamageEvent.DamageCause> ALWAYS = Set.of(EntityDamageEvent.DamageCause.VOID,
            EntityDamageEvent.DamageCause.KILL, EntityDamageEvent.DamageCause.SUICIDE, EntityDamageEvent.DamageCause.WORLD_BORDER);
    private static final NamespacedKey KEY = new NamespacedKey("hel_weapons", "stand_still");
    /** Her last step may still carry her this many ticks; after that she stays within {@link #DRIFT}. */
    private static final int SETTLE = 4;
    private static final double DRIFT = 0.35;
    private static final String TIME = "time", AGAIN = "a new hold";

    private static final class Hold {
        final Player p;
        final int since, until;
        final boolean immune, feet;
        Location at;

        Hold(Player p, int since, int until, boolean immune, boolean feet) {
            this.p = p;
            this.since = since;
            this.until = until;
            this.immune = immune;
            this.feet = feet;
            this.at = p.getLocation();
        }
    }

    private final Plugin plugin;
    private final PlatformService platforms;
    private final Predicate<Player> scythe;
    private final Map<UUID, Hold> holds = new HashMap<>();
    private java.util.function.BiConsumer<Player, String> onLetGo = (p, why) -> { };

    public StandStill(Plugin plugin, PlatformService platforms, Predicate<Player> scythe) {
        this.plugin = plugin;
        this.platforms = platforms;
        this.scythe = scythe;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    /** Told whenever a hold ends early, so whatever needed it can stop as well. */
    void onLetGo(java.util.function.BiConsumer<Player, String> onLetGo) {
        this.onLetGo = onLetGo;
    }

    public void start(Player p, int ticks, boolean immune) {
        release(p, AGAIN);
        boolean feet = !p.isInsideVehicle();
        int now = Bukkit.getCurrentTick();
        holds.put(p.getUniqueId(), new Hold(p, now, now + ticks, immune, feet));
        if (!feet) return;
        p.setVelocity(new Vector(0, Math.min(0, p.getVelocity().getY()), 0));
        if (platforms.isBedrock(p)) BedrockFx.hold(p, true, ticks / 20.0 + 0.5);
        else for (Attribute a : List.of(Attribute.MOVEMENT_SPEED, Attribute.JUMP_STRENGTH)) {
            var i = p.getAttribute(a);
            if (i == null) continue;
            i.removeModifier(KEY);
            i.addTransientModifier(new AttributeModifier(KEY, -1, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        }
    }

    public boolean held(Player p) {
        return holds.containsKey(p.getUniqueId());
    }

    /** No damage right now (Pact asks too: it takes health without a damage event). */
    public boolean immune(Player p) {
        Hold h = holds.get(p.getUniqueId());
        return h != null && h.immune;
    }

    public void release(Player p, String why) {
        Hold h = holds.remove(p.getUniqueId());
        if (h == null) return;
        if (h.feet) {
            if (platforms.isBedrock(p)) BedrockFx.hold(p, false, 0);
            for (Attribute a : List.of(Attribute.MOVEMENT_SPEED, Attribute.JUMP_STRENGTH)) {
                var i = p.getAttribute(a);
                if (i != null) i.removeModifier(KEY);
            }
        }
        plugin.getLogger().info("[stand still] " + p.getName() + " free after " + (Bukkit.getCurrentTick() - h.since) + " ticks: " + why);
        if (!why.equals(TIME) && !why.equals(AGAIN)) onLetGo.accept(p, why);
    }

    private void tick() {
        int now = Bukkit.getCurrentTick();
        for (Hold h : List.copyOf(holds.values())) {
            if (!h.p.isOnline() || h.p.isDead()) release(h.p, "gone");
            else if (now >= h.until) release(h.p, TIME);
            else if (!scythe.test(h.p)) release(h.p, "scythe put away");
            else if (now - h.since <= SETTLE) h.at = h.p.getLocation();
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (e instanceof PlayerTeleportEvent) return;
        Hold h = holds.get(e.getPlayer().getUniqueId());
        if (h == null || !h.feet || Bukkit.getCurrentTick() - h.since <= SETTLE || !side(h.at, e.getTo(), DRIFT)) return;
        Location back = e.getTo().clone();   // height and view stay hers
        back.setX(h.at.getX());
        back.setZ(h.at.getZ());
        e.setTo(back);
    }

    private static boolean side(Location a, Location b, double more) {
        double x = a.getX() - b.getX(), z = a.getZ() - b.getZ();
        return x * x + z * z > more * more;
    }

    /** Somebody or something moves her away: let go. Our own putting back lands on the same spot and is no such thing. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        Hold h = holds.get(e.getPlayer().getUniqueId());
        if (h != null && (e.getTo().getWorld() != h.at.getWorld() || side(h.at, e.getTo(), 1)
                || Math.abs(e.getTo().getY() - e.getFrom().getY()) > 3)) release(e.getPlayer(), "teleport");
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p && immune(p) && !ALWAYS.contains(e.getCause())) e.setCancelled(true);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        release(e.getPlayer(), "death");
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        release(e.getPlayer(), "world change");
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        release(e.getPlayer(), "logout");
    }

    public void clear() {
        for (Hold h : List.copyOf(holds.values())) release(h.p, "server stop");
    }
}
