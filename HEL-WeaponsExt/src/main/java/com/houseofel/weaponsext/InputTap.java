package com.houseofel.weaponsext;

import org.cloudburstmc.protocol.bedrock.BedrockServerSession;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacketHandler;
import org.cloudburstmc.protocol.bedrock.packet.InteractPacket;
import org.cloudburstmc.protocol.bedrock.packet.PlayerAuthInputPacket;
import org.cloudburstmc.protocol.common.PacketSignal;
import org.geysermc.geyser.session.GeyserSession;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Diagnostics (Kyle 2026-12-13: underwater, a single tap on open water never attacks, and nothing reaches Paper): logs
 * the input packets a Bedrock client sends, BEFORE Geyser translates them, so we can see whether the tap is sent and
 * dropped by Geyser (fixable here) or never sent (a client limit). Off unless the file {@code input-tap} exists in the
 * extension's data folder (checked every 5 s); movement and other noise are never logged.
 *
 * <p>Always on: a player's "leave the seat" is passed on ({@code onLeave}). Geyser turns it into one short crouch, which is
 * lost when the client still counts as crouched (the ride bubble, 2026-12-22).
 */
final class InputTap implements BedrockPacketHandler {
    private static final Set<String> QUIET = Set.of("PlayerAuthInputPacket", "NetworkStackLatencyPacket", "MovePlayerPacket",
            "RequestChunkRadiusPacket", "ClientCacheBlobStatusPacket", "SubChunkRequestPacket", "TickSyncPacket",
            "ServerboundLoadingScreenPacket", "ClientCacheStatusPacket", "SetLocalPlayerAsInitializedPacket");

    private final BedrockPacketHandler inner;
    private final String name;
    private final Path flag;
    private final Consumer<String> log;
    private final Runnable onLeave;
    private static volatile boolean on;
    private static volatile long checkedAt;

    private InputTap(BedrockPacketHandler inner, String name, Path flag, Consumer<String> log, Runnable onLeave) {
        this.onLeave = onLeave;
        this.inner = inner;
        this.name = name;
        this.flag = flag;
        this.log = log;
    }

    /** Wraps the session's packet handler (Geyser keeps handling everything; this only looks). */
    static void install(GeyserSession session, Path dataFolder, Consumer<String> log, Consumer<java.util.UUID> onLeave) {
        BedrockServerSession bs = session.getUpstream().getSession();
        BedrockPacketHandler h = bs.getPacketHandler();
        if (h instanceof InputTap) return;
        if (h == null) {
            log.accept("input tap not installed for " + session.bedrockUsername() + ": no packet handler");
            return;
        }
        bs.setPacketHandler(new InputTap(h, session.bedrockUsername(), dataFolder.resolve("input-tap"), log,
                () -> onLeave.accept(session.javaUuid())));
    }

    @Override
    public PacketSignal handlePacket(BedrockPacket packet) {
        try {
            if (leaves(packet)) onLeave.run();
            if (enabled()) look(packet);
        } catch (RuntimeException ignored) {   // never let the tap break the connection
        }
        return inner.handlePacket(packet);
    }

    @Override
    public void onDisconnect(CharSequence reason) {
        inner.onDisconnect(reason);
    }

    static boolean leaves(BedrockPacket packet) {
        return packet instanceof InteractPacket i && i.getAction() == InteractPacket.Action.LEAVE_VEHICLE;
    }

    private boolean enabled() {
        long now = System.currentTimeMillis();
        if (now - checkedAt > 5000) {
            checkedAt = now;
            on = Files.exists(flag);
        }
        return on;
    }

    private void look(BedrockPacket p) {
        String type = p.getClass().getSimpleName();
        if (p instanceof PlayerAuthInputPacket in) {
            StringBuilder b = new StringBuilder();
            for (Object d : in.getInputData()) {
                String s = d.toString();
                if (s.contains("SWING") || s.contains("ITEM") || s.contains("BLOCK") || s.contains("INTERACT")
                        || s.contains("ATTACK") || s.contains("USE")) b.append(s).append(' ');
            }
            if (in.getPlayerActions() != null && !in.getPlayerActions().isEmpty()) b.append("actions=").append(in.getPlayerActions()).append(' ');
            if (in.getItemUseTransaction() != null) b.append("itemUse=").append(in.getItemUseTransaction().getActionType()).append(' ');
            if (b.length() > 0) log.accept("[input-tap] " + name + " auth-input " + b.toString().trim());
            return;
        }
        if (QUIET.contains(type)) return;
        String s = p.toString();
        log.accept("[input-tap] " + name + " " + (s.length() > 220 ? s.substring(0, 220) + "..." : s));
    }
}
