package com.houseofel.weapons;

import com.sun.net.httpserver.HttpServer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import java.util.concurrent.Executors;

/**
 * Sends the House of EL weapons Java resource pack (scythe models, slashes, smear) to Java players on join, stacked on
 * top of the server's main pack. The pack is served from {@code java-pack.url}, or - when that is empty - by a tiny
 * built-in web server on {@code java-pack.self-host.port}. Bedrock players are skipped (a Java pack kicks them).
 */
public final class JavaPackService implements Listener {
    private static final UUID PACK_ID = UUID.nameUUIDFromBytes("houseofel:weapons-java-pack".getBytes(StandardCharsets.UTF_8));

    private final Plugin plugin;
    private final PlatformService platforms;
    private final boolean enabled;
    private final Path file;
    private final String prompt;
    private final boolean required;
    private String url;
    private byte[] sha1;
    private HttpServer server;

    public JavaPackService(Plugin plugin, PlatformService platforms, ConfigurationSection c) {
        this.plugin = plugin;
        this.platforms = platforms;
        this.enabled = c == null || c.getBoolean("enabled", true);
        this.file = plugin.getDataFolder().toPath().resolve(c == null ? "packs/HEL-Weapons-Java.zip" : c.getString("file", "packs/HEL-Weapons-Java.zip"));
        this.prompt = c == null ? "" : c.getString("prompt", "");
        this.required = c != null && c.getBoolean("required", false);
        this.url = c == null ? "" : c.getString("url", "");
        if (!enabled) return;
        if (!Files.isRegularFile(file)) {
            plugin.getLogger().warning("[pack] " + file + " is missing: Java players get no weapon pack");
            return;
        }
        try {
            sha1 = sha1(file);
        } catch (IOException e) {
            plugin.getLogger().warning("[pack] cannot read " + file + ": " + e);
            return;
        }
        if (url.isBlank() && c != null && c.getBoolean("self-host.enabled", true)) {
            int port = c.getInt("self-host.port", 8767);
            String host = c.getString("self-host.public-host", "");
            if (host.isBlank()) host = plugin.getServer().getIp().isBlank() ? "localhost" : plugin.getServer().getIp();
            String name = file.getFileName().toString();
            try {
                server = HttpServer.create(new InetSocketAddress(port), 0);
                server.createContext("/" + name, ex -> {
                    byte[] body = Files.readAllBytes(file);
                    ex.getResponseHeaders().add("Content-Type", "application/zip");
                    ex.sendResponseHeaders(200, body.length);
                    try (OutputStream out = ex.getResponseBody()) {
                        out.write(body);
                    }
                });
                server.setExecutor(Executors.newSingleThreadExecutor(r -> new Thread(r, "HEL-Weapons-pack")));
                server.start();
                url = "http://" + host + ":" + port + "/" + name;
            } catch (IOException e) {
                plugin.getLogger().warning("[pack] could not serve the pack on port " + port + ": " + e);
            }
        }
        plugin.getLogger().info("[pack] Java weapon pack " + HexFormat.of().formatHex(sha1) + " at " + url);
    }

    public void stop() {
        if (server != null) server.stop(0);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        send(event.getPlayer());
    }

    /**
     * Another plugin replacing the player's packs (e.g. the spike's /spike pack, which uses setResourcePack) makes the
     * client drop ours: it reports DISCARDED for our pack. Put it back on top a moment later (Kyle 2026-11-05: the
     * scythe showed as the magenta/black missing texture after /spike pack).
     */
    @EventHandler
    public void onPackStatus(org.bukkit.event.player.PlayerResourcePackStatusEvent event) {
        if (!PACK_ID.equals(event.getID())
                || event.getStatus() != org.bukkit.event.player.PlayerResourcePackStatusEvent.Status.DISCARDED) return;
        Player p = event.getPlayer();
        plugin.getLogger().info("[pack] " + p.getName() + "'s client dropped the weapon pack (another pack replaced it); re-sending");
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) send(p);
        }, 40L);
    }

    public void send(Player p) {
        if (!enabled || sha1 == null || url.isBlank() || platforms.isBedrock(p)) return;
        p.addResourcePack(PACK_ID, url, sha1, prompt.isBlank() ? null : prompt, required);
    }

    private static byte[] sha1(Path f) throws IOException {
        try {
            return MessageDigest.getInstance("SHA-1").digest(Files.readAllBytes(f));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
