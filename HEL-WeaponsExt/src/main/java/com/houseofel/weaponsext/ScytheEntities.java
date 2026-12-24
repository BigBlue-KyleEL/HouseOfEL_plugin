package com.houseofel.weaponsext;

import java.util.ArrayList;
import java.util.List;

/** miriyoku's scythe V2 in the pack (1.0.57, tools/weapons/scythe_v2/scythe_build.py): hel_weapons:v2_&lt;name&gt;. */
final class ScytheEntities {
    static final List<String> ALL = all();

    private ScytheEntities() {
    }

    private static List<String> all() {
        List<String> n = new ArrayList<>();
        for (String f : new String[]{"n", "e"}) {
            for (String hit : new String[]{"hit1", "hit2"}) n.add("slash_" + hit + "_" + f);
            for (String way : new String[]{"veil", "veil_back", "veil_left", "veil_right"}) {
                n.add("ghost_" + way + "_0_" + f);
                n.add("ghost_" + way + "_1_" + f);
                n.add("line_" + way + "_" + f);
            }
            for (String s : new String[]{"hook_out", "hook_in", "hook_wrap", "hook_bite", "crescent", "cres_burst", "cres_dust", "cres_cut", "rift",
                    "rift_open", "rift_open_up", "rift_shut", "rift_joined", "rift_pass", "rift_link"}) n.add(s + "_" + f);
        }
        n.addAll(List.of("slash_eclipse_e", "hook_side_e", "hook_wrap_small_e", "cres_coil", "exhale_cut",
                "eclipse_o", "eclipse_h", "exhale_o", "exhale_h", "sun_o", "sun_h"));
        return n.stream().map(s -> "hel_weapons:v2_" + s).toList();
    }
}
