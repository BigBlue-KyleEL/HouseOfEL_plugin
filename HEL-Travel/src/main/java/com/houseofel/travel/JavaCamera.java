package com.houseofel.travel;

import com.houseofel.travel.logic.SwoopPlan;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 * Java: the spectator-camera trick. An empty (so invisible) ItemDisplay is the camera; the traveller is put in
 * SPECTATOR and spectates it. The display is teleported every tick with a teleport duration of a couple of ticks,
 * so the client interpolates between the 20 tps steps instead of stepping. Display entities were picked over an
 * armour stand because their client-side position/rotation interpolation is configurable and they have no
 * hitbox, gravity or AI. The camera is non-persistent: it is never saved into a chunk, so a crash leaves nothing.
 * The fade is the Blindness effect (Java has no server-side screen fade without a resource pack).
 */
final class JavaCamera implements CameraDriver {
    static final String CAMERA_TAG = "hel_travel_camera";
    /** Ticks after spawning the camera before spectating it, so the client has the entity before SET_CAMERA. */
    private static final int ATTACH_DELAY = 2;

    private final Player player;
    private final TravelService service;
    private final int interpolation;
    private final int handbackBlind;
    private ItemDisplay camera;
    private int sinceSpawn;

    JavaCamera(Player player, TravelService service, int interpolationTicks, int handbackBlindTicks) {
        this.player = player;
        this.service = service;
        this.interpolation = Math.max(0, Math.min(59, interpolationTicks));
        this.handbackBlind = Math.max(0, handbackBlindTicks);
    }

    @Override
    public void begin(Location start) {
        service.internal(player, () -> player.setGameMode(GameMode.SPECTATOR));
        spawn(start);
    }

    @Override
    public void legStarted(SwoopPlan.Leg leg, Location start) {
        // the per-tick path does all the work on Java
    }

    @Override
    public void tick(Location pose) {
        if (camera == null || !camera.isValid() || camera.getWorld() != pose.getWorld()) {
            removeCamera();
            spawn(pose);
        } else {
            camera.teleport(pose);
        }
        sinceSpawn++;
        if (sinceSpawn >= ATTACH_DELAY && player.getSpectatorTarget() != camera) {
            if (player.getGameMode() != GameMode.SPECTATOR) {
                service.internal(player, () -> player.setGameMode(GameMode.SPECTATOR));
            }
            service.internal(player, () -> player.setSpectatorTarget(camera));
        }
    }

    @Override
    public void fadeStart(double in, double hold, double out) {
        int ticks = (int) Math.round((in + hold + out) * 20) + 10;
        player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, ticks, 0, true, false, false));
    }

    @Override
    public void relocate(Location pose, boolean otherWorld) {
        service.internal(player, () -> player.setSpectatorTarget(null));
        removeCamera();
        service.internal(player, () -> player.teleport(pose));
        spawn(pose);
    }

    @Override
    public void fadeEnd() {
        player.removePotionEffect(PotionEffectType.BLINDNESS);
    }

    @Override
    public int handbackStart() {
        if (handbackBlind > 0) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, handbackBlind + 10, 0, true, false,
                    false));
        }
        return 0;
    }

    @Override
    public void release() {
        Entity target = player.getSpectatorTarget();
        if (target != null) service.internal(player, () -> player.setSpectatorTarget(null));
        removeCamera();
        PotionEffect b = player.getPotionEffect(PotionEffectType.BLINDNESS);
        // only lift our own short blindness (ambient, no particles), never a real one
        if (b != null && b.isAmbient() && !b.hasParticles() && b.getDuration() < 20 * 15) {
            player.removePotionEffect(PotionEffectType.BLINDNESS);
        }
    }

    @Override
    public String platform() {
        return "Java";
    }

    private void spawn(Location at) {
        camera = at.getWorld().spawn(at, ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setInvulnerable(true);
            d.setSilent(true);
            d.setTeleportDuration(interpolation);
            d.addScoreboardTag(CAMERA_TAG);
        });
        sinceSpawn = 0;
    }

    private void removeCamera() {
        if (camera != null && camera.isValid()) camera.remove();
        camera = null;
    }
}
