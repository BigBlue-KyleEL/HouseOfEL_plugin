package com.houseofel.weapons;

import com.houseofel.weapons.engine.DuckyRules;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * ducky's Aura Mode passive, <b>Return to 39 s Ago</b> (kit 2026-10-11, limit 2026-10-12): a hit that would kill him in
 * Aura Mode (falling into the void too) is cancelled and he is put back where he was 39 s earlier, with the health he had
 * then. "3.9 per day": 3 full returns, the 4th at 90% of that health, then none until the next real-life day (server
 * clock), kept on the player across restarts. Safety: a saved spot that is now lava / fire / solid / over the void is
 * skipped for the next newer safe one. Every return ends in Leek Mode ({@link DuckyLeek#backInLeek}, ducky 2027-01-01). A real Totem of Undying in a hand goes first (vanilla), this doesn't fire then.
 */
public final class ReturnTo39 implements Listener {
    private static final NamespacedKey DAY = new NamespacedKey(WeaponItems.NAMESPACE, "return39_day"),
            USED = new NamespacedKey(WeaponItems.NAMESPACE, "return39_used");

    public record Settings(boolean enabled, int seconds, int fullReturns, double lastShare) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true), c.getInt("seconds", 39), c.getInt("full-returns", 3),
                    c.getDouble("last-share", 0.9));
        }
    }

    private record Snap(Location at, double health, long when) {
    }

    private final Plugin plugin;
    private final Settings s;
    private final DuckyLeek leek;
    private final ReturnLook look;
    private final Map<UUID, Deque<Snap>> history = new HashMap<>();
    private long returns;
    /** Ends the skill he is in, before he is put back; set by HELWeapons. */
    java.util.function.Consumer<Player> before = p -> { };

    public ReturnTo39(Plugin plugin, Settings settings, DuckyLeek leek, ReturnLook look) {
        this.plugin = plugin;
        this.s = settings;
        this.leek = leek;
        this.look = look;
        Bukkit.getScheduler().runTaskTimer(plugin, this::record, 20L, 20L);
        leek.onModeChange((p, mode) -> {                      // not only with the next full second: until then a killing hit really killed him
            if (mode.equals(DuckyLeek.AURA) && s.enabled()) save(p);
        });
    }

    /** Once a second: where he is and his health (Aura Mode only; leaving it clears the history). */
    private void record() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!s.enabled() || !leek.aura(p)) {
                history.remove(p.getUniqueId());
                continue;
            }
            save(p);
        }
    }

    private void save(Player p) {
        Deque<Snap> h = history.computeIfAbsent(p.getUniqueId(), k -> new ArrayDeque<>());
        h.addLast(new Snap(p.getLocation(), p.getHealth(), System.currentTimeMillis()));
        while (h.size() > s.seconds() + 1) h.removeFirst();
    }

    /** He logs in with an Aura leek. */
    @EventHandler
    public void onJoin(org.bukkit.event.player.PlayerJoinEvent event) {
        if (s.enabled() && leek.aura(event.getPlayer())) save(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p) || !s.enabled() || !leek.aura(p)) return;
        boolean voidFall = event.getCause() == EntityDamageEvent.DamageCause.VOID;
        if (!voidFall && event.getFinalDamage() < p.getHealth()) return;
        if (!voidFall && (holdsTotem(p))) return;   // vanilla totem first
        Deque<Snap> h = history.get(p.getUniqueId());
        if (h == null || h.isEmpty()) return;
        int used = usedToday(p);
        Snap snap = safest(h);
        if (snap == null) return;
        double health = DuckyRules.returnHealth(used, snap.health(), s.fullReturns(), s.lastShare());
        if (health <= 0) {
            p.sendActionBar(net.kyori.adventure.text.Component.text("Return to 39 s Ago: none left today",
                    net.kyori.adventure.text.format.TextColor.color(0x39C5BB)));
            return;
        }
        event.setCancelled(true);
        before.accept(p);
        leek.backInLeek(p);                                   // ducky 2027-01-01: he can fly off at once; before the look, which sets his pose
        Location from = p.getLocation();
        setUsed(p, used + 1);
        var max = p.getAttribute(Attribute.MAX_HEALTH);
        p.teleport(snap.at(), PlayerTeleportEvent.TeleportCause.PLUGIN);
        p.setHealth(Math.max(1, Math.min(max == null ? 20 : max.getValue(), health)));
        p.setFallDistance(0);
        p.setFireTicks(0);
        p.setVelocity(new org.bukkit.util.Vector());
        h.clear();   // a fresh 39 s from here
        returns++;
        look.back(p, from);
        p.getWorld().playSound(p.getLocation(), "block.respawn_anchor.deplete", 1f, 1.4f);
        p.getWorld().playSound(p.getLocation(), "block.note_block.chime", 1f, 1.2f);
        p.sendActionBar(net.kyori.adventure.text.Component.text("Return to 39 s Ago - "
                + DuckyRules.left(used + 1, s.fullReturns()) + " left today", net.kyori.adventure.text.format.TextColor.color(0x39C5BB)));
        plugin.getLogger().info("[return39] " + p.getName() + " returned (" + (used + 1) + " today, " + event.getCause() + ")");
    }

    /** The oldest saved spot that is still safe (oldest = 39 s ago). */
    private Snap safest(Deque<Snap> h) {
        for (Iterator<Snap> it = h.iterator(); it.hasNext(); ) {
            Snap sn = it.next();
            if (safe(sn.at())) return sn;
        }
        return null;
    }

    static boolean safe(Location l) {
        if (l.getWorld() == null || l.getY() < l.getWorld().getMinHeight() + 1) return false;
        Block feet = l.getBlock(), head = feet.getRelative(0, 1, 0);
        for (Block b : new Block[]{feet, head}) {
            Material m = b.getType();
            if (m.isSolid() || m == Material.LAVA || m == Material.FIRE || m == Material.SOUL_FIRE) return false;
        }
        for (int dy = 1; dy <= 40; dy++) {   // something under him within 40 blocks (not over the void)
            Block below = feet.getRelative(0, -dy, 0);
            if (below.getY() < l.getWorld().getMinHeight()) return false;
            if (below.getType() == Material.LAVA) return false;
            if (!below.getType().isAir()) return true;
        }
        return false;
    }

    private static boolean holdsTotem(Player p) {
        return p.getInventory().getItemInMainHand().getType() == Material.TOTEM_OF_UNDYING
                || p.getInventory().getItemInOffHand().getType() == Material.TOTEM_OF_UNDYING;
    }

    int usedToday(Player p) {
        var pdc = p.getPersistentDataContainer();
        String today = LocalDate.now().toString();
        if (!today.equals(pdc.get(DAY, PersistentDataType.STRING))) return 0;
        Integer u = pdc.get(USED, PersistentDataType.INTEGER);
        return u == null ? 0 : u;
    }

    void setUsed(Player p, int used) {
        var pdc = p.getPersistentDataContainer();
        pdc.set(DAY, PersistentDataType.STRING, LocalDate.now().toString());
        pdc.set(USED, PersistentDataType.INTEGER, used);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        history.remove(event.getPlayer().getUniqueId());
    }
}
