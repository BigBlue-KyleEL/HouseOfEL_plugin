package com.houseofel.core;

import com.houseofel.common.net.GuiConstants;
import com.houseofel.core.border.RectBorderMath;
import com.houseofel.core.border.RectBorderService;
import com.houseofel.core.flymining.BedrockFlyMiningService;
import com.houseofel.core.gui.GuiCapabilityService;
import com.houseofel.core.gui.ScreenService;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class HELCore extends JavaPlugin {

    private static final String HEL_PERMISSION = "houseofel.hel.use";

    private GuiCapabilityService capabilityService;
    private ScreenService screenService;
    private RectBorderService rectBorderService;
    private BedrockFlyMiningService flyMiningService;
    /** /hel sub-commands owned by other modules (e.g. HEL-Weapons' "weapon"). */
    private final Map<String, TabExecutor> subcommands = new ConcurrentHashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        int minSchema = getConfig().getInt("minimum-schema-version", GuiConstants.SCHEMA_VERSION);

        getLogger().info("Plugin speaks schema v" + GuiConstants.SCHEMA_VERSION
                + ", requires v" + minSchema + " minimum.");

        if (minSchema > GuiConstants.SCHEMA_VERSION) {
            getLogger().severe("minimum-schema-version (" + minSchema
                    + ") exceeds this build's SCHEMA_VERSION ("
                    + GuiConstants.SCHEMA_VERSION + "). No client can join. Disabling.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        capabilityService = new GuiCapabilityService(minSchema, getLogger());
        screenService = new ScreenService(this, getLogger());

        var messenger = getServer().getMessenger();

        // Handshake (C2S)
        messenger.registerIncomingPluginChannel(
                this, GuiConstants.HANDSHAKE_CHANNEL, capabilityService);

        // Screen payloads — outgoing (S2C)
        messenger.registerOutgoingPluginChannel(this, GuiConstants.OPEN_SCREEN_CHANNEL);
        messenger.registerOutgoingPluginChannel(this, GuiConstants.CLOSE_SCREEN_CHANNEL);
        messenger.registerOutgoingPluginChannel(this, GuiConstants.CHEST_PANEL_CHANNEL);

        // Screen payloads — incoming (C2S)
        messenger.registerIncomingPluginChannel(
                this, GuiConstants.DISPATCH_CHANNEL, screenService);
        messenger.registerIncomingPluginChannel(
                this, GuiConstants.SCREEN_CLOSED_CHANNEL, screenService);

        getServer().getPluginManager().registerEvents(capabilityService, this);
        getServer().getPluginManager().registerEvents(screenService, this);

        rectBorderService = new RectBorderService(this, getLogger());
        rectBorderService.load(getConfig().getConfigurationSection("rect-border"));
        getServer().getPluginManager().registerEvents(rectBorderService, this);
        rectBorderService.applyToOnline();

        flyMiningService = new BedrockFlyMiningService(this, getLogger(), HELCore::isBedrockPlayer);
        flyMiningService.load(getConfig().getConfigurationSection("bedrock-fly-mining"));
        getServer().getPluginManager().registerEvents(flyMiningService, this);
        flyMiningService.start();

        getLogger().info("HEL-Core enabled.");
    }

    @Override
    public void onDisable() {
        if (rectBorderService != null) rectBorderService.clearAll();
        if (flyMiningService != null) flyMiningService.clearAll();
        var messenger = getServer().getMessenger();
        messenger.unregisterIncomingPluginChannel(
                this, GuiConstants.HANDSHAKE_CHANNEL, capabilityService);
        messenger.unregisterOutgoingPluginChannel(this, GuiConstants.OPEN_SCREEN_CHANNEL);
        messenger.unregisterOutgoingPluginChannel(this, GuiConstants.CLOSE_SCREEN_CHANNEL);
        messenger.unregisterOutgoingPluginChannel(this, GuiConstants.CHEST_PANEL_CHANNEL);
        messenger.unregisterIncomingPluginChannel(
                this, GuiConstants.DISPATCH_CHANNEL, screenService);
        messenger.unregisterIncomingPluginChannel(
                this, GuiConstants.SCREEN_CLOSED_CHANNEL, screenService);
        getLogger().info("HEL-Core disabled.");
    }

    public GuiCapabilityService getCapabilityService() {
        return capabilityService;
    }

    public ScreenService getScreenService() {
        return screenService;
    }

    /** Lets other modules (Pathfinder's route checks) respect the rectangle border. */
    public RectBorderService getRectBorderService() {
        return rectBorderService;
    }

    /**
     * Lets another module own "/hel &lt;name&gt; ...". The executor gets the arguments after the name and does its
     * own permission checks (players still need houseofel.hel.use first; console/RCON always passes through).
     */
    public void registerSubcommand(String name, TabExecutor executor) {
        subcommands.put(name.toLowerCase(Locale.ROOT), executor);
    }

    public void unregisterSubcommand(String name) {
        subcommands.remove(name.toLowerCase(Locale.ROOT));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!command.getName().equalsIgnoreCase("hel")) return List.of();
        if (sender instanceof Player && !sender.hasPermission(HEL_PERMISSION)) return List.of();
        if (args.length <= 1) {
            String prefix = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            if ("border".startsWith(prefix)) out.add("border");
            for (String name : subcommands.keySet()) if (name.startsWith(prefix)) out.add(name);
            return out;
        }
        TabExecutor sub = subcommands.get(args[0].toLowerCase(Locale.ROOT));
        if (sub == null) return List.of();
        List<String> r = sub.onTabComplete(sender, command, alias, Arrays.copyOfRange(args, 1, args.length));
        return r == null ? List.of() : r;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("hel")) {
            TabExecutor sub = args.length > 0 ? subcommands.get(args[0].toLowerCase(Locale.ROOT)) : null;
            if (sub != null) {
                if (sender instanceof Player && !sender.hasPermission(HEL_PERMISSION)) {
                    sender.sendMessage("You don't have permission to use this command.");
                    return true;
                }
                return sub.onCommand(sender, command, label, Arrays.copyOfRange(args, 1, args.length));
            }
            boolean borderStatus = args.length > 0 && args[0].equalsIgnoreCase("border");
            // Console/RCON can't hold a LuckPerms node, so it may read the (read-only) border
            // status; players still need the node.
            boolean consoleBorder = borderStatus && !(sender instanceof Player);
            if (!consoleBorder && !sender.hasPermission(HEL_PERMISSION)) {
                sender.sendMessage("You don't have permission to use this command.");
                return true;
            }
            if (borderStatus) {
                sendBorderStatus(sender);
                return true;
            }
            sender.sendMessage("House of EL — systems online.");
            return true;
        }
        return false;
    }

    private void sendBorderStatus(CommandSender sender) {
        RectBorderService rb = rectBorderService;
        if (rb == null || !rb.isEnabled()) {
            sender.sendMessage("Rect border: disabled.");
            return;
        }
        RectBorderMath m = rb.math();
        sender.sendMessage("Rect border: enabled in '" + rb.worldName() + "'.");
        sender.sendMessage("Box: X " + fmt(m.minX()) + " to " + fmt(m.maxX())
                + ", Z " + fmt(m.minZ()) + " to " + fmt(m.maxZ()) + " (square side " + fmt(m.side()) + ").");
        if (!(sender instanceof Player p)) return;
        var border = rb.borderOf(p);
        if (border == null) {
            sender.sendMessage("Your border: none (you are not in '" + rb.worldName() + "').");
            return;
        }
        var c = border.getCenter();
        sender.sendMessage("Your square: center " + fmt(c.getX()) + ", " + fmt(c.getZ())
                + ", size " + fmt(border.getSize()) + ".");
    }

    /** Floodgate says Bedrock; false when Floodgate isn't installed/enabled or its API fails. */
    private static boolean isBedrockPlayer(Player player) {
        if (!org.bukkit.Bukkit.getPluginManager().isPluginEnabled("floodgate")) return false;
        try {
            return org.geysermc.floodgate.api.FloodgateApi.getInstance().isFloodgatePlayer(player.getUniqueId());
        } catch (Throwable t) {
            return false;
        }
    }

    private static String fmt(double v) {
        return v == Math.rint(v) ? Long.toString((long) v) : Double.toString(v);
    }
}
