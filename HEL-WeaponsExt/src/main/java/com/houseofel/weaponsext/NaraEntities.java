package com.houseofel.weaponsext;

import java.util.List;
import java.util.stream.Stream;

/** Narashi's Sunset Bubbler V2 in the pack (1.0.63, tools/weapons/narashi_v2/fx.py): hel_weapons:nara_&lt;name&gt;. */
final class NaraEntities {
    static final List<String> ALL = Stream.of(
            "shot_n", "shot_s", "pop_n", "pop_s", "pop_g", "pop_w", "burst_n", "burst_s", "boom_n", "boom_s", "boomfloor",
            "chain_1", "chain_2", "chain_3", "heal", "healown", "hit", "feed", "gather", "ripple", "gold", "finale", "splash",
            "shieldhit", "soften", "snap", "risefoam", "ridepop", "cloudend", "wake_0", "wake_1", "trail_0", "trail_1",
            "cat", "steam", "puff", "bloom", "slam", "hiccup", "blown",
            "big_n", "big_s", "big_g", "bigown_n", "bigown_s", "bigown_g", "shield_n", "shield_s", "hold_n", "hold_s", "holdown_n", "holdown_s",
            "helmet", "sun", "rain", "lift", "raft", "soap", "air").map(s -> "hel_weapons:nara_" + s).toList();

    private NaraEntities() {
    }
}
