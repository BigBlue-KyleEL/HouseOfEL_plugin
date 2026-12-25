package com.houseofel.testplayers;

import com.destroystokyo.paper.event.server.ServerTickEndEvent;
import com.mojang.authlib.GameProfile;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.player.Input;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

import java.lang.reflect.Method;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * DEV ONLY: players that are really on the server (join, inventory, damage, death, logout) with nobody behind them, for
 * /hel weapon scythe-test and for measuring the tick time. Their connection swallows every packet and counts it.
 */
public final class TestPlayers extends JavaPlugin implements Listener {
    /** Packets sent to test players since the last "ticks" report, by kind. */
    private static final Map<String, Integer> SENT = new TreeMap<>();
    private double[] samples;
    private int taken;
    private CommandSender asked;

    static final class Nowhere extends Connection {
        Nowhere() {
            super(PacketFlow.SERVERBOUND);
            channel = new EmbeddedChannel(new ChannelInboundHandlerAdapter());
            address = new InetSocketAddress("127.0.0.1", 0);
        }

        @Override
        public <T extends PacketListener> void setupInboundProtocol(ProtocolInfo<T> info, T listener) {
            set(listener);
        }

        private void set(PacketListener listener) {
            try {
                var f = Connection.class.getDeclaredField("packetListener");
                f.setAccessible(true);
                f.set(this, listener);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public void setupOutboundProtocol(ProtocolInfo<?> info) {
        }

        @Override
        public void send(Packet<?> packet) {
            SENT.merge(packet.getClass().getSimpleName(), 1, Integer::sum);
        }

        @Override
        public void send(Packet<?> packet, ChannelFutureListener l) {
            send(packet);
            try {
                if (l != null) l.operationComplete(channel.newSucceededFuture());   // "sent": a kick waits for this
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public void send(Packet<?> packet, ChannelFutureListener l, boolean flush) {
            send(packet, l);
        }

        @Override
        public void flushChannel() {
        }

        @Override
        public void disconnect(net.minecraft.network.DisconnectionDetails details) {
            super.disconnect(details);
            channel.close();
            Bukkit.getScheduler().runTask(JavaPlugin.getPlugin(TestPlayers.class), this::handleDisconnection);   // the server never ticks us
        }

        @Override
        public void setReadOnly() {
        }
    }

    static final class Stand extends ServerPlayer {
        Stand(MinecraftServer server, ServerLevel level, GameProfile profile) {
            super(server, level, profile, ClientInformation.createDefault());
        }

        @Override
        public void tick() {
            super.tick();
            doTick();
        }
    }

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("test players ready: /heltest spawn <n>");
    }

    @Override
    public void onDisable() {
        removeNow();
    }

    private static boolean mine(Player p) {
        return p.getName().startsWith("HelTest");
    }

    private void remove() {
        for (Player p : Bukkit.getOnlinePlayers()) if (mine(p)) p.kick();
    }

    /** At a server stop nothing is scheduled any more. */
    private void removeNow() {
        for (Player p : Bukkit.getOnlinePlayers()) if (mine(p)) ((CraftServer) Bukkit.getServer()).getServer().getPlayerList().remove(((CraftPlayer) p).getHandle());
    }

    private void spawn(int n) throws ReflectiveOperationException {
        MinecraftServer server = ((CraftServer) Bukkit.getServer()).getServer();
        ServerLevel level = ((CraftWorld) Bukkit.getWorlds().get(0)).getHandle();
        for (int i = 1; i <= n; i++) {
            String name = "HelTest" + i;
            if (Bukkit.getPlayerExact(name) != null) continue;
            GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(("HelTest:" + i).getBytes(StandardCharsets.UTF_8)), name);
            Stand p = new Stand(server, level, profile);
            server.getPlayerList().placeNewPlayer(new Nowhere(), p, CommonListenerCookie.createInitial(profile, false));
            Method loaded = p.connection.getClass().getDeclaredMethod("markClientLoaded");
            loaded.setAccessible(true);
            loaded.invoke(p.connection);
            // the world's zero point is inside solid rock: they suffocated there and the checks then ran on the dead
            Player b = p.getBukkitEntity();
            b.setInvulnerable(true);
            org.bukkit.World w = b.getWorld();
            b.teleport(new org.bukkit.Location(w, i * 3 + 0.5, w.getHighestBlockYAt(i * 3, 0) + 1, 0.5));
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (sender instanceof Player) {
            sender.sendMessage("Console only.");
            return true;
        }
        try {
            switch (args.length == 0 ? "" : args[0]) {
                case "spawn" -> {
                    spawn(args.length > 1 ? Integer.parseInt(args[1]) : 1);
                    sender.sendMessage("Online: " + Bukkit.getOnlinePlayers().stream().map(Player::getName).toList());
                }
                case "remove" -> remove();
                case "walk" -> {   // as if they held "forward"
                    boolean on = args.length > 1 && args[1].equals("on");
                    for (Player p : Bukkit.getOnlinePlayers()) {
                        if (mine(p)) ((CraftPlayer) p).getHandle().setLastClientInput(new Input(on, false, false, false, false, false, false));
                    }
                }
                case "sneak" -> {   // one of them crouches: /heltest sneak <player> <on|off>
                    Player p = Bukkit.getPlayerExact(args[1]);
                    if (p != null) p.setSneaking(args[2].equals("on"));
                }
                case "hook" -> {   // Reaper's Hook for someone without the Bedrock button (a Java client that films it)
                    var weapons = Bukkit.getPluginManager().getPlugin("HEL-Weapons");
                    var f = weapons.getClass().getDeclaredField("reapersHook");
                    f.setAccessible(true);
                    var press = f.get(weapons).getClass().getDeclaredMethod("press", Player.class);
                    press.setAccessible(true);
                    press.invoke(f.get(weapons), Bukkit.getPlayerExact(args[1]));
                }
                case "rain" -> rain(Integer.parseInt(args[1]), 0);
                case "rains" -> {   // four fields far apart at once: enough drops to compare the damage of two builds
                    for (int i = 0; i < 4; i++) rain(Integer.parseInt(args[1]), i);
                }
                case "bedrock" -> {   // HelTest4 to HelTest6 are sent what a Bedrock player gets
                    var c = Bukkit.getPluginManager().getPlugin("HEL-Weapons").getClass().getClassLoader().loadClass("com.houseofel.weapons.PlatformService");
                    @SuppressWarnings("unchecked") var on = (java.util.Collection<java.util.UUID>) field(c, "PRETEND");
                    for (int i = 4; i <= 6; i++) on.add(Bukkit.getPlayerExact("HelTest" + i).getUniqueId());
                }
                case "ticks" -> {
                    samples = new double[Integer.parseInt(args[1])];
                    taken = 0;
                    asked = sender;
                    SENT.clear();
                }
                default -> sender.sendMessage("/heltest spawn <n> | remove | walk <on|off> | hook <player> | rain <times> | bedrock | sneak <player> <on|off> | ticks <n>");
            }
        } catch (Exception e) {
            getLogger().log(java.util.logging.Level.SEVERE, "failed", e);
            sender.sendMessage("failed: " + e);
        }
        return true;
    }

    private static Object call(Object on, String name, Object... with) throws ReflectiveOperationException {
        for (Method m : on.getClass().getDeclaredMethods()) {
            if (!m.getName().equals(name) || m.getParameterCount() != with.length) continue;
            m.setAccessible(true);
            return m.invoke(on, with);
        }
        throw new NoSuchMethodException(name);
    }

    private static Object field(Object on, String name) throws ReflectiveOperationException {
        var f = (on instanceof Class<?> c ? c : on.getClass()).getDeclaredField(name);
        f.setAccessible(true);
        return f.get(on);
    }

    /** Narashi's Bubble Rain (HelTest1's) over 6 enemies and 3 friends, {@code times} in a row: the same for any build of HEL-Weapons. */
    private void rain(int times, int field) {
        Player her = Bukkit.getPlayerExact(field == 0 ? "HelTest1" : "HelTest" + (field + 3));
        org.bukkit.World w = her.getWorld();
        org.bukkit.Location at = new org.bukkit.Location(w, 0.5 + field * 96, w.getHighestBlockYAt(field * 96, 0) + 1, 0.5);
        String tag = "heltest_rain" + field;
        her.teleport(at);
        if (field == 0) for (int i = 2; i <= 4; i++) Bukkit.getPlayerExact("HelTest" + i).teleport(at.clone().add(i * 2 - 6, 0, 8));
        for (int i = 0; i < 6; i++) {
            var g = (org.bukkit.entity.LivingEntity) w.spawnEntity(at.clone().add(i % 3 * 3 - 3, 0, 10 + i / 3 * 3), org.bukkit.entity.EntityType.HUSK);
            g.setAI(false);
            g.setRemoveWhenFarAway(false);
            g.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).setBaseValue(1000);
            g.setHealth(1000);
            g.addScoreboardTag(tag);
        }
        Object weapons = Bukkit.getPluginManager().getPlugin("HEL-Weapons");
        for (int i = 0; i <= times; i++) {
            int n = i;
            Bukkit.getScheduler().runTaskLater(this, () -> {
                if (n == times) {
                    double lost = 0;
                    for (var e : w.getEntities()) if (e.getScoreboardTags().contains(tag)) lost += 1000 - ((org.bukkit.entity.LivingEntity) e).getHealth();
                    getLogger().info("[rain] " + times + " rains took " + Math.round(lost * 10) / 10.0 + " health from 6 enemies on field " + field);
                    w.getEntities().stream().filter(e -> e.getScoreboardTags().contains(tag)).forEach(org.bukkit.entity.Entity::remove);
                    return;
                }
                try {
                    Object big = field(weapons, "bigBubble"), feeding = field(weapons, "bubbleFeeding");
                    Object b = call(big, "spawnFloating", her.getUniqueId(), w, at.toVector().add(new org.bukkit.util.Vector(0, 6, 11)), 1.2);
                    var pinned = b.getClass().getDeclaredField("pinned");
                    pinned.setAccessible(true);
                    pinned.setBoolean(b, true);
                    Object pos = field(b, "pos");
                    call(feeding, "feed", b, 1000.0, false, pos);
                    call(big, "pop", b, "heltest");
                } catch (ReflectiveOperationException e) {
                    getLogger().log(java.util.logging.Level.SEVERE, "rain", e);
                }
            }, 5 + 125L * i);
        }
    }

    @EventHandler
    public void onTick(ServerTickEndEvent e) {
        if (samples == null) return;
        samples[taken++] = e.getTickDuration();
        if (taken < samples.length) return;
        double[] s = samples;
        samples = null;
        double sum = Arrays.stream(s).sum();
        Arrays.sort(s);
        getLogger().info(String.format("[ticks] %d ticks: mean %.2f ms, median %.2f, 95%% %.2f, 99%% %.2f, most %.2f", s.length, sum / s.length,
                s[s.length / 2], s[(int) (s.length * .95)], s[(int) (s.length * .99)], s[s.length - 1]));
        getLogger().info("[ticks] packets: " + SENT);
    }
}
