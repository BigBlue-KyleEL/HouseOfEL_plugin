package com.houseofel.weapons;

import com.houseofel.weapons.engine.Grip;
import com.houseofel.weapons.engine.LeekClip;
import com.houseofel.weapons.engine.SkillDefinition;
import com.houseofel.weapons.engine.SkillTag;
import com.houseofel.weapons.fx.LeekFx;
import com.houseofel.weapons.fx.ScytheFx;
import org.bukkit.Bukkit;
import io.papermc.paper.event.player.PlayerStopUsingItemEvent;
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

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * ducky's <b>Electric Angel's Blessing</b> (kit Kyle + ducky 2026-10-11, V2 with its own model, clips and effects 2026-12-24). Two states, Leek Mode and Aura Mode, swapped on the <b>F</b> (swap-hand) key with
 * his channel: the glow builds for 1.5 s, then a light-blue flash and the switch; 10 s cooldown. The state lives on the
 * item (its form), so Aura Mode is "equipped": it counts while the leek in Aura form is anywhere in his inventory.
 * <p>
 * Input dispatch: left click / right click with the leek come here (CombatListener.ROUTES) and go to whichever skill
 * plugs into that mode + input (Note Bullets, Leek Pearl, the All Might Chop). No melee in either mode.
 */
public final class DuckyLeek implements Listener {
    public static final SkillDefinition DEFINITION = new SkillDefinition("leek_modes", "Leek / Aura Mode", java.util.Set.of(SkillTag.UTILITY));
    public static final String LEEK = "leek", AURA = "aura";
    /** What a leek made before 2027-01-01 still says; that line becomes today's. */
    static final String OLD_TAGLINE = "Mi-Ku: thirty-nine, always.";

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
    private final LeekFx fx;
    private final LeekPose pose;
    private final String weaponId;
    private final Map<UUID, Long> cooldown = new HashMap<>();
    private final Map<UUID, Integer> channel = new HashMap<>();
    /** What the running channel has drawn, in case it is broken off. */
    private final Map<UUID, java.util.List<ScytheFx.Drawn>> drawn = new HashMap<>();
    /** What the last switch is still drawing: the flash, the wings. */
    private final Map<UUID, java.util.List<ScytheFx.Drawn>> flash = new HashMap<>();
    /** Came back from Return to 39 s Ago with the right button down: it does nothing until he lets go. */
    private final Map<UUID, Grip> grips = new HashMap<>();
    /** mode + input ("leek:swing", "leek:use", "aura:use", ...) -> handler. */
    private final Map<String, java.util.List<Handler>> handlers = new HashMap<>();
    private final java.util.List<BiConsumer<Player, String>> modeListeners = new java.util.ArrayList<>();

    public DuckyLeek(Plugin plugin, Settings settings, WeaponItems items, LeekFx fx, LeekPose pose, String weaponId) {
        this.plugin = plugin;
        this.s = settings;
        this.items = items;
        this.fx = fx;
        this.pose = pose;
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

    /** His right button is still the one he held when he was put back: nothing in Leek Mode may take it for a shot. */
    public boolean gripped(Player p) {
        return grips.containsKey(p.getUniqueId());
    }

    @EventHandler
    public void onLetGo(PlayerStopUsingItemEvent event) {
        Grip g = grips.get(event.getPlayer().getUniqueId());
        if (g != null) g.released();
    }

    private void input(Player p, String kind) {
        if (kind.equals("use") && gripped(p)) return;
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
        channelLook(p, leek(p).get().isForm(LEEK));
        p.getWorld().playSound(p.getLocation(), "block.beacon.ambient", 0.8f, 1.6f);
    }

    @EventHandler(ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        if (items.read(event.getItem()).map(h -> h.weapon().id().equals(weaponId)).orElse(false)) event.setCancelled(true);
    }

    private void tick() {
        // a leek out of a chest may still have the look it had before V2, or its old words
        if (Bukkit.getCurrentTick() % 20 == 0) for (Player p : Bukkit.getOnlinePlayers()) {
            if (leek(p).isPresent()) items.refreshLooks(p.getInventory());
            if (!p.isHandRaised() && !channel.containsKey(p.getUniqueId())) items.replaceTagline(p.getInventory(), weaponId, OLD_TAGLINE);
        }
        grips.entrySet().removeIf(e -> {
            Player p = Bukkit.getPlayer(e.getKey());
            return p == null || e.getValue().tick(p.isHandRaised());
        });
        if (channel.isEmpty()) return;
        for (var it = channel.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            Player p = Bukkit.getPlayer(e.getKey());
            var held = p == null ? Optional.<WeaponItems.Held>empty() : leek(p);
            if (held.isEmpty()) {   // put it away mid-channel: cancelled
                it.remove();
                breakOff(e.getKey(), p);
                continue;
            }
            int t = e.getValue() + 1;
            e.setValue(t);
            double prog = t / (double) Math.max(1, s.channelTicks());
            if (t % 5 == 0) p.getWorld().playSound(p.getLocation(), "block.note_block.chime", 0.6f, (float) (0.7 + prog * 1.2));
            if (t >= s.channelTicks()) {
                it.remove();
                switchMode(p, held.get());
            }
        }
    }

    /** The first 40 ticks of the film: the stave winds up round him, or the leek blows and goes dark. */
    void channelLook(Player p, boolean toAura) {
        // in the Chop he keeps holding up the giant one until the switch ends it: his own beside it would be a second leek
        LeekClip now = pose.playing(p);
        if (now != LeekClip.CHOP_STANCE && now != LeekClip.CHOP_SWING) pose.play(p, toAura ? LeekClip.TO_AURA : LeekClip.TO_LEEK);
        drawn.put(p.getUniqueId(), fx.on(p, toAura ? "leek_up1" : "leek_down1", false));
    }

    /** The flash and what follows. */
    void switchLook(Player p, boolean toAura) {
        java.util.List<ScytheFx.Drawn> d = drawn.remove(p.getUniqueId());
        if (d != null) d.forEach(ScytheFx.Drawn::end);
        pose.itemChanged(p);
        java.util.List<ScytheFx.Drawn> now = new java.util.ArrayList<>(fx.on(p, toAura ? "leek_up2" : "leek_down2", false));
        if (toAura) now.addAll(fx.on(p, "leek_wings", true));
        flash.put(p.getUniqueId(), now);
    }

    private void breakOff(UUID id, Player p) {
        java.util.List<ScytheFx.Drawn> d = drawn.remove(id);
        if (d != null) d.forEach(ScytheFx.Drawn::end);
        if (p != null && (pose.playing(p) == LeekClip.TO_AURA || pose.playing(p) == LeekClip.TO_LEEK)) pose.stop(p, null);
    }

    /** The flash and the switch. */
    void switchMode(Player p, WeaponItems.Held held) {
        String next = held.isForm(LEEK) ? AURA : LEEK;
        ItemStack stack = p.getInventory().getItemInMainHand();
        held.weapon().form(next).ifPresent(f -> items.setForm(stack, f));
        p.getInventory().setItemInMainHand(stack);
        cooldown.put(p.getUniqueId(), System.currentTimeMillis() + s.cooldownMs());
        switchLook(p, next.equals(AURA));
        p.getWorld().playSound(p.getLocation(), "block.amethyst_block.resonate", 1f, 1.8f);
        p.getWorld().playSound(p.getLocation(), "entity.player.levelup", 0.4f, 2f);
        p.sendActionBar(net.kyori.adventure.text.Component.text(next.equals(AURA) ? "Aura Mode" : "Leek Mode",
                net.kyori.adventure.text.format.TextColor.color(0x39C5BB)));
        plugin.getLogger().info("[ducky] " + p.getName() + " -> " + next + " mode");
        modeListeners.forEach(l -> l.accept(p, next));
    }

    /**
     * Return to 39 s Ago has caught him (ducky 2027-01-01: "I want to be able to fly away ... the instant I get revived"): every
     * Aura leek he carries is a Leek again, at once. No channel, flash, sound or words of its own: those are the return's. A
     * switch he was channelling is off, what the last one still draws is gone, the next one waits its normal cooldown.
     */
    void backInLeek(Player p) {
        UUID id = p.getUniqueId();
        if (channel.remove(id) != null) breakOff(id, p);
        java.util.List<ScytheFx.Drawn> d = flash.remove(id);
        if (d != null) d.forEach(ScytheFx.Drawn::end);
        int n = toLeek(p.getInventory());
        ItemStack cursor = p.getItemOnCursor();
        if (toLeek(cursor)) {                                 // he was just moving it about
            p.setItemOnCursor(cursor);
            n++;
        }
        var open = p.getOpenInventory().getTopInventory();
        if (open.getType() == org.bukkit.event.inventory.InventoryType.CRAFTING) n += toLeek(open);   // his own 2 x 2 squares
        cooldown.put(id, System.currentTimeMillis() + s.cooldownMs());
        if (p.isHandRaised()) grips.put(id, new Grip(fx.bedrock().test(p)));
        plugin.getLogger().info("[ducky] " + p.getName() + " -> leek mode (returned, " + n + " leek" + (n == 1 ? "" : "s") + ")");
        modeListeners.forEach(l -> l.accept(p, LEEK));
    }

    private int toLeek(org.bukkit.inventory.Inventory inv) {
        int n = 0;
        ItemStack[] all = inv.getContents();
        for (int i = 0; i < all.length; i++) {
            if (!toLeek(all[i])) continue;
            inv.setItem(i, all[i]);
            n++;
        }
        return n;
    }

    /** @return whether it was an Aura leek. */
    private boolean toLeek(ItemStack stack) {
        var h = items.read(stack).filter(x -> x.weapon().id().equals(weaponId) && x.isForm(AURA));
        h.flatMap(x -> x.weapon().form(LEEK)).ifPresent(f -> items.setForm(stack, f));
        return h.isPresent();
    }

    /** For the checks: the switch key, and whether it has to wait. */
    boolean beginSwitch(Player p) {
        cooldown.remove(p.getUniqueId());
        onSwap(new PlayerSwapHandItemsEvent(p, p.getInventory().getItemInMainHand(), p.getInventory().getItemInOffHand()));
        return channel.containsKey(p.getUniqueId());
    }

    boolean cooling(Player p) {
        return cooldown.getOrDefault(p.getUniqueId(), 0L) > System.currentTimeMillis();
    }

    /** How far his mode-switch channel is (0..1), or -1 when he isn't channelling (the aura draws the channel). */
    public double channelProgress(UUID id) {
        Integer t = channel.get(id);
        return t == null ? -1 : Math.min(1.0, t / (double) Math.max(1, s.channelTicks()));
    }

    public void forget(UUID id) {
        flash.remove(id);
        grips.remove(id);
        if (channel.remove(id) != null) breakOff(id, Bukkit.getPlayer(id));
    }
}
