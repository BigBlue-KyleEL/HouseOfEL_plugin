package com.houseofel.weapons;

import com.houseofel.weapons.engine.HadalRules;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Hadal Knell's team chain (kit 2026-10-13):
 * <ul>
 *   <li><b>Mooring Line:</b> a teammate who sneaks near the chain holds on; holders move with Kyle (dragged when he's
 *       dragged, hauled when he sneak-pulls) and take no fall damage while holding. A normal pull does NOT reel holders
 *       in (Lifeline). Stop sneaking = let go.</li>
 *   <li><b>Catch / pick up:</b> a sneaking teammate catches the thrown anchor mid-flight, or picks up one lying on the
 *       ground. Not sneaking: it passes through them, no shove.</li>
 *   <li><b>Carry + one throw:</b> while carrying, their right click throws it once (then it is Kyle's again; they can
 *       pick it up again).</li>
 *   <li><b>Tug-of-war:</b> Kyle pulling while a teammate carries it yanks the carrier to him (rescue).</li>
 * </ul>
 */
public final class HadalTeam implements Listener {
    public record Settings(boolean enabled, double holdRadius, double catchRadius, double tugSpeed, double carrierThrow) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true), c.getDouble("hold-radius", 1.3), c.getDouble("catch-radius", 1.3),
                    c.getDouble("tug-speed", 0.8), c.getDouble("carrier-throw-speed", 1.2));
        }
    }

    /** The chain last pulled him along then, that way. */
    private record Dragged(long at, double way) {
    }

    private final Settings s;
    private final HadalKnell hadal;
    private final Map<UUID, Dragged> dragged = new HashMap<>();
    private long now;
    /** Kyle -> who holds his chain. */
    final Map<UUID, Set<UUID>> holders = new HashMap<>();
    /** Bell Brawl (Kyle 2026-12-24), set by HELWeapons: Kyle's bell tolls; this one has the Aura leek in hand; this one is in the Chop. */
    java.util.function.Predicate<UUID> tolls = kyle -> false;
    java.util.function.Predicate<Player> auraLeek = p -> false, chopping = p -> false;

    public HadalTeam(Plugin plugin, Settings settings, HadalKnell hadal) {
        this.s = settings;
        this.hadal = hadal;
        hadal.onMoved(this::moveHolders);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    private void tick() {
        now++;
        if (!s.enabled()) return;
        for (HadalKnell.Anchor a : List.copyOf(hadal.anchors.values())) {
            Player kyle = hadal.player(a.owner);
            Set<UUID> held = holders.computeIfAbsent(a.owner, k -> new HashSet<>());
            if (kyle == null || a.state == HadalKnell.State.HAND) {
                held.clear();
                continue;
            }
            List<Vector> pts = hadal.points(a, kyle);
            Set<UUID> before = Set.copyOf(held);
            held.clear();
            for (Player p : a.world.getPlayers()) {
                if (p.equals(kyle) || !p.isSneaking() || p.hasMetadata("NPC")) continue;
                Vector c = p.getLocation().add(0, 1, 0).toVector();
                // catch mid-flight / pick up from the ground
                if (a.carrier == null && (a.state == HadalKnell.State.FLYING && !a.returning || a.state == HadalKnell.State.LYING)
                        && c.distance(a.pos) <= s.catchRadius()) {
                    a.carrier = p.getUniqueId();
                    a.state = HadalKnell.State.CARRIED;
                    a.vel = new Vector();
                    p.getWorld().playSound(p.getLocation(), "block.chain.place", 1f, 1f);
                    p.sendActionBar(net.kyori.adventure.text.Component.text("You caught the anchor - right click to throw it once",
                            net.kyori.adventure.text.format.TextColor.color(0x4696DC)));
                    continue;
                }
                // a great throw: crouched close to him as it goes is enough, and nobody riding along slips off
                double near = p.getLocation().distanceSquared(kyle.getLocation());
                if ((a.swinging || a.tow) && near < 9 || a.tow && before.contains(p.getUniqueId()) && near < 400) {
                    held.add(p.getUniqueId());
                    hadal.safe(p);
                    continue;
                }
                for (int i = 1; i < pts.size(); i++) {
                    if (HadalRules.toSegment(HadalKnell.xyz(c), HadalKnell.xyz(pts.get(i - 1)), HadalKnell.xyz(pts.get(i))) <= s.holdRadius()) {
                        held.add(p.getUniqueId());
                        hadal.safe(p);
                        break;
                    }
                }
            }
            for (UUID id : held) {
                Player h = Bukkit.getPlayer(id);
                Dragged d = dragged.get(id);
                if (h == null) continue;
                if (d != null && now - d.at() < 4) hadal.clips.keep(h, "mate_fly", d.way(), 0);
                else hadal.clips.keep(h, "mate_hold");
            }
            if (a.state == HadalKnell.State.CARRIED) carry(a, kyle);
        }
    }

    private void carry(HadalKnell.Anchor a, Player kyle) {
        Player carrier = a.carrier == null ? null : hadal.player(a.carrier);
        if (carrier == null || carrier.isDead() || carrier.getWorld() != kyle.getWorld()) {
            a.carrier = null;
            a.state = HadalKnell.State.LYING;
            return;
        }
        if (chopping.test(carrier)) {                        // his Chop's own clip; the anchor stands beside him (HadalKnell.draw)
            String c = hadal.clips.current(carrier);
            if (c != null && c.startsWith("mate_")) hadal.clips.off(carrier);
        } else hadal.clips.keep(carrier, hadal.clips.still(carrier) < 6 ? "mate_carry" : "mate_rest");
        a.pos = carrier.getLocation().add(carrier.getLocation().getDirection().setY(0).normalize().multiply(0.4)).add(0, 0.9, 0).toVector();
        if (kyle.isHandRaised() && hadal.holdsWeapon(kyle)) {   // tug-of-war: the carrier comes to Kyle
            Vector to = kyle.getLocation().toVector().subtract(carrier.getLocation().toVector());
            if (to.length() < 2) {
                hadal.home(a, kyle, null);
                return;
            }
            carrier.setVelocity(to.normalize().multiply(s.tugSpeed()).setY(0.2));
            hadal.safe(carrier);
        }
    }

    /** He crouches by somebody's chain and holds on to it. */
    boolean holdsOn(Player p) {
        for (Set<UUID> held : holders.values()) if (held.contains(p.getUniqueId())) return true;
        return false;
    }

    /** Whose anchor he carries, or null. */
    HadalKnell.Anchor carries(Player p) {
        for (HadalKnell.Anchor a : hadal.anchors.values()) {
            if (a.state == HadalKnell.State.CARRIED && p.getUniqueId().equals(a.carrier)) return a;
        }
        return null;
    }

    /** His right click throws the anchor on, unless it is for the Chop: the Aura leek in hand while the bell tolls, or already in it. */
    boolean throwsOn(Player p) {
        HadalKnell.Anchor a = carries(p);
        return a != null && !chopping.test(p) && !(auraLeek.test(p) && tolls.test(a.owner));
    }

    /** It drops where he stands (he is about to be somewhere else: Return to 39 s Ago). */
    void letGo(Player p) {
        HadalKnell.Anchor a = carries(p);
        if (a == null) return;
        a.carrier = null;
        a.state = HadalKnell.State.LYING;
        a.pos = p.getLocation().add(0, 0.3, 0).toVector();
        a.vel = new Vector();
    }

    /** The carrier's one throw. */
    @EventHandler
    public void onCarrierThrow(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK)) return;
        if (throwOn(event.getPlayer()) || justThrew(event.getPlayer())) event.setCancelled(true);
    }

    /**
     * ... also when there is somebody in front of him: in a crowd every click lands on a mob, and with empty hands the game
     * tells of nothing else (found 2026-12-26). With something in hand the same click arrives a second time as the one above.
     */
    @EventHandler
    public void onCarrierThrowAt(org.bukkit.event.player.PlayerInteractEntityEvent event) {
        if (event.getHand() == EquipmentSlot.HAND && throwOn(event.getPlayer())) event.setCancelled(true);
    }

    private final Map<UUID, Integer> thrown = new HashMap<>();

    /** His click has just thrown the anchor on: it is not for anything else as well. */
    private boolean justThrew(Player p) {
        Integer at = thrown.get(p.getUniqueId());
        return at != null && Bukkit.getCurrentTick() - at <= 2;
    }

    /** This click is the anchor's, not the Chop's. */
    boolean takes(Player p) {
        return throwsOn(p) || justThrew(p);
    }

    boolean throwOn(Player p) {
        if (!throwsOn(p)) return false;
        HadalKnell.Anchor a = carries(p);
        a.carrier = null;
        a.state = HadalKnell.State.FLYING;
        a.returning = false;
        a.charge = 0.5;
        a.fallFrom = a.pos.getY();
        a.vel = p.getEyeLocation().getDirection().normalize().multiply(s.carrierThrow());
        a.struck.clear();
        p.getWorld().playSound(p.getLocation(), "entity.player.attack.sweep", 0.8f, 0.7f);
        thrown.put(p.getUniqueId(), Bukkit.getCurrentTick());
        return true;
    }

    /** Kyle was dragged / hauled: holders come along. */
    private void moveHolders(Player kyle, Vector v) {
        for (UUID id : holders.getOrDefault(kyle.getUniqueId(), Set.of())) {
            Player h = Bukkit.getPlayer(id);
            if (h == null || h.equals(kyle) || h.getWorld() != kyle.getWorld()) continue;
            Vector behind = kyle.getLocation().add(0, 1.1, 0).toVector().subtract(v.clone().normalize().multiply(1.6));
            double gap = behind.distance(h.getLocation().add(0, 1.1, 0).toVector());
            if (gap < 1) h.setVelocity(v);
            else hadal.tug(h, behind, Math.min(2.9, v.length() + gap * 0.12));
            hadal.safe(h);
            dragged.put(id, new Dragged(now, HadalMoves.yaw(behind.subtract(h.getLocation().toVector()))));
        }
    }
}
