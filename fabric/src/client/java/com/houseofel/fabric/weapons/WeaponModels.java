package com.houseofel.fabric.weapons;

import net.minecraft.resources.Identifier;

/**
 * Held-item models the weapon visuals react to. The real items (HEL-Weapons, namespace hel_weapons) plus the
 * weapon-visuals spike's test scythes (hel_miriyoku), so the old /spike commands keep their Java effects on the dev
 * server now that this mod replaces the spike's hel_tp mod.
 */
public final class WeaponModels {
    private static final Identifier NORMAL = Identifier.fromNamespaceAndPath("hel_weapons", "miriyoku_scythe_normal");
    private static final Identifier ECLIPSE = Identifier.fromNamespaceAndPath("hel_weapons", "miriyoku_scythe_eclipse");
    /** the same scythe as a chunky voxel model (2026-12-16): same size, grips and orb place */
    private static final Identifier NORMAL_V = Identifier.fromNamespaceAndPath("hel_weapons", "miriyoku_scythe_normal_v");
    private static final Identifier ECLIPSE_V = Identifier.fromNamespaceAndPath("hel_weapons", "miriyoku_scythe_eclipse_v");
    private static final Identifier SPIKE_NORMAL = Identifier.fromNamespaceAndPath("hel_miriyoku", "normal_scythe");
    private static final Identifier SPIKE_ECLIPSE = Identifier.fromNamespaceAndPath("hel_miriyoku", "eclipse_scythe");

    private WeaponModels() {
    }

    public static boolean isNormal(Identifier model) {
        return NORMAL.equals(model) || NORMAL_V.equals(model) || SPIKE_NORMAL.equals(model);
    }

    public static boolean isEclipse(Identifier model) {
        return ECLIPSE.equals(model) || ECLIPSE_V.equals(model) || SPIKE_ECLIPSE.equals(model);
    }
}
