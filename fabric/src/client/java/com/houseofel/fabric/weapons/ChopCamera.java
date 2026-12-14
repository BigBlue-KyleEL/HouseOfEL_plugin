package com.houseofel.fabric.weapons;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;

/**
 * ducky's All Might Chop (Kyle 2026-12-14: "go 3rd person while channeling just so that we can see the leek growing
 * bigger"). Server: HEL-Weapons ClientChannel op 6 CAMERA. 1 = remember the camera he had and switch to the view from
 * behind; 0 = put his own camera back. If the "back" never comes (lag, a server restart mid-stance) the camera is
 * restored on its own after {@link #MAX_TICKS}, and on disconnect. Pressing F5 himself meanwhile is respected: only
 * the camera this switched to is undone.
 */
public final class ChopCamera {
    /** Longest a stance can hold the camera (the stance is 3.9 s; a little slack). */
    private static final int MAX_TICKS = 160;
    private static CameraType saved;
    private static int ticksLeft;

    private ChopCamera() {
    }

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (saved != null && --ticksLeft <= 0) restore();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> restore());
    }

    public static void apply(int mode) {
        Minecraft mc = Minecraft.getInstance();
        if (mode == 1) {
            if (saved == null) saved = mc.options.getCameraType();
            ticksLeft = MAX_TICKS;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        } else {
            restore();
        }
    }

    private static void restore() {
        if (saved == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK) mc.options.setCameraType(saved);
        saved = null;
    }
}
