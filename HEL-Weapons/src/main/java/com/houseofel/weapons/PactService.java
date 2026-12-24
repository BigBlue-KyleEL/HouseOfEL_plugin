package com.houseofel.weapons;

import com.houseofel.weapons.engine.PactBinding;
import com.houseofel.weapons.engine.PactRules;
import com.houseofel.weapons.engine.PlayerWeaponState;
import com.houseofel.weapons.engine.SkillDefinition;
import com.houseofel.weapons.engine.SkillTag;
import com.houseofel.weapons.engine.WeaponSettings;
import com.houseofel.weapons.fx.PactFx;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * miriyoku's Pact (skill {@code pact}, SUPPORT; Kyle 2026-11-06). The math is {@link PactRules}; this is the game side:
 * <ul>
 *   <li>who holds the scythe (anywhere in the inventory for the single ally, in hand for the Eclipse pool);</li>
 *   <li>the damage redirect: the ally's damage is lowered at HIGHEST priority, and her share, the Umbra and the pulse
 *       are applied at MONITOR only if the hit really went through (not cancelled by anything after us);</li>
 *   <li>the bind (holder's PDC {@code hel_weapons:pact_ally}) and its messages;</li>
 *   <li>the link markers, refreshed every 10 ticks.</li>
 * </ul>
 * Her share is applied straight to her absorption and health: no damage event (so no Pact or weapon logic runs again),
 * no armour, no knockback, never below {@code pact.min-health}. She still gets the hurt flash and sound.
 */
public final class PactService implements Listener {
    public static final SkillDefinition DEFINITION = new SkillDefinition("pact", "Pact", Set.of(SkillTag.SUPPORT));
    public static final NamespacedKey ALLY_KEY = new NamespacedKey(WeaponItems.NAMESPACE, "pact_ally");
    private static final TextColor PACT_COLOR = TextColor.color(0xC0354A);

    private record Pending(UUID holder, double spared, double holderTakes, boolean eclipse) {
    }

    private final Plugin plugin;
    private final WeaponSettings settings;
    private final WeaponItems items;
    private final String weaponId;
    private final Function<Player, PlayerWeaponState> states;
    private final PactFx fx;
    private Consumer<Player> afterUmbraChange = p -> { };
    private final Map<EntityDamageEvent, Pending> pending = new IdentityHashMap<>();
    private long redirects;

    public PactService(Plugin plugin, WeaponSettings settings, WeaponItems items, String weaponId,
                       Function<Player, PlayerWeaponState> states, PactFx fx) {
        this.plugin = plugin;
        this.settings = settings;
        this.items = items;
        this.weaponId = weaponId;
        this.states = states;
        this.fx = fx;
    }

    public void onUmbraChange(Consumer<Player> listener) {
        this.afterUmbraChange = listener;
    }

    // ------------------------------------------------------------------ holders and coverage

    private boolean isScythe(ItemStack stack) {
        return items.read(stack).map(h -> h.weapon().id().equals(weaponId)).orElse(false);
    }

    /** Holds the Eclipse form of the scythe in her main hand. */
    public boolean eclipseHeld(Player p) {
        return items.held(p).map(h -> h.weapon().id().equals(weaponId) && h.isForm("eclipse")).orElse(false);
    }

    /** Has the scythe where Pact counts it: in hand (pact.require-held) or anywhere in the inventory. */
    public boolean hasScythe(Player p) {
        if (items.held(p).map(h -> h.weapon().id().equals(weaponId)).orElse(false)) return true;
        if (settings.pactRequireHeld) return false;
        for (ItemStack s : p.getInventory().getContents()) if (isScythe(s)) return true;
        return false;
    }

    private static boolean alive(Player p) {
        return p.isOnline() && !p.isDead() && p.getHealth() > 0;
    }

    private static boolean realPlayer(Player p) {
        return !p.hasMetadata("NPC");
    }

    /** Players whose Pact can cover anyone right now. */
    public List<Player> holders() {
        List<Player> out = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (realPlayer(p) && alive(p) && hasScythe(p)) out.add(p);
        }
        return out;
    }

    /** Everyone {@code holder} covers right now, with their shares. */
    public Map<UUID, Double> coverage(Player holder) {
        boolean eclipse = eclipseHeld(holder);
        UUID bound = eclipse ? null : bound(holder).orElse(null);
        if (!eclipse && bound == null) return Map.of();
        List<PactRules.Candidate> candidates = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            boolean same = p.getWorld() == holder.getWorld();
            candidates.add(new PactRules.Candidate(p.getUniqueId(), realPlayer(p), alive(p), same,
                    same ? p.getLocation().distanceSquared(holder.getLocation()) : Double.MAX_VALUE));
        }
        return PactRules.coverage(holder.getUniqueId(), eclipse, bound, candidates, settings.pactRange,
                settings.pactSingleShare, settings.pactEclipsePool);
    }

    // ------------------------------------------------------------------ the redirect

    /** Lowers a covered ally's damage. Her share is only applied once the hit is known to go through (MONITOR). */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player ally) || !realPlayer(ally)) return;
        if (PactRules.excluded(event.getCause().name(), settings.pactExcludedCauses)) return;
        for (Player holder : holders()) {
            if (holder.equals(ally)) continue;
            Double share = coverage(holder).get(ally.getUniqueId());
            if (share == null) continue;
            double fin = PactDamage.finalBeforeAbsorption(event);
            PactRules.Split split = settings.pactSplit(fin, share, holder.getHealth(), holder.getAbsorptionAmount());
            if (!split.any()) return;   // at her floor: the ally takes the hit as normal
            double cut = PactDamage.reduce(event, split.spared());
            if (cut < PactRules.MIN_SPARED) return;
            double takes = Math.min(split.holderTakes(), cut * settings.pactDamageTakenShare);
            pending.put(event, new Pending(holder.getUniqueId(), cut, takes, eclipseHeld(holder)));
            return;   // one Pact per hit
        }
    }

    private java.util.function.Predicate<Player> immune = p -> false;

    /** Who takes no damage right now (her share is set directly, so no damage event could stop it). */
    void immune(java.util.function.Predicate<Player> immune) {
        this.immune = immune;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void afterDamage(EntityDamageEvent event) {
        Pending p = pending.remove(event);
        if (p == null || event.isCancelled()) return;
        Player holder = Bukkit.getPlayer(p.holder());
        if (holder == null || !alive(holder)) return;
        Player ally = (Player) event.getEntity();
        // her share: absorption first, then health, never below the floor (re-checked: same tick, but be safe)
        double room = holder.getHealth() + holder.getAbsorptionAmount() - settings.pactMinHealth;
        double takes = immune.test(holder) ? 0 : Math.max(0, Math.min(p.holderTakes(), room));   // changing form: nothing hurts her
        if (takes > 0) {
            PactRules.HolderHit hit = PactRules.hitHolder(takes, holder.getHealth(), holder.getAbsorptionAmount());
            holder.setAbsorptionAmount(hit.newAbsorption());
            holder.setHealth(Math.max(Math.min(settings.pactMinHealth, holder.getHealth()), hit.newHealth()));
            holder.playHurtAnimation(0);                        // Java viewers (Geyser ignores this packet)
            com.houseofel.weapons.fx.BedrockFx.hurt(holder);   // Bedrock viewers, her own screen included
            holder.getWorld().playSound(holder.getLocation(), "entity.player.hurt", 0.8f, 1.0f);
        }
        ThreatService.record(holder, com.houseofel.weapons.engine.SkillTag.SUPPORT, "Pact");   // protecting = support threat
        // Umbra from the FULL spared amount; reaching max while holding Normal transforms as usual
        double umbra = settings.pactUmbra(p.spared(), p.eclipse());
        if (umbra > 0) {
            states.apply(holder).umbra.gain(umbra, settings.umbraMax);
            afterUmbraChange.accept(holder);
        }
        fx.pulse(ally, holder, p.eclipse());
        if (++redirects % 25 == 1) {
            plugin.getLogger().info(String.format("[pact] %s -> %s: %s, spared %.2f, she took %.2f, +%.2f Umbra (#%d)",
                    ally.getName(), holder.getName(), event.getCause(), p.spared(), takes, umbra, redirects));
        }
    }

    // ------------------------------------------------------------------ bind

    private static PactBinding.Store store(Player holder) {
        PersistentDataContainer pdc = holder.getPersistentDataContainer();
        return new PactBinding.Store() {
            public String get() {
                return pdc.get(ALLY_KEY, PersistentDataType.STRING);
            }

            public void set(String value) {
                pdc.set(ALLY_KEY, PersistentDataType.STRING, value);
            }

            public void remove() {
                pdc.remove(ALLY_KEY);
            }
        };
    }

    public Optional<UUID> bound(Player holder) {
        return PactBinding.read(store(holder));
    }

    public static String nameOf(UUID id) {
        Player online = Bukkit.getPlayer(id);
        if (online != null) return online.getName();
        OfflinePlayer off = Bukkit.getOfflinePlayer(id);
        return off.getName() == null ? id.toString().substring(0, 8) : off.getName();
    }

    /** Binds {@code ally} (null = remove) and tells both. @return false when nothing changed. */
    public boolean bind(Player holder, UUID ally, String by) {
        UUID before = bound(holder).orElse(null);
        if (ally != null && ally.equals(holder.getUniqueId())) return false;
        if (java.util.Objects.equals(before, ally)) return false;
        PactBinding.write(store(holder), holder.getUniqueId(), ally);
        String holderName = holder.getName();
        if (before != null) {
            Player old = Bukkit.getPlayer(before);
            if (old != null) old.sendMessage(Component.text(fill(settings.pactAllyRemovedMessage, holderName, old.getName()), PACT_COLOR));
        }
        if (ally == null) {
            holder.sendMessage(Component.text(fill(settings.pactHolderRemovedMessage, holderName, ""), PACT_COLOR));
        } else {
            String allyName = nameOf(ally);
            holder.sendMessage(Component.text(fill(settings.pactHolderBoundMessage, holderName, allyName), PACT_COLOR));
            Player now = Bukkit.getPlayer(ally);
            if (now != null) now.sendMessage(Component.text(fill(settings.pactAllyBoundMessage, holderName, allyName), PACT_COLOR));
        }
        plugin.getLogger().info("[pact] " + holderName + " bound " + (ally == null ? "nobody" : nameOf(ally)) + " (" + by + ")");
        tick();   // markers change at once
        return true;
    }

    private static String fill(String template, String holder, String ally) {
        return template.replace("{holder}", holder).replace("{ally}", ally);
    }

    // ------------------------------------------------------------------ markers

    /** Every 10 ticks: who shows the link cubes (tablet-safe cap: nearest to her first). */
    public void tick() {
        Map<UUID, PactFx.Marker> wanted = new LinkedHashMap<>();
        if (settings.pactMarkerEnabled) {
            for (Player holder : holders()) {
                boolean eclipse = eclipseHeld(holder);
                List<Player> covered = new ArrayList<>();
                for (UUID id : coverage(holder).keySet()) {
                    Player p = Bukkit.getPlayer(id);
                    if (p != null) covered.add(p);
                }
                covered.sort(Comparator.comparingDouble(p -> p.getLocation().distanceSquared(holder.getLocation())));
                for (Player p : covered.subList(0, Math.min(covered.size(), Math.max(0, settings.pactMarkerMaxPlayers)))) {
                    wanted.putIfAbsent(p.getUniqueId(), new PactFx.Marker(eclipse, settings.pactMarkerCubes));
                }
            }
        }
        fx.sync(wanted);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        fx.forget(event.getPlayer().getUniqueId());
    }

    /** Short status for /hel weapon info and the menu. */
    public String describe(Player holder) {
        String ally = bound(holder).map(PactService::nameOf).orElse("nobody");
        return "Pact: " + ally + (eclipseHeld(holder) ? " (Eclipse: everyone within "
                + (settings.pactRange > 0 ? (int) settings.pactRange + " blocks" : "the world") + " is covered)" : "");
    }
}
