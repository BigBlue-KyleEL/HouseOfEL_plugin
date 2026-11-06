package com.houseofel.weapons;

import com.houseofel.weapons.engine.WeaponSettings;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.floodgate.api.FloodgateApi;
import org.geysermc.floodgate.api.player.FloodgatePlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bedrock's Pact ally picker (Kyle 2026-11-06: a pop-up menu; she plays on a tablet). Sneak + tap with the scythe in
 * hand opens a Floodgate form (same pattern as HEL-Builder's BedrockJobForm): the current ally, one button per other
 * online player, and "Remove Pact" when bound. Java holders have no menu (their sneak + click is unchanged).
 * <p>
 * Only loaded when a Bedrock player taps, so the server never needs Floodgate's form classes otherwise.
 */
public final class PactMenu {
    private final Plugin plugin;
    private final WeaponSettings settings;
    private final PactService pact;
    /** Last open per player (pact.menu-cooldown-ms), and who has a menu up right now. */
    private final Map<UUID, Long> lastOpen = new ConcurrentHashMap<>();
    private final Map<UUID, Long> openSince = new ConcurrentHashMap<>();
    /** A menu that never reported back (closed by the client without a response) stops blocking after this long. */
    private static final long OPEN_TIMEOUT_MS = 60_000;

    public PactMenu(Plugin plugin, WeaponSettings settings, PactService pact) {
        this.plugin = plugin;
        this.settings = settings;
        this.pact = pact;
    }

    /** A sneaking Bedrock tap with the scythe (already debounced). @return true when the menu opened */
    public boolean tap(Player holder, long now) {
        Long last = lastOpen.get(holder.getUniqueId());
        if (last != null && now - last < settings.pactMenuCooldownMs) return false;
        Long open = openSince.get(holder.getUniqueId());
        if (open != null && now - open < OPEN_TIMEOUT_MS) return false;   // one menu at a time
        lastOpen.put(holder.getUniqueId(), now);
        openSince.put(holder.getUniqueId(), now);
        open(holder);
        return true;
    }

    private void open(Player holder) {
        UUID bound = pact.bound(holder).orElse(null);
        boolean eclipse = pact.eclipseHeld(holder);
        List<Player> others = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.equals(holder) && !p.hasMetadata("NPC")) others.add(p);
        }
        others.sort((a, b) -> a.getName().compareToIgnoreCase(b.getName()));

        List<String> lines = new ArrayList<>();
        lines.add("Your Pact shields one ally: they take " + pct(settings.pactSingleShare)
                + " less damage, and you take half of what they are spared.");
        lines.add("");
        lines.add("Current ally: " + (bound == null ? "nobody" : PactService.nameOf(bound)
                + (Bukkit.getPlayer(bound) == null ? " (offline)" : "")));
        if (eclipse) {
            lines.add("");
            lines.add("Eclipse Form: everyone " + (settings.pactRange > 0 ? "within " + (int) settings.pactRange
                    + " blocks" : "in this world") + " is covered right now.");
        }
        if (others.isEmpty()) {
            lines.add("");
            lines.add("Nobody else is online right now.");
        } else {
            lines.add("");
            lines.add("Pick who to shield:");
        }

        SimpleForm.Builder form = SimpleForm.builder().title("Pact").content(String.join("\n", lines));
        List<UUID> choices = new ArrayList<>();
        for (Player p : others) {
            form.button(p.getUniqueId().equals(bound) ? p.getName() + " (current)" : p.getName());
            choices.add(p.getUniqueId());
        }
        boolean canRemove = bound != null;
        if (canRemove) form.button("Remove Pact");
        if (others.isEmpty() && !canRemove) form.button("Close");

        form.validResultHandler(response -> onMain(holder, () -> {
            int i = response.clickedButtonId();
            if (i >= 0 && i < choices.size()) {
                UUID pick = choices.get(i);
                if (Bukkit.getPlayer(pick) == null) {
                    holder.sendMessage("That player just left.");
                } else if (!pact.bind(holder, pick, "menu") && pick.equals(pact.bound(holder).orElse(null))) {
                    holder.sendMessage(PactService.nameOf(pick) + " is already your Pact ally.");
                }
            } else if (canRemove && i == choices.size()) {
                pact.bind(holder, null, "menu");
            }
        }));
        form.closedOrInvalidResultHandler(() -> openSince.remove(holder.getUniqueId()));
        FloodgatePlayer fp = FloodgateApi.getInstance().getPlayer(holder.getUniqueId());
        if (fp == null) {
            openSince.remove(holder.getUniqueId());
            return;
        }
        fp.sendForm(form.build());
        plugin.getLogger().info("[pact] menu opened for " + holder.getName());
    }

    private void onMain(Player player, Runnable action) {
        openSince.remove(player.getUniqueId());
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) action.run();
        });
    }

    public void forget(UUID player) {
        lastOpen.remove(player);
        openSince.remove(player);
    }

    private static String pct(double share) {
        return Math.round(share * 100) + "%";
    }
}
