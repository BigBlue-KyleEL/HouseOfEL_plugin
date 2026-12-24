package com.houseofel.weaponsext;

import java.util.List;
import java.util.stream.Stream;

/** ducky's leek V2 in the pack (1.0.61, tools/weapons/leek_v2/leek_build.py): hel_weapons:v2_&lt;name&gt;. */
final class LeekEntities {
    static final List<String> ALL = Stream.of("leek_aura",
            "leek_up1", "leek_up1_me", "leek_up2", "leek_up2_me", "leek_wings", "leek_wings_me",
            "leek_down1", "leek_down1_me", "leek_down2", "leek_down2_me").map(s -> "hel_weapons:v2_" + s).toList();

    private LeekEntities() {
    }
}
