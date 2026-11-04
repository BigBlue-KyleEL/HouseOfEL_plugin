package com.houseofel.weapons.engine;

import java.util.List;
import java.util.Optional;

/**
 * A personal weapon: who it belongs to, its forms (first = default) and its skills (ids in a {@link SkillRegistry}).
 * {@code baseItem} is the vanilla item underneath (a Bukkit Material name).
 */
public record WeaponDefinition(String id, String owner, String displayName, String tagline, String baseItem,
                               List<WeaponForm> forms, List<String> skillIds) {
    public WeaponDefinition {
        forms = List.copyOf(forms);
        skillIds = List.copyOf(skillIds);
        if (forms.isEmpty()) throw new IllegalArgumentException("weapon " + id + " needs at least one form");
    }

    public WeaponForm defaultForm() {
        return forms.get(0);
    }

    public Optional<WeaponForm> form(String formId) {
        return forms.stream().filter(f -> f.id().equals(formId)).findFirst();
    }
}
