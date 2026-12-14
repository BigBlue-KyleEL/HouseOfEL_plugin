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
            return new Settings((int) Math.round(c.getDouble("channel-seconds", 2.0) * 20), c.getLong("cooldown-ms", 10000));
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
            // round 2 (Kyle 2026-12-14: "channeling animation ... not enough"): the aura closes in on him (DuckyAura),
            // electric bolts crackle round him more and more often, sparks rise, the chime climbs
            double prog = t / (double) Math.max(1, s.channelTicks());
            java.util.concurrent.ThreadLocalRandom rnd = java.util.concurrent.ThreadLocalRandom.current();
            if (t % Math.max(1, 4 - (int) (prog * 3)) == 0) {
                double a = rnd.nextDouble(Math.PI * 2), r = rnd.nextDouble(0.9, 1.7);
                Vector at = c.clone().add(new Vector(Math.cos(a) * r, rnd.nextDouble(-0.8, 1.0), Math.sin(a) * r));
                fx.bolt(p.getWorld(), at, (float) rnd.nextDouble(360), (float) rnd.nextDouble(360), 0.6 + prog * 0.4);
            }
            if (t % 3 == 0) {
                fx.chunks(p.getWorld(), c.clone().add(new Vector(0, -0.9, 0)), 3 + (int) (prog * 6), 0.7, 0.8, 0.07, 0.6, 2.5);
                fx.dust(p.getWorld(), c, 2 + (int) (prog * 8), 0.7, prog > 0.5 ? DuckyFx.TEAL_HI : DuckyFx.TEAL, 0.9f);
            }
            if (t % 5 == 0) p.getWorld().playSound(p.getLocation(), "block.note_block.chime", 0.6f, (float) (0.7 + prog * 1.2));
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
        fx.chunks(p.getWorld(), c, 26, 0.6, 5, 0.12, 0.4, -4);   // light-blue flash: a hard burst, no glow
        fx.dust(p.getWorld(), c, 20, 0.9, DuckyFx.WHITE, 1.4f);
        fx.boltBurst(p.getWorld(), c, 8, 1.1, 1.0);                 // round 2: electric bolts flying out
        fx.ring(p.getWorld(), p.getLocation().toVector().add(new Vector(0, 0.1, 0)), 3.0);
        p.getWorld().playSound(p.getLocation(), "block.amethyst_block.resonate", 1f, 1.8f);
        p.getWorld().playSound(p.getLocation(), "entity.player.levelup", 0.4f, 2f);
        p.sendActionBar(net.kyori.adventure.text.Component.text(next.equals(AURA) ? "Aura Mode" : "Leek Mode",
                net.kyori.adventure.text.format.TextColor.color(0x39C5BB)));
        plugin.getLogger().info("[ducky] " + p.getName() + " -> " + next + " mode");
        modeListeners.forEach(l -> l.accept(p, next));
    }

    /** How far his mode-switch channel is (0..1), or -1 when he isn't channelling (the aura draws the channel). */
    public double channelProgress(UUID id) {
        Integer t = channel.get(id);
        return t == null ? -1 : Math.min(1.0, t / (double) Math.max(1, s.channelTicks()));
    }

    public void forget(UUID id) {
        channel.remove(id);
    }
}
