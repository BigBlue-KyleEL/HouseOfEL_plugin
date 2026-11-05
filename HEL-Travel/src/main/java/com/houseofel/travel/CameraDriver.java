package com.houseofel.travel;

import com.houseofel.travel.logic.SwoopPlan;
import org.bukkit.Location;

/** Platform half of a swoop: how the traveller's view is moved (Java spectator camera or Bedrock camera API). */
interface CameraDriver {
    /** The swoop starts playing; {@code start} is the eye pose. */
    void begin(Location start);

    /** A leg starts; {@code start} is where the camera is now. */
    void legStarted(SwoopPlan.Leg leg, Location start);

    /** Every tick while playing: where the camera should be. */
    void tick(Location pose);

    /** BLACKOUT begins: fade to black over {@code in}, stay black {@code hold}, clear over {@code out} (seconds). */
    void fadeStart(double in, double hold, double out);

    /** Mid-BLACKOUT: jump the camera (and, as needed, the player) to the destination side. */
    void relocate(Location pose, boolean otherWorld);

    /** BLACKOUT ended (the next leg starts clearing the screen). */
    void fadeEnd();

    /** The dive ended: start covering the hand-back. Returns how many ticks to wait before the real teleport. */
    int handbackStart();

    /** Undo everything this driver changed about the view (spectator target, camera entity, Bedrock locks). */
    void release();

    String platform();
}
