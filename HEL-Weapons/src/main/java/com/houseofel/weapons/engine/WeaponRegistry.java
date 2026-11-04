package com.houseofel.weapons.engine;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

public final class WeaponRegistry {
    private final Map<String, WeaponDefinition> weapons = new LinkedHashMap<>();

    public WeaponDefinition register(WeaponDefinition weapon) {
        if (weapons.putIfAbsent(weapon.id(), weapon) != null) throw new IllegalStateException("duplicate weapon " + weapon.id());
        return weapon;
    }

    public Optional<WeaponDefinition> get(String id) {
        return Optional.ofNullable(weapons.get(id));
    }

    public Collection<WeaponDefinition> all() {
        return weapons.values();
    }
}
