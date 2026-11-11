package com.houseofel.quests;

import com.houseofel.quests.state.QuestProgress;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** {@code /hel quest reload | status <player> | reset <player> <quest>} (admin; console always allowed). */
final class QuestCommand implements TabExecutor {

    static final String ADMIN = "houseofel.quests.admin";

    private final HELQuests plugin;

    QuestCommand(HELQuests plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (sender instanceof Player && !sender.hasPermission(ADMIN)) {
            sender.sendMessage("You don't have permission to use this command.");
            return true;
        }
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload" -> reload(sender);
            case "status" -> {
                if (args.length != 2) { sender.sendMessage("Usage: /hel quest status <player>"); return true; }
                status(sender, args[1]);
            }
            case "reset" -> {
                if (args.length != 3) { sender.sendMessage("Usage: /hel quest reset <player> <quest>"); return true; }
                reset(sender, args[1], args[2]);
            }
            default -> sender.sendMessage("Usage: /hel quest reload | status <player> | reset <player> <quest>");
        }
        return true;
    }

    private void reload(CommandSender sender) {
        HELQuests.ReloadReport r = plugin.reload();
        sender.sendMessage("Quests reloaded: " + r.loaded() + " loaded, " + r.errors().size() + " rejected.");
        for (String e : r.errors()) sender.sendMessage("  REJECTED " + e);
        for (String w : r.warnings()) sender.sendMessage("  note: " + w);
    }

    private void status(CommandSender sender, String name) {
        Target t = resolve(sender, name);
        if (t == null) return;
        try {
            Map<String, QuestProgress> all = plugin.store().all(t.uuid());
            sender.sendMessage("Quests for " + t.name() + " (" + t.uuid() + "):");
            for (String id : plugin.book().quests().keySet()) {
                sender.sendMessage("  " + id + ": " + describe(all.getOrDefault(id, QuestProgress.NOT_STARTED)));
            }
            for (Map.Entry<String, QuestProgress> e : all.entrySet()) {
                if (plugin.book().quest(e.getKey()) == null) {
                    sender.sendMessage("  " + e.getKey() + " (no longer loaded): " + describe(e.getValue()));
                }
            }
        } catch (IOException e) {
            sender.sendMessage("Could not read quest state: " + e.getMessage());
        }
    }

    private void reset(CommandSender sender, String name, String questId) {
        Target t = resolve(sender, name);
        if (t == null) return;
        try {
            plugin.store().reset(t.uuid(), questId);
            sender.sendMessage("Reset quest '" + questId + "' for " + t.name() + " (now not started).");
        } catch (IOException e) {
            sender.sendMessage("Could not reset: " + e.getMessage());
        }
    }

    private static String describe(QuestProgress p) {
        return switch (p.status()) {
            case NOT_STARTED -> "not started";
            case ACTIVE -> "active, step " + (p.step() + 1);
            case COMPLETED -> "completed (reward not yet given)";
            case REWARD_CLAIMED -> "completed, reward claimed";
        };
    }

    private record Target(UUID uuid, String name) {}

    /** Online name, then a known offline name, then a raw UUID (works for Floodgate players too). */
    private static Target resolve(CommandSender sender, String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return new Target(online.getUniqueId(), online.getName());
        OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(name);
        if (cached != null) return new Target(cached.getUniqueId(), cached.getName());
        try {
            UUID uuid = UUID.fromString(name);
            return new Target(uuid, name);
        } catch (IllegalArgumentException ignored) {
            sender.sendMessage("No player called '" + name + "' has been seen on this server "
                    + "(Bedrock names usually start with a dot, e.g. .Name). A UUID also works.");
            return null;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (sender instanceof Player && !sender.hasPermission(ADMIN)) return List.of();
        List<String> out = new ArrayList<>();
        if (args.length <= 1) {
            String prefix = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
            for (String s : List.of("reload", "status", "reset")) if (s.startsWith(prefix)) out.add(s);
        } else if (args.length == 2 && !args[0].equalsIgnoreCase("reload")) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getName().toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))) out.add(p.getName());
            }
        } else if (args.length == 3 && args[0].equalsIgnoreCase("reset")) {
            for (String id : plugin.book().quests().keySet()) if (id.startsWith(args[2])) out.add(id);
        }
        return out;
    }
}
