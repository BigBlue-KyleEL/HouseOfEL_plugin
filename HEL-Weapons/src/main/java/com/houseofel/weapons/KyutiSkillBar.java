package com.houseofel.weapons;

import com.houseofel.weapons.engine.SkillSlot;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Her three skill buttons (Kyle 2026-12-14: "three drawn skill buttons on slots 7 / 8 / 9, the scythe's proven
 * route"): Clearing Wind = slot 7, Whirl = slot 8, Pinwheel Post = slot 9. The Bedrock pack draws the buttons (they
 * select those hotbar slots); with the staff in hand that switch is cancelled, so the staff stays in her hand, and
 * counts as a press. Java test input: the hotbar keys 7 / 8 / 9 with the staff in hand do exactly the same.
 * <p>
 * Each skill has its own cooldown (started only when the skill actually fired). A press during the cooldown shows the
 * seconds left on the action bar. The staff is kept out of slots 7-9 (a button that selects the slot she is on sends
 * nothing).
 */
public final class KyutiSkillBar implements Listener {
    private static final TextColor COLOR = TextColor.color(0x6ED6CE);
    public static final int BUTTONS = 3;

    public record Settings(boolean enabled, int[] slots, long debounceMs) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("enabled", true),
                    new int[]{c.getInt("clearing-wind-slot", 7), c.getInt("whirl-slot", 8), c.getInt("pinwheel-post-slot", 9)},
                    c.getLong("press-debounce-ms", 250));
        }
    }

    private final Kyuti kit;
    private final Settings s;
    private final String[] names = new String[BUTTONS];
    private final long[] cooldownMs = new long[BUTTONS];
    @SuppressWarnings("unchecked")
    private final Predicate<Player>[] handlers = new Predicate[BUTTONS];
    private final Map<UUID, long[]> readyAt = new HashMap<>();
    private final Map<UUID, SkillSlot.Debounce[]> debounce = new HashMap<>();
    private final long[] presses = new long[BUTTONS];

    public KyutiSkillBar(Kyuti kit, Settings settings) {
        this.kit = kit;
        this.s = settings;
        Bukkit.getScheduler().runTaskTimer(kit.plugin(), this::keepOutOfReserved, 20L, 10L);
    }

    /** Button {@code i} (0 = slot 7, 1 = slot 8, 2 = slot 9). The handler returns true when the skill fired. */
    public void bind(int i, String name, long cooldownMs, Predicate<Player> handler) {
        names[i] = name;
        this.cooldownMs[i] = cooldownMs;
        handlers[i] = handler;
    }

    public long remainingMs(Player p, int i) {
        long[] r = readyAt.get(p.getUniqueId());
        return r == null ? 0 : Math.max(0, r[i] - System.currentTimeMillis());
    }

    public String name(int i) {
        return names[i];
    }

    public boolean bound(int i) {
        return handlers[i] != null;
    }

    /** Presses button {@code i} as if tapped (also the self-test). @return true when the skill fired */
    public boolean press(Player p, int i) {
        if (handlers[i] == null) {
            p.sendActionBar(Component.text("Not built yet", COLOR));
            return false;
        }
        presses[i]++;
        long left = remainingMs(p, i);
        if (left > 0) {
            p.sendActionBar(Component.text(names[i] + ": " + ((left + 999) / 1000) + " s", COLOR));
            return false;
        }
        boolean fired = handlers[i].test(p);
        if (fired) readyAt.computeIfAbsent(p.getUniqueId(), k -> new long[BUTTONS])[i] = System.currentTimeMillis() + cooldownMs[i];
        kit.plugin().getLogger().info("[kyuti] " + p.getName() + " " + names[i] + (fired ? "" : " (nothing to do)"));
        return fired;
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onSlot(PlayerItemHeldEvent event) {
        if (!s.enabled()) return;
        Player p = event.getPlayer();
        if (!kit.isStaff(p.getInventory().getItem(event.getPreviousSlot()))) return;
        for (int i = 0; i < BUTTONS; i++) {
            // "bedrock" = true for both platforms: Java's hotbar keys 7-9 are her test input
            if (!SkillSlot.isPress(true, true, true, event.getPreviousSlot(), event.getNewSlot(), s.slots()[i])) continue;
            event.setCancelled(true);   // the staff stays in her hand
            SkillSlot.Debounce[] d = debounce.computeIfAbsent(p.getUniqueId(), k -> {
                SkillSlot.Debounce[] a = new SkillSlot.Debounce[BUTTONS];
                for (int j = 0; j < BUTTONS; j++) a[j] = new SkillSlot.Debounce();
                return a;
            });
            if (d[i].accept(System.currentTimeMillis(), s.debounceMs()) == null) return;   // same tap reported twice
            press(p, i);
            return;
        }
    }

    private Set<Integer> reserved() {
        Set<Integer> out = new HashSet<>();
        for (int slot : s.slots()) {
            int i = SkillSlot.toIndex(slot);
            if (i >= 0) out.add(i);
        }
        return out;
    }

    private void keepOutOfReserved() {
        if (!s.enabled()) return;
        Set<Integer> reserved = reserved();
        for (Player p : Bukkit.getOnlinePlayers()) {
            PlayerInventory inv = p.getInventory();
            int held = inv.getHeldItemSlot();
            if (!reserved.contains(held) || !kit.isStaff(inv.getItem(held))) continue;
            boolean[] empty = new boolean[9];
            for (int i = 0; i < 9; i++) {
                ItemStack it = inv.getItem(i);
                empty[i] = it == null || it.getType().isAir();
            }
            int target = SkillSlot.relocateTarget(empty, reserved);
            if (target < 0) continue;
            ItemStack staff = inv.getItem(held), other = inv.getItem(target);
            inv.setItem(target, staff);
            inv.setItem(held, other);
            inv.setHeldItemSlot(target);
            p.sendMessage(Component.text("Slots 7, 8 and 9 are your staff's skill buttons, so the staff moved to slot "
                    + (target + 1) + ".", COLOR));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        debounce.remove(event.getPlayer().getUniqueId());
    }

    public String describe() {
        return "presses " + presses[0] + " / " + presses[1] + " / " + presses[2];
    }
}
