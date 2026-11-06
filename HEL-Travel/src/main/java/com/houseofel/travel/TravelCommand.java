package com.houseofel.travel;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * /heltravel (or /hel travel on a HEL-Core with the sub-command registry):
 * test &lt;x&gt; &lt;y&gt; &lt;z&gt; [world] — plays the swoop to a spot without a waystone (~ works); status; reload.
 * All need houseofel.admin.
 */
final class TravelCommand implements TabExecutor {
    static final String PERMISSION = "houseofel.admin";
    private final HELTravel plugin;
    private final TravelService service;

    TravelCommand(HELTravel plugin, TravelService service) {
        this.plugin = plugin;
        this.service = service;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            sender.sendMessage("You don't have permission to use this command.");
            return true;
        }
        String base = label.equalsIgnoreCase("hel") ? "/hel travel" : "/" + label;
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "test" -> test(sender, args, base);
            case "status" -> {
                sender.sendMessage("Waystone travel: " + (service.settings().enabled() ? "enabled" : "DISABLED")
                        + ", " + service.all().size() + " in flight.");
                for (TravelService.Swoop s : service.all()) {
                    sender.sendMessage(" - " + s.player.getName() + ": " + s.state.name().toLowerCase(Locale.ROOT)
                            + (s.plan != null ? " " + s.plan.mode() + " leg " + (s.legIndex + 1) + "/"
                            + s.plan.legs().size() : "") + " -> " + TravelService.describe(s.destination));
                }
            }
            case "reload" -> {
                plugin.reloadSettings();
                sender.sendMessage("HEL-Travel config reloaded (" + (service.settings().enabled() ? "enabled"
                        : "disabled") + ").");
            }
            default -> sender.sendMessage("Usage: " + base + " test <x> <y> <z> [world] | status | reload");
        }
        return true;
    }

    private void test(CommandSender sender, String[] args, String base) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Only a player can preview the swoop.");
            return;
        }
        if (args.length < 4) {
            sender.sendMessage("Usage: " + base + " test <x> <y> <z> [world]");
            return;
        }
        World w = args.length >= 5 ? Bukkit.getWorld(args[4]) : p.getWorld();
        if (w == null) {
            sender.sendMessage("No world called '" + args[4] + "'.");
            return;
        }
        Location here = p.getLocation();
        Double x = coord(args[1], here.getX()), y = coord(args[2], here.getY()), z = coord(args[3], here.getZ());
        if (x == null || y == null || z == null) {
            sender.sendMessage("Coordinates must be numbers (or ~).");
            return;
        }
        if (service.travelling(p.getUniqueId())) {
            sender.sendMessage("You are already mid-swoop.");
            return;
        }
        Location dest = new Location(w, x, y, z, here.getYaw(), here.getPitch());
        if (service.start(p, dest, true) == null) sender.sendMessage("Could not start the swoop.");
    }

    private static Double coord(String s, double here) {
        try {
            if (s.startsWith("~")) return here + (s.length() == 1 ? 0 : Double.parseDouble(s.substring(1)));
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission(PERMISSION)) return List.of();
        List<String> out = new ArrayList<>();
        if (args.length <= 1) {
            String pre = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
            for (String s : List.of("test", "status", "reload")) if (s.startsWith(pre)) out.add(s);
        } else if (args[0].equalsIgnoreCase("test") && args.length <= 4) {
            out.add("~");
        } else if (args[0].equalsIgnoreCase("test") && args.length == 5) {
            for (World w : Bukkit.getWorlds()) out.add(w.getName());
        }
        return out;
    }
}
