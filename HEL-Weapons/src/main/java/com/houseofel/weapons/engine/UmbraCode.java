package com.houseofel.weapons.engine;

/**
 * The Umbra bar for Bedrock (Kyle 2026-11-05: a bar of void shards above the hunger bar).
 * <p>
 * Bedrock's HUD can only read text the server sends it, so HEL-WeaponsExt sends the player a hidden "tip" message
 * {@code helumbra:} + this code, the same way Geyser's own attack-cooldown indicator works (Geyser's integrated pack
 * hides every tip pop-up; a small data element keeps the last matching value). The HEL-Weapons Bedrock pack
 * (ui/hel_weapons/umbra.json) reads it and draws the shards. (2026-11-05: a first try used the title text, which
 * Bedrock showed on screen and never handed to the HUD.)
 * <ul>
 *   <li>character 1: {@code v} bar visible, {@code x} hidden (weapon put away);</li>
 *   <li>characters 2..9: shards 0 (rightmost, like the hunger bar) .. 7: {@code f} full, {@code h} half, {@code e} empty;</li>
 *   <li>character 10: {@code z}, a marker;</li>
 *   <li>characters 11..12: shards 8 and 9; character 13: form, {@code n} normal or {@code e} eclipse.</li>
 * </ul>
 * Why the marker: Bedrock's HUD can only slice text with single-digit lengths and its text subtraction removes every
 * copy of a piece, so a character is read as (first n+1) minus (first n), which only works while that piece starts
 * with a character found nowhere else - {@code v} for the first half, {@code z} once the first 9 are cut off.
 */
public final class UmbraCode {
    public static final String TIP_PREFIX = "helumbra:";
    public static final String HIDDEN = "x";
    public static final int SHARDS = 10;

    private UmbraCode() {
    }

    public static String encode(double value, double max, boolean eclipse) {
        StringBuilder s = new StringBuilder("v");
        double per = max / SHARDS;
        for (int i = 0; i < SHARDS; i++) {
            if (i == 8) s.append('z');
            double in = value - i * per;
            s.append(in >= per - 1e-6 ? 'f' : in >= per / 2 - 1e-6 ? 'h' : 'e');
        }
        return s.append(eclipse ? 'e' : 'n').toString();
    }
}
