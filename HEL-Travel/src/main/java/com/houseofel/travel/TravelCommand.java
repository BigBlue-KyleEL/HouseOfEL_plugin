package com.houseofel.travel;

import com.houseofel.travel.logic.PendingTeleports;
import com.houseofel.travel.logic.TravelSettings;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * /heltravel (or /hel travel on a HEL-Core with the sub-command registry): status | reload.
 * Players need houseofel.admin. The console and RCON always may: they cannot hold a LuckPerms node, and a
 * {@code default: false} node is not granted to them either. For the same reason plugin.yml puts no
 * {@code permission:} on the command itself: Paper hides a command whose permission the sender lacks, which is why
 * the console used to get "Unknown command" for /heltravel.
 */
final class TravelCommand implements TabExecutor {
    static final String PERMISSION = "houseofel.admin";
    private final HELTravel plugin;
    private final GtpBridge bridge;

    TravelCommand(HELTravel plugin, GtpBridge bridge) {
        this.plugin = plugin;
        this.bridge = bridge;
    }

    static boolean allowed(CommandSender sender) {
        return !(sender instanceof Player) || sender.hasPermission(PERMISSION);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!allowed(sender)) {
            sender.sendMessage("You don't have permission to use this command.");
            return true;
        }
        String base = label.equalsIgnoreCase("hel") ? "/hel travel" : "/" + label;
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "status" -> status(sender);
            case "reload" -> {
                plugin.reloadSettings();
                TravelSettings s = bridge.settings();
                sender.sendMessage("HEL-Travel config reloaded: GTP bridge " + (s.enabled() ? "on" : "OFF")
                        + ", ack timeout " + s.ackTimeoutTicks() + " ticks, debug logging "
                        + (s.debugLogging() ? "on" : "off") + ".");
            }
            default -> sender.sendMessage("Usage: " + base + " status | reload");
        }
        return true;
    }

    private void status(CommandSender sender) {
        TravelSettings s = bridge.settings();
        sender.sendMessage("GTP bridge: " + (s.enabled() ? "on" : "OFF") + ", ack timeout " + s.ackTimeoutTicks()
                + " ticks, " + bridge.pending().size() + " waystone trip(s) waiting for an ack.");
        for (PendingTeleports.Entry<Location> e : bridge.pending().all()) {
            Player p = Bukkit.getPlayer(e.player());
            sender.sendMessage(" - #" + e.id() + " " + (p != null ? p.getName() : e.player()) + " -> "
                    + GtpBridge.describe(e.target()));
        }
        List<String> gtp = new ArrayList<>(), plain = new ArrayList<>(), bedrock = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (bridge.bedrock().isBedrock(p.getUniqueId())) bedrock.add(p.getName());
            else if (GtpBridge.hasGtp(p)) gtp.add(p.getName());
            else plain.add(p.getName());
        }
        sender.sendMessage("Online with GTP: " + list(gtp) + " | Java without GTP: " + list(plain)
                + " | Bedrock: " + list(bedrock));
    }

    private static String list(List<String> names) {
        return names.isEmpty() ? "-" : String.join(", ", names);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!allowed(sender) || args.length > 1) return List.of();
        String pre = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String s : List.of("status", "reload")) if (s.startsWith(pre)) out.add(s);
        return out;
    }
}
