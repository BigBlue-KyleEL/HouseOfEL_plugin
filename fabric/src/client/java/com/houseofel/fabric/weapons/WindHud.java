package com.houseofel.fabric.weapons;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudStatusBarHeightRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * KyutiCorgi's Wind Gauge (Claude Code 2026-12-14), the Umbra bar's twin: ten wind shards in the same row (only one of
 * the two weapons is ever in hand), mint while Eye of the Storm runs. Server: houseofel:weapon op 7 (value, max, eye).
 * <p>
 * (Copied from the Umbra bar:) miriyoku's Umbra as a HUD bar (Kyle 2026-11-05): ten void shards in the status-bar row above the hunger bar, lined
 * up with the armor bar on the other side; each shard is 10 Umbra (half shards for 5). Brighter, redder shards in
 * Eclipse Form. Registered with Fabric's status-bar stacking, so it sits above hunger and moves up with the air
 * bubbles / mount health like vanilla bars do. The server sends the value (houseofel:weapon op 3) while the weapon is
 * held and hides it (max 0) otherwise; it also hides itself if no update came for 3 s.
 */
final class WindHud {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("houseofel", "wind_bar");
    private static final Identifier EMPTY = tex("empty"), FULL = tex("full"), HALF = tex("half"),
            FULL_E = tex("full_e"), HALF_E = tex("half_e");
    private static final int ICONS = 10, SIZE = 9, STEP = 8, ROW = 10;

    private static float value, max;
    private static boolean eclipse;   // = Eye of the Storm running
    private static long lastUpdate;

    private WindHud() {
    }

    private static Identifier tex(String name) {
        return Identifier.fromNamespaceAndPath("houseofel", "textures/gui/wind/" + name + ".png");
    }

    static void init() {
        HudStatusBarHeightRegistry.addRight(ID, player -> visible() ? ROW : 0);
        HudElementRegistry.attachElementAfter(VanillaHudElements.FOOD_BAR, ID, (graphics, delta) -> {
            if (!visible()) return;
            int right = graphics.guiWidth() / 2 + 91;
            int y = graphics.guiHeight() - HudStatusBarHeightRegistry.getHeight(ID);
            // fill from the right, like the hunger bar beneath it: shard i covers Umbra (i*10, i*10+10]
            float perIcon = max / ICONS;
            for (int i = 0; i < ICONS; i++) {
                int x = right - SIZE - i * STEP;
                float inIcon = value - i * perIcon;
                Identifier icon = inIcon >= perIcon - 1e-3f ? (eclipse ? FULL_E : FULL)
                        : inIcon >= perIcon / 2 - 1e-3f ? (eclipse ? HALF_E : HALF) : EMPTY;
                graphics.blit(RenderPipelines.GUI_TEXTURED, icon, x, y, 0, 0, SIZE, SIZE, SIZE, SIZE);
            }
        });
    }

    static void update(float v, float m, boolean e) {
        value = v;
        max = m;
        eclipse = e;
        lastUpdate = System.currentTimeMillis();
    }

    static void clear() {
        max = 0;
    }

    private static boolean visible() {
        return max > 0 && System.currentTimeMillis() - lastUpdate < 3000;
    }
}
