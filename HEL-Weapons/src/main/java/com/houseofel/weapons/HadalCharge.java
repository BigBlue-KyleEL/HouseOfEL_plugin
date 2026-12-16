package com.houseofel.weapons;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * How charged he is, above the hotbar: two chain links and an anchor, see-through at first, turning solid from left to
 * right (Kyle 2026-12-16: "initially they are a bit transparent then ... become opaque right as they charge"). Java: a
 * font in the weapons pack (hel_weapons:hadal; port_spike_packs.hadal_charge_font). Bedrock has no such font: squares.
 */
final class HadalCharge {
    /** Steps of filling a mark; must match the font (FILL there). Step FILL + 1 = the bright "all full" look. */
    static final int FILL = 8;
    static final char CHAIN = '\uE100', ANCHOR = '\uE120';

    private final PlatformService platforms;
    private final Map<UUID, int[]> shown = new HashMap<>();   // {code, ticks since sent}

    HadalCharge(PlatformService platforms) {
        this.platforms = platforms;
    }

    /** @param marks 0..3 */
    void show(Player p, double marks) {
        int code = (int) Math.round(Math.max(0, Math.min(3, marks)) * FILL);
        int[] was = shown.get(p.getUniqueId());
        if (was != null && was[0] == code && ++was[1] < 15) return;
        shown.put(p.getUniqueId(), new int[]{code, 0});
        p.sendActionBar(platforms.isBedrock(p) ? squares(code) : icons(code));
    }

    static Component icons(int code) {
        StringBuilder t = new StringBuilder();
        for (int i = 0; i < 3; i++) {
            int f = code >= 3 * FILL ? FILL + 1 : Math.max(0, Math.min(FILL, code - i * FILL));
            t.append((char) ((i == 2 ? ANCHOR : CHAIN) + f));
        }
        return Component.text(t.toString(), NamedTextColor.WHITE).font(Key.key("hel_weapons", "hadal")).shadowColor(ShadowColor.none());
    }

    private static Component squares(int code) {
        int n = code / FILL;
        return Component.text("\u25A0 ".repeat(n) + "\u25A1 ".repeat(3 - n), TextColor.color(n == 3 ? 0xD6F0EC : 0x4696DC));
    }

    void hide(Player p) {
        if (shown.remove(p.getUniqueId()) != null) p.sendActionBar(Component.empty());
    }
}
