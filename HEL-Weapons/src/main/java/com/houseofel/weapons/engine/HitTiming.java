package com.houseofel.weapons.engine;

/**
 * When each part of a swing lands, in ms after the swing STARTS, for one attacker platform (config "timing").
 * Java attackers see Better Combat's slower slash, so their hit waits ~0.5 s; Bedrock attackers keep the spike's timing
 * (the cut of Kyle's 0.69 s clip). Each viewer platform's slash waits for the swing that platform's viewers see.
 */
public record HitTiming(long damageMs, long soundMs, long javaViewerSlashMs, long bedrockViewerSlashMs) {

    public static long ticks(long ms) {
        return Math.max(0, Math.round(ms / 50.0));
    }

    public long damageTicks() {
        return ticks(damageMs);
    }

    public long soundTicks() {
        return ticks(soundMs);
    }

    public long slashTicks(Platform viewer) {
        return ticks(viewer == Platform.JAVA ? javaViewerSlashMs : bedrockViewerSlashMs);
    }
}
