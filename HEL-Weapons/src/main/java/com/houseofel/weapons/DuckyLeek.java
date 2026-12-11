package com.houseofel.weapons;

import com.houseofel.weapons.engine.SkillDefinition;
import com.houseofel.weapons.engine.SkillTag;
import com.houseofel.weapons.fx.DuckyFx;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * ducky's <b>Electric Angel's Blessing</b> (kit Kyle + ducky 2026-10-11; built by Claude Duet 2026-12-11 on a PLACEHOLDER
 * pixel leek, Java + Bedrock viewers). Two states, Leek Mode and Aura Mode, swapped on the <b>F</b> (swap-hand) key with
 * his channel: the glow builds for 1.5 s, then a light-blue flash and the switch; 10 s cooldown. The state lives on the
 * item (its form), so Aura Mode is "equipped": it counts while the leek in Aura form is anywhere in his inventory.
 * <p>
 * Input dispatch: left click / right click with the leek come here (CombatListener.ROUTES) and go to whichever skill
 * plugs into that mode + input (Note Bullets, Leek Pearl, the All Might Chop). No melee in either mode.
 */
public final class DuckyLeek implements Listener {
    public static final SkillDefinition DEFINITION = new SkillDefinition("leek_modes", "Leek / Aura Mode", java.util.Set.of(SkillTag.UTILITY));
    public static final String LEEK = "leek", AURA = "aura";

    public record Settings(int channelTicks, long cooldownMs) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings((int) Math.round(c.getDouble("channel-seconds", 1.5) * 20), c.getLong("cooldown-ms", 10000));
        }
    }

    /** Input handler: (player, sneaking). */
    public interface Handler extends BiConsumer<Player, Boolean> {
    }

    private final Plugin plugin;
    private final Settings s;
    private final WeaponItems items;
    private final DuckyFx fx;
    private final String weaponId;
    private final Map<UUID, Long> cooldown = new HashMap<>();
    private final Map<UUID, Integer> channel = new HashMap<>();
    /** mode + input ("leek:swing", "leek:use", "aura:use", ...) -> handler. */
    private final Map<String, java.util.List<Handler>> handlers = new HashMap<>();
    private final java.util.List<BiConsumer<Player, String>> modeListeners = new java.util.ArrayList<>();

    public DuckyLeek(Plugin plugin, Settings settings, WeaponItems items, DuckyFx fx, String weaponId) {
        this.plugin = plugin;
        this.s = settings;
        this.items = items;
        this.fx = fx;
        this.weaponId = weaponId;
        items.customize(weaponId, BubbleStream::holdToUse);   // hold right click = a real "hold" (the Chop's charge)
        CombatListener.ROUTES.put(DEFINITION.id(), this::input);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    public Settings settings() {
        return s;
    }

    public void on(String mode, String input, Handler h) {
        handlers.computeIfAbsent(mode + ":" + input, k -> new java.util.ArrayList<>()).add(h);
    }

    /** Called with (player, new mode) after every switch. */
    public void onModeChange(BiConsumer<Player, String> l) {
        modeListeners.add(l);
    }

    public Optional<WeaponItems.Held> leek(Player p) {
        return items.held(p).filter(h -> h.weapon().id().equals(weaponId));
    }

    /** Aura Mode is on: the leek is in Aura form anywhere in his inventory. */
    public boolean aura(Player p) {
        for (ItemStack it : p.getInventory().getContents()) {
            var h = items.read(it);
            if (h.isPresent() && h.get().weapon().id().equals(weaponId) && h.get().isForm(AURA)) return true;
        }
        return false;
    }

    private void input(Player p, String kind) {
        leek(p).ifPresent(h -> {
            for (Handler handler : handlers.getOrDefault(h.form().id() + ":" + kind, java.util.List.of())) {
                handler.accept(p, p.isSneaking());
            }
        });
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        Player p = event.getPlayer();
        if (leek(p).isEmpty()) return;
        event.setCancelled(true);   // F never moves the leek: it is the mode key
        long now = System.currentTimeMillis();
        if (channel.containsKey(p.getUniqueId())) return;
        Long cd = cooldown.get(p.getUniqueId());
        if (cd != null && now < cd) {
            p.sendActionBar(net.kyori.adventure.text.Component.text("Mode switch: " + ((cd - now) / 1000 + 1) + " s",
                    net.kyori.adventure.text.format.TextColor.color(0x39C5BB)));
            return;
        }
        channel.put(p.getUniqueId(), 0);
        p.getWorld().playSound(p.getLocation(), "block.beacon.ambient", 0.8f, 1.6f);
    }

    @EventHandler(ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        if (items.read(event.getItem()).map(h -> h.weapon().id().equals(weaponId)).orElse(false)) event.setCancelled(true);
    }

    private void tick() {
        if (channel.isEmpty()) return;
        for (var it = channel.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            Player p = Bukkit.getPlayer(e.getKey());
            var held = p == null ? Optional.<WeaponItems.Held>empty() : leek(p);
            if (held.isEmpty()) {   // put it away mid-channel: cancelled
                it.remove();
                continue;
            }
            int t = e.getValue() + 1;
            e.setValue(t);
            Vector c = p.getLocation().add(0, 1, 0).toVector();
            if (t % 2 == 0) {   // the glow builds: more and brighter pixels as it goes
                int n = 2 + t * 10 / Math.max(1, s.channelTicks());
                fx.dust(p.getWorld(), c, n, 0.6, t * 2 > s.channelTicks() ? DuckyFx.TEAL_HI : DuckyFx.TEAL_DK, 0.9f);
                if (t % 6 == 0) fx.chunks(p.getWorld(), c, 2 + t / 6, 0.5, 0.6, 0.06, 0.3, 1.5);
            }
            if (t >= s.channelTicks()) {
                it.remove();
                switchMode(p, held.get());
            }
        }
    }

    /** The flash and the switch. */
    void switchMode(Player p, WeaponItems.Held held) {
        String next = held.isForm(LEEK) ? AURA : LEEK;
        ItemStack stack = p.getInventory().getItemInMainHand();
        held.weapon().form(next).ifPresent(f -> items.setForm(stack, f));
        p.getInventory().setItemInMainHand(stack);
        cooldown.put(p.getUniqueId(), System.currentTimeMillis() + s.cooldownMs());
        Vector c = p.getLocation().add(0, 1, 0).toVector();
        fx.chunks(p.getWorld(), c, 18, 0.6, 4, 0.11, 0.35, -4);   // light-blue flash: a hard burst, no glow
        fx.dust(p.getWorld(), c, 16, 0.8, DuckyFx.WHITE, 1.3f);
        p.getWorld().playSound(p.getLocation(), "block.amethyst_block.resonate", 1f, 1.8f);
        p.getWorld().playSound(p.getLocation(), "entity.player.levelup", 0.4f, 2f);
        p.sendActionBar(net.kyori.adventure.text.Component.text(next.equals(AURA) ? "Aura Mode" : "Leek Mode",
                net.kyori.adventure.text.format.TextColor.color(0x39C5BB)));
        plugin.getLogger().info("[ducky] " + p.getName() + " -> " + next + " mode");
        modeListeners.forEach(l -> l.accept(p, next));
    }

    public void forget(UUID id) {
        channel.remove(id);
    }
}
