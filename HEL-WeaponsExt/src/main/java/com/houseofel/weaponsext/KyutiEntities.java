package com.houseofel.weaponsext;

import java.util.List;
import java.util.stream.Stream;

/** KyutiCorgi's Wind Staff V2 in the pack (1.0.66, tools/weapons/kyuti_v2/kfx.py): hel_weapons:kyuti_&lt;name&gt;. */
final class KyutiEntities {
    static final List<String> ALL = Stream.of(
            "breath", "breeze_0", "breeze_1", "breeze_2", "breeze_3", "clap", "cleansed_poison", "cleansed_wither", "clear", "clear_in", "clearown",
            "digdirt", "digwind", "dizzy", "doused", "find", "grow", "gust_a", "gust_b", "gust_c", "gust_hit", "gustown_a", "gustown_b", "gustown_c",
            "heal", "heal_big", "heal_eye", "healown", "healown_big", "heap", "herd", "idle_blow", "idle_twirl", "kite", "kite_in", "kite_line",
            "poke", "post", "post_in", "post_out", "post_pulse", "post_wind", "ride", "shear", "sheepwind", "slow", "storm", "storm_in", "stormown",
            "tree", "wake", "whirl", "whirl_in", "whirl_out", "whirl_reach", "whirlown_reach", "wings", "wingsown").map(s -> "hel_weapons:kyuti_" + s).toList();

    private KyutiEntities() {
    }
}
