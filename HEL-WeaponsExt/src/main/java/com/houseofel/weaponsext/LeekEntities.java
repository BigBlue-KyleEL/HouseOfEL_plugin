package com.houseofel.weaponsext;

import java.util.List;
import java.util.stream.Stream;

/** ducky's leek V2 in the pack (1.0.61, tools/weapons/leek_v2/leek_build.py): hel_weapons:v2_&lt;name&gt;. */
final class LeekEntities {
    static final List<String> ALL = Stream.of("leek_aura",
            "leek_up1", "leek_up1_me", "leek_up2", "leek_up2_me", "leek_wings", "leek_wings_me",
            "leek_down1", "leek_down1_me", "leek_down2", "leek_down2_me",
            "leek_note", "leek_tap_a", "leek_tap_b", "leek_pop", "leek_pop_g", "leek_pulse", "leek_bars_in", "leek_bars", "leek_bars_off", "leek_chord",
            "leek_lift", "leek_land", "leek_parasol", "leek_dig", "leek_crush", "leek_skid",
            "leek_boom1", "leek_boom1_me", "leek_boom2", "leek_boom2_me", "leek_boom3", "leek_boom3_me", "leek_step", "leek_barrier", "leek_brake",
            "leek_hop1_r", "leek_hop1_l", "leek_hop2_r", "leek_hop2_l", "leek_hop3_r", "leek_hop3_l", "leek_flip", "leek_tail", "leek_rush",
            "leek_giant", "leek_rider", "leek_fed1", "leek_fed2", "leek_fed3", "leek_hit",
            "leek_stage", "leek_stage_me", "leek_stage2", "leek_stage2_me", "leek_slam", "leek_slam_me", "leek_after",
            "leek_return", "leek_return_me", "leek_sign", "leek_died", "leek_echo",
            "leek_pearl", "leek_toss", "leek_landed", "leek_landed_me", "leek_encore", "leek_encore_me", "leek_score", "leek_pause", "leek_hold", "leek_37", "leek_38", "leek_39", "leek_big",
            "leek_slash", "leek_slash_me", "leek_kick", "leek_block", "leek_block_me", "leek_ward", "leek_ward_me").map(s -> "hel_weapons:v2_" + s).toList();

    private LeekEntities() {
    }
}
