package com.houseofel.travel.bedrock;

import com.houseofel.travel.logic.SwoopPlan;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.cloudburstmc.math.vector.Vector3f;
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.api.bedrock.camera.CameraEaseType;
import org.geysermc.geyser.api.bedrock.camera.CameraFade;
import org.geysermc.geyser.api.bedrock.camera.CameraPosition;
import org.geysermc.geyser.api.connection.GeyserConnection;

import java.awt.Color;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Bedrock: Geyser's camera API (checked present in Geyser 2.12.1-b1276). The client's own camera eases natively
 * between the points we send, one instruction per leg ({@code sendCameraPosition} with {@code CameraEaseType}),
 * {@code sendCameraFade} for the black-outs, and {@code lockCamera} / {@code entities().lockMovement} with our owner
 * UUID for the duration. The player is NOT put in spectator. Their (hidden, invulnerable, flying) body is moved
 * along a few blocks above the camera so the server streams the chunks the camera is looking at.
 *
 * <p>Only loaded when Geyser-Spigot is enabled (see {@link #available()}).
 */
public final class BedrockCamera {
    /** Owner of our camera/movement locks, so we only ever release our own lock. */
    public static final UUID LOCK_OWNER = UUID.nameUUIDFromBytes("houseofel:hel-travel".getBytes());

    private final Player player;
    private final CameraEaseType ease;
    private final double bodyOffset;
    private final boolean handbackFade;
    private final Consumer<Location> moveBody;
    private Location pendingInstant;
    private int pendingDelay;
    private int tick;

    public BedrockCamera(Player player, String easeType, double bodyOffset, boolean handbackFade,
                         Consumer<Location> moveBody) {
        this.player = player;
        this.ease = parseEase(easeType);
        this.bodyOffset = bodyOffset;
        this.handbackFade = handbackFade;
        this.moveBody = moveBody;
    }

    /** True when this player is a Bedrock player connected through Geyser. Call only with Geyser enabled. */
    public static boolean isBedrock(UUID id) {
        try {
            return GeyserApi.api() != null && GeyserApi.api().connectionByUuid(id) != null;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    static CameraEaseType parseEase(String name) {
        try {
            return CameraEaseType.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            return CameraEaseType.EASE_IN_OUT_SINE;
        }
    }

    private GeyserConnection conn() {
        return GeyserApi.api().connectionByUuid(player.getUniqueId());
    }

    public void begin(Location start) {
        GeyserConnection c = conn();
        if (c == null) return;
        c.camera().lockCamera(true, LOCK_OWNER);
        c.entities().lockMovement(true, LOCK_OWNER);
        instant(c, start);
    }

    public void legStarted(SwoopPlan.Leg leg, Location start, Location end) {
        GeyserConnection c = conn();
        if (c == null) return;
        switch (leg.kind()) {
            case SETTLE -> instant(c, start);
            case BLACKOUT -> { /* relocate() handles the jump while black */ }
            default -> c.camera().sendCameraPosition(CameraPosition.builder()
                    .position(vec(end))
                    .rotationX(Math.round(end.getPitch()))
                    .rotationY(Math.round(end.getYaw()))
                    .easeType(ease)
                    .easeSeconds((float) leg.seconds())
                    .build());
        }
    }

    public void tick(Location pose) {
        tick++;
        if (pendingInstant != null && --pendingDelay <= 0) {
            GeyserConnection c = conn();
            if (c != null) {
                // a dimension change may have reset the client camera; take it again
                c.camera().lockCamera(true, LOCK_OWNER);
                c.entities().lockMovement(true, LOCK_OWNER);
                instant(c, pendingInstant);
            }
            pendingInstant = null;
        }
        if (tick % 2 == 0 && pose.getWorld() == player.getWorld()) moveBody.accept(body(pose));
    }

    public void fadeStart(double in, double hold, double out) {
        GeyserConnection c = conn();
        if (c == null) return;
        c.camera().sendCameraFade(CameraFade.builder().color(Color.BLACK).fadeInSeconds((float) in)
                .fadeHoldSeconds((float) hold).fadeOutSeconds((float) out).build());
    }

    public void relocate(Location pose, boolean otherWorld) {
        moveBody.accept(body(pose));
        pendingInstant = pose.clone();
        pendingDelay = otherWorld ? 12 : 1;
    }

    /** Covers the hand-back with a short fade. Returns ticks to wait (the fade-in) before the real teleport. */
    public int handbackStart() {
        if (!handbackFade) return 0;
        GeyserConnection c = conn();
        if (c == null) return 0;
        c.camera().sendCameraFade(CameraFade.builder().color(Color.BLACK).fadeInSeconds(0.15f)
                .fadeHoldSeconds(0.25f).fadeOutSeconds(0.45f).build());
        return 3;
    }

    public void release() {
        GeyserConnection c = conn();
        if (c == null) return;
        c.camera().clearCameraInstructions();
        c.camera().lockCamera(false, LOCK_OWNER);
        c.entities().lockMovement(false, LOCK_OWNER);
    }

    private Location body(Location pose) {
        Location b = pose.clone().add(0, bodyOffset, 0);
        b.setYaw(player.getLocation().getYaw());
        b.setPitch(player.getLocation().getPitch());
        return b;
    }

    private static void instant(GeyserConnection c, Location at) {
        c.camera().sendCameraPosition(CameraPosition.builder()
                .position(vec(at))
                .rotationX(Math.round(at.getPitch()))
                .rotationY(Math.round(at.getYaw()))
                .build());
    }

    private static Vector3f vec(Location l) {
        return Vector3f.from((float) l.getX(), (float) l.getY(), (float) l.getZ());
    }
}
