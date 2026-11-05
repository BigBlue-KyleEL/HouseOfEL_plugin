package com.houseofel.weapons.engine;

/**
 * The Umbra bar for Bedrock, as a hidden title (Kyle 2026-11-05: a bar of void shards above the hunger bar).
 * Bedrock's HUD can only read the title text (the global binding #hud_title_text_string), so the server sends
 * {@code umbra:} + one character per shard + the form, and the HEL-Weapons Bedrock pack (ui/hud_screen.json) hides that
 * title and draws the shards from it.
 * <ul>
 *   <li>characters 7..16: shard 0 (rightmost, like the hunger bar) .. shard 9: {@code f} full, {@code h} half,
 *       {@code e} empty;</li>
 *   <li>character 17: form, {@code n} normal or {@code e} eclipse.</li>
 * </ul>
 */
public final class UmbraCode {
    public static final String PREFIX = "umbra:";
    public static final int SHARDS = 10;

    private UmbraCode() {
    }

    public static String encode(double value, double max, boolean eclipse) {
        StringBuilder s = new StringBuilder(PREFIX);
        double per = max / SHARDS;
        for (int i = 0; i < SHARDS; i++) {
            double in = value - i * per;
            s.append(in >= per - 1e-6 ? 'f' : in >= per / 2 - 1e-6 ? 'h' : 'e');
        }
        return s.append(eclipse ? 'e' : 'n').toString();
    }
}
