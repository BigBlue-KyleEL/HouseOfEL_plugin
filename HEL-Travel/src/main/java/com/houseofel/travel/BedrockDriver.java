package com.houseofel.travel;

import com.houseofel.travel.bedrock.BedrockCamera;
import com.houseofel.travel.logic.SwoopPlan;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;

/** Adapts {@link BedrockCamera} (the only class touching the Geyser API) to {@link CameraDriver}. */
final class BedrockDriver implements CameraDriver {
    private final Player player;
    private final BedrockCamera camera;

    BedrockDriver(Player player, TravelService service, String ease, double bodyOffset, boolean handbackFade) {
        this.player = player;
        this.camera = new BedrockCamera(player, ease, bodyOffset, handbackFade,
                to -> service.internal(player, () -> player.teleport(to, PlayerTeleportEvent.TeleportCause.PLUGIN)));
    }

    @Override
    public void begin(Location start) {
        player.setAllowFlight(true);
        player.setFlying(true);
        camera.begin(start);
    }

    @Override
    public void legStarted(SwoopPlan.Leg leg, Location start) {
        camera.legStarted(leg, start, TravelService.toLocation(leg.end(), start.getWorld()));
    }

    @Override
    public void tick(Location pose) {
        if (!player.isFlying()) {
            player.setAllowFlight(true);
            player.setFlying(true);
        }
        camera.tick(pose);
    }

    @Override
    public void fadeStart(double in, double hold, double out) {
        camera.fadeStart(in, hold, out);
    }

    @Override
    public void relocate(Location pose, boolean otherWorld) {
        camera.relocate(pose, otherWorld);
    }

    @Override
    public void fadeEnd() {
        // the Bedrock fade clears itself (fade-out seconds were sent with it)
    }

    @Override
    public int handbackStart() {
        return camera.handbackStart();
    }

    @Override
    public void release() {
        camera.release();
    }

    @Override
    public String platform() {
        return "Bedrock";
    }
}
