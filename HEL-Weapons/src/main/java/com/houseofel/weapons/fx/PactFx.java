package com.houseofel.weapons.fx;

import com.houseofel.weapons.PlatformService;
import com.houseofel.weapons.engine.EffectCap;
import com.houseofel.weapons.engine.WeaponSettings;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Pact's effects (Style Guide: crisp pixels, aggressive-blood palette; Normal = white-hot edge, crimson body, near-black
 * depths; Eclipse = near-black crimson with violet flecks), drawn per viewer platform:
 * <ul>
 *   <li><b>Link marker</b> on every covered player: a few chunky 3D void cubes orbiting them, attached to them. It stays
 *       on while they are covered (the 1/3 s rule is for hits only).
 *       <ul>
 *         <li>Bedrock: a hidden text_display that follows the covered player every tick (moved to their position +
 *             {@code effects.pact-marker.height}), swapped by HEL-WeaponsExt for the pack entity
 *             {@code hel_weapons:pact_link_<cubes>[e]}, whose geometry is the cubes and whose animation spins them.
 *             It deliberately does NOT ride the player: on this Paper build a player with any passenger cannot be
 *             teleported to another world (CraftPlayer#teleport0 returns false), which would break waystones.</li>
 *         <li>Java: houseofel:weapon op 4 (entity id, cubes, form), drawn by the client mod in the EclipseAura cube style,
 *             re-sent every second.</li>
 *       </ul></li>
 *   <li><b>Absorb pulse</b> each time damage is redirected: pixels streak from the ally to her with a white-hot head and
 *       crumble in hard steps, gone in about 1/3 s. Rate-limited per ally and counted in the shared effect cap.
 *       Bedrock: pack particles {@code hel_weapons:pact_head[_e]} / {@code pact_trail[_e]} placed along the path, tick by
 *       tick, from the live positions. Java: op 5 (from, to, form, ticks).</li>
 * </ul>
 */
public final class PactFx {
    public static final String CARRIER_TAG = "hel_weapons_pact_link";

    /** What a covered player should show. */
    public record Marker(boolean eclipse, int cubes) {
    }

    private static final class Live {
        final Marker marker;
        TextDisplay carrier;

        Live(Marker marker) {
            this.marker = marker;
        }
    }

    private final Plugin plugin;
    private final PlatformService platforms;
    private final WeaponSettings settings;
    private final ClientChannel channel;
    private final EffectCap cap;
    private final Map<UUID, Live> live = new HashMap<>();
    private final Map<UUID, Long> lastPulse = new ConcurrentHashMap<>();
    private long ticks, pulses, skipped;

    public PactFx(Plugin plugin, PlatformService platforms, WeaponSettings settings, ClientChannel channel, EffectCap cap) {
        this.plugin = plugin;
        this.platforms = platforms;
        this.settings = settings;
        this.channel = channel;
        this.cap = cap;
    }

    public static String bedrockEntity(int cubes, boolean eclipse) {
        return "hel_weapons:pact_link_" + Math.max(1, Math.min(6, cubes)) + (eclipse ? "e" : "");
    }

    // ------------------------------------------------------------------ link marker

    /**
     * Called every 10 ticks with who should show a marker now (ally UUID -> marker). Starts, changes and ends markers,
     * (re)creates the Bedrock carriers and refreshes the Java mod once a second.
     */
    public void sync(Map<UUID, Marker> wanted) {
        ticks += 10;
        boolean javaRefresh = ticks % 20 == 0;
        for (Iterator<Map.Entry<UUID, Live>> it = live.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Live> e = it.next();
            Marker want = wanted.get(e.getKey());
            if (want == null || !want.equals(e.getValue().marker)) {
                end(e.getKey(), e.getValue(), want == null);
                it.remove();
            }
        }
        for (Map.Entry<UUID, Marker> e : wanted.entrySet()) {
            Player ally = Bukkit.getPlayer(e.getKey());
            if (ally == null) continue;
            Live l = live.get(e.getKey());
            boolean fresh = l == null;
            if (fresh) {
                l = new Live(e.getValue());
                live.put(e.getKey(), l);
            }
            try {   // a broken effect must never take Pact itself down
                keepBedrock(ally, l);
                if (fresh || javaRefresh) sendJava(ally, l.marker.cubes(), l.marker.eclipse());
            } catch (RuntimeException ex) {
                plugin.getLogger().log(Level.WARNING, "[pact] marker for " + ally.getName() + " failed", ex);
            }
        }
    }

    private void end(UUID allyId, Live l, boolean gone) {
        if (l.carrier != null) removeCarrier(l.carrier);
        Player ally = Bukkit.getPlayer(allyId);
        if (ally != null && gone) sendJava(ally, 0, false);
    }

    /** Removes every marker (plugin shutdown). */
    public void clear() {
        for (Map.Entry<UUID, Live> e : live.entrySet()) end(e.getKey(), e.getValue(), true);
        live.clear();
    }

    private void removeCarrier(TextDisplay carrier) {
        UUID id = carrier.getUniqueId();
        carrier.remove();
        WeaponFxEvent.fire(Map.of("type", "carrier_end", "uuid", id));
    }

    private boolean bedrockViewers() {
        if (!WeaponFxEvent.listened()) return false;
        for (Player p : Bukkit.getOnlinePlayers()) if (platforms.isBedrock(p)) return true;
        return false;
    }

    private void keepBedrock(Player ally, Live l) {
        if (!bedrockViewers()) {
            if (l.carrier != null) {
                removeCarrier(l.carrier);
                l.carrier = null;
            }
            return;
        }
        // gone, or the player changed world (or died): start a new one where the player is now
        if (l.carrier != null && (!l.carrier.isValid() || l.carrier.getWorld() != ally.getWorld() || ally.isDead())) {
            removeCarrier(l.carrier);
            l.carrier = null;
        }
        if (l.carrier == null) {
            if (ally.isDead()) return;
            String entity = bedrockEntity(l.marker.cubes(), l.marker.eclipse());
            Location at = markerAt(ally);
            TextDisplay carrier = at.getWorld().spawn(at, TextDisplay.class, e -> {
                e.setPersistent(false);
                e.setVisibleByDefault(false);   // Java viewers never get it (the mod draws theirs)
                e.setText("");
                e.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                e.addScoreboardTag("hel_weapons_carrier");
                e.addScoreboardTag(CARRIER_TAG);
                WeaponFxEvent.fire(Map.of("type", "carrier", "uuid", e.getUniqueId(), "entity", entity));
            });
            l.carrier = carrier;
        }
        double r2 = settings.viewRange * settings.viewRange;
        for (Player v : ally.getWorld().getPlayers()) {
            if (!platforms.isBedrock(v)) continue;
            boolean self = v.equals(ally);
            if (self && !settings.pactMarkerShowToSelf) continue;
            if (self || v.getLocation().distanceSquared(ally.getLocation()) <= r2) {
                if (!v.canSee(l.carrier)) v.showEntity(plugin, l.carrier);
            }
        }
    }

    private Location markerAt(Player ally) {
        Location at = ally.getLocation().add(0, settings.pactMarkerHeight, 0);
        at.setPitch(0);
        at.setYaw(0);
        return at;
    }

    /** Every tick: each Bedrock carrier moves to its player (same world; a world change is handled by sync). */
    public void follow() {
        for (Map.Entry<UUID, Live> e : live.entrySet()) {
            TextDisplay c = e.getValue().carrier;
            if (c == null || !c.isValid()) continue;
            Player ally = Bukkit.getPlayer(e.getKey());
            if (ally == null || ally.getWorld() != c.getWorld()) continue;
            Location to = markerAt(ally);
            if (c.getLocation().distanceSquared(to) > 1e-6) c.teleport(to);
        }
    }

    private void sendJava(Player ally, int cubes, boolean eclipse) {
        byte[] data = ClientChannel.pactLinkBytes(ally.getEntityId(), cubes, eclipse);
        double r2 = settings.viewRange * settings.viewRange;
        for (Player v : ally.getWorld().getPlayers()) {
            if (!ClientChannel.hasMod(v)) continue;
            boolean self = v.equals(ally);
            if (self && !settings.pactMarkerShowToSelf && cubes > 0) continue;
            if (self || cubes == 0 || v.getLocation().distanceSquared(ally.getLocation()) <= r2) channel.send(v, data);
        }
    }

    // ------------------------------------------------------------------ absorb pulse

    /** One redirect happened: pixels streak from {@code ally} to {@code holder}. */
    public void pulse(Player ally, Player holder, boolean eclipse) {
        if (!settings.pactPulseEnabled) return;
        long now = System.currentTimeMillis();
        Long last = lastPulse.get(ally.getUniqueId());
        if (last != null && now - last < settings.pactPulseMinMs) return;
        long ticks = settings.pactPulseTravelTicks;
        // counted against the ALLY's slots (and the server-wide cap), so pulses never starve her own swing effects
        if (!cap.tryAcquire(ally.getUniqueId(), settings.maxEffectsPerPlayer, settings.maxEffectsServer)) {
            if (++skipped % 20 == 1) plugin.getLogger().info("[pact] effect cap reached, skipped " + skipped + " pulse(s)");
            return;
        }
        lastPulse.put(ally.getUniqueId(), now);
        Bukkit.getScheduler().runTaskLater(plugin, () -> cap.release(ally.getUniqueId()), ticks + 4);
        if (++pulses % 50 == 1) plugin.getLogger().info("[pact] pulse " + ally.getName() + " -> " + holder.getName() + " (#" + pulses + ")");
        try {
            byte[] data = ClientChannel.pactPulseBytes(ally.getEntityId(), holder.getEntityId(), eclipse, (int) ticks);
            double r2 = settings.viewRange * settings.viewRange;
            for (Player v : ally.getWorld().getPlayers()) {
                if (!ClientChannel.hasMod(v)) continue;
                if (v.getLocation().distanceSquared(ally.getLocation()) <= r2
                        || v.getLocation().distanceSquared(holder.getLocation()) <= r2) channel.send(v, data);
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "[pact] Java pulse failed", ex);
        }
        if (!WeaponFxEvent.listened()) return;
        for (long k = 0; k < ticks; k++) {
            long step = k;
            Runnable r = () -> bedrockStep(ally, holder, eclipse, step, ticks);
            if (k == 0) r.run();
            else Bukkit.getScheduler().runTaskLater(plugin, r, k);
        }
    }

    /** Pixel bursts for the part of the path the head covers this tick; the last one is the white-hot head. */
    private void bedrockStep(Player ally, Player holder, boolean eclipse, long step, long ticks) {
        try {
            if (!ally.isOnline() || !holder.isOnline() || ally.getWorld() != holder.getWorld()) return;
            Location a = chest(ally), b = chest(holder);
            double dist = a.distance(b);
            int points = (int) Math.max(2, Math.min(settings.pactPulseMaxPoints, Math.ceil(dist / settings.pactPulseSpacing)));
            int from = (int) Math.round((double) points * step / ticks), to = (int) Math.round((double) points * (step + 1) / ticks);
            String trail = eclipse ? "hel_weapons:pact_trail_e" : "hel_weapons:pact_trail";
            String head = eclipse ? "hel_weapons:pact_head_e" : "hel_weapons:pact_head";
            for (int i = from + 1; i <= to; i++) {
                double f = (double) i / points;
                Location at = a.clone().add(b.clone().subtract(a).toVector().multiply(f));
                BedrockFx.particle(at, i == to ? head : trail, settings.viewRange);
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "[pact] Bedrock pulse failed", ex);
        }
    }

    private static Location chest(Player p) {
        return p.getLocation().add(0, p.getHeight() * 0.6, 0);
    }

    public void forget(UUID player) {
        lastPulse.remove(player);
    }
}
